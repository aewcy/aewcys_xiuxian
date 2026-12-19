package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.logic.CultivationLogic;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * Progressive Xianxia HUD overlay:
 * 1) Top-left ink-wash circle + right-trapezoid scroll with player skin face, realm, roots, and bone age / lifespan.
 * 2) Single-row stacked health bar with Nx multiplier on the left (prevents multi-row heart overlap).
 * 3) Bottom-center glowing Spirit Orb between hearts & food (liquid-filled, no numbers by default).
 * 4) Full-width Cultivation XP bar directly above the vanilla XP bar (no numbers by default; press [K] for details).
 */
public final class CultivationHudOverlay {
    private static final ResourceLocation SCROLL_CARD_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/hud_scroll_card.png");
    private static final ResourceLocation SPIRIT_ORB_BG_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/hud_spirit_orb_bg.png");
    private static final ResourceLocation SPIRIT_ORB_FILL_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/hud_spirit_orb_fill.png");
    private static final ResourceLocation SPIRIT_ORB_RIM_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/hud_spirit_orb_rim.png");

    private static final float[][] LAYER_TINTS = {
            {1.0f, 1.0f, 1.0f},     // Layer 1 (0..20 HP): classic red
            {1.0f, 0.78f, 0.25f},   // Layer 2 (21..40 HP): golden amber
            {0.35f, 0.95f, 0.55f},  // Layer 3 (41..60 HP): jade green
            {0.35f, 0.80f, 1.0f},   // Layer 4 (61..80 HP): sky cyan
            {0.85f, 0.45f, 1.0f}    // Layer 5+ (81+ HP): immortal violet
    };

    private CultivationHudOverlay() {
    }

    public static void renderTopLeftCard(GuiGraphics gg, DeltaTracker deltaTracker) {
        if (!AewcysImmortalityConfig.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.player instanceof AbstractClientPlayer player) || mc.options.hideGui) {
            return;
        }
        PlayerCultivationData data = ClientCultivationCache.get();
        Font font = mc.font;
        int x = 6;
        int y = AewcysImmortalityConfig.hudOffsetY();

        RenderSystem.enableBlend();
        gg.blit(SCROLL_CARD_TEX, x, y, 240, 60, 0, 0, 480, 120, 480, 120);
        PlayerFaceRenderer.draw(gg, player.getSkin(), x + 18, y + 19, 22);

        int textX = x + 56;
        int age = data.ageYears();
        int maxAge = data.maxLifespanYears();
        int remaining = Math.max(0, maxAge - age);
        int ageColor = remaining <= 10 ? 0xFF6666 : 0xDCDCDC;

        if (data.startMode() == StartMode.UNDECIDED) {
            gg.drawString(font, "道途未定", textX, y + 13, 0xFFE588, true);
            gg.drawString(font, Component.translatable("hud.aewcys_immortality.undecided"), textX, y + 25, 0x8BE0FF, true);
            gg.drawString(font, String.format("骨龄: %d岁  寿元: %d/%d", age, age, maxAge), textX, y + 37, ageColor, true);
            RenderSystem.disableBlend();
            return;
        }

        int realmLevel = data.realm().level();
        Component realmTitle = Component.literal("境界：").append(data.realm().displayName());
        gg.drawString(font, realmTitle, textX, y + 13, 0xF4EFE4, true);
        int titleW = font.width(realmTitle);
        String badgeText = realmLevel >= 1
                ? CultivationRealm.subStageName(data.realm(), data.subStage()).getString()
                : (data.rootTested() ? "已感气" : "凡胎");
        drawMiniBadge(gg, font, textX + titleW + 4, y + 12, badgeText, realmLevel >= 1 ? 0xFFF2D07A : 0xFF99CCEE);

        if (realmLevel == 0) {
            if (!data.rootTested()) {
                gg.drawString(font, "灵脉未启：请使用【测灵球】", textX, y + 25, 0x77D4FF, true);
            } else {
                BodyElement.RootClassification rc = data.rootClassification();
                gg.drawString(font, Component.literal("灵根：").append(rc.grade().displayName())
                        .append(Component.literal(String.format(" · 感气 %.0f/100", data.cultivationXp()))),
                        textX, y + 25, 0xB8F0D0, true);
            }
        } else {
            BodyElement.RootClassification rc = data.rootClassification();
            var line2 = Component.literal("灵根：").append(rc.grade().displayName());
            if (realmLevel >= 2 && data.foundationGrade() != FoundationGrade.NONE) {
                line2.append(Component.literal(" · ")).append(data.foundationGrade().displayName());
            }
            if (realmLevel >= 3 && data.goldenCoreGrade() > 0) {
                line2.append(Component.literal(" · " + data.goldenCoreGrade() + "品丹"));
            }
            gg.drawString(font, line2, textX, y + 25, 0xE2DFD5, true);
        }

