package com.dmzkitools.data;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.network.KiToolsNetwork;
import com.dmzkitools.network.SyncKiToolsS2C;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stores active Ki Crystal enchantment infusions per Ki Tool on the player's persistent NBT.
 * - Duration scales from baseDurationMinutes (default 30 min at Lv 1/1) up to maxDurationMinutes
 *   (default 120 min at Lv 10/5), or infinite when enableEnchantTimer = false.
 * - Multi-enchantment duration penalty: each extra enchantment beyond the 1st on the tool
 *   deducts penaltyMinutesPerExtraEnchant (down to minDurationAfterPenaltyMinutes).
 *   Automatically disabled when enableEnchantTimer = false, or independently via enableMultiEnchantPenalty.
 * - Smart merging: never downgrades an existing higher-level enchantment and preserves compatible enchants.
 */
public final class KiToolInfusionData {
    public static final String ROOT_TAG = "dmzkitools_infusions";
    public static final int INFINITE_SENTINEL = -1;

    private static CompoundTag clientCache = new CompoundTag();

    private KiToolInfusionData() {}

    public static void setClientCache(CompoundTag tag) {
        clientCache = tag != null ? tag.copy() : new CompoundTag();
    }

    /**
     * Computes raw scaled infusion duration in minutes (before multi-enchantment penalty):
     *   Base (Lv 1/1) -> baseDurationMinutes (default 30)
     *   Max  (Lv 10/5) -> maxDurationMinutes (default 120)
     *   60% of scaling comes from kimanipulation (1..10), 40% from kicontrol (1..5).
     */
    public static int computeRawDurationMinutes(StatsData data) {
        int base = KiToolsCommonConfig.BASE_DURATION_MINUTES.get();
        int max = Math.max(base, KiToolsCommonConfig.MAX_DURATION_MINUTES.get());
        int manip = Math.max(1, Math.min(KiToolType.getManipulationLevel(data), 10));
        int control = Math.max(1, Math.min(KiToolType.getKiControlLevel(data), 5));

        double manipFrac = (manip - 1) / 9.0;
        double controlFrac = (control - 1) / 4.0;
        double bonus = (max - base) * (0.60 * manipFrac + 0.40 * controlFrac);
        return Math.max(1, (int) Math.round(base + bonus));
    }

