package com.dmzkitools.mixin;

import com.dmzkitools.KiToolType;
import com.dmzkitools.client.KiToolAnimState;
import com.dmzkitools.client.KiToolFirstPersonRenderer;
import com.dmzkitools.client.KiToolMeshRenderer;
import com.dmzkitools.client.KiToolStrainState;
import com.dmzkitools.config.KiToolsClientConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.dragonminez.client.render.effects.KiWeaponRenderer;
import com.dragonminez.client.render.util.ModRenderTypes;
import com.dragonminez.client.render.util.PlayerEffectQueue;
import com.dragonminez.common.stats.StatsData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Mixin(value = KiWeaponRenderer.class, remap = false)
public abstract class KiWeaponRendererMixin {

    @Unique
    private static MultiBufferSource.BufferSource dmzkitools$activeBuffer;

    @Shadow
    @Final
    private static List<Consumer<VertexConsumer>> BLOOM_WEAPONS;

    @Shadow
    @Final
    private static List<Consumer<VertexConsumer>> FIRST_PERSON_BLOOM;

    @Shadow
    private static float[] armAnchor(PlayerEffectQueue.WeaponRenderEntry entry) {
        throw new AssertionError();
    }

    @Shadow
    private static Matrix4f geoArmPose(Matrix4f pose, boolean isRightArm) {
        throw new AssertionError();
    }

    @Shadow
    public static float bladeSeed(Entity entity) {
        throw new AssertionError();
    }

    /**
     * Enables DragonMineZ's DMZRenderHand.renderKiWeapon() to enter the shader first-person
     * branch for all 4 Ki Tools so they appear cleanly in normal Minecraft 1st-person view!
     */
    @Inject(method = "usesShaderScythe", at = @At("HEAD"), cancellable = true)
    private static void dmzkitools$enableFirstPersonShader(String weaponType, CallbackInfoReturnable<Boolean> cir) {
        if (KiToolType.fromId(weaponType) != null) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "processWeapons", at = @At("HEAD"))
    private static void dmzkitools$captureBuffer(MultiBufferSource.BufferSource bufferSource, PoseStack poseStack, CallbackInfo ci) {
        dmzkitools$activeBuffer = bufferSource;
    }

    @Inject(method = "processWeapons", at = @At("RETURN"))
    private static void dmzkitools$releaseBuffer(MultiBufferSource.BufferSource bufferSource, PoseStack poseStack, CallbackInfo ci) {
        dmzkitools$activeBuffer = null;
    }

