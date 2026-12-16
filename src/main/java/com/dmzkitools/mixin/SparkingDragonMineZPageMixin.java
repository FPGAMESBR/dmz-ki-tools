package com.dmzkitools.mixin;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.config.KiToolsClientConfig;
import com.dmzkitools.config.KiToolsCommonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;

/**
 * Optional compatibility hook for DragonMineZ Sparking (dmzsparking).
 * Injects all Ki Tools Visuals & Gameplay options directly into Sparking's custom
 * DragonMineZPage config screen when dmzsparking is installed.
 * Uses @Pseudo + require=0 + reflection so Ki Tools has zero hard dependency on dmzsparking.
 */
@Pseudo
@Mixin(targets = "com.yami.dmzsparking.client.menu.frame.DragonMineZPage", remap = false)
public abstract class SparkingDragonMineZPageMixin {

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

    @Unique private static boolean dmzkitools$init = false;
    @Unique private static Object dmzkitools$catVisuals;
    @Unique private static Object dmzkitools$catGameplay;
    @Unique private static Object dmzkitools$kindInt;
    @Unique private static Object dmzkitools$kindFloat;
    @Unique private static Method dmzkitools$toggleMethod;
    @Unique private static Method dmzkitools$numberMethod;
    @Unique private static Method dmzkitools$layoutMethod;
    @Unique private static Field dmzkitools$optionsField;
    @Unique private static Field dmzkitools$optKeyField;
    @Unique private static Field dmzkitools$optValueField;
    @Unique private static Field dmzkitools$optSetterField;

    @Unique
    private static boolean dmzkitools$ensureReflection() {
        if (dmzkitools$init) {
            return dmzkitools$toggleMethod != null;
        }
        dmzkitools$init = true;
        try {
            Class<?> pageCls = Class.forName("com.yami.dmzsparking.client.menu.frame.DragonMineZPage");
            Class<?> catCls = Class.forName("com.yami.dmzsparking.client.menu.frame.DragonMineZPage$Category");
            Class<?> kindCls = Class.forName("com.yami.dmzsparking.menu.SettingsRules$Kind");
            Class<?> optCls = Class.forName("com.yami.dmzsparking.client.menu.frame.DragonMineZPage$Option");

            dmzkitools$catVisuals = Enum.valueOf(catCls.asSubclass(Enum.class), "VISUALS");
            dmzkitools$catGameplay = Enum.valueOf(catCls.asSubclass(Enum.class), "GAMEPLAY");
            dmzkitools$kindInt = Enum.valueOf(kindCls.asSubclass(Enum.class), "INT");
            dmzkitools$kindFloat = Enum.valueOf(kindCls.asSubclass(Enum.class), "FLOAT");

            dmzkitools$toggleMethod = pageCls.getDeclaredMethod("toggle", catCls, String.class,
                    boolean.class, boolean.class, Consumer.class);
            dmzkitools$toggleMethod.setAccessible(true);

            dmzkitools$numberMethod = pageCls.getDeclaredMethod("number", catCls, String.class, kindCls,
                    float.class, float.class, float.class, float.class, Consumer.class);
            dmzkitools$numberMethod.setAccessible(true);

            dmzkitools$layoutMethod = pageCls.getDeclaredMethod("layout");
            dmzkitools$layoutMethod.setAccessible(true);

            dmzkitools$optionsField = pageCls.getDeclaredField("options");
            dmzkitools$optionsField.setAccessible(true);

            dmzkitools$optKeyField = optCls.getDeclaredField("key");
            dmzkitools$optKeyField.setAccessible(true);

            dmzkitools$optValueField = optCls.getDeclaredField("value");
            dmzkitools$optValueField.setAccessible(true);

            dmzkitools$optSetterField = optCls.getDeclaredField("setter");
            dmzkitools$optSetterField.setAccessible(true);
            return true;
        } catch (Throwable t) {
            DmzKiToolsMod.LOGGER.warn("Could not bind DMZ Sparking DragonMineZPage hook: {}", t.getMessage());
            return false;
        }
    }

