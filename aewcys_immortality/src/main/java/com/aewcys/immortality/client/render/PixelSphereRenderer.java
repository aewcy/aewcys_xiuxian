package com.aewcys.immortality.client.render;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Reusable shader-pack-safe layered pixel-sphere billboard renderer.
 * Uses ONLY vanilla/Iris/BSL-whitelisted entity RenderTypes (entityCutoutNoCull + entityTranslucent)
 * so orbs, suction filaments, and Spirit Root spirals stay 100% visible under Vanilla, Sodium, and Iris/BSL:
 * - Layer 1: crisp static 64x64 orb shell (eats real block/sky light in idle, lifts smoothly when active)
 * - Layer 2: circularly masked mist cloud slowly swirling inside the orb (accelerates during suction)
 * - Layer 3: translucent Spirit Root spiral arms (single root = 3-shade concentration; multi-root = wispy orbiting colors)
 * - Layer 4: curved inward suction filaments around the sphere (act 1 buildup & act 2 orbit)
 * - Layer 5: expanding radial pixel wave ring on reveal snap
 */
public final class PixelSphereRenderer {
    public static final ResourceLocation BASE_ORB_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/item/spirit_testing_orb.png");
    public static final ResourceLocation ACTIVE_SWIRL_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_active_swirl.png");
    public static final ResourceLocation MIST_LAYER_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_mist_layer.png");
    public static final ResourceLocation RING_WAVE_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_ring_wave.png");
    public static final ResourceLocation SPIRAL_ARM_A_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_spiral_arm_a.png");
    public static final ResourceLocation SPIRAL_ARM_B_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_spiral_arm_b.png");
    public static final ResourceLocation FILAMENT_TEX =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_filament.png");

    private static final Matrix4f IDENTITY_MATRIX = new Matrix4f();
    private static final long START_MS = Util.getMillis();

    // Soft jade-tinted Five-Element palette (Metal/Wood/Water/Fire/Earth) — delicate, never garish!
    public static final float[][] ELEMENT_SOFT_RGB = {
            {0.96f, 0.87f, 0.56f}, // 金：月白淡金
            {0.50f, 0.89f, 0.63f}, // 木：清碧嫩翠
            {0.48f, 0.81f, 0.98f}, // 水：冰湖天青
            {0.96f, 0.56f, 0.45f}, // 火：柔绯浅朱
            {0.86f, 0.72f, 0.48f}  // 土：温玉淡赭
    };

    public record SpiralTint(float r, float g, float b, float alphaScale) {
    }

    private PixelSphereRenderer() {
    }

    public static float timeSeconds() {
        return ((Util.getMillis() - START_MS) % 3_600_000L) / 1000.0f;
    }

    public static int blendLight(int packedLight, float emissiveBoost) {
        if (emissiveBoost >= 0.92f) {
            return LightTexture.FULL_BRIGHT;
        }
        int block = LightTexture.block(packedLight);
        int sky = LightTexture.sky(packedLight);
        int baseB = Math.max(block, 3);
        int baseS = Math.max(sky, 3);
        int outB = Mth.clamp(Math.round(Mth.lerp(emissiveBoost, baseB, 15.0f)), 0, 15);
        int outS = Mth.clamp(Math.round(Mth.lerp(emissiveBoost, baseS, 15.0f)), 0, 15);
        return LightTexture.pack(outB, outS);
    }

    public static void drawCenteredAtLocal(PoseStack poseStack, MultiBufferSource buffer,
                                           float localCx, float localCy, float localCz, float radius,
                                           float r, float g, float b,
                                           float progress, float phaseSeed,
                                           float swirlMix, float waveProgress,
                                           float emissiveBoost, int packedLight) {
        Vector3f viewCenter = poseStack.last().pose().transformPosition(localCx, localCy, localCz, new Vector3f());
        drawLayeredQuad(IDENTITY_MATRIX, buffer,
                viewCenter.x, viewCenter.y, viewCenter.z, radius,
                r, g, b, progress, phaseSeed, swirlMix, waveProgress, emissiveBoost, packedLight);
    }

