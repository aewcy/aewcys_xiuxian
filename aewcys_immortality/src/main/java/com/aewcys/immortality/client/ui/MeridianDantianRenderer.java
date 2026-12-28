package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.render.PixelSphereRenderer;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders the calm cross-legged Daoist cultivator portrait over a pluggable identity ink-wash backdrop,
 * with a perspective meditation cushion shadow (no flat saucer circle), aligned seated meridian lines,
 * a smooth 128x128 procedural Dantian aura/core across every realm, and a true skin-only miniature
 * cross-legged Nascent Soul (no armor, no held items) for Realm 4+.
 */
public final class MeridianDantianRenderer {
    private static final ResourceLocation DEFAULT_PORTRAIT_BG = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/portrait_bg_default.png");

    private static final int DANTIAN_TEX_SIZE = 96;
    private static final ThreadLocal<Boolean> RENDERING_PORTRAIT = ThreadLocal.withInitial(() -> false);

    private static DynamicTexture dantianTexture;
    private static ResourceLocation dantianTextureId;
    private static PlayerModel<AbstractClientPlayer> classicSoulModel;
    private static PlayerModel<AbstractClientPlayer> slimSoulModel;

    private MeridianDantianRenderer() {
    }

    public static boolean isRenderingPortrait() {
        return RENDERING_PORTRAIT.get();
    }

    /**
     * Pluggable backdrop resolver so future Identity systems can swap in identity-specific ink silhouettes
     * simply by registering portrait_bg_<identity>.png without rewriting UI layout code.
     */
    public static ResourceLocation resolvePortraitBackground(PlayerCultivationData data) {
        return DEFAULT_PORTRAIT_BG;
    }

    public static void renderHeroStage(GuiGraphics gg, Font font, int stageX, int stageY, int stageW, int stageH,
                                       PlayerCultivationData data, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int cx = stageX + stageW / 2;

        // 1) Pluggable serene ink-wash mountain/pagoda/mist backdrop (no colliding human silhouette!)
        ResourceLocation bgTex = resolvePortraitBackground(data);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.blit(bgTex, stageX + 2, stageY + 2, stageW - 4, stageH - 4, 0, 0, 384, 576, 384, 576);
        gg.flush();
        RenderSystem.disableBlend();

        // Compute scale & anchor for SEATED cross-legged posture (hips sit ~0.64 * scale above entity origin)
        int entityScale = Mth.clamp(Math.round(Math.min(stageH * 0.50f, stageW * 0.58f)), 40, 82);
        int cushionY = stageY + Math.round(stageH * 0.77f);
        int renderAnchorY = cushionY + Math.round(entityScale * 0.66f);

        // 2) Perspective-flattened warm Putuan cushion + soft grounded shadow (replaces flat vertical disc!)
        drawCushionAndSeatedPlayer(gg, mc, cx, cushionY, entityScale, stageX + 4, stageY + 4, stageW - 8, stageH - 26);

        // 4) Anatomical meridian points aligned to SEATED posture (no hanging straight standing legs)
        double timeSec = (System.nanoTime() % 600_000_000_000L) / 1.0e9;
        float pulseSpeed = data.meditating() ? 3.2f : 1.55f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * pulseSpeed);
        int realm = data.realm().level();

        int browY = renderAnchorY - Math.round(entityScale * 1.58f);     // 上丹田 / 泥丸宫
        int neckY = renderAnchorY - Math.round(entityScale * 1.37f);
        int chestY = renderAnchorY - Math.round(entityScale * 1.15f);    // 膻中
        int dantianY = renderAnchorY - Math.round(entityScale * 0.90f);  // 下丹田 (lower abdomen)
        int shoulderX = Math.round(entityScale * 0.28f);
        int shoulderY = renderAnchorY - Math.round(entityScale * 1.30f);
        int kneeX = Math.round(entityScale * 0.34f);
        int kneeY = renderAnchorY - Math.round(entityScale * 0.72f);
        int baseY = renderAnchorY - Math.round(entityScale * 0.66f);     // 会阴

        gg.pose().pushPose();
        gg.pose().translate(0.0f, 0.0f, 180.0f);
        gg.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        int veinCol = meridianColor(data, pulse);
        int veinGlow = (veinCol & 0x00FFFFFF) | 0x1E000000;

        // Whisper-soft meridian flow strictly BELOW the face (never slashes a green line across eyes/nose!)
        drawVein(gg, cx, neckY + 2, cx, dantianY - 12, veinGlow, veinGlow);
        drawVein(gg, cx - 2, neckY + 3, cx - shoulderX + 2, shoulderY + 4, veinGlow, veinGlow);
        drawVein(gg, cx + 2, neckY + 3, cx + shoulderX - 2, shoulderY + 4, veinGlow, veinGlow);
        gg.flush();

        if (data.rootTested()) {
            float cycle = (float) ((timeSec * (data.meditating() ? 0.55 : 0.24)) % 1.0);
            int qy = Math.round(Mth.lerp(cycle, baseY - 2, neckY + 4));
            drawSoftDot(gg, cx, qy, 1, (veinCol & 0x00FFFFFF) | 0x99000000);
            drawSoftDot(gg, cx, chestY, 1, veinGlow);
            gg.flush();
        }

