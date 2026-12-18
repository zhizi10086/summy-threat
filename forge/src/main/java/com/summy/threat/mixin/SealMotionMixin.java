package com.summy.threat.mixin;

import com.summy.threat.legendary.TargetedAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Mixin(Entity.class)
abstract class SealMotionMixin {
    @Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
    private void summyThreat$push(double x, double y, double z, CallbackInfo ci) {
        if ((Object) this instanceof Player p && TargetedAction.immobile(p)) ci.cancel();
    }
}
