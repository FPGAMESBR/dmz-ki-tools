package com.dmzkitools.compat.jei;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.ModRegistry;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Optional native JEI integration (zero hard dependency — only loaded when JEI is installed).
 * Adds clean information pages explaining Ki Crystal infusion/stabilization, Refined Ki Crystal
 * purging, and where all 7 dimension/biome Crystallized Ki Ores generate.
 */
@JeiPlugin
public class DmzKiToolsJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(DmzKiToolsMod.MOD_ID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addIngredientInfo(
                new ItemStack(ModRegistry.KI_CRYSTAL.get()),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.dmzkitools.ki_crystal.info")
        );

        registration.addIngredientInfo(
                new ItemStack(ModRegistry.REFINED_KI_CRYSTAL.get()),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.dmzkitools.refined_ki_crystal.info")
        );

        registration.addIngredientInfo(
                List.of(
                        new ItemStack(ModRegistry.KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.ROCKY_KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.NAMEK_KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.DEMON_KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.TURQUOISE_KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.MAKAI_KI_CRYSTAL_ORE_ITEM.get()),
                        new ItemStack(ModRegistry.HELL_KI_CRYSTAL_ORE_ITEM.get())
                ),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.dmzkitools.ki_ores.info")
        );
    }
}
