package com.summy.threat.mixin.graveyard;

import com.summy.threat.compat.GraveyardPhaseScale;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = GraveyardMixinPlugin.LICH_CLASS, remap = false)
abstract class LichPhaseMixin {
	// 只修改原生复起阶段的生命重设，不修改读档写回的实际当前生命。
	@ModifyArg(method = "respawn()V", at = @At(value = "INVOKE", target = GraveyardMixinPlugin.SET_HEALTH),
			index = 0, require = 1, allow = 1)
	private float summyThreat$scaleRebirth(float amount) {
		return GraveyardPhaseScale.amount((LivingEntity) (Object) this, amount);
	}

	// BossBar 的分母使用同一比例，不改变阶段或血条重设时序。
	@Inject(method = "getMaxHealthPerPhase()F", at = @At("RETURN"), cancellable = true, require = 2, allow = 2)
	private void summyThreat$scalePhaseMaximum(CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(GraveyardPhaseScale.amount((LivingEntity) (Object) this, cir.getReturnValueF()));
	}

	@ModifyConstant(method = "canMeeleAttack()Z", constant = @Constant(floatValue = 35.0F), require = 1, allow = 1)
	private float summyThreat$scaleMeleeThreshold(float amount) {
		return GraveyardPhaseScale.amount((LivingEntity) (Object) this, amount);
	}
}
