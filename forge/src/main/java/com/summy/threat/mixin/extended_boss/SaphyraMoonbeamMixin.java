package com.summy.threat.mixin.extended_boss;

import com.summy.threat.compat.mokels.MokelsDamageScaling;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = MokelsProjectileMixinGate.MOONBEAM_CLASS, remap = false)
abstract class SaphyraMoonbeamMixin {
	// 月束自身不是伤源，仅对带有施法倍率的实例生成的五枚坠弹生效。
	@WrapOperation(method = "execute", at = @At(value = "INVOKE", target = MokelsProjectileMixinGate.ADD_SERVER),
			require = 5, allow = 5)
	private static boolean summyThreat$scaleMoonArrow(ServerLevel level, Entity arrow, Operation<Boolean> original,
			@Local(argsOnly = true, ordinal = 0) Entity moonbeam) {
		MokelsDamageScaling.scaleMoonbeamArrow(moonbeam, arrow);
		return original.call(level, arrow);
	}
}
