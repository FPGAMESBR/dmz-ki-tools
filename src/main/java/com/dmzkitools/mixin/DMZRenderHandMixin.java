package com.dmzkitools.mixin;

import com.dmzkitools.KiToolType;
import com.dmzkitools.client.KiToolAnimState;
import com.dmzkitools.client.KiToolFirstPersonRenderer;
import com.dragonminez.client.render.DMZRenderHand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1) Hides the bare 1st-person arm mesh in normal Minecraft 1st-person view when a Ki Tool
 *    is actively manifested — matching vanilla Minecraft behavior.
 * 2) Renders the smooth 165ms reverse-lightsaber dematerialization retract when a Ki Tool is
 *    deactivated (or disabled in combat) so it collapses cleanly back into the hand.
 */
@Mixin(value = DMZRenderHand.class, remap = false)
public abstract class DMZRenderHandMixin {

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void dmzkitools$hideArmForKiTools(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            AbstractClientPlayer player,
            ModelPart arm,
            ModelPart sleeve,
            CallbackInfo ci) {
        if (KiToolType.getActiveTool(player) != null) {
            ci.cancel();
        }
    }

    @Inject(method = "renderRightHand", at = @At("TAIL"))
    private void dmzkitools$renderRetractRight(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            AbstractClientPlayer player,
            CallbackInfo ci) {
        if (player == null || !player.getMainHandItem().isEmpty() || KiToolType.getActiveTool(player) != null) {
            return;
        }
        KiToolAnimState.RetractSnapshot snap = KiToolAnimState.sampleRetract(player);
        if (snap != null && snap.progress() > 0.03f) {
            float partialTick = Minecraft.getInstance().getFrameTime();
            KiToolFirstPersonRenderer.renderRetractingFirstPerson(player, bufferSource, true, partialTick, snap, null);
        }
    }
}
