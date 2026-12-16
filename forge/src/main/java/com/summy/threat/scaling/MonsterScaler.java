package com.summy.threat.scaling;

import com.summy.threat.combat.CataclysmLeaderRules;
import com.summy.threat.combat.ThreatGrowth;

import com.summy.threat.Config;
import com.summy.threat.compat.TwilightBossOrigin;
import com.summy.threat.SummyThreat;
import com.summy.threat.compat.IceAndFireRoles;
import com.summy.threat.ability.AbilityEffects;
import com.summy.threat.ability.AbilityTexts;
import com.summy.threat.api.event.ThreatArchetypeChangedEvent;
import com.summy.threat.api.event.ThreatScalePostEvent;
import com.summy.threat.api.event.ThreatScalePreEvent;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.leader.LeaderAbilityState;
import com.summy.threat.leader.LeaderAbilityTexts;
import com.summy.threat.leader.LeaderActiveEffects;
import com.summy.threat.leader.LeaderAuraEffects;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionState;
import com.summy.threat.mixin.LivingHealthAccessor;
import com.summy.threat.pcf.CdfManager;
import com.summy.threat.pcf.PcfManager;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.pcf.TlSelector;
import com.summy.threat.potion.QuietDomain;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * 怪物侧数值管线：按 TL 与档位给怪物写属性（护甲 / 韧性 / 生命 / 攻击 / 移速）。
 *
 * <p>口径见交接文档 §4 / §5.3 / §5.4 / §5.6 / §7 / §8；本类只做数值，不做能力与刷新。
 * 受影响的是"敌对生物"（{@link Enemy}）与末影龙；写入用 transient modifier，便于整体回收。
 * 跨存档时这些运行期修正会丢失，所以另用**会话令牌**（{@code summy_threat:session}）区分
 * "本会话已数值化"与"跨存档残留"：残留实体重新载入时按存档 TL 补一次重缩放。
 */
public final class MonsterScaler {
	/** 已经被本模组数值化过的标记（防重复叠加） */
	public static final String TAG_SCALED = "summy_threat:scaled";
	/** 该实体的 TL（计量与显示用） */
	public static final String TAG_TL = "summy_threat:tl";
	private static final String REQUESTED_TL = "summy_threat:requested_tl";
	/** 生成时最终使用的攻击倍率；供不走 ATTACK_DAMAGE 的硬编码 Boss 伤害继承。 */
	public static final String TAG_HARDCODED_ATTACK_MULTIPLIER =
			"summy_threat:hardcoded_attack_multiplier";
	/** 卓越者标记（本轮只由命令强制） */
	public static final String TAG_EXIMUS = "summy_threat:eximus";
	/** 区域首领标记（本轮只由命令强制） */
	public static final String TAG_LEADER = "summy_threat:leader";
	/** Boss 分类标记：KJS / 命令显式缩放后跨存档保留 */
	public static final String TAG_BOSS = "summy_threat:boss";
	/** 自动结构首领标记：区分手动首领与结构选举结果。 */
	static final String TAG_QUIET_SPAWN = "summy_threat:quiet_spawn";
	public static final String TAG_FIXED_LEADER = "summy_threat:fixed_leader";
	/** 待应用的首领候选及选定 TL。 */
	public static final String TAG_LEADER_PENDING = "summy_threat:leader_pending";
	public static final String TAG_LEADER_PENDING_TL = "summy_threat:leader_pending_tl";
	public static final String TAG_LEADER_STRUCTURE = "summy_threat:leader_structure";
	public static final String TAG_MANUAL_LEADER = "summy_threat:manual_leader";
	/** 区域首领的 PCF（生命公式用，默认 20） */
	public static final String TAG_PCF = "summy_threat:pcf";
	/** 会话令牌：与当前服务端会话比对，用于识别跨存档残留实体 */
	private static final String TAG_PERSISTENT_ATTRIBUTES = "summy_threat:persistent_attributes";
	public static final String TAG_SESSION = "summy_threat:session";
	/** 能力名列表（能力系统落地后写入；Jade 提示框读取显示） */
	public static final String TAG_ABILITIES = "summy_threat:abilities";
	/** 卓越者专属原型 id（flame / frost / poison / storm / shock / guardian / vampire / magnet）。 */
	public static final String TAG_ARCHETYPE = "summy_threat:archetype";
	private static final String EXPLICIT_ARCHETYPE = "summy_threat:explicit_archetype";

	/** 默认 PCF：正式 PCF 系统落地前，区域首领用 20 档 */
	public static final double DEFAULT_PCF = 20.0D;

	/** 当前会话令牌（开服时换发）；0 = 尚未开服 */
	private static long sessionToken;
	private static final String PRESET = "summy_threat:no_mercy";
	private static final String PARTY = "summy_threat:no_mercy_party";

	public static int participants(LivingEntity entity) {
		return Math.max(1, entity.getPersistentData().getInt(PARTY));
	}

	private static boolean syncPreset(CompoundTag data, int tl) {
		String next = ScalingState.noMercy(tl) ? ScalingState.preset().name() : "";
		if (next.equals(data.getString(PRESET))) return false;
		if (next.isEmpty()) data.remove(PRESET);
		else data.putString(PRESET, next);
		data.remove(PARTY);
		return true;
	}

	private static final UUID ID_ARMOR = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000001");
	private static final UUID ID_TOUGHNESS = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000002");
	private static final UUID ID_HEALTH = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000003");
	private static final UUID ID_CATACLYSM_HEALTH = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000022");
	private static final UUID ID_ATTACK = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000004");
	private static final UUID ID_SPEED = UUID.fromString("6f5c1a2e-0007-4a0b-9d1e-000000000005");

	private static final String MODIFIER_NAME = "summy_threat:scaling";
	/** 原版领队僵尸的 MAX_HEALTH modifier 名称（只剥离生命，保留 spawn_reinforcements）。 */
	private static final String VANILLA_LEADER_HEALTH_MODIFIER = "Leader zombie bonus";

	/** 类别：普通 / 卓越者 / 区域首领 / Boss */
	public enum Kind { NORMAL, EXIMUS, LEADER, BOSS }

	private static final String TAG_CATACLYSM_ATTACK_PROGRESS = "summy_threat:cataclysm_attack_progress";

	private MonsterScaler() {
	}

	/** 开服换发会话令牌：此后 join 的实体与本会话绑定；令牌不同的旧实体视为跨存档残留 */
	@SubscribeEvent
	public static void onServerAboutToStart(ServerAboutToStartEvent event) {
		sessionToken = System.nanoTime();
		com.summy.threat.compat.kubejs.ThreatRuleReload.applyPending();
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		NoMercyCombat.clear();
		com.summy.threat.attribute.AttributeCaps.restoreAttack();
		ScriptedThreatRules.reset();
	}

	/** 重载后只重新应用命中脚本的已加载实体；卸载实体在下次加入时恢复。 */
	public static void refreshScriptedRules(MinecraftServer server) {
		ScriptedMobScaling.refreshLoaded(server);
	}

	public static boolean tracksScriptedSpawnSource(LivingEntity entity) {
		return ScriptedMobScaling.tracksSource(entity);
	}

	public static boolean hasScriptedClassification(LivingEntity entity, MobSpawnType source) {
		return ScriptedMobScaling.replacesClassification(entity, source);
	}

	/** 统一写入区域首领待应用身份；结构候选和手动生成共用。 */
	public static void markLeaderCandidate(LivingEntity entity, int tl, boolean manual) {
		if (!allowsAdvancedRoles(entity)) {
			return;
		}
		CompoundTag data = entity.getPersistentData();
		data.putBoolean(TAG_LEADER, true);
		data.putBoolean(TAG_LEADER_PENDING, true);
		data.putInt(TAG_LEADER_PENDING_TL, tl);
		data.putBoolean(TAG_MANUAL_LEADER, manual);
		data.remove(TAG_BOSS);
	}

