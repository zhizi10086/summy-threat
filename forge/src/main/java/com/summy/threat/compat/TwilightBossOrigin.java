package com.summy.threat.compat;

import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.function.IntSupplier;

/** 区分暮色的原生首领方块、骑士组战和普通刷怪笼。 */
public final class TwilightBossOrigin {
	// 键是实体 ID，值是实际方块实体 ID；骑士组战另验，保持各成员的普通战斗路径。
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
	private static final ResourceLocation NAGA = twilight("naga");
	private static final ResourceLocation KNIGHT = twilight("knight_phantom");
	private static final ResourceLocation KNIGHT_SPAWNER = twilight("knight_phantom_spawner");
	private static final String TAG_KNIGHT_ENCOUNTER = "summy_threat:twilight_knight_encounter";
	private static final String TAG_KNIGHT_TL = "summy_threat:twilight_knight_tl";
	public static final int KNIGHT_GROUP_SIZE = 6;

	private TwilightBossOrigin() {}

	private static ResourceLocation twilight(String path) {
		return ResourceLocation.fromNamespaceAndPath("twilightforest", path);
	}

	public static void noteCandidate(MobSpawnEvent.FinalizeSpawn event) {
		Mob mob = event.getEntity();
		if (event.getSpawnType() == MobSpawnType.SPAWNER && event.getSpawner() == null
				&& spawnerId(mob) != null) {
			mob.getPersistentData().putBoolean(TAG_PENDING, true);
		}
	}

	public static void verifyOnJoin(ServerLevel level, Mob mob, boolean loadedFromDisk) {
		var data = mob.getPersistentData();
		if (!data.getBoolean(TAG_PENDING)) return;
		data.remove(TAG_PENDING);
		ResourceLocation expected = spawnerId(mob);
		if (loadedFromDisk || expected == null) return;
		if (matchingSpawner(level, mob, expected) != null) {
			data.putBoolean(KNIGHT_SPAWNER.equals(expected) ? TAG_KNIGHT_ENCOUNTER : TAG_VERIFIED, true);
		}
	}

	private static ResourceLocation spawnerId(LivingEntity entity) {
		ResourceLocation id = EntityType.getKey(entity.getType());
		return KNIGHT.equals(id) ? KNIGHT_SPAWNER : SINGLE_BOSS_SPAWNERS.get(id);
	}

	private static BlockEntity matchingSpawner(ServerLevel level, Mob mob, ResourceLocation expected) {
		try {
			// 暮色在 FinalizeSpawn 之后写守点，实体入场后才消耗原生方块。
			var home = mob.getClass().getMethod("getRestrictionPoint").invoke(mob);
			if (!(home instanceof GlobalPos pos) || !level.dimension().equals(pos.dimension())
					|| !level.hasChunkAt(pos.pos())) return null;
			var blockEntity = level.getBlockEntity(pos.pos());
			if (blockEntity != null
					&& expected.equals(ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.getType()))) {
				return blockEntity;
			}
		} catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
			// 可选模组不再提供守点接口时，沿用普通刷怪笼保护。
		}
		return null;
	}

	public static boolean verified(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(TAG_VERIFIED)
				&& SINGLE_BOSS_SPAWNERS.containsKey(EntityType.getKey(entity.getType()));
	}

	public static boolean isNaga(LivingEntity entity) {
		return NAGA.equals(EntityType.getKey(entity.getType()));
	}

	public static boolean isKnightEncounterMember(LivingEntity entity) {
		return KNIGHT.equals(EntityType.getKey(entity.getType()))
				&& entity.getPersistentData().getBoolean(TAG_KNIGHT_ENCOUNTER);
	}

	/** 同一个方块依次加入六名成员，只为整场战斗计算一次自动 TL。 */
	public static int knightEncounterTl(ServerLevel level, Mob mob, IntSupplier selectTl) {
		if (!isKnightEncounterMember(mob)) return selectTl.getAsInt();
		BlockEntity spawner = matchingSpawner(level, mob, KNIGHT_SPAWNER);
		if (spawner == null) return selectTl.getAsInt();
		var data = spawner.getPersistentData();
		if (!data.contains(TAG_KNIGHT_TL)) {
			data.putInt(TAG_KNIGHT_TL, selectTl.getAsInt());
		}
		return data.getInt(TAG_KNIGHT_TL);
	}
}
