package com.summy.threat.api;

import com.summy.threat.ability.AbilityEffects;
import com.summy.threat.ability.AbilityId;
import com.summy.threat.combat.ArmorPenetration;
import com.summy.threat.combat.ArmorShred;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.legendary.LegendaryActionId;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.pcf.CdfManager;
import com.summy.threat.pcf.PcfManager;
import com.summy.threat.scaling.CombatMeter;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 供 KubeJS/Java 调用的稳定 ST 操作入口。 */
public final class SummyThreatApi {
	private SummyThreatApi() {
	}

	public static String tier() {
		return ScalingState.tier().name().toLowerCase(Locale.ROOT);
	}

	public static int globalTl() {
		return ScalingState.globalTl();
	}

	public static double healthScale() {
		return ScalingState.rHp();
	}

	public static double attackScale() {
		return ScalingState.rAtk();
	}

	public static boolean setTier(String mode) {
		com.summy.threat.Config.TierMode value;
		try {
			value = com.summy.threat.Config.TierMode.valueOf(mode.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("未知 tier：" + mode);
		}
		ThreatConfigApi.set("environment_tier.mode", value.name().toLowerCase(Locale.ROOT));
		return true;
	}

	public static int setGlobalTl(int tl) {
		com.summy.threat.scaling.ThreatLevelTables.validate(ScalingState.maxTl(), tl);
		ThreatConfigApi.set("threat_level.global_tl", tl);
		ScalingState.setGlobalTl(tl);
		return tl;
	}

	public static boolean isScaled(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED);
	}

	public static int tl(LivingEntity entity) {
		return entity.getPersistentData().getInt(MonsterScaler.TAG_TL);
	}

	public static String kind(LivingEntity entity) {
		return MonsterScaler.kindOf(entity).name().toLowerCase(Locale.ROOT);
	}

	public static List<String> abilities(LivingEntity entity) {
		return split(entity.getPersistentData().getString(MonsterScaler.TAG_ABILITIES));
	}

	public static boolean hasAbility(LivingEntity entity, String id) {
		AbilityId ability = AbilityId.byId(id);
		if (ability == null) {
			return false;
		}
		return abilities(entity).contains(ability.id());
	}

	public static String archetype(LivingEntity entity) {
		return entity.getPersistentData().getString(MonsterScaler.TAG_ARCHETYPE);
	}

	private static void validateEntityTl(int tl) {
		if (tl < 0 || tl > ScalingState.maxTl()) throw new IllegalArgumentException("实体 TL 必须在 0～" + ScalingState.maxTl());
	}

	public static boolean scale(LivingEntity entity, int tl, String kind) {
		validateEntityTl(tl);
		String requested = kind == null ? "auto" : kind.trim();
		boolean automatic = requested.isBlank() || "auto".equalsIgnoreCase(requested);
		MonsterScaler.Kind current = MonsterScaler.kindOf(entity);
		MonsterScaler.Kind value = automatic
				? (MonsterScaler.isSpawnerSource(entity)
						? MonsterScaler.Kind.NORMAL
						: MonsterScaler.isFixedLeaderType(entity)
								&& current != MonsterScaler.Kind.BOSS
										? (tl < 10 ? MonsterScaler.Kind.NORMAL : MonsterScaler.Kind.LEADER)
										: current)
				: parseKind(requested);
		if (MonsterScaler.isSpawnerSource(entity) && value != MonsterScaler.Kind.NORMAL) {
			throw new IllegalArgumentException("刷怪笼来源实体只能按普通版缩放");
		}
		if (!automatic && !MonsterScaler.isSpawnerSource(entity)
				&& MonsterScaler.isFixedLeaderType(entity)
				&& value != MonsterScaler.Kind.LEADER && value != MonsterScaler.Kind.BOSS) {
			throw new IllegalArgumentException("远古守卫者与猪灵蛮兵只能按区域首领或 Boss 缩放");
		}
		if (value == MonsterScaler.Kind.LEADER && tl < 10) {
			throw new IllegalArgumentException("区域首领 TL 必须至少为 10");
		}
		if (MonsterScaler.isFixedLeaderType(entity) && value == MonsterScaler.Kind.LEADER) {
			MonsterScaler.markLeaderCandidate(entity, tl, true);
		} else if (MonsterScaler.isFixedLeaderType(entity) && value == MonsterScaler.Kind.NORMAL) {
			MonsterScaler.clearLeaderCandidate(entity, true);
		}
		boolean scaled = MonsterScaler.scaleNow(entity, tl, value);
		if (scaled) {
			MonsterScaler.clearLeaderCandidate(entity, MonsterScaler.kindOf(entity) != MonsterScaler.Kind.LEADER);
		} else {
			MonsterScaler.clearLeaderCandidate(entity, current != MonsterScaler.Kind.LEADER);
		}
		return scaled;
	}

	public static double pcf(ServerPlayer player) {
		return PcfManager.value(player);
	}

	public static double setPcf(ServerPlayer player, double value) {
		if (value < 0.0D || value > 20.0D) {
			throw new IllegalArgumentException("pcf 必须在 0~20");
		}
		if (!PcfManager.tracking()) return PcfManager.value(player);
		PcfManager.setValue(player, value);
		return value;
	}