	/** 清除尚未应用的候选状态；需要时可一并移除已经写入的首领身份。 */
	public static void clearLeaderCandidate(LivingEntity entity, boolean clearLeader) {
		CompoundTag data = entity.getPersistentData();
		data.remove(TAG_LEADER_PENDING);
		data.remove(TAG_LEADER_PENDING_TL);
		if (clearLeader) {
			data.remove(TAG_LEADER);
			data.remove(TAG_FIXED_LEADER);
			data.remove(TAG_MANUAL_LEADER);
		}
	}

	/** 实体加入世界：自然刷怪与命令召唤都会经过这里 */
	@SubscribeEvent
	public static void onEntityJoin(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		if (!(event.getEntity() instanceof Mob mob)) {
			return;
		}
		ServerLevel level = (ServerLevel) event.getLevel();
		boolean quietSpawn = !event.loadedFromDisk() && !mob.getPersistentData().getBoolean(TAG_SCALED)
				&& QuietDomain.blocksAutomatic(level, mob);
		if (quietSpawn && !ScriptedThreatRules.active().isEmpty()) {
			mob.getPersistentData().putBoolean(TAG_QUIET_SPAWN, true);
		}
		if (ScriptedMobScaling.apply(mob, level, event.loadedFromDisk(), null, null, true, -1.0F)
				!= ScriptedMobScaling.Result.UNHANDLED) {
			auditJoin(mob, level);
			return;
		}
		MobParticipation participation = MobParticipation.forEntity(mob);
		if (participation == MobParticipation.NATIVE) {
			clearRestrictedScaling(mob, true);
			return;
		}
		if (!isScalable(mob)) {
			return;
		}
		CompoundTag data = mob.getPersistentData();
		if (participation == MobParticipation.ORDINARY && hasAdvancedState(data)) {
			int savedTl = requestedLevel(data);
			boolean hadScaling = data.getBoolean(TAG_SCALED);
			float healthFraction = clearRestrictedScaling(mob, false);
			if (ScalingState.enabled() && mob.isAlive()) {
				int tl = hadScaling ? savedTl : selectJoinTl(level, mob, Kind.NORMAL, event.loadedFromDisk());
				scaleNow(mob, tl, Kind.NORMAL, true, healthFraction);
			}
			auditJoin(mob, level);
			return;
		}
		if (data.getBoolean(TAG_SCALED)) {
			if (event.loadedFromDisk() || data.getLong(TAG_SESSION) != sessionToken) {
				restoreScaled(mob);
			}
			auditJoin(mob, (ServerLevel) event.getLevel());
			return;
		}
		if (!ScalingState.enabled()) {
			// 原版领队僵尸只抬最大生命、不回满当前生命；即使我们未接管 TL，也补一次当前生命。
			if (!event.loadedFromDisk() && hasVanillaLeaderHealthBonus(mob)) {
				mob.setHealth(mob.getMaxHealth());
			}
			// 自检审计：TL 关闭时也记录最终分类，便于 /summon 等命令样本核对；
			// 此时 tl=0、abilities 为空，不代表实体被数值化。
			auditJoin(mob, (ServerLevel) event.getLevel());
			return;
		}
		Kind kind = kindOf(mob);
		if (event.loadedFromDisk() && MobParticipation.preservesHealthOnFirstLoad(mob)) {
			// 安装 Fk 或恢复 TL 后首次接管旧实体时，保留已经损失的生命。
			if (mob.isAlive()) {
				scaleNow(mob, TlSelector.selectExisting(level, mob, kind), kind, true, healthFraction(mob));
			}
		} else {
			if (quietSpawn) {
				// 静域已选定 TL0，不能把这个自动值当成指令传入并再次套用脚本。
				applyScaling(mob, 0, kind, true, -1.0F, null);
			} else {
				int tl = TwilightBossOrigin.knightEncounterTl(level, mob, () -> selectJoinTl(level, mob, kind, event.loadedFromDisk()));
				scaleNow(mob, tl, kind);
			}
		}
		auditJoin(mob, level);
	}

	static int selectJoinTl(ServerLevel level, LivingEntity mob, Kind kind, boolean fromDisk) {
		return fromDisk ? TlSelector.selectExisting(level, mob, kind) : TlSelector.select(level, mob, kind);
	}

	private static void auditJoin(Mob mob, ServerLevel level) {
		if (!SpawnAudit.recording()) {
			return;
		}
		Kind kind = kindOf(mob);
		int tl = mob.getPersistentData().getInt(TAG_TL);
		String region = SpawnRegion.forEntity(level, mob).id();
		SpawnAudit.recordJoin(mob, kind, tl,
				PcfManager.selectedPcf(level, mob.position(), kind),
				CdfManager.current(level, mob.blockPosition()),
				region, mob.getPersistentData().getString(TAG_ABILITIES),
				mob.getPersistentData().getString(TAG_ARCHETYPE));
	}

	/** 是否属于"敌对生物"（含史莱姆等 Enemy 接口实现）或末影龙 */
	public static boolean isScalable(LivingEntity entity) {
		return !isNativeOnly(entity) && (isScalableByDefault(entity) || ScriptedMobScaling.forcedParticipation(entity));
	}

	static boolean isScalableByDefault(LivingEntity entity) {
		MobParticipation participation = MobParticipation.forEntity(entity);
		return participation != MobParticipation.NATIVE && (participation == MobParticipation.ORDINARY
				|| entity instanceof Enemy || entity instanceof EnderDragon
				|| entity.getPersistentData().getBoolean(TAG_BOSS) || isAutoModBoss(entity));
	}

	/** 判定类别（实体类型 + 命令打的标记） */
	public static Kind kindOf(LivingEntity entity) {
		if (!allowsAdvancedRoles(entity) || isSpawnerSource(entity)) return Kind.NORMAL;
		Kind scripted = ScriptedMobScaling.storedKind(entity);
		return scripted != null ? scripted : defaultKind(entity);
	}

	static Kind defaultKind(LivingEntity entity) {
		if (MobParticipation.forEntity(entity) != MobParticipation.ADVANCED || isSpawnerSource(entity)) {
			return Kind.NORMAL;
		}
		if (entity instanceof Warden || entity instanceof EnderDragon || entity instanceof WitherBoss) {
			return Kind.BOSS;
		}
		if (entity.getPersistentData().getBoolean(TAG_BOSS) || isAutoModBoss(entity)) {
			return Kind.BOSS;
		}
		if (entity.getPersistentData().getBoolean(TAG_LEADER)) {
			return Kind.LEADER;
		}
		if (entity.getPersistentData().getBoolean(TAG_EXIMUS)) {
			return Kind.EXIMUS;
		}
		return Kind.NORMAL;
	}

	static Kind defaultDragonKind(LivingEntity entity) {
		return MobParticipation.forEntity(entity) == MobParticipation.ADVANCED && isAutoModBoss(entity) ? Kind.BOSS : Kind.NORMAL;
	}

	/** 供自然卓越者刷新排除自动识别的 Mod Boss。 */
	public static boolean isBoss(LivingEntity entity) {
		return kindOf(entity) == Kind.BOSS;
	}

	public static boolean isNativeOnly(LivingEntity entity) {
		return ScriptedMobScaling.participation(entity) == MobParticipation.NATIVE;
	}

	public static boolean allowsAdvancedRoles(LivingEntity entity) {
		return ScriptedMobScaling.participation(entity) == MobParticipation.ADVANCED;
	}

