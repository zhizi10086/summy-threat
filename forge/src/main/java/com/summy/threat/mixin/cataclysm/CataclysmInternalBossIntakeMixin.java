package com.summy.threat.mixin.cataclysm;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.combat.CataclysmBossIntake;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.IABoss_monster", remap = false)
public abstract class CataclysmInternalBossIntakeMixin implements CataclysmBossIntake {
	private static final String HURT = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z";
	private static final String SELF = "Lcom/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/IABoss_monster;";
	private static final String SUPER_HURT = "Lcom/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Internal_Animation_Monster;" + HURT;

	@ModifyExpressionValue(method = HURT, at = @At(value = "INVOKE", target = SELF + "DamageCap()F", ordinal = 0))
	private float summyThreat$cap(float original) {
		return CataclysmBossIntake.cap((LivingEntity) (Object) this, original);
	}

	// 线性结构只跳过原生折算，保留其成功分支供回退原档时使用。
	@ModifyExpressionValue(method = HURT, require = 0, at = @At(value = "INVOKE",
			target = SELF + "ReducedDamage(Lnet/minecraft/world/damagesource/DamageSource;)Z", ordinal = 0))
	private boolean summyThreat$skipLegacyReduction(boolean original) {
		return original && CataclysmBossIntake.profile((LivingEntity) (Object) this) == null;
	}

	// 桶结构的第二个标签检查只控制桶；线性结构第二个标签是回血冷却，保留原值。
	@WrapOperation(method = HURT, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/damagesource/DamageSource;m_269533_(Lnet/minecraft/tags/TagKey;)Z", ordinal = 1))
	private boolean summyThreat$skipBucket(DamageSource source, TagKey<DamageType> tag, Operation<Boolean> original) {
		return original.call(source, tag) || CataclysmBossIntake.DYNAMIC_BYPASS.equals(tag)
				&& CataclysmBossIntake.profile((LivingEntity) (Object) this) != null;
	}

	// 第一次父类调用是原生无敌旁路，继续原样通过。
	@WrapOperation(method = HURT, at = @At(value = "INVOKE", target = SUPER_HURT, ordinal = 1))
	private boolean summyThreat$settle(@Coerce LivingEntity receiver, DamageSource source, float amount,
			Operation<Boolean> original) {
		return CataclysmBossIntake.settle(receiver, source, amount,
				adjusted -> original.call(receiver, source, adjusted));
	}
}
