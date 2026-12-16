package com.dmzkitools.client;

import com.dragonminez.client.render.effects.KiWeaponRenderer;
import com.dragonminez.client.render.util.ModRenderTypes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared vanilla-style 1st-person pose builder for Ki Tools, used by both
 * KiWeaponRendererMixin (active tool) and DMZRenderHandMixin (smooth retract).
 *
 * Syncs 1st-person air-swing animation directly to DragonMineZ's native combat swing
 * cooldown (Minecraft_DMZ.getSwingProgress via safe one-time reflection, staying 100%
 * compatible with both DMZ 2.2.0 and 2.2.1+) so the chop animation NEVER spams and stays
 * frame-locked to DMZ's attack sound and cooldown.
 */
public final class KiToolFirstPersonRenderer {
    private static boolean dmzSwingChecked = false;
    private static Method dmzGetSwingProgress = null;

    // Smooth 60+ FPS interpolation state for DMZ's 20Hz integer swing progress
    private static boolean dmzSwingActive = false;
    private static float lastRawDmzProgress = 1.0f;
    private static long dmzSwingStartMs = 0L;
    private static long dmzSwingDurationMs = 300L;
    private static boolean dmzDurationCalibrated = false;

    private KiToolFirstPersonRenderer() {}

    /**
     * Reads DMZ's active combat swing progress (when present in DMZ 2.2.1+) and interpolates
     * smoothly at frame rate — only triggers when DMZ actually accepts the attack (exact sync
     * with the air-swing sound and attack cooldown, zero spam).
     */
    private static float sampleDmzCombatSwing(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || entity == null || !mc.player.getUUID().equals(entity.getUUID())) {
            return 0.0f;
        }
        if (!dmzSwingChecked) {
            dmzSwingChecked = true;
            try {
                Class<?> iface = Class.forName("com.dragonminez.common.combat.util.Minecraft_DMZ");
                if (iface.isInstance(mc)) {
                    dmzGetSwingProgress = iface.getMethod("getSwingProgress");
                }
            } catch (Throwable ignored) {
                dmzGetSwingProgress = null;
            }
        }
        if (dmzGetSwingProgress == null) {
            return 0.0f;
        }

        float raw;
        try {
            raw = (Float) dmzGetSwingProgress.invoke(mc);
        } catch (Throwable t) {
            return 0.0f;
        }

        long now = System.currentTimeMillis();
        if (raw < 0.999f) {
            // New attack accepted by DMZ (raw dropped back near 0)
            if (!dmzSwingActive || raw < lastRawDmzProgress - 0.15f) {
                dmzSwingActive = true;
                dmzSwingStartMs = now;
                dmzDurationCalibrated = false;
                // Keep previous calibrated duration as initial estimate, clamped to sensible range
                dmzSwingDurationMs = Math.max(200L, Math.min(750L, dmzSwingDurationMs));
            } else if (!dmzDurationCalibrated && raw > 0.01f) {
                // On tick 1 (lastAttacked == 1), raw = 1 / lastSwingDuration -> exact duration in ms!
                int totalTicks = Math.max(4, Math.min(20, Math.round(1.0f / raw)));
                dmzSwingDurationMs = totalTicks * 50L;
                dmzDurationCalibrated = true;
            }
            lastRawDmzProgress = raw;

            long elapsed = now - dmzSwingStartMs;
            float smooth = Math.max(0.0f, Math.min(1.0f, elapsed / (float) Math.max(1L, dmzSwingDurationMs)));
            // Keep smooth progress closely anchored to DMZ's actual tick progress
            return Math.max(raw, Math.min(1.0f, smooth));
        }

        lastRawDmzProgress = 1.0f;
        if (dmzSwingActive) {
            long elapsed = now - dmzSwingStartMs;
            if (elapsed < dmzSwingDurationMs) {
                return Math.max(0.0f, Math.min(1.0f, elapsed / (float) Math.max(1L, dmzSwingDurationMs)));
            }
            dmzSwingActive = false;
        }
        return 0.0f;
    }

    public static Matrix4f buildFirstPersonPose(Entity entity, boolean isRightArm, float partialTick) {
        float sideSign = isRightArm ? 1.0f : -1.0f;
        float vanillaSwing = (entity instanceof Player p) ? p.getAttackAnim(partialTick) : 0.0f;
        float dmzSwing = sampleDmzCombatSwing(entity);
        float swing = Math.max(vanillaSwing, dmzSwing);

        float f = (float) Math.sin(swing * swing * Math.PI);
        float sqrtSwing = (float) Math.sqrt(swing);
        float f1 = (float) Math.sin(sqrtSwing * Math.PI);

        Matrix4f toolPose = new Matrix4f();
        toolPose.translate(sideSign * 0.56f, -0.52f, -0.78f);

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.bobView().get() && entity instanceof Player p) {
            float walkDelta = p.walkDist - p.walkDistO;
            float walkPos = -(p.walkDist + walkDelta * partialTick);
            float bob = Mth.lerp(partialTick, p.oBob, p.bob);
            toolPose.translate(
                    Mth.sin(walkPos * (float) Math.PI) * bob * 0.28f,
                    -Math.abs(Mth.cos(walkPos * (float) Math.PI) * bob) * 0.32f,
                    0.0f
            );
            toolPose.rotateZ((float) Math.toRadians(Mth.sin(walkPos * (float) Math.PI) * bob * 2.5f));
        }

        toolPose.translate(
                sideSign * -0.4f * f1,
                0.2f * (float) Math.sin(sqrtSwing * Math.PI * 2.0),
                -0.2f * (float) Math.sin(swing * Math.PI)
        );
        toolPose.rotateY((float) Math.toRadians(sideSign * (45.0f + f * -20.0f)));
        toolPose.rotateZ((float) Math.toRadians(sideSign * f1 * -20.0f));
        toolPose.rotateX((float) Math.toRadians(f1 * -80.0f));
        toolPose.rotateY((float) Math.toRadians(sideSign * -45.0f));

        toolPose.rotateY((float) Math.toRadians(sideSign * 14.0f));
        toolPose.rotateX((float) Math.toRadians(72.0f));
        toolPose.scale(0.76f);
        return toolPose;
    }

    public static void renderRetractingFirstPerson(Player player, MultiBufferSource bufferSource,
                                                   boolean isRightArm, float partialTick,
                                                   KiToolAnimState.RetractSnapshot snap,
                                                   List<Consumer<VertexConsumer>> bloomList) {
        Matrix4f toolPose = buildFirstPersonPose(player, isRightArm, partialTick);
        Vector3f grip = new Vector3f(0.0f, 0.0f, 0.0f);
        float seed = KiWeaponRenderer.bladeSeed(player);
        float[] rgb = snap.rgb().clone();

        Consumer<VertexConsumer> drawCall = vc ->
                KiToolMeshRenderer.renderTool(toolPose, vc, snap.tool(), snap.visualTier(), snap.enchanted(),
                        grip, rgb, seed, 0.0f, snap.progress(), 1.0f, -1.0f, 0L, 0.0f, null, false, false);

        drawCall.accept(bufferSource.getBuffer(ModRenderTypes.kiBlade()));
        if (bloomList != null) {
            bloomList.add(drawCall);
        }
    }
}
