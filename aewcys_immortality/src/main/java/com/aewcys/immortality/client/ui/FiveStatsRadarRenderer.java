package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ClientCultivationCache;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Renders the compact Five-Stat Allocation pentagon radar chart embedded inside the Inner-Vision tab.
 * Polygon color automatically mirrors the player's Spirit Root element(s), smoothly blending RGB
 * proportionally for multi-element roots:
 *   Metal (金) = Gold, Wood (木) = Green, Water (水) = Blue, Fire (火) = Crimson-Red, Earth (土) = Brown.
 */
public final class FiveStatsRadarRenderer {
    public static final String[] STAT_NAMES = {"体魄", "锋芒", "神识", "气海", "道心"};
    private static final int TEX_SIZE = 180;

    // Exact element RGB palette matching BodyElement index (0=金, 1=木, 2=水, 3=火, 4=土)
    private static final int[][] ELEMENT_RGB = {
            {0xCF, 0xA0, 0x2E}, // 金 Metal -> Gold
            {0x2B, 0x96, 0x57}, // 木 Wood  -> Green
            {0x2D, 0x82, 0xC9}, // 水 Water -> Blue
            {0xD6, 0x43, 0x2C}, // 火 Fire  -> Fire Red
            {0x9A, 0x6A, 0x3E}  // 土 Earth -> Brown
    };

    private static DynamicTexture radarTexture;
    private static ResourceLocation radarTextureId;
    private static int[] cachedStats = null;
    private static int cachedScaleMax = -1;
    private static int cachedHoverIdx = -2;
    private static int cachedElementRgb = -1;

    private FiveStatsRadarRenderer() {
    }

    public static int resolveScaleMax(PlayerCultivationData.StatsState st) {
        int maxRaw = 0;
        for (int i = 0; i < 5; i++) {
            maxRaw = Math.max(maxRaw, st.getStat(i));
        }
        if (maxRaw <= 15) return 15;
        if (maxRaw <= 30) return 30;
        if (maxRaw <= 50) return 50;
        if (maxRaw <= 80) return 80;
        return ((maxRaw + 19) / 20) * 20;
    }