        // Deity Transform+ (Realm >= 5): Luminous ascending link from Dantian to Brow / Spirit Altar (泥丸宫)
        if (realm >= 5) {
            int spiritCol = realm >= 7 ? 0xCCFCE494 : (realm >= 6 ? 0xBBF5C85E : 0xBB9BF0FF);
            drawLine(gg, cx, dantianY - 12, cx, browY + 2, spiritCol);
            drawSoftDot(gg, cx, browY, Math.round(2 + pulse * 1.2f), (spiritCol & 0x00FFFFFF) | 0x55000000);
            drawSoftDot(gg, cx, browY, 1, 0xFFFFF8DC);
            gg.flush();
        }

        // 5) Smooth 96x96 procedural Dantian aura, vortex, Dao base, Golden Core, lotus & Dao wheels.
        //    CRITICAL: flush previous fills and FORCE enableBlend() right before blit so soft alpha NEVER turns solid!
        int coreDrawSize = Mth.clamp(Math.round(entityScale * (realm >= 4 ? 0.62f : 0.58f)), 28, 50);
        renderDantianTexture(mc, data, timeSec, pulse);
        gg.flush();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        gg.blit(dantianTextureId, cx - coreDrawSize / 2, dantianY - coreDrawSize / 2,
                coreDrawSize, coreDrawSize, 0, 0, DANTIAN_TEX_SIZE, DANTIAN_TEX_SIZE, DANTIAN_TEX_SIZE, DANTIAN_TEX_SIZE);
        gg.flush();

        RenderSystem.disableBlend();
        gg.pose().popPose();

        // 6) Realm 4+ (元婴及以上): Render REAL player skin miniature (skin-only, NO armor, NO held items!)
        //    with articulated two-segment lotus legs sitting atop the soft warm lotus inside the Dantian!
        if (realm >= 4 && mc.player != null) {
            float bob = (float) Math.sin(timeSec * (data.meditating() ? 2.6 : 1.7)) * 1.1f;
            float miniScale = Mth.clamp(entityScale * 0.21f, 9.5f, 15.0f);
            float miniAnchorY = dantianY + miniScale * 0.88f + bob;
            renderNascentSoulMiniature(gg, mc, mc.player, cx, miniAnchorY, miniScale, timeSec);
        }

        // 7) Clean Dantian caption seal at bottom (never overlaps cushion)
        Component stageTag = buildDantianLabel(data);
        int tw = font.width(stageTag);
        int tagY = stageY + stageH - 18;
        gg.pose().pushPose();
        gg.pose().translate(0.0f, 0.0f, 380.0f);
        gg.fill(cx - tw / 2 - 8, tagY, cx + tw / 2 + 8, tagY + 14, 0xECFAF4E6);
        XianxiaWidgets.drawBorder(gg, cx - tw / 2 - 8, tagY, tw + 16, 14, XianxiaWidgets.PAPER_BORDER);
        gg.drawString(font, stageTag, cx - tw / 2, tagY + 3, XianxiaWidgets.INK_DARK, false);