	/** 冰火龙入场后仍可长大或改认主人：TL0 保留原生剩余血量，强化后保留比例。 */
	public static void refreshIceAndFireDragon(LivingEntity entity, float previousHealthFraction) {
		if (!IceAndFireRoles.canRefresh(entity) || !(entity.level() instanceof ServerLevel level)
				|| !Float.isFinite(previousHealthFraction)) {
			return;
		}
		if (ScriptedMobScaling.apply(entity, level, true, null, null, true, previousHealthFraction)
				!= ScriptedMobScaling.Result.UNHANDLED) return;
		var data = entity.getPersistentData();
		boolean wasScaled = data.getBoolean(TAG_SCALED);
		int storedTl = requestedLevel(data);
		MobParticipation participation = MobParticipation.forEntity(entity);
		if (participation == MobParticipation.NATIVE) {
			if (wasScaled) {
				clearRestrictedScaling(entity, true);
				if (storedTl > 0) {
					restoreHealthFraction(entity, previousHealthFraction);
				}
			}
			return;
		}
		if (ScalingState.enabled()) {
			Kind kind = kindOf(entity);
			int tl = wasScaled ? storedTl : TlSelector.selectExisting(level, entity, kind);
			scaleNow(entity, tl, kind, true, tl == 0 ? healthFraction(entity) : previousHealthFraction);
		}
	}

	private static boolean isAutoModBoss(LivingEntity entity) {
		return Config.SPEC.isLoaded() && Config.AUTO_CALCULATE_MOD_BOSS.get()
				&& PcfManager.isConfiguredBossId(net.minecraft.world.entity.EntityType.getKey(entity.getType()).toString());
	}

	/** 立即按当前全局 TL 数值化（命令调用；自然刷怪由 onEntityJoin 调用） */
	public static boolean scaleNow(LivingEntity entity, int tl) {
		return scaleNow(entity, tl, kindOf(entity));
	}

	public static boolean scaleNow(LivingEntity entity, int tl, Kind kind) {
		return scaleNow(entity, tl, kind, true);
	}

	/**
	 * @param allowNecro 是否允许亡灵增援进入能力池；召唤体传 false，避免代际连锁。
	 */
	public static boolean scaleNow(LivingEntity entity, int tl, Kind kind, boolean allowNecro) {
		return scaleNow(entity, tl, kind, allowNecro, -1.0F);
	}

	private static boolean scaleNow(LivingEntity entity, int tl, Kind kind, boolean allowNecro, float savedHealthFraction) {
		if (entity.level() instanceof ServerLevel level) {
			var scripted = ScriptedMobScaling.apply(entity, level, entity.isAddedToWorld(), tl, kind, allowNecro, savedHealthFraction);
			if (scripted != ScriptedMobScaling.Result.UNHANDLED) return scripted == ScriptedMobScaling.Result.SCALED;
		}
		return applyScaling(entity, tl, kind, allowNecro, savedHealthFraction, null);
	}

	static boolean applyScaling(LivingEntity entity, int tl, Kind kind, boolean allowNecro, float savedHealthFraction,
			ScriptedMobScaling.Override override) {
		MobParticipation participation = override != null && override.forceParticipation()
				? MobParticipation.ADVANCED : MobParticipation.forEntity(entity);
		if (participation == MobParticipation.NATIVE
				|| participation == MobParticipation.ORDINARY && kind != Kind.NORMAL) {
			return false;
		}
		int requested = Math.max(0, Math.min(ThreatLevelTables.LIMIT, tl));
		tl = ScalingState.clampTl(requested);
		CompoundTag forcedData = entity.getPersistentData();
		boolean forcedFixedLeader = isFixedLeaderType(entity)
				&& forcedData.getBoolean(TAG_LEADER_PENDING);
		if (kind == Kind.LEADER && tl < 10) {
			return false;
		}
		if (isSpawnerSource(entity) && kind != Kind.NORMAL) {
			return false;
		}
		ThreatScalePreEvent pre = new ThreatScalePreEvent(entity, tl, kind);
		MinecraftForge.EVENT_BUS.post(pre);
		if (pre.isCanceled()) {
			return false;
		}
		if ((override == null || !override.lockTl()) && pre.getTl() != tl
				&& pre.getTl() >= 0 && pre.getTl() <= ScalingState.maxTl()) requested = tl = pre.getTl();
		if (override == null || !override.lockKind()) kind = pre.getKind();
		if (forcedFixedLeader && kind != Kind.BOSS && (override == null || !override.lockKind())) {
			kind = Kind.LEADER;
		}
		if (participation == MobParticipation.ORDINARY || isSpawnerSource(entity)) {
			kind = Kind.NORMAL;
		}
		if (kind == Kind.LEADER && tl < 10) {
			return false;
		}
		if (override != null && forcedData.getBoolean(TAG_SCALED) && kindOf(entity) != kind) {
			clearRestrictedScaling(entity, false);
		}
		// 原版领队的 MAX_HEALTH 是 MULTIPLY_TOTAL；不剥离会与 M/E/首领倍率相乘（2–5 倍污染）
		stripVanillaLeaderHealthBonus(entity);
		boolean alreadyScaled = forcedData.getBoolean(TAG_SCALED);
		float previousHealth = entity.getHealth();
		syncPreset(forcedData, tl);
		var scriptedValues = override == null || override.state() == null ? ScriptedThreatRules.Values.EMPTY
				: resolveValues(entity, override.rule(), kind, tl);
		ScalingValues values = applyBaseAttributes(entity, kind, tl, false, scriptedValues);

		CompoundTag data = entity.getPersistentData();
		data.putBoolean(TAG_SCALED, true);
		data.putBoolean(TAG_BOSS, kind == Kind.BOSS);
		data.putBoolean(TAG_LEADER, kind == Kind.LEADER);
		data.putBoolean(TAG_EXIMUS, kind == Kind.EXIMUS);
		storeLevel(data, requested, tl);
		if (override != null) ScriptedMobScaling.recordApplied(entity, override, kind, scriptedValues.health().value() != null);
		refreshCataclysmBossHealth(entity);
		if (savedHealthFraction >= 0.0F) {
			restoreHealthFraction(entity, savedHealthFraction);
		} else {
			entity.setHealth(alreadyScaled ? previousHealth : entity.getMaxHealth());
		}
		if (kind != Kind.LEADER) {
			data.remove(TAG_FIXED_LEADER);
			data.remove(TAG_MANUAL_LEADER);
		}
		data.putDouble(TAG_HARDCODED_ATTACK_MULTIPLIER, values.attackMultiplier());
		if (usesCataclysmAttackCurve(entity, kind)) {
			data.putDouble(TAG_CATACLYSM_ATTACK_PROGRESS, cataclysmAttackProgressFor(tl));
		} else {
			data.remove(TAG_CATACLYSM_ATTACK_PROGRESS);
		}
		data.putBoolean(TAG_PERSISTENT_ATTRIBUTES, true);
		data.putLong(TAG_SESSION, sessionToken);
		refreshArchetype(entity, kind, true);

		// 自然抽取按身份分池，只有指令或脚本指定的技能可以跨池。
		if (kind == Kind.LEADER) {
			if (!isFixedLeaderType(entity)) {
				data.remove(TAG_FIXED_LEADER);
			}
			LeaderAbilityState.ensure(entity, Math.max(10, tl));
		}
		AbilityEffects.refreshForRole(entity, kind, tl, true, allowNecro);

		// 卓越者核心机制：卓越护盾（新刷满盾；残留按剩余比例保留）
		EximusShield.refresh(entity, tl, kind == Kind.EXIMUS);
		LegendaryResistance.refresh(entity);
		com.summy.threat.boss.BossCombat.refresh(entity);
		if (ScalingState.enabled()) {
			LegendaryActionState.refresh(entity);
		}

		if (kind != Kind.NORMAL) {
			SummyThreat.LOGGER.info("[Summy Threat] 数值化 {}（{}，TL {}）：护甲 {} / 韧性 {}，生命 ×{}，攻击 ×{}，卓越护盾 {}，能力 {}",
					entity.getName().getString(), kind, tl, round(values.armor()), round(values.toughness()),
					round(values.healthMultiplier()), round(values.attackMultiplier()),
					kind == Kind.EXIMUS
							? round(EximusShield.current(entity)) + " / " + round(EximusShield.max(entity)) : "无",
					data.getString(TAG_ABILITIES).isEmpty() ? "无" : data.getString(TAG_ABILITIES));
		}
		MinecraftForge.EVENT_BUS.post(new ThreatScalePostEvent(entity, tl, kind,
				values.healthMultiplier(), values.attackMultiplier()));
		return true;
	}

