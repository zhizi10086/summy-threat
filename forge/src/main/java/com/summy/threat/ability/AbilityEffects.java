package com.summy.threat.ability;

import com.summy.threat.combat.SkillHostility;

import com.summy.threat.Config;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.network.TlSignal;
import com.summy.threat.network.TlResult;
import net.minecraftforge.event.entity.living.ZombieEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.server.level.ServerPlayer;
import com.summy.threat.api.event.ThreatAbilityChangedEvent;
import com.summy.threat.combat.ArmorShred;
import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScriptedSkillRules;
import com.summy.threat.scaling.ScriptedSkillSelection;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedSkillParameters;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.summy.threat.ability.TlSkillConfig.number;
import static com.summy.threat.scaling.ScriptedSkillParameters.COOLDOWN;
import static com.summy.threat.scaling.ScriptedSkillParameters.DAMAGE_RATIO;
import static com.summy.threat.scaling.ScriptedSkillParameters.HEAL_PERCENT;

/**
 * TL 能力效果层（交接文档 §6.5）：能力以逗号分隔的 id 存在 {@code summy_threat:abilities} 上，
 * 只在实体同时带 {@code summy_threat:scaled} 且总开关开启时生效。
 *
 * <p>追加段（熔火 / 荆棘 / 尸爆）统一走 {@link #damageExtra}：结算前清目标 {@code invulnerableTime}
 * （进清前帧、保证落地），结算后不清（保留原版受击帧、防连击）；追加段带防递归标记，
 * 不再触发吸血 / 熔火 / 腐蚀 / 荆棘 / 亡灵增援的连锁。
 *
 * <p>比例型能力（吸血 / 熔火 / 荆棘 / 腐蚀）的基数取 {@link LivingHurtEvent} 的减伤前伤害：
 * 吸收盾把 {@link LivingDamageEvent} 的 amount 扣成 0 时仍然生效，也不会被 80%~90% 的减伤压没。
 */
public final class AbilityEffects {
	private static final UUID ID_SWIFT = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000101");
	private static final UUID ID_STRENGTH = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000102");
	private static final UUID ID_FRENZY = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000103");

	private static final String MODIFIER_NAME = "summy_threat:tl_ability";

	/** 追加段递归深度：>0 时表示正在结算追加段 */
	private static int extraDepth;
    public static boolean secondaryHit() { return extraDepth > 0; }

	/** 相位冷却：实体 UUID → 可再次触发的 tick */
	private static final Map<UUID, Long> PHASE_COOLDOWN = new HashMap<>();
	/** 亡灵增援：召唤者 UUID → 召唤体 UUID */
	private static final Map<UUID, List<UUID>> SUMMONS = new HashMap<>();
	/** 本击减伤前伤害：受害者 UUID → (伤害, tick)，仅在 LivingHurt → LivingDamage 之间有效 */
	private static final Map<UUID, NominalHit> NOMINAL = new HashMap<>();
	/** 荆棘：攻击者 UUID → 下次可触发 tick（按攻击者全局 0.25 秒冷却） */
	private static final Map<UUID, Long> THORNS_COOLDOWN = new HashMap<>();

	private record NominalHit(float amount, long tick) {
	}

	private AbilityEffects() {
	}

	public static boolean enabled() {
		return Config.SPEC.isLoaded() && ScalingState.enabled() && Config.TL_ABILITIES_ENABLED.get();
	}

	/** 该实体身上的能力（解析标签；未知 id 忽略）。 */
	public static List<AbilityId> abilities(LivingEntity entity) {
		String raw = entity.getPersistentData().getString(MonsterScaler.TAG_ABILITIES);
		if (raw.isEmpty() || !hasExplicitSelection(entity) && !entity.getPersistentData().getBoolean(SCRIPT_FIXED)
				&& !usesDefaultPool(MonsterScaler.kindOf(entity))) {
			return List.of();
		}
		List<AbilityId> out = new ArrayList<>(3);
		for (String part : raw.split(",")) {
			AbilityId id = AbilityId.byId(part);
			if (id != null) {
				out.add(id);
			}
		}
		return out;
	}

	public static boolean has(LivingEntity entity, AbilityId id) {
		return enabled() && abilities(entity).contains(id);
	}

	private static final String EXPLICIT_SELECTION = "summy_threat:explicit_tl_abilities";
	private static final String SCRIPT_FIXED = "summy_threat:script_tl_fixed";
	private static final String REINFORCEMENT = "summy_threat:necro_reinforcement_summon";

