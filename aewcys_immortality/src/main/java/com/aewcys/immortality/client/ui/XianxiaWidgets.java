package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

/**
 * Bright Chinese Jianghu / Xuanzhi scroll widgets & razor-sharp ink drawing helpers.
 * All dark-ink text on bright paper disables dropShadow so glyphs never ghost or blur.
 */
public final class XianxiaWidgets {
    public static final ResourceLocation SLOT_ATLAS_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/ui_slot_frames.png");

    // High-contrast ink & mineral pigment palette on warm Xuanzhi ivory
    public static final int INK_DARK = 0xFF1F1812;
    public static final int INK_MUTED = 0xFF544738;
    public static final int JADE_PRIMARY = 0xFF176148;
    public static final int GOLD_ACCENT = 0xFF8C5B10;
    public static final int CINNABAR = 0xFF9E2624;
    public static final int PAPER_CARD_BG = 0xD8FAF4E6;
    public static final int PAPER_BORDER = 0xFFB8A27A;

    private XianxiaWidgets() {
    }

    public enum ButtonStyle {
        JADE(0xEE1E5C47, 0xFF28755B, 0xFF133E30, 0xFFC89B3C, 0xFFFBF7EE),
        CRIMSON_GOLD(0xEE8E2624, 0xFFAC322F, 0xFFB8882C, 0xFFE5BA58, 0xFFFFF7E5),
        SUBTLE(0xDDEBE2CE, 0xF2F7F0E1, 0xFFA28E68, 0xFF1E6B50, 0xFF1F1812);

        final int bgNormal;
        final int bgHover;
        final int borderNormal;
        final int borderHover;
        final int textColor;

        ButtonStyle(int bgNormal, int bgHover, int borderNormal, int borderHover, int textColor) {
            this.bgNormal = bgNormal;
            this.bgHover = bgHover;
            this.borderNormal = borderNormal;
            this.borderHover = borderHover;
            this.textColor = textColor;
        }
    }

    public static final class XianxiaButton extends AbstractButton {
        private final ButtonStyle style;
        private final Consumer<XianxiaButton> onPress;

        public XianxiaButton(int x, int y, int width, int height, Component message,
                             ButtonStyle style, Consumer<XianxiaButton> onPress) {
            super(x, y, width, height, message);
            this.style = style;
            this.onPress = onPress;
        }

        @Override
        public void onPress() {
            this.onPress.accept(this);
        }

        @Override
        protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            boolean hovered = this.isHoveredOrFocused() && this.active;
            int bg = !this.active ? 0xAAD8CFBC : (hovered ? style.bgHover : style.bgNormal);
            int border = !this.active ? 0xFFA29680 : (hovered ? style.borderHover : style.borderNormal);
            int textCol = !this.active ? 0xFF7D7262 : style.textColor;

            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();

            gg.fill(x, y, x + w, y + h, bg);
            if (this.active && style != ButtonStyle.SUBTLE) {
                gg.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0x44FFF4CC : 0x22FFFFFF);
            }
            drawBorder(gg, x, y, w, h, border);
            if (hovered) {
                gg.fill(x, y, x + 2, y + 2, 0xFFD9A642);
                gg.fill(x + w - 2, y, x + w, y + 2, 0xFFD9A642);
                gg.fill(x, y + h - 2, x + 2, y + h, 0xFFD9A642);
                gg.fill(x + w - 2, y + h - 2, x + w, y + h, 0xFFD9A642);
            }

            Font font = Minecraft.getInstance().font;
            int tx = x + (w - font.width(getMessage())) / 2;
            int ty = y + (h - font.lineHeight) / 2 + 1;
            // Light text on deep jade/crimson gets crisp shadow; dark ink on parchment disables shadow
            boolean useShadow = this.active && style != ButtonStyle.SUBTLE;
            gg.drawString(font, getMessage(), tx, ty, textCol, useShadow);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    public enum IconKind {
        INNER_TAB,
        SWORD_TAB,
        XP,
        SPIRIT,
        TOXICITY,
        MINDSET,
        HEALTH,
        ATTACK,
        SPELL,
        MINING,
        ARMOR
    }

