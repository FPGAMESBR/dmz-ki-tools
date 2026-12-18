package com.dmzkitools.client;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.dmzkitools.event.KiToolEvents;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;

/**
 * Strictly client-only helper called exclusively via DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)
 * from common/server classes (KiToolEvents, KiCrystalItem).
 *
 * Isolating every Minecraft.getInstance() / LocalPlayer / client-state reference inside this class
 * guarantees that common classes never generate synthetic lambda methods referencing client-only
 * classes — preventing NoClassDefFoundError crashes on Dedicated Servers.
 */
public final class KiToolClientHooks {
    private KiToolClientHooks() {}

    public static void handleClientTick(Player clientPlayer, KiToolType active) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == clientPlayer && mc.hitResult instanceof BlockHitResult bhr
                && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            BlockPos targetPos = bhr.getBlockPos();
            BlockState targetState = clientPlayer.level().getBlockState(targetPos);
            if (KiToolEvents.isIndestructibleBlock(clientPlayer.level(), targetPos, targetState)) {
                KiToolStrainState.triggerStrain(clientPlayer, active);
            }
        }
    }

    public static void triggerStrain(Player player, KiToolType tool) {
        KiToolStrainState.triggerStrain(player, tool);
    }

    public static boolean isMaterializing(Player player) {
        return KiToolAnimState.isMaterializing(player);
    }

    public static boolean isTipBroken(Player player, KiToolType tool) {
        return KiToolStrainState.isTipBroken(player, tool);
    }

    public static void appendKiCrystalTooltip(List<Component> tooltip) {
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
    }
}
