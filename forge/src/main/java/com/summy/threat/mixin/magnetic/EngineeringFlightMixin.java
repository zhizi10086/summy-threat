package com.summy.threat.mixin.magnetic;

import com.summy.threat.legendary.MagneticArrowStep;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** 父类已按新路径碰撞。不能再用入场前的旧速度向前多扫一整刻墙面。 */
@Pseudo
@Mixin(targets = "blusunrize.immersiveengineering.common.entities.IEProjectileEntity", remap = false)
abstract class EngineeringFlightMixin implements com.summy.threat.legendary.EngineeringProjectile {
    @WrapOperation(method = "m_8119_()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;m_82549_(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$lookAhead(Vec3 start, Vec3 old, Operation<Vec3> original) {
        return ((MagneticArrowStep) this).summyThreat$guidedVelocity() == null ? original.call(start, old) : start;
    }
    @WrapOperation(method = "m_8119_()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;m_82490_(D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$drag(Vec3 old, double drag, Operation<Vec3> original) {
        Vec3 full = ((MagneticArrowStep) this).summyThreat$guidedVelocity();
        return original.call(full == null ? old : full, drag);
    }
}