    public static void drawMiniIcon(GuiGraphics gg, int x, int y, IconKind kind, int primaryCol) {
        switch (kind) {
            case INNER_TAB -> {
                // Tiny lotus / seated figure glyph (7x7)
                gg.fill(x + 3, y, x + 4, y + 1, primaryCol);
                gg.fill(x + 2, y + 1, x + 5, y + 3, primaryCol);
                gg.fill(x + 1, y + 3, x + 6, y + 5, primaryCol);
                gg.fill(x, y + 5, x + 7, y + 6, 0xFFB8882C);
                gg.fill(x + 2, y + 6, x + 5, y + 7, primaryCol);
            }
            case SWORD_TAB -> {
                // Crisp diagonal jade-gold blade (7x7)
                gg.fill(x + 5, y, x + 7, y + 2, primaryCol);
                gg.fill(x + 4, y + 1, x + 6, y + 3, primaryCol);
                gg.fill(x + 3, y + 2, x + 5, y + 4, primaryCol);
                gg.fill(x + 1, y + 3, x + 4, y + 4, 0xFFB8882C);
                gg.fill(x + 2, y + 4, x + 3, y + 5, 0xFFB8882C);
                gg.fill(x, y + 5, x + 2, y + 7, 0xFF6B4C22);
            }
            case XP -> {
                // Four-point golden star spark (7x7)
                gg.fill(x + 3, y, x + 4, y + 7, 0xFFC89B3C);
                gg.fill(x, y + 3, x + 7, y + 4, 0xFFC89B3C);
                gg.fill(x + 2, y + 2, x + 5, y + 5, 0xFFEAC86B);
                gg.fill(x + 3, y + 3, x + 4, y + 4, 0xFFFFF8E2);
            }
            case SPIRIT -> {
                // Glazed azure Qi orb (7x7)
                gg.fill(x + 2, y, x + 5, y + 7, 0xFF1F6A8E);
                gg.fill(x, y + 2, x + 7, y + 5, 0xFF1F6A8E);
                gg.fill(x + 1, y + 1, x + 6, y + 6, 0xFF42A8D8);
                gg.fill(x + 2, y + 1, x + 4, y + 3, 0xFFC2F0FF);
            }
            case TOXICITY -> {
                // Muted plum-cinnabar droplet (7x7)
                gg.fill(x + 3, y, x + 4, y + 2, primaryCol);
                gg.fill(x + 2, y + 2, x + 5, y + 3, primaryCol);
                gg.fill(x + 1, y + 3, x + 6, y + 6, primaryCol);
                gg.fill(x + 2, y + 6, x + 5, y + 7, primaryCol);
                gg.fill(x + 2, y + 4, x + 3, y + 5, 0xAAEEDDF2);
            }
            case MINDSET -> {
                // Serene mini lotus bud (7x7)
                gg.fill(x + 3, y, x + 4, y + 2, 0xFF288266);
                gg.fill(x + 2, y + 2, x + 5, y + 5, 0xFF46A888);
                gg.fill(x, y + 3, x + 2, y + 5, 0xFF288266);
                gg.fill(x + 5, y + 3, x + 7, y + 5, 0xFF288266);
                gg.fill(x + 1, y + 5, x + 6, y + 6, 0xFFB8882C);
            }
            case HEALTH -> {
                // Compact cinnabar heart (7x6)
                gg.fill(x + 1, y, x + 3, y + 1, 0xFFB52D2B);
                gg.fill(x + 4, y, x + 6, y + 1, 0xFFB52D2B);
                gg.fill(x, y + 1, x + 7, y + 3, 0xFFCC3B38);
                gg.fill(x + 1, y + 3, x + 6, y + 4, 0xFFB52D2B);
                gg.fill(x + 2, y + 4, x + 5, y + 5, 0xFF912220);
                gg.fill(x + 3, y + 5, x + 4, y + 6, 0xFF912220);
                gg.fill(x + 1, y + 1, x + 2, y + 2, 0x99FFD8D8);
            }
            case ATTACK -> {
                gg.fill(x + 4, y, x + 6, y + 2, 0xFFA23228);
                gg.fill(x + 3, y + 2, x + 5, y + 4, 0xFFA23228);
                gg.fill(x + 1, y + 3, x + 4, y + 4, 0xFF8C5B10);
                gg.fill(x, y + 5, x + 2, y + 6, 0xFF543C20);
            }
            case SPELL -> {
                gg.fill(x + 2, y, x + 5, y + 1, 0xFF5E4296);
                gg.fill(x + 1, y + 1, x + 6, y + 5, 0xFF7B5AC0);
                gg.fill(x + 2, y + 5, x + 5, y + 6, 0xFF5E4296);
                gg.fill(x + 2, y + 2, x + 4, y + 4, 0xFFE6DCFF);
            }
            case MINING -> {
                gg.fill(x + 1, y, x + 6, y + 2, 0xFF286C8E);
                gg.fill(x + 5, y + 1, x + 6, y + 3, 0xFF286C8E);
                gg.fill(x + 3, y + 2, x + 4, y + 6, 0xFF6B4C22);
            }
            case ARMOR -> {
                gg.fill(x + 1, y, x + 6, y + 1, 0xFF5F6D70);
                gg.fill(x, y + 1, x + 7, y + 4, 0xFF7E8D90);
                gg.fill(x + 1, y + 4, x + 6, y + 5, 0xFF5F6D70);
                gg.fill(x + 2, y + 5, x + 5, y + 6, 0xFF4D585A);
                gg.fill(x + 2, y + 1, x + 4, y + 3, 0x66FFFFFF);
            }
        }
    }

