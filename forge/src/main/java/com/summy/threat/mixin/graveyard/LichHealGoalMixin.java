package com.summy.threat.mixin.graveyard;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.compat.GraveyardPhaseScale;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = GraveyardMixinPlugin.HEAL_GOAL_CLASS, remap = false)
abstract class LichHealGoalMixin {
	// 原生 300 点回血启动条件读取换算回未强化尺度的当前生命。
	@WrapOperation(method = "m_8036_()Z", at = @At(value = "INVOKE", target = GraveyardMixinPlugin.GET_HEALTH),
			remap = false, require = 1, allow = 1)
	private float summyThreat$nativeHealthForThreshold(@Coerce LivingEntity lich, Operation<Float> original) {
		return original.call(lich) / GraveyardPhaseScale.ratio(lich);
	}

	// 原生 0.2 的治疗速率与阶段生命一起成长，其他治疗来源不变。
	@WrapOperation(method = "m_8037_()V", at = @At(value = "INVOKE", target = GraveyardMixinPlugin.HEAL),
			remap = false, require = 1, allow = 1)
	private void summyThreat$scaleHealing(@Coerce LivingEntity lich, float amount, Operation<Void> original) {
		original.call(lich, GraveyardPhaseScale.amount(lich, amount));
	}
}
