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

/** 区分暮色的一次性雪怪首领方块和能重复刷出同种实体的普通刷怪笼。 */
public final class TwilightBossOrigin {
	private static final ResourceLocation ALPHA_YETI = new ResourceLocation("twilightforest", "alpha_yeti");
	private static final ResourceLocation ALPHA_YETI_SPAWNER =
			new ResourceLocation("twilightforest", "alpha_yeti_spawner");
	private static final String TAG_PENDING = "summy_threat:twilight_spawner_pending";
	private static final String TAG_VERIFIED = "summy_threat:twilight_alpha_yeti_spawner";

	private TwilightBossOrigin() {}

	public static void noteCandidate(MobSpawnEvent.FinalizeSpawn event) {
		Mob mob = event.getEntity();
		if (event.getSpawnType() == MobSpawnType.SPAWNER && event.getSpawner() == null
				&& ALPHA_YETI.equals(EntityType.getKey(mob.getType()))) {
			mob.getPersistentData().putBoolean(TAG_PENDING, true);
		}
	}

	public static void verifyOnJoin(ServerLevel level, Mob mob, boolean loadedFromDisk) {
		var data = mob.getPersistentData();
		if (!data.getBoolean(TAG_PENDING)) return;
		data.remove(TAG_PENDING);
		if (loadedFromDisk || !ALPHA_YETI.equals(EntityType.getKey(mob.getType()))) return;
		try {
			// 暮色在 FinalizeSpawn 之后写守点，实体入场后才消耗原生方块。
			var home = mob.getClass().getMethod("getRestrictionPoint").invoke(mob);
			if (!(home instanceof GlobalPos pos) || !level.dimension().equals(pos.dimension())
					|| !level.hasChunkAt(pos.pos())) return;
			var blockEntity = level.getBlockEntity(pos.pos());
			if (blockEntity != null
					&& ALPHA_YETI_SPAWNER.equals(ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.getType()))) {
				data.putBoolean(TAG_VERIFIED, true);
			}
		} catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
			// 可选模组不再提供守点接口时，沿用普通刷怪笼保护。
		}
	}

	public static boolean verified(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(TAG_VERIFIED)
				&& ALPHA_YETI.equals(EntityType.getKey(entity.getType()));
	}
}