	private static boolean hasExplicitSelection(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(EXPLICIT_SELECTION);
	}

	private static boolean usesDefaultPool(MonsterScaler.Kind kind) {
		return kind == MonsterScaler.Kind.NORMAL || kind == MonsterScaler.Kind.EXIMUS;
	}

	/** 指令或脚本指定的能力不受默认分池限制；空串表示显式禁用本池。 */
	public static void setAbilities(LivingEntity entity, int tl, String csv) {
		if (MonsterScaler.isNativeOnly(entity)) {
			return;
		}
		entity.getPersistentData().putBoolean(EXPLICIT_SELECTION, true);
		ScriptedSkillSelection.manualSelectionChanged(entity, ScriptedSkillRules.Family.TL);
		refreshForRole(entity, MonsterScaler.kindOf(entity), tl, false, true, csv);
	}

	/** 新生成和重新缩放时可补抽；读档只恢复已有选择并清掉旧的跨池误发。 */
	public static void refreshForRole(LivingEntity entity, MonsterScaler.Kind kind, int tl,
			boolean rollMissing, boolean allowNecro) {
		refreshForRole(entity, kind, tl, rollMissing, allowNecro, null);
	}

	private static void refreshForRole(LivingEntity entity, MonsterScaler.Kind kind, int tl,
			boolean rollMissing, boolean allowNecro, String explicitCsv) {
		var data = entity.getPersistentData();
		if (!ScalingState.enabled()) {
			if (explicitCsv == null) refreshStaticModifiers(entity, tl);
			else writeAbilities(entity, tl, explicitCsv);
			return;
		}
		// 旧存档可能已经抽到对侧增援。只撤这一项，不重掷其余技能。
		String previous = data.getString(MonsterScaler.TAG_ABILITIES);
		if (previous.contains(AbilityId.NECRO_REINFORCEMENT.id()) && reinforcement(entity)) {
			writeAbilities(entity, tl, withoutNecro(previous));
		}
		boolean manual = hasExplicitSelection(entity);
		boolean necroEligible = (allowNecro || data.getString(MonsterScaler.TAG_ABILITIES).contains(AbilityId.NECRO_REINFORCEMENT.id()))
				&& necroEligible(entity);
		String stored = data.contains(MonsterScaler.TAG_ABILITIES) ? data.getString(MonsterScaler.TAG_ABILITIES) : null;
		String current = explicitCsv == null ? stored : explicitCsv;
		boolean nativePool = usesDefaultPool(kind);
		var scripted = ScriptedSkillSelection.resolve(entity, ScriptedSkillRules.Family.TL, current, manual,
				name -> {
					AbilityId id = AbilityId.byId(name);
					return id != null && (!id.eximusOnly() || kind == MonsterScaler.Kind.EXIMUS)
							&& (id != AbilityId.NECRO_REINFORCEMENT || necroEligible);
				}, policy -> nativePool && enabled() ? ScriptedSkillRules.draw(List.of(AbilityId.rollable(tl,
						kind == MonsterScaler.Kind.EXIMUS, necroEligible)), AbilityId.baseCountFor(tl) + (kind == MonsterScaler.Kind.EXIMUS ? 1 : 0),
						id -> policy.weight(id.id(), TlSkillConfig.weight(id)), entity.getRandom()).stream().map(AbilityId::id).toList() : List.of());
		if (scripted.controlled()) {
			var policy = ScriptedSkillSelection.policy(entity, ScriptedSkillRules.Family.TL);
			if (policy.fixed() != null) data.putBoolean(SCRIPT_FIXED, true);
			else data.remove(SCRIPT_FIXED);
			if (scripted.csv() != null) {
				if (nativePool || manual || policy.fixed() != null) {
					if (!scripted.csv().equals(stored)) writeAbilities(entity, tl, scripted.csv());
					else refreshStaticModifiers(entity, tl);
					return;
				}
			} else {
				data.remove(MonsterScaler.TAG_ABILITIES);
				rollMissing = true;
			}
		}
		if (explicitCsv != null) {
			writeAbilities(entity, tl, explicitCsv);
		} else if (hasExplicitSelection(entity)) {
			refreshStaticModifiers(entity, tl);
		} else if (!usesDefaultPool(kind)) {
			if (data.contains(MonsterScaler.TAG_ABILITIES)) {
				writeAbilities(entity, tl, "");
				if (!hasExplicitSelection(entity)) {
					data.remove(MonsterScaler.TAG_ABILITIES);
				}
			} else {
				refreshStaticModifiers(entity, tl);
			}
		} else if (rollMissing && enabled() && !data.contains(MonsterScaler.TAG_ABILITIES)) {
			int extra = kind == MonsterScaler.Kind.EXIMUS ? 1 : 0;
			writeAbilities(entity, tl, roll(tl, extra, entity.getRandom(),
					necroEligible));
		} else {
			refreshStaticModifiers(entity, tl);
		}
	}

