package com.dmzkitools.network;

import com.dmzkitools.DmzKiToolsMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class KiToolsNetwork {
    private static final String PROTOCOL_VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(DmzKiToolsMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    private KiToolsNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(
                packetId++,
                SyncKiToolsS2C.class,
                SyncKiToolsS2C::encode,
                SyncKiToolsS2C::decode,
                SyncKiToolsS2C::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
    }
}
