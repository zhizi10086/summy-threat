package com.summy.threat.reward;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.summy.threat.Config;
import com.summy.threat.mixin.ExperienceOrbAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import java.util.HashMap;
import java.util.Map;

public final class BattleExperienceOrbs {
	public static final String TAG_BATTLE = "summy_threat:battle_orb";

	private BattleExperienceOrbs() {}

	public static boolean owns(ExperienceOrb orb) {
		return Config.SPEC.isLoaded() && Config.TL_REWARDS_ENABLED.get() && Config.BATTLE_ORB_MERGE_ENABLED.get()
				&& !ModList.get().isLoaded("clumps") && orb.getPersistentData().getBoolean(TAG_BATTLE);
	}

	public static void award(ServerLevel level, Vec3 position, int amount, Operation<Void> original) {
		if (!Config.SPEC.isLoaded() || !Config.TL_REWARDS_ENABLED.get()
				|| !Config.BATTLE_ORB_MERGE_ENABLED.get() || ModList.get().isLoaded("clumps")) {
			original.call(level, position, amount);
			return;
		}
		if (amount <= 0) return;
		// 仅一次附近查询，按原版面值分组。Count 仍由原版按每次拾取扣 1。
		Map<Integer, ExperienceOrb> nearby = new HashMap<>();
		for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, AABB.ofSize(position, 1, 1, 1),
				orb -> !orb.isRemoved() && orb.getPersistentData().getBoolean(TAG_BATTLE))) {
			nearby.putIfAbsent(orb.getValue(), orb);
		}
		while (amount > 0) {
			int value = ExperienceOrb.getExperienceValue(amount);
			int units = amount / value;
			amount %= value;
			ExperienceOrb existing = nearby.get(value);
			ExperienceOrbAccessor stack = (ExperienceOrbAccessor) existing;
			if (stack != null && stack.summyThreat$getCount() <= Integer.MAX_VALUE - units) {
				stack.summyThreat$setCount(stack.summyThreat$getCount() + units);
				stack.summyThreat$setAge(0);
			} else {
				ExperienceOrb orb = new ExperienceOrb(level, position.x, position.y, position.z, value);
				((ExperienceOrbAccessor) orb).summyThreat$setCount(units);
				orb.getPersistentData().putBoolean(TAG_BATTLE, true);
				level.addFreshEntity(orb);
			}
		}
	}
}
