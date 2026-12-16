package com.dmzkitools.mixin;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.config.KiToolsClientConfig;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.dragonminez.client.gui.character.ConfigMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Consumer;

/**
 * Injects Ki Tools HUD & visual preferences directly into DragonMineZ's V-Menu -> Config -> Visuals,
 * and (in Singleplayer / Local Host) adds Enchantment Timer (Infinite) & Multi-Enchant Penalty
 * toggles inside V-Menu -> Config -> Gameplay, live-synced with the .toml config files.
 *
 * NOTE: ConfigMenuScreen.number(...) parameter order is (Category, key, ConfigType, INITIAL, MIN, MAX, setter).
 */
@Mixin(value = ConfigMenuScreen.class, remap = false)
public abstract class ConfigMenuScreenMixin {

    @Unique private static final String KEY_SHOW_HUD = "config.kiToolsShowHud";
    @Unique private static final String KEY_HUD_STYLE = "config.kiToolsHudStyle";
    @Unique private static final String KEY_HUD_CORNER = "config.kiToolsHudCorner";
    @Unique private static final String KEY_HUD_SCALE = "config.kiToolsHudScale";
    @Unique private static final String KEY_HUD_OFFSET_X = "config.kiToolsHudOffsetX";
    @Unique private static final String KEY_HUD_OFFSET_Y = "config.kiToolsHudOffsetY";
    @Unique private static final String KEY_SHOW_INFINITE = "config.kiToolsShowHudInfinite";
    @Unique private static final String KEY_LOW_TIME_SOUND = "config.kiToolsLowTimeSound";
    @Unique private static final String KEY_TOOL_SOUNDS = "config.kiToolsSounds";
    @Unique private static final String KEY_TOOL_POSE = "config.kiToolsPose";
    @Unique private static final String KEY_ENCHANT_COLOR = "config.kiToolsEnchantColor";
    @Unique private static final String KEY_TIP_STYLE = "config.kiToolsTipStyle";
    @Unique private static final String KEY_ENCHANT_TIMER = "config.kiToolsEnchantTimer";
    @Unique private static final String KEY_MULTI_PENALTY = "config.kiToolsMultiPenalty";
    @Unique private static final String KEY_AUTO_SWITCH = "config.kiToolsAutoSwitch";
    @Unique private static final String KEY_DISABLE_COMBAT = "config.kiToolsDisableCombat";
    @Unique private static final String KEY_DISABLE_LOW_KI = "config.kiToolsDisableLowKi";
    @Unique private static final String KEY_POWER_RELEASE_SCALE = "config.kiToolsPowerReleaseScale";
    @Unique private static final String KEY_TRANSFORM_BONUS = "config.kiToolsTransformBonus";

    @Unique private static boolean dmzkitools$reflectionInit = false;
    @Unique private static Object dmzkitools$catVisuals;
    @Unique private static Object dmzkitools$catGameplay;
    @Unique private static Object dmzkitools$typeInt;
    @Unique private static Object dmzkitools$typeFloat;
    @Unique private static Method dmzkitools$toggleMethod;
    @Unique private static Method dmzkitools$numberMethod;
    @Unique private static Method dmzkitools$findOptionMethod;
    @Unique private static Field dmzkitools$optKeyField;
    @Unique private static Field dmzkitools$optValueField;
    @Unique private static Field dmzkitools$optSetterField;

    @Unique
    private static boolean dmzkitools$ensureReflection() {
        if (dmzkitools$reflectionInit) {
            return dmzkitools$toggleMethod != null;
        }
        dmzkitools$reflectionInit = true;
        try {
            Class<?> screenCls = ConfigMenuScreen.class;
            Class<?> catCls = Class.forName("com.dragonminez.client.gui.character.ConfigMenuScreen$Category");
            Class<?> typeCls = Class.forName("com.dragonminez.client.gui.character.ConfigMenuScreen$ConfigType");
            Class<?> optCls = Class.forName("com.dragonminez.client.gui.character.ConfigMenuScreen$ConfigOption");

            dmzkitools$catVisuals = Enum.valueOf(catCls.asSubclass(Enum.class), "VISUALS");
            dmzkitools$catGameplay = Enum.valueOf(catCls.asSubclass(Enum.class), "GAMEPLAY");
            dmzkitools$typeInt = Enum.valueOf(typeCls.asSubclass(Enum.class), "INT");
            dmzkitools$typeFloat = Enum.valueOf(typeCls.asSubclass(Enum.class), "FLOAT");

            dmzkitools$toggleMethod = screenCls.getDeclaredMethod("toggle", catCls, String.class, boolean.class, Consumer.class);
            dmzkitools$toggleMethod.setAccessible(true);

            dmzkitools$numberMethod = screenCls.getDeclaredMethod("number", catCls, String.class, typeCls,
                    float.class, float.class, float.class, Consumer.class);
            dmzkitools$numberMethod.setAccessible(true);

            dmzkitools$findOptionMethod = screenCls.getDeclaredMethod("findOption", String.class);
            dmzkitools$findOptionMethod.setAccessible(true);

            dmzkitools$optKeyField = optCls.getDeclaredField("key");
            dmzkitools$optKeyField.setAccessible(true);

            dmzkitools$optValueField = optCls.getDeclaredField("value");
            dmzkitools$optValueField.setAccessible(true);

            dmzkitools$optSetterField = optCls.getDeclaredField("setter");
            dmzkitools$optSetterField.setAccessible(true);
            return true;
        } catch (Throwable t) {
            DmzKiToolsMod.LOGGER.warn("Could not bind DMZ ConfigMenuScreen hook: {}", t.getMessage());
            return false;
        }
    }

