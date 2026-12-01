package com.summy.threat.reward;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.summy.threat.Config;
import com.summy.threat.mixin.ExperienceOrbAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

public final class BattleExperienceOrbs {
	public static final String TAG_BATTLE = "summy_threat:battle_orb";

	private BattleExperienceOrbs() {}

	public static boolean owns(ExperienceOrb orb) {
		return !ModList.get().isLoaded("clumps") && orb.getPersistentData().getBoolean(TAG_BATTLE);
	}

	public static void award(ServerLevel level, Vec3 position, int amount, Operation<Void> original) {
		if (!Config.SPEC.isLoaded() || !Config.TL_REWARDS_ENABLED.get()
				|| !Config.BATTLE_ORB_MERGE_ENABLED.get() || ModList.get().isLoaded("clumps")) {
			original.call(level, position, amount);
			return;
		}
		if (amount <= 0) return;
		// 原版的存档和发包用 short 保存面值。只拆本次超限的部分，不查询或并入已有的球。
		int full = amount / Short.MAX_VALUE;
		int remainder = amount % Short.MAX_VALUE;
		if (full > 0) spawn(level, position, Short.MAX_VALUE, full);
		if (remainder > 0) spawn(level, position, remainder, 1);
	}

	private static void spawn(ServerLevel level, Vec3 position, int value, int count) {
		ExperienceOrb orb = new ExperienceOrb(level, position.x, position.y, position.z, value);
		// 极高的单笔奖励只在这次发放内叠放同面值，仍需分次拾取。
		((ExperienceOrbAccessor) orb).summyThreat$setCount(count);
		orb.getPersistentData().putBoolean(TAG_BATTLE, true);
		level.addFreshEntity(orb);
	}
}
