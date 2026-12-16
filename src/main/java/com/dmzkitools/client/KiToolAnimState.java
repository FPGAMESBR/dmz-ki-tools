package com.dmzkitools.client;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsClientConfig;
import com.dragonminez.common.config.FormConfig;
import com.dragonminez.common.stats.FormTransition;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.extras.ActionMode;
import com.dragonminez.common.util.TransformationsHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side tracker for:
 *  1) Lightsaber-style Ki Tool materialization animation (Lv.1 = 550ms -> Lv.10 = 100ms) + subtle ignition audio.
 *  2) Smooth dematerialization (retract) animation (165ms) when deactivating a Ki Tool.
 *  3) Smooth bottom-to-top transformation charge color sweep synced to DMZ's charge bar.
 */
public final class KiToolAnimState {
    private static final long REAPPEAR_GAP_MS = 160L;
    private static final long RETRACT_MS = 165L;
    private static final long AIR_SWING_MS = 260L;
    private static final long AIR_SWING_MIN_RETRIGGER_MS = 110L;

    public record TransformSweep(float progress, float[] targetRgb) {}

    public record RetractSnapshot(KiToolType tool, int visualTier, boolean enchanted,
                                  float[] rgb, float progress) {}

    private static final class Entry {
        KiToolType lastTool;
        int lastTier = 1;
        boolean lastEnchanted = false;
        float[] lastRgb;
        long startMs;
        long durationMs;
        long lastSeenMs;
        long retractStartMs;
        long airSwingStartMs;
        long lastSweepSampleMs;
        float currentSweep;
        float[] lastTargetRgb;
    }

    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private KiToolAnimState() {}

    /**
     * Samples the smooth ease-out materialization progress in [0.0, 1.0] for rendering.
     * Automatically restarts whenever the player switches Ki Tools or newly manifests one.
     */
    public static float sampleProgress(Entity entity, KiToolType tool, StatsData data) {
        if (entity == null || tool == null) {
            return 1.0f;
        }
        long now = System.currentTimeMillis();
        long durMs = KiToolType.getMaterializeTicks(data) * 50L;

        Entry e = ENTRIES.computeIfAbsent(entity.getUUID(), k -> {
            Entry n = new Entry();
            n.lastTool = tool;
            n.startMs = now;
            n.durationMs = durMs;
            n.lastSeenMs = now;
            return n;
        });

        boolean switched = (e.lastTool != tool);
        boolean reappeared = (now - e.lastSeenMs) > REAPPEAR_GAP_MS || e.retractStartMs > 0L;
        if (switched || reappeared) {
            e.lastTool = tool;
            e.startMs = now;
            e.durationMs = durMs;
            e.retractStartMs = 0L;
            playLocalIgnitionSound(entity, data);
        }
        e.lastSeenMs = now;

        long elapsed = now - e.startMs;
        if (elapsed >= e.durationMs || e.durationMs <= 0L) {
            return 1.0f;
        }
        float t = Math.max(0.0f, Math.min(1.0f, elapsed / (float) e.durationMs));
        return 1.0f - (1.0f - t) * (1.0f - t);
    }

    /**
     * Caches the active visual state so if the Ki Tool is turned off (or disabled in combat),
     * it can smoothly retract back into the player's hand instead of popping out in 1 frame.
     */
    public static void recordActiveVisual(Entity entity, KiToolType tool, int visualTier,
                                          boolean enchanted, float[] rgb) {
        if (entity == null || tool == null || rgb == null) {
            return;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e != null) {
            e.lastTool = tool;
            e.lastTier = visualTier;
            e.lastEnchanted = enchanted;
            e.lastRgb = rgb.clone();
            e.retractStartMs = 0L;
            e.lastSeenMs = System.currentTimeMillis();
        }
    }

    /**
     * Called when no Ki Tool is currently active on the player: if one was just active,
     * runs a crisp 165ms reverse-lightsaber retraction back into the player's hand.
     */
    @Nullable
    public static RetractSnapshot sampleRetract(Player player) {
        if (player == null) {
            return null;
        }
        Entry e = ENTRIES.get(player.getUUID());
        if (e == null || e.lastTool == null || e.lastRgb == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        if (e.retractStartMs == 0L) {
            if ((now - e.lastSeenMs) > REAPPEAR_GAP_MS) {
                return null;
            }
            e.retractStartMs = now;
            playLocalRetractSound(player);
        }
        long elapsed = now - e.retractStartMs;
        if (elapsed >= RETRACT_MS) {
            e.retractStartMs = 0L;
            e.lastTool = null;
            return null;
        }
        float t = Math.max(0.0f, Math.min(1.0f, elapsed / (float) RETRACT_MS));
        // Smooth ease-in collapse from tip back to grip (1.0 -> 0.0)
        float progress = 1.0f - (t * t);
        return new RetractSnapshot(e.lastTool, e.lastTier, e.lastEnchanted, e.lastRgb, progress);
    }

    private static void playLocalIgnitionSound(Entity entity, StatsData data) {
        if (!KiToolsClientConfig.ENABLE_TOOL_SOUNDS.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(entity.getUUID())) {
            int lvl = KiToolType.getManipulationLevel(data);
            float pitch = 0.95f + Math.min(10, lvl) * 0.05f;
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.24f, pitch);
        }
    }

