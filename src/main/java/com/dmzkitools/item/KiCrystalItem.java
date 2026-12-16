package com.dmzkitools.item;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Universal Crystallized Ki gem.
 * - Unenchanted: Right-click consumes 1 crystal as a Ki Battery, restoring configurable random Ki (default 20..200).
 * - Enchanted (Table or Anvil with any vanilla/modded tool book): Right-click consumes 1 crystal,
 *   infuses compatible enchantments into the selected Ki Tool (with skill-scaled duration & optional
 *   multi-enchantment penalty, or permanent if timer is disabled), and restores random Ki.
 */
public class KiCrystalItem extends Item {
    public KiCrystalItem(Properties props) {
        super(props);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return stack.getCount() == 1;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 18;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return stack.getCount() == 1;
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return isAnyToolEnchantment(enchantment);
    }

    public static boolean isAnyToolEnchantment(Enchantment enchantment) {
        for (KiToolType type : KiToolType.values()) {
            if (isCompatibleWithTool(enchantment, type)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isCompatibleWithTool(Enchantment enchantment, KiToolType tool) {
        ItemStack dummy = KiProxyTools.createBaseDummy(tool);
        return enchantment.canEnchant(dummy) || enchantment.canApplyAtEnchantingTable(dummy);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    private static int rollKiGain(Level level) {
        int min = KiToolsCommonConfig.KI_CRYSTAL_MIN_RESTORE.get();
        int max = Math.max(min, KiToolsCommonConfig.KI_CRYSTAL_MAX_RESTORE.get());
        return min + (max > min ? level.getRandom().nextInt(max - min + 1) : 0);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return InteractionResultHolder.fail(stack);
        }

        Map<Enchantment, Integer> allEnchants = EnchantmentHelper.getEnchantments(stack);

        // Mode 1: Unenchanted Ki Crystal -> Shift+Right-Click stabilizes active enchanted tool timer; normal Right-Click = Ki Battery
        if (allEnchants.isEmpty()) {
            if (player.isShiftKeyDown()) {
                KiToolType selectedTool = KiToolType.fromId(data.getStatus().getKiWeaponType());
                if (selectedTool != null && KiToolInfusionData.isEnchanted(player, selectedTool)) {
                    Component toolName = Component.translatable("skill.dragonminez.kiweapon." + selectedTool.getId());
                    if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get() || KiToolInfusionData.isInfinite(player, selectedTool)) {
                        if (!level.isClientSide) {
                            player.displayClientMessage(
                                    Component.translatable("msg.dmzkitools.stabilize_infinite").withStyle(ChatFormatting.YELLOW),
                                    true);
                        }
                        return InteractionResultHolder.fail(stack);
                    }
                    if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                        int minM = KiToolsCommonConfig.KI_CRYSTAL_STABILIZE_MIN_MINUTES.get();
                        int maxM = Math.max(minM, KiToolsCommonConfig.KI_CRYSTAL_STABILIZE_MAX_MINUTES.get());
                        int rolledMin = minM + (maxM > minM ? level.getRandom().nextInt(maxM - minM + 1) : 0);
                        int addedTicks = KiToolInfusionData.stabilizeTimer(serverPlayer, selectedTool, rolledMin, data);
                        if (addedTicks <= 0) {
                            player.displayClientMessage(
                                    Component.translatable("msg.dmzkitools.stabilize_already_max", toolName)
                                            .withStyle(ChatFormatting.YELLOW),
                                    true);
                            return InteractionResultHolder.fail(stack);
                        }
                        int kiGain = rollKiGain(level);
                        data.getResources().addEnergy(kiGain);
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        int addedMins = Math.max(1, (int) Math.round(addedTicks / (60.0 * 20.0)));
                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.95f, 1.45f);
                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45f, 1.25f);
                        player.displayClientMessage(
                                Component.translatable("msg.dmzkitools.stabilized", toolName, addedMins, kiGain)
                                        .withStyle(ChatFormatting.AQUA),
                                true);
                    }
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }
            }

            if (!level.isClientSide) {
                int kiGain = rollKiGain(level);
                data.getResources().addEnergy(kiGain);
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.3f);
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.ki_restored", kiGain).withStyle(ChatFormatting.AQUA),
                        true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        // Mode 2: Enchanted Ki Crystal -> Infuse compatible enchantments into selected Ki Tool
        KiToolType selectedTool = KiToolType.fromId(data.getStatus().getKiWeaponType());
        if (selectedTool == null) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.no_tool_selected").withStyle(ChatFormatting.RED),
                        true);
            }
            return InteractionResultHolder.fail(stack);
        }

        Map<Enchantment, Integer> filtered = new LinkedHashMap<>();
        for (Map.Entry<Enchantment, Integer> entry : allEnchants.entrySet()) {
            if (isCompatibleWithTool(entry.getKey(), selectedTool)) {
                filtered.put(entry.getKey(), entry.getValue());
            }
        }

        Component toolName = Component.translatable("skill.dragonminez.kiweapon." + selectedTool.getId());
        if (filtered.isEmpty()) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.no_compatible_enchants", toolName)
                                .withStyle(ChatFormatting.RED),
                        true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            int kiGain = rollKiGain(level);
            data.getResources().addEnergy(kiGain);
            int finalTicks = KiToolInfusionData.infuse(serverPlayer, selectedTool, filtered, data);
            if (!player.isCreative()) {
                stack.shrink(1);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.15f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8f, 1.25f);
            if (finalTicks == KiToolInfusionData.INFINITE_SENTINEL) {
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.infused_infinite", toolName, filtered.size(), kiGain)
                                .withStyle(ChatFormatting.AQUA),
                        true);
            } else {
                int minutes = finalTicks / (60 * 20);
                player.displayClientMessage(
                        Component.translatable("msg.dmzkitools.infused_with_ki_time", toolName, filtered.size(), minutes, kiGain)
                                .withStyle(ChatFormatting.AQUA),
                        true);
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int min = KiToolsCommonConfig.KI_CRYSTAL_MIN_RESTORE.get();
        int max = Math.max(min, KiToolsCommonConfig.KI_CRYSTAL_MAX_RESTORE.get());
        tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.ki_range", min, max)
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.line1").withStyle(ChatFormatting.GRAY));
        if (KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
            int sMin = KiToolsCommonConfig.KI_CRYSTAL_STABILIZE_MIN_MINUTES.get();
            int sMax = Math.max(sMin, KiToolsCommonConfig.KI_CRYSTAL_STABILIZE_MAX_MINUTES.get());
            tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.stabilize", sMin, sMax)
                    .withStyle(ChatFormatting.DARK_AQUA));
        }

        // Dynamic client-side duration preview based on the player's current skills
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            Player clientPlayer = Minecraft.getInstance().player;
            if (clientPlayer == null) {
                return;
            }
            if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
                tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.duration_infinite")
                        .withStyle(ChatFormatting.GREEN));
                return;
            }
            StatsData data = KiToolType.getStatsData(clientPlayer);
            int baseMins = KiToolInfusionData.computeRawDurationMinutes(data);
            tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.duration_preview", baseMins)
                    .withStyle(ChatFormatting.GOLD));
            if (KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.get()) {
                int pen = KiToolsCommonConfig.PENALTY_MINUTES_PER_ENCHANT_LEVEL.get();
                tooltip.add(Component.translatable("tooltip.dmzkitools.ki_crystal.penalty_note", pen)
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        });
    }
}
