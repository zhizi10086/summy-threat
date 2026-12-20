package com.summy.threat.mixin;

import com.summy.threat.legendary.SealClient;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 相机围绕玩家转动；用原版避墙计算，退出时对齐原视角。 */
@Mixin(Camera.class)
abstract class SealCameraMixin {
    @Invoker("setRotation") protected abstract void summyThreat$setRotation(float yaw, float pitch);
    @Invoker("setPosition") protected abstract void summyThreat$setPosition(double x, double y, double z);
    @Invoker("getMaxZoom") protected abstract double summyThreat$getMaxZoom(double distance);
    @Invoker("move") protected abstract void summyThreat$move(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void summyThreat$orbitAroundBoundPlayer(BlockGetter level, Entity entity, boolean detached,
                                                   boolean mirrored, float partialTick, CallbackInfo ci) {
        if (!(entity instanceof LocalPlayer player) || SealClient.cameraTarget() != player) return;
        var position = player.getPosition(partialTick);
        double anchor = net.minecraft.util.Mth.lerp(SealClient.returnProgress(partialTick),
                player.getBbHeight() * .48, player.getEyeHeight());
        summyThreat$setRotation(SealClient.yaw(partialTick), SealClient.pitch(partialTick));
        summyThreat$setPosition(position.x, position.y + anchor, position.z);
        summyThreat$move(-summyThreat$getMaxZoom(SealClient.distance(partialTick)), 0, 0);
    }
}
