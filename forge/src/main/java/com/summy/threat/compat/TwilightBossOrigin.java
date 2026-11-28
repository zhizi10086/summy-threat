package com.summy.threat.compat;

import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/** 区分暮色的单体首领方块和能重复刷出同种实体的普通刷怪笼。 */
public final class TwilightBossOrigin {
	// 键是实体 ID，值是实际方块实体 ID；幻影骑士是六只组战，暂不套单体曲线。
	private static final Map<ResourceLocation, ResourceLocation> SINGLE_BOSS_SPAWNERS = Map.of(
			twilight("alpha_yeti"), twilight("alpha_yeti_spawner"),
			twilight("hydra"), twilight("hydra_boss_spawner"),
			twilight("lich"), twilight("lich_spawner"),
			twilight("minoshroom"), twilight("minoshroom_spawner"),
			twilight("naga"), twilight("naga_spawner"),
			twilight("snow_queen"), twilight("snow_queen_spawner"),
			twilight("ur_ghast"), twilight("tower_boss_spawner"));
	private static final String TAG_PENDING = "summy_threat:twilight_spawner_pending";
	private static final String TAG_VERIFIED = "summy_threat:twilight_native_boss_spawner";

	private TwilightBossOrigin() {}

	private static ResourceLocation twilight(String path) {
		return ResourceLocation.fromNamespaceAndPath("twilightforest", path);
	}

	public static void noteCandidate(MobSpawnEvent.FinalizeSpawn event) {
		Mob mob = event.getEntity();
		if (event.getSpawnType() == MobSpawnType.SPAWNER && event.getSpawner() == null
				&& SINGLE_BOSS_SPAWNERS.containsKey(EntityType.getKey(mob.getType()))) {
			mob.getPersistentData().putBoolean(TAG_PENDING, true);
		}
	}

	public static void verifyOnJoin(ServerLevel level, Mob mob, boolean loadedFromDisk) {
		var data = mob.getPersistentData();
		if (!data.getBoolean(TAG_PENDING)) return;
		data.remove(TAG_PENDING);
		ResourceLocation expected = SINGLE_BOSS_SPAWNERS.get(EntityType.getKey(mob.getType()));
		if (loadedFromDisk || expected == null) return;
		try {
			// 暮色在 FinalizeSpawn 之后写守点，实体入场后才消耗原生方块。
			var home = mob.getClass().getMethod("getRestrictionPoint").invoke(mob);
			if (!(home instanceof GlobalPos pos) || !level.dimension().equals(pos.dimension())
					|| !level.hasChunkAt(pos.pos())) return;
			var blockEntity = level.getBlockEntity(pos.pos());
			if (blockEntity != null
					&& expected.equals(ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.getType()))) {
				data.putBoolean(TAG_VERIFIED, true);
			}
		} catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
			// 可选模组不再提供守点接口时，沿用普通刷怪笼保护。
		}
	}

	public static boolean verified(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(TAG_VERIFIED)
				&& SINGLE_BOSS_SPAWNERS.containsKey(EntityType.getKey(entity.getType()));
	}
}
