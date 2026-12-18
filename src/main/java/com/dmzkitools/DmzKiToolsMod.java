package com.dmzkitools;

import com.dmzkitools.config.KiToolsClientConfig;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.event.KiToolEvents;
import com.dmzkitools.network.KiToolsNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(DmzKiToolsMod.MOD_ID)
public class DmzKiToolsMod {
    public static final String MOD_ID = "dmzkitools";
    public static final Logger LOGGER = LogUtils.getLogger();

    @SuppressWarnings("removal")
    public DmzKiToolsMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, KiToolsCommonConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, KiToolsClientConfig.SPEC);

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModRegistry.register(modBus);
        modBus.addListener(this::onCommonSetup);

        MinecraftForge.EVENT_BUS.register(new KiToolEvents());
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(KiToolsNetwork::register);
        LOGGER.info("DragonMineZ Ki Tools v1.0.5 initialized.");
    }
}
