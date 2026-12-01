package com.summy.threat.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 末影龙俯冲阶段自己维护的锁定。 */
@Mixin(DragonStrafePlayerPhase.class)
public interface DragonStrafeTargetAccessor {
	@Accessor("attackTarget")
	LivingEntity summyThreat$getAttackTarget();
}
