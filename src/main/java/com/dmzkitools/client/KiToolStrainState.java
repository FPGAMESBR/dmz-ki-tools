package com.dmzkitools.client;

import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side tracker for "Ki Tip Strain" — fast 160ms slide-in (no teleport),
 * brief hold while striking, and crisp 1.8s recovery back to normal.
 */
public final class KiToolStrainState {
    private static final long HOLD_MS = 320L;
    private static final long DECAY_MS = 1850L;
    private static final float RAMP_IN_PER_SEC = 6.5f;   // ~155ms crisp slide-in (no teleport)
    private static final float RAMP_OUT_PER_SEC = 0.60f; // smooth return up the handle

    private static final class Entry {
        long lastTriggerMs;
        long lastSampleMs;
        float current;
    }

    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private KiToolStrainState() {}

    public static void triggerStrain(UUID playerId) {
        if (playerId == null) {
            return;
        }
        long now = System.currentTimeMillis();
        ENTRIES.compute(playerId, (k, existing) -> {
            if (existing == null) {
                Entry e = new Entry();
                e.lastTriggerMs = now;
                e.lastSampleMs = now;
                e.current = 0.0f;
                return e;
            }
            existing.lastTriggerMs = now;
            return existing;
        });
    }

    public static float getStrain(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        Entry e = ENTRIES.get(entity.getUUID());
        if (e == null) {
            return 0.0f;
        }
        long now = System.currentTimeMillis();
        long elapsed = now - e.lastTriggerMs;
        float dt = Math.max(0.0f, Math.min(0.08f, (now - e.lastSampleMs) * 0.001f));
        e.lastSampleMs = now;

        float target;
        if (elapsed <= HOLD_MS) {
            target = 1.0f;
        } else if (elapsed < HOLD_MS + DECAY_MS) {
            target = 1.0f - ((elapsed - HOLD_MS) / (float) DECAY_MS);
        } else {
            target = 0.0f;
        }

        if (target > e.current) {
            e.current = Math.min(target, e.current + dt * RAMP_IN_PER_SEC);
        } else {
            e.current = Math.max(target, e.current - dt * RAMP_OUT_PER_SEC);
        }

        if (target <= 0.0f && e.current <= 0.003f) {
            ENTRIES.remove(entity.getUUID());
            return 0.0f;
        }
        return e.current;
    }
}
