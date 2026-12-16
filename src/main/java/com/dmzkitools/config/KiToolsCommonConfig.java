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
    public static final ForgeConfigSpec.IntValue SURGE_SPEED_BONUS_PERCENT;
    public static final ForgeConfigSpec.BooleanValue ENABLE_POWER_RELEASE_SCALING;
    public static final ForgeConfigSpec.IntValue POWER_RELEASE_MAX_BONUS_PERCENT;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TRANSFORM_SPEED_BONUS;
    public static final ForgeConfigSpec.IntValue TRANSFORM_MAX_SPEED_BONUS_PERCENT;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_MIN_RESTORE;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_MAX_RESTORE;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_STABILIZE_MIN_MINUTES;
    public static final ForgeConfigSpec.IntValue KI_CRYSTAL_STABILIZE_MAX_MINUTES;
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

        b.comment("Ki Tool drain, Ki Surge resonance, and Ki Crystal restoration/stabilizer balance").push("balance");
        KI_COST_MULTIPLIER = b
                .comment("Global multiplier applied to Ki Tool energy consumption per block broken.")
                .defineInRange("kiCostMultiplier", 1.0, 0.0, 10.0);
        SURGE_SPEED_BONUS_PERCENT = b
                .comment("Percentage mining speed bonus granted while DragonMineZ's Ki Surge is active (0 = disabled).")
                .defineInRange("surgeSpeedBonusPercent", 20, 0, 100);
        ENABLE_POWER_RELEASE_SCALING = b
                .comment("If true, Power Release scales Ki Tool mining speed just like your character's power: suppresses speed below 100% (e.g. 50% release = 0.5x) and grants a bonus above 100% (up to 150% = 1.5x with Potential Unlock).")
                .define("enablePowerReleaseScaling", true);
        POWER_RELEASE_MAX_BONUS_PERCENT = b
                .comment("Maximum percentage speed bonus above 100% Power Release (e.g. 50 = up to 150% speed at 150% Power Release).")
                .defineInRange("powerReleaseMaxBonusPercent", 50, 0, 100);
        ENABLE_TRANSFORM_SPEED_BONUS = b
                .comment("If true, active transformations and stack forms (SSJ, Kaioken, God forms, modded forms) grant a capped logarithmic mining speed bonus.")
                .define("enableTransformSpeedBonus", true);
        TRANSFORM_MAX_SPEED_BONUS_PERCENT = b
                .comment("Maximum percentage mining speed bonus from active transformations/stack forms (prevents extreme multipliers from breaking balance).")
                .defineInRange("transformMaxSpeedBonusPercent", 50, 0, 150);
        KI_CRYSTAL_MIN_RESTORE = b
                .comment("Minimum random Ki restored when consuming a Ki Crystal.")
                .defineInRange("kiCrystalMinRestore", 20, 0, 10000);
        KI_CRYSTAL_MAX_RESTORE = b
                .comment("Maximum random Ki restored when consuming a Ki Crystal.")
                .defineInRange("kiCrystalMaxRestore", 200, 1, 50000);
        KI_CRYSTAL_STABILIZE_MIN_MINUTES = b
                .comment("Minimum random minutes added to an active enchanted Ki Tool timer via Shift + Right-Click with an unenchanted Ki Crystal.")
                .defineInRange("kiCrystalStabilizeMinMinutes", 3, 1, 30);
        KI_CRYSTAL_STABILIZE_MAX_MINUTES = b
                .comment("Maximum random minutes added to an active enchanted Ki Tool timer via Shift + Right-Click with an unenchanted Ki Crystal (capped at the tool's max duration).")
                .defineInRange("kiCrystalStabilizeMaxMinutes", 10, 1, 60);
        REFINED_CRYSTAL_MIN_RESTORE = b
                .comment("Minimum random Ki restored when consuming a Refined Ki Crystal.")
                .defineInRange("refinedCrystalMinRestore", 200, 0, 50000);
        REFINED_CRYSTAL_MAX_RESTORE = b
                .comment("Maximum random Ki restored when consuming a Refined Ki Crystal.")
                .defineInRange("refinedCrystalMaxRestore", 600, 1, 100000);
        b.pop();

        b.comment("Per-dimension Crystallized Ki Outcrop rarity (average 1 in N chunks with guaranteed minimum spacing; set to 0 to disable)").push("worldgen");
        OVERWORLD_CHUNK_RARITY = b
                .comment("Average chunks per Crystallized Ki outcrop in the Overworld (minimum separation scales automatically to prevent clustering).")
                .defineInRange("overworldChunkRarity", 90, 0, 2000);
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
