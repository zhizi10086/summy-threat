package com.summy.threat.network;

import com.summy.threat.legendary.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

record SealState(long token, int remaining, int units, int side) {
    static void encode(SealState p, FriendlyByteBuf b) {
        b.writeLong(p.token);
        b.writeVarInt(p.remaining).writeByte(p.units).writeByte(p.side);
    }
    static SealState decode(FriendlyByteBuf b) { return new SealState(b.readLong(), b.readVarInt(), b.readByte(), b.readByte()); }
    static void handle(SealState p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SealClient.sync(p.token, p.remaining, p.units, p.side));
        ctx.get().setPacketHandled(true);
    }
}
