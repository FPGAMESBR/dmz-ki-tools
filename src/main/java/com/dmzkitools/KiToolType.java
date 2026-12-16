package com.dmzkitools;

import com.dmzkitools.config.KiToolsCommonConfig;
import com.dmzkitools.item.KiProxyTools;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Locale;

public enum KiToolType {
    PICKAXE("pickaxe"),
    AXE("axe"),
    SHOVEL("shovel"),
    HOE("hoe");

    private final String id;

    KiToolType(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    @Nullable
    public static KiToolType fromId(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        for (KiToolType type : values()) {
            if (type.id.equals(lower)) {
                return type;
            }
        }
        return null;
    }

    @Nullable
    public static StatsData getStatsData(Player player) {
        if (player == null) {
            return null;
        }
        return StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
    }

    /**
     * Returns the actively manifested Ki Tool when the player's hand is empty (or holding our
     * transient server-side proxy stack during block breaking) and kimanipulation is active.
     */
    @Nullable
    public static KiToolType getActiveTool(Player player) {
        if (player == null) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() && !KiProxyTools.isProxyItem(held)) {
            return null;
        }
        StatsData data = getStatsData(player);
        if (data == null) {
            return null;
        }
        if (!data.getSkills().isSkillActive("kimanipulation")) {
            return null;
        }
        return fromId(data.getStatus().getKiWeaponType());
    }

    public static int getManipulationLevel(StatsData data) {
        if (data == null) {
            return 1;
        }
        return Math.max(1, data.getSkills().getSkillLevel("kimanipulation"));
    }

    public static int getKiControlLevel(StatsData data) {
        if (data == null) {
            return 1;
        }
        return Math.max(1, data.getSkills().getSkillLevel("kicontrol"));
    }

    /**
     * Visual 3D model tier:
     *  kimanipulation 1..2  -> Tier 1 (Beginner / Raw geometric)
     *  kimanipulation 3..4  -> Tier 2 (Intermediate / Forged angular)
     *  kimanipulation 5..8  -> Tier 3 (Refined / Classic curved)
     *  kimanipulation 9..10 -> Tier 4 (Master / Ascended)
     */
    public static int getVisualTier(StatsData data) {
        int lvl = getManipulationLevel(data);
        if (lvl >= 9) {
            return 4;
        }
        if (lvl >= 5) {
            return 3;
        }
        if (lvl >= 3) {
            return 2;
        }
        return 1;
    }

    /**
     * Harvest tier progression matching vanilla Minecraft tiers:
     *  Lv 1     -> 0 (Wood)
     *  Lv 2-3   -> 1 (Stone: Iron, Copper, Lapis)
     *  Lv 4-5   -> 2 (Iron: Gold, Diamond, Redstone, Emerald)
     *  Lv 6-7   -> 3 (Diamond: Obsidian)
     *  Lv 8-10  -> 4 (Netherite: Ancient Debris & modded)
     */
    public static int getHarvestTier(StatsData data) {
        int lvl = getManipulationLevel(data);
        if (lvl >= 8) {
            return 4;
        }
        if (lvl >= 6) {
            return 3;
        }
        if (lvl >= 4) {
            return 2;
        }
        if (lvl >= 2) {
            return 1;
        }
        return 0;
    }

    public static float getMiningSpeed(StatsData data) {
        int lvl = getManipulationLevel(data);
        return switch (Math.min(lvl, 10)) {
            case 1 -> 2.0f;
            case 2 -> 3.5f;
            case 3 -> 4.8f;
            case 4 -> 6.0f;
            case 5 -> 7.0f;
            case 6 -> 8.0f;
            case 7 -> 8.8f;
            case 8 -> 9.6f;
            case 9 -> 10.6f;
            default -> 12.0f;
        };
    }

    /**
     * Power Release limiter & over-release bonus multiplier:
     *  - Below 100% release: scales down proportionally (e.g. 50% release -> 0.50x, min floor 0.15x)
     *  - At 100% release: 1.00x baseline
     *  - Above 100% (e.g. Potential Unlock up to 150%): up to 1.0 + powerReleaseMaxBonusPercent/100 (default 1.50x)
     */
    public static float getPowerReleaseMultiplier(StatsData data) {
        if (data == null || !KiToolsCommonConfig.ENABLE_POWER_RELEASE_SCALING.get()) {
            return 1.0f;
        }
        int release = Math.max(0, data.getResources().getPowerRelease());
        float maxMult = 1.0f + (KiToolsCommonConfig.POWER_RELEASE_MAX_BONUS_PERCENT.get() / 100.0f);
        float raw = release / 100.0f;
        return Math.max(0.15f, Math.min(maxMult, raw));
    }

