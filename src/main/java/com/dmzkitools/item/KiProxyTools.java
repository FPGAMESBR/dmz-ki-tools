package com.dmzkitools.item;

import com.dmzkitools.KiToolType;
import com.dmzkitools.ModRegistry;
import com.dmzkitools.data.KiToolInfusionData;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.TierSortingRegistry;

import java.util.Map;

/**
 * Internal proxy tool items extending vanilla PickaxeItem, AxeItem, ShovelItem, and HoeItem.
 * Used transparently during block breaking and digging checks so vanilla and modded enchantments
 * (Fortune, Silk Touch, Efficiency, Apotheosis, etc.) and Veinminer / FallingTree / Tree Harvester /
 * FTB Ultimine mods recognize the player as holding the exact required tool with all active enchantments.
 */
public final class KiProxyTools {
    public static final String TAG_TIER = "dmz_ki_tier";
    public static final String TAG_SPEED = "dmz_ki_speed";

    private KiProxyTools() {}

    public static Tier tierFromLevel(int tierLevel) {
        return switch (tierLevel) {
            case 0 -> Tiers.WOOD;
            case 1 -> Tiers.STONE;
            case 2 -> Tiers.IRON;
            case 3 -> Tiers.DIAMOND;
            default -> Tiers.NETHERITE;
        };
    }

    public static ItemStack createBaseDummy(KiToolType tool) {
        return switch (tool) {
            case PICKAXE -> new ItemStack(ModRegistry.KI_PROXY_PICKAXE.get());
            case AXE -> new ItemStack(ModRegistry.KI_PROXY_AXE.get());
            case SHOVEL -> new ItemStack(ModRegistry.KI_PROXY_SHOVEL.get());
            case HOE -> new ItemStack(ModRegistry.KI_PROXY_HOE.get());
        };
    }

    public static ItemStack createProxyStack(Player player, KiToolType tool, StatsData data) {
        ItemStack stack = createBaseDummy(tool);
        stack.getOrCreateTag().putInt(TAG_TIER, KiToolType.getHarvestTier(data));
        stack.getOrCreateTag().putFloat(TAG_SPEED, KiToolType.getMiningSpeed(data));

        Map<Enchantment, Integer> enchants = KiToolInfusionData.getEnchantments(player, tool);
        if (!enchants.isEmpty()) {
            EnchantmentHelper.setEnchantments(enchants, stack);
        }
        return stack;
    }

    public static boolean isProxyItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof KiProxyPickaxe
                || item instanceof KiProxyAxe
                || item instanceof KiProxyShovel
                || item instanceof KiProxyHoe;
    }

    private static float readSpeed(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(TAG_SPEED)
                ? stack.getTag().getFloat(TAG_SPEED)
                : 2.0f;
    }

    private static Tier readTier(ItemStack stack) {
        int lvl = stack.hasTag() && stack.getTag().contains(TAG_TIER)
                ? stack.getTag().getInt(TAG_TIER)
                : 0;
        return tierFromLevel(lvl);
    }

    public static class KiProxyPickaxe extends PickaxeItem {
        public KiProxyPickaxe() {
            super(Tiers.NETHERITE, 1, -2.8f, new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                    && TierSortingRegistry.isCorrectTierForDrops(readTier(stack), state);
        }

        @Override
        public float getDestroySpeed(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? readSpeed(stack) : 1.0f;
        }
    }

    public static class KiProxyAxe extends AxeItem {
        public KiProxyAxe() {
            super(Tiers.NETHERITE, 5.0f, -3.0f, new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_AXE)
                    && TierSortingRegistry.isCorrectTierForDrops(readTier(stack), state);
        }

        @Override
        public float getDestroySpeed(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_AXE) ? readSpeed(stack) : 1.0f;
        }
    }

    public static class KiProxyShovel extends ShovelItem {
        public KiProxyShovel() {
            super(Tiers.NETHERITE, 1.5f, -3.0f, new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                    && TierSortingRegistry.isCorrectTierForDrops(readTier(stack), state);
        }

        @Override
        public float getDestroySpeed(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? readSpeed(stack) : 1.0f;
        }
    }

    public static class KiProxyHoe extends HoeItem {
        public KiProxyHoe() {
            super(Tiers.NETHERITE, -4, 0.0f, new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_HOE)
                    && TierSortingRegistry.isCorrectTierForDrops(readTier(stack), state);
        }

        @Override
        public float getDestroySpeed(ItemStack stack, BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_HOE) ? readSpeed(stack) : 1.0f;
        }
    }
}
