package com.summy.threat.mixin.extended_boss;

import com.summy.threat.compat.mokels.MokelsDamageScaling;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = MokelsAttackMixinGate.KINORA_CLASS, remap = false)
abstract class KinoraProjectileMixin {
	// 仅处理十个已核验的原生发箭入口，不接管同类的其他无主箭。
	@WrapOperation(method = {
			"lambda$execute$111", "lambda$execute$108", "lambda$execute$103", "lambda$execute$98", "lambda$execute$94",
			"lambda$execute$53", "lambda$execute$50", "lambda$execute$45", "lambda$execute$40", "lambda$execute$36"
	}, at = @At(value = "INVOKE", target = MokelsProjectileMixinGate.ADD_LEVEL), require = 10, allow = 10)
	private static boolean summyThreat$scaleArrow(Level level, Entity arrow, Operation<Boolean> original,
			@Local(argsOnly = true, ordinal = 0) Entity caster) {
		MokelsDamageScaling.scaleKinoraArrow(caster, arrow);
		return original.call(level, arrow);
	}
}
