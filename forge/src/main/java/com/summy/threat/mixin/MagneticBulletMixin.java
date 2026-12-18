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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.function.Predicate;
import net.minecraft.world.phys.HitResult;

@Mixin(ProjectileUtil.class)
abstract class MagneticBulletMixin {
    @Inject(method = "getHitResultOnMoveVector", at = @At("HEAD"))
    private static void summyThreat$bullet(Entity entity, Predicate<Entity> filter, CallbackInfoReturnable<HitResult> ci) {
        MagneticFlight.bullet(entity, filter);
    }
}
