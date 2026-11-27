package com.summy.threat.mixin.extended_boss;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.eeeab.eeeabsmobs.sever.entity.EEEABMobEntity", remap = false)
abstract class NamelessGuardianCap {
	@ModifyExpressionValue(method = ExtendedBossMixinPlugin.CAP_METHOD,
			at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F"), remap = false, require = 1, allow = 1)
	private float summyThreat$scaleDamageCap(float nativeCap) {
		var boss = (LivingEntity) (Object) this;
		if (boss.level().isClientSide || !ScalingState.enabled()
				|| !EntityType.getKey(boss.getType()).toString().equals("eeeabsmobs:nameless_guardian")
				|| !boss.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| boss.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0 || !MonsterScaler.isBoss(boss)) return nativeCap;
		// 在共用的原生扣血路径内只替换此实体的额度；两个分支及原模组旁路按原样运行。
		return (float) (nativeCap * MonsterScaler.appliedHealthMultiplier(boss));
	}
}