    public static void drawInViewSpace(PoseStack poseStack, MultiBufferSource buffer,
                                       float cx, float cy, float cz, float radius,
                                       float r, float g, float b,
                                       float progress, float phaseSeed,
                                       float swirlMix, float waveProgress,
                                       float emissiveBoost, int packedLight) {
        drawLayeredQuad(poseStack.last().pose(), buffer,
                cx, cy, cz, radius,
                r, g, b, progress, phaseSeed, swirlMix, waveProgress, emissiveBoost, packedLight);
    }

    private static void drawLayeredQuad(Matrix4f mat, MultiBufferSource buffer,
                                        float cx, float cy, float cz, float radius,
                                        float r, float g, float b,
                                        float progress, float phaseSeed,
                                        float swirlMix, float waveProgress,
                                        float emissiveBoost, int packedLight) {
        float t = timeSeconds();
        int ir = Mth.clamp(Math.round(r * 255.0f), 0, 255);
        int ig = Mth.clamp(Math.round(g * 255.0f), 0, 255);
        int ib = Mth.clamp(Math.round(b * 255.0f), 0, 255);
        int lit = blendLight(packedLight, emissiveBoost);

        // Layer 1: Opaque cutout base crystal orb (real ambient/BSL shadows in idle)
        VertexConsumer baseVc = buffer.getBuffer(RenderType.entityCutoutNoCull(BASE_ORB_TEX));
        emitQuad(baseVc, mat, cx, cy, cz, radius, ir, ig, ib, 255, lit, 0.0f);

        // Layer 2: Rotating circular mist inside the orb
        float mistAngle = t * (0.42f + progress * 3.1f) + phaseSeed * 6.283185f;
        int mistAlpha = Mth.clamp(Math.round((0.28f + 0.34f * progress) * 255.0f), 0, 200);
        if (mistAlpha > 6) {
            VertexConsumer mistVc = buffer.getBuffer(RenderType.entityTranslucent(MIST_LAYER_TEX));
            emitQuad(mistVc, mat, cx, cy, cz + 0.003f, radius * 0.90f,
                    Mth.clamp(Math.round(Mth.lerp(0.62f, 255.0f, r * 255.0f)), 0, 255),
                    Mth.clamp(Math.round(Mth.lerp(0.62f, 255.0f, g * 255.0f)), 0, 255),
                    Mth.clamp(Math.round(Mth.lerp(0.62f, 255.0f, b * 255.0f)), 0, 255),
                    mistAlpha, lit, mistAngle);
        }

        // Layer 3: Gentle glowing aqua swirl veil during buildup
        int swirlAlpha = Mth.clamp(Math.round(swirlMix * 165.0f), 0, 170);
        if (swirlAlpha > 6) {
            float swirlAngle = -t * (0.65f + progress * 2.8f) + phaseSeed * 4.0f;
            int swirlLit = blendLight(packedLight, Math.max(emissiveBoost, swirlMix * 0.78f));
            VertexConsumer swirlVc = buffer.getBuffer(RenderType.entityTranslucent(ACTIVE_SWIRL_TEX));
            emitQuad(swirlVc, mat, cx, cy, cz + 0.006f, radius * 0.96f, ir, ig, ib, swirlAlpha, swirlLit, swirlAngle);
        }

        // Layer 4: Expanding pixel ripple ring during reveal snap
        if (waveProgress > 0.02f && waveProgress < 0.98f) {
            float ringRadius = radius * Mth.lerp(waveProgress, 0.36f, 1.56f);
            float fade = 1.0f - waveProgress;
            int ringAlpha = Mth.clamp(Math.round(fade * fade * 205.0f), 0, 205);
            if (ringAlpha > 6) {
                VertexConsumer ringVc = buffer.getBuffer(RenderType.entityTranslucent(RING_WAVE_TEX));
                emitQuad(ringVc, mat, cx, cy, cz + 0.012f, ringRadius, ir, ig, ib, ringAlpha, LightTexture.FULL_BRIGHT, 0.0f);
            }
        }
    }