	private static final String SAVED_MAXIMUM = "summy_threat:no_mercy_saved_max";

	/** 离线降档后，原版读取 Health 时就可能按新上限截断，入场时已无法反推原比例。 */
	public static void savePresetMaximum(LivingEntity entity, CompoundTag tag) {
		if (entity instanceof Mob && entity.getPersistentData().contains(PRESET)) {
			tag.putFloat(SAVED_MAXIMUM, entity.getMaxHealth());
		}
	}

	public static void restorePresetFraction(LivingEntity entity, CompoundTag tag) {
		if (!tag.contains(SAVED_MAXIMUM, 99) || !entity.getPersistentData().contains(PRESET)) return;
		float savedMax = tag.getFloat(SAVED_MAXIMUM);
		float savedHealth = tag.getFloat("Health");
		if (savedMax > entity.getMaxHealth() && Float.isFinite(savedMax) && Float.isFinite(savedHealth)) {
			restoreHealthFraction(entity, savedHealth / savedMax);
		}
	}

	/** 旧存档需要先恢复属性上限，再按原始存档值还原血量。 */
	public static void restoreLegacyAttributes(LivingEntity entity, float savedHealth) {
		CompoundTag data = entity.getPersistentData();
		if (!data.getBoolean(TAG_SCALED) || data.getBoolean(TAG_PERSISTENT_ATTRIBUTES)) {
			return;
		}
		// 旧存档没有永久属性修饰时，按旧口径重建上限，再恢复存档里的当前生命。
		Kind savedKind = kindOf(entity);
		if (!allowsAdvancedRoles(entity)) {
			// 旧版使用临时修饰时，先还原保存时的上限，供入场迁移读取血量比例。
			if (data.getBoolean(TAG_BOSS)) {
				savedKind = Kind.BOSS;
			} else if (data.getBoolean(TAG_LEADER)) {
				savedKind = Kind.LEADER;
			} else if (data.getBoolean(TAG_EXIMUS)) {
				savedKind = Kind.EXIMUS;
			}
		}
		ScalingValues values = applyBaseAttributes(entity, savedKind,
				ScalingState.clampTl(data.getInt(TAG_TL)), true);
		data.putDouble(TAG_HARDCODED_ATTACK_MULTIPLIER, values.attackMultiplier());
		data.putBoolean(TAG_PERSISTENT_ATTRIBUTES, true);
		if (Float.isFinite(savedHealth)) {
			restoreSavedHealth(entity, savedHealth);
		}
	}

	private static boolean hasAdvancedState(CompoundTag data) {
		return data.getBoolean(TAG_BOSS) || data.getBoolean(TAG_LEADER) || data.getBoolean(TAG_EXIMUS)
				|| data.getBoolean(TAG_LEADER_PENDING) || data.contains(TAG_ARCHETYPE)
				|| data.contains(LeaderAbilityState.TAG_LEADER_ABILITIES);
	}

	static float clearRestrictedScaling(LivingEntity entity, boolean nativeOnly) {
		CompoundTag data = entity.getPersistentData();
		float previousMaxHealth = entity.getMaxHealth();
		float healthFraction = healthFraction(entity);
		if (data.getAllKeys().stream().noneMatch(key -> key.startsWith("summy_threat:"))) {
			return healthFraction;
		}

		data.remove(TAG_SCALED);
		data.remove(TAG_TL);
		data.remove(PRESET);
		data.remove(PARTY);
		data.remove(REQUESTED_TL);
		data.remove(TAG_SESSION);
		data.remove(TAG_PERSISTENT_ATTRIBUTES);
		data.remove(TAG_HARDCODED_ATTACK_MULTIPLIER);
		data.remove(TAG_CATACLYSM_ATTACK_PROGRESS);
		clearLeaderCandidate(entity, true);
		data.remove(TAG_LEADER_STRUCTURE);
		data.remove(TAG_PCF);
		data.remove(TAG_EXIMUS);
		data.remove(TAG_BOSS);
		ScriptedSkillSelection.clear(entity);

		// 清理只按 ST 自己的 UUID 与标签进行，原生阶段、第三方修饰与实体 UUID 由各自所有者管理。
		removeModifier(entity.getAttribute(Attributes.ARMOR), ID_ARMOR);
		removeModifier(entity.getAttribute(Attributes.ARMOR_TOUGHNESS), ID_TOUGHNESS);
		removeModifier(entity.getAttribute(Attributes.MAX_HEALTH), ID_HEALTH);
		removeModifier(entity.getAttribute(Attributes.MAX_HEALTH), ID_CATACLYSM_HEALTH);
		removeModifier(entity.getAttribute(Attributes.ATTACK_DAMAGE), ID_ATTACK);
		removeModifier(entity.getAttribute(Attributes.MOVEMENT_SPEED), ID_SPEED);
		setArchetype(entity, "");
		AbilityEffects.discardSelection(entity);
		data.remove(LeaderAbilityState.TAG_LEADER_ABILITIES);
		LeaderAuraEffects.cleanupLeader(entity);
		LeaderActiveEffects.cleanupLeader(entity);
		EximusShield.clear(entity);
		LegendaryResistance.clear(entity);
		com.summy.threat.boss.BossCombat.refresh(entity);
		LegendaryActionState.clear(entity);
		if (nativeOnly) {
			new ArrayList<>(data.getAllKeys()).stream()
					.filter(key -> key.startsWith("summy_threat:")).forEach(data::remove);
		}
		if (entity.getMaxHealth() != previousMaxHealth) {
			restoreHealthFraction(entity, healthFraction);
		}
		return healthFraction;
	}

	private static void removeModifier(AttributeInstance attribute, UUID id) {
		if (attribute != null && attribute.getModifier(id) != null) {
			attribute.removeModifier(id);
		}
	}

	/** 原生终结技的单次结算不计 ST 护甲和韧性，其他修饰继续参与结算。 */
	public static boolean withoutThreatArmor(LivingEntity entity, BooleanSupplier hit) {
		var armor = entity.getAttribute(Attributes.ARMOR);
		var toughness = entity.getAttribute(Attributes.ARMOR_TOUGHNESS);
		var armorModifier = armor == null ? null : armor.getModifier(ID_ARMOR);
		var toughnessModifier = toughness == null ? null : toughness.getModifier(ID_TOUGHNESS);
		try {
			removeModifier(armor, ID_ARMOR);
			removeModifier(toughness, ID_TOUGHNESS);
			return hit.getAsBoolean();
		} finally {
			if (armorModifier != null && armor.getModifier(ID_ARMOR) == null) {
				armor.addPermanentModifier(armorModifier);
			}
			if (toughnessModifier != null && toughness.getModifier(ID_TOUGHNESS) == null) {
				toughness.addPermanentModifier(toughnessModifier);
			}
		}
	}

	static float healthFraction(LivingEntity entity) {
		float maxHealth = entity.getMaxHealth();
		return maxHealth > 0.0F ? entity.getHealth() / maxHealth : 0.0F;
	}

	private static void restoreHealthFraction(LivingEntity entity, float healthFraction) {
		restoreSavedHealth(entity, healthFraction * entity.getMaxHealth());
	}

	private static void restoreSavedHealth(LivingEntity entity, float health) {
		float bounded = Math.min(entity.getMaxHealth(), Math.max(0.0F, health));
		if (MobParticipation.usesCombatHealthSetter(entity)) {
			// 不朽者会把旧档恢复误作伤害并执行限伤。迁移只写生命数据，正常受击仍走原生逻辑。
			entity.getEntityData().set(LivingHealthAccessor.summyThreat$healthData(), bounded);
		} else {
			entity.setHealth(bounded);
		}
	}