    @Unique
    private Object dmzkitools$findOption(String targetKey) {
        try {
            List<?> opts = (List<?>) dmzkitools$optionsField.get(this);
            if (opts != null) {
                for (Object o : opts) {
                    if (targetKey.equals(dmzkitools$optKeyField.get(o))) {
                        return o;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Inject(method = "initPage", at = @At("TAIL"), require = 0)
    private void dmzkitools$addSparkingOptions(CallbackInfo ci) {
        if (!dmzkitools$ensureReflection()) {
            return;
        }
        try {
            // Visuals category: toggle(cat, key, current, default, setter) / number(cat, key, kind, current, default, min, max, setter)
            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_SHOW_HUD,
                    KiToolsClientConfig.SHOW_HUD.get(), true, (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.SHOW_HUD.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_STYLE, dmzkitools$kindInt,
                    KiToolsClientConfig.HUD_STYLE.get().floatValue(), 0.0f, 0.0f, 5.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_STYLE.set(Math.max(0, Math.min(5, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_CORNER, dmzkitools$kindInt,
                    KiToolsClientConfig.HUD_CORNER.get().floatValue(), 0.0f, 0.0f, 3.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_CORNER.set(Math.max(0, Math.min(3, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_SCALE, dmzkitools$kindFloat,
                    KiToolsClientConfig.HUD_SCALE.get().floatValue(), 1.0f, 0.5f, 2.0f, (Consumer<Float>) v -> {
                        double clamped = Math.max(0.5, Math.min(2.0, Math.round(v * 20.0) / 20.0));
                        KiToolsClientConfig.HUD_SCALE.set(clamped);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_OFFSET_X, dmzkitools$kindInt,
                    KiToolsClientConfig.HUD_OFFSET_X.get().floatValue(), 0.0f, -300.0f, 300.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_OFFSET_X.set(Math.max(-300, Math.min(300, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_HUD_OFFSET_Y, dmzkitools$kindInt,
                    KiToolsClientConfig.HUD_OFFSET_Y.get().floatValue(), 0.0f, -300.0f, 300.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.HUD_OFFSET_Y.set(Math.max(-300, Math.min(300, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_SHOW_INFINITE,
                    KiToolsClientConfig.SHOW_HUD_WHEN_INFINITE.get(), true, (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.SHOW_HUD_WHEN_INFINITE.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_LOW_TIME_SOUND,
                    KiToolsClientConfig.LOW_TIME_WARNING_SOUND.get(), true, (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.LOW_TIME_WARNING_SOUND.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$toggleMethod.invoke(this, dmzkitools$catVisuals, KEY_TOOL_SOUNDS,
                    KiToolsClientConfig.ENABLE_TOOL_SOUNDS.get(), true, (Consumer<Boolean>) v -> {
                        KiToolsClientConfig.ENABLE_TOOL_SOUNDS.set(v);
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_TOOL_POSE, dmzkitools$kindInt,
                    KiToolsClientConfig.TOOL_POSE.get().floatValue(), 2.0f, 0.0f, 2.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.TOOL_POSE.set(Math.max(0, Math.min(2, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_ENCHANT_COLOR, dmzkitools$kindInt,
                    KiToolsClientConfig.ENCHANT_COLOR.get().floatValue(), 0.0f, 0.0f, 8.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.ENCHANT_COLOR.set(Math.max(0, Math.min(8, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            dmzkitools$numberMethod.invoke(this, dmzkitools$catVisuals, KEY_TIP_STYLE, dmzkitools$kindInt,
                    KiToolsClientConfig.TIP_STYLE.get().floatValue(), 0.0f, 0.0f, 2.0f, (Consumer<Float>) v -> {
                        KiToolsClientConfig.TIP_STYLE.set(Math.max(0, Math.min(2, Math.round(v))));
                        KiToolsClientConfig.SPEC.save();
                    });

            // Gameplay category (Singleplayer / Local Host)
            Minecraft mc = Minecraft.getInstance();
            if (mc.isLocalServer()) {
                boolean timerOn = KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get();
                boolean penaltyOn = timerOn && KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.get();

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_ENCHANT_TIMER,
                        timerOn, true, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.set(v);
                            if (!v) {
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(false);
                                Object penOpt = dmzkitools$findOption(KEY_MULTI_PENALTY);
                                if (penOpt != null) {
                                    try {
                                        dmzkitools$optValueField.setFloat(penOpt, 0.0f);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_MULTI_PENALTY,
                        penaltyOn, true, (Consumer<Boolean>) v -> {
                            if (!KiToolsCommonConfig.ENABLE_ENCHANT_TIMER.get()) {
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(false);
                            } else {
                                KiToolsCommonConfig.ENABLE_MULTI_ENCHANT_PENALTY.set(v);
                            }
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_AUTO_SWITCH,
                        KiToolsCommonConfig.ENABLE_AUTO_SWITCH.get(), true, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_AUTO_SWITCH.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_DISABLE_COMBAT,
                        KiToolsCommonConfig.AUTO_DISABLE_IN_COMBAT.get(), true, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.AUTO_DISABLE_IN_COMBAT.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_DISABLE_LOW_KI,
                        KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.get(), false, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.AUTO_DISABLE_ON_LOW_KI.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_POWER_RELEASE_SCALE,
                        KiToolsCommonConfig.ENABLE_POWER_RELEASE_SCALING.get(), true, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_POWER_RELEASE_SCALING.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });

                dmzkitools$toggleMethod.invoke(this, dmzkitools$catGameplay, KEY_TRANSFORM_BONUS,
                        KiToolsCommonConfig.ENABLE_TRANSFORM_SPEED_BONUS.get(), true, (Consumer<Boolean>) v -> {
                            KiToolsCommonConfig.ENABLE_TRANSFORM_SPEED_BONUS.set(v);
                            KiToolsCommonConfig.SPEC.save();
                        });
            }

            // Rebuild visible rows so Ki Tools options appear immediately in Sparking's menu
            dmzkitools$layoutMethod.invoke(this);
        } catch (Throwable t) {
            DmzKiToolsMod.LOGGER.warn("Failed adding Ki Tools options to DMZ Sparking DragonMineZPage: {}", t.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "modify", at = @At("HEAD"), cancellable = true, require = 0)
    private void dmzkitools$handleSparkingModify(@Coerce Object option, int delta, CallbackInfo ci) {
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

    @Inject(method = "valueText", at = @At("HEAD"), cancellable = true, require = 0)
    private void dmzkitools$formatSparkingValues(@Coerce Object option, CallbackInfoReturnable<String> cir) {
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