        // Hover Dantian tooltip
        int dx = mouseX - cx;
        int dy = mouseY - dantianY;
        int hitR = Math.max(18, coreDrawSize / 2);
        if (dx * dx + dy * dy <= hitR * hitR) {
            gg.renderComponentTooltip(font, buildDantianTooltip(data), mouseX, mouseY);
        }
        gg.pose().popPose();
    }

    /**
     * Reusable compact seated cultivator preview (no held tool, no Dantian overlay) for the Artifact Loadout tab.
     */
    public static void renderCompactSeatedPortrait(GuiGraphics gg, int boxX, int boxY, int boxW, int boxH,
                                                   PlayerCultivationData data) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation bgTex = resolvePortraitBackground(data);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.blit(bgTex, boxX + 1, boxY + 1, boxW - 2, boxH - 2, 0, 0, 384, 576, 384, 576);
        gg.flush();
        RenderSystem.disableBlend();

        int cx = boxX + boxW / 2;
        int entityScale = Mth.clamp(Math.round(Math.min(boxH * 0.49f, boxW * 0.56f)), 24, 52);
        int cushionY = boxY + Math.round(boxH * 0.80f);
        drawCushionAndSeatedPlayer(gg, mc, cx, cushionY, entityScale, boxX + 2, boxY + 2, boxW - 4, boxH - 4);
    }

    private static void drawCushionAndSeatedPlayer(GuiGraphics gg, Minecraft mc, int cx, int cushionY,
                                                   int entityScale, int clipX, int clipY, int clipW, int clipH) {
        int renderAnchorY = cushionY + Math.round(entityScale * 0.66f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int rxOuter = Math.round(entityScale * 0.68f);
        int ryOuter = Math.max(4, Math.round(entityScale * 0.19f));
        drawEllipse(gg, cx, cushionY + 4, rxOuter + 3, ryOuter + 2, 0x22382D1F);
        drawEllipse(gg, cx, cushionY + 2, rxOuter, ryOuter, 0xB89A7440);
        drawEllipse(gg, cx, cushionY, Math.max(6, rxOuter - 3), Math.max(3, ryOuter - 2), 0xCCB68E54);
        drawEllipse(gg, cx, cushionY - 1, Math.max(4, Math.round(rxOuter * 0.62f)),
                Math.max(2, Math.round(ryOuter * 0.56f)), 0x44FAF0D8);
        gg.flush();
        RenderSystem.disableBlend();

        if (mc.player != null) {
            RENDERING_PORTRAIT.set(true);
            float savedYBodyRot = mc.player.yBodyRot;
            float savedYBodyRotO = mc.player.yBodyRotO;
            float savedYHeadRot = mc.player.yHeadRot;
            float savedYHeadRotO = mc.player.yHeadRotO;
            float savedXRot = mc.player.getXRot();
            float savedXRotO = mc.player.xRotO;
            try {
                mc.player.yBodyRot = 180.0f;
                mc.player.yBodyRotO = 180.0f;
                mc.player.yHeadRot = 180.0f;
                mc.player.yHeadRotO = 180.0f;
                mc.player.setXRot(0.0f);
                mc.player.xRotO = 0.0f;

                Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
                gg.enableScissor(clipX, clipY, clipX + clipW, clipY + clipH);
                InventoryScreen.renderEntityInInventory(
                        gg,
                        (float) cx,
                        (float) renderAnchorY,
                        (float) entityScale,
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        pose,
                        null,
                        mc.player
                );
                gg.disableScissor();
            } finally {
                mc.player.yBodyRot = savedYBodyRot;
                mc.player.yBodyRotO = savedYBodyRotO;
                mc.player.yHeadRot = savedYHeadRot;
                mc.player.yHeadRotO = savedYHeadRotO;
                mc.player.setXRot(savedXRot);
                mc.player.xRotO = savedXRotO;
                SeatedLotusModelHelper.setSuppressArmorLegs(false);
                RENDERING_PORTRAIT.set(false);
            }
        }
    }

    /**
     * Renders the player's own skin texture ONLY onto a cached PlayerModel in calm cross-legged lotus pose.
     * Guarantees zero armor, zero weapons/tools, zero capes, and zero mutation of mc.player.
     */
    private static void renderNascentSoulMiniature(GuiGraphics gg, Minecraft mc, AbstractClientPlayer player,
                                                   float cx, float miniAnchorY, float miniScale, double timeSec) {
        boolean isSlim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        if (isSlim) {
            if (slimSoulModel == null) {
                slimSoulModel = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
            }
        } else {
            if (classicSoulModel == null) {
                classicSoulModel = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            }
        }
        PlayerModel<AbstractClientPlayer> model = isSlim ? slimSoulModel : classicSoulModel;
        model.young = false;
        model.crouching = false;

        float breathe = (float) Math.sin(timeSec * 2.2) * 0.022f;
        model.head.setRotation(0.05f + breathe * 0.4f, 0.0f, 0.0f);
        model.body.setRotation(0.03f, 0.0f, 0.0f);
        model.rightArm.setRotation(-0.68f + breathe, -0.32f, 0.14f);
        model.leftArm.setRotation(-0.68f + breathe, 0.32f, -0.14f);
        model.rightLeg.visible = false;
        model.leftLeg.visible = false;
        model.rightPants.visible = false;
        model.leftPants.visible = false;

        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);

        model.hat.visible = player.isModelPartShown(PlayerModelPart.HAT);
        model.jacket.visible = player.isModelPartShown(PlayerModelPart.JACKET);
        model.leftSleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        model.rightSleeve.visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);

        PoseStack poseStack = gg.pose();
        poseStack.pushPose();
        // Place cleanly in front of the Dantian lotus/halo (z=260), well behind tooltips (z=380+).
        // Negative Z scale flips PlayerModel's -Z front face directly toward the camera (+Z).
        poseStack.translate(cx, miniAnchorY, 260.0f);
        poseStack.scale(miniScale, miniScale, -miniScale);
        poseStack.mulPose(Axis.XP.rotationDegrees(10.0f));
        // PlayerModel local space has head at y=0 and feet at y=24 (1.5 units)
        poseStack.translate(0.0f, -1.5f, 0.0f);

        Lighting.setupForEntityInInventory();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderType rt = RenderType.entityTranslucent(player.getSkin().texture());
        VertexConsumer vc = gg.bufferSource().getBuffer(rt);
        // Subtle luminous ethereal tint (95% alpha, slight warm jade-ivory boost)
        model.renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xF2FFFDF6);
        SeatedLotusModelHelper.renderLotusLegs(player, poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xF2FFFDF6);
        gg.flush();
        RenderSystem.disableBlend();
        Lighting.setupFor3DItems();
        poseStack.popPose();
        // Restore leg visibility on shared cached model
        model.rightLeg.visible = true;
        model.leftLeg.visible = true;
        model.rightPants.visible = true;
        model.leftPants.visible = true;
    }

    private static void renderDantianTexture(Minecraft mc, PlayerCultivationData data, double timeSec, float pulse) {
        if (dantianTexture == null) {
            dantianTexture = new DynamicTexture(DANTIAN_TEX_SIZE, DANTIAN_TEX_SIZE, true);
            dantianTexture.setFilter(true, false);
            dantianTextureId = mc.getTextureManager().register("aewcys_dantian_core", dantianTexture);
        }
        NativeImage img = dantianTexture.getPixels();
        if (img == null) {
            return;
        }

        final int sz = DANTIAN_TEX_SIZE;
        final float s = sz / 128.0f;
        final float c = sz * 0.5f;
        final int realm = data.realm().level();
        final int sub = data.subStage();
        final boolean tested = data.rootTested();
        final int coreGrade = data.goldenCoreGrade();
        final FoundationGrade fGrade = data.foundationGrade();
        final RootAuraPalette rootPalette = buildRootAuraPalette(data);

        for (int py = 0; py < sz; py++) {
            for (int px = 0; px < sz; px++) {
                float dx = ((px + 0.5f) - c) / s;
                float dy = ((py + 0.5f) - c) / s;
                float dist = (float) Math.hypot(dx, dy);
                float angle = (float) Math.atan2(dy, dx);
                int out = 0;

                if (realm == 0) {
                    out = renderMortal(out, dist, angle, timeSec, pulse, tested, rootPalette);
                } else if (realm == 1) {
                    out = renderQiVortex(out, dist, angle, timeSec, pulse, sub, rootPalette);
                } else if (realm == 2) {
                    out = renderFoundationPool(out, dx, dy, dist, angle, timeSec, pulse, fGrade, rootPalette);
                } else if (realm == 3) {
                    out = renderGoldenCore(out, dx, dy, dist, angle, timeSec, pulse, coreGrade, rootPalette);
                } else {
                    out = renderNascentAura(out, dx, dy, dist, angle, timeSec, pulse, realm, rootPalette);
                }

                img.setPixelRGBA(px, py, argbToAbgr(out));
            }
        }
        dantianTexture.upload();
    }

    private record RootAuraPalette(int count, boolean primordial, int[] rgbPacked, float[] weightScale) {
        static final RootAuraPalette EMPTY = new RootAuraPalette(0, false, new int[0], new float[0]);
    }

    private static RootAuraPalette buildRootAuraPalette(PlayerCultivationData data) {
        if (!data.rootTested()) {
            return RootAuraPalette.EMPTY;
        }
        int[] weights = BodyElement.toArray(data.spiritRoots());
        BodyElement.RootClassification rc = data.rootClassification();
        int count = 0;
        int sumActive = 0;
        for (int i = 0; i < 5; i++) {
            if (weights[i] >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                count++;
                sumActive += weights[i];
            }
        }
        if (count == 0) {
            int dom = rc.dominant().index();
            float[] col = PixelSphereRenderer.ELEMENT_SOFT_RGB[dom];
            return new RootAuraPalette(1, false,
                    new int[]{packRgb(col[0], col[1], col[2])},
                    new float[]{1.0f});
        }
        int[] rgb = new int[count];
        float[] scales = new float[count];
        int k = 0;
        float evenShare = 1.0f / count;
        for (int i = 0; i < 5; i++) {
            if (weights[i] >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                float[] col = PixelSphereRenderer.ELEMENT_SOFT_RGB[i];
                rgb[k] = packRgb(col[0], col[1], col[2]);
                float share = weights[i] / (float) Math.max(1, sumActive);
                scales[k] = Mth.clamp(0.80f + 0.42f * (share / evenShare - 1.0f), 0.72f, 1.24f);
                k++;
            }
        }
        return new RootAuraPalette(count, rc.primordial(), rgb, scales);
    }

    private static int applyRootWisps(int out, float dist, float angle, double t, float spinSpeed,
                                      float rInner, float rOuter, float twistFactor, float maxAlpha,
                                      RootAuraPalette palette) {
        if (palette.count() == 0 || dist <= rInner || dist >= rOuter) {
            return out;
        }
        float rn = (dist - rInner) / Math.max(1.0f, rOuter - rInner);
        // Smooth bell curve fading gently to zero near inner core & outer rim
        float radialEnv = (float) Math.sin(rn * Math.PI);
        radialEnv = (float) Math.pow(Math.max(0.0f, radialEnv), 0.85);
        int n = palette.count();
        float sigma = switch (n) {
            case 1 -> 0.56f;
            case 2 -> 0.44f;
            case 3 -> 0.36f;
            case 4 -> 0.31f;
            default -> 0.26f; // Keeps 5-element wisps cleanly separated instead of muddying together
        };
        float invTwoSigmaSq = 1.0f / (2.0f * sigma * sigma);
        float primordialFade = palette.primordial() ? 0.82f : 1.0f;
        float basePhase = (float) (t * spinSpeed) - dist * twistFactor;

        if (n == 1) {
            int col = palette.rgbPacked()[0];
            int r = (col >>> 16) & 0xFF;
            int g = (col >>> 8) & 0xFF;
            int b = col & 0xFF;
            // Single root: 2 subtle concentric bands (richer outer tint, paler inner highlight)
            for (int arm = 0; arm < 2; arm++) {
                float armPhase = basePhase + arm * (float) Math.PI;
                float dA = wrapAngle(angle - armPhase);
                float angular = (float) Math.exp(-(dA * dA) * invTwoSigmaSq);
                float breathe = 0.88f + 0.12f * (float) Math.sin(t * 1.45 + arm * 1.8);
                int a = Math.round(radialEnv * angular * maxAlpha * (arm == 0 ? 1.0f : 0.72f) * breathe);
                if (a > 3) {
                    int sr = arm == 0 ? r : Math.min(255, Math.round(Mth.lerp(0.32f, r, 255.0f)));
                    int sg = arm == 0 ? g : Math.min(255, Math.round(Mth.lerp(0.32f, g, 255.0f)));
                    int sb = arm == 0 ? b : Math.min(255, Math.round(Mth.lerp(0.32f, b, 255.0f)));
                    out = blendOver(out, argb(a, sr, sg, sb));
                }
            }
            return out;
        }

        float step = (float) (Math.PI * 2.0 / n);
        for (int i = 0; i < n; i++) {
            float armPhase = basePhase + i * step;
            float dA = wrapAngle(angle - armPhase);
            if (Math.abs(dA) > sigma * 2.6f) {
                continue;
            }
            float angular = (float) Math.exp(-(dA * dA) * invTwoSigmaSq);
            float breathe = 0.84f + 0.16f * (float) Math.sin(t * 1.35 + i * 1.2566);
            int a = Math.round(radialEnv * angular * maxAlpha * palette.weightScale()[i] * primordialFade * breathe);
            if (a > 3) {
                int col = palette.rgbPacked()[i];
                out = blendOver(out, argb(a, (col >>> 16) & 0xFF, (col >>> 8) & 0xFF, col & 0xFF));
            }
        }
        return out;
    }

    private static int renderMortal(int out, float dist, float angle, double t, float pulse,
                                    boolean tested, RootAuraPalette palette) {
        if (!tested) {
            if (dist < 22.0f) {
                float g = 1.0f - dist / 22.0f;
                out = blendOver(out, argb(Math.round(g * g * 85), 0x8B, 0x80, 0x6E));
            }
            if (dist < 8.0f) {
                float a = Mth.clamp((8.0f - dist) / 3.0f, 0.0f, 1.0f);
                out = blendOver(out, argb(Math.round(a * 115), 0x6C, 0x66, 0x5C));
            }
            return out;
        }
        // Subtle wispy converging spiritual threads for awakened mortal (cyan core + whisper-soft root hints)
        float swirl = (float) Math.sin(angle * 3.0 + dist * 0.22 - t * 2.2) * 0.5f + 0.5f;
        if (dist < 38.0f) {
            float env = (1.0f - dist / 38.0f) * swirl * swirl;
            out = blendOver(out, argb(Math.round(env * 82), 0x5E, 0xD4, 0xC4));
        }
        out = applyRootWisps(out, dist, angle, t, 0.92f, 6.0f, 38.0f, 0.145f, 76.0f, palette);
        if (dist < 10.0f) {
            float g = 1.0f - dist / 10.0f;
            out = blendOver(out, argb(Math.round(g * (160 + pulse * 45)), 0xB8, 0xF8, 0xED));
        }
        return out;
    }

    private static int renderQiVortex(int out, float dist, float angle, double t, float pulse,
                                      int subStage, RootAuraPalette palette) {
        // Silky translucent swirling Qi mist base (cyan-white spiritual energy) with whisper-soft root wisps
        float speed = 1.6f + subStage * 0.55f;
        float rMax = 46.0f + subStage * 2.5f;
        if (dist < rMax) {
            float n = dist / rMax;
            float env = (float) Math.pow(1.0f - n, 1.45) * Mth.clamp(dist / 6.0f, 0.25f, 1.0f);
            float arm1 = (float) Math.sin(angle * 3.0 + dist * 0.22 - t * speed) * 0.5f + 0.5f;
            float arm2 = (float) Math.sin(angle * 2.0 - dist * 0.14 - t * speed * 0.62f) * 0.5f + 0.5f;
            float mist = env * (arm1 * arm1 * 0.70f + arm2 * 0.35f);
            out = blendOver(out, argb(Math.round(mist * (108 + subStage * 14)), 0x4E, 0xCE, 0xE4));
            out = blendOver(out, argb(Math.round(env * env * 44), 0x1E, 0x86, 0x9E));
        }
        // Subtle, delicately separated Spirit Root ribbons drifting inside the outer vortex mist
        out = applyRootWisps(out, dist, angle, t, speed * 0.42f, 8.5f, rMax - 1.5f, 0.140f, 84.0f + subStage * 6.0f, palette);
        // Soft pearl-white core glow
        if (dist < 16.0f) {
            float g = 1.0f - dist / 16.0f;
            out = blendOver(out, argb(Math.round(g * g * (188 + pulse * 30)), 0xEA, 0xFD, 0xFF));
        }
        return out;
    }

    private static int renderFoundationPool(int out, float dx, float dy, float dist, float angle,
                                            double t, float pulse, FoundationGrade fGrade,
                                            RootAuraPalette palette) {
        boolean heaven = fGrade == FoundationGrade.HEAVEN_DAO;
        boolean earth = fGrade == FoundationGrade.EARTH_DAO;
        int cr = heaven ? 0xF2 : (earth ? 0x3A : 0x5C);
        int cg = heaven ? 0xC4 : (earth ? 0xB8 : 0x9E);
        int cb = heaven ? 0x4E : (earth ? 0x88 : 0x7A);

        // Whisper-soft outer Spirit Root shimmer framing the Dao base pool
        out = applyRootWisps(out, dist, angle, t, 0.55f, 33.0f, 49.0f, 0.085f, 48.0f, palette);

        // Circular spirit liquid pool beneath Dao base
        float poolR = 38.0f;
        if (dist < poolR) {
            float wave = (float) Math.sin(dx * 0.19 + t * 2.6) * 1.4f + (float) Math.cos(dy * 0.25 - t * 2.0) * 0.9f;
            float liqTop = 2.0f + wave;
            if (dy >= liqTop) {
                float depth = Mth.clamp((dy - liqTop) / poolR, 0.0f, 1.0f);
                int r = Math.round(Mth.lerp(depth, cr, 0x0E));
                int g = Math.round(Mth.lerp(depth, cg, 0x4D));
                int b = Math.round(Mth.lerp(depth, cb, 0x52));
                out = blendOver(out, argb(208, r, g, b));
                if (dy - liqTop < 2.6f) {
                    out = blendOver(out, argb(190, 0xDD, 0xFF, 0xF4));
                }
            } else {
                float mist = (1.0f - dist / poolR) * 0.55f;
                out = blendOver(out, argb(Math.round(mist * (105 + pulse * 30)), cr, cg, cb));
            }
            float rim = Mth.clamp(1.0f - Math.abs(dist - (poolR - 1.5f)) / 2.2f, 0.0f, 1.0f);
            out = blendOver(out, argb(Math.round(rim * 185), cr, cg, cb));
        }

        // Layered Dao base jade platform / lotus altar rising from the liquid pool
        if (Math.abs(dy - 4.0f) < 6.0f && Math.abs(dx) < 22.0f) {
            float tx = Math.abs(dx) / 22.0f;
            float ty = Math.abs(dy - 4.0f) / 6.0f;
            if (ty + tx * 0.45f < 1.0f) {
                out = blendOver(out, argb(238, heaven ? 0xE8 : 0x4A, heaven ? 0xB8 : 0x9C, heaven ? 0x46 : 0x7A));
            }
        }
        if (heaven && dist < 44.0f) {
            float rays = (float) Math.pow(Math.max(0.0f, (float) Math.cos(angle * 6.0 - t * 0.9)), 6.0);
            out = blendOver(out, argb(Math.round(rays * (1.0f - dist / 44.0f) * 145), 0xFF, 0xE2, 0x80));
        }
        return out;
    }

    private static int renderGoldenCore(int out, float dx, float dy, float dist, float angle,
                                        double t, float pulse, int grade, RootAuraPalette palette) {
        int g = grade <= 0 ? 5 : Mth.clamp(grade, 1, 9);
        boolean highGrade = g <= 3;
        float coreR = 17.5f + (9 - g) * 0.7f;

        // Warm radiant solar halo + whisper-soft outer root aura wisps
        float auraR = 46.0f + pulse * 4.0f;
        if (dist < auraR) {
            float n = 1.0f - dist / auraR;
            out = blendOver(out, argb(Math.round(n * n * (highGrade ? 185 : 135)), 0xFF, 0xC6, 0x42));
            if (highGrade) {
                float outerViolet = (float) Math.pow(n, 1.3) * 0.5f;
                out = blendOver(out, argb(Math.round(outerViolet * 115), 0xC8, 0x72, 0xFF));
            }
        }
        out = applyRootWisps(out, dist, angle, t, 0.52f, coreR + 8.0f, 50.0f, 0.080f, 48.0f, palette);

        // Rotating Dao glyph rings orbiting the Golden Core
        float ringR = coreR + 10.5f;
        float ringBand = Mth.clamp(1.0f - Math.abs(dist - ringR) / 1.9f, 0.0f, 1.0f);
        if (ringBand > 0.0f) {
            float dash = (float) Math.sin(angle * 6.0 + t * 1.8) * 0.5f + 0.5f;
            if (dash > 0.25f) {
                out = blendOver(out, argb(Math.round(ringBand * 210), 0xFF, 0xDF, 0x78));
            }
        }
        if (highGrade) {
            float ringR2 = coreR + 16.5f;
            float ringBand2 = Mth.clamp(1.0f - Math.abs(dist - ringR2) / 1.5f, 0.0f, 1.0f);
            if (ringBand2 > 0.0f && Math.sin(angle * 4.0 - t * 1.3) > 0.0) {
                out = blendOver(out, argb(Math.round(ringBand2 * 165), 0xE2, 0x9C, 0xFF));
            }
        }

        // 3D sphere-lit Golden Core with subtle rotating meridian grain
        if (dist <= coreR) {
            float nx = dx / coreR;
            float ny = dy / coreR;
            float nz = (float) Math.sqrt(Math.max(0.0f, 1.0f - nx * nx - ny * ny));
            float diff = Mth.clamp(-nx * 0.45f - ny * 0.55f + nz * 0.72f, 0.0f, 1.0f);
            float spec = (float) Math.pow(Mth.clamp(-nx * 0.40f - ny * 0.48f + nz * 0.78f, 0.0f, 1.0f), 8.0);
            float rune = (float) Math.sin((angle + t * 0.8) * 4.0 + dist * 0.35) * 0.08f;
            float shade = Mth.clamp(diff + rune, 0.12f, 1.0f);

            int r = Math.round(Mth.lerp(shade, 0xB8, 0xFF));
            int gr = Math.round(Mth.lerp(shade, 0x62, 0xDF));
            int b = Math.round(Mth.lerp(shade, 0x10, 0x66));
            out = blendOver(out, argb(255, r, gr, b));
            if (spec > 0.05f) {
                out = blendOver(out, argb(Math.round(spec * 235), 0xFF, 0xFA, 0xE4));
            }
        }
        return out;
    }

    private static int renderNascentAura(int out, float dx, float dy, float dist, float angle,
                                         double t, float pulse, int realm, RootAuraPalette palette) {
        boolean deity = realm >= 5;
        boolean harmony = realm >= 6;
        boolean immortal = realm >= 7;

        // Delicate translucent spirit haze (NO opaque cream sticker covering chest or lotus!)
        int auraR = immortal ? 58 : (harmony ? 54 : 50);
        if (dist < auraR) {
            float n = 1.0f - dist / auraR;
            float falloff = (float) Math.pow(n, 2.35);
            int ar = immortal ? 0xFF : (harmony ? 0xF0 : 0xB8);
            int ag = immortal ? 0xDE : (harmony ? 0xCA : 0xEC);
            int ab = immortal ? 0x7A : (harmony ? 0x74 : 0xDC);
            out = blendOver(out, argb(Math.round(falloff * (54 + pulse * 18)), ar, ag, ab));
        }

        // Whisper-soft outer Spirit Root glow for Nascent/Deity (Harmony already shows 5 orbiting beads)
        if (!harmony) {
            out = applyRootWisps(out, dist, angle, t, 0.42f, 34.0f, auraR + 2.0f, 0.070f, 40.0f, palette);
        }

        // Whisper-thin hairline antique-gold ring enclosing the Dantian space
        float outerRing = immortal ? 51.0f : (harmony ? 47.0f : 44.0f);
        float rimBand = Mth.clamp(1.0f - Math.abs(dist - outerRing) / 1.5f, 0.0f, 1.0f);
        if (rimBand > 0.0f) {
            out = blendOver(out, argb(Math.round(rimBand * (68 + pulse * 22)), 0xE2, 0xC4, 0x76));
        }

        // Outer rotating Dao wheels for higher realms
        if (immortal) {
            float ray = (float) Math.pow(Math.max(0.0f, (float) Math.cos(angle * 9.0 + t * 0.7)), 8.0);
            if (dist > 24.0f && dist < 56.0f) {
                float env = 1.0f - Math.abs(dist - 40.0f) / 16.0f;
                out = blendOver(out, argb(Math.round(ray * env * 115), 0xFF, 0xE6, 0x92));
            }
        }
        if (harmony) {
            float band = Mth.clamp(1.0f - Math.abs(dist - 45.0f) / 1.7f, 0.0f, 1.0f);
            out = blendOver(out, argb(Math.round(band * 135), 0xE8, 0xC2, 0x62));
            int[] elemColors = {0xFFE8D590, 0xFF56C886, 0xFF5AC2EE, 0xFFEE6842, 0xFFC29A58};
            for (int i = 0; i < 5; i++) {
                double a = t * 0.85 + i * (Math.PI * 2.0 / 5.0);
                float ex = (float) Math.cos(a) * 45.0f;
                float ey = (float) Math.sin(a) * 45.0f;
                float ed = (float) Math.hypot(dx - ex, dy - ey);
                if (ed < 4.5f) {
                    int ec = elemColors[i];
                    out = blendOver(out, argb(Math.round((1.0f - ed / 4.5f) * 185),
                            (ec >>> 16) & 0xFF, (ec >>> 8) & 0xFF, ec & 0xFF));
                }
            }
        } else if (deity) {
            float band = Mth.clamp(1.0f - Math.abs(dist - 42.0f) / 1.5f, 0.0f, 1.0f);
            if (Math.sin(angle * 8.0 - t * 1.1) > -0.25) {
                out = blendOver(out, argb(Math.round(band * 110), 0x86, 0xDF, 0xE6));
            }
        }

        // Crisp, high-contrast celadon-jade & antique-gold layered lotus pedestal beneath the miniature Nascent Soul
        float ly = dy - 16.5f;
        float lDist = (float) Math.hypot(dx * 0.72f, ly * 2.05f);
        if (lDist < 26.0f && ly > -10.0f && ly < 16.0f) {
            float lAngle = (float) Math.atan2(ly * 1.75f, dx);
            float outerPetals = (float) Math.abs(Math.cos(lAngle * 5.0)) * 0.36f + 0.64f;
            float outerEdge = 24.5f * outerPetals;
            if (lDist < outerEdge) {
                float grad = Mth.clamp(1.0f - lDist / outerEdge, 0.0f, 1.0f);
                float softEdge = Mth.clamp((outerEdge - lDist) / 2.2f, 0.0f, 1.0f);
                // Deep jade base outer petals so the lotus silhouette pops clearly over transparent aura
                int pr = immortal ? 0xD8 : (harmony ? 0xC6 : 0x3D);
                int pg = immortal ? 0xA2 : (harmony ? 0x9C : 0x92);
                int pb = immortal ? 0x3C : (harmony ? 0x4E : 0x7A);
                out = blendOver(out, argb(Math.round((155 + grad * 75) * softEdge), pr, pg, pb));
                // Gold-jade petal rim highlight
                float rim = Mth.clamp(1.0f - Math.abs(lDist - outerEdge + 1.2f) / 1.4f, 0.0f, 1.0f);
                out = blendOver(out, argb(Math.round(rim * 175), 0xEC, 0xD2, 0x8C));
            }
            // Inner bright warm-ivory / gold lotus crown right under the mini cultivator's folded legs
            float innerPetals = (float) Math.abs(Math.cos((lAngle + 0.31f) * 4.0)) * 0.30f + 0.70f;
            float innerEdge = 15.0f * innerPetals;
            if (lDist < innerEdge && ly > -6.0f) {
                float softInner = Mth.clamp((innerEdge - lDist) / 2.0f, 0.0f, 1.0f);
                int ir = immortal ? 0xFF : 0xEB;
                int ig = immortal ? 0xE6 : 0xF3;
                int ib = immortal ? 0xA2 : 0xDF;
                out = blendOver(out, argb(Math.round(205 * softInner), ir, ig, ib));
            }
        }
        return out;
    }

    private static int meridianColor(PlayerCultivationData data, float pulse) {
        int alpha = Math.round((data.meditating() ? 78 : 42) + pulse * 20);
        int base = switch (data.realm().level()) {
            case 0 -> data.rootTested() ? 0x268C7E : 0x7A7266;
            case 1 -> 0x20889C;
            case 2 -> 0x1A7D56;
            case 3 -> 0xC28218;
            case 4 -> 0xB89852;
            default -> 0xC99A2E;
        };
        if (data.rootTested()) {
            float[] elem = PixelSphereRenderer.ELEMENT_SOFT_RGB[data.rootClassification().dominant().index()];
            int br = (base >>> 16) & 0xFF;
            int bg = (base >>> 8) & 0xFF;
            int bb = base & 0xFF;
            int tr = Math.round(Mth.lerp(0.28f, br, elem[0] * 210.0f));
            int tg = Math.round(Mth.lerp(0.28f, bg, elem[1] * 210.0f));
            int tb = Math.round(Mth.lerp(0.28f, bb, elem[2] * 210.0f));
            base = (tr << 16) | (tg << 8) | tb;
        }
        return (alpha << 24) | (base & 0x00FFFFFF);
    }

    private static Component buildDantianLabel(PlayerCultivationData data) {
        return switch (data.realm().level()) {
            case 0 -> Component.literal(data.rootTested() ? "丹田：初感灵气" : "丹田：凡胎未开");
            case 1 -> Component.literal("丹田：气海旋涡");
            case 2 -> Component.literal("丹田：").append(data.foundationGrade().displayName());
            case 3 -> Component.literal(data.goldenCoreGrade() > 0
                    ? "丹田：" + data.goldenCoreGrade() + "品金丹"
                    : "丹田：金丹初凝");
            case 4 -> Component.literal("丹田：元婴坐莲");
            case 5 -> Component.literal("丹田：元神通台");
            case 6 -> Component.literal("丹田：道轮合真");
            default -> Component.literal("丹田：").append(data.realm().displayName());
        };
    }

    private static List<Component> buildDantianTooltip(PlayerCultivationData data) {
        List<Component> lines = new ArrayList<>();
        lines.add(buildDantianLabel(data).copy().withStyle(ChatFormatting.GOLD));
        if (data.realm().level() == 0) {
            if (!data.rootTested()) {
                lines.add(Component.literal("尚未开脉，请使用【测灵球】感应灵根").withStyle(ChatFormatting.GRAY));
            } else if (data.cultivationXp() >= 100.0) {
                lines.add(Component.literal("引气已满，点击【冲击炼气】即可踏入仙途").withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.literal("灵脉已开，坐上【蒲团】即可吐纳引气").withStyle(ChatFormatting.GRAY));
            }
            if (data.canSeeSpiritRoots()) {
                lines.add(buildRootSummaryLine(data));
            }
        } else {
            lines.add(Component.literal("境界：").withStyle(ChatFormatting.GRAY)
                    .append(data.realm().displayName())
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(CultivationRealm.subStageName(data.realm(), data.subStage()).copy().withStyle(ChatFormatting.AQUA)));
            if (data.realm().level() >= 2) {
                lines.add(Component.literal(String.format("道基稳固：%.0f%%  ·  体魄淬炼：%.0f",
                        data.foundationStability(), data.bodyTemper())).withStyle(ChatFormatting.GREEN));
            }
            if (data.canSeeSpiritRoots()) {
                lines.add(buildRootSummaryLine(data));
            }
        }
        return lines;
    }

    private static Component buildRootSummaryLine(PlayerCultivationData data) {
        BodyElement.RootClassification rc = data.rootClassification();
        int[] weights = BodyElement.toArray(data.spiritRoots());
        var line = Component.literal("主灵脉：").withStyle(ChatFormatting.GRAY)
                .append(rc.grade().displayName())
                .append(Component.literal("（").withStyle(ChatFormatting.DARK_GRAY));
        boolean first = true;
        for (int i = 0; i < 5; i++) {
            if (weights[i] >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                if (!first) {
                    line.append(Component.literal("·").withStyle(ChatFormatting.DARK_GRAY));
                }
                line.append(BodyElement.fromIndex(i).displayName());
                first = false;
            }
        }
        if (first) {
            line.append(rc.dominant().displayName());
        }
        return line.append(Component.literal("）").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void drawVein(GuiGraphics gg, int x0, int y0, int x1, int y1, int coreCol, int glowCol) {
        drawLine(gg, x0, y0, x1, y1, coreCol);
        drawLine(gg, x0 + 1, y0, x1 + 1, y1, glowCol);
    }

    private static void drawLine(GuiGraphics gg, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            gg.fill(x0, y0, x0 + 1, y0 + 1, col);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x0 + Math.round((x1 - x0) * (i / (float) steps));
            int py = y0 + Math.round((y1 - y0) * (i / (float) steps));
            gg.fill(px, py, px + 1, py + 1, col);
        }
    }

    private static void drawSoftDot(GuiGraphics gg, int cx, int cy, int r, int col) {
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            gg.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, col);
        }
    }

    private static void drawEllipse(GuiGraphics gg, int cx, int cy, int rx, int ry, int col) {
        if (rx <= 0 || ry <= 0) {
            return;
        }
        for (int dy = -ry; dy <= ry; dy++) {
            float ny = dy / (float) ry;
            int span = (int) Math.floor(rx * Math.sqrt(Math.max(0.0f, 1.0f - ny * ny)));
            gg.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, col);
        }
    }

    private static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int packRgb(float r, float g, float b) {
        return (Mth.clamp(Math.round(r * 255.0f), 0, 255) << 16)
                | (Mth.clamp(Math.round(g * 255.0f), 0, 255) << 8)
                | Mth.clamp(Math.round(b * 255.0f), 0, 255);
    }

    private static float wrapAngle(float a) {
        float twoPi = (float) (Math.PI * 2.0);
        a = a % twoPi;
        if (a > Math.PI) a -= twoPi;
        if (a < -Math.PI) a += twoPi;
        return a;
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
