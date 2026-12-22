package com.summy.threat.network;

import com.summy.threat.legendary.TlResults;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import java.util.UUID;
import java.util.function.Supplier;

/** 一次主击的确认结果。只给追踪者发实体身份，不传另一端坐标或伤害。 */
public record TlResult(ResourceLocation dimension, long tick, int flags, int stacks,
                       int source, UUID sourceUuid, int target, UUID targetUuid) {
    public static final int SIPHON=1, BRIAR=2, ERODE=4, MOLTEN=8, SPROUT=16, WEAK=32, RENEW=64, CLEAR=128;

    public static void send(LivingEntity a, LivingEntity b, int flags, int stacks) {
        if (flags==0 || a.level().isClientSide || a.level().players().isEmpty()) return;
        var msg=new TlResult(a.level().dimension().location(),a.level().getGameTime(),flags,stacks,
                a.getId(),a.getUUID(),b.getId(),b.getUUID());
        // 远距离攻击两个端点可能由不同玩家追踪，交集在客户端按同刻合并。
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->b),msg);
        if (a!=b && (flags & (SIPHON|BRIAR))!=0)
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->a),msg);
    }
    static void encode(TlResult msg,FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.dimension).writeLong(msg.tick);
        buf.writeByte(msg.flags).writeByte(msg.stacks);
        buf.writeVarInt(msg.source).writeUUID(msg.sourceUuid);
        buf.writeVarInt(msg.target).writeUUID(msg.targetUuid);
    }
    static TlResult decode(FriendlyByteBuf buf) {
        return new TlResult(buf.readResourceLocation(),buf.readLong(),buf.readUnsignedByte(),buf.readUnsignedByte(),
                buf.readVarInt(),buf.readUUID(),buf.readVarInt(),buf.readUUID());
    }
    static void handle(TlResult msg,Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->TlResults.accept(msg));
        ctx.get().setPacketHandled(true);
    }
}
