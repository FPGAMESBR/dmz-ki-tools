package com.dmzkitools.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server / Common configuration for DragonMineZ: Ki Tools (config/dmzkitools-common.toml).
 */
public final class KiToolsCommonConfig {
    public static final ForgeConfigSpec SPEC;

    // Enchantment timer & multi-enchantment penalty
    public static final ForgeConfigSpec.BooleanValue ENABLE_ENCHANT_TIMER;
    public static final ForgeConfigSpec.IntValue BASE_DURATION_MINUTES;
    public static final ForgeConfigSpec.IntValue MAX_DURATION_MINUTES;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MULTI_ENCHANT_PENALTY;
    public static final ForgeConfigSpec.IntValue PENALTY_MINUTES_PER_ENCHANT_LEVEL;
    public static final ForgeConfigSpec.IntValue MIN_DURATION_AFTER_PENALTY_MINUTES;

    // Balance & Ki Crystal energy restoration
    public static final ForgeConfigSpec.DoubleValue KI_COST_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_MIN_RESTORE;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_MAX_RESTORE;
    public static final ForgeConfigSpec.IntValue REFINED_CRYSTAL_MIN_RESTORE;
    public static final ForgeConfigSpec.IntValue REFINED_CRYSTAL_MAX_RESTORE;

    // Per-dimension worldgen rarity (1 in N chunks; 0 = disabled)
    public static final ForgeConfigSpec.IntValue OVERWORLD_CHUNK_RARITY;
    public static final ForgeConfigSpec.IntValue NAMEK_CHUNK_RARITY;
    public static final ForgeConfigSpec.IntValue MAKAI_LAYER_CHUNK_RARITY;
    public static final ForgeConfigSpec.IntValue OTHERWORLD_CHUNK_RARITY;
    public static final ForgeConfigSpec.IntValue MODDED_DIM_CHUNK_RARITY;

    // Auto-switch & safety locks (Low Ki + Combat)
    public static final ForgeConfigSpec.BooleanValue ENABLE_AUTO_SWITCH;
    public static final ForgeConfigSpec.IntValue AUTO_SWITCH_MIN_KI_PERCENT;
    public static final ForgeConfigSpec.BooleanValue AUTO_DISABLE_ON_LOW_KI;
    public static final ForgeConfigSpec.IntValue AUTO_SWITCH_COMBAT_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.BooleanValue AUTO_DISABLE_IN_COMBAT;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Enchantment duration and multi-enchantment balancing").push("enchantments");
        ENABLE_ENCHANT_TIMER = b
                .comment("If false, Ki Tool enchantments never expire until purged with a Refined Ki Crystal. Also disables the multi-enchantment duration penalty.")
                .define("enableEnchantTimer", true);
        BASE_DURATION_MINUTES = b
                .comment("Base active duration (in minutes) at Ki Manipulation Lv.1 and Ki Control Lv.1.")
                .defineInRange("baseDurationMinutes", 30, 1, 360);
        MAX_DURATION_MINUTES = b
                .comment("Maximum active duration (in minutes) at Ki Manipulation Lv.10 and Ki Control Lv.5.")
                .defineInRange("maxDurationMinutes", 120, 5, 720);
        ENABLE_MULTI_ENCHANT_PENALTY = b
                .comment("If true (and enableEnchantTimer is true), higher enchantment levels / stacked enchantments on a Ki Tool reduce its active duration.")
                .define("enableMultiEnchantPenalty", true);
        PENALTY_MINUTES_PER_ENCHANT_LEVEL = b
                .comment("Minutes subtracted from the tool's duration for each total enchantment level beyond 1 on the tool (e.g., Efficiency V + Fortune III = 8 total levels -> 7 * penalty).")
                .defineInRange("penaltyMinutesPerEnchantLevel", 5, 1, 30);
        MIN_DURATION_AFTER_PENALTY_MINUTES = b
                .comment("Minimum duration (in minutes) guaranteed even when many enchantments are stacked on one tool.")
                .defineInRange("minDurationAfterPenaltyMinutes", 5, 1, 120);
        b.pop();

