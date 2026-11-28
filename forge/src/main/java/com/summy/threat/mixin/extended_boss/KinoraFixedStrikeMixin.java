package com.summy.threat.mixin.extended_boss;

import com.summy.threat.compat.mokels.MokelsDamageScaling;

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
	@ModifyConstant(method = {
			"lambda$execute$114", "lambda$execute$111", "lambda$execute$108", "lambda$execute$103", "lambda$execute$98",
			"lambda$execute$94", "lambda$execute$87", "lambda$execute$82", "lambda$execute$79", "lambda$execute$75",
			"lambda$execute$74", "lambda$execute$73", "lambda$execute$72", "lambda$execute$71", "lambda$execute$70",
			"lambda$execute$56", "lambda$execute$53", "lambda$execute$50", "lambda$execute$45", "lambda$execute$40",
			"lambda$execute$36", "lambda$execute$29", "lambda$execute$24", "lambda$execute$21", "lambda$execute$17",
			"lambda$execute$16", "lambda$execute$15", "lambda$execute$14", "lambda$execute$13", "lambda$execute$12"
	}, constant = {@Constant(floatValue = 12.0F), @Constant(floatValue = 14.0F),
			@Constant(floatValue = 16.0F), @Constant(floatValue = 20.0F)}, remap = false,
			require = MokelsAttackMixinGate.KINORA_HITS, allow = MokelsAttackMixinGate.KINORA_HITS)
	private static float summyThreat$scaleStrike(float damage, Entity caster, LevelAccessor level) {
		return MokelsDamageScaling.scale(caster, "mokels_boss_mantyd", "boss_mantyd", damage);
	}
}
