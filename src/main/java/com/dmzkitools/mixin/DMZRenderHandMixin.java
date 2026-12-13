package com.dmzkitools.mixin;

import com.dmzkitools.KiToolType;
import com.dragonminez.client.render.DMZRenderHand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the bare 1st-person arm mesh in normal Minecraft 1st-person view when a Ki Tool
 * is actively manifested — matching vanilla Minecraft behavior where holding a tool hides
 * the hand and displays only the tool cleanly in the bottom-right foreground.
 * Does NOT affect 3rd-person or DragonMineZ's full-body POV mode.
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
}