	public static void discardSelection(LivingEntity entity) {
		var data = entity.getPersistentData();
		data.remove(EXPLICIT_SELECTION);
		data.remove(SCRIPT_FIXED);
		data.remove(MonsterScaler.TAG_ABILITIES);
		refreshStaticModifiers(entity, 0);
	}

	private static void writeAbilities(LivingEntity entity, int tl, String csv) {
		if (csv != null && reinforcement(entity)) csv = withoutNecro(csv);
		String old = entity.getPersistentData().getString(MonsterScaler.TAG_ABILITIES);
		entity.getPersistentData().putString(MonsterScaler.TAG_ABILITIES, csv);
		refreshStaticModifiers(entity, tl);
		if (!old.equals(csv)) {
			MinecraftForge.EVENT_BUS.post(new ThreatAbilityChangedEvent(entity,
					splitAbilities(old), splitAbilities(csv)));
		}
	}

	private static List<String> splitAbilities(String csv) {
		if (csv == null || csv.isBlank()) {
			return List.of();
		}
		List<String> out = new ArrayList<>();
		for (String part : csv.split(",")) {
			String value = part.trim().toLowerCase(java.util.Locale.ROOT);
			if (!value.isEmpty()) {
				out.add(value);
			}
		}
		return out;
	}

	/**
	 * 按 TL 区间与配置权重抽取，同一只怪不重复；extra = 卓越者的 +1。
	 * necroEligible 为 false 时，亡灵增援不进入候选池（Boss/领袖/召唤体）。
	 */
	public static String roll(int tl, int extra, RandomSource random, boolean necroEligible) {
		List<AbilityId> pool = new ArrayList<>(List.of(
				AbilityId.rollable(tl, extra > 0, necroEligible)));
		pool.removeIf(id -> id.builtIn() && TlSkillConfig.weight(id) <= 0);
		int count = Math.min(pool.size(), AbilityId.baseCountFor(tl) + extra);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < count; i++) {
			AbilityId picked = removeWeighted(pool, random);
			if (sb.length() > 0) {
				sb.append(',');
			}
			sb.append(picked.id());
		}
		return sb.toString();
	}

	private static AbilityId removeWeighted(List<AbilityId> pool, RandomSource random) {
		int total = 0;
		for (AbilityId id : pool) {
			total += Math.max(1, TlSkillConfig.weight(id));
		}
		int roll = random.nextInt(Math.max(1, total));
		for (int i = 0; i < pool.size(); i++) {
			AbilityId id = pool.get(i);
			roll -= Math.max(1, TlSkillConfig.weight(id));
			if (roll < 0) {
				pool.remove(i);
				return id;
			}
		}
		return pool.remove(pool.size() - 1);
	}

	public static void refreshStaticModifiers(LivingEntity entity, int tl) {
		AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
		AttributeInstance attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
		if (speed != null) {
			speed.removeModifier(ID_SWIFT);
		}
		boolean hadFrenzy = attack != null && attack.getModifier(ID_FRENZY) != null;
		if (attack != null) {
			attack.removeModifier(ID_STRENGTH);
			attack.removeModifier(ID_FRENZY);
		}
		if (!enabled()) {
			if (hadFrenzy) TlSignal.frenzy(entity, false);
			return;
		}
		List<AbilityId> ids = abilities(entity);
		if (speed != null && ids.contains(AbilityId.SWIFT)) {
			speed.addTransientModifier(new AttributeModifier(ID_SWIFT, MODIFIER_NAME + "/swift", number(TlSkillConfig.SWIFT_SPEED_BONUS),
					AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		if (attack != null && ids.contains(AbilityId.STRENGTH)) {
			attack.addTransientModifier(new AttributeModifier(ID_STRENGTH, MODIFIER_NAME + "/strength",
					number(TlSkillConfig.STRENGTH_ATTACK_BONUS) + number(TlSkillConfig.STRENGTH_ATTACK_BONUS_PER_TL) * tl, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		updateFrenzy(entity, hadFrenzy);
	}

	/** 狂怒：低于配置的生命线时提高攻击（乘算）；不满足则移除。 */
	private static void updateFrenzy(LivingEntity entity, boolean previouslyActive) {
		AttributeInstance attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
		if (attack == null) {
			return;
		}
		boolean active = enabled() && entity.isAlive()
				&& entity.getHealth() < entity.getMaxHealth() * number(TlSkillConfig.FRENZY_HEALTH_THRESHOLD)
				&& abilities(entity).contains(AbilityId.FRENZY);
		boolean present = attack.getModifier(ID_FRENZY) != null;
		if (active && !present) {
			attack.addTransientModifier(new AttributeModifier(ID_FRENZY, MODIFIER_NAME + "/frenzy", number(TlSkillConfig.FRENZY_ATTACK_BONUS),
					AttributeModifier.Operation.MULTIPLY_TOTAL));
		} else if (!active && present) {
			attack.removeModifier(ID_FRENZY);
		}
		// 刷新属性会先移除再写回；只按最终修正的真实边沿发消息。
		if (active != previouslyActive) TlSignal.frenzy(entity, active);
	}

	private static boolean frenzied(LivingEntity mob) {
		var attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
		return attack != null && attack.getModifier(ID_FRENZY) != null;
	}

	@SubscribeEvent
	public static void onTracking(PlayerEvent.StartTracking event) {
		if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity mob
				&& frenzied(mob)) TlSignal.resume(player, mob);
	}

	/**
	 * 记录本击的减伤前伤害（护甲 / 附魔 / 吸收之前）。
	 * LOWEST 优先级确保看到其它模组处理后的最终名义值。
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onLivingHurt(LivingHurtEvent event) {
		if (!enabled()) {
			return;
		}
		LivingEntity victim = event.getEntity();
		Entity attacker = event.getSource().getEntity();
		// 只缓存与数值化怪物相关的命中，避免无意义地记录全部环境伤害
		if (!isScaled(victim) && !(attacker instanceof LivingEntity living && isScaled(living))) {
			return;
		}
		NOMINAL.put(victim.getUUID(), new NominalHit(event.getAmount(), victim.level().getGameTime()));
	}

	private static boolean isScaled(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED);
	}

	/** 取本击减伤前伤害（同 tick 内有效）；没有记录或已过期时回退到最终伤害。 */
	private static float nominalOf(LivingEntity victim, float fallback) {
		NominalHit hit = NOMINAL.remove(victim.getUUID());
		if (hit == null) {
			return fallback;
		}
		long now = victim.level().getGameTime();
		if (Math.abs(now - hit.tick()) > 1L) {
			return fallback;
		}
		return Math.max(hit.amount(), 0.0F);
	}

	/**
	 * 命中是否已连接到攻击者：近战直击，或攻击者所属的投射物（排除投掷药水）。
	 * 箭、火球、三叉戟、潜影贝子弹、羊驼唾液、凋灵头颅等都会命中此分支。
	 */
	private static boolean isAttackConnected(DamageSource source, LivingEntity attacker) {
		Entity direct = source.getDirectEntity();
		if (direct == attacker) {
			return true;
		}
		return direct instanceof Projectile projectile
				&& !(projectile instanceof ThrownPotion)
				&& projectile.getOwner() == attacker;
	}

	@SubscribeEvent
	public static void onBurstTick(TickEvent.LevelTickEvent event) {
		if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) DeathBurst.tick(level);
	}

	@SubscribeEvent
	public static void onBurstUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) DeathBurst.clear(level);
	}

	@SubscribeEvent
	public static void onBurstStop(net.minecraftforge.event.server.ServerStoppingEvent event) {
		event.getServer().getAllLevels().forEach(DeathBurst::clear);
	}

	/** 每 200 tick 清一次无对应 LivingDamage 的残留记录（被取消的命中）。 */
	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 200 != 0) {
			return;
		}
		long now = event.getServer().overworld().getGameTime();
		NOMINAL.entrySet().removeIf(entry -> now - entry.getValue().tick() > 40L);
		THORNS_COOLDOWN.entrySet().removeIf(entry -> now - entry.getValue() > 200L);
	}

	@SubscribeEvent
	public static void onLivingDamage(LivingDamageEvent event) {
		if (!enabled()) {
			return;
		}
		LivingEntity victim = event.getEntity();
		Entity sourceEntity = event.getSource().getEntity();
		float amount = event.getAmount();
		// 先取出名义伤害：即使最终伤害被吸收盾扣成 0，比例型能力仍然生效
		float nominal = nominalOf(victim, amount);

		// —— 受害方减伤：抗火 → 坚韧 → 韧皮（追加段同样吃这几层）——
		if (has(victim, AbilityId.FIREPROOF) && event.getSource().is(DamageTypeTags.IS_FIRE)) {
			event.setAmount(0.0F);
			return;
		}
		if (amount > 0.0F && has(victim, AbilityId.TOUGHNESS)) {
			amount *= (float) (1.0D - number(TlSkillConfig.TOUGHNESS_DAMAGE_REDUCTION));
		}
		if (amount > 0.0F && has(victim, AbilityId.THICK_HIDE)
				&& event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
			amount *= (float) (1.0D - number(TlSkillConfig.THICK_HIDE_PROJECTILE_REDUCTION));
		}
		if (amount != event.getAmount()) {
			event.setAmount(amount);
		}

		int feedback = 0, layers = 0;
		// —— 攻击方触发：吸血 / 熔火 / 腐蚀（追加段不连锁）——
		if (!(event.getSource() instanceof com.summy.threat.legendary.MagneticFlight.Redirected)
                && extraDepth == 0 && nominal > 0.0F && sourceEntity instanceof LivingEntity attacker
				&& SkillHostility.eligible(attacker, victim) && isAttackConnected(event.getSource(), attacker)
				&& (!SkillHostility.enabled() || SkillHostility.hates(attacker, victim))) {
			if (has(attacker, AbilityId.LIFESTEAL)) {
				// 名义伤害回复与最大生命兜底取较高者。
				float before = attacker.getHealth();
				attacker.heal(Math.max(nominal * number(TlSkillConfig.LIFESTEAL_DAMAGE_HEAL_RATIO).floatValue(),
						attacker.getMaxHealth() * number(TlSkillConfig.LIFESTEAL_MIN_HEALTH_HEAL_RATIO).floatValue()));
				if (attacker.getHealth() > before) feedback |= TlResult.SIPHON;
			}
			if (has(attacker, AbilityId.EMBER)) {
				float ratio = (float) parameters(attacker, AbilityId.EMBER).get(DAMAGE_RATIO, number(TlSkillConfig.EMBER_DAMAGE_RATIO));
				if (damageExtra(victim, attacker.damageSources().onFire(), nominal * ratio, false,
						ThreatCategory.TL_ABILITY, AbilityId.EMBER.id())) feedback |= TlResult.MOLTEN;
			}
			if (has(attacker, AbilityId.CORROSION) && !EximusShield.isActive(victim)) {
				var change = ArmorShred.applyCorrosionHit(victim);
				layers = Math.min(3, change.stacks());
				if (layers > 0) feedback |= TlResult.ERODE | (change.renewed() ? TlResult.RENEW : 0);
			}
		}

		// —— 荆棘：TL20 反弹名义承伤的 10%，较低 TL 沿攻击表成长（追加段不连锁）——
		if (extraDepth == 0 && nominal > 0.0F && sourceEntity instanceof LivingEntity attacker
				&& SkillHostility.eligible(victim, attacker) && has(victim, AbilityId.THORNS)
				&& (!SkillHostility.enabled() || SkillHostility.hates(victim, attacker))) {
			// 按攻击者使用全局冷却，防止 SRA 高频攻击瞬间反死玩家
			long now = victim.level().getGameTime();
			if (now >= THORNS_COOLDOWN.getOrDefault(attacker.getUUID(), 0L)) {
				var params = parameters(victim, AbilityId.THORNS);
				THORNS_COOLDOWN.put(attacker.getUUID(), now + params.ticks(COOLDOWN, number(TlSkillConfig.THORNS_COOLDOWN_TICKS)));
				// 荆棘：无击退（结算前后保存 / 还原目标速度）
				int ownerTl = victim.getPersistentData().getInt(MonsterScaler.TAG_TL);
				float reflected = (float) (nominal * params.get(DAMAGE_RATIO, number(TlSkillConfig.THORNS_DAMAGE_RATIO)) * ScalingState.relativeAttackMultiplier(ownerTl));
				if (damageExtra(attacker, victim.damageSources().thorns(victim), reflected, true,
						ThreatCategory.TL_ABILITY, AbilityId.THORNS.id())) feedback |= TlResult.BRIAR;
			}
		}

		if (feedback != 0 && sourceEntity instanceof LivingEntity source) {
			TlResult.send(source, victim, feedback, layers);
		}

		// —— 亡灵增援：受击时按 TL 概率召唤普通同类——
		if (extraDepth == 0 && has(victim, AbilityId.NECRO_REINFORCEMENT)
				&& necroEligible(victim)
				&& victim.level() instanceof ServerLevel level) {
			int tl = victim.getPersistentData().getInt(MonsterScaler.TAG_TL);
			int unlock = number(TlSkillConfig.NECRO_REINFORCEMENT_UNLOCK_TL);
			if (tl >= unlock) {
				double chance = parameters(victim, AbilityId.NECRO_REINFORCEMENT).get("trigger_chance",
						Math.min(number(TlSkillConfig.NECRO_REINFORCEMENT_MAX_CHANCE),
								number(TlSkillConfig.NECRO_REINFORCEMENT_BASE_CHANCE)
										+ number(TlSkillConfig.NECRO_REINFORCEMENT_CHANCE_PER_TL) * (tl - unlock)));
				if (level.random.nextDouble() < chance) {
					summonReinforcement(victim, level);
				}
			}
		}
	}

	/** 亡灵增援只对普通/卓越者亡灵生效；Boss 与区域首领不参与。 */
	private static boolean necroEligible(LivingEntity entity) {
		if (entity.getMobType() != MobType.UNDEAD || reinforcement(entity)) {
			return false;
		}
		MonsterScaler.Kind kind = MonsterScaler.kindOf(entity);
		return kind == MonsterScaler.Kind.NORMAL || kind == MonsterScaler.Kind.EXIMUS;
	}

	private static boolean reinforcement(LivingEntity mob) {
		return mob.getPersistentData().getBoolean(REINFORCEMENT)
				|| SpawnRegion.recordedSpawnType(mob) == MobSpawnType.REINFORCEMENT;
	}

	private static String withoutNecro(String csv) {
		List<String> ids = splitAbilities(csv);
		if (!ids.contains(AbilityId.NECRO_REINFORCEMENT.id())) return csv;
		ids.removeIf(AbilityId.NECRO_REINFORCEMENT.id()::equals);
		return String.join(",", ids);
	}

	/** 只拦 ST 召唤体调用原版增援。自然僵尸与原版的同源召援仍遵循原设。 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onZombieAid(ZombieEvent.SummonAidEvent event) {
		if (event.getEntity().getPersistentData().getBoolean(REINFORCEMENT)) event.setResult(Event.Result.DENY);
	}

	@SubscribeEvent
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity victim = event.getEntity();
		if (!enabled()) {
			cleanup(victim);
			return;
		}
		if (has(victim, AbilityId.DEATH_BURST) && victim.level() instanceof ServerLevel level) {
			// 尸爆：按自身最大生命造成魔法伤害（indirect_magic 无视护甲），允许连锁
			float base = (float) (victim.getMaxHealth() * parameters(victim, AbilityId.DEATH_BURST).get(DAMAGE_RATIO, number(TlSkillConfig.DEATH_BURST_DAMAGE_RATIO)));
			DeathBurst.schedule(event, level, number(TlSkillConfig.DEATH_BURST_RADIUS), base,
					number(TlSkillConfig.DEATH_BURST_PLAYER_DAMAGE_CAP).floatValue());
		}
		cleanup(victim);
	}

	@SubscribeEvent
	public static void onLivingTick(LivingEvent.LivingTickEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide) {
			return;
		}
		ArmorShred.tick(entity);
		if (!enabled() || entity.tickCount % 10 != 0) {
			return;
		}
		CompoundTag data = entity.getPersistentData();
		if (!data.getBoolean(MonsterScaler.TAG_SCALED) || data.getString(MonsterScaler.TAG_ABILITIES).isEmpty()) {
			return;
		}
		List<AbilityId> ids = abilities(entity);
		if (ids.contains(AbilityId.REGENERATION) && entity.tickCount % 20 == 0
				&& entity.getHealth() < entity.getMaxHealth()) {
			float before = entity.getHealth();
			entity.heal(regenerationAmount(entity));
			if (entity.getHealth() > before) {
				TlResult.send(entity, entity, TlResult.SPROUT | (usesReducedRegeneration(entity) ? TlResult.WEAK : 0), 0);
			}
		}
		if (ids.contains(AbilityId.FRENZY)) {
			updateFrenzy(entity, frenzied(entity));
		}
		if (ids.contains(AbilityId.PHASE)) {
			long now = entity.level().getGameTime();
			long ready = PHASE_COOLDOWN.getOrDefault(entity.getUUID(), 0L);
			int duration = number(TlSkillConfig.PHASE_DURATION_TICKS);
			if (duration > 0 && entity.getHealth() < entity.getMaxHealth() * number(TlSkillConfig.PHASE_HEALTH_THRESHOLD)
					&& now >= ready) {
				boolean visible = !entity.isInvisible() && !entity.hasEffect(MobEffects.INVISIBILITY);
				if (entity.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, false, false, true))
						&& visible && entity.hasEffect(MobEffects.INVISIBILITY)) TlSignal.phase(entity);
				PHASE_COOLDOWN.put(entity.getUUID(), now + number(TlSkillConfig.PHASE_COOLDOWN_TICKS));
			}
		}
	}

	/** 单次再生量；供实际 tick 与开发自检共用同一事实来源。 */
	public static float regenerationAmount(LivingEntity entity) {
		double percent = usesReducedRegeneration(entity)
				? Config.REDUCED_REGENERATION_PERCENT_PER_SECOND.get()
				: Config.REGENERATION_PERCENT_PER_SECOND.get();
		return (float) (entity.getMaxHealth() * parameters(entity, AbilityId.REGENERATION).get(HEAL_PERCENT, percent) / 100.0D);
	}

	private static ScriptedSkillParameters.Values parameters(LivingEntity owner, AbilityId ability) {
		return ScriptedSkillParameters.forOwner(owner, ScriptedSkillRules.Family.TL, ability.id());
	}

	/** 低恢复名单按实体类型 ID 精确匹配，忽略大小写。 */
	private static boolean usesReducedRegeneration(LivingEntity entity) {
		if (!Config.SPEC.isLoaded()) {
			return false;
		}
		String entityId = EntityType.getKey(entity.getType()).toString();
		for (Object value : Config.REDUCED_REGENERATION_ENTITY_IDS.get()) {
			if (value instanceof String configured && configured.trim().equalsIgnoreCase(entityId)) {
				return true;
			}
		}
		return false;
	}

	/** 追加段：进清前帧、结算后不清；期间跳过攻击方链式能力。 */
	private static void damageExtra(LivingEntity target, DamageSource source, float amount, boolean suppressKnockback) {
		damageExtra(target, source, amount, suppressKnockback, null, null);
	}

	static boolean damageExtra(LivingEntity target, DamageSource source, float amount,
			boolean suppressKnockback, ThreatCategory category, String abilityId) {
		if (amount <= 0.0F || !target.isAlive()) return false;
		// 快照只围住本段 hurt，排除前后的主击。吸收或卓越盾实扣也算生效。
		float health = target.getHealth(), absorption = target.getAbsorptionAmount();
		double shield = EximusShield.isActive(target) ? EximusShield.current(target) : 0;
		extraDepth++;
		// 记录主命中留下的受击帧：若追加段被其它模组在 Attack 层取消，
		// hurt() 不会写回新帧；结算后取较大值，避免目标被后续每 tick 连击。
		int previousInvulnerableTime = target.invulnerableTime;
		try {
			Vec3 velocity = suppressKnockback ? target.getDeltaMovement() : null;
			target.invulnerableTime = 0;
			boolean landed = category == null
					? target.hurt(source, amount)
					: ThreatHitContext.call(target, source, category, abilityId,
							() -> target.hurt(source, amount));
			if (suppressKnockback && landed) {
				target.setDeltaMovement(velocity);
				target.hurtMarked = true;
			}
			return target.getHealth() < health || target.getAbsorptionAmount() < absorption
					|| (shield > 0 && EximusShield.current(target) < shield);
		} finally {
			target.invulnerableTime = Math.max(target.invulnerableTime, previousInvulnerableTime);
			extraDepth--;
		}
	}

	/** 卓越护盾获得时清除已有腐蚀，保证属性快照基线干净。 */
	public static void clearCorrosion(LivingEntity entity) {
		ArmorShred.clearCorrosion(entity);
	}

	private static void summonReinforcement(LivingEntity owner, ServerLevel level) {
		List<UUID> list = SUMMONS.computeIfAbsent(owner.getUUID(), id -> new ArrayList<>());
		list.removeIf(id -> !(level.getEntity(id) instanceof LivingEntity e) || !e.isAlive());
		if (list.size() >= number(TlSkillConfig.NECRO_REINFORCEMENT_MAX_SUMMONS)) {
			return;
		}
		EntityType<?> type = owner.getType();
		Entity created = type.create(level);
		if (!(created instanceof Mob mob)) {
			return;
		}
		Optional<BlockPos> spawnPos = findReinforcementSpawnPos(level, mob, owner);
		if (spawnPos.isEmpty()) {
			return;
		}
		float yaw = level.random.nextFloat() * 360.0F;
		BlockPos position = spawnPos.orElseThrow();
		mob.moveTo(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D, yaw, 0.0F);
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(position), MobSpawnType.MOB_SUMMONED,
				null, null);
		// finalizeSpawn 可能改变体型；按最终碰撞箱复核，必要时在原范围内另找位置。
		if (!isSafeReinforcementSpawnPos(level, mob, position)) {
			spawnPos = findReinforcementSpawnPos(level, mob, owner);
			if (spawnPos.isEmpty()) {
				return;
			}
			position = spawnPos.orElseThrow();
			mob.moveTo(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D, yaw, 0.0F);
		}
		mob.setPersistenceRequired();
		mob.getPersistentData().putBoolean(REINFORCEMENT, true);
		// 召唤体为普通同类：按 owner TL 缩放并正常抽取 TL 能力，但排除亡灵增援（不连锁）
		int ownerTl = owner.getPersistentData().contains(MonsterScaler.TAG_TL)
				? owner.getPersistentData().getInt(MonsterScaler.TAG_TL)
				: Math.max(0, ScalingState.globalTl());
		MonsterScaler.scaleNow(mob, ownerTl, MonsterScaler.Kind.NORMAL, false);
		// 只有实际进入本维度的援军才记账和绘制。入场回调可能取消或移动实体。
		if (level.addFreshEntity(mob) && level.getEntity(mob.getUUID()) == mob && mob.isAlive()) {
			list.add(mob.getUUID());
			TlSignal.arrival(owner, mob);
		}
	}

	/** 在召唤范围内抽取候选点，水平半径与服务端配置一致。 */
	private static Optional<BlockPos> findReinforcementSpawnPos(ServerLevel level, Mob mob, LivingEntity owner) {
		int centerY = BlockPos.containing(owner.getX(), owner.getY(), owner.getZ()).getY();
		return ReinforcementSpawnSearch.findCandidate(owner.getX(), centerY, owner.getZ(), number(TlSkillConfig.NECRO_REINFORCEMENT_RADIUS), level.random,
				candidate -> isSafeReinforcementSpawnPos(level, mob, candidate));
	}

	/** 使用生物注册的原版落点类型，并以实际碰撞箱排除墙内、实体重叠和未加载区块。 */
	private static boolean isSafeReinforcementSpawnPos(ServerLevel level, Mob mob, BlockPos candidate) {
		if (candidate.getY() < level.getMinBuildHeight()
				|| candidate.getY() >= level.getMaxBuildHeight()
				|| !level.hasChunkAt(candidate)
				|| !level.getWorldBorder().isWithinBounds(candidate)) {
			return false;
		}
		SpawnPlacements.Type placement = SpawnPlacements.getPlacementType(mob.getType());
		if (!placement.canSpawnAt(level, candidate, mob.getType())) {
			return false;
		}

		mob.moveTo(candidate.getX() + 0.5D, candidate.getY(), candidate.getZ() + 0.5D,
				mob.getYRot(), mob.getXRot());
		AABB box = mob.getBoundingBox();
		if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
				|| !isBoundingBoxInLoadedChunks(level, box)) {
			return false;
		}
		return level.noCollision(mob, box);
	}

	/** 检查实体盒覆盖的区块已经加载，避免寻找落点时带入新区块。 */
	private static boolean isBoundingBoxInLoadedChunks(ServerLevel level, AABB box) {
		int minChunkX = ((int) Math.floor(box.minX)) >> 4;
		int maxChunkX = ((int) Math.floor(box.maxX)) >> 4;
		int minChunkZ = ((int) Math.floor(box.minZ)) >> 4;
		int maxChunkZ = ((int) Math.floor(box.maxZ)) >> 4;
		for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				if (!level.hasChunk(chunkX, chunkZ)) {
					return false;
				}
			}
		}
		return true;
	}

	private static void cleanup(LivingEntity entity) {
		UUID id = entity.getUUID();
		ArmorShred.cleanup(entity);
		PHASE_COOLDOWN.remove(id);
		SUMMONS.remove(id);
		NOMINAL.remove(id);
		THORNS_COOLDOWN.remove(id);
	}
}
