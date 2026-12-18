package com.summy.threat.mixin;

import com.summy.threat.legendary.TargetedAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.Vec3;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.phys.HitResult;

@Mixin(Projectile.class)
abstract class MagneticProjectileMixin {
    @ModifyReturnValue(method = "canHitEntity", at = @At("RETURN"))
    private boolean summyThreat$returnArrow(boolean allowed, Entity other) {
        var p = (Projectile) (Object) this;
        return allowed || other == p.getOwner() && other.isPickable() && MagneticFlight.marked(p, other);
    }
    @Inject(method = "onHit", at = @At("RETURN"))
    private void summyThreat$finish(HitResult hit, CallbackInfo ci) {
        MagneticFlight.consumed((Projectile) (Object) this);
    }
}
