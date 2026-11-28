package com.summy.threat.mixin.extended_boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = MokelsAttackMixinGate.SAPHYRA_CLASS, remap = false)
abstract class SaphyraFixedStrikeMixin {
	// 只替换此范围伤害的输入；范围、伤源、无敌帧仍由原包结算。
	@ModifyConstant(method = MokelsAttackMixinGate.SAPHYRA_STRIKE, constant = @Constant(floatValue = 18.0F),
			remap = false, require = 1, allow = 1)
	private static float summyThreat$scaleStrike(float damage, Entity caster, LevelAccessor level, double x, double y, double z) {
		return MokelsAttackMixinGate.scale(caster, "mokels_witch_boss", "witchboss", damage);
	}
}