    /**
     * Draws delicate, translucent Spirit Root spiral arms floating inside the orb.
     * Single-element roots pass 3 concentration/brightness shades of the same hue;
     * multi-element roots pass 1 subtle arm per active element (never garish or solid).
     */
    public static void drawRootSpiralArms(PoseStack poseStack, MultiBufferSource buffer,
                                          float cx, float cy, float cz, float radius,
                                          List<SpiralTint> arms, float globalMix, float spinSpeed) {
        if (arms == null || arms.isEmpty() || globalMix <= 0.02f) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        float t = timeSeconds();
        int count = arms.size();
        float baseAngle = t * spinSpeed;

        // Secondary finer counter-wisps behind primary arms for airy depth
        VertexConsumer vcB = buffer.getBuffer(RenderType.entityTranslucent(SPIRAL_ARM_B_TEX));
        for (int i = 0; i < count; i++) {
            SpiralTint arm = arms.get(i);
            float ang = -baseAngle * 0.72f + (float) (i * Math.PI * 2.0 / count) + 0.45f;
            int a = Mth.clamp(Math.round(globalMix * arm.alphaScale() * 112.0f), 0, 128);
            if (a > 5) {
                emitQuad(vcB, mat, cx, cy, cz + 0.007f, radius * 0.90f,
                        toByte(arm.r()), toByte(arm.g()), toByte(arm.b()), a, LightTexture.FULL_BRIGHT, ang);
            }
        }

        // Primary graceful spiraling root wisps
        VertexConsumer vcA = buffer.getBuffer(RenderType.entityTranslucent(SPIRAL_ARM_A_TEX));
        for (int i = 0; i < count; i++) {
            SpiralTint arm = arms.get(i);
            float ang = baseAngle + (float) (i * Math.PI * 2.0 / count);
            int a = Mth.clamp(Math.round(globalMix * arm.alphaScale() * 155.0f), 0, 175);
            if (a > 5) {
                emitQuad(vcA, mat, cx, cy, cz + 0.009f, radius * 0.93f,
                        toByte(arm.r()), toByte(arm.g()), toByte(arm.b()), a, LightTexture.FULL_BRIGHT, ang);
            }
        }
    }

    /**
     * Draws fine curved suction filaments spiraling smoothly inward from the outer aura into the orb rim.
     * Color blends delicately from pale jade-white (Act 1) toward the active Spirit Root palette (Act 2).
     */
    public static void drawSuctionFilaments(PoseStack poseStack, MultiBufferSource buffer,
                                            float cx, float cy, float cz, float orbRadius,
                                            float intensity, float pullSpeed, float colorBlend,
                                            List<SpiralTint> tints) {
        if (intensity <= 0.02f) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(FILAMENT_TEX));
        float t = timeSeconds();

        int filamentCount = 22;
        int segments = 7;

