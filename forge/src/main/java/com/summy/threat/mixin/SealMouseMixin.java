package com.summy.threat.mixin;

import com.summy.threat.legendary.SealClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 镜头环绕只更新本地相机，不改变受控玩家朝向。 */
@Mixin(MouseHandler.class)
abstract class SealMouseMixin {
    @Redirect(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void summyThreat$orbitCameraOnly(net.minecraft.client.player.LocalPlayer player, double dx, double dy) {
        if (SealClient.controlled()) SealClient.orbit(dx, dy);
        else player.turn(dx, dy);
    }
}