	static int requestedLevel(CompoundTag data) {
		return data.contains(REQUESTED_TL) ? data.getInt(REQUESTED_TL) : data.getInt(TAG_TL);
	}

	private static void storeLevel(CompoundTag data, int requested, int effective) {
		data.putInt(TAG_TL, effective);
		if (requested > effective) data.putInt(REQUESTED_TL, requested);
		else data.remove(REQUESTED_TL);
	}

	/** 上限变更只重算属性，原有技能、施法和血盾剩余比例均保留。 */
	public static void reconcileLevel(LivingEntity entity) {
		reconcileLevel(entity, 1);
	}

	static void reconcileLevel(LivingEntity entity, int players) {
		var data = entity.getPersistentData();
		if (!ScalingState.enabled() || !entity.isAlive() || !data.getBoolean(TAG_SCALED)) return;
		int requested = requestedLevel(data);
		int tl = ScalingState.clampTl(requested);
		boolean changed = syncPreset(data, tl);
		if (players > participants(entity) && ScalingState.noMercy(tl)) {
			data.putInt(PARTY, players);
			changed = true;
		}
		if (!changed && tl == data.getInt(TAG_TL)) return;
		Kind kind = kindOf(entity);
		float fraction = healthFraction(entity);
		var overrides = ScriptedMobScaling.valuesForLevel(entity, kind, tl);
		Runnable update = () -> {
			var values = applyBaseAttributes(entity, kind, tl, false, overrides);
			storeLevel(data, requested, tl);
			data.putDouble(TAG_HARDCODED_ATTACK_MULTIPLIER, values.attackMultiplier());
			if (usesCataclysmAttackCurve(entity, kind)) data.putDouble(TAG_CATACLYSM_ATTACK_PROGRESS, cataclysmAttackProgressFor(tl));
			refreshCataclysmBossHealth(entity);
			AbilityEffects.refreshStaticModifiers(entity, tl);
			restoreHealthFraction(entity, fraction);
		};
		if (kind == Kind.EXIMUS) EximusShield.resizeAfter(entity, tl, update);
		else update.run();
	}

	private static void restoreScaled(LivingEntity entity) {
		restoreLegacyAttributes(entity, entity.getHealth());
		reconcileLevel(entity);
		entity.getPersistentData().putLong(TAG_SESSION, sessionToken);
		refreshRuntimeMechanisms(entity);
	}

	static void restoreScriptedRuntime(LivingEntity entity) {
		if (entity.getPersistentData().getLong(TAG_SESSION) != sessionToken || !entity.isAddedToWorld()) restoreScaled(entity);
	}

	public static void refreshRuntimeMechanisms(LivingEntity entity) {
		if (!entity.getPersistentData().getBoolean(TAG_SCALED)) {
			return;
		}
		refreshCataclysmBossHealth(entity);
		EximusShield.refreshRuntime(entity);
		if (ScalingState.enabled()) {
			refreshSkillSelections(entity);
		} else {
			AbilityEffects.refreshStaticModifiers(entity, entity.getPersistentData().getInt(TAG_TL));
			LegendaryResistance.refresh(entity);
			com.summy.threat.boss.BossCombat.refresh(entity);
		}
	}

	static void refreshSkillSelections(LivingEntity entity) {
		if (!ScalingState.enabled() || !entity.getPersistentData().getBoolean(TAG_SCALED)) return;
		var kind = kindOf(entity);
		int tl = entity.getPersistentData().getInt(TAG_TL);
		AbilityEffects.refreshForRole(entity, kind, tl, false, true);
		LeaderAbilityState.ensure(entity, tl);
		refreshArchetype(entity, kind, false);
		LegendaryResistance.refresh(entity);
		com.summy.threat.boss.BossCombat.refresh(entity);
		LegendaryActionState.refresh(entity);
	}

	record ScalingValues(double armor, double toughness, double healthMultiplier, double attackMultiplier) {
	}

	private static ScalingValues applyBaseAttributes(LivingEntity entity, Kind kind, int tl, boolean legacyHealth) {
		return applyBaseAttributes(entity, kind, tl, legacyHealth, ScriptedThreatRules.Values.EMPTY);
	}

	private static ScalingValues applyBaseAttributes(LivingEntity entity, Kind kind, int tl, boolean legacyHealth,
			ScriptedThreatRules.Values overrides) {
		var base = baseValues(entity, kind, tl, legacyHealth);
		double speedBonus = kind == Kind.EXIMUS ? Config.EXIMUS_SPEED_BONUS.get() : 0.0D;
		double armorTarget = overrides.armor().target(0.0D, base.armor());
		double toughnessTarget = overrides.toughness().target(0.0D, base.toughness());
		double healthMultiplier = base.healthMultiplier();
		double attackMultiplier = base.attackMultiplier();
		double nativeHealth = overrides.health().value() == null ? 0.0D : healthWithoutThreatMultiplier(entity);
		if (nativeHealth > 0.0D) healthMultiplier = overrides.health().target(nativeHealth, nativeHealth * healthMultiplier) / nativeHealth;
		var attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
		if (overrides.attack().value() != null) {
			if (overrides.attack().multiplier()) attackMultiplier = overrides.attack().value();
			else if (attack != null && attack.getBaseValue() > 0.0D) attackMultiplier = overrides.attack().value() / attack.getBaseValue();
		}

		// 护甲 / 韧性：以"表值 − 当前基础值"的加法把它抬到目标值
		setAddition(entity, Attributes.ARMOR, ID_ARMOR, armorTarget);
		setAddition(entity, Attributes.ARMOR_TOUGHNESS, ID_TOUGHNESS, toughnessTarget);
		// 生命：乘性；写完后补满血（新刷的怪本来就是满血）
		setMultiplier(entity, Attributes.MAX_HEALTH, ID_HEALTH, healthMultiplier);
		// 攻击：乘性
		if (overrides.attack().value() != null && !overrides.attack().multiplier() && attack != null) {
			// 以永久加法修饰提供目标攻击；基础为零的实体也可获得此值。
			setAddition(entity, Attributes.ATTACK_DAMAGE, ID_ATTACK, overrides.attack().value());
		} else {
			setMultiplier(entity, Attributes.ATTACK_DAMAGE, ID_ATTACK, attackMultiplier);
		}
		// 移速：仅卓越者 +5%
		setMultiplier(entity, Attributes.MOVEMENT_SPEED, ID_SPEED, 1.0D + speedBonus);

		return new ScalingValues(armorTarget, toughnessTarget, healthMultiplier, attackMultiplier);
	}

	static ScriptedThreatRules.Values resolveValues(LivingEntity entity, ScriptedThreatRules.EntityRule rule, Kind kind, int tl) {
		return ScriptedThreatRules.active().resolve(rule, ScriptedThreatRules.Role.valueOf(kind.name()), tl,
				() -> baseValues(entity, kind, ThreatLevelTables.ANCHOR, false));
	}