        String lifeText = String.format("骨龄：%d岁  寿元：%d/%d", age, age, maxAge);
        gg.drawString(font, lifeText, textX, y + 37, ageColor, true);
        if (data.meditating()) {
            drawMiniBadge(gg, font, textX + font.width(lifeText) + 4, y + 36, "吐纳", 0xFF7BEBC2);
        }

        if (realmLevel >= 1 && data.pillToxicity() >= 1.0f) {
            gg.drawString(font, String.format("丹毒：%.1f", data.pillToxicity()), x + 12, y + 59,
                    data.pillToxicity() >= 50.0f ? 0xFF6666 : 0xCC88FF, true);
        }
        RenderSystem.disableBlend();
    }

    /**
     * Renders the full-width Cultivation XP bar right above the vanilla XP bar (Realm >= 1),
     * and lifts vanilla leftHeight/rightHeight so Hearts, Food, Armor, Air, and the Center Orb never overlap.
     */
    public static void renderCultivationXpBar(GuiGraphics gg, DeltaTracker deltaTracker) {
        if (!AewcysImmortalityConfig.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
            return;
        }
        PlayerCultivationData data = ClientCultivationCache.get();
        if (!data.canCultivate()) {
            return;
        }

        int cx = gg.guiWidth() / 2;
        int h = gg.guiHeight();
        int barX = cx - 91;
        int barY = h - 36;
        int barW = 182;
        int barH = 5;

        double reqXp = Math.max(1.0, data.requiredXpForCurrentStage());
        float xpRatio = (float) Mth.clamp(data.cultivationXp() / reqXp, 0.0, 1.0);

        // Dark ink frame + trough
        gg.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xCC5A523B);
        gg.fill(barX, barY, barX + barW, barY + barH, 0xDD10151C);

        int fillW = Math.round(barW * xpRatio);
        if (fillW > 0) {
            // Warm cinnabar-gold Cultivation XP progress fill (no numbers by default)
            gg.fill(barX, barY, barX + fillW, barY + barH, 0xFFC65A32);
            gg.fill(barX, barY, barX + fillW, barY + 2, 0xFFE8984C);
            // Glowing jade-cyan cursor bead at progress tip (matching sketch)
            int beadX = Mth.clamp(barX + fillW - 2, barX, barX + barW - 4);
            gg.fill(beadX, barY - 1, beadX + 4, barY + barH + 1, 0xFF3FA8EB);
            gg.fill(beadX + 1, barY, beadX + 3, barY + barH, 0xFF9CEEFF);
        }

        // Lift Hearts / Food / Armor / Air rows cleanly above the Cultivation XP bar
        mc.gui.leftHeight += 10;
        mc.gui.rightHeight += 10;
    }

    /**
     * Renders the glowing liquid-filled Spirit Orb in the center gap between Hearts and Food (Realm >= 1),
     * with no numbers displayed by default.
     */
    public static void renderCenterSpiritOrb(GuiGraphics gg, DeltaTracker deltaTracker) {
        if (!AewcysImmortalityConfig.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
            return;
        }
        PlayerCultivationData data = ClientCultivationCache.get();
        if (!data.canCultivate()) {
            return;
        }

        int cx = gg.guiWidth() / 2;
        int h = gg.guiHeight();
        // FOOD_LEVEL already ran and added +10 to rightHeight; food row top is h - (rightHeight - 10)
        int foodTopY = h - (mc.gui.rightHeight - 10);
        int orbSize = 20;
        int orbX = cx - orbSize / 2;
        int orbY = foodTopY - 6;

        double maxQi = CultivationLogic.getMaxSpiritEnergy(mc.player);
        float qiRatio = maxQi > 0.0 ? (float) Mth.clamp(data.spiritEnergy() / maxQi, 0.0, 1.0) : 0.0f;

        RenderSystem.enableBlend();
        gg.blit(SPIRIT_ORB_BG_TEX, orbX, orbY, orbSize, orbSize, 0, 0, 64, 64, 64, 64);

        // Clip liquid fill vertically inside the sphere (pixels 3..17 of the 20px orb)
        int innerTop = orbY + 3;
        int innerBot = orbY + orbSize - 3;
        int fillPx = Math.round((innerBot - innerTop) * qiRatio);
        if (fillPx > 0) {
            gg.enableScissor(orbX, innerBot - fillPx, orbX + orbSize, innerBot);
            gg.blit(SPIRIT_ORB_FILL_TEX, orbX, orbY, orbSize, orbSize, 0, 0, 64, 64, 64, 64);
            gg.disableScissor();
        }

        gg.blit(SPIRIT_ORB_RIM_TEX, orbX, orbY, orbSize, orbSize, 0, 0, 64, 64, 64, 64);
        RenderSystem.disableBlend();
    }

    /**
     * Replaces vanilla multi-row hearts with a compact single-row 10-heart bar + Nx multiplier badge on the left,
     * keeping armor/air cleanly aligned and preventing heart overflow into upper HUD elements.
     */
    public static void renderStackedHealthBar(GuiGraphics gg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        int cx = gg.guiWidth() / 2;
        int h = gg.guiHeight();
        int xStart = cx - 91;
        int y = h - mc.gui.leftHeight;

        float hp = (float) Math.ceil(mc.player.getHealth());
        float maxHp = Math.max(2.0f, mc.player.getMaxHealth());
        int layerIndex = Math.max(0, (int) Math.floor(Math.max(0.0f, hp - 0.01f) / 20.0f));
        int maxLayers = Math.max(1, (int) Math.ceil(maxHp / 20.0f));
        float layerHp = Math.max(0.0f, hp - layerIndex * 20.0f);

        boolean hardcore = mc.level.getLevelData().isHardcore();
        Gui.HeartType activeType = resolveHeartType(mc.player);

        RenderSystem.enableBlend();
        for (int i = 0; i < 10; i++) {
            int hx = xStart + i * 8;
            // Container backdrop
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            gg.blitSprite(Gui.HeartType.CONTAINER.getSprite(hardcore, false, false), hx, y, 9, 9);

            // If in layer >= 1, draw underlying previous layer full heart first
            if (layerIndex > 0) {
                float[] prevTint = LAYER_TINTS[Math.min(layerIndex - 1, LAYER_TINTS.length - 1)];
                RenderSystem.setShaderColor(prevTint[0] * 0.78f, prevTint[1] * 0.78f, prevTint[2] * 0.78f, 1.0f);
                gg.blitSprite(activeType.getSprite(hardcore, false, false), hx, y, 9, 9);
            }

            // Current top layer heart (full or half)
            int slotFull = (i + 1) * 2;
            int slotHalf = i * 2 + 1;
            if (layerHp >= slotFull) {
                float[] tint = LAYER_TINTS[Math.min(layerIndex, LAYER_TINTS.length - 1)];
                RenderSystem.setShaderColor(tint[0], tint[1], tint[2], 1.0f);
                gg.blitSprite(activeType.getSprite(hardcore, false, false), hx, y, 9, 9);
            } else if (layerHp >= slotHalf) {
                float[] tint = LAYER_TINTS[Math.min(layerIndex, LAYER_TINTS.length - 1)];
                RenderSystem.setShaderColor(tint[0], tint[1], tint[2], 1.0f);
                gg.blitSprite(activeType.getSprite(hardcore, true, false), hx, y, 9, 9);
            }
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Left multiplier indicator (e.g. 2x) when max HP exceeds 20
        int leftCursor = xStart - 2;
        if (maxLayers > 1) {
            String mult = (layerIndex + 1) + "x";
            int multW = mc.font.width(mult);
            int multColor = layerIndex > 0 ? 0xFFFFD666 : 0xFFCCCCCC;
            gg.drawString(mc.font, mult, leftCursor - multW, y + 1, multColor, true);
            leftCursor -= multW + 3;
        }

        // Single-row compact Absorption indicator if player has Absorption shield hearts
        int abs = Mth.ceil(mc.player.getAbsorptionAmount());
        if (abs > 0) {
            String absText = "+" + abs;
            int absW = mc.font.width(absText);
            gg.blitSprite(Gui.HeartType.ABSORBING.getSprite(hardcore, false, false), leftCursor - 9, y, 9, 9);
            gg.drawString(mc.font, absText, leftCursor - 10 - absW, y + 1, 0xFFFFE066, true);
        }

        RenderSystem.disableBlend();
        mc.gui.leftHeight += 10;
    }

    private static Gui.HeartType resolveHeartType(Player player) {
        if (player.hasEffect(MobEffects.POISON)) {
            return Gui.HeartType.POISIONED;
        }
        if (player.hasEffect(MobEffects.WITHER)) {
            return Gui.HeartType.WITHERED;
        }
        if (player.isFullyFrozen()) {
            return Gui.HeartType.FROZEN;
        }
        return Gui.HeartType.NORMAL;
    }

    private static void drawMiniBadge(GuiGraphics gg, Font font, int x, int y, String text, int textCol) {
        int w = font.width(text) + 6;
        gg.fill(x, y, x + w, y + 10, 0x55080C10);
        gg.drawString(font, text, x + 3, y + 1, textCol, true);
    }
}
