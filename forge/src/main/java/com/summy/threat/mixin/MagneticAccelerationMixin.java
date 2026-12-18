package com.summy.threat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 位置按短步计算，原生加速度和阻力只作用于完整弹速。 */
@Mixin(AbstractHurtingProjectile.class)
abstract class MagneticAccelerationMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$accelerate(Vec3 step, double x, double y, double z, Operation<Vec3> original) {
        return original.call(MagneticFlight.fullSpeed((AbstractHurtingProjectile) (Object) this, step), x, y, z);
    }
}
