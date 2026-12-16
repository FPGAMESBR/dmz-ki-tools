package com.dmzkitools.client;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side tracker for "Ki Tip Strain" and "Tip Shatter":
 * - Initial strikes on an unbreakable-tier block smoothly bend/flex the striking tip and fade the enchanted spiral.
 * - Stubbornly continuing to strike for ~2.2 seconds shatters the striking tip into glowing Ki shards
 *   (rendered natively in DMZ's Ki shader).
 * - While the player keeps striking, the tip STAYS broken (and all tool bonuses remain disabled);
 *   only once the player stops hitting does the Ki tip smoothly reform over 0.9s.
 */
public final class KiToolStrainState {
    private static final long HOLD_MS = 320L;
    private static final long DECAY_MS = 1850L;
    private static final float RAMP_IN_PER_SEC = 6.5f;
    private static final float RAMP_OUT_PER_SEC = 0.60f;

    // Continuous stubborn hitting threshold before the tip shatters into Ki shards
    public static final long CONTINUOUS_GAP_MS = 550L;
    public static final long SHATTER_THRESHOLD_MS = 2200L;
    public static final long BROKEN_HOLD_MS = 650L;
    public static final long REFORM_MS = 900L;
    public static final float SHARD_LIFETIME_SEC = 0.78f;

    private static final class Entry {
        KiToolType tool;
        long lastTriggerMs;
        long lastSampleMs;
        long continuousMs;
        long shatterStartMs;
        long brokenUntilMs;
        long shatterSeed;
        float currentStrain;
        boolean reformSoundPending;
    }

    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private KiToolStrainState() {}

    public static void triggerStrain(Player player) {
        triggerStrain(player, KiToolType.getActiveTool(player));
    }

    public static void triggerStrain(Player player, KiToolType tool) {
        if (player == null || tool == null) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean[] justShattered = {false};

        ENTRIES.compute(player.getUUID(), (k, e) -> {
            if (e == null || e.tool != tool) {
                e = new Entry();
                e.tool = tool;
                e.lastTriggerMs = now;
                e.lastSampleMs = now;
                e.continuousMs = 0L;
                e.shatterStartMs = 0L;
                e.brokenUntilMs = 0L;
                e.currentStrain = 0.0f;
                return e;
            }
            // While actively in the broken stub state, continuing to hit keeps it broken!
            // Once the player stopped long enough for the tip to start reforming (now > brokenUntilMs),
            // never snap it back to broken — let it finish reforming and start a fresh strain cycle.
            if (e.brokenUntilMs > 0L) {
                if (now <= e.brokenUntilMs) {
                    e.brokenUntilMs = now + BROKEN_HOLD_MS;
                    e.lastTriggerMs = now;
                    return e;
                }
                if (now < (e.brokenUntilMs + REFORM_MS)) {
                    // Already visually reforming -> do NOT snap back to broken; wait until fully reformed
                    return e;
                }
                // Fully reformed -> clear old shatter state cleanly before starting a fresh cycle
                e.brokenUntilMs = 0L;
                e.shatterStartMs = 0L;
                e.continuousMs = 0L;
            }

            long gap = now - e.lastTriggerMs;
            if (gap > 0L && gap <= CONTINUOUS_GAP_MS) {
                e.continuousMs += gap;
            } else if (gap > CONTINUOUS_GAP_MS) {
                e.continuousMs = 0L;
            }
            e.lastTriggerMs = now;

            if (e.continuousMs >= SHATTER_THRESHOLD_MS) {
                e.continuousMs = 0L;
                e.shatterStartMs = now;
                e.brokenUntilMs = now + BROKEN_HOLD_MS;
                e.shatterSeed = now;
                e.reformSoundPending = true;
                justShattered[0] = true;
            }
            return e;
        });

        if (justShattered[0]) {
            player.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.55f, 1.45f);
        }
    }

    /**
     * Returns true while the given Ki Tool's tip is actively shattered or still reforming.
     */
    public static boolean isTipBroken(Entity entity, KiToolType tool) {
        if (entity == null || tool == null) {
            return false;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.tool != tool || e.brokenUntilMs <= 0L) {
            return false;
        }
        return System.currentTimeMillis() < (e.brokenUntilMs + REFORM_MS);
    }

    public static float getStrain(Entity entity, KiToolType tool) {
        if (entity == null || tool == null) {
            return 0.0f;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.tool != tool) {
            return 0.0f;
        }
        long now = System.currentTimeMillis();
        float dt = Math.max(0.0f, Math.min(0.08f, (now - e.lastSampleMs) * 0.001f));
        e.lastSampleMs = now;

        // While shattered/broken, keep enchanted spiral faded; ease it back as the tip reforms
        if (e.brokenUntilMs > 0L) {
            if (now <= e.brokenUntilMs) {
                e.currentStrain = 0.65f;
                return e.currentStrain;
            }
            long reformElapsed = now - e.brokenUntilMs;
            if (reformElapsed < REFORM_MS) {
                float p = reformElapsed / (float) REFORM_MS;
                e.currentStrain = Math.max(0.0f, (1.0f - p) * 0.65f);
                return e.currentStrain;
            }
            if (e.reformSoundPending) {
                e.reformSoundPending = false;
                playLocalReformSound(entity);
            }
            e.brokenUntilMs = 0L;
            e.shatterStartMs = 0L;
        }

        long elapsed = now - e.lastTriggerMs;
        float target;
        if (elapsed <= HOLD_MS) {
            target = 1.0f;
        } else if (elapsed < HOLD_MS + DECAY_MS) {
            target = 1.0f - ((elapsed - HOLD_MS) / (float) DECAY_MS);
        } else {
            target = 0.0f;
        }

        if (target > e.currentStrain) {
            e.currentStrain = Math.min(target, e.currentStrain + dt * RAMP_IN_PER_SEC);
        } else {
            e.currentStrain = Math.max(target, e.currentStrain - dt * RAMP_OUT_PER_SEC);
        }

        if (target <= 0.0f && e.currentStrain <= 0.003f && e.brokenUntilMs == 0L) {
            ENTRIES.remove(entity.getUUID());
            return 0.0f;
        }
        return e.currentStrain;
    }

    /**
     * Returns striking-tip integrity in [0.18, 1.0]:
     * - 1.0 = intact
     * - 0.18 = broken stub (stays at 0.18 as long as player keeps hitting!)
     * - 0.18 -> 1.0 = smooth Ki re-growth back to full blade/beak once hitting stops
     */
    public static float getTipIntegrity(Entity entity, KiToolType tool) {
        if (entity == null || tool == null) {
            return 1.0f;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.tool != tool || e.brokenUntilMs <= 0L) {
            return 1.0f;
        }
        long now = System.currentTimeMillis();
        if (now <= e.brokenUntilMs) {
            return 0.18f;
        }
        long reformElapsed = now - e.brokenUntilMs;
        if (reformElapsed >= REFORM_MS) {
            if (e.reformSoundPending) {
                e.reformSoundPending = false;
                playLocalReformSound(entity);
            }
            return 1.0f;
        }
        float t = reformElapsed / (float) REFORM_MS;
        float eased = 1.0f - (1.0f - t) * (1.0f - t);
        return 0.18f + 0.82f * eased;
    }

    /**
     * Returns elapsed time in seconds [0, SHARD_LIFETIME_SEC) while shattered Ki shards
     * are flying off the broken tip, or -1.0f when no shards should be rendered.
     */
    public static float getShardAgeSec(Entity entity, KiToolType tool) {
        if (entity == null || tool == null) {
            return -1.0f;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null || e.tool != tool || e.shatterStartMs <= 0L) {
            return -1.0f;
        }
        float ageSec = (System.currentTimeMillis() - e.shatterStartMs) * 0.001f;
        if (ageSec < 0.0f || ageSec >= SHARD_LIFETIME_SEC) {
            return -1.0f;
        }
        return ageSec;
    }

    public static long getShatterSeed(Entity entity) {
        if (entity == null) {
            return 0L;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        return e != null ? e.shatterSeed : 0L;
    }

    private static void playLocalReformSound(Entity entity) {
        if (!KiToolsClientConfig.ENABLE_TOOL_SOUNDS.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(entity.getUUID())) {
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.28f, 1.60f);
        }
    }
}
