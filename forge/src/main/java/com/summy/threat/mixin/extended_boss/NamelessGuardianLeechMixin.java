package com.summy.threat.mixin.extended_boss;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = ExtendedBossMixinPlugin.GUARDIAN_CLASS, remap = false)
abstract class NamelessGuardianLeechMixin {
	@WrapOperation(method = ExtendedBossMixinPlugin.LEECH_METHOD,
			at = @At(value = "INVOKE", target = ExtendedBossMixinPlugin.LEECH_MAX_HEALTH), remap = false, require = 1, allow = 1)
	private float summyThreat$excludeThreatHealthFromLeech(@Coerce LivingEntity guardian, Operation<Float> original) {
		if (guardian.level().isClientSide || !ScalingState.enabled()
				|| !guardian.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| guardian.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0 || !MonsterScaler.isBoss(guardian)) {
			return original.call(guardian);
		}
		// EEEAB 继续处理攻击、减疗与强制吸血；这个公式项只移除 ST 的生命修饰。
		return MonsterScaler.healthWithoutThreatMultiplier(guardian);
	}
}
