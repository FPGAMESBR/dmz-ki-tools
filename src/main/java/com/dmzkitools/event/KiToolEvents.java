package com.dmzkitools.event;

import com.dmzkitools.KiToolType;
import com.dmzkitools.client.KiToolAnimState;
import com.dmzkitools.client.KiToolStrainState;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.dmzkitools.item.KiCrystalItem;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.stats.StatsData;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class KiToolEvents {
    private static final Map<UUID, Long> LAST_COMBAT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SWITCH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, KiToolType> LAST_ACTIVE_TOOL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> READY_AT_TICK = new ConcurrentHashMap<>();

    private static final class ServerStrainEntry {
        KiToolType tool;
        long lastHitMs;
        long continuousMs;
        long brokenUntilMs;
    }

    private static final Map<UUID, ServerStrainEntry> SERVER_STRAIN = new ConcurrentHashMap<>();
    private static final Map<UUID, BlockPos> LAST_INDESTRUCTIBLE_POS = new ConcurrentHashMap<>();

    private static boolean isIndestructibleBlock(Level level, BlockPos pos, BlockState state) {
        return !state.isAir() && state.getDestroySpeed(level, pos) < 0.0f;
    }

    private static void recordServerUnbreakableHit(ServerPlayer player, KiToolType tool, boolean fromClick) {
        if (player == null || tool == null) {
            return;
        }
        long now = System.currentTimeMillis();
        SERVER_STRAIN.compute(player.getUUID(), (k, e) -> {
            if (e == null || e.tool != tool) {
                if (!fromClick) {
                    return e;
                }
                e = new ServerStrainEntry();
                e.tool = tool;
                e.lastHitMs = now;
                e.continuousMs = 0L;
                e.brokenUntilMs = 0L;
                return e;
            }
            long gap = now - e.lastHitMs;
            if (!fromClick && gap > KiToolStrainState.CONTINUOUS_GAP_MS) {
                return e;
            }
            // Only keep broken while actively inside the broken stub hold window (continuous hitting);
            // once reforming begins (now > brokenUntilMs), never snap back to broken.
            if (e.brokenUntilMs > 0L) {
                if (now <= e.brokenUntilMs) {
                    e.brokenUntilMs = now + KiToolStrainState.BROKEN_HOLD_MS;
                    e.lastHitMs = now;
                    return e;
                }
                if (now < (e.brokenUntilMs + KiToolStrainState.REFORM_MS)) {
                    return e;
                }
                e.brokenUntilMs = 0L;
                e.continuousMs = 0L;
            }
            if (gap > 0L && gap <= KiToolStrainState.CONTINUOUS_GAP_MS) {
                e.continuousMs += gap;
            } else if (gap > KiToolStrainState.CONTINUOUS_GAP_MS) {
                e.continuousMs = 0L;
            }
            e.lastHitMs = now;
            if (e.continuousMs >= KiToolStrainState.SHATTER_THRESHOLD_MS) {
                e.continuousMs = 0L;
                e.brokenUntilMs = now + KiToolStrainState.BROKEN_HOLD_MS;
            }
            return e;
        });
    }

    /**
     * Returns true while the player's Ki Tool tip is shattered/broken or still reforming.
     */
    public static boolean isToolBroken(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return false;
        }
        if (player.level().isClientSide) {
            final boolean[] broken = {false};
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> broken[0] = KiToolStrainState.isTipBroken(player, tool));
            return broken[0];
        }
        ServerStrainEntry e = SERVER_STRAIN.get(player.getUUID());
        if (e == null || e.tool != tool || e.brokenUntilMs <= 0L) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now >= (e.brokenUntilMs + KiToolStrainState.REFORM_MS)) {
            SERVER_STRAIN.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /**
     * Returns true whenever the Ki Tool cannot grant bonuses (either still materializing OR tip is broken).
     */
    public static boolean isToolUnavailable(Player player, KiToolType tool) {
        return isToolMaterializing(player) || isToolBroken(player, tool);
    }

    /**
     * Returns true while the player's Ki Tool is still materializing (lightsaber-style ignition).
     * Used on both server & client to cleanly block tool bonuses until the Ki construct finishes forming.
     */
    public static boolean isToolMaterializing(Player player) {
        if (player == null) {
            return false;
        }
        if (player.level().isClientSide) {
            final boolean[] forming = {false};
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> forming[0] = KiToolAnimState.isMaterializing(player));
            return forming[0];
        }
        Long readyTick = READY_AT_TICK.get(player.getUUID());
        if (readyTick == null) {
            return false;
        }
        long now = player.level().getGameTime();
        if (now >= readyTick) {
            READY_AT_TICK.remove(player.getUUID());
            return false;
        }
        return true;
    }

    private static void triggerServerMaterialize(ServerPlayer player, KiToolType newTool, StatsData data) {
        UUID id = player.getUUID();
        if (newTool == null) {
            LAST_ACTIVE_TOOL.remove(id);
            READY_AT_TICK.remove(id);
            return;
        }
        LAST_ACTIVE_TOOL.put(id, newTool);
        int ticks = KiToolType.getMaterializeTicks(data);
        READY_AT_TICK.put(id, player.level().getGameTime() + ticks);
    }

    @Nullable
    private static KiToolType resolveBestTool(BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return KiToolType.PICKAXE;
        }
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return KiToolType.AXE;
        }
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return KiToolType.SHOVEL;
        }
        if (state.is(BlockTags.MINEABLE_WITH_HOE) || state.getBlock() instanceof CropBlock) {
            return KiToolType.HOE;
        }
        return null;
    }

    private static boolean isLowKi(Player player, StatsData data) {
        if (player.isCreative() || data == null) {
            return false;
        }
        int minPct = KiToolsCommonConfig.AUTO_SWITCH_MIN_KI_PERCENT.get();
        float maxKi = data.getMaxEnergy();
        float curKi = data.getResources().getCurrentEnergy();
        if (minPct > 0 && maxKi > 0.0f && (curKi / maxKi) * 100.0f < minPct) {
            return true;
        }
        return !KiToolType.hasEnoughKi(data, KiToolType.getBlockKiCost(data));
    }

    private static boolean isInCombat(ServerPlayer player) {
        int cooldownSec = KiToolsCommonConfig.AUTO_SWITCH_COMBAT_COOLDOWN_SECONDS.get();
        if (cooldownSec <= 0) {
            return false;
        }
        Long last = LAST_COMBAT_TICK.get(player.getUUID());
        if (last == null) {
            return false;
        }
        long elapsed = player.level().getGameTime() - last;
        return elapsed >= 0 && elapsed < (cooldownSec * 20L);
    }

    private static void deactivateKiTool(ServerPlayer player, StatsData data, String messageKey) {
        data.getSkills().setSkillActive("kimanipulation", false);
        NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(player), player);
        player.displayClientMessage(Component.translatable(messageKey).withStyle(ChatFormatting.YELLOW), true);
    }

    private static void handleEnterCombat(ServerPlayer player) {
        LAST_COMBAT_TICK.put(player.getUUID(), player.level().getGameTime());
        if (!KiToolsCommonConfig.AUTO_DISABLE_IN_COMBAT.get()) {
            return;
        }
        // Only deactivates if a Ki Tool (Pickaxe/Axe/Shovel/Hoe) is active — NEVER touches combat Ki Weapons!
        KiToolType active = KiToolType.getActiveTool(player);
        KiToolType prev = LAST_ACTIVE_TOOL.get(player.getUUID());
        if (active != prev) {
            triggerServerMaterialize(player, active, KiToolType.getStatsData(player));
        }
        if (active == null) {
            return;
        }
        StatsData data = KiToolType.getStatsData(player);
        if (data != null) {
            deactivateKiTool(player, data, "msg.dmzkitools.disabled_combat");
        }
    }

    /**
     * Automatic Ki Tool switching on Left-Click block interaction.
     * Runs at LOW priority so external hotbar auto-switch mods get first chance to swap a physical item;
     * if the player's hand is no longer empty, Ki Tool Auto-Switch immediately yields with zero conflict.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        // Client-side: trigger Ki tip strain ONLY when actually striking a block above current harvest tier
        // or an indestructible block like Bedrock (never triggered merely by looking via Jade/WTHIT!).
        if (event.getLevel().isClientSide) {
            Player clientPlayer = event.getEntity();
            if (!clientPlayer.isCreative()) {
                KiToolType active = KiToolType.getActiveTool(clientPlayer);
                if (active != null) {
                    BlockPos pos = event.getPos();
                    BlockState clicked = event.getLevel().getBlockState(pos);
                    StatsData clientData = KiToolType.getStatsData(clientPlayer);
                    boolean indestructible = isIndestructibleBlock(event.getLevel(), pos, clicked);
                    boolean aboveTier = clientData != null && matchesTool(active, clicked)
                            && !meetsTierRequirement(KiToolType.getHarvestTier(clientData), clicked);
                    if (indestructible || aboveTier) {
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KiToolStrainState.triggerStrain(clientPlayer, active));
                    }
                }
            }
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Lock 1 & 2: Must have empty hand (yields to hotbar auto-switch mods) & an active Ki Tool (never combat Ki Weapons)
        KiToolType current = KiToolType.getActiveTool(player);
        if (current == null) {
            return;
        }
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return;
        }
        BlockPos clickedPos = event.getPos();
        BlockState state = event.getLevel().getBlockState(clickedPos);
        // Track stubborn hits on indestructible blocks (Bedrock) or blocks above harvest tier
        if (!player.isCreative()) {
            boolean indestructible = isIndestructibleBlock(event.getLevel(), clickedPos, state);
            boolean aboveTier = !state.isAir() && matchesTool(current, state)
                    && !meetsTierRequirement(KiToolType.getHarvestTier(data), state);
            if (indestructible || aboveTier) {
                if (indestructible) {
                    LAST_INDESTRUCTIBLE_POS.put(player.getUUID(), clickedPos.immutable());
                } else {
                    LAST_INDESTRUCTIBLE_POS.remove(player.getUUID());
                }
                recordServerUnbreakableHit(player, current, true);
                return;
            }
        }
        LAST_INDESTRUCTIBLE_POS.remove(player.getUUID());
        if (!KiToolsCommonConfig.ENABLE_AUTO_SWITCH.get()) {
            return;
        }
        // Lock 3: Combat cooldown lock
        if (isInCombat(player)) {
            return;
        }
        // Lock 4: Low-Ki safety lock
        if (isLowKi(player, data)) {
            if (KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.get()) {
                deactivateKiTool(player, data, "msg.dmzkitools.disabled_low_ki");
            }
            return;
        }

        if (state.isAir() || matchesTool(current, state)) {
            return;
        }
        KiToolType best = resolveBestTool(state);
        if (best == null || best == current) {
            return;
        }

        // Lock 5: Anti-spam switch cooldown (4 ticks = 200ms)
        long now = player.level().getGameTime();
        Long lastSwitch = LAST_SWITCH_TICK.get(player.getUUID());
        if (lastSwitch != null && now - lastSwitch < 4L) {
            return;
        }
        LAST_SWITCH_TICK.put(player.getUUID(), now);

        data.getStatus().setKiWeaponType(best.getId());
        triggerServerMaterialize(player, best, data);
        NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(player), player);
    }

    @SubscribeEvent
    public void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity) {
            handleEnterCombat(player);
        }
    }

    @SubscribeEvent
    public void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() != null) {
            handleEnterCombat(player);
        }
    }

    private static boolean matchesTool(KiToolType tool, BlockState state) {
        return switch (tool) {
            case PICKAXE -> state.is(BlockTags.MINEABLE_WITH_PICKAXE);
            case AXE -> state.is(BlockTags.MINEABLE_WITH_AXE);
            case SHOVEL -> state.is(BlockTags.MINEABLE_WITH_SHOVEL);
            case HOE -> state.is(BlockTags.MINEABLE_WITH_HOE) || state.getBlock() instanceof CropBlock;
        };
    }

    private static boolean meetsTierRequirement(int kiTier, BlockState state) {
        if (state.is(Tags.Blocks.NEEDS_NETHERITE_TOOL)) {
            return kiTier >= 4;
        }
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
            return kiTier >= 3;
        }
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) {
            return kiTier >= 2;
        }
        if (state.is(BlockTags.NEEDS_STONE_TOOL)) {
            return kiTier >= 1;
        }
        return true;
    }

    @SubscribeEvent
    public void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        KiToolType tool = KiToolType.getActiveTool(player);
        if (tool == null || isToolUnavailable(player, tool)) {
            return;
        }
        BlockState state = event.getTargetBlock();
        if (!matchesTool(tool, state)) {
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
        if (meetsTierRequirement(KiToolType.getHarvestTier(data), state)) {
            event.setCanHarvest(true);
        }
    }

    @SubscribeEvent
    public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        KiToolType tool = KiToolType.getActiveTool(player);
        if (tool == null || isToolMaterializing(player)) {
            return;
        }
        BlockState state = event.getState();
        if (!matchesTool(tool, state)) {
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
        if (!meetsTierRequirement(KiToolType.getHarvestTier(data), state)) {
            if (player.level().isClientSide) {
                if (player.swinging) {
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KiToolStrainState.triggerStrain(player, tool));
                }
            } else if (player instanceof ServerPlayer serverPlayer) {
                recordServerUnbreakableHit(serverPlayer, tool, false);
            }
            return;
        }
        // Disable all speed & Efficiency bonuses while the striking tip is shattered/reforming!
        if (isToolBroken(player, tool)) {
            return;
        }

        float kiSpeed = KiToolType.getMiningSpeed(data);

        // Apply Efficiency enchantment bonus from active Ki Crystal infusion!
        Map<Enchantment, Integer> enchants = KiToolInfusionData.getEnchantments(player, tool);
        int effLevel = enchants.getOrDefault(Enchantments.BLOCK_EFFICIENCY, 0);
        if (effLevel > 0) {
            kiSpeed += (effLevel * effLevel + 1);
        }

        // Apply Power Release limiter/over-release bonus (e.g. 50% = 0.5x, 100% = 1.0x, 150% = 1.5x)
        kiSpeed *= KiToolType.getPowerReleaseMultiplier(data);

        // Apply capped logarithmic transformation & stack-form bonus (up to +50% default)
        kiSpeed *= KiToolType.getTransformationSpeedMultiplier(data);

        // Apply Ki Surge Overcharge resonance bonus while DMZ Ki Surge is active!
        int surgePct = KiToolsCommonConfig.SURGE_SPEED_BONUS_PERCENT.get();
        if (surgePct > 0 && data.getStatus().isSurgeActive()) {
            kiSpeed *= (1.0f + surgePct / 100.0f);
        }

        if (kiSpeed > event.getNewSpeed()) {
            event.setNewSpeed(kiSpeed);
        }
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        KiToolType tool = KiToolType.getActiveTool(player);
        if (tool == null || isToolUnavailable(player, tool)) {
            return;
        }
        BlockState state = event.getState();
        if (!matchesTool(tool, state)) {
            return;
        }
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return;
        }
        float blockCost = KiToolType.getBlockKiCost(data);
        KiToolType.consumeKi(player, data, blockCost);
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        KiToolType tool = KiToolType.getActiveTool(player);
        if (tool == null || tool == KiToolType.PICKAXE || isToolUnavailable(player, tool)) {
            return;
        }
        if (event.getFace() == Direction.DOWN && tool != KiToolType.AXE) {
            return;
        }

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        StatsData data = KiToolType.getStatsData(player);
        if (data == null) {
            return;
        }
        float cost = KiToolType.getBlockKiCost(data) * 0.6f;

        if (tool == KiToolType.HOE) {
            BlockState st = level.getBlockState(pos);
            if (!level.getBlockState(pos.above()).isAir()) {
                return;
            }
            Block b = st.getBlock();
            BlockState target = null;
            if (b == Blocks.GRASS_BLOCK || b == Blocks.DIRT || b == Blocks.DIRT_PATH) {
                target = Blocks.FARMLAND.defaultBlockState();
            } else if (b == Blocks.COARSE_DIRT) {
                target = Blocks.DIRT.defaultBlockState();
            }
            if (target != null) {
                if (!level.isClientSide) {
                    if (!KiToolType.consumeKi(player, data, cost)) {
                        return;
                    }
                    level.setBlock(pos, target, Block.UPDATE_ALL_IMMEDIATE);
                }
                level.playSound(player, pos, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                event.setCanceled(true);
            }
        } else if (tool == KiToolType.SHOVEL) {
            BlockState st = level.getBlockState(pos);
            Block b = st.getBlock();
            if (level.getBlockState(pos.above()).isAir()
                    && (b == Blocks.GRASS_BLOCK || b == Blocks.DIRT || b == Blocks.COARSE_DIRT
                    || b == Blocks.PODZOL || b == Blocks.MYCELIUM)) {
                if (!level.isClientSide) {
                    if (!KiToolType.consumeKi(player, data, cost)) {
                        return;
                    }
                    level.setBlock(pos, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
                }
                level.playSound(player, pos, SoundEvents.SHOVEL_FLATTEN, SoundSource.BLOCKS, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                event.setCanceled(true);
            }
        } else if (tool == KiToolType.AXE) {
            BlockState st = level.getBlockState(pos);
            BlockState stripped = st.getToolModifiedState(
                    new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, event.getHitVec()),
                    ToolActions.AXE_STRIP, false);
            if (stripped != null && stripped != st) {
                if (!level.isClientSide) {
                    if (!KiToolType.consumeKi(player, data, cost)) {
                        return;
                    }
                    level.setBlock(pos, stripped, Block.UPDATE_ALL_IMMEDIATE);
                }
                level.playSound(player, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                event.setCanceled(true);
            }
        }
    }

    /**
     * Allows combining Ki Crystal with ANY Enchanted Book (vanilla or modded) in an Anvil
     * as long as at least one enchantment applies to Pickaxe, Axe, Shovel, or Hoe.
     */
    @SubscribeEvent
    public void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (!(left.getItem() instanceof KiCrystalItem) || left.getCount() != 1) {
            return;
        }
        if (!(right.getItem() instanceof EnchantedBookItem)) {
            return;
        }

        Map<Enchantment, Integer> bookEnchants = EnchantmentHelper.getEnchantments(right);
        if (bookEnchants.isEmpty()) {
            return;
        }

        Map<Enchantment, Integer> resultEnchants = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(left));
        int cost = 0;
        boolean addedAny = false;

        for (Map.Entry<Enchantment, Integer> entry : bookEnchants.entrySet()) {
            Enchantment ench = entry.getKey();
            int bookLvl = entry.getValue();
            if (!KiCrystalItem.isAnyToolEnchantment(ench)) {
                continue;
            }
            // Check compatibility against already present enchantments
            boolean compatible = true;
            for (Enchantment existing : resultEnchants.keySet()) {
                if (existing != ench && !existing.isCompatibleWith(ench)) {
                    compatible = false;
                    break;
                }
            }
            if (!compatible) {
                continue;
            }
            int currentLvl = resultEnchants.getOrDefault(ench, 0);
            int nextLvl = (currentLvl == bookLvl && bookLvl < ench.getMaxLevel())
                    ? bookLvl + 1
                    : Math.max(currentLvl, bookLvl);
            if (nextLvl != currentLvl) {
                resultEnchants.put(ench, nextLvl);
                cost += Math.max(1, nextLvl * 2);
                addedAny = true;
            }
        }

        if (!addedAny) {
            return;
        }

        ItemStack out = left.copy();
        EnchantmentHelper.setEnchantments(resultEnchants, out);
        event.setOutput(out);
        event.setCost(Math.max(1, cost));
        event.setMaterialCost(1);
    }

    /**
     * Ticks the 30-minute enchantment timer ONLY while that Ki Tool is actively manifested.
     */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // Client-side continuous strain feed for indestructible blocks like Bedrock
        // (Vanilla returns early in getDestroyProgress before firing BreakSpeed on destroySpeed == -1)
        if (event.player.level().isClientSide) {
            Player clientPlayer = event.player;
            if (!clientPlayer.isCreative() && clientPlayer.swinging) {
                KiToolType active = KiToolType.getActiveTool(clientPlayer);
                if (active != null) {
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                        if (mc.player == clientPlayer && mc.hitResult instanceof BlockHitResult bhr
                                && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                            BlockPos targetPos = bhr.getBlockPos();
                            BlockState targetState = clientPlayer.level().getBlockState(targetPos);
                            if (isIndestructibleBlock(clientPlayer.level(), targetPos, targetState)) {
                                KiToolStrainState.triggerStrain(clientPlayer, active);
                            }
                        }
                    });
                }
            }
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        KiToolType active = KiToolType.getActiveTool(player);
        KiToolType prev = LAST_ACTIVE_TOOL.get(player.getUUID());
        if (active != prev) {
            triggerServerMaterialize(player, active, KiToolType.getStatsData(player));
        }
        if (active == null) {
            return;
        }
        // Server-side continuous strain feed while player keeps swinging at Bedrock / indestructible blocks
        if (!player.isCreative() && player.swinging) {
            BlockPos indPos = LAST_INDESTRUCTIBLE_POS.get(player.getUUID());
            if (indPos != null) {
                if (player.distanceToSqr(indPos.getX() + 0.5, indPos.getY() + 0.5, indPos.getZ() + 0.5) <= 49.0
                        && isIndestructibleBlock(player.level(), indPos, player.level().getBlockState(indPos))) {
                    recordServerUnbreakableHit(player, active, false);
                } else {
                    LAST_INDESTRUCTIBLE_POS.remove(player.getUUID());
                }
            }
        }
        // Periodic Low-Ki safety check (every 10 ticks, skipped in Creative)
        if (!player.isCreative()
                && KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.get()
                && (player.tickCount % 10 == 0)) {
            StatsData data = KiToolType.getStatsData(player);
            if (isLowKi(player, data)) {
                deactivateKiTool(player, data, "msg.dmzkitools.disabled_low_ki");
                return;
            }
        }
        boolean expired = KiToolInfusionData.tickActiveTool(player, active);
        if (expired) {
            Component toolName = Component.translatable("skill.dragonminez.kiweapon." + active.getId());
            player.displayClientMessage(
                    Component.translatable("msg.dmzkitools.expired", toolName).withStyle(ChatFormatting.YELLOW),
                    true);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StatsData data = KiToolType.getStatsData(player);
            if (data != null) {
                data.getSkills().refreshNonFormSkillMaxLevels();
            }
            KiToolInfusionData.sync(player);
        }
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            KiToolInfusionData.sync(player);
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            KiToolInfusionData.sync(player);
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        KiToolInfusionData.copyPersistent(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_COMBAT_TICK.remove(id);
        LAST_SWITCH_TICK.remove(id);
        LAST_ACTIVE_TOOL.remove(id);
        READY_AT_TICK.remove(id);
        SERVER_STRAIN.remove(id);
        LAST_INDESTRUCTIBLE_POS.remove(id);
    }
}