    private static void playLocalRetractSound(Player player) {
        if (!KiToolsClientConfig.ENABLE_TOOL_SOUNDS.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(player.getUUID())) {
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_HIT, 0.16f, 0.78f);
        }
    }

    /**
     * Fast read-only check used on the client to block mining speed / harvest preview
     * while the Ki Tool is still materializing.
     */
    public static boolean isMaterializing(Entity entity) {
        if (entity == null) {
            return false;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.retractStartMs > 0L) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - e.lastSeenMs > REAPPEAR_GAP_MS) {
            return false;
        }
        return (now - e.startMs) < e.durationMs;
    }

    /**
     * Samples the smooth bottom-to-top color sweep [0..1] while the player is charging
     * a transformation or stack form in DragonMineZ.
     */
    @Nullable
    public static TransformSweep sampleTransformSweep(Entity entity, StatsData data, float[] currentRgb) {
        if (entity == null || data == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        Entry e = ENTRIES.computeIfAbsent(entity.getUUID(), k -> {
            Entry n = new Entry();
            n.lastSeenMs = now;
            n.lastSweepSampleMs = now;
            return n;
        });

        float dt = e.lastSweepSampleMs > 0L
                ? Math.max(0.0f, Math.min(0.08f, (now - e.lastSweepSampleMs) * 0.001f))
                : 0.016f;
        e.lastSweepSampleMs = now;

        float targetProgress = 0.0f;
        FormConfig.FormData nextForm = null;

        try {
            FormTransition ft = data.getFormTransition();
            if (ft != null) {
                FormTransition.Charge charge = ft.charge(data.getCharacter(), ft.now());
                if (charge != null && charge.target() != null && charge.factor() > 0.001f) {
                    nextForm = charge.target();
                    targetProgress = Math.max(0.0f, Math.min(1.0f, charge.factor()));
                }
            }
        } catch (Throwable ignored) {
        }

        int rawCharge = data.getResources().getActionCharge();
        boolean isCharging = data.getStatus().isActionCharging();
        if (rawCharge > 0) {
            float barFrac = Math.max(0.0f, Math.min(1.0f, rawCharge / 100.0f));
            if (nextForm == null) {
                ActionMode mode = data.getStatus().getSelectedAction();
                if (mode == ActionMode.STACK) {
                    nextForm = TransformationsHelper.getNextAvailableStackForm(data);
                } else if (mode == ActionMode.FORM || isCharging) {
                    nextForm = TransformationsHelper.getNextAvailableForm(data);
                    if (nextForm == null) {
                        nextForm = TransformationsHelper.getNextFormCandidate(data);
                    }
                }
            }
            if (nextForm != null) {
                targetProgress = Math.max(targetProgress, barFrac);
            }
        }

        float[] targetRgb = null;
        if (nextForm != null) {
            targetRgb = nextForm.getRgbAuraColor();
            if (targetRgb == null) {
                targetRgb = nextForm.getRgbExtraAuraColor();
            }
        }

        if (targetRgb != null && targetProgress > 0.005f) {
            e.lastTargetRgb = targetRgb.clone();
            float step = Math.min(1.0f, dt * 11.0f);
            e.currentSweep += (targetProgress - e.currentSweep) * step;
        } else if (e.currentSweep > 0.005f) {
            if (e.currentSweep > 0.72f && e.lastTargetRgb != null && currentRgb != null
                    && colorDistanceSq(currentRgb, e.lastTargetRgb) < 0.03f) {
                e.currentSweep = 0.0f;
                e.lastTargetRgb = null;
                return null;
            }
            e.currentSweep = Math.max(0.0f, e.currentSweep - dt * 4.2f);
            if (e.currentSweep <= 0.005f) {
                e.currentSweep = 0.0f;
                e.lastTargetRgb = null;
                return null;
            }
        } else {
            return null;
        }

        return e.lastTargetRgb != null ? new TransformSweep(e.currentSweep, e.lastTargetRgb) : null;
    }

    private static float colorDistanceSq(float[] a, float[] b) {
        float dr = a[0] - b[0];
        float dg = a[1] - b[1];
        float db = a[2] - b[2];
        return dr * dr + dg * dg + db * db;
    }

    /**
     * Triggers a crisp 1st-person air-swing chop animation (260ms, matching vanilla 5-6 tick swing)
     * whenever DMZ intercepts an empty-hand left-click in the air so the 1st-person Ki Tool
     * swings cleanly in sync with the whoosh sound.
     */
    public static void triggerAirSwing(Player player) {
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        ENTRIES.compute(player.getUUID(), (k, e) -> {
            if (e == null) {
                e = new Entry();
                e.lastSeenMs = now;
            }
            if (e.airSwingStartMs == 0L || (now - e.airSwingStartMs) >= AIR_SWING_MIN_RETRIGGER_MS) {
                e.airSwingStartMs = now;
            }
            return e;
        });
    }

    /**
     * Samples the 1st-person air-swing progress in [0.0, 1.0], returning 0.0 when idle.
     */
    public static float sampleAirSwing(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.airSwingStartMs <= 0L) {
            return 0.0f;
        }
        long elapsed = System.currentTimeMillis() - e.airSwingStartMs;
        if (elapsed < 0L || elapsed >= AIR_SWING_MS) {
            e.airSwingStartMs = 0L;
            return 0.0f;
        }
        return elapsed / (float) AIR_SWING_MS;
    }

    public static void clear(UUID playerId) {
        if (playerId != null) {
            ENTRIES.remove(playerId);
        }
    }
}
