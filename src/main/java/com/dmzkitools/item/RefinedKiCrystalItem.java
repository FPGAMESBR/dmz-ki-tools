package com.dmzkitools.item;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Refined Ki Crystal (crafted from 4 Ki Crystals).
 * - Cannot be enchanted.
 * - Right-click consumes 1 crystal to:
 *   1) Purge all active enchantments from the currently selected Ki Tool (if any) before the timer ends.
 *   2) Restore a random amount of 200 to 600 Ki.
 */
public class RefinedKiCrystalItem extends Item {
    public RefinedKiCrystalItem(Properties props) {
        super(props);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 0;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            int min = KiToolsCommonConfig.REFINED_CRYSTAL_MIN_RESTORE.get();
            int max = Math.max(min, KiToolsCommonConfig.REFINED_CRYSTAL_MAX_RESTORE.get());
            int kiGain = min + (max > min ? level.getRandom().nextInt(max - min + 1) : 0);
            data.getResources().addEnergy(kiGain);

            KiToolType selectedTool = KiToolType.fromId(data.getStatus().getKiWeaponType());
            boolean purged = selectedTool != null && KiToolInfusionData.clearInfusion(serverPlayer, selectedTool);

            if (!player.isCreative()) {
                stack.shrink(1);
            }

            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 0.85f);
            if (purged) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.7f, 1.2f);
                Component toolName = Component.translatable("skill.dragonminez.kiweapon." + selectedTool.getId());
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.purged_with_ki", toolName, kiGain)
                                .withStyle(ChatFormatting.GOLD),
                        true);
            } else {
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.ki_restored", kiGain)
                                .withStyle(ChatFormatting.GOLD),
                        true);
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int min = KiToolsCommonConfig.REFINED_CRYSTAL_MIN_RESTORE.get();
        int max = Math.max(min, KiToolsCommonConfig.REFINED_CRYSTAL_MAX_RESTORE.get());
        tooltip.add(Component.translatable("tooltip.dmzkitools.refined_ki_crystal.ki_range", min, max)
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.dmzkitools.refined_ki_crystal.line2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.dmzkitools.refined_ki_crystal.line3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
