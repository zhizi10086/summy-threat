package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionCombat;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Boss 常规能力与传奇抗性。绝对冷却存档，进行中的施法随实体离开清理。 */
public final class BossCombat {
	static final String ABILITIES = "summy_threat:boss_abilities";
	static final String STATE = "summy_threat:boss_ability_state";
	static final String RESISTANCE = "summy_threat:legendary_resistance_upgrade";
	private static final String BASE = "legendary_resistance";
	private static final String FRACTURE = "fracture_guard";
	private static final String BASTION = "distant_bastion";
	private static final String BASTION_DISABLED = "summy_threat:boss_bastion_disabled_until";
	private static final String PRESSURE_ACTIVE = "pressure_active";
	private static final UUID PRESSURE_SPEED = UUID.fromString("6f5c1a2e-b055-4a0b-9d1e-000000000001");
	private static final double SEEK_RANGE = 24.0D;
	private static final Map<LivingEntity, Cast> CASTS = new HashMap<>();

	private record Cast(BossAbilityId ability, Vec3 origin, Vec3 direction, long start, long impact,
			double damage) {
	}

	private BossCombat() {
	}

	public static boolean hasBossState(LivingEntity entity) {
		return entity.getPersistentData().contains(ABILITIES) || entity.getPersistentData().contains(RESISTANCE);
	}

	static boolean boss(LivingEntity entity) {
		return entity.level() instanceof ServerLevel && entity.isAlive()
				&& entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				&& MonsterScaler.kindOf(entity) == MonsterScaler.Kind.BOSS;
	}

	public static void refresh(LivingEntity entity) {
		if (!(entity.level() instanceof ServerLevel) || !Config.SPEC.isLoaded()) {
			return;
		}
		if (!boss(entity)) {
			if (hasBossState(entity)) {
				clear(entity);
			}
			return;
		}
		if (abilitiesEnabled()) {
			refreshPressure(entity, ensureAbilities(entity));
		} else {
			cancelCast(entity);
			setPressureSpeed(entity, 0);
		}
		if (ScalingState.enabled() && Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get()
				&& LegendaryResistance.isProtected(entity)) {
			ensureResistance(entity);
		}
	}