	// 仅读取该实体在标定等级的原生曲线，不给它临时写入属性。
	private static ScalingValues baseValues(LivingEntity entity, Kind kind, int tl, boolean legacyHealth) {
		if (ScalingState.noMercy(tl) && !legacyHealth) {
			boolean group = kind == Kind.NORMAL && TwilightBossOrigin.isKnightEncounterMember(entity);
			double base = healthWithoutThreatMultiplier(entity) * (group ? TwilightBossOrigin.KNIGHT_GROUP_SIZE : 1);
			double hp = ScalingState.preset().health(group ? Kind.BOSS : kind, base, tl, participants(entity));
			double factor = NoMercy.armorFactor(kind, tl);
			return new ScalingValues(NoMercy.armor(kind, factor), 15 * (factor - 1),
					base > 0 ? hp / base : 1, attackMultiplierFor(entity, kind, tl));
		}
		double rHp = ScalingState.rHp();
		double armorTarget;
		double toughnessTarget;
		double healthMultiplier;

		switch (kind) {
			case LEADER -> {
				armorTarget = 60.0D;
				toughnessTarget = 40.0D;
				healthMultiplier = leaderHealthMultiplier(entity, tl, rHp, legacyHealth);
			}
			case BOSS -> {
				armorTarget = 100.0D;
				toughnessTarget = 50.0D;
				healthMultiplier = bossHealthMultiplier(entity, tl, rHp, legacyHealth);
			}
			default -> {
				boolean eximus = kind == Kind.EXIMUS;
				armorTarget = ScalingState.armorValue(tl) + (eximus ? Config.EXIMUS_ARMOR_BONUS.get() : 0.0D);
				toughnessTarget = ScalingState.toughnessValue(tl) + (eximus ? Config.EXIMUS_TOUGHNESS_BONUS.get() : 0.0D);
				healthMultiplier = eximus
						? ScalingState.healthMultiplier(tl) * ScalingState.eximusMultiplier(tl)
						: ScalingState.normalHealthMultiplier(tl);
				if (!legacyHealth && kind == Kind.NORMAL && TwilightBossOrigin.isKnightEncounterMember(entity)) {
					// 共同使用一份组战生命预算，不为每个成员分配首领护甲或技能。
					double groupBase = healthWithoutThreatMultiplier(entity) * TwilightBossOrigin.KNIGHT_GROUP_SIZE;
					healthMultiplier = anchoredHealthMultiplier(groupBase, standardBossHealthAnchor(groupBase),
							bossHealthProgress(tl), rHp);
				}
			}
		}
		return new ScalingValues(armorTarget, toughnessTarget, healthMultiplier, attackMultiplierFor(entity, kind, tl));
	}

	public static void setArchetype(LivingEntity entity, String archetypeId) {
		String next = archetypeId == null ? "" : archetypeId.trim().toLowerCase(java.util.Locale.ROOT);
		if (!next.isEmpty() && !allowsAdvancedRoles(entity)) {
			return;
		}
		if (!entity.level().isClientSide() && kindOf(entity) == Kind.EXIMUS
				&& entity.getPersistentData().getBoolean(TAG_SCALED)) {
			refreshArchetype(entity, Kind.EXIMUS, false, next);
			return;
		}
		writeArchetype(entity, next);
	}

	private static void refreshArchetype(LivingEntity entity, Kind kind, boolean rollMissing) {
		refreshArchetype(entity, kind, rollMissing, null);
	}

	private static void refreshArchetype(LivingEntity entity, Kind kind, boolean rollMissing, String manual) {
		var data = entity.getPersistentData();
		if (kind != Kind.EXIMUS) {
			data.remove(EXPLICIT_ARCHETYPE);
			writeArchetype(entity, "");
			return;
		}
		String raw = data.contains(TAG_ARCHETYPE) ? data.getString(TAG_ARCHETYPE) : null;
		if (manual != null) {
			data.putBoolean(EXPLICIT_ARCHETYPE, true);
			ScriptedSkillSelection.manualSelectionChanged(entity, ScriptedSkillRules.Family.ARCHETYPE);
		}
		var scripted = ScriptedSkillSelection.resolve(entity, ScriptedSkillRules.Family.ARCHETYPE,
				manual == null ? raw : manual, data.getBoolean(EXPLICIT_ARCHETYPE),
				id -> EximusArchetype.byId(id) != null,
				policy -> ScriptedSkillRules.draw(List.of(EximusArchetype.rollableValues()), 1,
						id -> policy.weight(id.id(), id.naturalWeight()), entity.getRandom()).stream().map(EximusArchetype::id).toList());
		if (scripted.controlled() && scripted.csv() != null) writeArchetype(entity, scripted.csv());
		else if (manual != null) writeArchetype(entity, manual);
		else if (scripted.controlled() || rollMissing && EximusArchetype.byId(raw) == null) {
			EximusArchetype rolled = EximusArchetype.random(entity.getRandom());
			writeArchetype(entity, rolled == null ? "" : rolled.id());
		}
	}

	private static void writeArchetype(LivingEntity entity, String next) {
		CompoundTag data = entity.getPersistentData();
		String old = data.getString(TAG_ARCHETYPE);
		if (next.isEmpty()) {
			data.remove(TAG_ARCHETYPE);
		} else {
			data.putString(TAG_ARCHETYPE, next);
		}
		if (!old.equals(next)) {
			MinecraftForge.EVENT_BUS.post(new ThreatArchetypeChangedEvent(entity, old, next));
		}
	}

	/**
	 * 返回该实体生成时实际使用的攻击倍率。
	 *
	 * <p>普通属性攻击已把倍率写入 ATTACK_DAMAGE；末影龙、凋灵等硬编码伤害读取本值，
	 * 因此不会因为之后切换档位而改变已生成 Boss 的伤害。旧存档缺少标签时按保存的
	 * TL 与分类补算一次，再写回复用。
	 */
	public static double hardcodedAttackMultiplier(LivingEntity entity) {
		CompoundTag data = entity.getPersistentData();
		if (isNativeOnly(entity) || !data.getBoolean(TAG_SCALED) || !ScalingState.enabled()) {
			return 1.0D;
		}
		if (data.contains(TAG_HARDCODED_ATTACK_MULTIPLIER)) {
			return Math.max(0.0D, data.getDouble(TAG_HARDCODED_ATTACK_MULTIPLIER));
		}
		int storedTl = data.contains(TAG_TL) ? data.getInt(TAG_TL) : 0;
		double computed = attackMultiplierFor(entity, kindOf(entity), storedTl);
		data.putDouble(TAG_HARDCODED_ATTACK_MULTIPLIER, computed);
		return computed;
	}

	private static double attackMultiplierFor(LivingEntity entity, Kind kind, int tl) {
		if (ScalingState.noMercy(tl)) return NoMercy.attack(tl)
				* (kind == Kind.EXIMUS ? Config.EXIMUS_DAMAGE_MULTIPLIER.get() : 1);
		double rAtk = ScalingState.rAtk();
		// 低 TL 仍沿本种攻击曲线，避免跨入首领档时反而掉伤害。
		if (usesCataclysmAttackCurve(entity, kind)) {
			return CataclysmLeaderRules.multiplier(CataclysmLeaderRules.attributeAnchor(
					net.minecraft.world.entity.EntityType.getKey(entity.getType()).toString()),
					cataclysmAttackProgressFor(tl));
		}
		Kind attackKind = kind == Kind.NORMAL && IceAndFireRoles.usesBossAttackCurve(entity) ? Kind.BOSS : kind;
		return switch (attackKind) {
			case LEADER -> ScalingState.scale(regionalAttack(tl, leaderAttack(entity)), rAtk);
			case BOSS -> ScalingState.scale(
					bossTlCurve(tl, bossAttack(entity), Config.ATTACK_MULTIPLIER_PER_TL), rAtk);
			case NORMAL -> ScalingState.normalAttackMultiplier(tl);
			case EXIMUS -> ScalingState.attackMultiplier(tl) * Config.EXIMUS_DAMAGE_MULTIPLIER.get();
		};
	}

	private static double regionalAttack(int tl, double anchor) {
		var table = Config.ATTACK_MULTIPLIER_PER_TL;
		double start = table[9].get();
		double end = table[20].get();
		double current = ScalingState.rawAttackMultiplier(tl);
		if (tl > 20) {
			double progress = end > start ? (current - start) / (end - start) : (tl - 9.0D) / 11.0D;
			return Math.max(0.0D, start + (anchor - start) * progress);
		}
		if (end <= start) {
			// 自定义表无有效区间时，仍保证 TL20 达到单体锚点。
			return ThreatGrowth.interpolate(start, anchor, tl, 9, 20);
		}
		return ThreatGrowth.interpolate(start, anchor, current, start, end);
	}

