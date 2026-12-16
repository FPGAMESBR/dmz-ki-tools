package com.dmzkitools.client;

import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsClientConfig;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Crisp 5-Stage Procedural Ki Energy Mesh Renderer for Ki Tools (Pickaxe, Axe, Shovel, Hoe):
 *  - Tier 1 (kimanipulation 1..2): Raw angular geometric Ki constructs
 *  - Tier 2 (kimanipulation 3..4): Forged angular intermediate Ki tools (chevron pick, bearded axe, shield spade, wedge hoe)
 *  - Tier 3 (kimanipulation 5..8): Refined classic curved Ki tools
 *  - Tier 4 (kimanipulation 9..10): Master Ascended Ki tools (double-bit axe, lance pickaxe, winged spade, twin-claw hoe)
 *  - Enchanted (Active Ki Crystal Infusion): Master silhouette + orbiting glowing Ki rune rings!
 */
public final class KiToolMeshRenderer {
    private static final float ROD_U_START = 60.0f;
    private static final float ROD_U_END = 61.875f;
    private static final float ROD_U_HALO_END = 62.30f; // piece 0 (<63.5), lets outer glow fade to <0.0002 inside quad
    private static final float SOLID_U_START = 60.35f;
    private static final float SOLID_U_END = 61.50f;
    private static final float TINE_U_START = 80.0f;     // piece 5 = true tapered CLAW_TINE_LEN (0.7344, r0=0.05 -> r1=0)
    private static final float TINE_U_END = 80.7344f;
    private static final float TINE_U_HALO_END = 81.16f; // lets tine outer glow fade smoothly to <0.0002 inside quad
    private static final float V_HALF = 0.34f;
    private static final float V_HALF_HALO = 0.42f;
    private static final float V_HALO_SCALE = V_HALF_HALO / V_HALF;
    private static final float SHEET_V_HALF = 0.24f;

    // Per-draw-call animation state:
    //  - Lightsaber materialization growth frontier (activeMaterialize: 0..1)
    //  - Ki tip strain bend/flicker (activeStrain: 0..1)
    //  - Shattered tip integrity & reform (activeTipIntegrity: 0.18..1.0)
    //  - Transformation charge bottom-to-top color sweep (activeTransformSweep: 0..1)
    private static float activeStrain = 0.0f;
    private static float activeGripX = 0.0f;
    private static float activeGripY = 0.0f;
    private static float activeGripZ = 0.0f;
    private static float activeStrainTime = 0.0f;
    private static KiToolType activeTool = KiToolType.PICKAXE;
    private static float activeMaterialize = 1.0f;
    private static float activeGrowMinZ = -10.0f;
    private static float activeGrowMaxZ = 10.0f;
    private static float activeTipIntegrity = 1.0f;
    private static int activeTipStyle = 0;
    private static float activeTransformSweep = 0.0f;
    private static float[] activeTransformRgb = null;
    private static float[] activeWrapTransformRgb = null;
    private static float activeSweepBottomZ = 0.4f;
    private static float activeSweepSpan = 1.4f;
    private static boolean activeIsEnchantWrap = false;
    private static boolean activeExpiringSoon = false;
    private static boolean activeSurge = false;

    private static void refreshTipUv() {
        activeTipStyle = KiToolsClientConfig.TIP_STYLE.get();
    }

    private static float getFrontTipOffsetZ(KiToolType tool, int tier) {
        if (tool == KiToolType.SHOVEL) {
            return switch (tier) {
                case 1 -> -0.92f;
                case 2, 3 -> -0.98f;
                default -> -1.14f;
            };
        }
        return switch (tier) {
            case 1 -> -0.92f;
            case 2 -> -1.06f;
            case 3 -> -1.14f;
            default -> -1.32f;
        };
    }

    /**
     * Draws a pickaxe wing/beak using the selected Tip Style (all using clean SOLID_U — zero split/bugged tips):
     *  0 = Normal (Default — clean, classic straight/curved Ki bar)
     *  1 = Spearhead (compact, crisp faceted lance/arrowhead tip)
     *  2 = Needle (sleek razor-sharp continuously tapered Ki blade tip)
     */
    private static void drawPickBeak(Matrix4f pose, VertexConsumer vc, Vector3f[] pts, float[] normalWidths,
                                     float[] rgb, float seed) {
        if (activeTipStyle == 1) {
            // Spearhead: subtle compact flare near the tip, then crisp diamond point with seamless glow skirt
            float[] spearW = normalWidths.clone();
            int n = spearW.length;
            if (n >= 3) {
                spearW[n - 2] = Math.min(0.18f, spearW[n - 2] * 1.12f);
                spearW[n - 1] = 0.022f;
            } else if (n == 2) {
                spearW[1] = 0.022f;
            }
            drawContinuousCurveWithTipHalo(pose, vc, pts, spearW, SOLID_U_START, ROD_U_END, ROD_U_HALO_END, rgb, seed);
        } else if (activeTipStyle == 2) {
            // Needle: sleek continuous razor taper from base to fine point with seamless glow skirt
            float[] needleW = new float[normalWidths.length];
            int n = needleW.length;
            float baseW = normalWidths[0] * 0.85f;
            for (int i = 0; i < n; i++) {
                float t = n > 1 ? (i / (float) (n - 1)) : 1.0f;
                needleW[i] = baseW * (1.0f - t) + 0.022f * t;
            }
            drawContinuousCurveWithTipHalo(pose, vc, pts, needleW, SOLID_U_START, ROD_U_END, ROD_U_HALO_END, rgb, seed);
        } else {
            // Normal (Default): clean classic Ki pickaxe bar with full halo skirt so glow fades to 0 inside the quad
            drawContinuousCurveWithTipHalo(pose, vc, pts, normalWidths, SOLID_U_START, ROD_U_END, ROD_U_HALO_END, rgb, seed);
        }
    }

