package com.dmzkitools.mixin;

import com.dmzkitools.KiToolType;
import com.dmzkitools.event.KiToolEvents;
import com.dmzkitools.item.KiProxyTools;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Transparently binds our virtual KiProxyToolItem (real PickaxeItem/AxeItem/ShovelItem/HoeItem
 * carrying the player's tier, speed, and active Ki Crystal enchantments) during destroyBlock.
 *
 * This guarantees 100% native compatibility with:
 * - Vanilla & Modded Enchantments (Fortune, Silk Touch, Efficiency, Auto-Smelt, Apotheosis, etc.)
 * - Loot Tables (MatchTool, ApplyBonusCount)
 * - Veinminer / FTB Ultimine / Ore Excavation / FallingTree / Tree Harvester
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    @Final
    protected ServerPlayer player;

    @Unique
    private int dmzkitools$swapDepth = 0;

    @Unique
    private int dmzkitools$swappedSlot = -1;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void dmzkitools$beforeDestroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (dmzkitools$swapDepth > 0) {
            dmzkitools$swapDepth++;
            return;
        }
        if (player == null || !player.getMainHandItem().isEmpty()) {
            return;
        }
        KiToolType tool = KiToolType.getActiveTool(player);
        if (tool == null || KiToolEvents.isToolUnavailable(player, tool)) {
            return;
        }
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return;
        }
        float cost = KiToolType.getBlockKiCost(data);
        if (!player.isCreative() && !KiToolType.hasEnoughKi(data, cost)) {
            return;
        }

        int slot = player.getInventory().selected;
        if (slot < 0 || slot >= player.getInventory().items.size()) {
            return;
        }

        ItemStack proxy = KiProxyTools.createProxyStack(player, tool, data);
        player.getInventory().items.set(slot, proxy);
        dmzkitools$swappedSlot = slot;
        dmzkitools$swapDepth = 1;
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void dmzkitools$afterDestroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (dmzkitools$swapDepth <= 0) {
            return;
        }
        dmzkitools$swapDepth--;
        if (dmzkitools$swapDepth == 0 && dmzkitools$swappedSlot >= 0) {
            if (dmzkitools$swappedSlot < player.getInventory().items.size()) {
                ItemStack current = player.getInventory().items.get(dmzkitools$swappedSlot);
                if (KiProxyTools.isProxyItem(current)) {
                    player.getInventory().items.set(dmzkitools$swappedSlot, ItemStack.EMPTY);
                }
            }
            dmzkitools$swappedSlot = -1;
        }
    }
}