    /**
     * Weighted RGB blend from the player's 1000-point Spirit Root distribution.
     * Single dominant root yields its pure element hue; multi-roots mix proportionally.
     */
    public static int resolveElementRgb(PlayerCultivationData data) {
        if (data == null || !data.rootTested()) {
            return (0x26 << 16) | (0x99 << 8) | 0x7A;
        }
        int[] roots = BodyElement.toArray(data.spiritRoots());
        double rSum = 0.0;
        double gSum = 0.0;
        double bSum = 0.0;
        double total = 0.0;
        for (int i = 0; i < 5; i++) {
            double w = Math.max(0, roots[i]);
            if (w <= 0.0) {
                continue;
            }
            rSum += ELEMENT_RGB[i][0] * w;
            gSum += ELEMENT_RGB[i][1] * w;
            bSum += ELEMENT_RGB[i][2] * w;
            total += w;
        }
        if (total <= 0.0) {
            return (0x26 << 16) | (0x99 << 8) | 0x7A;
        }
        int r = Mth.clamp((int) Math.round(rSum / total), 0, 255);
        int g = Mth.clamp((int) Math.round(gSum / total), 0, 255);
        int b = Mth.clamp((int) Math.round(bSum / total), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    public static float[] vertexDir(int i) {
        double angle = -Math.PI / 2.0 + i * (Math.PI * 2.0 / 5.0);
        return new float[]{(float) Math.cos(angle), (float) Math.sin(angle)};
    }

    public static int computeCompactRadius(int areaW, int areaH) {
        return Mth.clamp(Math.min((areaW - 108) / 2, (areaH - 40) / 2), 24, 46);
    }

    public static int computeCompactCenterY(int areaY, int areaH) {
        return areaY + 12 + (areaH - 12) / 2 + 2;
    }

    /**
     * Returns [labelCenterX, labelY, btnX, btnY] for vertex i inside the embedded compact area.
     */
    public static int[] computeCompactVertexLayout(int areaX, int areaY, int areaW, int areaH,
                                                   Font font, int statIdx, int statVal) {
        int centerX = areaX + areaW / 2;
        int centerY = computeCompactCenterY(areaY, areaH);
        int radius = computeCompactRadius(areaW, areaH);
        float[] dir = vertexDir(statIdx);
        String label = STAT_NAMES[statIdx] + statVal;
        int lw = font.width(label);
        int btnSize = 11;

        int anchorX;
        int anchorY;
        if (statIdx == 0) {
            anchorX = centerX;
            anchorY = centerY - radius - 11;
            int totalW = lw + 2 + btnSize;
            int lx = Mth.clamp(anchorX - totalW / 2, areaX + 2, areaX + areaW - totalW - 2);
            return new int[]{lx, anchorY, lx + lw + 2, anchorY - 1};
        } else if (statIdx == 1 || statIdx == 2) {
            int offset = radius + (statIdx == 1 ? 10 : 9);
            int lx = Math.round(centerX + dir[0] * offset);
            int ly = Math.round(centerY + dir[1] * offset) - 4;
            int totalW = lw + 2 + btnSize;
            lx = Mth.clamp(lx, areaX + 2, areaX + areaW - totalW - 2);
            ly = Mth.clamp(ly, areaY + 12, areaY + areaH - 12);
            return new int[]{lx, ly, lx + lw + 2, ly - 1};
        } else {
            int offset = radius + (statIdx == 4 ? 10 : 9);
            int rightEdge = Math.round(centerX + dir[0] * offset);
            int ly = Math.round(centerY + dir[1] * offset) - 4;
            int totalW = btnSize + 2 + lw;
            int bx = Mth.clamp(rightEdge - totalW, areaX + 2, areaX + areaW - totalW - 2);
            ly = Mth.clamp(ly, areaY + 12, areaY + areaH - 12);
            return new int[]{bx + btnSize + 2, ly, bx, ly - 1};
        }
    }

    public static void renderCompactRadar(GuiGraphics gg, Font font, int areaX, int areaY, int areaW, int areaH,
                                          PlayerCultivationData d, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        var st = d.stats();
        int[] vals = new int[]{st.getStat(0), st.getStat(1), st.getStat(2), st.getStat(3), st.getStat(4)};
        int scaleMax = resolveScaleMax(st);
        int elemRgb = resolveElementRgb(d);

        // Header line inside embedded section
        XianxiaWidgets.drawDivider(gg, areaX, areaY - 2, areaW);
        String leftHead = "五元 · 待投 " + st.unspentPoints() + " 点";
        int headCol = st.unspentPoints() > 0 ? 0xFF1F7A54 : XianxiaWidgets.INK_MUTED;
        gg.drawString(font, leftHead, areaX, areaY + 2, headCol, false);
        String rightHead = "满" + scaleMax + " · Shift+点加5";
        gg.drawString(font, rightHead, areaX + areaW - font.width(rightHead), areaY + 2, XianxiaWidgets.INK_MUTED, false);

        int centerX = areaX + areaW / 2;
        int centerY = computeCompactCenterY(areaY, areaH);
        int radius = computeCompactRadius(areaW, areaH);

        int hoverIdx = -1;
        for (int i = 0; i < 5; i++) {
            float[] dir = vertexDir(i);
            float vx = centerX + dir[0] * radius;
            float vy = centerY + dir[1] * radius;
            int[] lay = computeCompactVertexLayout(areaX, areaY, areaW, areaH, font, i, vals[i]);
            int lw = font.width(STAT_NAMES[i] + vals[i]);
            boolean nearVertex = (mouseX - vx) * (mouseX - vx) + (mouseY - vy) * (mouseY - vy) <= 13 * 13;
            boolean onLabel = mouseX >= lay[0] - 2 && mouseX <= lay[0] + lw + 2
                    && mouseY >= lay[1] - 2 && mouseY <= lay[1] + 10;
            if (nearVertex || onLabel) {
                hoverIdx = i;
                break;
            }
        }

        if (radarTexture == null) {
            radarTexture = new DynamicTexture(TEX_SIZE, TEX_SIZE, true);
            radarTexture.setFilter(true, false);
            radarTextureId = mc.getTextureManager().register("aewcys_five_stats_radar", radarTexture);
            cachedStats = null;
        }
        if (cachedStats == null || !Arrays.equals(cachedStats, vals)
                || cachedScaleMax != scaleMax || cachedHoverIdx != hoverIdx || cachedElementRgb != elemRgb) {
            redrawTexture(vals, scaleMax, hoverIdx, elemRgb);
            cachedStats = vals.clone();
            cachedScaleMax = scaleMax;
            cachedHoverIdx = hoverIdx;
            cachedElementRgb = elemRgb;
        }

        int drawSize = radius * 2 + 16;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.blit(radarTextureId, centerX - drawSize / 2, centerY - drawSize / 2,
                drawSize, drawSize, 0, 0, TEX_SIZE, TEX_SIZE, TEX_SIZE, TEX_SIZE);
        gg.flush();
        RenderSystem.disableBlend();

        for (int i = 0; i < 5; i++) {
            int[] lay = computeCompactVertexLayout(areaX, areaY, areaW, areaH, font, i, vals[i]);
            String label = STAT_NAMES[i] + vals[i];
            int col = (i == hoverIdx) ? (0xFF000000 | elemRgb) : XianxiaWidgets.INK_DARK;
            gg.drawString(font, label, lay[0], lay[1], col, false);
        }

        if (hoverIdx >= 0) {
            gg.pose().pushPose();
            gg.pose().translate(0.0f, 0.0f, 400.0f);
            gg.renderComponentTooltip(font, buildStatTooltip(d, hoverIdx), mouseX, mouseY);
            gg.pose().popPose();
        }
    }

    private static List<Component> buildStatTooltip(PlayerCultivationData d, int statIdx) {
        var st = d.stats();
        var rules = ClientCultivationCache.getWorldRules();
        float s = rules.statPointEffectScale();
        int raw = st.getStat(statIdx);
        double eff = PlayerCultivationData.StatsState.effectivePoints(raw);
        String tierNote = raw <= 15 ? "满额收益（1-15）"
                : (raw <= 30 ? "16+ 部分按七折折算" : "31+ 部分按四折折算");

        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(STAT_NAMES[statIdx] + " · " + raw + " 点")
                .withStyle(ChatFormatting.GOLD));
        String bonus = switch (statIdx) {
            case 0 -> String.format("血量 +%.0f%% · 减伤 +%.1f%%", eff * 4.0 * s, Math.min(60.0, eff * 1.2 * s));
            case 1 -> String.format("物攻 +%.0f%% · 采掘 +%.0f%%", eff * 4.0 * s, eff * 2.5 * s);
            case 2 -> String.format("法伤 +%.0f%% · 神识 +%.0f%%", eff * 4.0 * s, eff * 4.0 * s);
            case 3 -> String.format("灵力 +%.0f%% · 回灵 +%.0f%%", eff * 4.0 * s, eff * 3.5 * s);
            default -> String.format("修速 +%.0f%% · 抗毒 +%.0f%%", eff * 3.5 * s, eff * 3.0 * s);
        };
        lines.add(Component.literal(bonus).withStyle(ChatFormatting.AQUA));
        lines.add(Component.literal(String.format("有效折算：%.1f 点（%s）", eff, tierNote))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("左键 +1 · 按住 Shift 点击 +5").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static void redrawTexture(int[] vals, int scaleMax, int hoverIdx, int elemRgb) {
        NativeImage img = radarTexture.getPixels();
        if (img == null) {
            return;
        }
        int er = (elemRgb >>> 16) & 0xFF;
        int eg = (elemRgb >>> 8) & 0xFF;
        int eb = elemRgb & 0xFF;
        int darkR = Math.round(er * 0.72f);
        int darkG = Math.round(eg * 0.72f);
        int darkB = Math.round(eb * 0.72f);
        int brightR = Mth.clamp(Math.round(er + (255 - er) * 0.35f), 0, 255);
        int brightG = Mth.clamp(Math.round(eg + (255 - eg) * 0.35f), 0, 255);
        int brightB = Mth.clamp(Math.round(eb + (255 - eb) * 0.35f), 0, 255);

        final float c = TEX_SIZE * 0.5f;
        final float rOuter = TEX_SIZE * 0.43f;

        float[] outerX = new float[5];
        float[] outerY = new float[5];
        float[] dataX = new float[5];
        float[] dataY = new float[5];
        for (int i = 0; i < 5; i++) {
            float[] dir = vertexDir(i);
            outerX[i] = c + dir[0] * rOuter;
            outerY[i] = c + dir[1] * rOuter;
            float ratio = vals[i] <= 0 ? 0.06f : Mth.clamp(vals[i] / (float) scaleMax, 0.09f, 1.0f);
            dataX[i] = c + dir[0] * (rOuter * ratio);
            dataY[i] = c + dir[1] * (rOuter * ratio);
        }

        float[] levels = {0.333f, 0.666f, 1.0f};
        float[][] ringX = new float[levels.length][5];
        float[][] ringY = new float[levels.length][5];
        for (int l = 0; l < levels.length; l++) {
            for (int i = 0; i < 5; i++) {
                float[] dir = vertexDir(i);
                ringX[l][i] = c + dir[0] * (rOuter * levels[l]);
                ringY[l][i] = c + dir[1] * (rOuter * levels[l]);
            }
        }

        for (int py = 0; py < TEX_SIZE; py++) {
            for (int px = 0; px < TEX_SIZE; px++) {
                float x = px + 0.5f;
                float y = py + 0.5f;
                int out = 0;

                // Subtle element-tinted wash inside outer pentagon
                if (pointInPentagon(x, y, outerX, outerY)) {
                    float distNorm = Mth.clamp((float) Math.hypot(x - c, y - c) / rOuter, 0.0f, 1.0f);
                    out = blendOver(out, argb(Math.round(Mth.lerp(distNorm, 24, 10)), er, eg, eb));
                }

                // Five radial spokes
                for (int i = 0; i < 5; i++) {
                    float dSpoke = distToSegment(x, y, c, c, outerX[i], outerY[i]);
                    if (dSpoke < 1.3f) {
                        float a = Mth.clamp(1.25f - dSpoke, 0.0f, 1.0f) * 0.42f;
                        out = blendOver(out, argb(Math.round(a * 255), 0x8F, 0x7F, 0x62));
                    }
                }

                // Concentric ink pentagon rings
                for (int l = 0; l < levels.length; l++) {
                    float minEdge = 999f;
                    for (int i = 0; i < 5; i++) {
                        int j = (i + 1) % 5;
                        minEdge = Math.min(minEdge, distToSegment(x, y, ringX[l][i], ringY[l][i], ringX[l][j], ringY[l][j]));
                    }
                    float maxThick = (l == levels.length - 1) ? 1.85f : 1.25f;
                    if (minEdge < maxThick) {
                        float a = Mth.clamp((maxThick - minEdge) / 0.85f, 0.0f, 1.0f);
                        int maxAlpha = (l == levels.length - 1) ? 170 : 90;
                        out = blendOver(out, argb(Math.round(a * maxAlpha), 0x7A, 0x6A, 0x4E));
                    }
                }

                // Element-colored translucent data polygon fill
                float polyEdge = distToPentagonEdges(x, y, dataX, dataY);
                if (pointInPentagon(x, y, dataX, dataY)) {
                    float distNorm = Mth.clamp((float) Math.hypot(x - c, y - c) / rOuter, 0.0f, 1.0f);
                    int r = Math.round(Mth.lerp(distNorm, brightR, er));
                    int g = Math.round(Mth.lerp(distNorm, brightG, eg));
                    int b = Math.round(Mth.lerp(distNorm, brightB, eb));
                    int a = Math.round(Mth.lerp(distNorm, 86, 136));
                    out = blendOver(out, argb(a, r, g, b));
                }

                // Crisp element-hue polygon outline
                if (polyEdge < 2.35f) {
                    float a = Mth.clamp((2.35f - polyEdge) / 0.95f, 0.0f, 1.0f);
                    out = blendOver(out, argb(Math.round(a * 238), darkR, darkG, darkB));
                }

                // Outer ticks + vertex glow beads
                for (int i = 0; i < 5; i++) {
                    float dOuter = (float) Math.hypot(x - outerX[i], y - outerY[i]);
                    if (dOuter < 2.8f) {
                        float a = Mth.clamp((2.8f - dOuter) / 1.0f, 0.0f, 1.0f);
                        out = blendOver(out, argb(Math.round(a * 135), 0x8F, 0x75, 0x44));
                    }
                    float dData = (float) Math.hypot(x - dataX[i], y - dataY[i]);
                    float beadR = (i == hoverIdx) ? 5.6f : 4.2f;
                    if (dData < beadR + 2.4f) {
                        float glow = Mth.clamp(1.0f - dData / (beadR + 2.4f), 0.0f, 1.0f);
                        out = blendOver(out, argb(Math.round(glow * (i == hoverIdx ? 145 : 95)), er, eg, eb));
                    }
                    if (dData < beadR) {
                        float a = Mth.clamp((beadR - dData) / 0.9f, 0.0f, 1.0f);
                        int core = (dData < beadR * 0.45f)
                                ? argb(Math.round(a * 255), 0xFF, 0xF8, 0xE6)
                                : argb(Math.round(a * 255), darkR, darkG, darkB);
                        out = blendOver(out, core);
                    }
                }

                float dCenter = (float) Math.hypot(x - c, y - c);
                if (dCenter < 2.5f) {
                    float a = Mth.clamp((2.5f - dCenter) / 0.8f, 0.0f, 1.0f);
                    out = blendOver(out, argb(Math.round(a * 185), darkR, darkG, darkB));
                }

                img.setPixelRGBA(px, py, argbToAbgr(out));
            }
        }
        radarTexture.upload();
    }

    private static boolean pointInPentagon(float x, float y, float[] vx, float[] vy) {
        boolean inside = false;
        for (int i = 0, j = 4; i < 5; j = i++) {
            boolean cond = (vy[i] > y) != (vy[j] > y)
                    && x < (vx[j] - vx[i]) * (y - vy[i]) / (vy[j] - vy[i]) + vx[i];
            if (cond) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static float distToPentagonEdges(float x, float y, float[] vx, float[] vy) {
        float best = 999f;
        for (int i = 0; i < 5; i++) {
            int j = (i + 1) % 5;
            best = Math.min(best, distToSegment(x, y, vx[i], vy[i], vx[j], vy[j]));
        }
        return best;
    }

    private static float distToSegment(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float lenSq = dx * dx + dy * dy;
        float t = lenSq <= 1e-5f ? 0.0f : Mth.clamp(((px - x1) * dx + (py - y1) * dy) / lenSq, 0.0f, 1.0f);
        return (float) Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00) | ((argb & 0x00FF0000) >>> 16) | ((argb & 0x000000FF) << 16);
    }

    private static int blendOver(int dst, int src) {
        int sa = (src >>> 24) & 0xFF;
        if (sa == 0) return dst;
        if (sa == 255) return src;
        int da = (dst >>> 24) & 0xFF;
        float srcA = sa / 255.0f;
        float dstA = da / 255.0f;
        float outA = srcA + dstA * (1.0f - srcA);
        if (outA <= 1e-5f) return 0;
        int r = Math.round((((src >>> 16) & 0xFF) * srcA + ((dst >>> 16) & 0xFF) * dstA * (1.0f - srcA)) / outA);
        int g = Math.round((((src >>> 8) & 0xFF) * srcA + ((dst >>> 8) & 0xFF) * dstA * (1.0f - srcA)) / outA);
        int b = Math.round(((src & 0xFF) * srcA + (dst & 0xFF) * dstA * (1.0f - srcA)) / outA);
        return argb(Math.round(outA * 255.0f), r, g, b);
    }
}
