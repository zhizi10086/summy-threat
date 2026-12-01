package com.summy.threat.mixin;

import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 复用原生复仇任务排除的攻击者类型。 */
@Mixin(HurtByTargetGoal.class)
public interface RevengeGoalAccessor {
	@Accessor("toIgnoreDamage")
	Class<?>[] summyThreat$getIgnoredDamageTypes();
}
