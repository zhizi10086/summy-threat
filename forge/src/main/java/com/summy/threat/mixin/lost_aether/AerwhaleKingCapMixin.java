package com.summy.threat.mixin.lost_aether;

import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = LostAetherMixinPlugin.WHALE_CLASS, remap = false)
abstract class AerwhaleKingCapMixin {
	@ModifyArg(method = LostAetherMixinPlugin.HURT,
			at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F"),
			index = 1, remap = false, require = 2, allow = 2)
	private float summyThreat$scaleDamageCap(float nativeCap) {
		var boss = (LivingEntity) (Object) this;
		if (boss.level().isClientSide || !ScalingState.enabled()
				|| !boss.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| boss.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0 || !MonsterScaler.isBoss(boss)) return nativeCap;
		// 原生最大生命为 500；保留常态 1% 和盾晕 3.6% 的单次损血额度。
		return (nativeCap / 500.0F) * boss.getMaxHealth();
	}
}
