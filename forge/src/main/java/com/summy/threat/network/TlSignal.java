package com.summy.threat.network;

import com.summy.threat.legendary.TlVisuals;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;
import java.util.function.Supplier;

/** 仅发给已追踪者。只有援军的固定入场点使用坐标；隐身和狂怒不另同步运动。 */
public record TlSignal(Type type, ResourceLocation dimension, int id, UUID uuid, long tick, Vec3 ground, int seed) {
    public enum Type { ARRIVAL, PHASE, ENTER, RESUME, EXIT }

    private static TlSignal of(Type type, LivingEntity owner, Vec3 point, int seed) {
        return new TlSignal(type, owner.level().dimension().location(), owner.getId(), owner.getUUID(),
                owner.level().getGameTime(), point, seed);
    }

    public static void arrival(LivingEntity owner, LivingEntity child) {
        send(child, of(Type.ARRIVAL, owner, child.position(), child.getId()));
    }

    public static void phase(LivingEntity owner) {
        send(owner, of(Type.PHASE, owner, null, 0));
    }

    public static void frenzy(LivingEntity owner, boolean active) {
        if (owner.isAddedToWorld()) send(owner, of(active ? Type.ENTER : Type.EXIT, owner, null, 0));
    }

    public static void resume(ServerPlayer player, LivingEntity owner) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), of(Type.RESUME, owner, null, 0));
    }

    private static void send(LivingEntity entity, TlSignal packet) {
        if (!entity.level().isClientSide && !entity.level().players().isEmpty())
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    static void encode(TlSignal p, FriendlyByteBuf b) {
        b.writeEnum(p.type).writeResourceLocation(p.dimension);
        b.writeVarInt(p.id).writeUUID(p.uuid).writeLong(p.tick);
        if (p.type == Type.ARRIVAL) {
            b.writeDouble(p.ground.x).writeDouble(p.ground.y).writeDouble(p.ground.z);
            b.writeVarInt(p.seed);
        }
    }

    static TlSignal decode(FriendlyByteBuf b) {
        Type type = b.readEnum(Type.class);
        var dimension = b.readResourceLocation();
        int id = b.readVarInt();
        UUID uuid = b.readUUID();
        long tick = b.readLong();
        Vec3 point = type == Type.ARRIVAL ? new Vec3(b.readDouble(), b.readDouble(), b.readDouble()) : null;
        return new TlSignal(type, dimension, id, uuid, tick, point, point == null ? 0 : b.readVarInt());
    }

    static void handle(TlSignal p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TlVisuals.accept(p));
        ctx.get().setPacketHandled(true);
    }
}
