package com.summy.threat.network;

import com.summy.threat.legendary.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** 服务端独立验序、计时与累加，客户端不能上报进度。 */
record SealPress(long token, int sequence, int side) {
    static void encode(SealPress p, FriendlyByteBuf b) {
        b.writeLong(p.token);
        b.writeVarInt(p.sequence).writeByte(p.side);
    }
    static SealPress decode(FriendlyByteBuf b) { return new SealPress(b.readLong(), b.readVarInt(), b.readByte()); }
    static void handle(SealPress p, Supplier<NetworkEvent.Context> ctx) {
        var sender = ctx.get().getSender();
        if (sender != null) TargetedAction.input(sender, p.token, p.sequence, p.side);
        ctx.get().setPacketHandled(true);
    }
}