    @Inject(method = "initializeConfigOptions", at = @At("TAIL"))
    private void dmzkitools$addOptions(CallbackInfo ci) {
        if (!dmzkitools$ensureReflection()) {
            return;
        }
        try {
            // Visuals category (Client HUD preferences) — number(cat, key, type, INITIAL, MIN, MAX, setter)
            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_SHOW_HUD,
                    KiToolsClientConfig.SHOW_HUD.get(), (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.SHOW_HUD.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_STYLE, dmzkitools$typeInt,
                    KiToolsClientConfig.HUD_STYLE.get().floatValue(), 0.0f, 5.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_STYLE.set(Math.max(0, Math.min(5, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_CORNER, dmzkitools$typeInt,
                    KiToolsClientConfig.HUD_CORNER.get().floatValue(), 0.0f, 3.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_CORNER.set(Math.max(0, Math.min(3, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_SCALE, dmzkitools$typeFloat,
                    KiToolsClientConfig.HUD_SCALE.get().floatValue(), 0.5f, 2.0f, (Consumer<Float>) v -> {
                        double clamped = Math.max(0.5, Math.min(2.0, Math.round(v * 20.0) / 20.0));
                        KiToolsClientConfig.HUD_SCALE.set(clamped);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_OFFSET_X, dmzkitools$typeInt,
                    KiToolsClientConfig.HUD_OFFSET_X.get().floatValue(), -300.0f, 300.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_OFFSET_X.set(Math.max(-300, Math.min(300, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_OFFSET_Y, dmzkitools$typeInt,
                    KiToolsClientConfig.HUD_OFFSET_Y.get().floatValue(), -300.0f, 300.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_OFFSET_Y.set(Math.max(-300, Math.min(300, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_SHOW_INFINITE,
                    KiToolsClientConfig.SHOW_HUD_WHEN_INFINITE.get(), (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.SHOW_HUD_WHEN_INFINITE.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_LOW_TIME_SOUND,
                    KiToolsClientConfig.LOW_TIME_WARNING_SOUND.get(), (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.LOW_TIME_WARNING_SOUND.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_TOOL_SOUNDS,
                    KiToolsClientConfig.ENABLE_TOOL_SOUNDS.get(), (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.ENABLE_TOOL_SOUNDS.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_TOOL_POSE, dmzkitools$typeInt,
                    KiToolsClientConfig.TOOL_POSE.get().floatValue(), 0.0f, 2.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.TOOL_POSE.set(Math.max(0, Math.min(2, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_ENCHANT_COLOR, dmzkitools$typeInt,
                    KiToolsClientConfig.ENCHANT_COLOR.get().floatValue(), 0.0f, 8.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.ENCHANT_COLOR.set(Math.max(0, Math.min(8, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_TIP_STYLE, dmzkitools$typeInt,
                    KiToolsClientConfig.TIP_STYLE.get().floatValue(), 0.0f, 2.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.TIP_STYLE.set(Math.max(0, Math.min(2, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            // Gameplay category (Singleplayer / Local Host only — live toggles for infinite timer & penalty!)
            Minecraft mc = Minecraft.getInstance();
            if (mc.isLocalServer()) {
                boolean timerOn = KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get();
                boolean penaltyOn = timerOn && KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.get();

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_ENCHANT_TIMER,
                        timerOn, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.set(v);
                            if (!v) {
                                // Automatically disable & lock Enchant Level Penalty when Timer is turned OFF
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(false);
                                try {
                                    Object penOpt = dmzkitools$findOptionMethod.invoke(this, KEY_MULTI_PENALTY);
                                    if (penOpt != null) {
                                        dmzkitools$optValueField.setFloat(penOpt, 0.0f);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_MULTI_PENALTY,
                        penaltyOn, (Consumer<Boolean>) v -> {
                            if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(false);
                            } else {
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(v);
                            }
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_AUTO_SWITCH,
                        KiToolsCommonConfig.ENABLE_AUTO_SWITCH.get(), (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_AUTO_SWITCH.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_DISABLE_COMBAT,
                        KiToolsCommonConfig.AUTO_DISABLE_IN_COMBAT.get(), (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.AUTO_DISABLE_IN_COMBAT.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_DISABLE_LOW_KI,
                        KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.get(), (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_POWER_RELEASE_SCALE,
                        KiToolsCommonConfig.ENABLE_POWER_RELEASE_SCALING.get(), (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_POWER_RELEASE_SCALING.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_TRANSFORM_BONUS,
                        KiToolsCommonConfig.ENABLE_TRANSFORM_SPEED_BONUS.get(), (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_TRANSFORM_SPEED_BONUS.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });
            }
        } catch (Throwable t) {
            DmzKiToolsMod.LOGGER.warn("Failed adding Ki Tools options to DMZ ConfigMenuScreen: {}", t.getMessage());
        }
    }

    /**
     * 1) Ensures HUD Style (0..5) and HUD Corner (0..3) always step by exact ±1 with wrap-around.
     * 2) Locks Enchant Level Penalty to OFF whenever Enchantment Timer is OFF.
     */
    @SuppressWarnings("unchecked")
    @Inject(method = "modifyConfigValue", at = @At("HEAD"), cancellable = true)
    private void dmzkitools$handleCustomModify(@Coerce Object option, int delta, CallbackInfo ci) {
        if (option == null || !dmzkitools$ensureReflection()) {
            return;
        }
        try {
            String key = (String) dmzkitools$optKeyField.get(option);
            if (KEY_MULTI_PENALTY.equals(key) && !KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
                dmzkitools$optValueField.setFloat(option, 0.0f);
                ci.cancel();
                return;
            }
            int count = KEY_HUD_STYLE.equals(key) ? 6
                    : (KEY_HUD_CORNER.equals(key) ? 4
                    : (KEY_TOOL_POSE.equals(key) ? 3
                    : (KEY_ENCHANT_COLOR.equals(key) ? 9
                    : (KEY_TIP_STYLE.equals(key) ? 3 : 0))));
            if (count > 0) {
                int step = delta >= 0 ? 1 : -1;
                int cur = Math.round(dmzkitools$optValueField.getFloat(option));
                int next = ((cur + step) % count + count) % count;
                dmzkitools$optValueField.setFloat(option, (float) next);
                Consumer<Float> setter = (Consumer<Float>) dmzkitools$optSetterField.get(option);
                if (setter != null) {
                    setter.accept((float) next);
                }
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "valueText", at = @At("HEAD"), cancellable = true)
    private void dmzkitools$formatCustomValues(@Coerce Object option, CallbackInfoReturnable<String> cir) {
        if (option == null || !dmzkitools$ensureReflection()) {
            return;
        }
        try {
            String key = (String) dmzkitools$optKeyField.get(option);
            if (KEY_HUD_STYLE.equals(key)) {
                int idx = Math.max(0, Math.min(5, Math.round(dmzkitools$optValueField.getFloat(option))));
                cir.setReturnValue(Component.translatable("gui.dmzkitools.hud_style." + idx).getString());
            } else if (KEY_HUD_CORNER.equals(key)) {
                int idx = Math.max(0, Math.min(3, Math.round(dmzkitools$optValueField.getFloat(option))));
                cir.setReturnValue(Component.translatable("gui.dmzkitools.hud_corner." + idx).getString());
            } else if (KEY_TOOL_POSE.equals(key)) {
                int idx = Math.max(0, Math.min(2, Math.round(dmzkitools$optValueField.getFloat(option))));
                cir.setReturnValue(Component.translatable("gui.dmzkitools.tool_pose." + idx).getString());
            } else if (KEY_ENCHANT_COLOR.equals(key)) {
                int idx = Math.max(0, Math.min(8, Math.round(dmzkitools$optValueField.getFloat(option))));
                cir.setReturnValue(Component.translatable("gui.dmzkitools.enchant_color." + idx).getString());
            } else if (KEY_TIP_STYLE.equals(key)) {
                int idx = Math.max(0, Math.min(2, Math.round(dmzkitools$optValueField.getFloat(option))));
                cir.setReturnValue(Component.translatable("gui.dmzkitools.tip_style." + idx).getString());
            }
        } catch (Throwable ignored) {
        }
    }
}
