package com.summy.threat.mixin.extended_boss;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.mixin.LivingHealthAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class NamelessGuardianRestoreMixin {
	@Unique
	private static final ResourceLocation SUMMY_THREAT_NAMELESS_GUARDIAN = new ResourceLocation("eeeabsmobs", "nameless_guardian");

	@WrapOperation(method = "readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"), require = 1, allow = 1)
	private void summyThreat$restoreGuardianHealth(LivingEntity entity, float saved, Operation<Void> original) {
		if (!entity.level().isClientSide && saved < entity.getHealth()
				&& SUMMY_THREAT_NAMELESS_GUARDIAN.equals(EntityType.getKey(entity.getType()))) {
			// EEEAB 把下降的生命判作受击；仅在这次 NBT 恢复中按原版方式写入生命槽。
			entity.getEntityData().set(LivingHealthAccessor.summyThreat$healthData(), Mth.clamp(saved, 0.0F, entity.getMaxHealth()));
			return;
		}
		original.call(entity, saved);
	}
}
