package com.summy.threat.mixin.magnetic;

import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 两版都在原生寻的后检测碰撞，travel 写位置后才扣重力。 */
@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.entity.spells.AbstractMagicProjectile", remap = false)
abstract class IronFlightMixin {
    @Inject(method = "handleHitDetection()V", at = @At("HEAD"))
    private void summyThreat$beforeMagic(CallbackInfo ci) {
        MagneticFlight.independent((Projectile) (Object) this);
    }
    @Inject(method = "travel()V", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/phys/Vec3;m_82549_(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private void summyThreat$afterTravel(CallbackInfo ci) {
        MagneticFlight.finishStep((Projectile) (Object) this);
    }
}