        b.comment("Ki Tool drain and Ki Crystal restoration balance").push("balance");
        KI_COST_MULTIPLIER = b
                .comment("Global multiplier applied to Ki Tool energy consumption per block broken.")
                .defineInRange("kiCostMultiplier", 1.0, 0.0, 10.0);
        KI_CRYSTAL_MIN_RESTORE = b
                .comment("Minimum random Ki restored when consuming a Ki Crystal.")
                .defineInRange("kiCrystalMinRestore", 20, 0, 10000);
        KI_CRYSTAL_MAX_RESTORE = b
                .comment("Maximum random Ki restored when consuming a Ki Crystal.")
                .defineInRange("kiCrystalMaxRestore", 200, 1, 50000);
        REFINED_CRYSTAL_MIN_RESTORE = b
                .comment("Minimum random Ki restored when consuming a Refined Ki Crystal.")
                .defineInRange("refinedCrystalMinRestore", 200, 0, 50000);
        REFINED_CRYSTAL_MAX_RESTORE = b
                .comment("Maximum random Ki restored when consuming a Refined Ki Crystal.")
                .defineInRange("refinedCrystalMaxRestore", 600, 1, 100000);
        b.pop();

        b.comment("Per-dimension Crystallized Ki Outcrop rarity (1 in N chunks; set to 0 to disable in that dimension)").push("worldgen");
        OVERWORLD_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop in the Overworld.")
                .defineInRange("overworldChunkRarity", 75, 0, 2000);
        NAMEK_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop on Planet Namek.")
                .defineInRange("namekChunkRarity", 90, 0, 2000);
        MAKAI_LAYER_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop per Demon Realm (Makai) layer (rolled independently for each of the 3 levels).")
                .defineInRange("makaiLayerChunkRarity", 85, 0, 2000);
        OTHERWORLD_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop in Otherworld / Hell.")
                .defineInRange("otherworldChunkRarity", 70, 0, 2000);
        MODDED_DIM_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop in other modded surface dimensions.")
                .defineInRange("moddedDimensionChunkRarity", 80, 0, 2000);
        b.pop();

        b.comment("Automatic Ki Tool switching with Low-Ki, Combat, and empty-hand conflict safety locks").push("auto_switch");
        ENABLE_AUTO_SWITCH = b
                .comment("If true, automatically switches between Ki Pickaxe, Ki Axe, Ki Shovel, and Ki Hoe when mining blocks with an empty hand while a Ki Tool is active. Never touches hotbar slots or combat Ki Weapons.")
                .define("enableAutoSwitch", true);
        AUTO_SWITCH_MIN_KI_PERCENT = b
                .comment("Minimum Ki percentage (0-50%) required for Auto-Switch. Below this threshold, Auto-Switch pauses (and optionally deactivates the Ki Tool).")
                .defineInRange("autoSwitchMinKiPercent", 10, 0, 50);
        AUTO_DISABLE_ON_LOW_KI = b
                .comment("If true, automatically deactivates the active Ki Tool when your Ki drops below autoSwitchMinKiPercent (disabled by default; ignored in Creative mode; never affects combat Ki Weapons).")
                .define("autoDisableOnLowKi", false);
        AUTO_SWITCH_COMBAT_COOLDOWN_SECONDS = b
                .comment("Seconds after attacking or taking damage from an entity during which Auto-Switch is paused.")
                .defineInRange("autoSwitchCombatCooldownSeconds", 8, 0, 60);
        AUTO_DISABLE_IN_COMBAT = b
                .comment("If true, automatically deactivates the active Ki Tool when you enter combat so you can fight cleanly (never affects combat Ki Weapons).")
                .define("autoDisableInCombat", true);
        b.pop();

        SPEC = b.build();
    }

    private KiToolsCommonConfig() {}
}
