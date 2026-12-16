package com.dmzkitools.client;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.KiToolType;
import com.dragonminez.client.render.effects.KiWeaponRenderer;
import com.dragonminez.client.render.util.ModRenderTypes;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

/**
 * Shared vanilla-style 1st-person pose builder and air-swing listener for Ki Tools,
 * used by both KiWeaponRendererMixin (active tool) and DMZRenderHandMixin (smooth retract).
 * Uses only standard Forge input events so it stays 100% compatible with DMZ 2.2.0 & 2.2.1+.
 */
@Mod.EventBusSubscriber(modid = DmzKiToolsMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class KiToolFirstPersonRenderer {
    private KiToolFirstPersonRenderer() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onAttackInput(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        tryTriggerAirSwing();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onMouseButton(InputEvent.MouseButton.Post event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        InputConstants.Key attackKey = mc.options.keyAttack.getKey();
        if (attackKey.getType() == InputConstants.Type.MOUSE && attackKey.getValue() == event.getButton()) {
            tryTriggerAirSwing();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (event.getEntity() != null && KiToolType.getActiveTool(event.getEntity()) != null) {
            KiToolAnimState.triggerAirSwing(event.getEntity());
        }
    }

    private static void tryTriggerAirSwing() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (KiToolType.getActiveTool(mc.player) == null) {
            return;
        }
        if (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) {
            KiToolAnimState.triggerAirSwing(mc.player);
        }
    }

    public static Matrix4f buildFirstPersonPose(Entity entity, boolean isRightArm, float partialTick) {
        float sideSign = isRightArm ? 1.0f : -1.0f;
        float vanillaSwing = (entity instanceof Player p) ? p.getAttackAnim(partialTick) : 0.0f;
        float airSwing = KiToolAnimState.sampleAirSwing(entity);
        float swing = Math.max(vanillaSwing, airSwing);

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
