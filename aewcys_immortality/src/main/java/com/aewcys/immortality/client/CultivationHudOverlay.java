package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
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

    private static final int ORB_GRID = 44;
    private static DynamicTexture orbTexture;
    private static ResourceLocation orbTextureId;
    private static float smoothedQiRatio = -1.0f;
    private static float trailingQiRatio = -1.0f;
    private static long lastOrbFrameNs = 0L;
    private static boolean clientFlightLocked = false;

    public static void resetOrbSmoothing() {
        smoothedQiRatio = -1.0f;
        trailingQiRatio = -1.0f;
        lastOrbFrameNs = 0L;
        clientFlightLocked = false;
    }

    public static boolean isClientFlightLocked(Player player) {
        if (player == null || player.isCreative() || player.isSpectator()) {
            return false;
        }
        PlayerCultivationData data = ClientCultivationCache.get();
        if (!data.canCultivate() || data.realm().level() < 2) {
            return false;
        }
        double maxQi = CultivationLogic.getMaxSpiritEnergy(player);
        double relaunchThreshold = Math.max(FlightHandler.RELAUNCH_SPIRIT_MIN,
                maxQi * FlightHandler.RELAUNCH_SPIRIT_FRACTION);
        if (data.spiritEnergy() <= 0.5) {
            clientFlightLocked = true;
        } else if (data.spiritEnergy() >= relaunchThreshold) {
            clientFlightLocked = false;
        }
        return clientFlightLocked || (!player.getAbilities().mayfly && data.spiritEnergy() < relaunchThreshold);
    }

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
     * Renders the procedural glazed jade-glass Spirit Orb (2x sub-pixel scanlines inside 22x22 GUI px)
     * with animated dual-layer liquid waves, trailing pale-cyan drain veil, specular glass arc,
     * and a 10% amber relaunch threshold tick line + dim breathing pulse while flight-locked.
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
        int orbSize = 22;
        int orbX = cx - orbSize / 2;
        int orbY = foodTopY - 8;

        double maxQi = Math.max(1.0, CultivationLogic.getMaxSpiritEnergy(mc.player));
        float qiRatio = (float) Mth.clamp(data.spiritEnergy() / maxQi, 0.0, 1.0);
        float thresholdRatio = (float) Mth.clamp(
                Math.max(FlightHandler.RELAUNCH_SPIRIT_MIN, maxQi * FlightHandler.RELAUNCH_SPIRIT_FRACTION) / maxQi,
                0.0, 1.0);
        boolean locked = isClientFlightLocked(mc.player);

        long nowNs = System.nanoTime();
        float dt = lastOrbFrameNs == 0L ? 0.016f : Mth.clamp((nowNs - lastOrbFrameNs) / 1.0e9f, 0.0f, 0.1f);
        lastOrbFrameNs = nowNs;

        if (smoothedQiRatio < 0.0f) {
            smoothedQiRatio = qiRatio;
            trailingQiRatio = qiRatio;
        } else {
            float smoothAlpha = 1.0f - (float) Math.exp(-dt * 12.0f);
            smoothedQiRatio += (qiRatio - smoothedQiRatio) * smoothAlpha;
            if (qiRatio >= trailingQiRatio - 0.001f) {
                trailingQiRatio = smoothedQiRatio;
            } else {
                float trailAlpha = 1.0f - (float) Math.exp(-dt * 2.6f);
                trailingQiRatio += (smoothedQiRatio - trailingQiRatio) * trailAlpha;
                if (trailingQiRatio < smoothedQiRatio) {
                    trailingQiRatio = smoothedQiRatio;
                }
            }
        }

        double animSec = (nowNs % 600_000_000_000L) / 1.0e9;
        float lockPulse = locked ? (0.5f + 0.5f * (float) Math.sin(animSec * 4.4)) : 0.0f;

        // Render into a single reusable 44x44 DynamicTexture (2x sub-pixel resolution for 22x22 GUI orb)
        // so smooth curves, waves, and specular arcs cost 1 textured quad instead of ~1500 fill calls.
        final int grid = ORB_GRID;
        if (orbTexture == null) {
            orbTexture = new DynamicTexture(grid, grid, true);
            orbTexture.setFilter(true, false);
            orbTextureId = mc.getTextureManager().register("aewcys_spirit_orb", orbTexture);
        }
        NativeImage img = orbTexture.getPixels();
        if (img == null) {
            return;
        }

        final float center = grid * 0.5f;
        final float rOut = 21.0f;
        final float rRimInner = 18.6f;
        final float rIn = 17.4f;
        final float innerTop = center - rIn;
        final float innerBot = center + rIn;
        final float innerH = innerBot - innerTop;

        float mainSurfaceBaseY = innerBot - innerH * smoothedQiRatio;
        float trailSurfaceY = innerBot - innerH * trailingQiRatio;
        float thresholdY = innerBot - innerH * thresholdRatio;
        float waveDamp = (float) Math.sin(Mth.clamp(smoothedQiRatio, 0.0f, 1.0f) * Math.PI);
        boolean showFullThreshold = data.realm().level() >= 2 && (locked || smoothedQiRatio < thresholdRatio + 0.14f);

        // Precompute subtle animated waves across X
        float[] frontWaveY = new float[grid];
        float[] backWaveY = new float[grid];
        for (int px = 0; px < grid; px++) {
            float w1 = (float) Math.sin(px * 0.25 + animSec * 2.9) * 1.15f
                    + (float) Math.sin(px * 0.46 - animSec * 1.8) * 0.42f;
            float w2 = (float) Math.sin(px * 0.21 - animSec * 2.1 + 1.9) * 1.0f;
            frontWaveY[px] = mainSurfaceBaseY + w1 * waveDamp;
            backWaveY[px] = mainSurfaceBaseY + w2 * waveDamp - 0.55f * waveDamp;
        }

        for (int py = 0; py < grid; py++) {
            float dy = (py + 0.5f) - center;
            float dy2 = dy * dy;
            float sDy = (py + 0.5f) - (center + 1.5f);
            for (int px = 0; px < grid; px++) {
                float dx = (px + 0.5f) - center;
                float dist = (float) Math.sqrt(dx * dx + dy2);
                if (dist > rOut + 0.6f) {
                    float sDist = (float) Math.sqrt(dx * dx + sDy * sDy);
                    img.setPixelRGBA(px, py, sDist <= rOut ? argbToAbgr(0x2E04070A) : 0);
                    continue;
                }

                int pixel;
                // 1) Outer bronze-gold bezel (pulses dim amber when flight-locked)
                if (dist >= rRimInner) {
                    float edgeAlpha = Mth.clamp(rOut + 0.6f - dist, 0.0f, 1.0f);
                    float light = Mth.clamp((-dx * 0.55f - dy * 0.82f) / rOut * 0.5f + 0.52f, 0.0f, 1.0f);
                    int col;
                    if (locked) {
                        int rimBase = blendArgb(0xFF7B4A1B, 0xFFFFC14D, 0.35f + lockPulse * 0.60f);
                        col = blendArgb(0xFF472710, rimBase, 0.45f + light * 0.55f);
                    } else {
                        col = blendArgb(0xFF5A4019, 0xFFF2D27E, light);
                    }
                    int a = Math.round(edgeAlpha * 255.0f);
                    pixel = (a << 24) | (col & 0x00FFFFFF);
                } else if (dist >= rIn) {
                    // 2) Thin dark inner recess groove separating bezel and jade glass
                    pixel = locked
                            ? blendArgb(0xFF28180C, 0xFF5E3914, lockPulse * 0.6f)
                            : 0xEE141E22;
                } else {
                    // 3) Interior glazed jade cavity
                    float normY = Mth.clamp((py + 0.5f - innerTop) / innerH, 0.0f, 1.0f);
                    int bgTop = locked ? 0xE6221912 : 0xE00E1F25;
                    int bgBot = locked ? 0xF0140E0A : 0xF0081116;
                    pixel = blendArgb(bgTop, bgBot, normY);

                    float fy = py + 0.5f;
                    // 4) Soft trailing pale-cyan veil showing recent Spirit Energy drain
                    if (trailingQiRatio > smoothedQiRatio + 0.004f
                            && fy >= trailSurfaceY && fy < frontWaveY[px]) {
                        int trailCol = locked ? 0xFFE5A24C : 0xFF8BEFFF;
                        float trailFade = Mth.clamp((fy - trailSurfaceY) / Math.max(1.5f, frontWaveY[px] - trailSurfaceY), 0.15f, 1.0f);
                        pixel = blendArgb(pixel, trailCol, 0.34f * trailFade);
                    }

                    // 5) Dual-layer animated liquid fill
                    if (fy >= backWaveY[px] && fy < frontWaveY[px] && smoothedQiRatio > 0.004f) {
                        int backCol = locked ? 0xFF6B4C26 : 0xFF176B84;
                        pixel = blendArgb(pixel, backCol, 0.85f);
                    }
                    if (fy >= frontWaveY[px] && smoothedQiRatio > 0.004f) {
                        float depth = Mth.clamp((fy - frontWaveY[px]) / Math.max(2.0f, innerBot - frontWaveY[px]), 0.0f, 1.0f);
                        int surfCol = locked ? 0xFFF2B652 : 0xFF91F6FF;
                        int midCol = locked ? 0xFF9E6B2C : 0xFF2EBEE0;
                        int deepCol = locked ? 0xFF47331B : 0xFF105A80;
                        int liqCol = depth < 0.18f
                                ? blendArgb(surfCol, midCol, depth / 0.18f)
                                : blendArgb(midCol, deepCol, (depth - 0.18f) / 0.82f);
                        if (fy - frontWaveY[px] <= 1.45f) {
                            liqCol = blendArgb(liqCol, locked ? 0xFFFFDF94 : 0xFFE2FEFF, 0.62f);
                        }
                        float edgeShade = Mth.clamp((rIn - dist) / 4.2f, 0.0f, 1.0f);
                        liqCol = blendArgb(0xFF0A2230, liqCol, 0.58f + edgeShade * 0.42f);
                        pixel = blendArgb(pixel, liqCol, 0.94f);
                    }

                    // 6) Crisp 10% amber relaunch threshold tick line (full hairline when low/locked, side ticks always)
                    if (data.realm().level() >= 2 && Math.abs(fy - thresholdY) <= 0.68f) {
                        boolean nearRim = Math.abs(dx) >= rIn - 5.2f;
                        if (showFullThreshold || nearRim) {
                            int tickCol = locked
                                    ? blendArgb(0xFFE08B2B, 0xFFFFE082, 0.45f + lockPulse * 0.55f)
                                    : 0xFFF0B84C;
                            float tickAlpha = showFullThreshold ? (locked ? 0.90f : 0.62f) : 0.45f;
                            pixel = blendArgb(pixel, tickCol, tickAlpha);
                        }
                    }

                    // 7) Upper-left curved specular glass highlight
                    float sdx = dx + 6.6f;
                    float sdy = dy + 7.2f;
                    float sDist = (float) Math.sqrt(sdx * sdx * 0.72f + sdy * sdy * 1.15f);
                    if (sDist < 5.6f && dx < -1.0f && dy < -1.0f) {
                        float spec = Mth.clamp(1.0f - sDist / 5.6f, 0.0f, 1.0f);
                        pixel = blendArgb(pixel, 0xFFFFFFFF, spec * spec * 0.58f);
                    }
                    float gdx = dx + 9.2f;
                    float gdy = dy + 3.0f;
                    if (gdx * gdx + gdy * gdy < 2.2f) {
                        pixel = blendArgb(pixel, 0xFFFFFFFF, 0.42f);
                    }

                    // 8) Subtle bottom-right caustic bounce arc
                    if (dist > rIn - 3.6f && dx > 1.5f && dy > 2.5f) {
                        float bounce = Mth.clamp((dist - (rIn - 3.6f)) / 3.6f, 0.0f, 1.0f) * 0.24f;
                        pixel = blendArgb(pixel, locked ? 0xFFFFB84D : 0xFF8EF0FF, bounce);
                    }
                }
                img.setPixelRGBA(px, py, argbToAbgr(pixel));
            }
        }

        // Four subtle antique-gold cardinal clasps on bezel
        int claspAbgr = argbToAbgr(locked ? blendArgb(0xFFB56C22, 0xFFFFDC85, lockPulse) : 0xFFFFEAB0);
        for (int cy = 1; cy < 3; cy++) {
            for (int cpx = 21; cpx < 23; cpx++) {
                img.setPixelRGBA(cpx, cy, claspAbgr);
                img.setPixelRGBA(cpx, grid - 1 - cy, claspAbgr);
                img.setPixelRGBA(cy, cpx, claspAbgr);
                img.setPixelRGBA(grid - 1 - cy, cpx, claspAbgr);
            }
        }

        orbTexture.upload();
        RenderSystem.enableBlend();
        gg.blit(orbTextureId, orbX, orbY, orbSize, orbSize, 0, 0, grid, grid, grid, grid);
        RenderSystem.disableBlend();
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00)
                | ((argb & 0x00FF0000) >>> 16)
                | ((argb & 0x000000FF) << 16);
    }

    private static int blendArgb(int c1, int c2, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int a1 = (c1 >>> 24) & 0xFF;
        int r1 = (c1 >>> 16) & 0xFF;
        int g1 = (c1 >>> 8) & 0xFF;
        int b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF;
        int r2 = (c2 >>> 16) & 0xFF;
        int g2 = (c2 >>> 8) & 0xFF;
        int b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * k);
        int r = Math.round(r1 + (r2 - r1) * k);
        int g = Math.round(g1 + (g2 - g1) * k);
        int b = Math.round(b1 + (b2 - b1) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * Replaces vanilla hearts with a crisp Xianxia long crimson-jade HP bar + numeric readout
     * (e.g. 2680/3200), keeping armor/air cleanly aligned above it even beyond 1,024 HP.
     */
    public static void renderStackedHealthBar(GuiGraphics gg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        int cx = gg.guiWidth() / 2;
        int h = gg.guiHeight();
        int x = cx - 91;
        int y = h - mc.gui.leftHeight;
        boolean hasOrb = ClientCultivationCache.get().canCultivate();
        int barW = hasOrb ? 75 : 81;
        int barH = 9;

        int hp = Math.max(0, (int) Math.ceil(mc.player.getHealth()));
        int maxHp = Math.max(1, (int) Math.ceil(mc.player.getMaxHealth()));
        float ratio = Mth.clamp(hp / (float) maxHp, 0.0f, 1.0f);

        boolean poisoned = mc.player.hasEffect(MobEffects.POISON);
        boolean withered = mc.player.hasEffect(MobEffects.WITHER);
        boolean frozen = mc.player.isFullyFrozen();

        int fillTop = withered ? 0xFF4A4448 : (poisoned ? 0xFF6BA832 : (frozen ? 0xFF4FAFE8 : 0xFFD93B3B));
        int fillBot = withered ? 0xFF201B1E : (poisoned ? 0xFF396116 : (frozen ? 0xFF235A8C : 0xFF8A1822));
        int borderCol = ratio < 0.25f ? 0xFFFF9666 : 0xFFD9A642;

        // Dark jade-slate trough
        gg.fill(x, y, x + barW, y + barH, 0xE6111618);
        int fillW = Math.round((barW - 2) * ratio);
        if (fillW > 0) {
            gg.fillGradient(x + 1, y + 1, x + 1 + fillW, y + barH - 1, fillTop, fillBot);
            // Crisp specular top sheen
            gg.fill(x + 1, y + 1, x + 1 + fillW, y + 2, 0x38FFFFFF);
        }

        // Golden absorption shield ribbon along bottom 2px inside the bar
        int abs = Mth.ceil(mc.player.getAbsorptionAmount());
        if (abs > 0) {
            float absRatio = Mth.clamp(abs / (float) Math.max(20, maxHp), 0.0f, 1.0f);
            int absW = Math.max(3, Math.round((barW - 2) * absRatio));
            gg.fill(x + 1, y + barH - 3, x + 1 + absW, y + barH - 1, 0xFFEAC84B);
        }

        // Frame border
        gg.fill(x, y, x + barW, y + 1, borderCol);
        gg.fill(x, y + barH - 1, x + barW, y + barH, 0xFF5A441E);
        gg.fill(x, y, x + 1, y + barH, borderCol);
        gg.fill(x + barW - 1, y, x + barW, y + barH, borderCol);

        // Crisp centered numeric readout (compact font scale so 3200/3200 fits cleanly inside the bar)
        String numText = abs > 0 ? (hp + "/" + maxHp + " +" + abs) : (hp + "/" + maxHp);
        int rawW = mc.font.width(numText);
        float scale = Math.min(0.80f, (barW - 6.0f) / Math.max(1.0f, rawW));
        gg.pose().pushPose();
        gg.pose().translate(x + barW * 0.5f, y + barH * 0.5f + 0.5f, 0.0f);
        gg.pose().scale(scale, scale, 1.0f);
        gg.drawString(mc.font, numText, -rawW / 2, -4, 0xFFFFF8EB, true);
        gg.pose().popPose();

        mc.gui.leftHeight += 10;
    }

    /**
     * Replaces vanilla food drumsticks with a matching bronze-gold amber food bar + numeric readout
     * and pale-gold bottom saturation ribbon, keeping a 5px breathing gap around the center Spirit Orb.
     */
    public static void renderFoodBar(GuiGraphics gg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        int cx = gg.guiWidth() / 2;
        int h = gg.guiHeight();
        boolean hasOrb = ClientCultivationCache.get().canCultivate();
        int barW = hasOrb ? 75 : 81;
        int barH = 9;
        int x = cx + 91 - barW;
        int y = h - mc.gui.rightHeight;

        int food = Mth.clamp(mc.player.getFoodData().getFoodLevel(), 0, 20);
        float sat = Mth.clamp(mc.player.getFoodData().getSaturationLevel(), 0.0f, 20.0f);
        boolean bigu = ClientCultivationCache.get().realm().level() >= 2;
        float ratio = bigu ? 1.0f : (food / 20.0f);
        boolean hungry = !bigu && mc.player.hasEffect(MobEffects.HUNGER);

        int fillTop = bigu ? 0xFF39A383 : (hungry ? 0xFF7CA038 : 0xFFE69B3A);
        int fillBot = bigu ? 0xFF1A5E4A : (hungry ? 0xFF42591C : 0xFF9C5418);
        int borderCol = (!bigu && food <= 6) ? 0xFFFF9666 : 0xFFD9A642;

        // Dark jade-slate trough
        gg.fill(x, y, x + barW, y + barH, 0xE6111618);
        int fillW = Math.round((barW - 2) * ratio);
        if (fillW > 0) {
            gg.fillGradient(x + 1, y + 1, x + 1 + fillW, y + barH - 1, fillTop, fillBot);
            gg.fill(x + 1, y + 1, x + 1 + fillW, y + 2, 0x38FFFFFF);
        }

        // Pale-gold saturation buffer ribbon along bottom 2px inside the bar (only pre-Bigu)
        if (!bigu && sat > 0.0f) {
            float satRatio = Mth.clamp(sat / 20.0f, 0.0f, 1.0f);
            int satW = Math.max(3, Math.round((barW - 2) * satRatio));
            gg.fill(x + 1, y + barH - 3, x + 1 + satW, y + barH - 1, 0xFFF5DE7A);
        }

        // Frame border
        gg.fill(x, y, x + barW, y + 1, borderCol);
        gg.fill(x, y + barH - 1, x + barW, y + barH, 0xFF5A441E);
        gg.fill(x, y, x + 1, y + barH, borderCol);
        gg.fill(x + barW - 1, y, x + barW, y + barH, borderCol);

        // Crisp centered readout matching the HP bar (辟谷 at Foundation+, food/20 before)
        String numText = bigu ? "辟谷" : (food + "/20");
        int rawW = mc.font.width(numText);
        float scale = Math.min(0.80f, (barW - 6.0f) / Math.max(1.0f, rawW));
        gg.pose().pushPose();
        gg.pose().translate(x + barW * 0.5f, y + barH * 0.5f + 0.5f, 0.0f);
        gg.pose().scale(scale, scale, 1.0f);
        gg.drawString(mc.font, numText, -rawW / 2, -4, 0xFFFFF8EB, true);
        gg.pose().popPose();

        mc.gui.rightHeight += 10;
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
