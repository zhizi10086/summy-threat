package com.summy.threat.scaling;

import com.summy.threat.compat.IceAndFireRoles;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.compat.TwilightBossOrigin;
import com.summy.threat.potion.QuietDomain;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;

import java.util.Locale;

/** 将脚本快照接到现有缩放入口；只管理实际命中覆盖的实体。 */
final class ScriptedMobScaling {
	private static final String TAG = "summy_threat:script_scaling";
	private ScriptedMobScaling() { }

	enum Result { UNHANDLED, SCALED, NATIVE, CANCELED }

	static ScriptedThreatRules.EntityRule rule(LivingEntity entity, MobSpawnType source) {
		var rules = ScriptedThreatRules.active();
		String id = EntityType.getKey(entity.getType()).toString();
		if (!rules.hasEntity(id)) return rules.entity(new ScriptedThreatRules.Facts(id, "", "", 0));
		if (source == null) source = SpawnRegion.recordedSpawnType(entity);
		return rules.entity(new ScriptedThreatRules.Facts(id, entity.level().dimension().location().toString(),
				source == null ? "unknown" : source.name().toLowerCase(Locale.ROOT), IceAndFireRoles.dragonStage(entity)));
	}

	static boolean replacesClassification(LivingEntity entity, MobSpawnType source) {
		if (!ScriptedThreatRules.active().hasMonsterRules() || !ScalingState.enabled()) return false;
		var rule = rule(entity, source);
		return rule.participation() == ScriptedThreatRules.Participation.NATIVE || rule.role() != null
				&& (rule.participation() == ScriptedThreatRules.Participation.SCALED
						|| MobParticipation.forEntity(entity) == MobParticipation.ADVANCED);
	}

	static MobParticipation participation(LivingEntity entity) {
		if (ScriptedThreatRules.active().hasMonsterRules() && ScalingState.enabled()) {
			var participation = rule(entity, null).participation();
			if (participation == ScriptedThreatRules.Participation.NATIVE) return MobParticipation.NATIVE;
			if (participation == ScriptedThreatRules.Participation.SCALED) return MobParticipation.ADVANCED;
		}
		return MobParticipation.forEntity(entity);
	}

	static boolean forcedParticipation(LivingEntity entity) {
		return ScriptedThreatRules.active().hasMonsterRules() && ScalingState.enabled()
				&& rule(entity, null).participation() == ScriptedThreatRules.Participation.SCALED;
	}

	/** 已应用的分类比原版 Boss 类型优先；撤销后原生识别重新生效。 */
	static MonsterScaler.Kind storedKind(LivingEntity entity) {
		var data = entity.getPersistentData();
		if (!data.getBoolean(MonsterScaler.TAG_SCALED) || !data.contains(TAG, Tag.TAG_COMPOUND)) return null;
		var state = data.getCompound(TAG);
		return state.contains("applied_kind", Tag.TAG_STRING) ? readKind(state.getString("applied_kind")) : null;
	}