	public static boolean isCataclysmLeaderType(LivingEntity entity) {
		var id = net.minecraft.world.entity.EntityType.getKey(entity.getType());
		return id.getNamespace().equals("cataclysm") && CataclysmLeaderRules.isLeader(id.toString());
	}

	private static boolean usesCataclysmAttackCurve(LivingEntity entity, Kind kind) {
		return (kind == Kind.LEADER || kind == Kind.NORMAL) && isCataclysmLeaderType(entity)
				&& !isSpawnerSource(entity);
	}

	private static double cataclysmAttackProgressFor(int tl) {
		var table = Config.ATTACK_MULTIPLIER_PER_TL;
		return CataclysmLeaderRules.progress(ScalingState.rawAttackMultiplier(tl), table[20].get(), ScalingState.rAtk());
	}

	/** 与永久攻击属性同批锁定；老存档未接管的技能保持原值。 */
	public static double cataclysmAttackProgress(LivingEntity entity) {
		var data = entity.getPersistentData();
		if (!data.contains(TAG_CATACLYSM_ATTACK_PROGRESS) || !ScalingState.enabled()
				|| !usesCataclysmAttackCurve(entity, kindOf(entity))) {
			return 0.0D;
		}
		return data.getDouble(TAG_CATACLYSM_ATTACK_PROGRESS);
	}

	/** 显示名（命令用）：生命 ×M ×E 等口径的中文摘要 */
	public static Component describe(LivingEntity entity) {
		Kind kind = kindOf(entity);
		int tl = entity.getPersistentData().getInt(TAG_TL);
		MutableComponent out = Component.literal("TL=%d/%s 最大生命=%.1f 护甲=%.1f 韧性=%.1f 攻击=%.1f".formatted(
				tl, kind, entity.getMaxHealth(),
				value(entity, Attributes.ARMOR), value(entity, Attributes.ARMOR_TOUGHNESS),
				value(entity, Attributes.ATTACK_DAMAGE)));
		if (kind == Kind.EXIMUS) {
			out.append(Component.literal(" 卓越护盾=%.1f/%.1f".formatted(
					EximusShield.current(entity), EximusShield.max(entity))));
			out.append(Component.literal(" 原型=" + EximusArchetype.displayNameOf(
					entity.getPersistentData().getString(TAG_ARCHETYPE))));
		}
		out.append(Component.literal(" 能力="));
		if (kind == Kind.LEADER) {
			out.append(LeaderAbilityTexts.join(LeaderAbilityState.abilities(entity), "·"));
		} else {
			out.append(AbilityTexts.join(entity.getPersistentData().getString(TAG_ABILITIES), "·"));
		}
		return out;
	}

	/** Boss 的 TL 曲线：TL0 = 1.0、TL20 = 锚点倍率；形状与普通怪 M/A 表同形（不含档位压缩）。 */
	private static double bossTlCurve(int tl, double anchor, ForgeConfigSpec.DoubleValue[] table) {
		double v = ScalingState.value(table, tl, table == Config.HEALTH_MULTIPLIER_PER_TL
				? ThreatLevelTables.Tail.HEALTH : ThreatLevelTables.Tail.ATTACK);
		double v20 = table[20].get();
		if (v20 <= 1.0D) {
			return 1.0D;
		}
		return 1.0D + (anchor - 1.0D) * (v - 1.0D) / (v20 - 1.0D);
	}

	private static double value(LivingEntity entity, net.minecraft.world.entity.ai.attributes.Attribute attribute) {
		AttributeInstance instance = entity.getAttribute(attribute);
		return instance == null ? 0.0D : instance.getValue();
	}

