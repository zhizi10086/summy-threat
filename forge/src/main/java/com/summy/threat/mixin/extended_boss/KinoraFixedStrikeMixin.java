package com.summy.threat.mixin.extended_boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = MokelsAttackMixinGate.KINORA_CLASS, remap = false)
abstract class KinoraFixedStrikeMixin {
	// 原生 Player 和 ServerPlayer 分支各有一个相同常量；原有受伤冷却负责挡住重复命中。
	@ModifyConstant(method = MokelsAttackMixinGate.KINORA_STRIKE, constant = @Constant(floatValue = 14.0F),
			remap = false, require = 2, allow = 2)
	private static float summyThreat$scaleStrike(float damage, Entity caster, LevelAccessor level) {
		return MokelsAttackMixinGate.scale(caster, "mokels_boss_mantyd", "boss_mantyd", damage);
	}
}
