package com.summy.threat.mixin.extended_boss;

import com.summy.threat.compat.mokels.MokelsDamageScaling;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = MokelsAttackMixinGate.SAPHYRA_CLASS, remap = false)
abstract class SaphyraFixedStrikeMixin {
	// 只替换这组直接伤害的输入；范围、伤源、无敌帧仍由原包结算。
	@ModifyConstant(method = {
			"lambda$execute$99", "lambda$execute$96", "lambda$execute$93", "lambda$execute$90", "lambda$execute$87",
			"lambda$execute$57", "lambda$execute$54", "lambda$execute$51", "lambda$execute$48", "lambda$execute$45",
			"lambda$execute$42", "lambda$execute$35", "lambda$execute$5", "lambda$execute$2"
	}, constant = {@Constant(floatValue = 12.0F), @Constant(floatValue = 16.0F),
			@Constant(floatValue = 18.0F), @Constant(floatValue = 22.0F)}, remap = false,
			require = MokelsAttackMixinGate.SAPHYRA_HITS, allow = MokelsAttackMixinGate.SAPHYRA_HITS)
	private static float summyThreat$scaleStrike(float damage, Entity caster, LevelAccessor level, double x, double y, double z) {
		return MokelsDamageScaling.scale(caster, "mokels_witch_boss", "witchboss", damage);
	}
}
