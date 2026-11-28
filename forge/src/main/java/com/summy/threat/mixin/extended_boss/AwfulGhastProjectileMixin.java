package com.summy.threat.mixin.extended_boss;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.compat.stalwart.AwfulGhastDamageScaling;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = ExtendedBossMixinPlugin.AWFUL_GUN, remap = false)
abstract class AwfulGhastProjectileMixin {

	@WrapOperation(method = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V", at = @At(value = "INVOKE",
			target = "Lnet/mcreator/stalwartdungeons/procedures/AwfulGunBulletHitsPlayerProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V"),
			remap = false)
	private void summyThreat$scaleEntityImpact(LevelAccessor level, double x, double y, double z, Entity target,
			Entity projectile, Operation<Void> original) {
		AwfulGhastDamageScaling.withImpact((Projectile) projectile, level, x, y, z,
				() -> original.call(level, x, y, z, target, projectile));
	}

	@WrapOperation(method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V", at = @At(value = "INVOKE",
			target = "Lnet/mcreator/stalwartdungeons/procedures/AwfulGunBulletHitsBlockProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V"),
			remap = false)
	private void summyThreat$scaleBlockImpact(LevelAccessor level, double x, double y, double z, Operation<Void> original) {
		AwfulGhastDamageScaling.withImpact((Projectile) (Object) this, level, x, y, z,
				() -> original.call(level, x, y, z));
	}
}