    /**
     * Capped logarithmic transformation & stack-form mining speed multiplier:
     *  - Base form (1x): 1.00x
     *  - 2x form (e.g. Kaioken x2): ~1.12x
     *  - 4x form (e.g. SSJ): ~1.24x
     *  - 8x form (e.g. SSJ2/3): ~1.36x
     *  - 16x+ (God / Blue / UI / modded forms): smoothly capped at 1.0 + transformMaxSpeedBonusPercent/100 (default 1.50x)
     */
    public static float getTransformationSpeedMultiplier(StatsData data) {
        if (data == null || !KiToolsCommonConfig.ENABLE_TRANSFORM_SPEED_BONUS.get()) {
            return 1.0f;
        }
        if (!data.getCharacter().hasActiveForm() && !data.getCharacter().hasActiveStackForm()) {
            return 1.0f;
        }
        double formMult = Math.max(1.0, Math.max(
                data.getFormMultiplier("PWR"),
                data.getFormMultiplier("STR")));
        double stackMult = Math.max(1.0, Math.max(
                data.getStackFormMultiplier("PWR"),
                data.getStackFormMultiplier("STR")));
        double combined = formMult * stackMult;
        if (combined <= 1.01) {
            return 1.0f;
        }
        double maxBonus = KiToolsCommonConfig.TRANSFORM_MAX_SPEED_BONUS_PERCENT.get() / 100.0;
        double bonus = Math.min(maxBonus, (Math.log(combined) / Math.log(2.0)) * 0.12);
        return (float) (1.0 + Math.max(0.0, bonus));
    }

    /**
     * Inverted Ki cost formula:
     * - Higher kimanipulation (1..10) INCREASES Ki consumption per block (higher power/efficiency = higher drain).
     * - Higher kicontrol (2..5) REDUCES Ki Tool consumption by 17.5% per level above 1 (up to -70% at Lv 5).
     */
    public static float getBlockKiCost(StatsData data) {
        if (data == null) {
            return 4.0f;
        }
        int manip = Math.min(getManipulationLevel(data), 10);
        int control = Math.min(getKiControlLevel(data), 5);

        // Manipulation scales cost upward from 1.0x (Lv 1) to 3.25x (Lv 10)
        float manipMultiplier = 1.0f + (manip - 1) * 0.25f;
        // Ki Control reduces tool cost by 17.5% per level above 1 (Lv 2: -17.5%, Lv 3: -35%, Lv 4: -52.5%, Lv 5: -70%)
        float controlMultiplier = Math.max(0.30f, 1.0f - (control - 1) * 0.175f);

        float base = Math.max(3.0f, data.getMaxEnergy() * 0.0014f);
        float mult = KiToolsCommonConfig.KI_COST_MULTIPLIER.get().floatValue();
        if (mult <= 0.0f) {
            return 0.0f;
        }
        return Math.max(1.0f, base * manipMultiplier * controlMultiplier * mult);
    }

    /**
     * Duration (in game ticks, 20 ticks = 1 second) for the lightsaber-style Ki Tool
     * materialization animation when manifesting or switching tools.
     * Scales smoothly with Ki Manipulation:
     *  Lv 1  -> 11 ticks (550 ms)
     *  Lv 5  ->  7 ticks (350 ms)
     *  Lv 9  ->  3 ticks (150 ms)
     *  Lv 10 ->  2 ticks (100 ms, nearly instantaneous)
     */
    public static int getMaterializeTicks(StatsData data) {
        int lvl = Math.max(1, Math.min(getManipulationLevel(data), 10));
        return Math.max(2, 12 - lvl);
    }

    public static boolean hasEnoughKi(StatsData data, float cost) {
        return data != null && data.getResources().getCurrentEnergy() >= cost;
    }

    public static boolean consumeKi(Player player, StatsData data, float cost) {
        if (player.isCreative()) {
            return true;
        }
        if (!hasEnoughKi(data, cost)) {
            return false;
        }
        data.getResources().removeEnergy(cost);
        return true;
    }
}
