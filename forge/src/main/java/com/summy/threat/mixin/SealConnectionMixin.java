package com.summy.threat.mixin;

import com.summy.threat.legendary.TargetedAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** 在原版切回主线程之后校验，允许转头、自然下落及传送确认。 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SealConnectionMixin {
    // 1.20.1 Forge ????????? f_9743_ ? f_9766_?????????? Shadow ????????????????
    private static final java.lang.reflect.Field SUMMY_PLAYER = field("f_9743_");
    private static final java.lang.reflect.Field SUMMY_AWAITING = field("f_9766_");
    private ServerPlayer summyThreat$player() {
        try { return (ServerPlayer) SUMMY_PLAYER.get(this); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("????????", e); }
    }
    private net.minecraft.world.phys.Vec3 summyThreat$awaiting() {
        try { return (net.minecraft.world.phys.Vec3) SUMMY_AWAITING.get(this); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("?????????", e); }
    }
    private static java.lang.reflect.Field field(String name) {
        try {
            var f = ServerGamePacketListenerImpl.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    private static final String MAIN = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = MAIN, shift = At.Shift.AFTER), cancellable = true)
    private void summyThreat$move(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        ServerPlayer player = summyThreat$player();
        if (!TargetedAction.bound(player) || !packet.hasPosition() || summyThreat$awaiting() != null) return;
        double dx = packet.getX(player.getX()) - player.getX(), dz = packet.getZ(player.getZ()) - player.getZ();
        double dy = packet.getY(player.getY()) - player.getY();
        if (dx * dx + dz * dz > 1e-8 || dy > 1e-5 || dy < -4.1) {
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            ci.cancel();
        }
    }

    // 切槽和容器点击在客户端有预测，拒绝时回送权威状态，避免出现幽灵物品。
    @Inject(method = "handleSetCarriedItem", at = @At(value = "INVOKE", target = MAIN, shift = At.Shift.AFTER), cancellable = true)
    private void summyThreat$slot(CallbackInfo ci) {
        ServerPlayer player = summyThreat$player();
        if (!TargetedAction.bound(player)) return;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(player.getInventory().selected));
        ci.cancel();
    }

    @Inject(method = {"handleContainerClick", "handleContainerButtonClick", "handlePickItem", "handlePlaceRecipe", "handleSelectTrade"},
            at = @At(value = "INVOKE", target = MAIN, shift = At.Shift.AFTER), cancellable = true)
    private void summyThreat$container(CallbackInfo ci) {
        ServerPlayer player = summyThreat$player();
        if (!TargetedAction.bound(player)) return;
        player.containerMenu.sendAllDataToRemote();
        ci.cancel();
    }

    @Inject(method = {"handleInteract", "handleUseItem", "handleUseItemOn", "handlePlayerAction", "handlePlayerCommand"},
            at = @At(value = "INVOKE", target = MAIN, shift = At.Shift.AFTER), cancellable = true)
    private void summyThreat$action(CallbackInfo ci) {
        if (TargetedAction.bound(summyThreat$player())) ci.cancel();
    }
}
