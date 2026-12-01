package com.summy.threat.mixin;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读原生索敌条件。 */
@Mixin(NearestAttackableTargetGoal.class)
public interface NearestTargetGoalAccessor {
	@Accessor("targetType")
	Class<?> summyThreat$getTargetType();

	@Accessor("targetConditions")
	TargetingConditions summyThreat$getTargetConditions();
}