    /**
     * Computes effective infusion duration in minutes after applying the dynamic level-based
     * enchantment penalty (higher enchantment levels & stacked enchants consume more duration).
     */
    public static int computeEffectiveDurationMinutes(StatsData data, Map<Enchantment, Integer> enchants) {
        int raw = computeRawDurationMinutes(data);
        if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()
                || !KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.get()
                || enchants == null || enchants.isEmpty()) {
            return raw;
        }
        int totalLevels = 0;
        for (Integer lvl : enchants.values()) {
            if (lvl != null && lvl > 0) {
                totalLevels += lvl;
            }
        }
        if (totalLevels <= 1) {
            return raw;
        }
        int penalty = (totalLevels - 1) * KiToolsCommonConfig.PENALTY_MINUTES_PER_ENCHANT_LEVEL.get();
        int floor = Math.min(raw, KiToolsCommonConfig.MIN_DURATION_AFTER_PENALTY_MINUTES.get());
        return Math.max(floor, raw - penalty);
    }

    public static CompoundTag getRoot(Player player) {
        if (player == null) {
            return new CompoundTag();
        }
        if (player.level().isClientSide) {
            return clientCache;
        }
        CompoundTag persisted = player.getPersistentData();
        if (!persisted.contains(ROOT_TAG, CompoundTag.TAG_COMPOUND)) {
            persisted.put(ROOT_TAG, new CompoundTag());
        }
        return persisted.getCompound(ROOT_TAG);
    }

    public static void copyPersistent(Player oldPlayer, Player newPlayer) {
        if (oldPlayer.getPersistentData().contains(ROOT_TAG, CompoundTag.TAG_COMPOUND)) {
            newPlayer.getPersistentData().put(ROOT_TAG, oldPlayer.getPersistentData().getCompound(ROOT_TAG).copy());
        }
    }

    /**
     * Merges incoming compatible enchantments into the tool, ALWAYS keeping the highest level
     * of any existing enchantment (never downgrading or silently replacing conflicting enchants).
     * Returns the final duration in ticks, or INFINITE_SENTINEL (-1) when the timer is disabled.
     */
    public static int infuse(ServerPlayer player, KiToolType tool, Map<Enchantment, Integer> incoming, StatsData data) {
        Map<Enchantment, Integer> merged = new LinkedHashMap<>(getEnchantments(player, tool));

        for (Map.Entry<Enchantment, Integer> e : incoming.entrySet()) {
            Enchantment ench = e.getKey();
            int newLvl = e.getValue();
            if (ench == null || newLvl <= 0) {
                continue;
            }
            if (merged.containsKey(ench)) {
                merged.put(ench, Math.max(merged.get(ench), newLvl));
                continue;
            }
            boolean compatible = true;
            for (Enchantment existing : merged.keySet()) {
                if (!existing.isCompatibleWith(ench)) {
                    compatible = false;
                    break;
                }
            }
            if (compatible) {
                merged.put(ench, newLvl);
            }
        }

        boolean timerEnabled = KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get();
        int targetTicks;
        CompoundTag entry = new CompoundTag();
        if (!timerEnabled) {
            targetTicks = INFINITE_SENTINEL;
            entry.putBoolean("infinite", true);
            entry.putInt("ticks", 1);
            entry.putInt("maxTicks", 1);
        } else {
            int minutes = computeEffectiveDurationMinutes(data, merged);
            targetTicks = minutes * 60 * 20;
            entry.putBoolean("infinite", false);
            entry.putInt("ticks", targetTicks);
            entry.putInt("maxTicks", targetTicks);
        }

        CompoundTag enchTag = new CompoundTag();
        for (Map.Entry<Enchantment, Integer> e : merged.entrySet()) {
            ResourceLocation id = ForgeRegistries.ENCHANTMENTS.getKey(e.getKey());
            if (id != null && e.getValue() > 0) {
                enchTag.putInt(id.toString(), e.getValue());
            }
        }
        entry.put("enchants", enchTag);

        CompoundTag root = getRoot(player);
        root.put(tool.getId(), entry);
        sync(player);
        return targetTicks;
    }

    /**
     * Recharges/stabilizes an already-enchanted Ki Tool's active timer by addMinutes (capped at its
     * current effective maximum duration).
     * Returns:
     *  -2 if the tool is not enchanted
     *  -1 if the enchantment timer is infinite
     *   0 if the timer is already at maximum
     *  >0 = actual added ticks
     */
    public static int stabilizeTimer(ServerPlayer player, KiToolType tool, int addMinutes, StatsData data) {
        if (player == null || tool == null || !isEnchanted(player, tool)) {
            return -2;
        }
        if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get() || isInfinite(player, tool)) {
            return -1;
        }
        CompoundTag root = getRoot(player);
        CompoundTag entry = root.getCompound(tool.getId());
        int currentTicks = Math.max(0, entry.getInt("ticks"));
        int maxTicks = computeEffectiveDurationMinutes(data, getEnchantments(player, tool)) * 60 * 20;
        if (maxTicks <= 0) {
            maxTicks = Math.max(1, entry.getInt("maxTicks"));
        }
        if (currentTicks >= maxTicks) {
            return 0;
        }
        int addTicks = Math.max(1, addMinutes) * 60 * 20;
        int nextTicks = Math.min(maxTicks, currentTicks + addTicks);
        int actualAdded = nextTicks - currentTicks;
        entry.putInt("ticks", nextTicks);
        entry.putInt("maxTicks", maxTicks);
        sync(player);
        return actualAdded;
    }

    /**
     * Clears all active enchantments and timer from the given Ki Tool (used by Refined Ki Crystal).
     */
    public static boolean clearInfusion(ServerPlayer player, KiToolType tool) {
        if (player == null || tool == null) {
            return false;
        }
        CompoundTag root = getRoot(player);
        boolean had = root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)
                && (isInfinite(player, tool) || getRemainingTicks(player, tool) > 0);
        if (had) {
            root.remove(tool.getId());
            sync(player);
        }
        return had;
    }

    public static boolean isInfinite(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return false;
        }
        CompoundTag root = getRoot(player);
        if (!root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)) {
            return false;
        }
        return root.getCompound(tool.getId()).getBoolean("infinite");
    }

    public static boolean isEnchanted(Player player, KiToolType tool) {
        return (isInfinite(player, tool) || getRemainingTicks(player, tool) > 0)
                && !getEnchantments(player, tool).isEmpty();
    }

    public static int getRemainingTicks(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return 0;
        }
        CompoundTag root = getRoot(player);
        if (!root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)) {
            return 0;
        }
        return Math.max(0, root.getCompound(tool.getId()).getInt("ticks"));
    }

    public static int getMaxTicks(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return 1;
        }
        CompoundTag root = getRoot(player);
        if (!root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)) {
            return 1;
        }
        CompoundTag entry = root.getCompound(tool.getId());
        int max = entry.getInt("maxTicks");
        return max > 0 ? max : Math.max(1, entry.getInt("ticks"));
    }

    public static Map<Enchantment, Integer> getEnchantments(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return Collections.emptyMap();
        }
        CompoundTag root = getRoot(player);
        if (!root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)) {
            return Collections.emptyMap();
        }
        CompoundTag entry = root.getCompound(tool.getId());
        boolean inf = entry.getBoolean("infinite");
        if ((!inf && entry.getInt("ticks") <= 0) || !entry.contains("enchants", CompoundTag.TAG_COMPOUND)) {
            return Collections.emptyMap();
        }
        CompoundTag enchTag = entry.getCompound("enchants");
        Map<Enchantment, Integer> map = new LinkedHashMap<>();
        for (String key : enchTag.getAllKeys()) {
            ResourceLocation rl = ResourceLocation.tryParse(key);
            if (rl == null) {
                continue;
            }
            Enchantment ench = ForgeRegistries.ENCHANTMENTS.getValue(rl);
            int lvl = enchTag.getInt(key);
            if (ench != null && lvl > 0) {
                map.put(ench, lvl);
            }
        }
        return map;
    }

    public static boolean tickActiveTool(ServerPlayer player, KiToolType tool) {
        CompoundTag root = getRoot(player);
        if (!root.contains(tool.getId(), CompoundTag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag entry = root.getCompound(tool.getId());

        // Respect live enableEnchantTimer config changes
        if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
            if (!entry.getBoolean("infinite")) {
                entry.putBoolean("infinite", true);
                sync(player);
            }
            return false;
        }
        if (entry.getBoolean("infinite")) {
            // Timer was re-enabled: assign a fresh duration based on player's current stats & enchant levels
            StatsData data = KiToolType.getStatsData(player);
            int freshTicks = computeEffectiveDurationMinutes(data, getEnchantments(player, tool)) * 60 * 20;
            entry.putBoolean("infinite", false);
            entry.putInt("ticks", freshTicks);
            entry.putInt("maxTicks", freshTicks);
            sync(player);
            return false;
        }

        int ticks = entry.getInt("ticks");
        if (ticks <= 0) {
            root.remove(tool.getId());
            return false;
        }
        ticks--;
        if (ticks <= 0) {
            root.remove(tool.getId());
            sync(player);
            return true;
        }

        // Dynamically adjust active timer whenever Ki Manipulation, Ki Control, or config changes!
        if (ticks % 20 == 0) {
            StatsData data = KiToolType.getStatsData(player);
            int newMaxTicks = computeEffectiveDurationMinutes(data, getEnchantments(player, tool)) * 60 * 20;
            int oldMaxTicks = entry.getInt("maxTicks");
            if (oldMaxTicks <= 0) {
                oldMaxTicks = newMaxTicks;
            }
            if (newMaxTicks != oldMaxTicks) {
                if (newMaxTicks > oldMaxTicks) {
                    ticks = Math.min(newMaxTicks, ticks + (newMaxTicks - oldMaxTicks));
                } else {
                    ticks = Math.min(ticks, newMaxTicks);
                }
                entry.putInt("maxTicks", newMaxTicks);
            }
            entry.putInt("ticks", ticks);
            sync(player);
        } else {
            entry.putInt("ticks", ticks);
        }
        return false;
    }

    public static void sync(ServerPlayer player) {
        CompoundTag root = getRoot(player);
        KiToolsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncKiToolsS2C(root.copy()));
    }
}
