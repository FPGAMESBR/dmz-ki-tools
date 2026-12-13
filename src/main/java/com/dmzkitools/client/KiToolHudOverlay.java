package com.dmzkitools.client;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.KiToolType;
import com.dmzkitools.config.KiToolsClientConfig;
import com.dmzkitools.data.KiToolInfusionData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Multi-style HUD overlay displaying the active enchanted Ki Tool, remaining timer (or ∞),
 * progress bar, and active enchantments.
 *
 * Styles (selectable in config/dmzkitools-client.toml or DMZ V-Menu -> Config -> Visuals):
 *  0 = DMZ Radar (V-Menu emerald grid, metallic silver bevel, gold header, green divider & bar)
 *  1 = DMZ Compact (sleek emerald/gold V-Menu palette, compact without grid)
 *  2 = Scouter Minimal (translucent tint with neon corner brackets only)
 *  3 = Classic Ki Badge (dark navy badge with cyan left accent bar)
 */
@Mod.EventBusSubscriber(modid = DmzKiToolsMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KiToolHudOverlay {
    private static int lastKnownSeconds = -1;
    private static KiToolType lastTool = null;

    private KiToolHudOverlay() {}

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("ki_tool_timer", (gui, graphics, partialTick, screenWidth, screenHeight) -> {
            if (!KiToolsClientConfig.SHOW_HUD.get()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.player;
            if (player == null || mc.options.hideGui) {
                return;
            }
            KiToolType active = KiToolType.getActiveTool(player);
            if (active == null) {
                lastTool = null;
                lastKnownSeconds = -1;
                return;
            }

            boolean infinite = KiToolInfusionData.isInfinite(player, active);
            int ticks = KiToolInfusionData.getRemainingTicks(player, active);
            if (!infinite && ticks <= 0) {
                return;
            }
            if (infinite && !KiToolsClientConfig.SHOW_HUD_WHEN_INFINITE.get()) {
                return;
            }

            Map<Enchantment, Integer> enchants = KiToolInfusionData.getEnchantments(player, active);
            if (enchants.isEmpty()) {
                return;
            }

            int totalSec = infinite ? Integer.MAX_VALUE : (ticks / 20);
            int maxTicks = KiToolInfusionData.getMaxTicks(player, active);
            float progress = infinite ? 1.0f : Math.max(0.0f, Math.min(1.0f, ticks / (float) Math.max(1, maxTicks)));

            // 1-minute low-time subtle warning chime (fires once when crossing 61 -> 60s)
            if (!infinite) {
                if (lastTool == active && lastKnownSeconds > 60 && totalSec <= 60
                        && KiToolsClientConfig.LOW_TIME_WARNING_SOUND.get()) {
                    player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.45f, 0.75f);
                }
                lastTool = active;
                lastKnownSeconds = totalSec;
            }

            String timeStr;
            if (infinite) {
                timeStr = "\u221E";
            } else {
                int hrs = totalSec / 3600;
                int min = (totalSec % 3600) / 60;
                int sec = totalSec % 60;
                timeStr = hrs > 0
                        ? String.format("%d:%02d:%02d", hrs, min, sec)
                        : String.format("%02d:%02d", min, sec);
            }

            Component toolLabel = Component.translatable("skill.dragonminez.kiweapon." + active.getId());
            String titleStr = toolLabel.getString();

            List<String> enchLines = new ArrayList<>(enchants.size());
            for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
                enchLines.add(entry.getKey().getFullname(entry.getValue()).getString());
            }

            int style = KiToolsClientConfig.HUD_STYLE.get();
            int corner = KiToolsClientConfig.HUD_CORNER.get();
            float scale = KiToolsClientConfig.HUD_SCALE.get().floatValue();
            int offsetX = KiToolsClientConfig.HUD_OFFSET_X.get();
            int offsetY = KiToolsClientConfig.HUD_OFFSET_Y.get();

            boolean lowTime = !infinite && totalSec <= 60;
            boolean pulse = lowTime && ((System.currentTimeMillis() / 350L) % 2L == 0L);

            Font font = mc.font;
            int boxW = computeBoxWidth(font, style, titleStr, timeStr, enchLines);
            int boxH = computeBoxHeight(font, style, enchLines.size(), !infinite);

            int scaledW = Math.round(boxW * scale);
            int scaledH = Math.round(boxH * scale);
            int margin = 8;

            int anchorX;
            int anchorY;
            switch (corner) {
                case 1 -> { // Bottom Left
                    anchorX = margin + offsetX;
                    anchorY = screenHeight - scaledH - margin + offsetY;
                }
                case 2 -> { // Top Right
                    anchorX = screenWidth - scaledW - margin + offsetX;
                    anchorY = margin + offsetY;
                }
                case 3 -> { // Top Left
                    anchorX = margin + offsetX;
                    anchorY = margin + offsetY;
                }
                default -> { // 0 = Bottom Right
                    anchorX = screenWidth - scaledW - margin + offsetX;
                    anchorY = screenHeight - scaledH - margin + offsetY;
                }
            }

            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(anchorX, anchorY, 0);
            pose.scale(scale, scale, 1.0f);

            switch (style) {
                case 1 -> renderDmzCompact(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, progress, !infinite, lowTime, pulse);
                case 2 -> renderScouterMinimal(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, progress, !infinite, lowTime, pulse);
                case 3 -> renderClassicBadge(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, lowTime, pulse);
                case 4 -> renderCapsuleCorp(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, progress, !infinite, lowTime, pulse);
                case 5 -> renderKiAura(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, progress, !infinite, lowTime, pulse);
                default -> renderDmzRadar(graphics, font, boxW, boxH, titleStr, timeStr, enchLines, progress, !infinite, lowTime, pulse);
            }

            pose.popPose();
        });
    }

    private static int computeBoxWidth(Font font, int style, String titleStr, String timeStr, List<String> enchLines) {
        int headerW = font.width(titleStr) + 12 + font.width(timeStr);
        if (style == 3) {
            headerW = font.width("\u2726 " + titleStr + "  " + timeStr);
        }
        int maxW = headerW;
        int bulletExtra = (style == 0 || style == 1) ? font.width("- ") : 0;
        for (String line : enchLines) {
            maxW = Math.max(maxW, font.width(line) + bulletExtra);
        }
        int pad = switch (style) {
            case 0, 4, 5 -> 18;
            case 1 -> 12;
            case 2 -> 16;
            default -> 14;
        };
        return Math.max(96, maxW + pad);
    }

    private static int computeBoxHeight(Font font, int style, int enchCount, boolean hasBar) {
        int lh = font.lineHeight;
        return switch (style) {
            case 0, 4, 5 -> 8 + lh + 4 + (hasBar ? 5 : 2) + enchCount * (lh + 2) + 5;
            case 1 -> 5 + lh + 3 + (hasBar ? 4 : 1) + enchCount * (lh + 1) + 4;
            case 2 -> 6 + lh + 3 + (hasBar ? 4 : 1) + enchCount * (lh + 2) + 5;
            default -> 8 + (1 + enchCount) * lh + enchCount * 2;
        };
    }

    /**
     * Style 0: DMZ Radar — inspired directly by the DragonMineZ V-Menu panel:
     * metallic silver bevel frame, deep emerald translucent grid, gold title, green divider & progress bar.
     */
    private static void renderDmzRadar(GuiGraphics g, Font font, int w, int h,
                                       String title, String timeStr, List<String> enchLines,
                                       float progress, boolean showBar, boolean lowTime, boolean pulse) {
        // Outer dark outline
        g.fill(0, 0, w, h, 0xFF0A140A);
        // Metallic silver-white bevel frame (matches V-Menu outer chrome)
        g.fill(1, 1, w - 1, 2, 0xFFD4DEE6);
        g.fill(1, 1, 2, h - 1, 0xFFD4DEE6);
        g.fill(1, h - 2, w - 1, h - 1, 0xFF7B8E9C);
        g.fill(w - 2, 1, w - 1, h - 1, 0xFF7B8E9C);

        // Inner dark emerald border
        g.fill(2, 2, w - 2, h - 2, 0xFF0A330E);
        // Deep emerald translucent background
        g.fill(3, 3, w - 3, h - 3, 0xD4062609);

        // Subtle 8x8 Dragon Radar grid inside the green panel
        int gridColor = 0x36188A20;
        for (int gx = 10; gx < w - 3; gx += 8) {
            g.fill(gx, 3, gx + 1, h - 3, gridColor);
        }
        for (int gy = 10; gy < h - 3; gy += 8) {
            g.fill(3, gy, w - 3, gy + 1, gridColor);
        }

        // Inner highlight frame
        int innerLine = 0xFF1E7E24;
        g.fill(4, 4, w - 4, 5, innerLine);
        g.fill(4, h - 5, w - 4, h - 4, innerLine);
        g.fill(4, 4, 5, h - 4, innerLine);
        g.fill(w - 5, 4, w - 4, h - 4, innerLine);

        // Header: Gold tool name on left, green/red timer on right
        int drawY = 7;
        g.drawString(font, title, 8, drawY, 0xFFFFCC00, true);
        int timeColor = lowTime ? (pulse ? 0xFFFF4444 : 0xFFFF9933) : 0xFF3BFF52;
        int timeW = font.width(timeStr);
        g.drawString(font, timeStr, w - 8 - timeW, drawY, timeColor, true);

        drawY += font.lineHeight + 2;
        // Divider line
        g.fill(6, drawY, w - 6, drawY + 1, innerLine);
        drawY += 3;

        // Remaining time progress bar
        if (showBar) {
            int barX = 7;
            int barW = w - 14;
            g.fill(barX, drawY, barX + barW, drawY + 2, 0xAA041806);
            int fillW = Math.max(1, Math.round(barW * progress));
            int barColor = lowTime ? 0xFFFF4D4D : 0xFF33E8FF;
            g.fill(barX, drawY, barX + fillW, drawY + 2, barColor);
            drawY += 5;
        } else {
            drawY += 1;
        }

        // Enchantment lines with gold "- " prefix (matching V-Menu requirements list)
        int dashW = font.width("- ");
        for (String line : enchLines) {
            g.drawString(font, "- ", 8, drawY, 0xFFFFCC00, true);
            g.drawString(font, line, 8 + dashW, drawY, 0xFFE8F7EA, true);
            drawY += font.lineHeight + 2;
        }
    }

    /**
     * Style 1: DMZ Compact — sleek green/gold V-Menu theme without grid, minimal footprint.
     */
    private static void renderDmzCompact(GuiGraphics g, Font font, int w, int h,
                                         String title, String timeStr, List<String> enchLines,
                                         float progress, boolean showBar, boolean lowTime, boolean pulse) {
        g.fill(0, 0, w, h, 0xCC062409);
        // Thin metallic-green border
        int border = 0xFF2FA838;
        g.fill(0, 0, w, 1, 0xFFB8CCD8);
        g.fill(0, h - 1, w, h, border);
        g.fill(0, 0, 1, h, border);
        g.fill(w - 1, 0, w, h, border);

        int drawY = 4;
        g.drawString(font, title, 5, drawY, 0xFFFFCC00, true);
        int timeColor = lowTime ? (pulse ? 0xFFFF4444 : 0xFFFFAA33) : 0xFF4BFF62;
        g.drawString(font, timeStr, w - 5 - font.width(timeStr), drawY, timeColor, true);

        drawY += font.lineHeight + 2;
        if (showBar) {
            int barW = w - 10;
            g.fill(5, drawY, 5 + barW, drawY + 1, 0x99041806);
            int fillW = Math.max(1, Math.round(barW * progress));
            g.fill(5, drawY, 5 + fillW, drawY + 1, lowTime ? 0xFFFF4D4D : 0xFF33E8FF);
            drawY += 4;
        } else {
            g.fill(5, drawY, w - 5, drawY + 1, 0x882FA838);
            drawY += 2;
        }

        int dashW = font.width("- ");
        for (String line : enchLines) {
            g.drawString(font, "- ", 5, drawY, 0xFFFFCC00, true);
            g.drawString(font, line, 5 + dashW, drawY, 0xFFE4F4E6, true);
            drawY += font.lineHeight + 1;
        }
    }

    /**
     * Style 2: Scouter — Saiyan crimson/orange translucent visor with neon corner brackets & target bar.
     */
    private static void renderScouterMinimal(GuiGraphics g, Font font, int w, int h,
                                             String title, String timeStr, List<String> enchLines,
                                             float progress, boolean showBar, boolean lowTime, boolean pulse) {
        g.fill(1, 1, w - 1, h - 1, 0x7A240406);
        int accent = lowTime ? (pulse ? 0xFFFF2222 : 0xFFFFAA00) : 0xFFFF4D2E;
        int len = 7;
        // Top-left bracket
        g.fill(0, 0, len, 1, accent);
        g.fill(0, 0, 1, len, accent);
        // Top-right bracket
        g.fill(w - len, 0, w, 1, accent);
        g.fill(w - 1, 0, w, len, accent);
        // Bottom-left bracket
        g.fill(0, h - 1, len, h, accent);
        g.fill(0, h - len, 1, h, accent);
        // Bottom-right bracket
        g.fill(w - len, h - 1, w, h, accent);
        g.fill(w - 1, h - len, w, h, accent);

        int drawY = 5;
        g.drawString(font, title, 7, drawY, 0xFFFFB84D, true);
        g.drawString(font, timeStr, w - 7 - font.width(timeStr), drawY, accent, true);
        drawY += font.lineHeight + 2;

        if (showBar) {
            int barW = w - 14;
            g.fill(7, drawY, 7 + barW, drawY + 1, 0x8838080A);
            g.fill(7, drawY, 7 + Math.max(1, Math.round(barW * progress)), drawY + 1, accent);
            drawY += 4;
        } else {
            drawY += 1;
        }

        for (String line : enchLines) {
            g.drawString(font, line, 7, drawY, 0xFFFFE2D6, true);
            drawY += font.lineHeight + 2;
        }
    }

    /**
     * Style 3: Classic Ki Badge — original v1.0.1 dark navy panel with cyan left accent bar.
     */
    private static void renderClassicBadge(GuiGraphics g, Font font, int w, int h,
                                           String title, String timeStr, List<String> enchLines,
                                           boolean lowTime, boolean pulse) {
        g.fill(0, 0, w, h, 0xA80A121C);
        g.fill(0, 0, 2, h, lowTime ? 0xFFFF5555 : 0xFF4BE8FF);

        String header = "\u2726 " + title + "  " + timeStr;
        int headerColor = lowTime ? (pulse ? 0xFFFF5555 : 0xFFFFAA55) : 0xFF7CF4FF;
        int drawY = 4;
        g.drawString(font, header, 8, drawY, headerColor, true);
        drawY += font.lineHeight + 2;

        for (String line : enchLines) {
            g.drawString(font, line, 8, drawY, 0xFFD8ECFF, true);
            drawY += font.lineHeight + 2;
        }
    }

    /**
     * Style 4: Capsule Corp — sleek high-tech light-metallic card with Capsule blue header stripe.
     */
    private static void renderCapsuleCorp(GuiGraphics g, Font font, int w, int h,
                                          String title, String timeStr, List<String> enchLines,
                                          float progress, boolean showBar, boolean lowTime, boolean pulse) {
        g.fill(0, 0, w, h, 0xFF1A2533);
        g.fill(1, 1, w - 1, h - 1, 0xE6E9F0F6);
        int headerH = font.lineHeight + 7;
        g.fill(1, 1, w - 1, 1 + headerH, 0xFF1B5DA8);
        g.fill(1, 1 + headerH, w - 1, 2 + headerH, 0xFF39A8FF);

        int drawY = 5;
        g.drawString(font, title, 7, drawY, 0xFFFFFFFF, true);
        int timeColor = lowTime ? (pulse ? 0xFFFF5555 : 0xFFFFD055) : 0xFF8CF5FF;
        g.drawString(font, timeStr, w - 7 - font.width(timeStr), drawY, timeColor, true);

        drawY = 4 + headerH;
        if (showBar) {
            int barW = w - 14;
            g.fill(7, drawY, 7 + barW, drawY + 2, 0xFFBDD0E2);
            int barCol = lowTime ? 0xFFE03838 : 0xFF1B7AE0;
            g.fill(7, drawY, 7 + Math.max(1, Math.round(barW * progress)), drawY + 2, barCol);
            drawY += 5;
        } else {
            drawY += 2;
        }

        for (String line : enchLines) {
            g.drawString(font, "\u2022 " + line, 7, drawY, 0xFF1A2838, false);
            drawY += font.lineHeight + 2;
        }
    }

    /**
     * Style 5: Ki Aura — deep obsidian translucent panel with luminous violet-amethyst arcane double border.
     */
    private static void renderKiAura(GuiGraphics g, Font font, int w, int h,
                                     String title, String timeStr, List<String> enchLines,
                                     float progress, boolean showBar, boolean lowTime, boolean pulse) {
        g.fill(0, 0, w, h, 0xCC11061D);
        int outerGlow = lowTime ? (pulse ? 0xFFFF4466 : 0xFFFF8833) : 0xFFC05CFF;
        int innerGlow = 0x8858E4FF;
        // Outer amethyst border
        g.fill(0, 0, w, 1, outerGlow);
        g.fill(0, h - 1, w, h, outerGlow);
        g.fill(0, 0, 1, h, outerGlow);
        g.fill(w - 1, 0, w, h, outerGlow);
        // Inner cyan aura trim
        g.fill(2, 2, w - 2, 3, innerGlow);
        g.fill(2, h - 3, w - 2, h - 2, innerGlow);
        g.fill(2, 2, 3, h - 2, innerGlow);
        g.fill(w - 3, 2, w - 2, h - 2, innerGlow);

        int drawY = 6;
        g.drawString(font, "\u2726 " + title, 7, drawY, 0xFFE4AEFF, true);
        int timeColor = lowTime ? (pulse ? 0xFFFF4466 : 0xFFFFAA44) : 0xFF66F4FF;
        g.drawString(font, timeStr, w - 7 - font.width(timeStr), drawY, timeColor, true);

        drawY += font.lineHeight + 3;
        if (showBar) {
            int barW = w - 14;
            g.fill(7, drawY, 7 + barW, drawY + 2, 0x88240E38);
            int fillW = Math.max(1, Math.round(barW * progress));
            g.fill(7, drawY, 7 + fillW, drawY + 2, lowTime ? 0xFFFF4466 : 0xFFC05CFF);
            drawY += 5;
        } else {
            drawY += 2;
        }

        for (String line : enchLines) {
            g.drawString(font, line, 7, drawY, 0xFFF0E4FF, true);
            drawY += font.lineHeight + 2;
        }
    }
}