	public static double cdf(ServerLevel level, BlockPos pos) {
		return CdfManager.current(level, pos);
	}

	public static double setCdf(ServerLevel level, BlockPos pos, double value) {
		if (value < 0.0D || value > 20.0D) {
			throw new IllegalArgumentException("cdf 必须在 0~20");
		}
		if (!CdfManager.tracking()) return CdfManager.current(level, pos);
		CdfManager.setCurrent(level, pos, value);
		return value;
	}

	public static double eximusShield(LivingEntity entity) {
		return EximusShield.current(entity);
	}

	public static double eximusShieldMax(LivingEntity entity) {
		return EximusShield.max(entity);
	}

	/**
	 * 通知伤害事件之外新增的实际生命扣减，仅更新 CombatMeter。
	 *
	 * <p>调用方在服务端线程完成扣血及图腾判定后、调用 die 之前同步通知，非致死也在该位置通知。
	 * 金额需按扣血前生命封顶，排除吸收、卓越护盾和事件已记录部分；图腾恢复算治疗，不抵扣该金额。
	 * 本入口允许生命为零但尚未执行死亡的目标，不会按通知时的剩余生命再次封顶。
	 *
	 * <p>每笔扣减只通知一次，嵌套伤害归属由调用方处理。玩家承伤次数按通知次数累计。
	 * 空参数、非正或非有限金额、客户端、异步、已移除及已执行死亡的实体均忽略。
	 */
	public static void recordExternalHealthDamage(LivingEntity victim, DamageSource source, float healthDamage) {
		CombatMeter.recordExternalHealthDamage(victim, source, healthDamage);
	}

	public static void setAbilities(LivingEntity entity, List<String> ids) {
		if (!isScaled(entity)) {
			throw new IllegalStateException("实体尚未数值化");
		}
		List<String> normalized = new ArrayList<>();
		for (String raw : ids) {
			AbilityId id = AbilityId.byId(raw);
			if (id == null) {
				throw new IllegalArgumentException("未知能力 ID：" + raw);
			}
			if (!normalized.contains(id.id())) {
				normalized.add(id.id());
			}
		}
		AbilityEffects.setAbilities(entity, tl(entity), String.join(",", normalized));
	}

	public static boolean addAbility(LivingEntity entity, String id) {
		AbilityId ability = AbilityId.byId(id);
		if (ability == null) {
			throw new IllegalArgumentException("未知能力 ID：" + id);
		}
		List<String> current = abilities(entity);
		if (current.contains(ability.id())) {
			return false;
		}
		current.add(ability.id());
		setAbilities(entity, current);
		return true;
	}

	public static boolean removeAbility(LivingEntity entity, String id) {
		String normalized = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
		List<String> current = abilities(entity);
		boolean removed = current.remove(normalized);
		if (removed) {
			AbilityEffects.setAbilities(entity, tl(entity), String.join(",", current));
		}
		return removed;
	}

	public static void clearAbilities(LivingEntity entity) {
		AbilityEffects.setAbilities(entity, tl(entity), "");
	}

	/** 显式指定传奇动作；传入 null 或空串恢复默认池选择。 */
	public static void setLegendaryAction(LivingEntity entity, String id) {
		LegendaryActionId action = id == null || id.isBlank() ? null : LegendaryActionId.byId(id);
		if (action == null && id != null && !id.isBlank()) {
			throw new IllegalArgumentException("未知传奇动作 ID：" + id);
		}
		LegendaryActionRuntime.assign(entity, action);
	}

	public static String setArchetype(LivingEntity entity, String id) {
		String normalized = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
		if (!normalized.isEmpty() && !MonsterScaler.allowsAdvancedRoles(entity)) {
			throw new IllegalArgumentException("该实体不能写入卓越者原型");
		}
		if (MonsterScaler.isSpawnerSource(entity) && !normalized.isEmpty()) {
			throw new IllegalArgumentException("刷怪笼来源实体不能写入卓越者原型");
		}
		if (!normalized.isEmpty() && EximusArchetype.byId(normalized) == null) {
			throw new IllegalArgumentException("未知原型 ID：" + id);
		}
		MonsterScaler.setArchetype(entity, normalized);
		return archetype(entity);
	}