	private static void setAddition(LivingEntity entity, net.minecraft.world.entity.ai.attributes.Attribute attribute,
			UUID id, double target) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		double delta = target - instance.getBaseValue();
		if (Math.abs(delta) > 1.0E-6D) {
			instance.addPermanentModifier(new AttributeModifier(id, MODIFIER_NAME, delta,
					AttributeModifier.Operation.ADDITION));
		}
	}

	private static void setMultiplier(LivingEntity entity, net.minecraft.world.entity.ai.attributes.Attribute attribute,
			UUID id, double multiplier) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		double delta = multiplier - 1.0D;
		if (Math.abs(delta) > 1.0E-6D) {
			instance.addPermanentModifier(new AttributeModifier(id, MODIFIER_NAME, delta,
					AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
	}

	private static double pcfOf(LivingEntity entity) {
		CompoundTag data = entity.getPersistentData();
		return data.contains(TAG_PCF) ? data.getDouble(TAG_PCF) : DEFAULT_PCF;
	}

	private static double leaderHealthMultiplier(LivingEntity entity, int tl, double rHp, boolean legacyHealth) {
		ForgeConfigSpec.DoubleValue oldMultiplier = leaderMultiplierSetting(entity);
		double progress = ThreatGrowth.regionalHealthProgress(tl);
		double legacyPcf = Config.LEADER_PCF_BASE_FACTOR.get() + pcfOf(entity) / Config.LEADER_PCF_SCALE_DIVISOR.get();
		if (legacyHealth) {
			return ScalingState.scale(oldMultiplier.get(), rHp) * legacyPcf;
		}
		if (!isCataclysmLeaderType(entity) && (changed(oldMultiplier)
				|| changed(Config.LEADER_PCF_BASE_FACTOR) || changed(Config.LEADER_PCF_SCALE_DIVISOR))) {
			// 兼容已有自定义值，将原 TL20 结果作为同一生态档的生命锚点。
			double anchor = ScalingState.scale(oldMultiplier.get(), rHp) * legacyPcf;
			return tl > 20 ? Math.max(0.0D, 1.0D + (anchor - 1.0D) * progress)
					: ThreatGrowth.interpolate(1.0D, anchor, progress, 0.0D, 1.0D);
		}
		double base = baseHealth(entity);
		// TL10 取得 35% 的增量，以后每级增加 6.5 个百分点；默认公式不再乘 PCF。
		return anchoredHealthMultiplier(base, Math.max(9_000.0D, Math.min(12_000.0D, 8_000.0D + 50.0D * base)),
				progress, rHp);
	}

	private static ForgeConfigSpec.DoubleValue leaderMultiplierSetting(LivingEntity entity) {
		if (entity.getType() == net.minecraft.world.entity.EntityType.PIGLIN_BRUTE) {
			return Config.LEADER_PIGLIN_BRUTE_MULTIPLIER;
		}
		if (entity.getType() == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN) {
			return Config.LEADER_ELDER_GUARDIAN_MULTIPLIER;
		}
		return Config.LEADER_ZOMBIE_MULTIPLIER;
	}

	private static double leaderAttack(LivingEntity entity) {
		if (entity.getType() == net.minecraft.world.entity.EntityType.PIGLIN_BRUTE) {
			return Config.LEADER_PIGLIN_BRUTE_ATTACK.get();
		}
		if (entity.getType() == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN) {
			return Config.LEADER_ELDER_GUARDIAN_ATTACK.get();
		}
		return Config.LEADER_ZOMBIE_ATTACK.get();
	}

	/** 只读 ST 写入的常规生命因子，排除动态阶段、装备及其他模组属性加成。 */
	public static double appliedHealthMultiplier(LivingEntity entity) {
		var health = entity.getAttribute(Attributes.MAX_HEALTH);
		var applied = health == null ? null : health.getModifier(ID_HEALTH);
		return applied == null ? 1.0D : 1.0D + applied.getAmount();
	}

	/** 在不变更实体属性的情况下，只去掉 ST 生命修饰；保留原模组配置和其他原生修饰。 */
	public static float healthWithoutThreatMultiplier(LivingEntity entity) {
		var health = entity.getAttribute(Attributes.MAX_HEALTH);
		if (health == null || health.getModifier(ID_HEALTH) == null && health.getModifier(ID_CATACLYSM_HEALTH) == null) {
			return entity.getMaxHealth();
		}
		var original = new AttributeInstance(health.getAttribute(), ignored -> {});
		original.replaceFrom(health);
		original.removeModifier(ID_HEALTH);
		original.removeModifier(ID_CATACLYSM_HEALTH);
		return (float) original.getValue();
	}

	/** 复用生成时写入的 TL 与生态进度，计算灾变方案下的设计生命倍率。 */
	public static double cataclysmHealthMultiplier(LivingEntity entity,
			com.summy.threat.combat.CataclysmBossIntake.Profile profile) {
		double nominal = appliedHealthMultiplier(entity);
		if (entity.getPersistentData().contains(PRESET) || profile == null || nominal == 1.0D) return nominal;
		var health = entity.getAttribute(Attributes.MAX_HEALTH);
		double base = health.getBaseValue();
		if (base <= 0 || nominal <= 0) return nominal;
		double anchor = standardBossHealthAnchor(base);
		if (anchor <= base) return nominal;
		double progress = base * (nominal - 1.0D) / (anchor - base);
		return 1.0D + (profile.anchor(anchor, base) / base - 1.0D) * progress;
	}

	/** 不改原 Boss 永久缩放属性；撤掉适配后保留原锚点，当前生命只在新上限下调时裁切。 */
	public static void refreshCataclysmBossHealth(LivingEntity entity) {
		if (!(entity instanceof com.summy.threat.combat.CataclysmBossIntake)) return;
		AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
		if (health == null) return;
		if (entity.getPersistentData().contains(PRESET) || ScriptedMobScaling.hasHealthOverride(entity)) {
			removeModifier(health, ID_CATACLYSM_HEALTH);
			return;
		}
		var existing = health.getModifier(ID_CATACLYSM_HEALTH);
		var profile = com.summy.threat.combat.CataclysmBossIntake.profile(entity);
		double nominal = appliedHealthMultiplier(entity);
		double adjustment = nominal > 0 ? cataclysmHealthMultiplier(entity, profile) / nominal - 1.0D : 0.0D;
		if (existing != null && Math.abs(existing.getAmount() - adjustment) <= 1.0E-6D) return;
		if (existing != null) health.removeModifier(ID_CATACLYSM_HEALTH);
		if (Math.abs(adjustment) > 1.0E-6D) {
			health.addTransientModifier(new AttributeModifier(ID_CATACLYSM_HEALTH, MODIFIER_NAME,
					adjustment, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		if (entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
	}

	private static double standardBossHealthAnchor(double base) {
		return Math.max(25_000.0D, Math.min(45_000.0D, 21_000.0D + 40.0D * base));
	}

	private static double bossHealthMultiplier(LivingEntity entity, int tl, double rHp, boolean legacyHealth) {
		double base = baseHealth(entity);
		ForgeConfigSpec.DoubleValue oldMultiplier = vanillaBossMultiplierSetting(entity);
		if (oldMultiplier != null && (legacyHealth || changed(oldMultiplier))) {
			return ScalingState.scale(bossTlCurve(tl, oldMultiplier.get(), Config.HEALTH_MULTIPLIER_PER_TL), rHp);
		}
		// 娜迦的原生难度生命是修饰，不在属性基值里；曲线和乘数都要使用同一有效生命。
		if (TwilightBossOrigin.isNaga(entity)) base = healthWithoutThreatMultiplier(entity);
		return anchoredHealthMultiplier(base, standardBossHealthAnchor(base), bossHealthProgress(tl), rHp);
	}

	/** 自定义生命表须全表有限且不下降；失效时仅 Boss 生命曲线回退至默认表。 */
	private static double bossHealthProgress(int tl) {
		ForgeConfigSpec.DoubleValue[] table = Config.HEALTH_MULTIPLIER_PER_TL;
		double start = table[0].get();
		double previous = start;
		double selected = start;
		boolean valid = Double.isFinite(start);
		for (int i = 1; i < table.length && valid; i++) {
			double value = table[i].get();
			valid = Double.isFinite(value) && value >= previous;
			if (i == tl) {
				selected = value;
			}
			previous = value;
		}
		if (!valid || previous <= start) {
			start = table[0].getDefault();
			previous = table[20].getDefault();
			selected = table[Math.min(20, tl)].getDefault();
		}
		if (tl > 20) selected = ThreatLevelTables.Tail.HEALTH.extend(previous, tl);
		return (selected - start) / (previous - start);
	}

	private static double baseHealth(LivingEntity entity) {
		AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
		return health == null ? 0.0D : health.getBaseValue();
	}

	private static double anchoredHealthMultiplier(double base, double anchor, double progress, double rHp) {
		if (!Double.isFinite(base) || base <= 0.0D) {
			return 1.0D;
		}
		return 1.0D + (anchor / base - 1.0D) * Math.max(0.0D, progress) * rHp;
	}

	private static boolean changed(ForgeConfigSpec.DoubleValue value) {
		return Double.compare(value.get(), value.getDefault()) != 0;
	}

	private static ForgeConfigSpec.DoubleValue vanillaBossMultiplierSetting(LivingEntity entity) {
		if (entity instanceof Warden) {
			return Config.BOSS_WARDEN_MULTIPLIER;
		}
		if (entity instanceof EnderDragon) {
			return Config.BOSS_ENDER_DRAGON_MULTIPLIER;
		}
		if (entity instanceof WitherBoss) {
			return Config.BOSS_WITHER_MULTIPLIER;
		}
		return null;
	}

	private static double bossAttack(LivingEntity entity) {
		if (entity instanceof Warden) {
			return Config.BOSS_WARDEN_ATTACK.get();
		}
		if (entity instanceof EnderDragon) {
			return Config.BOSS_ENDER_DRAGON_ATTACK.get();
		}
		if (entity instanceof WitherBoss) {
			return Config.BOSS_WITHER_ATTACK.get();
		}
		return Config.DEFAULT_MOD_BOSS_ATTACK.get();
	}

	/** 普通敌对怪均可成为区域首领；Boss 由上层身份优先级排除。 */
	public static boolean isLeaderEligible(LivingEntity entity) {
		return allowsAdvancedRoles(entity) && entity instanceof Enemy && !isBoss(entity);
	}

	public static boolean isFixedLeaderType(LivingEntity entity) {
		return entity.getType() == net.minecraft.world.entity.EntityType.PIGLIN_BRUTE
				|| entity.getType() == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN;
	}

	public static boolean isSpawnerSource(LivingEntity entity) {
		return SpawnRegion.isSpawnerSource(entity);
	}

	private static String round(double v) {
		return String.format("%.2f", v);
	}

	/** 是否带原版领队僵尸的最大生命 modifier。 */
	public static boolean hasVanillaLeaderHealthBonus(LivingEntity entity) {
		if (!(entity instanceof Zombie)) {
			return false;
		}
		AttributeInstance maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth == null) {
			return false;
		}
		for (AttributeModifier modifier : maxHealth.getModifiers()) {
			if (VANILLA_LEADER_HEALTH_MODIFIER.equals(modifier.getName())) {
				return true;
			}
		}
		return false;
	}

	/** 只移除原版领队加在 MAX_HEALTH 上的 modifier；spawn_reinforcements / 破门保持不变。 */
	private static void stripVanillaLeaderHealthBonus(LivingEntity entity) {
		if (!(entity instanceof Zombie)) {
			return;
		}
		AttributeInstance maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth == null) {
			return;
		}
		for (AttributeModifier modifier : new ArrayList<>(maxHealth.getModifiers())) {
			if (VANILLA_LEADER_HEALTH_MODIFIER.equals(modifier.getName())) {
				maxHealth.removeModifier(modifier);
			}
		}
	}
}
