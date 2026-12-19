package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Mystical Bagua Five-Element Spirit Root Array renderer:
 * Replaces blunt percentage/bar tables with a clockwise Five-Element generating-cycle formation
 * (Wood -> Fire -> Earth -> Metal -> Water), glowing elemental pearls scaled by affinity,
 * generating resonance lines, and rich hover tooltips revealing exact weights only on inspection.
 */
public final class SpiritRootArrayWidget {
    private static final ResourceLocation WHEEL_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/spirit_wheel_bg.png");

    // Clockwise generating cycle: Wood (top-left) -> Fire (top) -> Earth (top-right) -> Metal (bottom-right) -> Water (bottom-left)
    private static final BodyElement[] WHEEL_ORDER = {
            BodyElement.FIRE,
            BodyElement.EARTH,
            BodyElement.METAL,
            BodyElement.WATER,
            BodyElement.WOOD
    };

    // Mineral-ink palette tuned for high contrast against warm Xuanzhi parchment
    private static final int[] ELEMENT_ARGB = {
            0xFFB58214, // METAL (0)
            0xFF1D7A44, // WOOD  (1)
            0xFF186A9E, // WATER (2)
            0xFFB83524, // FIRE  (3)
            0xFF8C5A22  // EARTH (4)
    };

    private static final int[] ELEMENT_GLOW = {
            0x44D9A228,
            0x442AA35E,
            0x442694D4,
            0x44DC4B35,
            0x44B57B35
    };

    private SpiritRootArrayWidget() {
    }

