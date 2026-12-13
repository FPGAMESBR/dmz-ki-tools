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
    private static final float SOLID_U_START = 60.35f;
    private static final float SOLID_U_END = 61.50f;
    private static final float TINE_U_START = 68.0f;
    private static final float TINE_U_END = 68.7344f;
    private static final float V_HALF = 0.34f;
    private static final float SHEET_V_HALF = 0.24f;

    // Per-draw-call Ki tip strain state (when striking a block above current Ki Manipulation harvest tier)
    private static float activeStrain = 0.0f;
    private static float activeGripY = 0.0f;
    private static float activeGripZ = 0.0f;
    private static float activeStrainTime = 0.0f;
    private static KiToolType activeTool = KiToolType.PICKAXE;

    private KiToolMeshRenderer() {}

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed) {
        renderTool(pose, vc, tool, visualTier, enchanted, grip, rgb, seed, 0.0f);
    }

    private static int activeTipStyle = 0;

    private static void refreshTipUv() {
        activeTipStyle = KiToolsClientConfig.TIP_STYLE.get();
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
            // Spearhead: subtle compact flare near the tip, then crisp diamond point with soft aura fade
            float[] spearW = normalWidths.clone();
            int n = spearW.length;
            if (n >= 3) {
                spearW[n - 2] = Math.min(0.18f, spearW[n - 2] * 1.12f);
                spearW[n - 1] = 0.022f;
            } else if (n == 2) {
                spearW[1] = 0.022f;
            }
            drawContinuousCurve(pose, vc, pts, spearW, SOLID_U_START, ROD_U_END, V_HALF, rgb, seed);
        } else if (activeTipStyle == 2) {
            // Needle: sleek continuous razor taper from base to fine point with soft aura fade
            float[] needleW = new float[normalWidths.length];
            int n = needleW.length;
            float baseW = normalWidths[0] * 0.85f;
            for (int i = 0; i < n; i++) {
                float t = n > 1 ? (i / (float) (n - 1)) : 1.0f;
                needleW[i] = baseW * (1.0f - t) + 0.022f * t;
            }
            drawContinuousCurve(pose, vc, pts, needleW, SOLID_U_START, ROD_U_END, V_HALF, rgb, seed);
        } else {
            // Normal (Default): clean classic Ki pickaxe bar fading smoothly into ROD_U_END (no hard aura cutoff!)
            drawContinuousCurve(pose, vc, pts, normalWidths, SOLID_U_START, ROD_U_END, V_HALF, rgb, seed);
        }
    }

    public static void renderTool(Matrix4f pose, VertexConsumer vc, KiToolType tool,
                                  int visualTier, boolean enchanted,
                                  Vector3f grip, float[] rgb, float seed, float strain) {
        refreshTipUv();
        activeStrain = Math.max(0.0f, Math.min(1.0f, strain));
        activeGripY = grip.y;
        activeGripZ = grip.z;
        activeTool = tool;
        activeStrainTime = (float) ((System.currentTimeMillis() & 0xFFFFFFFL) * 0.001);
        try {
            int tier = Math.max(1, Math.min(4, visualTier));
            switch (tool) {
                case PICKAXE -> renderPickaxe(pose, vc, tier, grip, rgb, seed);
                case AXE -> renderAxe(pose, vc, tier, grip, rgb, seed);
                case SHOVEL -> renderShovel(pose, vc, tier, grip, rgb, seed);
                case HOE -> renderHoe(pose, vc, tier, grip, rgb, seed);
            }
            float buttZ = getButtOffsetZ(tool, tier);
            // Solid tapered Ki pommel tip on ALL 4 tiers so the handle never ends flat and enchanted crystals sit flush
            drawPommelTip(pose, vc, grip, buttZ, tier, rgb, seed);
            if (enchanted) {
                float neckZ = getNeckStopOffsetZ(tool, tier);
                drawEnchantedWrap(pose, vc, grip, buttZ, neckZ, tier, rgb, seed);
            }
        } finally {
            activeStrain = 0.0f;
        }
    }

    private static void drawPommelTip(Matrix4f pose, VertexConsumer vc, Vector3f grip,
                                      float buttOffsetZ, int tier, float[] rgb, float seed) {
        float tipLen = 0.13f + tier * 0.02f;
        float baseW = 0.16f + tier * 0.015f;
        Vector3f base = new Vector3f(grip.x, grip.y, grip.z + buttOffsetZ - 0.02f);
        Vector3f tip = new Vector3f(grip.x, grip.y, grip.z + buttOffsetZ + tipLen);
        drawContinuousCurve(pose, vc, new Vector3f[]{base, tip}, new float[]{baseW, 0.055f},
                TINE_U_START, TINE_U_END, V_HALF, rgb, seed);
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

        drawContinuousCurve(pose, vc,
                new Vector3f[]{head, new Vector3f(head.x, head.y, head.z - 0.28f)},
                new float[]{0.24f, 0.12f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);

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
            drawContinuousCurve(pose, vc,
                    new Vector3f[]{neck, new Vector3f(neck.x, neck.y, neck.z - 0.44f)},
                    new float[]{0.18f, 0.10f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);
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

        drawContinuousCurve(pose, vc,
                new Vector3f[]{neck, new Vector3f(neck.x, neck.y + 0.30f, neck.z + 0.06f)},
                new float[]{0.18f, 0.11f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);
        drawContinuousCurve(pose, vc,
                new Vector3f[]{neck, new Vector3f(neck.x, neck.y - 0.30f, neck.z + 0.06f)},
                new float[]{0.18f, 0.11f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);

        drawEnergyRing(pose, vc, new Vector3f(neck.x, neck.y, neck.z + 0.10f), 0.13f, 0.08f, 0.0f, rgb, seed);
    }

    // ==================== HOE ====================

    private static void renderHoe(Matrix4f pose, VertexConsumer vc, int tier,
                                  Vector3f grip, float[] rgb, float seed) {
        if (tier <= 1) {
            // Tier 1 (Lv 1-2): Raw minimalist L-shaped tine hoe
            Vector3f butt = new Vector3f(grip.x, grip.y, grip.z + 0.32f);
            Vector3f head = new Vector3f(grip.x, grip.y, grip.z - 0.84f);
            drawContinuousCurve(pose, vc, new Vector3f[]{butt, head}, new float[]{0.18f, 0.18f},
                    ROD_U_START, ROD_U_END, V_HALF, rgb, seed);

            drawPickBeak(pose, vc,
                    new Vector3f[]{head, new Vector3f(head.x, head.y - 0.24f, head.z), new Vector3f(head.x, head.y - 0.38f, head.z)},
                    new float[]{0.19f, 0.16f, 0.12f}, rgb, seed);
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
            drawContinuousCurve(pose, vc,
                    new Vector3f[]{head, new Vector3f(head.x, head.y + 0.16f, head.z + 0.03f)},
                    new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);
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

        drawContinuousCurve(pose, vc,
                new Vector3f[]{new Vector3f(head.x - 0.08f, head.y, head.z), new Vector3f(head.x - 0.12f, head.y + 0.24f, head.z + 0.05f)},
                new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);
        drawContinuousCurve(pose, vc,
                new Vector3f[]{new Vector3f(head.x + 0.08f, head.y, head.z), new Vector3f(head.x + 0.12f, head.y + 0.24f, head.z + 0.05f)},
                new float[]{0.16f, 0.10f}, TINE_U_START, TINE_U_END, V_HALF, rgb, seed);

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
                boolean baseIsPurple = baseRgb[0] > 0.52f && baseRgb[2] > 0.62f && baseRgb[1] < 0.45f;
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

        float zButt = grip.z + buttOffsetZ;
        float zNeck = grip.z + neckStopOffsetZ;

        // 1) Faceted arcane pommel crystal seated flush over the Ki pommel tip (never floating in mid-air)
        float tipLen = 0.13f + tier * 0.02f;
        float crystalW = 0.11f + tier * 0.012f;
        Vector3f[] pommelPts = {
                new Vector3f(grip.x, grip.y, zButt - 0.04f),
                new Vector3f(grip.x, grip.y, zButt + tipLen * 0.42f),
                new Vector3f(grip.x, grip.y, zButt + tipLen * 1.05f)
        };
        float[] pommelWidths = {crystalW * 0.72f, crystalW, 0.032f};
        drawContinuousCurve(pose, vc, pommelPts, pommelWidths, TINE_U_START, TINE_U_END, V_HALF, enchRgb, seed);

        // 2) Twin smooth helical arcane ribbons tightly locked onto the bare Ki handle.
        // Under Ki Strain (hitting a block above current tier), the spiral stays firmly anchored
        // to the handle and visibly fades/washes out ("desbotada") in sync with the straining tip.
        float[] wrapRgb = enchRgb;
        if (activeStrain > 0.005f) {
            float lum = enchRgb[0] * 0.299f + enchRgb[1] * 0.587f + enchRgb[2] * 0.114f;
            float fade = activeStrain * 0.72f;
            float dim = 1.0f - activeStrain * 0.58f;
            wrapRgb = new float[]{
                    (enchRgb[0] * (1.0f - fade) + lum * fade) * dim,
                    (enchRgb[1] * (1.0f - fade) + lum * fade) * dim,
                    (enchRgb[2] * (1.0f - fade) + lum * fade) * dim
            };
        }

        int segs = 22;
        float turns = tier <= 2 ? 1.5f : 2.0f;
        float helixR = 0.054f + tier * 0.004f;
        float ribbonW = (0.040f + tier * 0.004f) * (1.0f - activeStrain * 0.28f);
        float zStart = zButt - 0.03f;
        float zEnd = zNeck;
        float flowPhase = (float) ((seconds * 2.8) % (Math.PI * 2.0));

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

        // 3) Sleek static arcane neck collar firmly anchored beneath the blade/head (fades with the spiral)
        float collarR = 0.072f + tier * 0.007f;
        drawEnergyRing(pose, vc, new Vector3f(grip.x, grip.y, zEnd), collarR, 0.048f * (1.0f - activeStrain * 0.25f), 0.0f, wrapRgb, seed);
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
            float u0 = uStart + (uEnd - uStart) * (arcLen[i] / totalLen);
            float u1 = uStart + (uEnd - uStart) * (arcLen[i + 1] / totalLen);

            emitDoubleSidedQuad(pose, vc,
                    new Vector3f(pts[i]).sub(side1[i]),
                    new Vector3f(pts[i]).add(side1[i]),
                    new Vector3f(pts[i + 1]).add(side1[i + 1]),
                    new Vector3f(pts[i + 1]).sub(side1[i + 1]),
                    u0, u1, -vHalf, vHalf, rgb, seed);

            emitDoubleSidedQuad(pose, vc,
                    new Vector3f(pts[i]).sub(side2[i]),
                    new Vector3f(pts[i]).add(side2[i]),
                    new Vector3f(pts[i + 1]).add(side2[i + 1]),
                    new Vector3f(pts[i + 1]).sub(side2[i + 1]),
                    u0, u1, -vHalf, vHalf, rgb, seed);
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

        // When striking a block above the player's Ki Manipulation harvest tier:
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

        vc.vertex(pose, px, py, pz)
                .color(cr, cg, cb, seed)
                .uv(u, v)
                .endVertex();
    }
}
