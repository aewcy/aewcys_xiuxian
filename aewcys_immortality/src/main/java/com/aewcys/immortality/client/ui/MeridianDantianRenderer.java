package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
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

        // 1) Pluggable ink-wash cultivator silhouette backdrop (crop-zoomed ~1.30x so silhouette frames player grandly)
        ResourceLocation bgTex = resolvePortraitBackground(data);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.blit(bgTex, stageX + 2, stageY + 2, stageW - 4, stageH - 4, 46, 52, 292, 438, 384, 576);
        gg.flush();
        RenderSystem.disableBlend();

        // Compute scale & anchor for SEATED cross-legged posture (hips sit ~0.64 * scale above entity origin)
        int entityScale = Mth.clamp(Math.round(Math.min(stageH * 0.50f, stageW * 0.58f)), 40, 82);
        int cushionY = stageY + Math.round(stageH * 0.77f);
        int renderAnchorY = cushionY + Math.round(entityScale * 0.66f);

        // 2) Perspective-flattened warm Putuan cushion + soft grounded shadow (replaces flat vertical disc!)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int rxOuter = Math.round(entityScale * 0.68f);
        int ryOuter = Math.round(entityScale * 0.19f);
        drawEllipse(gg, cx, cushionY + 5, rxOuter + 4, ryOuter + 2, 0x22382D1F);
        drawEllipse(gg, cx, cushionY + 2, rxOuter, ryOuter, 0xB89A7440);
        drawEllipse(gg, cx, cushionY, rxOuter - 3, Math.max(4, ryOuter - 2), 0xCCB68E54);
        drawEllipse(gg, cx, cushionY - 1, Math.round(rxOuter * 0.62f), Math.max(2, Math.round(ryOuter * 0.56f)), 0x44FAF0D8);
        gg.flush();
        RenderSystem.disableBlend();

        // 3) Seated cross-legged cultivator model (front-locked, calm breathing via PlayerModelMixin)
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
                gg.enableScissor(stageX + 4, stageY + 4, stageX + stageW - 4, stageY + stageH - 22);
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
        RenderSystem.enableBlend();

        int veinCol = meridianColor(data, pulse);
        int veinGlow = (veinCol & 0x00FFFFFF) | 0x2E000000;

        // Soft seated circulation channels (Ren/Du spine + arms resting to knees + cross-legged base arc)
        drawVein(gg, cx, browY, cx, baseY, veinCol, veinGlow);
        drawVein(gg, cx, neckY, cx - shoulderX, shoulderY, veinCol, veinGlow);
        drawVein(gg, cx - shoulderX, shoulderY, cx - kneeX, kneeY, veinCol, veinGlow);
        drawVein(gg, cx, neckY, cx + shoulderX, shoulderY, veinCol, veinGlow);
        drawVein(gg, cx + shoulderX, shoulderY, cx + kneeX, kneeY, veinCol, veinGlow);
        drawVein(gg, cx - kneeX, kneeY, cx, baseY, veinGlow, veinGlow);
        drawVein(gg, cx + kneeX, kneeY, cx, baseY, veinGlow, veinGlow);

        if (data.rootTested()) {
            float cycle = (float) ((timeSec * (data.meditating() ? 0.62 : 0.28)) % 1.0);
            int qy = Math.round(Mth.lerp(cycle, baseY, browY));
            drawSoftDot(gg, cx, qy, 2, (veinCol & 0x00FFFFFF) | 0xD8000000);
            drawSoftDot(gg, cx, chestY, 2, veinGlow);
        }

        // Deity Transform+ (Realm >= 5): Luminous ascending link from Dantian to Brow / Spirit Altar (泥丸宫)
        if (realm >= 5) {
            int spiritCol = realm >= 7 ? 0xDDFCE494 : (realm >= 6 ? 0xCCF5C85E : 0xCC9BF0FF);
            drawLine(gg, cx, dantianY - 12, cx, browY + 2, spiritCol);
            drawSoftDot(gg, cx, browY, Math.round(3 + pulse * 1.5f), (spiritCol & 0x00FFFFFF) | 0x66000000);
            drawSoftDot(gg, cx, browY, 1, 0xFFFFF8DC);
        }

        // 5) Smooth 96x96 procedural Dantian aura, vortex, Dao base, Golden Core, lotus & Dao wheels.
        //    CRITICAL: call gg.flush() BEFORE disableBlend() so semi-transparent alpha blends properly!
        int coreDrawSize = Mth.clamp(Math.round(entityScale * (realm >= 4 ? 0.62f : 0.56f)), 26, 48);
        renderDantianTexture(mc, data, timeSec, pulse);
        RenderSystem.defaultBlendFunc();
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

        for (int py = 0; py < sz; py++) {
            for (int px = 0; px < sz; px++) {
                float dx = ((px + 0.5f) - c) / s;
                float dy = ((py + 0.5f) - c) / s;
                float dist = (float) Math.hypot(dx, dy);
                float angle = (float) Math.atan2(dy, dx);
                int out = 0;

                // Whisper-soft translucent inner-vision halo rim (no heavy dark ring!)
                if (dist < 56.0f && dist > 36.0f) {
                    float glass = Mth.clamp(1.0f - Math.abs(dist - 47.0f) / 9.0f, 0.0f, 1.0f);
                    out = blendOver(out, argb(Math.round(glass * 16), 0xE8, 0xDA, 0xB0));
                }

                if (realm == 0) {
                    out = renderMortal(out, dist, angle, timeSec, pulse, tested);
                } else if (realm == 1) {
                    out = renderQiVortex(out, dist, angle, timeSec, pulse, sub);
                } else if (realm == 2) {
                    out = renderFoundationPool(out, dx, dy, dist, angle, timeSec, pulse, fGrade);
                } else if (realm == 3) {
                    out = renderGoldenCore(out, dx, dy, dist, angle, timeSec, pulse, coreGrade);
                } else {
                    out = renderNascentAura(out, dx, dy, dist, angle, timeSec, pulse, realm);
                }

                img.setPixelRGBA(px, py, argbToAbgr(out));
            }
        }
        dantianTexture.upload();
    }

    private static int renderMortal(int out, float dist, float angle, double t, float pulse, boolean tested) {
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
        // Subtle wispy converging spiritual threads for awakened mortal
        float swirl = (float) Math.sin(angle * 3.0 + dist * 0.22 - t * 2.2) * 0.5f + 0.5f;
        if (dist < 38.0f) {
            float env = (1.0f - dist / 38.0f) * swirl * swirl;
            out = blendOver(out, argb(Math.round(env * 120), 0x5E, 0xD4, 0xC4));
        }
        if (dist < 10.0f) {
            float g = 1.0f - dist / 10.0f;
            out = blendOver(out, argb(Math.round(g * (160 + pulse * 45)), 0xB8, 0xF8, 0xED));
        }
        return out;
    }

    private static int renderQiVortex(int out, float dist, float angle, double t, float pulse, int subStage) {
        // Multi-arm swirling cyan-white Qi vortex (faster & tighter as subStage grows 0..3)
        float speed = 2.0f + subStage * 0.65f;
        float rMax = 38.0f + subStage * 2.2f;
        if (dist < rMax) {
            float n = dist / rMax;
            float env = (float) Math.pow(1.0f - n, 0.85) * Mth.clamp(dist / 5.0f, 0.15f, 1.0f);
            float arm1 = (float) Math.sin(angle * 3.0 + dist * 0.24 - t * speed) * 0.5f + 0.5f;
            float arm2 = (float) Math.sin(angle * 2.0 - dist * 0.16 - t * speed * 0.65f) * 0.5f + 0.5f;
            float mist = env * (arm1 * arm1 * 0.72f + arm2 * 0.38f);
            out = blendOver(out, argb(Math.round(mist * (185 + subStage * 16)), 0x52, 0xD8, 0xF0));
            out = blendOver(out, argb(Math.round(env * env * 68), 0x1A, 0x8B, 0xA8));
        }
        // Bright condensed vortex eye
        if (dist < 13.0f) {
            float g = 1.0f - dist / 13.0f;
            out = blendOver(out, argb(Math.round(g * g * (215 + pulse * 30)), 0xE2, 0xFC, 0xFF));
        }
        return out;
    }

    private static int renderFoundationPool(int out, float dx, float dy, float dist, float angle,
                                            double t, float pulse, FoundationGrade fGrade) {
        boolean heaven = fGrade == FoundationGrade.HEAVEN_DAO;
        boolean earth = fGrade == FoundationGrade.EARTH_DAO;
        int cr = heaven ? 0xF2 : (earth ? 0x3A : 0x5C);
        int cg = heaven ? 0xC4 : (earth ? 0xB8 : 0x9E);
        int cb = heaven ? 0x4E : (earth ? 0x88 : 0x7A);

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
                                        double t, float pulse, int grade) {
        int g = grade <= 0 ? 5 : Mth.clamp(grade, 1, 9);
        boolean highGrade = g <= 3;
        float coreR = 17.5f + (9 - g) * 0.7f;

        // Warm radiant solar halo
        float auraR = 46.0f + pulse * 4.0f;
        if (dist < auraR) {
            float n = 1.0f - dist / auraR;
            out = blendOver(out, argb(Math.round(n * n * (highGrade ? 185 : 135)), 0xFF, 0xC6, 0x42));
            if (highGrade) {
                float outerViolet = (float) Math.pow(n, 1.3) * 0.5f;
                out = blendOver(out, argb(Math.round(outerViolet * 115), 0xC8, 0x72, 0xFF));
            }
        }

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
                                         double t, float pulse, int realm) {
        boolean deity = realm >= 5;
        boolean harmony = realm >= 6;
        boolean immortal = realm >= 7;

        int auraR = immortal ? 58 : (harmony ? 54 : 50);
        if (dist < auraR) {
            float n = 1.0f - dist / auraR;
            // Warm ivory-gold / pale jade aura (avoids clashing with purple hair or Fire/Heaven roots!)
            int ar = immortal ? 0xFF : (harmony ? 0xF2 : 0xF7);
            int ag = immortal ? 0xDF : (harmony ? 0xCE : 0xEA);
            int ab = immortal ? 0x82 : (harmony ? 0x7A : 0xC2);
            out = blendOver(out, argb(Math.round(n * n * (88 + pulse * 26)), ar, ag, ab));
        }

        // Outer rotating Dao wheels for higher realms
        if (immortal) {
            // Nine-Heavens sun-ray halo wheel behind the golden lotus & Nascent Soul
            float ray = (float) Math.pow(Math.max(0.0f, (float) Math.cos(angle * 9.0 + t * 0.7)), 8.0);
            if (dist > 22.0f && dist < 56.0f) {
                float env = 1.0f - Math.abs(dist - 39.0f) / 17.0f;
                out = blendOver(out, argb(Math.round(ray * env * 140), 0xFF, 0xEC, 0xA8));
            }
        }
        if (harmony) {
            // Muted antique-gold Five-Element Dao ring
            float band = Mth.clamp(1.0f - Math.abs(dist - 45.0f) / 1.8f, 0.0f, 1.0f);
            out = blendOver(out, argb(Math.round(band * 155), 0xE8, 0xC2, 0x62));
            int[] elemColors = {0xFFE8D590, 0xFF56C886, 0xFF5AC2EE, 0xFFEE6842, 0xFFC29A58};
            for (int i = 0; i < 5; i++) {
                double a = t * 0.85 + i * (Math.PI * 2.0 / 5.0);
                float ex = (float) Math.cos(a) * 45.0f;
                float ey = (float) Math.sin(a) * 45.0f;
                float ed = (float) Math.hypot(dx - ex, dy - ey);
                if (ed < 4.5f) {
                    int ec = elemColors[i];
                    out = blendOver(out, argb(Math.round((1.0f - ed / 4.5f) * 195),
                            (ec >>> 16) & 0xFF, (ec >>> 8) & 0xFF, ec & 0xFF));
                }
            }
        } else if (deity) {
            // Subtle spirit-altar cloud ring for Deity Transform
            float band = Mth.clamp(1.0f - Math.abs(dist - 42.0f) / 1.6f, 0.0f, 1.0f);
            if (Math.sin(angle * 8.0 - t * 1.1) > -0.25) {
                out = blendOver(out, argb(Math.round(band * 125), 0xA8, 0xE8, 0xF0));
            }
        }

        // Delicate luminous ivory-gold / celadon lotus petals beneath the miniature Nascent Soul
        float ly = dy - 16.0f;
        float lx = dx;
        float lDist = (float) Math.hypot(lx * 0.72f, ly * 1.95f);
        if (lDist < 24.0f && ly > -10.0f && ly < 16.0f) {
            float lAngle = (float) Math.atan2(ly * 1.6f, lx);
            float petals = (float) Math.abs(Math.cos(lAngle * 4.5)) * 0.35f + 0.65f;
            float edge = 22.0f * petals;
            if (lDist < edge) {
                float grad = Mth.clamp(1.0f - lDist / edge, 0.0f, 1.0f);
                float softEdge = Mth.clamp((edge - lDist) / 4.5f, 0.0f, 1.0f);
                int pr = immortal ? 0xFF : (harmony ? 0xF7 : 0xEA);
                int pg = immortal ? 0xD9 : (harmony ? 0xD8 : 0xF4);
                int pb = immortal ? 0x72 : (harmony ? 0x8E : 0xDE);
                out = blendOver(out, argb(Math.round((78 + grad * 95) * softEdge), pr, pg, pb));
            }
        }
        return out;
    }

    private static int meridianColor(PlayerCultivationData data, float pulse) {
        int alpha = Math.round((data.meditating() ? 132 : 70) + pulse * 36);
        int base = switch (data.realm().level()) {
            case 0 -> data.rootTested() ? 0x268C7E : 0x7A7266;
            case 1 -> 0x20889C;
            case 2 -> 0x1A7D56;
            case 3 -> 0xC28218;
            case 4 -> 0xB89852;
            default -> 0xC99A2E;
        };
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
                BodyElement.RootClassification rc = data.rootClassification();
                lines.add(Component.literal("主灵脉：").withStyle(ChatFormatting.GRAY).append(rc.grade().displayName()));
            }
        }
        return lines;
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
