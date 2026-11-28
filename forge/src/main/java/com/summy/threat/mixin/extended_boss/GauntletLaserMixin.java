package com.summy.threat.mixin.extended_boss;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.compat.aetherbomd.AetherBomdDamageScaling;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = BomdLaserMixinGate.LASER_CLASS, remap = false)
abstract class GauntletLaserMixin {

	// 原生用攻击总值覆写基础值，结算和写回时又套上已有修饰。两处写入一起停止。
	@Redirect(method = BomdLaserMixinGate.LASER_METHOD, at = @At(value = "INVOKE", target = BomdLaserMixinGate.SET_BASE),
			remap = false, require = 2, allow = 2)
	private void summyThreat$keepLaserAttackBase(AttributeInstance attribute, double ignored) {}

	@WrapOperation(method = BomdLaserMixinGate.LASER_METHOD, at = @At(value = "INVOKE", target = BomdLaserMixinGate.HIT),
			remap = false, require = 1, allow = 1)
	private boolean summyThreat$applyLaserCoefficient(@Coerce Mob owner, Entity target, Operation<Boolean> original) {
		return AetherBomdDamageScaling.withGauntletLaser(owner, target, () -> original.call(owner, target));
	}
}