        for (int i = 0; i < filamentCount; i++) {
            float seed = i * 1.618034f;
            float speedMul = 0.72f + (i % 5) * 0.14f;
            float life = (t * pullSpeed * speedMul + seed) % 1.0f;

            // Only show a clean subset at low intensity; gradually fill all 22 as suction peaks
            float visibleThreshold = (i / (float) filamentCount) * 0.75f;
            float strandGate = Mth.clamp((intensity - visibleThreshold) / 0.25f, 0.0f, 1.0f);
            if (strandGate <= 0.02f) {
                continue;
            }

            float baseAngle = (float) (i * Math.PI * 2.0 / filamentCount) + Mth.sin(seed * 3.1f) * 0.25f;
            float rOuter = orbRadius * (2.05f + (i % 3) * 0.32f);
            float rInner = orbRadius * 0.76f;

            // Filament color: serene pale jade-white blending subtly into Spirit Root colors
            float cr = 0.84f;
            float cg = 0.96f;
            float cb = 0.98f;
            if (colorBlend > 0.02f && tints != null && !tints.isEmpty()) {
                SpiralTint st = tints.get(i % tints.size());
                cr = Mth.lerp(colorBlend * 0.78f, cr, st.r());
                cg = Mth.lerp(colorBlend * 0.78f, cg, st.g());
                cb = Mth.lerp(colorBlend * 0.78f, cb, st.b());
            }
            int ir = toByte(cr);
            int ig = toByte(cg);
            int ib = toByte(cb);

            float arcLen = 0.34f + 0.18f * (i % 3) * 0.5f;
            float halfWBase = orbRadius * (0.011f + (i % 2) * 0.005f);
            float twistDir = (i % 2 == 0) ? 1.0f : 1.0f; // Unified swirling vortex pull

            float prevX = 0.0f, prevY = 0.0f, prevW = 0.0f;
            int prevA = 0;

            for (int s = 0; s <= segments; s++) {
                float u = s / (float) segments; // 0 = trailing outer tail, 1 = leading head drawn into orb
                float progress = Mth.clamp(life + (u - 0.5f) * arcLen, 0.0f, 1.0f);
                // Ease inward acceleration as qi approaches the orb center
                float r = Mth.lerp(progress * progress * 0.45f + progress * 0.55f, rOuter, rInner);
                float swirl = baseAngle + twistDir * progress * 1.65f + t * 0.25f;
                float px = cx + (float) Math.cos(swirl) * r;
                float py = cy + (float) Math.sin(swirl) * r;

                float shapeEnv = (float) Math.sin(u * Math.PI);
                float lifeEnv = (float) Math.sin(life * Math.PI);
                int alpha = Mth.clamp(Math.round(shapeEnv * lifeEnv * strandGate * intensity * 165.0f), 0, 175);
                float w = halfWBase * (0.45f + 0.85f * shapeEnv);

                if (s > 0 && (prevA > 4 || alpha > 4)) {
                    float dx = px - prevX;
                    float dy = py - prevY;
                    float len = (float) Math.hypot(dx, dy);
                    if (len > 1.0e-5f) {
                        float nx = -dy / len;
                        float ny = dx / len;
                        float pz = cz + 0.005f;
                        vc.addVertex(mat, prevX + nx * prevW, prevY + ny * prevW, pz)
                                .setColor(ir, ig, ib, prevA).setUv(0, 0)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(0, 0, 1);
                        vc.addVertex(mat, prevX - nx * prevW, prevY - ny * prevW, pz)
                                .setColor(ir, ig, ib, prevA).setUv(0, 1)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(0, 0, 1);
                        vc.addVertex(mat, px - nx * w, py - ny * w, pz)
                                .setColor(ir, ig, ib, alpha).setUv(1, 1)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(0, 0, 1);
                        vc.addVertex(mat, px + nx * w, py + ny * w, pz)
                                .setColor(ir, ig, ib, alpha).setUv(1, 0)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(0, 0, 1);
                    }
                }
                prevX = px;
                prevY = py;
                prevW = w;
                prevA = alpha;
            }
        }
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0f), 0, 255);
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f mat,
                                 float cx, float cy, float cz, float half,
                                 int r, int g, int b, int a, int light, float rotRad) {
        float c = (float) Math.cos(rotRad);
        float s = (float) Math.sin(rotRad);
        addCorner(vc, mat, cx, cy, cz, -half, half, c, s, 0.0f, 0.0f, r, g, b, a, light);
        addCorner(vc, mat, cx, cy, cz, -half, -half, c, s, 0.0f, 1.0f, r, g, b, a, light);
        addCorner(vc, mat, cx, cy, cz, half, -half, c, s, 1.0f, 1.0f, r, g, b, a, light);
        addCorner(vc, mat, cx, cy, cz, half, half, c, s, 1.0f, 0.0f, r, g, b, a, light);
    }

    private static void addCorner(VertexConsumer vc, Matrix4f mat,
                                  float cx, float cy, float cz,
                                  float ox, float oy, float c, float s,
                                  float u, float v, int r, int g, int b, int a, int light) {
        float rx = ox * c - oy * s;
        float ry = ox * s + oy * c;
        vc.addVertex(mat, cx + rx, cy + ry, cz)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0f, 0.0f, 1.0f);
    }
}