	static void refreshLoaded(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			// 能力清理可能移除视觉实体；先取出目标，避免边遍历边改实体表。
			var targets = new java.util.ArrayList<Mob>();
			for (var entity : level.getAllEntities()) if (entity instanceof Mob mob && mob.isAlive()) targets.add(mob);
			for (var entity : targets) {
				apply(entity, level, true, null, null, true, -1.0F);
				MonsterScaler.refreshSkillSelections(entity);
			}
		}
	}

	static boolean tracksSource(LivingEntity entity) {
		return ScriptedThreatRules.active().hasEntity(EntityType.getKey(entity.getType()).toString());
	}

	static Result apply(LivingEntity entity, ServerLevel level, boolean existing, Integer requestedTl,
			MonsterScaler.Kind requestedKind, boolean allowNecro, float savedFraction) {
		if (!(entity instanceof Mob mob) || !entity.isAlive()) return Result.UNHANDLED;
		var rules = ScriptedThreatRules.active();
		var data = entity.getPersistentData();
		boolean managed = data.contains(TAG, Tag.TAG_COMPOUND);
		if (!rules.hasMonsterRules() && !managed) return Result.UNHANDLED;
		// 全局停用沿用旧实体的持久属性；停用期间不应用脚本覆盖。
		boolean scaled = data.getBoolean(MonsterScaler.TAG_SCALED);
		if (!ScalingState.enabled()) {
			return managed && requestedTl == null ? (scaled ? Result.SCALED : Result.NATIVE) : Result.UNHANDLED;
		}
		var state = data.getCompound(TAG).copy();
		var defaultParticipation = MobParticipation.forEntity(entity);
		boolean dragon = IceAndFireRoles.isDragon(entity);
		boolean baseScalable = managed && !dragon ? state.getBoolean("base_scaled") : MonsterScaler.isScalableByDefault(entity);
		MonsterScaler.Kind baseKind = requestedKind != null && (!managed || requestedKind != storedKind(entity))
				? requestedKind : managed && !dragon ? readKind(state.getString("base_kind"))
				: dragon ? MonsterScaler.defaultDragonKind(entity) : MonsterScaler.defaultKind(entity);
		var rule = rule(entity, null);
		boolean selectedNative = rule.participation() == ScriptedThreatRules.Participation.NATIVE;
		boolean forceScaled = rule.participation() == ScriptedThreatRules.Participation.SCALED;
		boolean canScale = forceScaled || baseScalable;
		boolean quiet = requestedTl == null && (!existing && QuietDomain.blocksAutomatic(level, entity)
				|| data.getBoolean(MonsterScaler.TAG_QUIET_SPAWN));
		boolean overrideRole = !quiet && rule.role() != null && (forceScaled || defaultParticipation == MobParticipation.ADVANCED)
				&& !MonsterScaler.isSpawnerSource(entity);
		var kind = overrideRole ? MonsterScaler.Kind.valueOf(rule.role().name()) : baseKind;
		if (defaultParticipation == MobParticipation.ORDINARY && !forceScaled || MonsterScaler.isSpawnerSource(entity)) {
			kind = MonsterScaler.Kind.NORMAL;
		}
		int baseTl = requestedTl != null ? requestedTl : managed ? state.getInt("base_tl")
				: scaled ? MonsterScaler.requestedLevel(data) : -1;
		Integer fixedTl = quiet ? Integer.valueOf(0) : rule.tl();
		boolean directive = !quiet && (forceScaled || fixedTl != null || overrideRole);
		var role = ScriptedThreatRules.Role.valueOf(kind.name());
		if (!managed && !selectedNative && (!canScale || quiet || !directive && !rule.hasValues() && !rules.hasCategory(role))) {
			return Result.UNHANDLED;
		}
		float fraction = savedFraction >= 0.0F ? savedFraction
				: scaled || existing ? MonsterScaler.healthFraction(entity) : -1.0F;
		state.putBoolean("base_scaled", baseScalable);
		state.putString("base_kind", baseKind.name());
		if (selectedNative || managed && !canScale) {
			if (scaled) MonsterScaler.clearRestrictedScaling(entity, false);
			state.putInt("base_tl", baseTl);
			state.remove("applied_kind");
			state.remove("health_override");
			state.remove("signature");
			if (selectedNative) data.put(TAG, state);
			else data.remove(TAG);
			return Result.NATIVE;
		}
		if (baseTl < 0) {
			baseTl = quiet ? 0 : TwilightBossOrigin.knightEncounterTl(level, mob,
					() -> MonsterScaler.selectJoinTl(level, mob, baseKind, existing));
		}
		state.putInt("base_tl", baseTl);
		int requested = fixedTl != null ? fixedTl : baseTl;
		int tl = ScalingState.clampTl(requested);
		if (kind == MonsterScaler.Kind.LEADER && tl < 10) kind = MonsterScaler.Kind.NORMAL;
		var values = quiet ? ScriptedThreatRules.Values.EMPTY
				: MonsterScaler.resolveValues(entity, rule, kind, tl);
		boolean override = directive || !values.equals(ScriptedThreatRules.Values.EMPTY);
		if (!override) {
			if (!managed && (scaled || requestedTl != null)) return Result.UNHANDLED;
			// 使用已经抽取的 TL，不因只覆盖其他档位而再次选级。
			var restoration = managed ? new Override(null, rule, false, false, false, "") : null;
			return MonsterScaler.applyScaling(entity, baseTl, kind, allowNecro, fraction, restoration)
					? Result.SCALED : Result.CANCELED;
		}
		String signature = kind.name() + ":" + tl + ":" + overrideRole + ":" + (fixedTl != null) + ":" + forceScaled + ":" + values;
		if (scaled && requestedTl == null && savedFraction < 0 && signature.equals(state.getString("signature"))) {
			if (existing) MonsterScaler.restoreScriptedRuntime(entity);
			return Result.SCALED;
		}
		boolean applied = MonsterScaler.applyScaling(entity, requested, kind, allowNecro, fraction,
				new Override(state, rule, overrideRole, fixedTl != null, forceScaled, signature));
		return applied ? Result.SCALED : Result.CANCELED;
	}

	static void recordApplied(LivingEntity entity, Override override, MonsterScaler.Kind kind, boolean healthOverride) {
		var data = entity.getPersistentData();
		var state = override.state();
		if (state == null) {
			data.remove(TAG);
			return;
		}
		// 只在 preScale 接受后提交脚本状态；签名记录输入，分类记录事件后的结果。
		state.putString("applied_kind", kind.name());
		state.putBoolean("health_override", healthOverride);
		state.putString("signature", override.signature());
		data.put(TAG, state);
	}

	static ScriptedThreatRules.Values valuesForLevel(LivingEntity entity, MonsterScaler.Kind kind, int tl) {
		var data = entity.getPersistentData();
		if (data.getBoolean(MonsterScaler.TAG_QUIET_SPAWN) || !ScriptedThreatRules.active().hasMonsterRules()) {
			return ScriptedThreatRules.Values.EMPTY;
		}
		var values = MonsterScaler.resolveValues(entity, rule(entity, null), kind, tl);
		if (data.contains(TAG)) data.getCompound(TAG).putBoolean("health_override", values.health().value() != null);
		return values;
	}

	static boolean hasHealthOverride(LivingEntity entity) {
		return entity.getPersistentData().getCompound(TAG).getBoolean("health_override");
	}

	private static MonsterScaler.Kind readKind(String value) {
		try { return MonsterScaler.Kind.valueOf(value); }
		catch (IllegalArgumentException ignored) { return MonsterScaler.Kind.NORMAL; }
	}

	record Override(CompoundTag state, ScriptedThreatRules.EntityRule rule, boolean lockKind,
			boolean lockTl, boolean forceParticipation, String signature) { }
}