    public static final class XianxiaTabButton extends AbstractButton {
        private final boolean selected;
        private final IconKind icon;
        private final Runnable onPress;

        public XianxiaTabButton(int x, int y, int width, int height, Component message,
                                boolean selected, Runnable onPress) {
            this(x, y, width, height, message, null, selected, onPress);
        }

        public XianxiaTabButton(int x, int y, int width, int height, Component message,
                                IconKind icon, boolean selected, Runnable onPress) {
            super(x, y, width, height, message);
            this.icon = icon;
            this.selected = selected;
            this.onPress = onPress;
        }

        @Override
        public void onPress() {
            this.onPress.run();
        }

        @Override
        protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            boolean hovered = this.isHoveredOrFocused();
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();

            int bg = selected ? 0xFFFCF7EB : (hovered ? 0xEEEFE6D2 : 0xCCE2D8C2);
            int border = selected ? 0xFF1F6950 : (hovered ? 0xFF9C7A3C : 0xFFB09E7E);
            int textCol = selected ? 0xFF175B43 : (hovered ? INK_DARK : INK_MUTED);

            gg.fill(x, y, x + w, y + h, bg);
            gg.fill(x, y, x + w, y + 1, border);
            gg.fill(x, y, x + 1, y + h, border);
            gg.fill(x + w - 1, y, x + w, y + h, border);
            if (selected) {
                gg.fill(x + 2, y + h - 2, x + w - 2, y + h, CINNABAR);
            } else {
                gg.fill(x, y + h - 1, x + w, y + h, PAPER_BORDER);
            }