	@SubscribeEvent
	public static void onTick(LivingEvent.LivingTickEvent event) {
		LivingEntity owner = event.getEntity();
		if (!(owner.level() instanceof ServerLevel level) || !Config.SPEC.isLoaded()) {
			return;
		}
		if (!boss(owner)) {
			if (hasBossState(owner)) {
				clear(owner);
			}
			return;
		}
		if (ScalingState.enabled() && Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get()
				&& LegendaryResistance.isProtected(owner)
				&& !validResistance(owner.getPersistentData().getString(RESISTANCE))) {
			ensureResistance(owner);
		}
		if (!abilitiesEnabled()) {
			cancelCast(owner);
			setPressureSpeed(owner, 0);
			return;
		}
		List<BossAbilityId> selected = ensureAbilities(owner);
		refreshPressure(owner, selected);
		long now = level.getGameTime();
		Cast cast = CASTS.get(owner);
		if (cast != null) {
			if (now >= cast.impact) {
				CASTS.remove(owner);
				resolve(owner, level, cast);
			} else {
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
		CompoundTag data = owner.getPersistentData();
		CompoundTag state = data.getCompound(STATE);
		for (BossAbilityId ability : selected) {
			if (!ability.active() || !ability.ready(state, now)) {
				continue;
			}
			LivingEntity target = target(level, owner);
			if (target == null) {
				return;
			}
			if (ability == BossAbilityId.SUNDERING_RING
					&& (target.position().distanceToSqr(owner.position()) > ability.radius * ability.radius
					|| !unobstructed(level, owner, owner.getBoundingBox().getCenter(), target))) {
				continue;
			}
			var values = castValues(ability);
			Vec3 origin = switch (ability) {
				case VERDICT_RAY -> owner.getEyePosition();
				case SUNDERING_RING -> owner.position();
				default -> LegendaryActionCombat.groundProjection(target, 16.0D);
			};
			Vec3 direction = target.getBoundingBox().getCenter().subtract(origin).normalize();
			if (ability == BossAbilityId.VERDICT_RAY && (direction.lengthSqr() < 0.5D
					|| !LegendaryActionCombat.hasLineOfSight(owner, target))) {
				continue;
			}
			cast = new Cast(ability, origin, direction, now, now + values.windup().get(), values.damage().get());
			ability.startCooldown(state, now, values.cooldown().get());
			data.put(STATE, state);
			if (cast.impact == now) {
				resolve(owner, level, cast);
			} else {
				CASTS.put(owner, cast);
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
	}

	private static LivingEntity target(ServerLevel level, LivingEntity owner) {
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		double rangeSq = SEEK_RANGE * SEEK_RANGE;
		if (current != null && current.level() == level && current.distanceToSqr(owner) <= rangeSq
				&& LeaderTargeting.isTarget(owner, current)) {
			return current;
		}
		return level.getPlayers(player -> player.distanceToSqr(owner) <= rangeSq && LeaderTargeting.isTarget(owner, player))
				.stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
	}

	private static Config.BossCastValues castValues(BossAbilityId ability) {
		return switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY;
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK;
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING;
			default -> throw new IllegalArgumentException(ability.id);
		};
	}

	private static BlockHitResult clipRay(LivingEntity owner, Cast cast) {
		Vec3 end = cast.origin.add(cast.direction.scale(cast.ability.radius));
		return owner.level().clip(new ClipContext(cast.origin, end,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
	}

	private static boolean unobstructed(ServerLevel level, LivingEntity owner, Vec3 center, LivingEntity target) {
		return level.clip(new ClipContext(center, target.getBoundingBox().getCenter(),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase) {
		Vec3 offset = cast.ability == BossAbilityId.VERDICT_RAY
				? clipRay(owner, cast).getLocation().subtract(cast.origin) : Vec3.ZERO;
		showCast(owner, cast, now, phase, offset);
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase, Vec3 offset) {
		float progress = (float) (now - cast.start) / Math.max(1L, cast.impact - cast.start);
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "cast",
				ThreatVisualEntity.PRIMARY, phase, cast.origin, (float) cast.ability.radius,
				Math.min(1.0F, progress), 1.0F, 0, offset, phase == ThreatVisualEntity.IMPACT ? 5 : 2);
	}

	private static void resolve(LivingEntity owner, ServerLevel level, Cast cast) {
		boolean ray = cast.ability == BossAbilityId.VERDICT_RAY;
		boolean ring = cast.ability == BossAbilityId.SUNDERING_RING;
		BlockHitResult block = ray ? clipRay(owner, cast) : null;
		Vec3 end = block != null ? block.getLocation() : cast.origin;
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT, end.subtract(cast.origin));
		if (block != null && block.getType() == HitResult.Type.BLOCK) {
			SkillVisuals.rayBlockBurst(level, end.relative(block.getDirection(), 0.08D));
		}
		AABB area = new AABB(cast.origin, end).inflate(ray ? 0.75D : cast.ability.radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				entity -> LeaderTargeting.isTarget(owner, entity))) {
			if (!owner.isAlive() || !abilitiesEnabled()) {
				return;
			}
			boolean inRange = ray ? BossCombatRules.inRay(target.getBoundingBox().getCenter(), cast.origin, end)
					: target.position().distanceToSqr(cast.origin) <= cast.ability.radius * cast.ability.radius;
			if (inRange && (!ring || unobstructed(level, owner, cast.origin.add(0, owner.getBbHeight() * 0.5D, 0), target))) {
				boolean hit = LegendaryActionCombat.hitBossAbility(owner, target, cast.ability.id,
						ray || ring ? LegendaryActionCombat.DamageKind.INDIRECT_MAGIC : LegendaryActionCombat.DamageKind.MOB_ATTACK,
						cast.damage);
				if (ring && hit && target.isAlive() && owner.isAlive() && abilitiesEnabled()) {
					LegendaryActionCombat.push(target, cast.origin, Config.BOSS_SUNDERING_PUSH.get(),
							Config.BOSS_SUNDERING_LIFT.get(), cast.ability.id, level.getGameTime() + 20);
				}
			}
		}
	}

	public static float reduceDamage(LivingEntity entity, DamageSource source, float amount) {
		if (amount <= 0.0F || !Config.SPEC.isLoaded() || !ScalingState.enabled() || !hasBossState(entity) || !boss(entity)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return amount;
		}
		var data = entity.getPersistentData();
		List<BossAbilityId> selected = BossAbilityId.decode(data.getString(ABILITIES));
		double regular = 0.0D;
		if (abilitiesEnabled() && selected != null) {
			if (selected.contains(BossAbilityId.SPELL_EATER)
					&& (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))) {
				regular = Config.BOSS_SPELL_EATER_REDUCTION.get();
			}
			if (selected.contains(BossAbilityId.UNYIELDING_PRESSURE) && isPressured(entity)) {
				regular = Math.max(regular, Config.BOSS_PRESSURE_REDUCTION.get());
			}
		}
		boolean fracture = FRACTURE.equals(data.getString(RESISTANCE)) && upgradesEnabled(entity);
		double bastion = tracksBastion(entity) && source.getEntity() instanceof LivingEntity attacker
				&& BossCombatRules.distantBastion(entity.distanceToSqr(attacker), entity.level().getGameTime(),
						data.getLong(BASTION_DISABLED)) ? Config.BOSS_BASTION_REDUCTION.get() : 0.0D;
		if (regular == 0.0D && bastion == 0.0D && !fracture) {
			return amount;
		}
		return BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(), regular,
				Config.BOSS_COMBINED_REDUCTION_CAP.get(), Config.BOSS_FRACTURE_THRESHOLD.get(),
				fracture ? Config.BOSS_FRACTURE_REDUCTION.get() : 0.0D, bastion);
	}

	private static boolean upgradesEnabled(LivingEntity entity) {
		return Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get() && LegendaryResistance.isProtected(entity);
	}

	public static boolean tracksBastion(LivingEntity entity) {
		return BASTION.equals(entity.getPersistentData().getString(RESISTANCE))
				&& boss(entity) && Config.SPEC.isLoaded() && ScalingState.enabled() && upgradesEnabled(entity);
	}

	public static void onSettledDamage(LivingEntity entity, DamageSource source) {
		if (tracksBastion(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& source.getEntity() instanceof LivingEntity attacker && attacker == source.getDirectEntity()
				&& attacker.distanceToSqr(entity) <= 36.0D && ThreatHitContext.current(entity, source) == null
				&& (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
					|| source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
			entity.getPersistentData().putLong(BASTION_DISABLED,
					entity.level().getGameTime() + Config.BOSS_BASTION_DISABLE.get());
		}
	}

	private static boolean isPressured(LivingEntity owner) {
		return BossCombatRules.pressured(owner.getPersistentData().getCompound(STATE).getBoolean(PRESSURE_ACTIVE),
				owner.getHealth(), owner.getMaxHealth(), Config.BOSS_PRESSURE_ENTER.get(), Config.BOSS_PRESSURE_EXIT.get());
	}

	private static void refreshPressure(LivingEntity owner, List<BossAbilityId> selected) {
		if (!selected.contains(BossAbilityId.UNYIELDING_PRESSURE)) {
			return;
		}
		var data = owner.getPersistentData();
		var state = data.getCompound(STATE);
		boolean active = isPressured(owner);
		if (active) {
			state.putBoolean(PRESSURE_ACTIVE, true);
			data.put(STATE, state);
		} else {
			state.remove(PRESSURE_ACTIVE);
		}
		setPressureSpeed(owner, active ? Config.BOSS_PRESSURE_SPEED.get() - 1.0D : 0.0D);
	}

	private static void setPressureSpeed(LivingEntity owner, double amount) {
		var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		var current = speed.getModifier(PRESSURE_SPEED);
		if (current != null && (amount == 0.0D || current.getAmount() != amount)) {
			speed.removeModifier(PRESSURE_SPEED);
			current = null;
		}
		if (amount > 0.0D && current == null) {
			speed.addTransientModifier(new AttributeModifier(PRESSURE_SPEED, "Summy Threat 不屈威压",
					amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
	}

	private static boolean abilitiesEnabled() {
		return ScalingState.enabled() && Config.BOSS_ABILITIES_ENABLED.get();
	}

	private static List<BossAbilityId> ensureAbilities(LivingEntity owner) {
		var data = owner.getPersistentData();
		if (data.contains(ABILITIES, Tag.TAG_STRING)) {
			var selected = BossAbilityId.decode(data.getString(ABILITIES));
			if (selected != null && (selected.isEmpty() || selected.size() == 3
					|| data.getCompound(STATE).getBoolean("partial_selection"))) {
				return selected;
			}
			SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的常规能力标签异常，重新抽取", owner.getUUID());
		}
		return rollAbilities(owner);
	}

	static List<BossAbilityId> rollAbilities(LivingEntity owner) {
		var pool = new ArrayList<>(List.of(BossAbilityId.values()));
		pool.removeIf(ability -> weight(ability) <= 0.0D);
		var selected = new ArrayList<BossAbilityId>();
		while (!pool.isEmpty() && selected.size() < 3) {
			double pick = owner.getRandom().nextDouble() * pool.stream().mapToDouble(BossCombat::weight).sum();
			int index = 0;
			while (index < pool.size() - 1 && (pick -= weight(pool.get(index))) >= 0.0D) {
				index++;
			}
			selected.add(pool.remove(index));
		}
		if (selected.size() < 3) {
			SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的可用常规能力不足 3 项：{}", owner.getUUID(), selected);
		}
		setAbilities(owner, selected);
		if (!selected.isEmpty() && selected.size() < 3) {
			var state = new CompoundTag();
			state.putBoolean("partial_selection", true);
			owner.getPersistentData().put(STATE, state);
		}
		return selected;
	}

	private static double weight(BossAbilityId ability) {
		return switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY.weight().get();
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK.weight().get();
			case SPELL_EATER -> Config.BOSS_SPELL_EATER_WEIGHT.get();
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING.weight().get();
			case UNYIELDING_PRESSURE -> Config.BOSS_PRESSURE_WEIGHT.get();
		};
	}

	static void setAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(STATE);
		owner.getPersistentData().putString(ABILITIES, String.join(",", selected.stream().map(ability -> ability.id).toList()));
	}

	private static void ensureResistance(LivingEntity owner) {
		String selected = owner.getPersistentData().getString(RESISTANCE);
		if (!validResistance(selected)) {
			if (owner.getPersistentData().contains(RESISTANCE)) {
				SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的传奇抗性标签异常，重新抽取", owner.getUUID());
			}
			rollResistance(owner);
		}
	}

	static boolean validResistance(String id) {
		return BASE.equals(id) || FRACTURE.equals(id) || BASTION.equals(id);
	}

	static String rollResistance(LivingEntity owner) {
		double basic = Config.BOSS_RESISTANCE_BASE_WEIGHT.get();
		double fracture = Config.BOSS_FRACTURE_GUARD_WEIGHT.get();
		double bastion = Config.BOSS_BASTION_WEIGHT.get();
		double pick = owner.getRandom().nextDouble() * (basic + fracture + bastion);
		String selected = pick < basic ? BASE : pick < basic + fracture ? FRACTURE : bastion > 0 ? BASTION : BASE;
		setResistance(owner, selected);
		return selected;
	}

	static void setResistance(LivingEntity owner, String id) {
		owner.getPersistentData().putString(RESISTANCE, id == null ? BASE : id);
		owner.getPersistentData().remove(BASTION_DISABLED);
	}

	private static void cancelCast(LivingEntity owner) {
		CASTS.remove(owner);
		for (BossAbilityId ability : BossAbilityId.values()) {
			if (ability.active()) {
				SkillVisuals.clear(owner, ability.id);
			}
		}
	}

	private static void clear(LivingEntity owner) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(ABILITIES);
		owner.getPersistentData().remove(STATE);
		owner.getPersistentData().remove(RESISTANCE);
		owner.getPersistentData().remove(BASTION_DISABLED);
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
			// 代理由 SkillVisuals 在区块遍历完成后清理。绝对冷却随实体保存。
			CASTS.remove(living);
		}
	}

	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onDeath(LivingDeathEvent event) {
		if (!event.isCanceled() && !event.getEntity().level().isClientSide() && hasBossState(event.getEntity())) {
			clear(event.getEntity());
		}
	}

	@SubscribeEvent
	public static void onStop(ServerStoppedEvent event) {
		CASTS.clear();
	}
}
