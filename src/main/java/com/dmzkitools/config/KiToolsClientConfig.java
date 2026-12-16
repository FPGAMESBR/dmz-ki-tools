package com.dmzkitools.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Client-side visual & HUD configuration for DragonMineZ: Ki Tools (config/dmzkitools-client.toml).
 * Also editable in-game inside DragonMineZ's V -> Config -> Visuals menu.
 */
public final class KiToolsClientConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue SHOW_HUD;
    public static final ForgeConfigSpec.IntValue HUD_STYLE;
    public static final ForgeConfigSpec.IntValue HUD_CORNER;
    public static final ForgeConfigSpec.DoubleValue HUD_SCALE;
    public static final ForgeConfigSpec.IntValue HUD_OFFSET_X;
    public static final ForgeConfigSpec.IntValue HUD_OFFSET_Y;
    public static final ForgeConfigSpec.BooleanValue SHOW_HUD_WHEN_INFINITE;
    public static final ForgeConfigSpec.BooleanValue LOW_TIME_WARNING_SOUND;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TOOL_SOUNDS;
    public static final ForgeConfigSpec.IntValue TOOL_POSE;
    public static final ForgeConfigSpec.IntValue ENCHANT_COLOR;
    public static final ForgeConfigSpec.IntValue TIP_STYLE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Ki Tool Enchantment HUD visuals (also configurable in DMZ V-Menu -> Config -> Visuals)").push("hud");
        SHOW_HUD = b
                .comment("Show the active Ki Tool enchantment & timer HUD overlay.")
                .define("showHud", true);
        HUD_STYLE = b
                .comment("HUD visual style: 0 = DMZ Radar, 1 = DMZ Compact, 2 = Scouter (Red/Orange), 3 = Classic Ki Badge, 4 = Capsule Corp, 5 = Ki Aura (Arcane).")
                .defineInRange("hudStyle", 0, 0, 5);
        HUD_CORNER = b
                .comment("Screen corner anchor: 0 = Bottom Right, 1 = Bottom Left, 2 = Top Right, 3 = Top Left.")
                .defineInRange("hudCorner", 0, 0, 3);
        HUD_SCALE = b
                .comment("HUD scale multiplier (0.5 to 2.0).")
                .defineInRange("hudScale", 1.0, 0.5, 2.0);
        HUD_OFFSET_X = b
                .comment("Horizontal pixel offset from the chosen corner (-300 to 300).")
                .defineInRange("hudOffsetX", 0, -300, 300);
        HUD_OFFSET_Y = b
                .comment("Vertical pixel offset from the chosen corner (-300 to 300).")
                .defineInRange("hudOffsetY", 0, -300, 300);
        SHOW_HUD_WHEN_INFINITE = b
                .comment("When enableEnchantTimer is false on the server, still show the HUD with an infinity symbol.")
                .define("showHudWhenInfinite", true);
        LOW_TIME_WARNING_SOUND = b
                .comment("Play a subtle chime when 1 minute remains on an enchanted Ki Tool.")
                .define("lowTimeWarningSound", true);
        ENABLE_TOOL_SOUNDS = b
                .comment("Play subtle crystalline Ki ignition, retract, and tip-reform audio cues.")
                .define("enableToolSounds", true);
        TOOL_POSE = b
                .comment("3rd-person & DMZ body-camera tool stance: 0 = Standard (Horizontal), 1 = Reverse (Swept Back), 2 = Low Side (Default — Angled Outward).")
                .defineInRange("toolPose", 2, 0, 2);
        ENCHANT_COLOR = b
                .comment("Enchantment Ki wrap color: 0 = Auto (Arcane), 1 = Violet, 2 = Gold, 3 = Cyan, 4 = Crimson, 5 = Emerald, 6 = Silver-White, 7 = Rose, 8 = Rainbow.")
                .defineInRange("enchantColor", 0, 0, 8);
        TIP_STYLE = b
                .comment("Ki Tool tip energy style: 0 = Normal (Default — Clean Smooth Tip), 1 = Spearhead (Arrowhead Crystal), 2 = Flame (Claw Energy).")
                .defineInRange("tipStyle", 0, 0, 2);
        b.pop();

        SPEC = b.build();
    }

    private KiToolsClientConfig() {}
}
