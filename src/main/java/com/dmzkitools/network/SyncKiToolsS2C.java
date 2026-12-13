package com.dmzkitools.network;

import com.dmzkitools.data.KiToolInfusionData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncKiToolsS2C {
    private final CompoundTag data;

    public SyncKiToolsS2C(CompoundTag data) {
        this.data = data != null ? data : new CompoundTag();
    }

    public static void encode(SyncKiToolsS2C msg, FriendlyByteBuf buf) {
        buf.writeNbt(msg.data);
    }

    public static SyncKiToolsS2C decode(FriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        return new SyncKiToolsS2C(tag != null ? tag : new CompoundTag());
    }

    public static void handle(SyncKiToolsS2C msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> KiToolInfusionData.setClientCache(msg.data)));
        ctx.setPacketHandled(true);
    }
}