    public static void render(GuiGraphics gg, Font font, int centerX, int centerY, int diameter,
                              List<Integer> roots, int mouseX, int mouseY, boolean allowTooltip) {
        int[] arr = BodyElement.toArray(roots);
        BodyElement.RootClassification rc = BodyElement.classify(roots);

        RenderSystem.enableBlend();
        gg.blit(WHEEL_TEX, centerX - diameter / 2, centerY - diameter / 2, diameter, diameter, 0, 0, 240, 240, 240, 240);

        double orbitR = diameter * 0.34;
        int[] vx = new int[5];
        int[] vy = new int[5];
        for (int k = 0; k < 5; k++) {
            double ang = -Math.PI / 2.0 + k * (2.0 * Math.PI / 5.0);
            vx[k] = centerX + (int) Math.round(Math.cos(ang) * orbitR);
            vy[k] = centerY + (int) Math.round(Math.sin(ang) * orbitR);
        }

        // 1. Draw Five-Element generating-cycle resonance links between adjacent effective nodes
        for (int k = 0; k < 5; k++) {
            int next = (k + 1) % 5;
            int wA = arr[WHEEL_ORDER[k].index()];
            int wB = arr[WHEEL_ORDER[next].index()];
            if (wA >= BodyElement.EFFECTIVE_ROOT_THRESHOLD && wB >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                int lineCol = (wA >= 280 || wB >= 280) ? 0x99E8C468 : 0x5575B8A8;
                drawThickLine(gg, vx[k], vy[k], vx[next], vy[next], lineCol);
            } else if (wA > 0 && wB > 0) {
                drawThickLine(gg, vx[k], vy[k], vx[next], vy[next], 0x2268747E);
            }
        }

        // 2. Draw subtle inward tether from active elemental pearls to center Taiji
        for (int k = 0; k < 5; k++) {
            int elIdx = WHEEL_ORDER[k].index();
            int weight = arr[elIdx];
            if (weight >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                drawThickLine(gg, centerX, centerY, vx[k], vy[k], (ELEMENT_ARGB[elIdx] & 0x00FFFFFF) | 0x44000000);
            }
        }

        // 3. Draw the 5 elemental pearls sized & glowing by affinity
        int hoveredIdx = -1;
        for (int k = 0; k < 5; k++) {
            BodyElement el = WHEEL_ORDER[k];
            int idx = el.index();
            int w = arr[idx];
            boolean effective = w >= BodyElement.EFFECTIVE_ROOT_THRESHOLD;
            int radius = w >= 550 ? 9 : (w >= 260 ? 8 : (effective ? 7 : (w > 0 ? 5 : 4)));

            if (effective) {
                drawDisc(gg, vx[k], vy[k], radius + 3, ELEMENT_GLOW[idx]);
            }
            int coreColor = effective ? ELEMENT_ARGB[idx] : (w > 0 ? 0xFF6B737E : 0xFF282D36);
            drawDisc(gg, vx[k], vy[k], radius, 0xEE10151C);
            drawDisc(gg, vx[k], vy[k], Math.max(2, radius - 1), coreColor);
            if (effective) {
                drawDisc(gg, vx[k] - Math.max(1, radius / 3), vy[k] - Math.max(1, radius / 3), Math.max(1, radius / 3), 0xBBFFFFFF);
            }

            // Element character label tucked slightly outside the pearl (no dropShadow on bright parchment)
            double ang = -Math.PI / 2.0 + k * (2.0 * Math.PI / 5.0);
            int lx = centerX + (int) Math.round(Math.cos(ang) * (orbitR + radius + 8));
            int ly = centerY + (int) Math.round(Math.sin(ang) * (orbitR + radius + 8)) - font.lineHeight / 2;
            String glyph = el.displayName().getString();
            int textCol = effective ? ELEMENT_ARGB[idx] : (w > 0 ? XianxiaWidgets.INK_MUTED : 0xFF8B8273);
            gg.drawString(font, glyph, lx - font.width(glyph) / 2, ly, textCol, false);

            if (Math.hypot(mouseX - vx[k], mouseY - vy[k]) <= radius + 5) {
                hoveredIdx = k;
            }
        }

        // 4. Center Taiji Root Grade seal (concise poetic name on soft ink badge for high contrast on bright Xuanzhi)
        String gradeStr = shortGradeLabel(rc);
        int gw = font.width(gradeStr) + 8;
        gg.fill(centerX - gw / 2, centerY - 6, centerX + gw / 2, centerY + 6, 0xCC1E2824);
        gg.drawCenteredString(font, gradeStr, centerX, centerY - font.lineHeight / 2 + 1, 0xFFFFE7A6);
        RenderSystem.disableBlend();

        // 5. Hover Tooltip: reveal poetic resonance state + exact weight only when inspected
        if (allowTooltip && hoveredIdx >= 0) {
            BodyElement el = WHEEL_ORDER[hoveredIdx];
            int w = arr[el.index()];
            List<Component> lines = new ArrayList<>();
            lines.add(Component.empty().append(el.displayName()).append(Component.literal("行灵脉 · " + resonanceDesc(w)))
                    .withStyle(el.color()));
            lines.add(Component.literal(String.format("灵脉比重：%d‰", w)).withStyle(ChatFormatting.GRAY));
            if (w == 0) {
                lines.add(Component.literal("此系杂气已涤尽，不拖累修途").withStyle(ChatFormatting.DARK_AQUA));
            } else if (w < BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                lines.add(Component.literal("微弱杂根（低于100‰）：可用净脉/洗灵丹炼化").withStyle(ChatFormatting.DARK_GRAY));
            } else if (el == rc.dominant()) {
                lines.add(Component.literal("本命主导灵根 · 契合功法与同系丹药").withStyle(ChatFormatting.GOLD));
            } else {
                lines.add(Component.literal("有效主灵根 · 可与相邻相生灵脉共鸣").withStyle(ChatFormatting.GREEN));
            }
            gg.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private static String shortGradeLabel(BodyElement.RootClassification rc) {
        return switch (rc.grade()) {
            case PRIMORDIAL -> "混元";
            case HEAVENLY_SINGLE -> rc.dominant().displayName().getString() + "·天";
            case DUAL -> "双灵根";
            case TRIPLE -> "三灵根";
            case QUAD -> "四灵根";
            case FIVE_MUDDLED -> "五灵根";
        };
    }

    private static String resonanceDesc(int weight) {
        if (weight >= 650) return "通天彻地";
        if (weight >= 380) return "莹润炽盛";
        if (weight >= 180) return "灵光充盈";
        if (weight >= 100) return "清朗成脉";
        if (weight > 0) return "微尘浊气";
        return "虚无净空";
    }

    private static void drawDisc(GuiGraphics gg, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            gg.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, argb);
        }
    }

    private static void drawThickLine(GuiGraphics gg, int x0, int y0, int x1, int y1, int argb) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x0 + Math.round((x1 - x0) * (i / (float) steps));
            int py = y0 + Math.round((y1 - y0) * (i / (float) steps));
            gg.fill(px, py, px + 1, py + 1, argb);
        }
    }
}
