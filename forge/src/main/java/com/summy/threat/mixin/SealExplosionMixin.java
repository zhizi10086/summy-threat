package com.summy.threat.mixin;

import com.summy.threat.legendary.TargetedAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

@Mixin(Explosion.class)
abstract class SealExplosionMixin {
    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void summyThreat$blast(Entity e, Vec3 delta, Operation<Void> original) {
        if (!(e instanceof Player p) || !TargetedAction.immobile(p)) original.call(e, delta);
    }
    @Inject(method = "explode", at = @At("RETURN"))
    private void summyThreat$motion(CallbackInfo ci) {
        ((Explosion) (Object) this).getHitPlayers().keySet().removeIf(TargetedAction::immobile);
    }
}