	public static LivingEntity spawn(ServerLevel level, String entityId, Vec3 pos, int tl,
			String kind, double pcf, List<String> abilities, String archetype) {
		validateEntityTl(tl);
		EntityType<?> type = EntityType.byString(entityId).orElse(null);
		if (type == null) {
			throw new IllegalArgumentException("未知实体 ID：" + entityId);
		}
		Entity created = type.create(level);
		if (!(created instanceof LivingEntity living) || !MonsterScaler.isScalable(living)) {
			throw new IllegalArgumentException("实体不在 ST 接管范围：" + entityId);
		}
		String requestedKind = kind == null || kind.isBlank() ? "auto" : kind.trim();
		boolean automatic = "auto".equalsIgnoreCase(requestedKind);
		MonsterScaler.Kind parsedKind = automatic
				? (MonsterScaler.isFixedLeaderType(living)
						? (tl < 10 ? MonsterScaler.Kind.NORMAL : MonsterScaler.Kind.LEADER)
						: MonsterScaler.Kind.NORMAL)
				: parseKind(requestedKind);
		if (!MonsterScaler.allowsAdvancedRoles(living)
				&& (parsedKind != MonsterScaler.Kind.NORMAL || archetype != null && !archetype.isBlank())) {
			throw new IllegalArgumentException("该实体只接受普通敌对生物缩放：" + entityId);
		}
		if (!automatic && MonsterScaler.isFixedLeaderType(living)
				&& parsedKind != MonsterScaler.Kind.LEADER && parsedKind != MonsterScaler.Kind.BOSS) {
			throw new IllegalArgumentException("远古守卫者与猪灵蛮兵只能按区域首领或 Boss 生成");
		}
		if (parsedKind == MonsterScaler.Kind.LEADER && tl < 10) {
			throw new IllegalArgumentException("区域首领 TL 必须至少为 10");
		}
		living.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
		if (living instanceof Mob mob) {
			mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()),
					MobSpawnType.COMMAND, null, null);
			mob.setPersistenceRequired();
		}
		if (MonsterScaler.isFixedLeaderType(living) && parsedKind == MonsterScaler.Kind.NORMAL) {
			MonsterScaler.clearLeaderCandidate(living, true);
		}
		if (parsedKind == MonsterScaler.Kind.EXIMUS) {
			living.getPersistentData().putBoolean(MonsterScaler.TAG_EXIMUS, true);
		} else if (parsedKind == MonsterScaler.Kind.LEADER) {
			MonsterScaler.markLeaderCandidate(living, tl, true);
			living.getPersistentData().putDouble(MonsterScaler.TAG_PCF, pcf);
		}
		if (archetype != null && !archetype.isBlank()) {
			String normalized = archetype.trim().toLowerCase(Locale.ROOT);
			if (EximusArchetype.byId(normalized) == null) {
				throw new IllegalArgumentException("未知原型 ID：" + archetype);
			}
			living.getPersistentData().putString(MonsterScaler.TAG_ARCHETYPE, normalized);
		}
		if (abilities != null && !abilities.isEmpty()) {
			List<String> normalized = new ArrayList<>();
			for (String raw : abilities) {
				AbilityId id = AbilityId.byId(raw);
				if (id == null) {
					throw new IllegalArgumentException("未知能力 ID：" + raw);
				}
				normalized.add(id.id());
			}
			AbilityEffects.setAbilities(living, tl, String.join(",", normalized));
		}
		if (!MonsterScaler.scaleNow(living, tl, parsedKind)) {
			created.discard();
			return null;
		}
		MonsterScaler.clearLeaderCandidate(living, MonsterScaler.kindOf(living) != MonsterScaler.Kind.LEADER);
		level.addFreshEntity(living);
		return living;
	}

	public static boolean hurtWithArmorPenetration(LivingEntity target, DamageSource source,
			float amount, double percent) {
		return ArmorPenetration.hurt(target, source, amount, percent);
	}

	public static void applyCorrosion(LivingEntity target) {
		ArmorShred.applyCorrosion(target);
	}

	public static void clearCorrosion(LivingEntity target) {
		ArmorShred.clearCorrosion(target);
	}

	public static AbilityId registerAbility(AbilityDefinition definition) {
		return AbilityId.registerCustom(definition);
	}

	public static boolean unregisterAbility(String id) {
		return AbilityId.unregisterCustom(id);
	}

	public static List<AbilityDefinition> customAbilities() {
		return AbilityId.customDefinitions();
	}

	public static EximusArchetype registerArchetype(ArchetypeDefinition definition) {
		return EximusArchetype.registerCustom(definition);
	}

	public static boolean unregisterArchetype(String id) {
		return EximusArchetype.unregisterCustom(id);
	}

	public static List<ArchetypeDefinition> customArchetypes() {
		return EximusArchetype.customDefinitions();
	}

	public static void clearCustomContent() {
		AbilityId.clearCustom();
		EximusArchetype.clearCustom();
	}

	public static void replaceClientDefinitions(List<AbilityDefinition> abilities,
			List<ArchetypeDefinition> archetypes) {
		AbilityId.replaceClientDefinitions(abilities);
		EximusArchetype.replaceClientDefinitions(archetypes);
	}

	public static MonsterScaler.Kind parseKind(String raw) {
		try {
			MonsterScaler.Kind kind = MonsterScaler.Kind.valueOf(
					raw.trim().toUpperCase(Locale.ROOT));
			if (kind == MonsterScaler.Kind.BOSS) {
				return kind;
			}
			return kind;
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("kind 只支持 normal / eximus / leader / boss");
		}
	}

	private static List<String> split(String csv) {
		List<String> out = new ArrayList<>();
		if (csv == null || csv.isBlank()) {
			return out;
		}
		for (String value : csv.split(",")) {
			String normalized = value.trim().toLowerCase(Locale.ROOT);
			if (!normalized.isEmpty()) {
				out.add(normalized);
			}
		}
		return out;
	}

}
