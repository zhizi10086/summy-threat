package com.summy.threat.pcf;

import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.potion.QuietDomain;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedThreatRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;

import java.util.Locale;

/**
 * 新刷怪物的 TL 选择：手动覆盖优先，否则由 PCF/CDF 与区域倍率共同计算。
 */
public final class TlSelector {
	private TlSelector() {
	}

	public static int select(ServerLevel level, LivingEntity entity, MonsterScaler.Kind kind) {
		return select(level, entity, kind, SpawnRegion.recordedSpawnType(entity));
	}

	public static int selectExisting(ServerLevel level, LivingEntity entity, MonsterScaler.Kind kind) {
		return selectFromRegion(level, entity, kind, SpawnRegion.forEntity(level, entity), SpawnRegion.recordedSpawnType(entity), false);
	}

	public static int select(ServerLevel level, LivingEntity entity, MonsterScaler.Kind kind,
			MobSpawnType spawnType) {
		return QuietDomain.blocksAutomatic(level, entity, spawnType) ? 0 : selectFromRegion(level, entity, kind,
				SpawnRegion.detect(level, entity.position(), spawnType), spawnType, isAutomaticSpawn(spawnType));
	}

	private static boolean isAutomaticSpawn(MobSpawnType spawnType) {
		return spawnType != MobSpawnType.COMMAND && spawnType != MobSpawnType.SPAWN_EGG
				&& spawnType != MobSpawnType.DISPENSER;
	}

	private static int selectFromRegion(ServerLevel level, LivingEntity entity, MonsterScaler.Kind kind,
			SpawnRegion region, MobSpawnType spawnType, boolean automaticSpawn) {
		if (!ScalingState.enabled()) {
			return 0;
		}
		int manual = ScalingState.globalTl();
		if (manual >= 0) {
			return manual;
		}
		var rules = ScriptedThreatRules.active().difficulty();
		double pcf = rules.pcfEnabled() ? PcfManager.selectedPcf(level, entity.position(), kind, automaticSpawn) : 0.0D;
		double cdf = rules.cdfEnabled() ? CdfManager.current(level, entity.blockPosition()) : 0.0D;
		boolean tracksDifficulty = rules.pcfEnabled() || rules.cdfEnabled();
		double base = ScriptedDifficultyRules.automaticBase(rules.pcfEnabled(), rules.cdfEnabled(), pcf, cdf);
		double value = tracksDifficulty ? base * region.multiplier() + (level.random.nextDouble() * 2.0D - 1.0D) : 0.0D;
		int fallback = ScalingState.preset().automatic(clamp((int)Math.round(value), 0, 20));
		int tl = rules.hasLevel() && level.getServer().isSameThread() ? rules.level(entity, kind.name().toLowerCase(Locale.ROOT),
				spawnType == null ? "unknown" : spawnType.name().toLowerCase(Locale.ROOT), region.id(), pcf, cdf, fallback) : fallback;
		if (kind == MonsterScaler.Kind.LEADER || kind == MonsterScaler.Kind.BOSS) {
			entity.getPersistentData().putDouble(MonsterScaler.TAG_PCF, pcf);
		}
		return tl;
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
