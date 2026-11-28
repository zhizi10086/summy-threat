package com.summy.threat.mixin.meetyourfight;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = MeetYourFightMixinPlugin.FORTUNA_CLASS, remap = false)
abstract class DameFortunaFinisherMixin {
	// 第一处父类调用只在原生判断阶段为 6 且输入大于 1 时执行。
	@WrapOperation(method = MeetYourFightMixinPlugin.HURT, at = @At(value = "INVOKE",
			target = MeetYourFightMixinPlugin.PARENT_HURT, ordinal = 0), remap = false, require = 1, allow = 1)
	private boolean summyThreat$keepNativeFinisher(@Coerce LivingEntity boss, DamageSource source, float amount,
			Operation<Boolean> original) {
		return MonsterScaler.withoutThreatArmor(boss, () -> original.call(boss, source, amount));
	}
}
