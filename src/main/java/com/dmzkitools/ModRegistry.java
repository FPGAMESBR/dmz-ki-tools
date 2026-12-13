package com.dmzkitools;

import com.dmzkitools.item.KiCrystalItem;
import com.dmzkitools.item.KiProxyTools;
import com.dmzkitools.item.RefinedKiCrystalItem;
import com.dmzkitools.worldgen.KiCrystalOutcropFeature;
import com.dmzkitools.worldgen.KiOutcropBiomeModifier;
import com.mojang.serialization.Codec;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRegistry {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, DmzKiToolsMod.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, DmzKiToolsMod.MOD_ID);
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, DmzKiToolsMod.MOD_ID);
    public static final DeferredRegister<Codec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, DmzKiToolsMod.MOD_ID);

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> KI_CRYSTAL_OUTCROP =
            FEATURES.register("ki_crystal_outcrop", () -> new KiCrystalOutcropFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Codec<KiOutcropBiomeModifier>> KI_OUTCROP_BIOME_MODIFIER =
            BIOME_MODIFIERS.register("add_ki_outcrop", () -> KiOutcropBiomeModifier.CODEC);

    private static Block createKiOreBlock(MapColor color) {
        return new DropExperienceBlock(
                BlockBehaviour.Properties.of()
                        .mapColor(color)
                        .requiresCorrectToolForDrops()
                        .strength(3.5f, 4.0f)
                        .sound(SoundType.AMETHYST)
                        .lightLevel(state -> 7),
                UniformInt.of(4, 8)
        );
    }

    public static final RegistryObject<Block> KI_CRYSTAL_ORE = BLOCKS.register("ki_crystal_ore",
            () -> createKiOreBlock(MapColor.DIAMOND));
    public static final RegistryObject<Block> NAMEK_KI_CRYSTAL_ORE = BLOCKS.register("namek_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.TERRACOTTA_ORANGE));
    public static final RegistryObject<Block> MAKAI_KI_CRYSTAL_ORE = BLOCKS.register("makai_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.COLOR_YELLOW));
    public static final RegistryObject<Block> DEMON_KI_CRYSTAL_ORE = BLOCKS.register("demon_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.NETHER));
    public static final RegistryObject<Block> TURQUOISE_KI_CRYSTAL_ORE = BLOCKS.register("turquoise_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.COLOR_CYAN));
    public static final RegistryObject<Block> ROCKY_KI_CRYSTAL_ORE = BLOCKS.register("rocky_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.DIRT));
    public static final RegistryObject<Block> HELL_KI_CRYSTAL_ORE = BLOCKS.register("hell_ki_crystal_ore",
            () -> createKiOreBlock(MapColor.COLOR_MAGENTA));

    public static final RegistryObject<Item> KI_CRYSTAL_ORE_ITEM = ITEMS.register("ki_crystal_ore",
            () -> new BlockItem(KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> NAMEK_KI_CRYSTAL_ORE_ITEM = ITEMS.register("namek_ki_crystal_ore",
            () -> new BlockItem(NAMEK_KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> MAKAI_KI_CRYSTAL_ORE_ITEM = ITEMS.register("makai_ki_crystal_ore",
            () -> new BlockItem(MAKAI_KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> DEMON_KI_CRYSTAL_ORE_ITEM = ITEMS.register("demon_ki_crystal_ore",
            () -> new BlockItem(DEMON_KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> TURQUOISE_KI_CRYSTAL_ORE_ITEM = ITEMS.register("turquoise_ki_crystal_ore",
            () -> new BlockItem(TURQUOISE_KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> ROCKY_KI_CRYSTAL_ORE_ITEM = ITEMS.register("rocky_ki_crystal_ore",
            () -> new BlockItem(ROCKY_KI_CRYSTAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> HELL_KI_CRYSTAL_ORE_ITEM = ITEMS.register("hell_ki_crystal_ore",
            () -> new BlockItem(HELL_KI_CRYSTAL_ORE.get(), new Item.Properties()));

    public static final RegistryObject<Item> KI_CRYSTAL = ITEMS.register("ki_crystal",
            () -> new KiCrystalItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> REFINED_KI_CRYSTAL = ITEMS.register("refined_ki_crystal",
            () -> new RefinedKiCrystalItem(new Item.Properties().stacksTo(16)));

    // Internal proxy tool items (not in creative tabs) for 100% compatibility with
    // Fortune, Silk Touch, Modded Enchantments, FallingTree, Tree Harvester, FTB Ultimine, etc.
    public static final RegistryObject<Item> KI_PROXY_PICKAXE = ITEMS.register("ki_proxy_pickaxe",
            KiProxyTools.KiProxyPickaxe::new);
    public static final RegistryObject<Item> KI_PROXY_AXE = ITEMS.register("ki_proxy_axe",
            KiProxyTools.KiProxyAxe::new);
    public static final RegistryObject<Item> KI_PROXY_SHOVEL = ITEMS.register("ki_proxy_shovel",
            KiProxyTools.KiProxyShovel::new);
    public static final RegistryObject<Item> KI_PROXY_HOE = ITEMS.register("ki_proxy_hoe",
            KiProxyTools.KiProxyHoe::new);

    private ModRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        FEATURES.register(modBus);
        BIOME_MODIFIERS.register(modBus);
        modBus.addListener(ModRegistry::addCreative);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(KI_CRYSTAL);
            event.accept(REFINED_KI_CRYSTAL);
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(KI_CRYSTAL_ORE_ITEM);
            event.accept(NAMEK_KI_CRYSTAL_ORE_ITEM);
            event.accept(MAKAI_KI_CRYSTAL_ORE_ITEM);
            event.accept(DEMON_KI_CRYSTAL_ORE_ITEM);
            event.accept(TURQUOISE_KI_CRYSTAL_ORE_ITEM);
            event.accept(ROCKY_KI_CRYSTAL_ORE_ITEM);
            event.accept(HELL_KI_CRYSTAL_ORE_ITEM);
        }
    }
}