    private KiToolMeshRenderer() {}

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed) {
        renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed, 0.0f, 1.0f, 1.0f, -1.0f, 0L, 0.0f, null);
    }

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed, float strain) {
        renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed, strain, 1.0f, 1.0f, -1.0f, 0L, 0.0f, null);
    }

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed,
                                  float strain, float materializeProgress,
                                  float tipIntegrity, float shardAgeSec, long shatterSeed) {
        renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed,
                strain, materializeProgress, tipIntegrity, shardAgeSec, shatterSeed, 0.0f, null);
    }

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed,
                                  float strain, float materializeProgress,
                                  float tipIntegrity, float shardAgeSec, long shatterSeed,
                                  float transformSweep, float[] transformRgb) {
        renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed,
                strain, materializeProgress, tipIntegrity, shardAgeSec, shatterSeed,
                transformSweep, transformRgb, false, false);
    }

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed,
                                  float strain, float materializeProgress,
                                  float tipIntegrity, float shardAgeSec, long shatterSeed,
                                  float transformSweep, float[] transformRgb,
                                  boolean expiringSoon, boolean surgeActive) {
        refreshTipUv();
        int tier = Math.max(1, Math.min(4, visualTier));
        float buttZ = getButtOffsetZ(tool, tier);
        float tipLen = 0.13f + tier * 0.02f;
        float frontTipZ = getFrontTipOffsetZ(tool, tier);

        activeStrain = Math.max(0.0f, Math.min(1.0f, strain));
        activeGripX = grip.x;
        activeGripY = grip.y;
        activeGripZ = grip.z;
        activeTool = tool;
        activeStrainTime = (float) ((System.currentTimeMillis() & 0xFFFFFFFL) * 0.001);
        activeMaterialize = Math.max(0.0f, Math.min(1.0f, materializeProgress));
        activeTipIntegrity = Math.max(0.15f, Math.min(1.0f, tipIntegrity));
        activeTransformSweep = (transformRgb != null) ? Math.max(0.0f, Math.min(1.0f, transformSweep)) : 0.0f;
        activeTransformRgb = transformRgb;
        activeWrapTransformRgb = null;
        activeSweepBottomZ = grip.z + buttZ + tipLen;
        activeSweepSpan = Math.max(0.40f, (buttZ + tipLen) - frontTipZ);
        activeIsEnchantWrap = false;
        activeExpiringSoon = expiringSoon;
        activeSurge = surgeActive;

        if (activeMaterialize < 0.999f) {
            float pommelP = Math.min(1.0f, activeMaterialize * 1.9f);
            activeGrowMinZ = grip.z + 0.04f + (frontTipZ - 0.10f) * activeMaterialize;
            activeGrowMaxZ = grip.z - 0.04f + (buttZ + tipLen + 0.08f) * pommelP;
        } else {
            activeGrowMinZ = -10.0f;
            activeGrowMaxZ = 10.0f;
        }

        try {
            if (activeMaterialize > 0.02f) {
                switch (tool) {
                    case PICKAXE -> renderPickaxe(pose, vc, tier, grip, rgb, seed);
                    case AXE -> renderAxe(pose, vc, tier, grip, rgb, seed);
                    case SHOVEL -> renderShovel(pose, vc, tier, grip, rgb, seed);
                    case HOE -> renderHoe(pose, vc, tier, grip, rgb, seed);
                }
                // Solid tapered Ki pommel tip on ALL 4 tiers
                drawPommelTip(pose, vc, grip, buttZ, tier, rgb, seed);
                if (enchanted) {
                    float neckZ = getNeckStopOffsetZ(tool, tier);
                    activeIsEnchantWrap = true;
                    drawEnchantedWrap(pose, vc, grip, buttZ, neckZ, tier, rgb, seed);
                    activeIsEnchantWrap = false;
                }
                // Bright lightsaber leading-edge ignition flare while the Ki construct is shooting out
                if (activeMaterialize > 0.04f && activeMaterialize < 0.95f) {
                    float flareZ = activeGrowMinZ;
                    float savedMat = activeMaterialize;
                    activeMaterialize = 1.0f;
                    float flareR = 0.085f * (1.0f - savedMat * 0.35f);
                    float[] flareRgb = new float[]{
                            Math.min(1.0f, rgb[0] * 0.6f + 0.45f),
                            Math.min(1.0f, rgb[1] * 0.6f + 0.45f),
                            Math.min(1.0f, rgb[2] * 0.6f + 0.45f)
                    };
                    drawEnergyRing(pose, vc, new Vector3f(grip.x, grip.y, flareZ), flareR, 0.055f,
                            activeStrainTime * 5.0f, flareRgb, seed);
                    activeMaterialize = savedMat;
                }
            }

            // Flying crystalline Ki shards when the tip shatters after stubbornly hitting an unbreakable-tier block
            if (shardAgeSec >= 0.0f && shardAgeSec < KiToolStrainState.SHARD_LIFETIME_SEC) {
                activeStrain = 0.0f;
                activeMaterialize = 1.0f;
                activeTipIntegrity = 1.0f;
                activeIsEnchantWrap = false;
                float neckZ = getNeckStopOffsetZ(tool, tier);
                drawShatterShards(pose, vc, grip, tool, neckZ, shardAgeSec, shatterSeed, enchanted, rgb, seed);
            }
        } finally {
            activeStrain = 0.0f;
            activeMaterialize = 1.0f;
            activeTipIntegrity = 1.0f;
            activeTransformSweep = 0.0f;
            activeTransformRgb = null;
            activeWrapTransformRgb = null;
            activeIsEnchantWrap = false;
            activeExpiringSoon = false;
            activeSurge = false;
        }
    }

    private static void drawPommelTip(Matrix4f pose, VertexConsumer vc, Vector3f grip,
                                      float buttOffsetZ, int tier, float[] rgb, float seed) {
        float tipLen = 0.13f + tier * 0.02f;
        float baseW = 0.16f + tier * 0.015f;
        Vector3f base = new Vector3f(grip.x, grip.y, grip.z + buttOffsetZ - 0.02f);
        Vector3f tip = new Vector3f(grip.x, grip.y, grip.z + buttOffsetZ + tipLen);
        drawContinuousCurveWithTipHalo(pose, vc, new Vector3f[]{base, tip}, new float[]{baseW, 0.055f},
                TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);
    }

    private static float getButtOffsetZ(KiToolType tool, int tier) {
        if (tool == KiToolType.SHOVEL) {
            return switch (tier) {
                case 1 -> 0.28f;
                case 2, 3 -> 0.30f;
                default -> 0.38f;
            };
        }
        return switch (tier) {
            case 1 -> 0.32f;
            case 2 -> 0.34f;
            case 3 -> 0.36f;
            default -> 0.44f;
        };
    }

    /**
     * Exact Z offset (relative to grip) where the bare handle ends right beneath the tool's blade/head,
     * so enchanted ribbons & collar never clip into wide blades like the Axe.
     */
    private static float getNeckStopOffsetZ(KiToolType tool, int tier) {
        if (tool == KiToolType.AXE) {
            return switch (tier) {
                case 1 -> -0.52f; // head -0.84 + 0.32
                case 2 -> -0.54f; // head -0.88 + 0.34
                case 3 -> -0.54f; // head -0.90 + 0.36
                default -> -0.54f; // head -1.00 + 0.46
            };
        }
        if (tool == KiToolType.SHOVEL) {
            return switch (tier) {
                case 1 -> -0.44f;
                case 2, 3 -> -0.46f;
                default -> -0.48f;
            };
        }
        if (tool == KiToolType.HOE) {
            return switch (tier) {
                case 1 -> -0.70f;
                case 2 -> -0.72f;
                case 3 -> -0.74f;
                default -> -0.82f;
            };
        }
        // PICKAXE
        return switch (tier) {
            case 1 -> -0.68f;
            case 2 -> -0.72f;
            case 3 -> -0.74f;
            default -> -0.82f;
        };
    }

    // ==================== PICKAXE ====================

    private static void renderPickaxe(Matrix4f pose, VertexConsumer vc, int tier,
                                      Vector3f grip, float[] rgb, float seed) {
        if (tier <= 1) {
            // Tier 1 (Lv 1-2): Raw straight T-bar pick
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.32f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.84f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            float[] w = {0.19f, 0.16f, 0.12f};
            drawPickBeak(pose, vc, new Vector3f[]{
                            head,
                            new Vector3f(head.x, head.y + 0.30f, head.z),
                            new Vector3f(head.x, head.y + 0.46f, head.z)},
                    w, rgb, seed);
            drawPickBeak(pose, vc, new Vector3f[]{
                            head,
                            new Vector3f(head.x, head.y - 0.30f, head.z),
                            new Vector3f(head.x, head.y - 0.46f, head.z)},
                    w, rgb, seed);
            return;
        }

        if (tier == 2) {
            // Tier 2 (Lv 3-4): Forged angular chevron pick with reinforced collar & short front beak
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.34f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.88f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.20f, 0.20f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] upWing = {
                    new Vector3f(head.x, head.y - 0.02f, head.z - 0.02f),
                    new Vector3f(head.x, head.y + 0.28f, head.z + 0.05f),
                    new Vector3f(head.x, head.y + 0.56f, head.z + 0.18f)
            };
            Vector3f[] downWing = {
                    new Vector3f(head.x, head.y + 0.02f, head.z - 0.02f),
                    new Vector3f(head.x, head.y - 0.28f, head.z + 0.05f),
                    new Vector3f(head.x, head.y - 0.56f, head.z + 0.18f)
            };
            float[] w = {0.21f, 0.18f, 0.13f};
            drawPickBeak(pose, vc, upWing, w, rgb, seed);
            drawPickBeak(pose, vc, downWing, w, rgb, seed);

            drawPickBeak(pose, vc,
                    new Vector3f[]{head, new Vector3f(head.x, head.y, head.z - 0.16f)},
                    new float[]{0.16f, 0.09f}, rgb, seed);
            return;
        }

        if (tier == 3) {
            // Tier 3 (Lv 5-8): Refined classic curved pickaxe
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.36f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.90f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.21f, 0.21f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] upArch = {
                    new Vector3f(head.x, head.y - 0.04f, head.z - 0.02f),
                    new Vector3f(head.x, head.y + 0.16f, head.z - 0.01f),
                    new Vector3f(head.x, head.y + 0.34f, head.z + 0.05f),
                    new Vector3f(head.x, head.y + 0.50f, head.z + 0.14f),
                    new Vector3f(head.x, head.y + 0.64f, head.z + 0.27f)
            };
            Vector3f[] downArch = {
                    new Vector3f(head.x, head.y + 0.04f, head.z - 0.02f),
                    new Vector3f(head.x, head.y - 0.16f, head.z - 0.01f),
                    new Vector3f(head.x, head.y - 0.34f, head.z + 0.05f),
                    new Vector3f(head.x, head.y - 0.50f, head.z + 0.14f),
                    new Vector3f(head.x, head.y - 0.64f, head.z + 0.27f)
            };
            float[] archWidths = {0.22f, 0.21f, 0.19f, 0.16f, 0.12f};
            drawPickBeak(pose, vc, upArch, archWidths, rgb, seed);
            drawPickBeak(pose, vc, downArch, archWidths, rgb, seed);
            return;
        }

        // Tier 4 (Lv 9-10) & Enchanted: Master Ascended Ki Pickaxe
        Vector3f pommel = new Vector3f(grip.x, grip.y, grip.z + 0.44f);
        Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 1.00f);
        drawContinuousCurve(pose, vc, new Vector3f[]{pommel, head}, new float[]{0.23f, 0.24f},
                ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

        drawPickBeak(pose, vc,
                new Vector3f[]{head, new Vector3f(head.x, head.y, head.z - 0.28f)},
                new float[]{0.20f, 0.10f}, rgb, seed);

        Vector3f[] upArch = {
                new Vector3f(head.x, head.y - 0.04f, head.z - 0.04f),
                new Vector3f(head.x, head.y + 0.20f, head.z - 0.03f),
                new Vector3f(head.x, head.y + 0.42f, head.z + 0.06f),
                new Vector3f(head.x, head.y + 0.62f, head.z + 0.18f),
                new Vector3f(head.x, head.y + 0.76f, head.z + 0.34f)
        };
        Vector3f[] downArch = {
                new Vector3f(head.x, head.y + 0.04f, head.z - 0.04f),
                new Vector3f(head.x, head.y - 0.20f, head.z - 0.03f),
                new Vector3f(head.x, head.y - 0.42f, head.z + 0.06f),
                new Vector3f(head.x, head.y - 0.62f, head.z + 0.18f),
                new Vector3f(head.x, head.y - 0.76f, head.z + 0.34f)
        };
        float[] archWidths = {0.24f, 0.23f, 0.20f, 0.16f, 0.12f};
        drawPickBeak(pose, vc, upArch, archWidths, rgb, seed);
        drawPickBeak(pose, vc, downArch, archWidths, rgb, seed);

        drawEnergyRing(pose, vc, new Vector3f(head.x, head.y, head.z + 0.16f), 0.14f, 0.09f, 0.0f, rgb, seed);
    }

    // ==================== AXE ====================

    private static void renderAxe(Matrix4f pose, VertexConsumer vc, int tier,
                                  Vector3f grip, float[] rgb, float seed) {
        if (tier <= 1) {
            // Tier 1 (Lv 1-2): Raw blocky cleaver axe
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.32f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.84f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] spine = {
                    new Vector3f(head.x, head.y + 0.01f, head.z - 0.02f),
                    new Vector3f(head.x, head.y + 0.01f, head.z + 0.26f)
            };
            Vector3f[] edge = {
                    new Vector3f(head.x, head.y - 0.38f, head.z - 0.02f),
                    new Vector3f(head.x, head.y - 0.34f, head.z + 0.26f)
            };
            drawSolidBladePrism(pose, vc, spine, edge, 0.026f, rgb, seed);
            return;
        }

        if (tier == 2) {
            // Tier 2 (Lv 3-4): Bearded Nordic-style angular war-hatchet with blunt top poll
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.34f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.88f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.20f, 0.20f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] spine = {
                    new Vector3f(head.x, head.y + 0.02f, head.z - 0.04f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.10f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.24f)
            };
            Vector3f[] beardedEdge = {
                    new Vector3f(head.x, head.y - 0.38f, head.z - 0.12f),
                    new Vector3f(head.x, head.y - 0.48f, head.z + 0.12f),
                    new Vector3f(head.x, head.y - 0.42f, head.z + 0.38f)
            };
            drawSolidBladePrism(pose, vc, spine, beardedEdge, 0.028f, rgb, seed);

            // Compact blunt hammer poll on top (+Y)
            Vector3f[] pollBase = {
                    new Vector3f(head.x, head.y, head.z + 0.02f),
                    new Vector3f(head.x, head.y, head.z + 0.16f)
            };
            Vector3f[] pollTop = {
                    new Vector3f(head.x, head.y + 0.11f, head.z + 0.03f),
                    new Vector3f(head.x, head.y + 0.11f, head.z + 0.15f)
            };
            drawSolidBladePrism(pose, vc, pollBase, pollTop, 0.024f, rgb, seed);
            return;
        }

        if (tier == 3) {
            // Tier 3 (Lv 5-8): Refined classic crescent battle-axe
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.36f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.90f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.21f, 0.21f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] spine = {
                    new Vector3f(head.x, head.y + 0.02f, head.z - 0.06f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.03f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.12f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.21f),
                    new Vector3f(head.x, head.y + 0.02f, head.z + 0.29f)
            };
            Vector3f[] cuttingEdge = {
                    new Vector3f(head.x, head.y - 0.44f, head.z - 0.22f),
                    new Vector3f(head.x, head.y - 0.54f, head.z - 0.04f),
                    new Vector3f(head.x, head.y - 0.58f, head.z + 0.12f),
                    new Vector3f(head.x, head.y - 0.52f, head.z + 0.28f),
                    new Vector3f(head.x, head.y - 0.40f, head.z + 0.42f)
            };
            drawSolidBladePrism(pose, vc, spine, cuttingEdge, 0.028f, rgb, seed);

            Vector3f[] topSpine = {
                    new Vector3f(head.x, head.y - 0.01f, head.z - 0.02f),
                    new Vector3f(head.x, head.y - 0.01f, head.z + 0.08f),
                    new Vector3f(head.x, head.y - 0.01f, head.z + 0.18f)
            };
            Vector3f[] topEdge = {
                    new Vector3f(head.x, head.y + 0.16f, head.z + 0.02f),
                    new Vector3f(head.x, head.y + 0.20f, head.z + 0.08f),
                    new Vector3f(head.x, head.y + 0.14f, head.z + 0.16f)
            };
            drawSolidBladePrism(pose, vc, topSpine, topEdge, 0.022f, rgb, seed);
            return;
        }

        // Tier 4 (Lv 9-10) & Enchanted: Master Double-Bit Battle-Axe
        Vector3f pommel = new Vector3f(grip.x, grip.y, grip.z + 0.44f);
        Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 1.00f);
        drawContinuousCurve(pose, vc, new Vector3f[]{pommel, head}, new float[]{0.23f, 0.24f},
                ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

        drawContinuousCurveWithTipHalo(pose, vc,
                new Vector3f[]{head, new Vector3f(head.x, head.y, head.z - 0.28f)},
                new float[]{0.24f, 0.12f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);

        Vector3f[] spine = {
                new Vector3f(head.x, head.y + 0.02f, head.z - 0.08f),
                new Vector3f(head.x, head.y + 0.02f, head.z + 0.04f),
                new Vector3f(head.x, head.y + 0.02f, head.z + 0.16f),
                new Vector3f(head.x, head.y + 0.02f, head.z + 0.28f),
                new Vector3f(head.x, head.y + 0.02f, head.z + 0.38f)
        };
        Vector3f[] cuttingEdge = {
                new Vector3f(head.x, head.y - 0.52f, head.z - 0.26f),
                new Vector3f(head.x, head.y - 0.64f, head.z - 0.06f),
                new Vector3f(head.x, head.y - 0.68f, head.z + 0.14f),
                new Vector3f(head.x, head.y - 0.60f, head.z + 0.34f),
                new Vector3f(head.x, head.y - 0.46f, head.z + 0.50f)
        };
        drawSolidBladePrism(pose, vc, spine, cuttingEdge, 0.030f, rgb, seed);

        Vector3f[] topEdge = {
                new Vector3f(head.x, head.y + 0.34f, head.z - 0.16f),
                new Vector3f(head.x, head.y + 0.42f, head.z + 0.02f),
                new Vector3f(head.x, head.y + 0.44f, head.z + 0.16f),
                new Vector3f(head.x, head.y + 0.38f, head.z + 0.30f),
                new Vector3f(head.x, head.y + 0.28f, head.z + 0.42f)
        };
        drawSolidBladePrism(pose, vc, spine, topEdge, 0.025f, rgb, seed);

        drawEnergyRing(pose, vc, new Vector3f(head.x, head.y, head.z + 0.42f), 0.14f, 0.09f, 0.0f, rgb, seed);
    }

    // ==================== SHOVEL ====================

    private static void renderShovel(Matrix4f pose, VertexConsumer vc, int tier,
                                     Vector3f grip, float[] rgb, float seed) {
        if (tier <= 1) {
            // Tier 1 (Lv 1-2): Raw diamond-kite spade
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.28f);
            Vector3f neck = new Vector3f(grip.x, grip.y, grip.z - 0.50f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, neck}, new float[]{0.17f, 0.17f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] topEdge = {
                    new Vector3f(neck.x, neck.y + 0.03f, neck.z),
                    new Vector3f(neck.x, neck.y + 0.17f, neck.z - 0.16f),
                    new Vector3f(neck.x, neck.y + 0.01f, neck.z - 0.38f)
            };
            Vector3f[] bottomEdge = {
                    new Vector3f(neck.x, neck.y - 0.03f, neck.z),
                    new Vector3f(neck.x, neck.y - 0.17f, neck.z - 0.16f),
                    new Vector3f(neck.x, neck.y - 0.01f, neck.z - 0.38f)
            };
            drawSolidBladePrism(pose, vc, topEdge, bottomEdge, 0.026f, rgb, seed);
            return;
        }

        if (tier == 2) {
            // Tier 2 (Lv 3-4): Forged flat-shouldered shield spade with glowing central spine
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.30f);
            Vector3f neck = new Vector3f(grip.x, grip.y, grip.z - 0.52f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, neck}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] topEdge = {
                    new Vector3f(neck.x, neck.y + 0.18f, neck.z - 0.02f),
                    new Vector3f(neck.x, neck.y + 0.18f, neck.z - 0.20f),
                    new Vector3f(neck.x, neck.y + 0.01f, neck.z - 0.42f)
            };
            Vector3f[] bottomEdge = {
                    new Vector3f(neck.x, neck.y - 0.18f, neck.z - 0.02f),
                    new Vector3f(neck.x, neck.y - 0.18f, neck.z - 0.20f),
                    new Vector3f(neck.x, neck.y - 0.01f, neck.z - 0.42f)
            };
            drawSolidBladePrism(pose, vc, topEdge, bottomEdge, 0.028f, rgb, seed);
            drawContinuousCurveWithTipHalo(pose, vc,
                    new Vector3f[]{neck, new Vector3f(neck.x, neck.y, neck.z - 0.44f)},
                    new float[]{0.18f, 0.10f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);
            return;
        }

        if (tier == 3) {
            // Tier 3 (Lv 5-8): Refined rounded spade
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.30f);
            Vector3f neck = new Vector3f(grip.x, grip.y, grip.z - 0.52f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, neck}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] topEdge = {
                    new Vector3f(neck.x, neck.y + 0.07f, neck.z + 0.01f),
                    new Vector3f(neck.x, neck.y + 0.18f, neck.z - 0.06f),
                    new Vector3f(neck.x, neck.y + 0.19f, neck.z - 0.22f),
                    new Vector3f(neck.x, neck.y + 0.13f, neck.z - 0.33f),
                    new Vector3f(neck.x, neck.y + 0.02f, neck.z - 0.40f)
            };
            Vector3f[] bottomEdge = {
                    new Vector3f(neck.x, neck.y - 0.07f, neck.z + 0.01f),
                    new Vector3f(neck.x, neck.y - 0.18f, neck.z - 0.06f),
                    new Vector3f(neck.x, neck.y - 0.19f, neck.z - 0.22f),
                    new Vector3f(neck.x, neck.y - 0.13f, neck.z - 0.33f),
                    new Vector3f(neck.x, neck.y - 0.02f, neck.z - 0.40f)
            };
            drawSolidBladePrism(pose, vc, topEdge, bottomEdge, 0.030f, rgb, seed);
            return;
        }

        // Tier 4 (Lv 9-10) & Enchanted: Master Ascended Ki Spade
        Vector3f pommel = new Vector3f(grip.x, grip.y, grip.z + 0.38f);
        Vector3f neck = new Vector3f(grip.x, grip.y, grip.z - 0.58f);
        drawContinuousCurve(pose, vc, new Vector3f[]{pommel, neck}, new float[]{0.21f, 0.22f},
                ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

        Vector3f[] topEdge = {
                new Vector3f(neck.x, neck.y + 0.09f, neck.z + 0.02f),
                new Vector3f(neck.x, neck.y + 0.24f, neck.z - 0.06f),
                new Vector3f(neck.x, neck.y + 0.25f, neck.z - 0.26f),
                new Vector3f(neck.x, neck.y + 0.16f, neck.z - 0.42f),
                new Vector3f(neck.x, neck.y + 0.02f, neck.z - 0.52f)
        };
        Vector3f[] bottomEdge = {
                new Vector3f(neck.x, neck.y - 0.09f, neck.z + 0.02f),
                new Vector3f(neck.x, neck.y - 0.24f, neck.z - 0.06f),
                new Vector3f(neck.x, neck.y - 0.25f, neck.z - 0.26f),
                new Vector3f(neck.x, neck.y - 0.16f, neck.z - 0.42f),
                new Vector3f(neck.x, neck.y - 0.02f, neck.z - 0.52f)
        };
        drawSolidBladePrism(pose, vc, topEdge, bottomEdge, 0.034f, rgb, seed);

        drawContinuousCurveWithTipHalo(pose, vc,
                new Vector3f[]{neck, new Vector3f(neck.x, neck.y + 0.30f, neck.z + 0.06f)},
                new float[]{0.18f, 0.11f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);
        drawContinuousCurveWithTipHalo(pose, vc,
                new Vector3f[]{neck, new Vector3f(neck.x, neck.y - 0.30f, neck.z + 0.06f)},
                new float[]{0.18f, 0.11f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);

        drawEnergyRing(pose, vc, new Vector3f(neck.x, neck.y, neck.z + 0.10f), 0.13f, 0.08f, 0.0f, rgb, seed);
    }

    // ==================== HOE ====================

    private static void renderHoe(Matrix4f pose, VertexConsumer vc, int tier,
                                  Vector3f grip, float[] rgb, float seed) {
        if (tier <= 1) {
            // Tier 1 (Lv 1-2): Clean minimalist flat farming hoe blade with smooth top cap
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.32f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.82f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            // Smooth tapered top cap so the handle end never shows a hard diagonal seam
            drawContinuousCurveWithTipHalo(pose, vc,
                    new Vector3f[]{new Vector3f(head.x, head.y, head.z + 0.04f), new Vector3f(head.x, head.y, head.z - 0.08f)},
                    new float[]{0.15f, 0.08f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);

            // Compact flat farming hoe blade extending cleanly downward (-Y) with slight hoe rake angle
            Vector3f[] leftEdge = {
                    new Vector3f(head.x - 0.075f, head.y + 0.01f, head.z - 0.01f),
                    new Vector3f(head.x - 0.095f, head.y - 0.29f, head.z + 0.03f)
            };
            Vector3f[] rightEdge = {
                    new Vector3f(head.x + 0.075f, head.y + 0.01f, head.z - 0.01f),
                    new Vector3f(head.x + 0.095f, head.y - 0.29f, head.z + 0.03f)
            };
            drawSolidBladePrism(pose, vc, leftEdge, rightEdge, 0.025f, rgb, seed);
            return;
        }

        if (tier == 2) {
            // Tier 2 (Lv 3-4): Forged narrow rectangular farming blade + short rear spur
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.34f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.86f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.19f, 0.19f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] leftEdge = {
                    new Vector3f(head.x - 0.11f, head.y + 0.01f, head.z - 0.01f),
                    new Vector3f(head.x - 0.13f, head.y - 0.32f, head.z + 0.03f)
            };
            Vector3f[] rightEdge = {
                    new Vector3f(head.x + 0.11f, head.y + 0.01f, head.z - 0.01f),
                    new Vector3f(head.x + 0.13f, head.y - 0.32f, head.z + 0.03f)
            };
            drawSolidBladePrism(pose, vc, leftEdge, rightEdge, 0.028f, rgb, seed);

            // Short top spur (+Y)
            drawContinuousCurveWithTipHalo(pose, vc,
                    new Vector3f[]{head, new Vector3f(head.x, head.y + 0.16f, head.z + 0.03f)},
                    new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);
            return;
        }

        if (tier == 3) {
            // Tier 3 (Lv 5-8): Refined wide trapezoidal hoe
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.36f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.88f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.20f, 0.20f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            Vector3f[] leftEdge = {
                    new Vector3f(head.x - 0.13f, head.y + 0.02f, head.z - 0.02f),
                    new Vector3f(head.x - 0.18f, head.y - 0.10f, head.z - 0.01f),
                    new Vector3f(head.x - 0.22f, head.y - 0.23f, head.z + 0.02f),
                    new Vector3f(head.x - 0.24f, head.y - 0.35f, head.z + 0.05f)
            };
            Vector3f[] rightEdge = {
                    new Vector3f(head.x + 0.13f, head.y + 0.02f, head.z - 0.02f),
                    new Vector3f(head.x + 0.18f, head.y - 0.10f, head.z - 0.01f),
                    new Vector3f(head.x + 0.22f, head.y - 0.23f, head.z + 0.02f),
                    new Vector3f(head.x + 0.24f, head.y - 0.35f, head.z + 0.05f)
            };
            drawSolidBladePrism(pose, vc, leftEdge, rightEdge, 0.032f, rgb, seed);
            return;
        }

        // Tier 4 (Lv 9-10) & Enchanted: Master Ascended Ki Hoe
        Vector3f pommel = new Vector3f(grip.x, grip.y, grip.z + 0.44f);
        Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.98f);
        drawContinuousCurve(pose, vc, new Vector3f[]{pommel, head}, new float[]{0.22f, 0.23f},
                ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

        Vector3f[] leftEdge = {
                new Vector3f(head.x - 0.16f, head.y + 0.03f, head.z - 0.03f),
                new Vector3f(head.x - 0.23f, head.y - 0.12f, head.z - 0.02f),
                new Vector3f(head.x - 0.28f, head.y - 0.28f, head.z + 0.02f),
                new Vector3f(head.x - 0.31f, head.y - 0.42f, head.z + 0.06f)
        };
        Vector3f[] rightEdge = {
                new Vector3f(head.x + 0.16f, head.y + 0.03f, head.z - 0.03f),
                new Vector3f(head.x + 0.23f, head.y - 0.12f, head.z - 0.02f),
                new Vector3f(head.x + 0.28f, head.y - 0.28f, head.z + 0.02f),
                new Vector3f(head.x + 0.31f, head.y - 0.42f, head.z + 0.06f)
        };
        drawSolidBladePrism(pose, vc, leftEdge, rightEdge, 0.036f, rgb, seed);

        drawContinuousCurveWithTipHalo(pose, vc,
                new Vector3f[]{new Vector3f(head.x - 0.08f, head.y, head.z), new Vector3f(head.x - 0.12f, head.y + 0.24f, head.z + 0.05f)},
                new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);
        drawContinuousCurveWithTipHalo(pose, vc,
                new Vector3f[]{new Vector3f(head.x + 0.08f, head.y, head.z), new Vector3f(head.x + 0.12f, head.y + 0.24f, head.z + 0.05f)},
                new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, TINE_U_HALO_END, rgb, seed);

        drawEnergyRing(pose, vc, new Vector3f(head.x, head.y, head.z + 0.14f), 0.13f, 0.08f, 0.0f, rgb, seed);
    }

    // ==================== ENCHANTED ARCANE KI WRAP (ALL 4 TIERS) ====================

    /**
     * Computes a contrasting arcane enchantment color (amethyst-violet shimmer by default,
     * or celestial gold if the player's own Ki is already purple/violet) so enchanted details
     * clearly wrap the player's natural Ki color.
     */
    private static float[] arcaneEnchantColor(float[] baseRgb, float time) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 2.4f);
        int mode = KiToolsClientConfig.ENCHANT_COLOR.get();
        return switch (mode) {
            case 1 -> new float[]{0.72f + 0.18f * pulse, 0.18f + 0.14f * pulse, 1.0f};          // Violet
            case 2 -> new float[]{1.0f, 0.76f + 0.16f * pulse, 0.20f + 0.12f * pulse};          // Gold
            case 3 -> new float[]{0.18f + 0.14f * pulse, 0.86f + 0.14f * pulse, 1.0f};          // Cyan
            case 4 -> new float[]{1.0f, 0.16f + 0.14f * pulse, 0.22f + 0.12f * pulse};          // Crimson
            case 5 -> new float[]{0.18f + 0.14f * pulse, 1.0f, 0.36f + 0.18f * pulse};          // Emerald
            case 6 -> new float[]{0.86f + 0.14f * pulse, 0.92f + 0.08f * pulse, 1.0f};          // Silver-White (UI)
            case 7 -> new float[]{1.0f, 0.32f + 0.18f * pulse, 0.76f + 0.16f * pulse};          // Rose
            case 8 -> {                                                                         // Rainbow Chroma
                float hue = (time * 0.18f) % 1.0f;
                int rgbInt = java.awt.Color.HSBtoRGB(hue, 0.82f, 1.0f);
                yield new float[]{
                        ((rgbInt >> 16) & 0xFF) / 255.0f,
                        ((rgbInt >> 8) & 0xFF) / 255.0f,
                        (rgbInt & 0xFF) / 255.0f
                };
            }
            default -> {                                                                        // 0 = Auto (Arcane)
                boolean baseIsPurple = baseRgb[0] > 0.50f && baseRgb[2] > 0.52f && baseRgb[1] < 0.48f;
                if (baseIsPurple) {
                    yield new float[]{1.0f, 0.76f + 0.16f * pulse, 0.22f + 0.14f * pulse};
                }
                yield new float[]{0.72f + 0.18f * pulse, 0.18f + 0.14f * pulse, 1.0f};
            }
        };
    }

    /**
     * Renders sleek tier-matched enchanted Ki details in contrasting arcane color:
     *  1) Faceted arcane pommel crystal at the base of the handle
     *  2) Twin tight helical Ki energy ribbons coiling along the handle
     *  3) Compact glowing arcane neck collar right beneath the tool head
     */
    private static void drawEnchantedWrap(Matrix4f pose, VertexConsumer vc, Vector3f grip,
                                          float buttOffsetZ, float neckStopOffsetZ, int tier,
                                          float[] baseRgb, float seed) {
        double seconds = (System.currentTimeMillis() & 0xFFFFFFFL) * 0.001;
        float time = (float) (seconds * 2.0);
        float[] enchRgb = arcaneEnchantColor(baseRgb, time);

        // In Auto mode (0), let the enchantment wrap smoothly sweep into the next transformation's
        // contrasting arcane color from bottom-to-top in sync with the tool's transformation sweep!
        if (KiToolsClientConfig.ENCHANT_COLOR.get() == 0
                && activeTransformSweep > 0.005f && activeTransformRgb != null) {
            float[] nextEnch = arcaneEnchantColor(activeTransformRgb, time);
            if (activeExpiringSoon) {
                float urgency = 0.5f + 0.5f * (float) Math.sin(seconds * 11.5);
                float pulseScale = 0.42f + 0.85f * urgency;
                nextEnch = new float[]{
                        Math.min(1.0f, nextEnch[0] * pulseScale + 0.12f * urgency),
                        Math.min(1.0f, nextEnch[1] * pulseScale + 0.08f * urgency),
                        Math.min(1.0f, nextEnch[2] * pulseScale + 0.08f * urgency)
                };
            }
            if (activeStrain > 0.005f) {
                float lum = nextEnch[0] * 0.299f + nextEnch[1] * 0.587f + nextEnch[2] * 0.114f;
                float fade = activeStrain * 0.72f;
                float dim = 1.0f - activeStrain * 0.58f;
                nextEnch = new float[]{
                        (nextEnch[0] * (1.0f - fade) + lum * fade) * dim,
                        (nextEnch[1] * (1.0f - fade) + lum * fade) * dim,
                        (nextEnch[2] * (1.0f - fade) + lum * fade) * dim
                };
            }
            activeWrapTransformRgb = nextEnch;
        } else {
            activeWrapTransformRgb = null;
        }

        float zButt = grip.z + buttOffsetZ;
        float zNeck = grip.z + neckStopOffsetZ;

        // 1) Faceted arcane pommel crystal seated flush over the Ki pommel tip
        //    Only emerges once the lightsaber materialization reaches the pommel (never floats in air!)
        float tipLen = 0.13f + tier * 0.02f;
        float pommelScale = activeMaterialize < 0.999f
                ? Math.max(0.0f, Math.min(1.0f, (activeGrowMaxZ - zButt) / Math.max(0.05f, tipLen)))
                : 1.0f;
        if (pommelScale > 0.05f) {
            float crystalW = (0.11f + tier * 0.012f) * pommelScale;
            Vector3f[] pommelPts = {
                    new Vector3f(grip.x, grip.y, zButt - 0.04f),
                    new Vector3f(grip.x, grip.y, zButt + tipLen * 0.42f * pommelScale),
                    new Vector3f(grip.x, grip.y, zButt + tipLen * 1.05f * pommelScale)
            };
            float[] pommelWidths = {crystalW * 0.72f, crystalW, 0.032f * pommelScale};
            drawContinuousCurveWithTipHalo(pose, vc, pommelPts, pommelWidths,
                    TINE_U_START, TINE_U_END, TINE_U_HALO_END, enchRgb, seed);
        }

        // 2) Twin smooth helical arcane ribbons tightly locked onto the materialized part of the Ki handle.
        //    Grows up along the forming handle during lightsaber materialization (zero floating!),
        //    visibly fades under Ki Strain, and pulses rapidly when < 1 minute remains on the timer.
        float[] wrapRgb = enchRgb;
        float expiringPulseW = 1.0f;
        if (activeExpiringSoon) {
            float urgency = 0.5f + 0.5f * (float) Math.sin(seconds * 11.5);
            float pulseScale = 0.42f + 0.85f * urgency;
            expiringPulseW = 0.85f + 0.30f * urgency;
            wrapRgb = new float[]{
                    Math.min(1.0f, enchRgb[0] * pulseScale + 0.12f * urgency),
                    Math.min(1.0f, enchRgb[1] * pulseScale + 0.08f * urgency),
                    Math.min(1.0f, enchRgb[2] * pulseScale + 0.08f * urgency)
            };
        }
        if (activeStrain > 0.005f) {
            float lum = wrapRgb[0] * 0.299f + wrapRgb[1] * 0.587f + wrapRgb[2] * 0.114f;
            float fade = activeStrain * 0.72f;
            float dim = 1.0f - activeStrain * 0.58f;
            wrapRgb = new float[]{
                    (wrapRgb[0] * (1.0f - fade) + lum * fade) * dim,
                    (wrapRgb[1] * (1.0f - fade) + lum * fade) * dim,
                    (wrapRgb[2] * (1.0f - fade) + lum * fade) * dim
            };
        }

        float fullStart = zButt - 0.03f;
        float fullEnd = zNeck;
        float zStart = activeMaterialize < 0.999f ? Math.min(fullStart, activeGrowMaxZ - 0.02f) : fullStart;
        float zEnd = activeMaterialize < 0.999f ? Math.max(fullEnd, activeGrowMinZ + 0.02f) : fullEnd;
        float fullLen = Math.max(0.05f, fullStart - fullEnd);
        float formedLen = zStart - zEnd;

        if (formedLen > 0.06f) {
            float formedFrac = Math.min(1.0f, formedLen / fullLen);
            int segs = 22;
            float turns = (tier <= 2 ? 1.5f : 2.0f) * formedFrac;
            float helixR = 0.054f + tier * 0.004f;
            float ribbonW = (0.040f + tier * 0.004f) * (1.0f - activeStrain * 0.28f) * expiringPulseW;
            float flowSpeed = activeExpiringSoon ? 5.6f : 2.8f;
            float flowPhase = (float) ((seconds * flowSpeed) % (Math.PI * 2.0));

            for (int strand = 0; strand < 2; strand++) {
                float phaseOffset = strand * (float) Math.PI;
                Vector3f[] pts = new Vector3f[segs + 1];
                float[] widths = new float[segs + 1];
                for (int i = 0; i <= segs; i++) {
                    float t = i / (float) segs;
                    float angle = phaseOffset + t * turns * (float) (2.0 * Math.PI) - flowPhase;
                    float z = zStart + (zEnd - zStart) * t;
                    float endTaper = (float) Math.sin(t * Math.PI);
                    float r = helixR * (0.72f + 0.28f * endTaper);
                    pts[i] = new Vector3f(
                            grip.x + (float) Math.cos(angle) * r,
                            grip.y + (float) Math.sin(angle) * r,
                            z
                    );
                    widths[i] = ribbonW * (0.55f + 0.45f * endTaper);
                }
                drawContinuousCurve(pose, vc, pts, widths, SOLID_U_START, SOLID_U_END, V_HALF, wrapRgb, seed);
            }
        }

        // 3) Sleek static arcane neck collar — only blooms once the forming beam reaches the neck!
        float collarAppear = activeMaterialize < 0.999f
                ? Math.max(0.0f, Math.min(1.0f, (zNeck + 0.06f - activeGrowMinZ) / 0.14f))
                : 1.0f;
        if (collarAppear > 0.05f) {
            float collarR = (0.072f + tier * 0.007f) * collarAppear;
            float collarW = 0.048f * (1.0f - activeStrain * 0.25f) * collarAppear;
            drawEnergyRing(pose, vc, new Vector3f(grip.x, grip.y, fullEnd), collarR, collarW, 0.0f, wrapRgb, seed);
        }
    }

    /**
     * Renders 9 crisp glowing Ki shards bursting cleanly off the fractured tip using DMZ's native Ki shader
     * (no weird external particles — pure glowing Ki energy fragments with arc & dissipation).
     */
    private static void drawShatterShards(Matrix4f pose, VertexConsumer vc, Vector3f grip,
                                          KiToolType tool, float neckOffsetZ,
                                          float ageSec, long shatterSeed,
                                          boolean enchanted, float[] rgb, float seed) {
        float lifeFrac = Math.max(0.0f, Math.min(1.0f, ageSec / KiToolStrainState.SHARD_LIFETIME_SEC));
        float fadeScale = (1.0f - lifeFrac) * (1.0f - lifeFrac * 0.45f);
        if (fadeScale <= 0.02f) {
            return;
        }

        // Exact striking-tip burst origin in tool-local space
        float ox = grip.x;
        float oy = (tool == KiToolType.SHOVEL) ? grip.y : (grip.y - 0.36f);
        float oz = (tool == KiToolType.SHOVEL) ? (grip.z - 0.86f) : (grip.z + neckOffsetZ - 0.16f);

        float[] enchRgb = enchanted ? arcaneEnchantColor(rgb, ageSec * 2.0f) : rgb;
        java.util.Random rng = new java.util.Random(shatterSeed ^ 0x5A17C9E1L);

        int count = 9;
        for (int i = 0; i < count; i++) {
            // Outward radial scatter + light downward gravity arc
            float vx = (rng.nextFloat() - 0.5f) * 1.45f;
            float vy = (rng.nextFloat() - 0.35f) * 1.35f;
            float vz = (rng.nextFloat() - 0.30f) * 1.25f;

            float sx = ox + vx * ageSec;
            float sy = oy + vy * ageSec - 0.85f * ageSec * ageSec;
            float sz = oz + vz * ageSec;

            // Tumble direction for the crystal shard prism
            float spinYaw = rng.nextFloat() * 6.28f + ageSec * (6.0f + rng.nextFloat() * 6.0f);
            float spinPitch = rng.nextFloat() * 6.28f + ageSec * (5.0f + rng.nextFloat() * 5.0f);
            float dx = (float) (Math.cos(spinYaw) * Math.cos(spinPitch));
            float dy = (float) Math.sin(spinPitch);
            float dz = (float) (Math.sin(spinYaw) * Math.cos(spinPitch));

            float halfLen = (0.065f + rng.nextFloat() * 0.055f) * fadeScale;
            float shardW = (0.048f + rng.nextFloat() * 0.032f) * fadeScale;
            float[] col = (enchanted && i < 2) ? enchRgb : rgb;

            // Dim smoothly as shard dissipates into pure Ki
            float[] dimCol = new float[]{
                    col[0] * fadeScale,
                    col[1] * fadeScale,
                    col[2] * fadeScale
            };

            Vector3f p0 = new Vector3f(sx - dx * halfLen, sy - dy * halfLen, sz - dz * halfLen);
            Vector3f p1 = new Vector3f(sx + dx * halfLen, sy + dy * halfLen, sz + dz * halfLen);
            drawContinuousCurveWithTipHalo(pose, vc, new Vector3f[]{p0, p1}, new float[]{shardW, 0.01f},
                    SOLID_U_START, ROD_U_END, ROD_U_HALO_END, dimCol, seed);
        }
    }

    private static void drawEnergyRing(Matrix4f pose, VertexConsumer vc, Vector3f center,
                                       float radius, float width, float phase, float[] rgb, float seed) {
        int segs = 10;
        Vector3f[] pts = new Vector3f[segs + 1];
        float[] widths = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float a = phase + (float) (i * 2.0 * Math.PI / segs);
            pts[i] = new Vector3f(
                    center.x + (float) Math.cos(a) * radius,
                    center.y + (float) Math.sin(a) * radius,
                    center.z
            );
            widths[i] = width;
        }
        drawContinuousCurve(pose, vc, pts, widths, SOLID_U_START, SOLID_U_END, V_HALF, rgb, seed);
    }

    private static void drawTiltedRing(Matrix4f pose, VertexConsumer vc, Vector3f center,
                                       float radius, float width, float phase, float tilt,
                                       float[] rgb, float seed) {
        int segs = 12;
        Vector3f[] pts = new Vector3f[segs + 1];
        float[] widths = new float[segs + 1];
        float cosT = (float) Math.cos(tilt);
        float sinT = (float) Math.sin(tilt);
        for (int i = 0; i <= segs; i++) {
            float a = phase + (float) (i * 2.0 * Math.PI / segs);
            float lx = (float) Math.cos(a) * radius;
            float ly = (float) Math.sin(a) * radius;
            pts[i] = new Vector3f(
                    center.x + lx,
                    center.y + ly * cosT,
                    center.z + ly * sinT
            );
            widths[i] = width;
        }
        drawContinuousCurve(pose, vc, pts, widths, SOLID_U_START, SOLID_U_END, V_HALF, rgb, seed);
    }

    // ==================== CRISP 3D PRIMITIVES ====================

    /**
     * Draws a continuous Ki energy curve plus an invisible trailing halo-padding segment beyond the tip
     * (uTipEnd -> uHaloEnd) and wider V_HALF_HALO margins (with proportionally scaled physical width so core
     * size stays identical). This guarantees ki_blade.fsh's outer exponential glow halo decays to < 0.0002
     * strictly INSIDE the quad — eliminating the visible polygon/lighting cutoff at exposed tips.
     */
    private static void drawContinuousCurveWithTipHalo(Matrix4f pose, VertexConsumer vc,
                                                       Vector3f[] pts, float[] halfWidths,
                                                       float uStart, float uTipEnd, float uHaloEnd,
                                                       float[] rgb, float seed) {
        int n = pts.length;
        if (n < 2) {
            return;
        }
        Vector3f tipDir = new Vector3f(pts[n - 1]).sub(pts[n - 2]);
        if (tipDir.lengthSquared() < 1e-6f) {
            tipDir.set(0, 0, -1);
        } else {
            tipDir.normalize();
        }

        Vector3f[] extPts = new Vector3f[n + 1];
        float[] extW = new float[n + 1];
        for (int i = 0; i < n; i++) {
            extPts[i] = pts[i];
            extW[i] = halfWidths[i] * V_HALO_SCALE;
        }
        extPts[n] = new Vector3f(pts[n - 1]).add(new Vector3f(tipDir).mul(0.14f));
        extW[n] = Math.max(halfWidths[n - 1], 0.10f) * V_HALO_SCALE;

        float[] arcLen = new float[n];
        arcLen[0] = 0.0f;
        for (int i = 1; i < n; i++) {
            arcLen[i] = arcLen[i - 1] + pts[i].distance(pts[i - 1]);
        }
        float totalLen = Math.max(arcLen[n - 1], 1e-5f);

        int m = n + 1;
        Vector3f[] side1 = new Vector3f[m];
        Vector3f[] side2 = new Vector3f[m];
        for (int i = 0; i < m; i++) {
            Vector3f tangent;
            if (i == 0) {
                tangent = new Vector3f(extPts[1]).sub(extPts[0]);
            } else if (i >= n - 1) {
                tangent = new Vector3f(tipDir);
            } else {
                tangent = new Vector3f(extPts[i + 1]).sub(extPts[i - 1]);
            }
            if (tangent.lengthSquared() < 1e-6f) {
                tangent.set(0, 0, -1);
            } else {
                tangent.normalize();
            }
            Vector3f ref = Math.abs(tangent.x) < 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
            Vector3f s1 = new Vector3f(tangent).cross(ref).normalize();
            Vector3f s2 = new Vector3f(tangent).cross(s1).normalize();
            side1[i] = s1.mul(extW[i]);
            side2[i] = s2.mul(extW[i]);
        }

        for (int i = 0; i < n; i++) {
            float u0 = (i < n - 1) ? (uStart + (uTipEnd - uStart) * (arcLen[i] / totalLen)) : uTipEnd;
            float u1 = (i < n - 1) ? (uStart + (uTipEnd - uStart) * (arcLen[i + 1] / totalLen)) : uHaloEnd;

            emitDoubleSidedQuad(pose, vc,
                    new Vector3f(extPts[i]).sub(side1[i]),
                    new Vector3f(extPts[i]).add(side1[i]),
                    new Vector3f(extPts[i + 1]).add(side1[i + 1]),
                    new Vector3f(extPts[i + 1]).sub(side1[i + 1]),
                    u0, u1, -V_HALF_HALO, V_HALF_HALO, rgb, seed);

            emitDoubleSidedQuad(pose, vc,
                    new Vector3f(extPts[i]).sub(side2[i]),
                    new Vector3f(extPts[i]).add(side2[i]),
                    new Vector3f(extPts[i + 1]).add(side2[i + 1]),
                    new Vector3f(extPts[i + 1]).sub(side2[i + 1]),
                    u0, u1, -V_HALF_HALO, V_HALF_HALO, rgb, seed);
        }
    }

    private static void drawContinuousCurve(Matrix4f pose, VertexConsumer vc,
                                            Vector3f[] pts, float[] halfWidths,
                                            float uStart, float uEnd, float vHalf,
                                            float[] rgb, float seed) {
        int n = pts.length;
        if (n < 2) {
            return;
        }

        float[] arcLen = new float[n];
        arcLen[0] = 0.0f;
        for (int i = 1; i < n; i++) {
            arcLen[i] = arcLen[i - 1] + pts[i].distance(pts[i - 1]);
        }
        float totalLen = Math.max(arcLen[n - 1], 1e-5f);

        Vector3f[] side1 = new Vector3f[n];
        Vector3f[] side2 = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            Vector3f tangent;
            if (i == 0) {
                tangent = new Vector3f(pts[1]).sub(pts[0]);
            } else if (i == n - 1) {
                tangent = new Vector3f(pts[n - 1]).sub(pts[n - 2]);
            } else {
                tangent = new Vector3f(pts[i + 1]).sub(pts[i - 1]);
            }
            if (tangent.lengthSquared() < 1e-6f) {
                tangent.set(0, 0, -1);
            } else {
                tangent.normalize();
            }
            Vector3f ref = Math.abs(tangent.x) < 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
            Vector3f s1 = new Vector3f(tangent).cross(ref).normalize();
            Vector3f s2 = new Vector3f(tangent).cross(s1).normalize();
            side1[i] = s1.mul(halfWidths[i]);
            side2[i] = s2.mul(halfWidths[i]);
        }

        for (int i = 0; i < n - 1; i++) {
            float segLen = arcLen[i + 1] - arcLen[i];
            int subs = segLen > 0.24f ? Math.min(8, Math.max(2, (int) Math.ceil(segLen / 0.16f))) : 1;
            float segU0 = uStart + (uEnd - uStart) * (arcLen[i] / totalLen);
            float segU1 = uStart + (uEnd - uStart) * (arcLen[i + 1] / totalLen);

            for (int k = 0; k < subs; k++) {
                float f0 = k / (float) subs;
                float f1 = (k + 1) / (float) subs;
                float u0 = segU0 + (segU1 - segU0) * f0;
                float u1 = segU0 + (segU1 - segU0) * f1;

                Vector3f pa = new Vector3f(pts[i]).lerp(pts[i + 1], f0);
                Vector3f pb = new Vector3f(pts[i]).lerp(pts[i + 1], f1);
                Vector3f s1a = new Vector3f(side1[i]).lerp(side1[i + 1], f0);
                Vector3f s1b = new Vector3f(side1[i]).lerp(side1[i + 1], f1);
                Vector3f s2a = new Vector3f(side2[i]).lerp(side2[i + 1], f0);
                Vector3f s2b = new Vector3f(side2[i]).lerp(side2[i + 1], f1);

                emitDoubleSidedQuad(pose, vc,
                        new Vector3f(pa).sub(s1a),
                        new Vector3f(pa).add(s1a),
                        new Vector3f(pb).add(s1b),
                        new Vector3f(pb).sub(s1b),
                        u0, u1, -vHalf, vHalf, rgb, seed);

                emitDoubleSidedQuad(pose, vc,
                        new Vector3f(pa).sub(s2a),
                        new Vector3f(pa).add(s2a),
                        new Vector3f(pb).add(s2b),
                        new Vector3f(pb).sub(s2b),
                        u0, u1, -vHalf, vHalf, rgb, seed);
            }
        }
    }

    private static void drawSolidBladePrism(Matrix4f pose, VertexConsumer vc,
                                            Vector3f[] edgeA, Vector3f[] edgeB,
                                            float halfThickness, float[] rgb, float seed) {
        int n = Math.min(edgeA.length, edgeB.length);
        if (n < 2) {
            return;
        }

        Vector3f e1 = new Vector3f(edgeB[0]).sub(edgeA[0]);
        Vector3f e2 = new Vector3f(edgeA[n - 1]).sub(edgeA[0]);
        Vector3f norm = new Vector3f(e1).cross(e2);
        if (norm.lengthSquared() < 1e-6f) {
            norm.set(1, 0, 0);
        } else {
            norm.normalize();
        }
        Vector3f off = new Vector3f(norm).mul(halfThickness);

        for (int i = 0; i < n - 1; i++) {
            float t0 = i / (float) (n - 1);
            float t1 = (i + 1) / (float) (n - 1);
            float u0 = SOLID_U_START + (SOLID_U_END - SOLID_U_START) * t0;
            float u1 = SOLID_U_START + (SOLID_U_END - SOLID_U_START) * t1;

            Vector3f a0p = new Vector3f(edgeA[i]).add(off);
            Vector3f b0p = new Vector3f(edgeB[i]).add(off);
            Vector3f b1p = new Vector3f(edgeB[i + 1]).add(off);
            Vector3f a1p = new Vector3f(edgeA[i + 1]).add(off);

            Vector3f a0m = new Vector3f(edgeA[i]).sub(off);
            Vector3f b0m = new Vector3f(edgeB[i]).sub(off);
            Vector3f b1m = new Vector3f(edgeB[i + 1]).sub(off);
            Vector3f a1m = new Vector3f(edgeA[i + 1]).sub(off);

            emitDoubleSidedQuad(pose, vc, a0p, b0p, b1p, a1p, u0, u1, -SHEET_V_HALF, SHEET_V_HALF, rgb, seed);
            emitDoubleSidedQuad(pose, vc, a0m, b0m, b1m, a1m, u0, u1, -SHEET_V_HALF, SHEET_V_HALF, rgb, seed);

            emitDoubleSidedQuad(pose, vc, a0m, a0p, a1p, a1m, u0, u1, -0.14f, 0.14f, rgb, seed);
            emitDoubleSidedQuad(pose, vc, b0m, b0p, b1p, b1m, u0, u1, -0.14f, 0.14f, rgb, seed);
        }

        Vector3f saP = new Vector3f(edgeA[0]).add(off);
        Vector3f sbP = new Vector3f(edgeB[0]).add(off);
        Vector3f sbM = new Vector3f(edgeB[0]).sub(off);
        Vector3f saM = new Vector3f(edgeA[0]).sub(off);
        emitDoubleSidedQuad(pose, vc, saM, saP, sbP, sbM, SOLID_U_START, SOLID_U_START + 0.15f, -0.14f, 0.14f, rgb, seed);

        Vector3f eaP = new Vector3f(edgeA[n - 1]).add(off);
        Vector3f ebP = new Vector3f(edgeB[n - 1]).add(off);
        Vector3f ebM = new Vector3f(edgeB[n - 1]).sub(off);
        Vector3f eaM = new Vector3f(edgeA[n - 1]).sub(off);
        emitDoubleSidedQuad(pose, vc, eaM, eaP, ebP, ebM, SOLID_U_END - 0.15f, SOLID_U_END, -0.14f, 0.14f, rgb, seed);
    }

    private static void emitDoubleSidedQuad(Matrix4f pose, VertexConsumer vc,
                                            Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
                                            float u0, float u1, float v0, float v1,
                                            float[] rgb, float seed) {
        vertex(vc, pose, p0, rgb, seed, u0, v0);
        vertex(vc, pose, p1, rgb, seed, u0, v1);
        vertex(vc, pose, p2, rgb, seed, u1, v1);
        vertex(vc, pose, p3, rgb, seed, u1, v0);

        vertex(vc, pose, p3, rgb, seed, u1, v0);
        vertex(vc, pose, p2, rgb, seed, u1, v1);
        vertex(vc, pose, p1, rgb, seed, u0, v1);
        vertex(vc, pose, p0, rgb, seed, u0, v0);
    }

    private static void vertex(VertexConsumer vc, Matrix4f pose, Vector3f p,
                               float[] rgb, float seed, float u, float v) {
        float px = p.x;
        float py = p.y;
        float pz = p.z;
        float cr = rgb[0];
        float cg = rgb[1];
        float cb = rgb[2];

        // 1) Lightsaber-style materialization frontier clipping (grows smoothly from grip outward!)
        if (activeMaterialize < 0.999f) {
            if (pz < activeGrowMinZ) {
                pz = activeGrowMinZ;
                px = activeGripX + (px - activeGripX) * 0.04f;
                py = activeGripY + (py - activeGripY) * 0.04f;
            } else {
                float edgeDist = pz - activeGrowMinZ;
                if (edgeDist < 0.14f) {
                    float f = edgeDist / 0.14f;
                    float pinch = 0.08f + 0.92f * (f * f * (3.0f - 2.0f * f));
                    px = activeGripX + (px - activeGripX) * pinch;
                    py = activeGripY + (py - activeGripY) * pinch;
                }
            }
            if (pz > activeGrowMaxZ) {
                pz = activeGrowMaxZ;
                px = activeGripX + (px - activeGripX) * 0.05f;
                py = activeGripY + (py - activeGripY) * 0.05f;
            }
        }

        // 2) Shattered tip shearing & smooth Ki re-growth (ONLY on the broken striking beak/edge!)
        if (activeTipIntegrity < 0.999f) {
            if (activeTool == KiToolType.SHOVEL) {
                float maxForward = 0.50f + 0.58f * activeTipIntegrity;
                float distF = activeGripZ - pz;
                if (distF > maxForward) {
                    pz = activeGripZ - maxForward;
                    px = activeGripX + (px - activeGripX) * 0.25f;
                    py = activeGripY + (py - activeGripY) * 0.25f;
                }
            } else {
                float distHead = (activeGripZ - pz) - 0.40f;
                float distDown = activeGripY - py;
                float maxDown = 0.06f + 0.72f * activeTipIntegrity;
                if (distHead > 0.0f && distDown > maxDown) {
                    py = activeGripY - maxDown;
                    px = activeGripX + (px - activeGripX) * 0.25f;
                    // Slight jagged fracture brightness along the sheared edge
                    cr = Math.min(1.0f, cr * 1.15f);
                    cg = Math.min(1.0f, cg * 1.15f);
                    cb = Math.min(1.0f, cb * 1.15f);
                }
            }
        }

        // 3) Ki Tip Strain (when striking a block above the player's Ki Manipulation harvest tier)
        // 1) Smooth synchronized sway along the shaft & enchanted spiral (function of pz ONLY -> zero clipping)
        // 2) Tip bend STRICTLY on the front striking beak/edge (-Y side for Pickaxe/Axe/Hoe, front tip for Shovel)
        //    so the rear prong (+Y) stays 100% crisp and untouched!
        if (activeStrain > 0.005f) {
            float t = activeStrainTime;
            float distShaft = (activeGripZ - pz) - 0.05f;
            if (distShaft > 0.0f) {
                float wShaft = Math.min(1.0f, distShaft / 0.85f);
                float shaftInf = wShaft * wShaft * activeStrain;
                px += shaftInf * (0.020f * (float) Math.sin(t * 20.0f + pz * 5.0f));
                py += shaftInf * (0.016f * (float) Math.cos(t * 18.0f + pz * 6.0f));
            }

            float tipWeight = 0.0f;
            if (activeTool == KiToolType.SHOVEL) {
                float distTip = (activeGripZ - pz) - 0.56f;
                if (distTip > 0.0f) {
                    tipWeight = Math.min(1.0f, distTip / 0.42f);
                }
            } else {
                // Only the striking beak/blade facing the block (-Y below handle axis), NOT the rear +Y prong!
                float distDown = (activeGripY - py) - 0.08f;
                float distHead = (activeGripZ - pz) - 0.42f;
                if (distDown > 0.0f && distHead > 0.0f) {
                    tipWeight = Math.min(1.0f, distDown / 0.52f);
                }
            }

            if (tipWeight > 0.0f) {
                float tipInf = tipWeight * tipWeight * activeStrain;
                // Striking beak curls cleanly upward/backward away from the hard surface
                px += tipInf * (0.050f * (float) Math.sin(t * 20.0f + pz * 6.0f));
                py += tipInf * (0.14f + 0.032f * (float) Math.sin(t * 24.0f + pz * 7.0f));
                pz += tipInf * (0.20f + 0.025f * (float) Math.sin(t * 19.0f + pz * 6.0f));

                float wave = 0.5f + 0.5f * (float) Math.sin(t * 24.0f + pz * 5.0f);
                float dim = 1.0f - tipInf * 0.36f * wave;
                cr *= dim;
                cg *= dim;
                cb *= dim;
            }
        }

        // 4) Gradual bottom-to-top transformation color sweep synced to DMZ's charge bar!
        //    Applies to the base Ki tool body AND (in Auto mode) to the enchanted wrap's contrasting color.
        float[] sweepTarget = activeIsEnchantWrap ? activeWrapTransformRgb : activeTransformRgb;
        if (activeTransformSweep > 0.005f && sweepTarget != null) {
            float alongZ = (activeSweepBottomZ - pz) / activeSweepSpan;
            float wingExtra = Math.abs(py - activeGripY) * 0.28f / activeSweepSpan;
            float posT = Math.max(0.0f, Math.min(1.0f, alongZ + wingExtra));

            float front = -0.16f + activeTransformSweep * 1.32f;
            float band = 0.22f;
            float raw = Math.max(0.0f, Math.min(1.0f, (posT - (front - band)) / (2.0f * band)));
            float smooth = raw * raw * (3.0f - 2.0f * raw);
            float blend = 1.0f - smooth;

            cr = cr + (sweepTarget[0] - cr) * blend;
            cg = cg + (sweepTarget[1] - cg) * blend;
            cb = cb + (sweepTarget[2] - cb) * blend;

            // Subtle white-hot energy surge right on the rising transformation wavefront
            float crestDist = Math.abs(posT - front) / band;
            if (crestDist < 0.7f) {
                float crest = (1.0f - crestDist / 0.7f) * 0.14f;
                cr = Math.min(1.0f, cr + crest);
                cg = Math.min(1.0f, cg + crest);
                cb = Math.min(1.0f, cb + crest);
            }
        }

        // 5) Ki Surge Overcharge visual intensification (subtle surging energy pulse along the tool)
        if (!activeIsEnchantWrap && activeSurge) {
            float surgeWave = 0.5f + 0.5f * (float) Math.sin(activeStrainTime * 14.0f + pz * 9.0f);
            float boost = 0.10f + 0.14f * surgeWave;
            cr = Math.min(1.0f, cr + boost);
            cg = Math.min(1.0f, cg + boost);
            cb = Math.min(1.0f, cb + boost);
        }

        vc.vertex(pose, px, py, pz)
                .color(cr, cg, cb, seed)
                .uv(u, v)
                .endVertex();
    }
}