    @Redirect(
            method = "processWeapons",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/dragonminez/client/render/util/PlayerEffectQueue;getAndClearWeapons()Ljava/util/List;"
            )
    )
    private static List<PlayerEffectQueue.WeaponRenderEntry> dmzkitools$renderThirdPersonTools() {
        List<PlayerEffectQueue.WeaponRenderEntry> all = PlayerEffectQueue.getAndClearWeapons();
        MultiBufferSource.BufferSource bufferSource = dmzkitools$activeBuffer;
        if (all == null || all.isEmpty() || bufferSource == null) {
            return all;
        }

        List<PlayerEffectQueue.WeaponRenderEntry> remaining = null;
        for (PlayerEffectQueue.WeaponRenderEntry entry : all) {
            KiToolType tool = (entry != null && entry.player() != null)
                    ? KiToolType.fromId(entry.weaponType())
                    : null;

            if (tool == null) {
                if (remaining == null) {
                    remaining = new ArrayList<>();
                }
                remaining.add(entry);
                continue;
            }

            float[] anchor = armAnchor(entry);
            if (anchor == null) {
                continue;
            }

            Player player = entry.player();
            StatsData data = KiToolType.getStatsData(player);
            int visualTier = KiToolType.getVisualTier(data);
            boolean enchanted = KiToolInfusionData.isEnchanted(player, tool);

            Vector3f grip = new Vector3f(anchor[0], anchor[1] + 0.035f, anchor[2]);
            float seed = bladeSeed(player);
            float[] rgb = entry.color().clone();
            Matrix4f pose = new Matrix4f(entry.poseMatrix());
            int stance = KiToolsClientConfig.TOOL_POSE.get();
            if (stance == 1) {
                // Reverse / Scythe-style swept back along the arm
                pose.translate(grip.x, grip.y, grip.z);
                pose.rotateY((float) Math.PI);
                pose.rotateX((float) Math.toRadians(-12.0f));
                pose.translate(-grip.x, -grip.y, -grip.z);
            } else if (stance == 2) {
                // Low Side (held low & angled outward away from the camera/body)
                pose.translate(grip.x, grip.y, grip.z);
                pose.rotateY((float) Math.toRadians(-28.0f));
                pose.rotateX((float) Math.toRadians(-18.0f));
                pose.translate(-grip.x, -grip.y, -grip.z);
            }

            final float strainFinal = KiToolStrainState.getStrain(player, tool);
            final float matFinal = KiToolAnimState.sampleProgress(player, tool, data);
            KiToolAnimState.recordActiveVisual(player, tool, visualTier, enchanted, rgb);
            final float integrityFinal = KiToolStrainState.getTipIntegrity(player, tool);
            final float shardAgeFinal = KiToolStrainState.getShardAgeSec(player, tool);
            final long shatterSeedFinal = KiToolStrainState.getShatterSeed(player);
            KiToolAnimState.TransformSweep sweep = KiToolAnimState.sampleTransformSweep(player, data, rgb);
            final float sweepProgFinal = sweep != null ? sweep.progress() : 0.0f;
            final float[] sweepRgbFinal = sweep != null ? sweep.targetRgb() : null;
            final boolean expiringFinal = enchanted && !KiToolInfusionData.isInfinite(player, tool)
                    && KiToolInfusionData.getRemainingTicks(player, tool) > 0
                    && KiToolInfusionData.getRemainingTicks(player, tool) <= 1200;
            final boolean surgeFinal = data != null && data.getStatus().isSurgeActive();

            VertexConsumer vc = bufferSource.getBuffer(ModRenderTypes.kiBlade());
            KiToolMeshRenderer.renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed,
                    strainFinal, matFinal, integrityFinal, shardAgeFinal, shatterSeedFinal,
                    sweepProgFinal, sweepRgbFinal, expiringFinal, surgeFinal);

            BLOOM_WEAPONS.add(bloomVc ->
                    KiToolMeshRenderer.renderTool(pose, bloomVc, tool, visualTier, enchanted, grip, rgb, seed,
                            strainFinal, matFinal, integrityFinal, shardAgeFinal, shatterSeedFinal,
                            sweepProgFinal, sweepRgbFinal, expiringFinal, surgeFinal));
        }

        return remaining != null ? remaining : List.of();
    }

    @Inject(method = "renderFirstPerson", at = @At("HEAD"), cancellable = true)
    private static void dmzkitools$renderFirstPersonTools(
            Matrix4f pose,
            MultiBufferSource bufferSource,
            String weaponType,
            boolean isRightArm,
            Entity entity,
            float[] color,
            float partialTick,
            CallbackInfo ci) {
        KiToolType tool = KiToolType.fromId(weaponType);
        if (tool == null) {
            return;
        }

        int visualTier = 2;
        boolean enchanted = false;
        StatsData statsData = null;
        if (entity instanceof Player player) {
            statsData = KiToolType.getStatsData(player);
            visualTier = KiToolType.getVisualTier(statsData);
            enchanted = KiToolInfusionData.isEnchanted(player, tool);
        }

        Matrix4f toolPose = KiToolFirstPersonRenderer.buildFirstPersonPose(entity, isRightArm, partialTick);

        Vector3f grip = new Vector3f(0.0f, 0.0f, 0.0f);
        float seed = bladeSeed(entity);
        float[] rgb = color.clone();

        final int tierFinal = visualTier;
        final boolean enchFinal = enchanted;
        final float strainFinal = KiToolStrainState.getStrain(entity, tool);
        final float matFinal = KiToolAnimState.sampleProgress(entity, tool, statsData);
        KiToolAnimState.recordActiveVisual(entity, tool, visualTier, enchanted, rgb);
        final float integrityFinal = KiToolStrainState.getTipIntegrity(entity, tool);
        final float shardAgeFinal = KiToolStrainState.getShardAgeSec(entity, tool);
        final long shatterSeedFinal = KiToolStrainState.getShatterSeed(entity);
        KiToolAnimState.TransformSweep sweep = KiToolAnimState.sampleTransformSweep(entity, statsData, rgb);
        final float sweepProgFinal = sweep != null ? sweep.progress() : 0.0f;
        final float[] sweepRgbFinal = sweep != null ? sweep.targetRgb() : null;
        final boolean expiringFinal = (entity instanceof Player p) && enchanted
                && !KiToolInfusionData.isInfinite(p, tool)
                && KiToolInfusionData.getRemainingTicks(p, tool) > 0
                && KiToolInfusionData.getRemainingTicks(p, tool) <= 1200;
        final boolean surgeFinal = statsData != null && statsData.getStatus().isSurgeActive();

        Consumer<VertexConsumer> drawCall = vc ->
                KiToolMeshRenderer.renderTool(toolPose, vc, tool, tierFinal, enchFinal, grip, rgb, seed,
                        strainFinal, matFinal, integrityFinal, shardAgeFinal, shatterSeedFinal,
                        sweepProgFinal, sweepRgbFinal, expiringFinal, surgeFinal);

        drawCall.accept(bufferSource.getBuffer(ModRenderTypes.kiBlade()));
        FIRST_PERSON_BLOOM.add(drawCall);
        ci.cancel();
    }
}
