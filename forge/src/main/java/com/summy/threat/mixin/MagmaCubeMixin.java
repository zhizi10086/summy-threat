package com.summy.threat.mixin;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import net.minecraft.world.entity.monster.MagmaCube;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** 史莱姆碰撞已读取攻击属性，熔岩怪只补原版额外的固定 2 点。 */
@Mixin(MagmaCube.class)
public abstract class MagmaCubeMixin {
	@ModifyConstant(method = "getAttackDamage()F", constant = @Constant(floatValue = 2.0F))
	private float summyThreat$scaleAttackBonus(float amount) {
		return BossHardcodedDamageScaling.scaleFixed((MagmaCube) (Object) this, amount);
	}
}