            Font font = Minecraft.getInstance().font;
            int textW = font.width(getMessage());
            int totalW = icon != null ? 10 + textW : textW;
            int startX = x + (w - totalW) / 2;
            int ty = y + (h - font.lineHeight) / 2 + 1;
            if (icon != null) {
                drawMiniIcon(gg, startX, y + (h - 7) / 2, icon, selected ? 0xFF175B43 : INK_MUTED);
                startX += 10;
            }
            gg.drawString(font, getMessage(), startX, ty, textCol, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    public static void drawCenteredInk(GuiGraphics gg, Font font, String text, int cx, int y, int color) {
        gg.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    public static void drawCenteredInk(GuiGraphics gg, Font font, Component text, int cx, int y, int color) {
        gg.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    public static void drawBorder(GuiGraphics gg, int x, int y, int w, int h, int color) {
        gg.fill(x, y, x + w, y + 1, color);
        gg.fill(x, y + h - 1, x + w, y + h, color);
        gg.fill(x, y, x + 1, y + h, color);
        gg.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static void drawInnerCard(GuiGraphics gg, int x, int y, int w, int h, int bgColor, int borderColor) {
        gg.fill(x, y, x + w, y + h, bgColor);
        drawBorder(gg, x, y, w, h, borderColor);
    }

    public static void drawDivider(GuiGraphics gg, int x, int y, int w) {
        gg.fill(x, y, x + w, y + 1, 0x88B49B72);
        gg.fill(x + 6, y + 1, x + w - 6, y + 2, 0x44FFFFFF);
    }

    /**
     * Draws a crisp single-row Xuanzhi scroll bar: [leftLabel] [====fixed track====] [compactValue].
     * Uses fixed label and bar widths across stacked bars so different value lengths keep bars aligned.
     */
    public static void drawProgressBar(GuiGraphics gg, Font font, int x, int y, int w, int trackH,
                                       float ratio, int fillDark, int fillBright, String leftLabel, String rightValue) {
        int fixedLabelW = (leftLabel != null && !leftLabel.isEmpty()) ? 48 : 0;
        int fixedValueColW = (rightValue != null && !rightValue.isEmpty())
                ? Math.min(82, Math.max(66, Math.round(w * 0.28f)))
                : 0;
        drawFixedProgressBar(gg, font, x, y, w, fixedLabelW, fixedValueColW, trackH,
                ratio, fillDark, fillBright, leftLabel, rightValue, INK_MUTED);
    }

    public static void drawFixedProgressBar(GuiGraphics gg, Font font, int x, int y, int w,
                                            int fixedLabelW, int fixedValueColW, int trackH,
                                            float ratio, int fillDark, int fillBright,
                                            String leftLabel, String rightValue, int valueColor) {
        int textY = y + 1;
        if (leftLabel != null && !leftLabel.isEmpty()) {
            gg.drawString(font, leftLabel, x, textY, INK_DARK, false);
        }

        int valueReserve = fixedValueColW > 0 ? fixedValueColW + 5 : 0;
        int trackX = x + fixedLabelW;
        int trackW = Math.max(44, w - fixedLabelW - valueReserve);
        int barY = y + Math.max(1, (font.lineHeight - trackH) / 2 + 1);
        float clamped = Mth.clamp(ratio, 0.0f, 1.0f);
        gg.fill(trackX, barY, trackX + trackW, barY + trackH, 0xFFE3DAC4);
        drawBorder(gg, trackX, barY, trackW, trackH, 0xFF9E8B66);
        int fillW = Math.round((trackW - 2) * clamped);
        if (fillW > 0) {
            gg.fill(trackX + 1, barY + 1, trackX + 1 + fillW, barY + trackH - 1, fillDark);
            gg.fill(trackX + 1, barY + 1, trackX + 1 + fillW, barY + 2, fillBright);
        }

        if (rightValue != null && !rightValue.isEmpty()) {
            gg.drawString(font, rightValue, trackX + trackW + 5, textY, valueColor, false);
        }
    }

    public static void drawLoadoutSlotFrame(GuiGraphics gg, int x, int y, boolean natalSword) {
        RenderSystem.enableBlend();
        int u = natalSword ? 0 : 32;
        gg.blit(SLOT_ATLAS_TEX, x - 8, y - 8, 32, 32, u, 0, 32, 32, 128, 64);
        RenderSystem.disableBlend();
    }

    public static void drawBackpackSlotFrame(GuiGraphics gg, int x, int y, boolean highlighted) {
        RenderSystem.enableBlend();
        gg.blit(SLOT_ATLAS_TEX, x - 2, y - 2, 20, 20, 64, 0, 20, 20, 128, 64);
        RenderSystem.disableBlend();
        if (highlighted) {
            drawBorder(gg, x - 2, y - 2, 20, 20, 0xAA268062);
        }
    }
}
