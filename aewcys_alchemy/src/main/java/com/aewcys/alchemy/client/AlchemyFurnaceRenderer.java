package com.aewcys.alchemy.client;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.block.entity.behavior.JiuxiaoCauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.XuanbingCauldronBehavior;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Renders the living magic of the 3x3x3 Xianxia Cauldron:
 * 1) Dual orange & soul-cyan flickering flames inside the chamber (visible from front & corner slits)
 * 2) 4-phase alchemy animation (orbit -> melt into colored spheres -> spiral coalesce -> condense pill)
 * 3) Orbiting glowing golden Seal-Script rune ring around the cauldron belly
 * 4) Smoothly sliding translucent crystal glass seal across the front opening
 */
public class AlchemyFurnaceRenderer implements BlockEntityRenderer<AlchemyFurnaceBlockEntity> {
    private static final int SPHERE_LAT = 8;
    private static final int SPHERE_LON = 14;
    private static final int RUNE_COUNT = 24;

    private static final ResourceLocation RUNES_TEX = ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "textures/block/cauldron_runes.png");
    private static final ResourceLocation GLASS_TEX = ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "textures/block/cauldron_glass.png");

    private final ItemRenderer itemRenderer;
    private final Map<AlchemyFurnaceBlockEntity, Float> sealAnimMap = new WeakHashMap<>();

    public AlchemyFurnaceRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public AABB getRenderBoundingBox(AlchemyFurnaceBlockEntity blockEntity) {
        BlockPos pos = blockEntity.getBlockPos();
        return new AABB(pos.getX() - 12.0, pos.getY() - 1.5, pos.getZ() - 12.0,
                pos.getX() + 13.0, pos.getY() + 36.0, pos.getZ() + 13.0);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public boolean shouldRenderOffScreen(AlchemyFurnaceBlockEntity blockEntity) {
        return blockEntity.getCloudIntensity() > 0.005f || blockEntity.getTribulationWarningTicks() > 0;
    }

    @Override
    public void render(AlchemyFurnaceBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock) || !furnaceBlock.isMaster(state)) {
            return;
        }

        Level level = be.getLevel();
        long gameTime = level != null ? level.getGameTime() : 0L;
        float time = gameTime + partialTick;
        Direction facing = state.getValue(AlchemyFurnaceBlock.FACING);

        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos pos = be.getBlockPos();
        double distSqr = camPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        boolean hasSkyVortex = be.getCloudIntensity() > 0.005f || be.getTribulationWarningTicks() > 0 || be.getCloudFlashTicks() > 0;
        if (distSqr > 64.0 * 64.0) {
            if (hasSkyVortex) {
                renderTribulationSkyVortex(be, time, poseStack, bufferSource);
            }
            return;
        }
        boolean midFar = distSqr > 36.0 * 36.0;
        boolean skipInteriorDetail = distSqr > 48.0 * 48.0;

        // 1. Tint inner chamber walls & floor dynamically based on active flames
        if (!skipInteriorDetail) {
            renderInnerWallGlow(be, facing, time, poseStack, bufferSource);
        }

        // 2. Render wide, low hearth flames (ordinary orange & soul cyan)
        renderDualFlames(be, facing, time, poseStack, bufferSource);

        // 3. Render 4-phase melting spheres or clean finished pill (spheres vanish once condensed)
        if (!skipInteriorDetail) {
            renderChamberContents(be, time, poseStack, bufferSource, packedOverlay, midFar);
        }

        // 4. Render rotating golden Seal-Script rune ring around the cauldron waist when ignited
        if (!skipInteriorDetail && be.isAnyFlameLit()) {
            renderRotatingRuneRing(be, time, poseStack, bufferSource);
        }

        // 5. Render physical mounted recipe plaque on the front crimson collar signboard
        if (!skipInteriorDetail) {
            renderMountedPlaque(be, facing, time, poseStack, bufferSource, packedLight, packedOverlay);
        }

        // 6. Render high-sky graded Tribulation vortex circle, gourd warning arcs & integrity scorches
        renderTribulationSkyVortex(be, time, poseStack, bufferSource);
        if (!midFar) {
            renderIntegrityDamage(be, facing, time, poseStack, bufferSource);
            renderThermalMouthOverlay(be, facing, time, poseStack, bufferSource);
        }

        // 6b. Render Lihuo Crimson-Gold flame-reactive volcanic mouth plume, 4 corner braziers, sconces & heatwave ring
        if (be.getCauldronType().isLihuo()) {
            renderLihuoDynamicFlames(be, facing, time, poseStack, bufferSource);
        }

        // 6c. Render Xuanbing Cold-Jade frost aura & tribulation ice shield
        if (be.getCauldronType().isXuanbing()) {
            renderXuanbingFrostAndSoulHearth(be, facing, time, poseStack, bufferSource);
        }

        // 6d. Render Jiuxiao Thunder-Drawing crackling purple lightning spire & Amethyst+Rod arc chains
        if (be.getCauldronType().isJiuxiao()) {
            renderJiuxiaoThunderArcs(be, time, poseStack, bufferSource);
        }

        // 7. Render sliding translucent glass seal window last so inner glow blends cleanly
        renderGlassSealWindow(be, state.getValue(AlchemyFurnaceBlock.SEALED), facing, partialTick, time, poseStack, bufferSource, packedLight);
    }

    private void renderInnerWallGlow(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                     PoseStack poseStack, MultiBufferSource bufferSource) {
        boolean ord = be.isOrdinaryLit();
        boolean soul = be.isSoulLit();
        if (!ord && !soul) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        float pulseL = 0.88f + 0.12f * Mth.sin(time * 0.22f);
        float pulseR = 0.88f + 0.12f * Mth.cos(time * 0.20f + 1.1f);

        int ordLow = 0xFF5A12;
        int ordMid = 0xFF7B24;
        int ordTop = 0xB83208;
        int soulLow = 0x1CD8FF;
        int soulMid = 0x0FA8F5;
        int soulTop = 0x064D99;

        int leftLow = ord ? ordLow : soulLow;
        int leftMid = ord ? ordMid : soulMid;
        int leftTop = ord ? ordTop : soulTop;

        int rightLow = soul ? soulLow : ordLow;
        int rightMid = soul ? soulMid : ordMid;
        int rightTop = soul ? soulTop : ordTop;

        // Bridge colors across center seam so dual flame transitions smoothly without grey muddiness
        int midLeftLow = (ord && soul) ? 0xFFA24D : leftLow;
        int midRightLow = (ord && soul) ? 0x7AE6FF : rightLow;
        int midLeftMid = (ord && soul) ? 0xFFB86B : leftMid;
        int midRightMid = (ord && soul) ? 0x66D9FF : rightMid;
        int midLeftTop = (ord && soul) ? 0xCC7038 : leftTop;
        int midRightTop = (ord && soul) ? 0x4592CC : rightTop;

        // Blend chamber glow toward the 5-state thermal color temperature only when thermal evaluation is active
        if (!be.hasNoIngredients() && be.isThermalEvaluationActive()) {
            int thermalRgb = thermalGlowColor(be.getThermalState(), time);
            float blend = switch (be.getThermalState()) {
                case OVERCOOLED, OVERHEATED -> 0.78f;
                case BALANCED -> 0.62f;
                case COOL, WARM -> 0.45f;
            };
            leftLow = blendColors(leftLow, thermalRgb, blend);
            rightLow = blendColors(rightLow, thermalRgb, blend);
            midLeftLow = blendColors(midLeftLow, thermalRgb, blend);
            midRightLow = blendColors(midRightLow, thermalRgb, blend);
            leftMid = blendColors(leftMid, thermalRgb, blend);
            rightMid = blendColors(rightMid, thermalRgb, blend);
            midLeftMid = blendColors(midLeftMid, thermalRgb, blend);
            midRightMid = blendColors(midRightMid, thermalRgb, blend);
            leftTop = blendColors(leftTop, thermalRgb, blend * 0.85f);
            rightTop = blendColors(rightTop, thermalRgb, blend * 0.85f);
            midLeftTop = blendColors(midLeftTop, thermalRgb, blend * 0.85f);
            midRightTop = blendColors(midRightTop, thermalRgb, blend * 0.85f);
        }

        int aFloor = Math.round(145 * ((pulseL + pulseR) * 0.5f));
        int aCeil = Math.round(68 * ((pulseL + pulseR) * 0.5f));
        int aWallLow = Math.round(165 * pulseL);
        int aWallMid = Math.round(108 * pulseL);
        int aWallTop = Math.round(46 * pulseL);
        int aWallLowR = Math.round(165 * pulseR);
        int aWallMidR = Math.round(108 * pulseR);
        int aWallTopR = Math.round(46 * pulseR);

        float yBot = -0.095f;
        float yMid = 0.22f;
        float yTop = 0.656f;
        float zBack = 1.175f;
        float xLeft = -0.175f;
        float xRight = 1.175f;

        // Glowing chamber floor reflection (spans interior octagon including corner slit bases)
        drawGradQuadY(vc, mat, -0.17f, yBot, -0.17f, 0.44f, 1.17f,
                leftLow, aFloor, midLeftLow, aFloor);
        drawGradQuadY(vc, mat, 0.44f, yBot, -0.17f, 0.56f, 1.17f,
                midLeftLow, aFloor, midRightLow, aFloor);
        drawGradQuadY(vc, mat, 0.56f, yBot, -0.17f, 1.17f, 1.17f,
                midRightLow, aFloor, rightLow, aFloor);

        // Soft glowing chamber ceiling reflection
        drawGradQuadY(vc, mat, -0.17f, yTop, -0.17f, 0.44f, 1.17f,
                leftTop, aCeil, midLeftTop, aCeil);
        drawGradQuadY(vc, mat, 0.44f, yTop, -0.17f, 0.56f, 1.17f,
                midLeftTop, aCeil, midRightTop, aCeil);
        drawGradQuadY(vc, mat, 0.56f, yTop, -0.17f, 1.17f, 1.17f,
                midRightTop, aCeil, rightTop, aCeil);

        // Back inner wall (z = 1.175): lower intense hearth glow -> upper soft reflection
        drawVerticalWallQuad(vc, mat, 0.0f, zBack, 0.44f, zBack, yBot, yMid,
                leftLow, aWallLow, midLeftLow, aWallLow, leftMid, aWallMid, midLeftMid, aWallMid);
        drawVerticalWallQuad(vc, mat, 0.0f, zBack, 0.44f, zBack, yMid, yTop,
                leftMid, aWallMid, midLeftMid, aWallMid, leftTop, aWallTop, midLeftTop, aWallTop);

        drawVerticalWallQuad(vc, mat, 0.44f, zBack, 0.56f, zBack, yBot, yMid,
                midLeftLow, aWallLow, midRightLow, aWallLowR, midLeftMid, aWallMid, midRightMid, aWallMidR);
        drawVerticalWallQuad(vc, mat, 0.44f, zBack, 0.56f, zBack, yMid, yTop,
                midLeftMid, aWallMid, midRightMid, aWallMidR, midLeftTop, aWallTop, midRightTop, aWallTopR);

        drawVerticalWallQuad(vc, mat, 0.56f, zBack, 1.0f, zBack, yBot, yMid,
                midRightLow, aWallLowR, rightLow, aWallLowR, midRightMid, aWallMidR, rightMid, aWallMidR);
        drawVerticalWallQuad(vc, mat, 0.56f, zBack, 1.0f, zBack, yMid, yTop,
                midRightMid, aWallMidR, rightMid, aWallMidR, midRightTop, aWallTopR, rightTop, aWallTopR);

        // Left & Right side inner walls + back diagonal chamfer inner walls
        drawVerticalWallQuad(vc, mat, xLeft, 0.0f, xLeft, 0.99f, yBot, yMid,
                leftLow, aWallLow, leftLow, aWallLow, leftMid, aWallMid, leftMid, aWallMid);
        drawVerticalWallQuad(vc, mat, xLeft, 0.0f, xLeft, 0.99f, yMid, yTop,
                leftMid, aWallMid, leftMid, aWallMid, leftTop, aWallTop, leftTop, aWallTop);
        drawVerticalWallQuad(vc, mat, xLeft, 0.99f, 0.0f, zBack, yBot, yMid,
                leftLow, aWallLow, leftLow, aWallLow, leftMid, aWallMid, leftMid, aWallMid);
        drawVerticalWallQuad(vc, mat, xLeft, 0.99f, 0.0f, zBack, yMid, yTop,
                leftMid, aWallMid, leftMid, aWallMid, leftTop, aWallTop, leftTop, aWallTop);

        drawVerticalWallQuad(vc, mat, xRight, 0.0f, xRight, 0.99f, yBot, yMid,
                rightLow, aWallLowR, rightLow, aWallLowR, rightMid, aWallMidR, rightMid, aWallMidR);
        drawVerticalWallQuad(vc, mat, xRight, 0.0f, xRight, 0.99f, yMid, yTop,
                rightMid, aWallMidR, rightMid, aWallMidR, rightTop, aWallTopR, rightTop, aWallTopR);
        drawVerticalWallQuad(vc, mat, 1.0f, zBack, xRight, 0.99f, yBot, yMid,
                rightLow, aWallLowR, rightLow, aWallLowR, rightMid, aWallMidR, rightMid, aWallMidR);
        drawVerticalWallQuad(vc, mat, 1.0f, zBack, xRight, 0.99f, yMid, yTop,
                rightMid, aWallMidR, rightMid, aWallMidR, rightTop, aWallTopR, rightTop, aWallTopR);

        // Subtle inner doorway jamb & sill reflection inside the front frame
        drawVerticalWallQuad(vc, mat, 0.141f, -0.32f, 0.141f, -0.18f, -0.042f, 0.608f,
                leftMid, 95, leftLow, 115, leftTop, 45, leftMid, 55);
        drawVerticalWallQuad(vc, mat, 0.859f, -0.32f, 0.859f, -0.18f, -0.042f, 0.608f,
                rightMid, 95, rightLow, 115, rightTop, 45, rightMid, 55);
        drawGradQuadY(vc, mat, 0.14f, -0.041f, -0.32f, 0.86f, -0.18f,
                leftMid, 82, rightMid, 82);

        poseStack.popPose();
    }

    private void renderDualFlames(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                  PoseStack poseStack, MultiBufferSource bufferSource) {
        boolean ord = be.isOrdinaryLit();
        boolean soul = be.isSoulLit();
        if (!ord && !soul) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();
        float baseY = -0.095f;

        if (ord && !soul) {
            drawEmberBed(vc, mat, -0.12f, 1.12f, -0.12f, 0.96f, baseY, 0xFF4508, 0xFFAE34, time);
            drawWideFlameField(vc, mat, baseY, time, false, 0xFF3A00, 0xFF8C1A, 0xFFE86B, -1.0f, 1.0f);
        } else if (soul && !ord) {
            drawEmberBed(vc, mat, -0.12f, 1.12f, -0.12f, 0.96f, baseY, 0x0580D8, 0x5CE8FF, time + 9.0f);
            drawWideFlameField(vc, mat, baseY, time + 9.0f, false, 0x0470D8, 0x16CEFF, 0xD8FFFF, -1.0f, 1.0f);
        } else {
            // Dual flames coexisting side-by-side & mingling across wide floor (shining out both corner slits)
            drawEmberBed(vc, mat, -0.12f, 0.50f, -0.12f, 0.96f, baseY, 0xFF4508, 0xFFAE34, time);
            drawEmberBed(vc, mat, 0.50f, 1.12f, -0.12f, 0.96f, baseY, 0x0580D8, 0x5CE8FF, time + 13.0f);
            drawWideFlameField(vc, mat, baseY, time, true, 0xFF3A00, 0xFF8C1A, 0xFFE86B, -0.08f, 0.48f);
            drawWideFlameField(vc, mat, baseY, time + 17.0f, true, 0x0470D8, 0x16CEFF, 0xD8FFFF, 0.52f, 1.08f);
        }

        poseStack.popPose();
    }

    private static void drawEmberBed(VertexConsumer vc, Matrix4f mat, float minX, float maxX,
                                     float minZ, float maxZ, float baseY, int edgeRgb, int hotRgb, float time) {
        float pulse = 0.85f + 0.15f * Mth.sin(time * 0.25f);
        drawColoredBox(vc, mat, minX, baseY, minZ, maxX, baseY + 0.025f, maxZ,
                (edgeRgb >> 16) & 0xFF, (edgeRgb >> 8) & 0xFF, edgeRgb & 0xFF, Math.round(145 * pulse));
        float padX = (maxX - minX) * 0.16f;
        float padZ = (maxZ - minZ) * 0.16f;
        drawColoredBox(vc, mat, minX + padX, baseY + 0.004f, minZ + padZ,
                maxX - padX, baseY + 0.04f, maxZ - padZ,
                (hotRgb >> 16) & 0xFF, (hotRgb >> 8) & 0xFF, hotRgb & 0xFF, Math.round(185 * pulse));
    }

    private static void drawWideFlameField(VertexConsumer vc, Matrix4f mat, float baseY, float time,
                                           boolean halfField, int outerRgb, int midRgb, int coreRgb,
                                           float rangeMinX, float rangeMaxX) {
        float[][] layout = halfField
                ? new float[][]{
                {0.12f, 0.06f, 0.92f}, {0.42f, 0.16f, 1.08f}, {0.78f, 0.22f, 0.96f},
                {0.25f, 0.48f, 1.04f}, {0.64f, 0.46f, 1.15f}, {0.90f, 0.58f, 0.90f},
                {0.20f, 0.80f, 0.88f}, {0.55f, 0.82f, 0.98f}
        }
                : new float[][]{
                {0.05f, 0.04f, 0.92f}, {0.28f, 0.14f, 1.05f}, {0.50f, 0.18f, 1.14f},
                {0.72f, 0.14f, 1.05f}, {0.95f, 0.04f, 0.92f},
                {0.12f, 0.46f, 1.02f}, {0.38f, 0.48f, 1.18f}, {0.62f, 0.48f, 1.18f},
                {0.88f, 0.46f, 1.02f},
                {0.24f, 0.80f, 0.92f}, {0.50f, 0.84f, 1.04f}, {0.76f, 0.80f, 0.92f}
        };

        float minX = halfField ? rangeMinX : -0.02f;
        float maxX = halfField ? rangeMaxX : 1.02f;

        for (int i = 0; i < layout.length; i++) {
            float u = layout[i][0];
            float v = layout[i][1];
            float scale = layout[i][2];
            float fx = Mth.lerp(u, minX, maxX);
            float fz = Mth.lerp(v, -0.02f, 0.88f);
            float phase = time * 0.28f + i * 1.37f;
            float swayX = Mth.sin(phase * 1.15f) * 0.032f;
            float swayZ = Mth.cos(phase * 0.95f) * 0.032f;
            float totalH = (0.135f + 0.055f * (0.5f + 0.5f * Mth.sin(phase * 1.8f))) * scale;

            drawVoxelFlameTongue(vc, mat, fx + swayX, baseY, fz + swayZ, totalH, scale, phase,
                    outerRgb, midRgb, coreRgb);
        }
    }

    private static void drawVoxelFlameTongue(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                             float totalH, float scale, float phase,
                                             int outerRgb, int midRgb, int coreRgb) {
        int or = (outerRgb >> 16) & 0xFF, og = (outerRgb >> 8) & 0xFF, ob = outerRgb & 0xFF;
        int mr = (midRgb >> 16) & 0xFF, mg = (midRgb >> 8) & 0xFF, mb = midRgb & 0xFF;
        int cr = (coreRgb >> 16) & 0xFF, cg = (coreRgb >> 8) & 0xFF, cb = coreRgb & 0xFF;

        float wOuter = 0.088f * scale;
        float wMid = 0.060f * scale;
        float wTip = 0.030f * scale;
        float wCore = 0.034f * scale;

        // 1. Wide crimson/deep-azure outer aura base
        drawColoredBox(vc, mat, cx - wOuter, baseY, cz - wOuter,
                cx + wOuter, baseY + totalH * 0.58f, cz + wOuter, or, og, ob, 120);
        // 2. Stepped mid flame tongue + tapered licking tip
        drawColoredBox(vc, mat, cx - wMid, baseY + 0.01f, cz - wMid,
                cx + wMid, baseY + totalH * 0.82f, cz + wMid, mr, mg, mb, 165);
        float tipLean = Mth.sin(phase * 2.1f) * 0.018f;
        drawColoredBox(vc, mat, cx + tipLean - wTip, baseY + totalH * 0.60f, cz + tipLean - wTip,
                cx + tipLean + wTip, baseY + totalH, cz + tipLean + wTip, mr, mg, mb, 150);
        // 3. Intense white-gold / white-cyan flame heart
        drawColoredBox(vc, mat, cx - wCore, baseY + 0.015f, cz - wCore,
                cx + wCore, baseY + totalH * 0.62f, cz + wCore, cr, cg, cb, 230);
        // 4. Tiny rising spark above flame tip
        float sparkOffset = ((phase * 0.14f) % 1.0f);
        float sparkY = baseY + totalH + sparkOffset * 0.08f;
        int sparkAlpha = Mth.clamp(Math.round((1.0f - sparkOffset) * 200.0f), 0, 220);
        if (sparkAlpha > 15) {
            drawColoredBox(vc, mat, cx + tipLean - 0.013f, sparkY, cz + tipLean - 0.013f,
                    cx + tipLean + 0.013f, sparkY + 0.024f, cz + tipLean + 0.013f, cr, cg, cb, sparkAlpha);
        }
    }

    private void renderChamberContents(AlchemyFurnaceBlockEntity be, float time, PoseStack poseStack,
                                       MultiBufferSource bufferSource, int packedOverlay, boolean lowDetail) {
        double cx = 0.5;
        double cy = 0.34;
        double cz = 0.44;
        float chamberScale = 1.15f;

        List<ItemStack> present = new ArrayList<>();
        for (ItemStack stack : be.getIngredients()) {
            if (!stack.isEmpty()) {
                present.add(stack);
            }
        }

        List<ItemStack> outputs = be.getOutputs();
        if (present.isEmpty() && !outputs.isEmpty()) {
            // Pill condensed and batch finished: show ONLY the clean finished pill with zero leftover melting/aura sphere
            renderFloatingPill(outputs.get(outputs.size() - 1), cx, cy + Mth.sin(time * 0.09f) * 0.025f, cz,
                    0.62f * chamberScale, time, be, poseStack, bufferSource, packedOverlay);
            flushItemSheets(bufferSource);
            return;
        }

        if (present.isEmpty()) {
            return;
        }

        if (!outputs.isEmpty() && be.getBrewProgress() == 0) {
            renderFloatingPill(outputs.get(outputs.size() - 1), cx, cy + 0.13 + Mth.sin(time * 0.09f) * 0.02f, cz,
                    0.46f * chamberScale, time, be, poseStack, bufferSource, packedOverlay);
        }

        AlchemyFurnaceBlockEntity.AlchemyStage stage = be.getStage();

        // Stage MELTING_MAIN: main ingredients [0 .. meltedMainCount-1] spiral inward and melt into a central molten liquid sphere
        if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN) {
            float m = Mth.clamp(be.getMeltTicks() / (float) Math.max(1, be.getMeltDurationTicks()), 0.0f, 1.0f);
            int mainLimit = be.getMeltedMainCount() > 0 ? be.getMeltedMainCount() : AlchemyFurnaceBlockEntity.MAX_MAIN_SLOTS;
            List<ItemStack> mainItems = new ArrayList<>();
            List<ItemStack> preloadedAux = new ArrayList<>();
            for (int i = 0; i < AlchemyFurnaceBlockEntity.INGREDIENT_SLOTS; i++) {
                ItemStack s = be.getIngredients().get(i);
                if (s.isEmpty()) {
                    continue;
                }
                if (i < mainLimit) {
                    mainItems.add(s);
                } else {
                    preloadedAux.add(s);
                }
            }
            float baseRadius = mainItems.size() <= 1 ? 0.0f : Math.min(0.26f, (0.15f + 0.018f * mainItems.size()) * chamberScale);
            float orbitRadius = baseRadius * (1.0f - (float) Math.pow(m, 1.25));
            float spin = 2.4f + m * 6.5f;

            for (int i = 0; i < mainItems.size(); i++) {
                double angle = Math.toRadians(time * spin + (360.0 / mainItems.size()) * i + m * 200.0f);
                double ix = cx + Math.cos(angle) * orbitRadius;
                double iz = cz + Math.sin(angle) * orbitRadius;
                double iy = cy + Math.sin(time * 0.16 + i * 2.1) * 0.03 * (1.0f - m);
                if (m < 0.92f) {
                    float scale = 0.36f * chamberScale * (1.0f - m * 0.9f);
                    poseStack.pushPose();
                    poseStack.translate(ix, iy, iz);
                    poseStack.mulPose(Axis.YP.rotationDegrees(time * (3.0f + m * 6.0f) + i * 60.0f));
                    poseStack.scale(scale, scale, scale);
                    itemRenderer.renderStatic(mainItems.get(i), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, packedOverlay,
                            poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong() + i);
                    poseStack.popPose();
                }
            }
            for (int i = 0; i < preloadedAux.size(); i++) {
                double ang = Math.toRadians(time * 2.2f + (360.0 / preloadedAux.size()) * i);
                double ax = cx + Math.cos(ang) * 0.26f;
                double az = cz + Math.sin(ang) * 0.26f;
                double ay = cy + Math.sin(time * 0.15 + i * 2.4) * 0.035;
                float scale = 0.32f * chamberScale;
                poseStack.pushPose();
                poseStack.translate(ax, ay, az);
                poseStack.mulPose(Axis.YP.rotationDegrees(time * 3.0f + i * 75.0f));
                poseStack.scale(scale, scale, scale);
                itemRenderer.renderStatic(preloadedAux.get(i), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, packedOverlay,
                        poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong() + 100 + i);
                poseStack.popPose();
            }
            flushItemSheets(bufferSource);

            if (m > 0.15f) {
                float liquidR = Mth.lerp((m - 0.15f) / 0.85f, 0.05f, 0.145f) * chamberScale;
                drawDualLayerSphere(poseStack, bufferSource, cx, cy, cz,
                        liquidR * 0.62f, liquidR * 1.18f, 0xFFD966, 0.55f + 0.35f * m, time, lowDetail);
            }
            return;
        }

        // Stage AUX_TUNING (or CONDENSING after manual melt): show central molten liquid sphere + orbiting aux items
        if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                || (stage == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING && be.getMeltedMainCount() > 0 && !be.isPlaqueReady())) {
            int mainCount = be.getMeltedMainCount();
            List<ItemStack> auxItems = new ArrayList<>();
            for (int i = mainCount; i < AlchemyFurnaceBlockEntity.INGREDIENT_SLOTS; i++) {
                ItemStack s = be.getIngredients().get(i);
                if (!s.isEmpty()) {
                    auxItems.add(s);
                }
            }

            float p = (stage == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING && be.getBrewTargetTicks() > 0)
                    ? Mth.clamp((float) be.getBrewProgress() / be.getBrewTargetTicks(), 0.0f, 1.0f)
                    : 0.0f;
            float auxMerge = p <= 0.25f ? 0.0f : Mth.clamp((p - 0.25f) / 0.55f, 0.0f, 1.0f);
            float condenseT = p <= 0.82f ? 0.0f : Mth.clamp((p - 0.82f) / 0.18f, 0.0f, 1.0f);

            float auxRadius = 0.26f * (1.0f - auxMerge);
            for (int i = 0; i < auxItems.size(); i++) {
                double ang = Math.toRadians(time * (2.2f + p * 5.0f) + (360.0 / Math.max(1, auxItems.size())) * i);
                double ax = cx + Math.cos(ang) * auxRadius;
                double az = cz + Math.sin(ang) * auxRadius;
                double ay = cy + Math.sin(time * 0.15 + i * 2.4) * 0.035 * (1.0f - auxMerge);
                if (auxMerge < 0.92f) {
                    float scale = 0.32f * chamberScale * (1.0f - auxMerge * 0.85f);
                    poseStack.pushPose();
                    poseStack.translate(ax, ay, az);
                    poseStack.mulPose(Axis.YP.rotationDegrees(time * 3.0f + i * 75.0f));
                    poseStack.scale(scale, scale, scale);
                    itemRenderer.renderStatic(auxItems.get(i), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, packedOverlay,
                            poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong() + 100 + i);
                    poseStack.popPose();
                }
            }
            flushItemSheets(bufferSource);

            int liquidColor = be.isTurbidLiquid()
                    ? 0x6B6F73
                    : (condenseT > 0.35f ? blendColors(be.getAuraColor(), 0xFFFFFF, condenseT * 0.65f) : be.getAuraColor());
            double bobY = cy + Mth.sin(time * 0.11f) * 0.02;
            float baseR = be.isTurbidLiquid() ? 0.135f : 0.145f;
            float liquidR = (condenseT > 0.0f ? Mth.lerp(condenseT, baseR, 0.075f) : baseR + Mth.sin(time * 0.22f) * 0.008f) * chamberScale;
            float alpha = be.isTurbidLiquid() ? 0.82f : 0.94f;
            drawDualLayerSphere(poseStack, bufferSource, cx, bobY, cz,
                    liquidR * 0.62f, liquidR * 1.18f, liquidColor, alpha, time, lowDetail);
            return;
        }

        // MAIN_LOADING or plaque-direct CONDENSING: classic 4-phase orbit -> melt -> merge -> condense animation

        float p = be.getBrewTargetTicks() > 0
                ? Mth.clamp((float) be.getBrewProgress() / be.getBrewTargetTicks(), 0.0f, 1.0f)
                : 0.0f;

        float spinSpeed = 1.6f + (be.isAnyFlameLit() ? 1.8f : 0.0f) + p * 5.2f;
        float baseRadius = present.size() == 1
                ? 0.0f
                : Math.min(0.285f, (0.16f + 0.018f * present.size()) * chamberScale);

        // 4-Phase Melt & Coalesce Animation:
        // 0.00..0.28: Orbit & heat softening
        // 0.28..0.65: Ingredients shrink/melt into colored glowing liquid spheres
        // 0.65..0.92: Liquid spheres spiral inward and fuse into central pill embryo sphere
        // 0.92..1.00: Embryo compresses tightly & flashes before condensing into pill
        float meltT = p <= 0.28f ? 0.0f : Mth.clamp((p - 0.28f) / 0.37f, 0.0f, 1.0f);
        float mergeT = p <= 0.65f ? 0.0f : Mth.clamp((p - 0.65f) / 0.27f, 0.0f, 1.0f);
        float condenseT = p <= 0.92f ? 0.0f : Mth.clamp((p - 0.92f) / 0.08f, 0.0f, 1.0f);
        float orbitRadius = baseRadius * (1.0f - (float) Math.pow(mergeT, 1.35));

        double[] ixArr = new double[present.size()];
        double[] iyArr = new double[present.size()];
        double[] izArr = new double[present.size()];

        for (int i = 0; i < present.size(); i++) {
            double angle = Math.toRadians(time * spinSpeed + (360.0 / present.size()) * i + mergeT * 240.0f);
            ixArr[i] = cx + Math.cos(angle) * orbitRadius;
            izArr[i] = cz + Math.sin(angle) * orbitRadius;
            iyArr[i] = cy + Math.sin(time * 0.13 + i * 2.1) * 0.03 * (1.0f - mergeT);

            if (meltT < 0.99f) {
                float slotSize = present.size() >= 6 ? 0.31f : 0.38f;
                float itemScale = slotSize * chamberScale * (1.0f - meltT * 0.95f);
                poseStack.pushPose();
                poseStack.translate(ixArr[i], iyArr[i], izArr[i]);
                poseStack.mulPose(Axis.YP.rotationDegrees(time * (2.5f + p * 6.0f) + i * 60.0f));
                poseStack.scale(itemScale, itemScale, itemScale);
                itemRenderer.renderStatic(present.get(i), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, packedOverlay,
                        poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong() + i);
                poseStack.popPose();
            }
        }
        flushItemSheets(bufferSource);

        for (int i = 0; i < present.size(); i++) {
            if (p > 0.04f && mergeT < 0.98f) {
                float growFactor = p <= 0.28f ? (p / 0.28f) * 0.25f : Mth.lerp(meltT, 0.25f, 1.0f);
                float orbRadius = (0.085f * chamberScale) * growFactor * (1.0f - mergeT * 0.65f);
                int orbColor = ingredientOrbColor(present.get(i), i);
                float orbAlpha = Mth.clamp(0.45f + meltT * 0.45f, 0.0f, 0.92f) * (1.0f - mergeT * 0.5f);
                drawDualLayerSphere(poseStack, bufferSource, ixArr[i], iyArr[i], izArr[i],
                        orbRadius * 0.58f, orbRadius * 1.15f, orbColor, orbAlpha, time + i * 11.0f, lowDetail);
            }
        }

        if (mergeT > 0.0f) {
            float embryoRadius;
            float embryoAlpha;
            if (condenseT <= 0.0f) {
                embryoRadius = Mth.lerp(mergeT, 0.045f, 0.15f) * chamberScale;
                embryoAlpha = Mth.lerp(mergeT, 0.45f, 0.94f);
            } else {
                float pulse = Mth.sin(time * 1.5f) * 0.015f * chamberScale;
                embryoRadius = Mth.lerp(condenseT, 0.15f, 0.07f) * chamberScale + pulse;
                embryoAlpha = 0.96f;
            }
            int mixedColor = condenseT > 0.35f ? blendColors(be.getAuraColor(), 0xFFFFFF, condenseT * 0.65f) : be.getAuraColor();
            drawDualLayerSphere(poseStack, bufferSource, cx, cy, cz,
                    embryoRadius * 0.62f, embryoRadius * 1.2f, mixedColor, embryoAlpha, time, lowDetail);
        }
    }

    private void renderRotatingRuneRing(AlchemyFurnaceBlockEntity be, float time, PoseStack poseStack, MultiBufferSource bufferSource) {
        float ringRadius = 1.56f;
        float ringY = 0.28f;
        float rotSpeed = be.getBrewProgress() > 0 ? 1.45f : 0.65f;
        float baseAngle = time * rotSpeed;
        float quadHalf = 0.11f;

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(RUNES_TEX));
        int tint = (!be.hasNoIngredients() && be.isThermalEvaluationActive())
                ? thermalGlowColor(be.getThermalState(), time)
                : (be.isSoulLit() && !be.isOrdinaryLit() ? 0x99F3FF : 0xFFE382);
        int r = (tint >> 16) & 0xFF;
        int g = (tint >> 8) & 0xFF;
        int b = tint & 0xFF;

        for (int i = 0; i < RUNE_COUNT; i++) {
            float angleDeg = baseAngle + (360.0f / RUNE_COUNT) * i;
            float angleRad = (float) Math.toRadians(angleDeg);
            float rx = 0.5f + Mth.cos(angleRad) * ringRadius;
            float rz = 0.5f + Mth.sin(angleRad) * ringRadius;
            float ry = ringY + Mth.sin(time * 0.1f + i * 0.7f) * 0.035f;

            int glyphIdx = (i * 5) % 16;
            float u1 = (glyphIdx % 4) * 0.25f;
            float v1 = (glyphIdx / 4) * 0.25f;
            float u2 = u1 + 0.25f;
            float v2 = v1 + 0.25f;
            int alpha = (int) (185 + 55 * Mth.sin(time * 0.14f + i));

            poseStack.pushPose();
            poseStack.translate(rx, ry, rz);
            poseStack.mulPose(Axis.YP.rotationDegrees(-angleDeg + 90.0f));
            PoseStack.Pose pose = poseStack.last();

            vc.addVertex(pose, -quadHalf, -quadHalf, 0.0f).setColor(r, g, b, alpha).setUv(u1, v2)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, -quadHalf, quadHalf, 0.0f).setColor(r, g, b, alpha).setUv(u1, v1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, quadHalf, quadHalf, 0.0f).setColor(r, g, b, alpha).setUv(u2, v1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, quadHalf, -quadHalf, 0.0f).setColor(r, g, b, alpha).setUv(u2, v2)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);

            poseStack.popPose();
        }
    }

    private void renderGlassSealWindow(AlchemyFurnaceBlockEntity be, boolean sealed, Direction facing, float partialTick,
                                       float time, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float target = sealed ? 1.0f : 0.0f;
        float current = sealAnimMap.getOrDefault(be, target);
        current = Mth.lerp(Math.min(1.0f, partialTick * 0.25f + 0.14f), current, target);
        if (Math.abs(current - target) < 0.005f) {
            current = target;
        }
        sealAnimMap.put(be, current);
        if (current <= 0.01f) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        // Overheated hard-cutoff sensory cue: subtle high-frequency glass vibration
        float vibX = 0.0f;
        float vibY = 0.0f;
        if (be.isAnyFlameLit() && !be.hasNoIngredients() && be.isThermalEvaluationActive()
                && be.getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERHEATED) {
            vibX = Mth.sin(time * 3.1f) * 0.008f;
            vibY = Mth.cos(time * 2.7f) * 0.006f;
        }

        // Front octagonal window opening spans x=[2.2..13.8]/16 (0.1375..0.8625), y=[-0.7..9.8]/16 (-0.04375..0.6125), z=-4.2/16 (-0.2625)
        float x1 = 0.135f + vibX;
        float x2 = 0.865f + vibX;
        float yBottom = -0.045f + vibY;
        float yTopFull = 0.615f + vibY;
        float yTop = Mth.lerp(current, yBottom, yTopFull);
        float z = -0.26f;

        // Use depth-write-disabled translucent emissive render type so Iris/shader pipelines never
        // let the sealed crystal pane depth-cull inner flames, wall glow, liquid spheres, or condensed pills.
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(GLASS_TEX, false));
        PoseStack.Pose pose = poseStack.last();
        int lightLevel = Math.max(LightTexture.block(packedLight), LightTexture.sky(packedLight));
        float brightness = Mth.lerp(lightLevel / 15.0f, 0.48f, 0.88f);
        int rgb = Math.round(255.0f * brightness);
        int alpha = Math.round(current * 215.0f);

        vc.addVertex(pose, x1, yBottom, z).setColor(rgb, rgb, rgb, alpha).setUv(0.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x1, yTop, z).setColor(rgb, rgb, rgb, alpha).setUv(0.0f, 1.0f - current)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x2, yTop, z).setColor(rgb, rgb, rgb, alpha).setUv(1.0f, 1.0f - current)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x2, yBottom, z).setColor(rgb, rgb, rgb, alpha).setUv(1.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);

        poseStack.popPose();
    }

    private void drawDualLayerSphere(PoseStack poseStack, MultiBufferSource bufferSource,
                                     double x, double y, double z,
                                     float innerRadius, float outerRadius, int rgb, float alpha, float time, boolean lowDetail) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int outerAlpha = Mth.clamp(Math.round(alpha * 115.0f), 0, 255);
        int innerAlpha = Mth.clamp(Math.round(alpha * 235.0f), 0, 255);
        int latSteps = lowDetail ? 5 : SPHERE_LAT;
        int lonSteps = lowDetail ? 8 : SPHERE_LON;

        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.2f));
        poseStack.mulPose(Axis.XP.rotationDegrees(time * 1.3f));

        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());

        drawUvSphere(vc, mat, outerRadius, r, g, b, outerAlpha, latSteps, lonSteps);
        drawUvSphere(vc, mat, innerRadius, Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60), innerAlpha, latSteps, lonSteps);

        poseStack.popPose();
    }

    private static void drawUvSphere(VertexConsumer vc, Matrix4f mat, float radius, int r, int g, int b, int a, int latSteps, int lonSteps) {
        for (int lat = 0; lat < latSteps; lat++) {
            float theta1 = (float) (Math.PI * lat / latSteps);
            float theta2 = (float) (Math.PI * (lat + 1) / latSteps);
            float y1 = Mth.cos(theta1) * radius;
            float y2 = Mth.cos(theta2) * radius;
            float ring1 = Mth.sin(theta1) * radius;
            float ring2 = Mth.sin(theta2) * radius;

            for (int lon = 0; lon < lonSteps; lon++) {
                float phi1 = (float) (2.0 * Math.PI * lon / lonSteps);
                float phi2 = (float) (2.0 * Math.PI * (lon + 1) / lonSteps);

                float x11 = Mth.cos(phi1) * ring1, z11 = Mth.sin(phi1) * ring1;
                float x12 = Mth.cos(phi2) * ring1, z12 = Mth.sin(phi2) * ring1;
                float x21 = Mth.cos(phi1) * ring2, z21 = Mth.sin(phi1) * ring2;
                float x22 = Mth.cos(phi2) * ring2, z22 = Mth.sin(phi2) * ring2;

                vc.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                vc.addVertex(mat, x21, y2, z21).setColor(r, g, b, a);
                vc.addVertex(mat, x22, y2, z22).setColor(r, g, b, a);
                vc.addVertex(mat, x12, y1, z12).setColor(r, g, b, a);
            }
        }
    }

    private static void drawColoredBox(VertexConsumer vc, Matrix4f mat,
                                       float minX, float minY, float minZ,
                                       float maxX, float maxY, float maxZ,
                                       int r, int g, int b, int a) {
        vc.addVertex(mat, minX, minY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, maxY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, minY, minZ).setColor(r, g, b, a);

        vc.addVertex(mat, maxX, minY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, minY, maxZ).setColor(r, g, b, a);

        vc.addVertex(mat, minX, minY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, maxY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, minY, minZ).setColor(r, g, b, a);

        vc.addVertex(mat, maxX, minY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, minY, maxZ).setColor(r, g, b, a);

        vc.addVertex(mat, minX, maxY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, maxY, minZ).setColor(r, g, b, a);

        vc.addVertex(mat, minX, minY, maxZ).setColor(r, g, b, a);
        vc.addVertex(mat, minX, minY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, minY, minZ).setColor(r, g, b, a);
        vc.addVertex(mat, maxX, minY, maxZ).setColor(r, g, b, a);
    }

    private static void drawGradQuadY(VertexConsumer vc, Matrix4f mat,
                                      float x1, float y, float z1, float x2, float z2,
                                      int rgbLeft, int aLeft, int rgbRight, int aRight) {
        int lr = (rgbLeft >> 16) & 0xFF, lg = (rgbLeft >> 8) & 0xFF, lb = rgbLeft & 0xFF;
        int rr = (rgbRight >> 16) & 0xFF, rg = (rgbRight >> 8) & 0xFF, rb = rgbRight & 0xFF;
        vc.addVertex(mat, x1, y, z1).setColor(lr, lg, lb, aLeft);
        vc.addVertex(mat, x1, y, z2).setColor(lr, lg, lb, aLeft);
        vc.addVertex(mat, x2, y, z2).setColor(rr, rg, rb, aRight);
        vc.addVertex(mat, x2, y, z1).setColor(rr, rg, rb, aRight);
    }

    private static void drawVerticalWallQuad(VertexConsumer vc, Matrix4f mat,
                                             float x1, float z1, float x2, float z2,
                                             float yBot, float yTop,
                                             int rgbBL, int aBL, int rgbBR, int aBR,
                                             int rgbTL, int aTL, int rgbTR, int aTR) {
        vc.addVertex(mat, x1, yBot, z1).setColor((rgbBL >> 16) & 0xFF, (rgbBL >> 8) & 0xFF, rgbBL & 0xFF, aBL);
        vc.addVertex(mat, x1, yTop, z1).setColor((rgbTL >> 16) & 0xFF, (rgbTL >> 8) & 0xFF, rgbTL & 0xFF, aTL);
        vc.addVertex(mat, x2, yTop, z2).setColor((rgbTR >> 16) & 0xFF, (rgbTR >> 8) & 0xFF, rgbTR & 0xFF, aTR);
        vc.addVertex(mat, x2, yBot, z2).setColor((rgbBR >> 16) & 0xFF, (rgbBR >> 8) & 0xFF, rgbBR & 0xFF, aBR);
    }

    private void renderMountedPlaque(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                     PoseStack poseStack, MultiBufferSource bufferSource,
                                     int packedLight, int packedOverlay) {
        ItemStack plaque = be.getMountedPlaque();
        if (plaque.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        // Hang cleanly against front upper collar signboard just above waist cornice
        float gentleSway = Mth.sin(time * 0.06f) * 1.4f;
        poseStack.translate(0.5, 0.96, -0.375);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(gentleSway));
        float plaqueScale = 0.38f;
        poseStack.scale(plaqueScale, plaqueScale, plaqueScale);

        itemRenderer.renderStatic(plaque, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong() + 99);
        flushItemSheets(bufferSource);
        poseStack.popPose();
    }

    private void renderTribulationSkyVortex(AlchemyFurnaceBlockEntity be, float time,
                                            PoseStack poseStack, MultiBufferSource bufferSource) {
        float intensity = be.getCloudIntensity();
        int warn = be.getTribulationWarningTicks();
        int flash = be.getCloudFlashTicks();
        int vortexTier = be.getSkyVortexTier();
        if (intensity <= 0.005f && warn <= 0 && flash <= 0) {
            return;
        }

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        if (intensity > 0.005f && vortexTier > 0) {
            float heightOffset = be.getSkyVortexHeightOffset();
            float fullRadius = be.getSkyVortexDiameter() * 0.5f;
            float openScale = Mth.clamp(intensity * 1.15f, 0.14f, 1.0f);
            float outerR = fullRadius * openScale;
            float rimWidth = switch (vortexTier) {
                case 3 -> 1.25f;
                case 2 -> 0.72f;
                default -> 0.42f;
            };
            float innerR = Math.max(0.35f, outerR - rimWidth * openScale);
            float vortexY = heightOffset + Mth.sin(time * 0.045f) * 0.25f;

            int rimRgb = vortexTier >= 3 ? 0xFFD94A : be.getAuraColor();
            float flashBoost = flash > 0 ? Mth.clamp(flash / 8.0f, 0.0f, 1.0f) : 0.0f;
            float alphaWeight = Mth.clamp(intensity * 1.25f, 0.0f, 1.0f);
            int highlightRgb = blendColors(rimRgb, 0xFFFFFF, 0.40f + flashBoost * 0.45f);

            // 1. Pitch-black abyss core disc (outer dark rim transitions into deep abyssal black)
            int coreAlpha = Math.round(242 * alphaWeight);
            int edgeAbyssRgb = blendColors(0x06040C, rimRgb, 0.08f + flashBoost * 0.25f);
            drawHorizontalRingDisc(poseStack, vc, vortexY + 0.06f, 0.001f, innerR * 0.62f,
                    0x040307, coreAlpha, 0x05030B, coreAlpha, 48, 0.0f);
            drawHorizontalRingDisc(poseStack, vc, vortexY + 0.05f, innerR * 0.62f, innerR * 1.02f,
                    0x05030B, coreAlpha, edgeAbyssRgb, Math.round(230 * alphaWeight), 48, 0.0f);

            // 2. Vibrant glowing edge ring + outer diffused halo (efficacy color, or gold at 20-block tier)
            float glowPulse = 0.85f + 0.15f * Mth.sin(time * 0.18f);
            int ringAlpha = Math.min(255, Math.round((215 + 40 * flashBoost) * alphaWeight * glowPulse));
            drawHorizontalRingDisc(poseStack, vc, vortexY, innerR, outerR,
                    highlightRgb, ringAlpha, rimRgb, ringAlpha, 48, time * 0.012f);

            float haloOuterR = outerR + rimWidth * 1.05f * openScale;
            drawHorizontalRingDisc(poseStack, vc, vortexY + 0.02f, outerR * 0.99f, haloOuterR,
                    rimRgb, Math.round(145 * alphaWeight * glowPulse), rimRgb, 0, 48, 0.0f);

            // Rotating inner rune-arc bands along the black void rim for Xianxia array feel
            drawSegmentedSpinRing(poseStack, vc, vortexY - 0.03f, innerR * 0.88f, innerR * 0.98f,
                    highlightRgb, Math.round(185 * alphaWeight), 12, time * 0.75f);

            // 3. Churning jagged lightning arcs inside the pitch-black abyss & focus beam to cauldron
            renderVortexChurningLightning(poseStack, vc, time, vortexY, innerR, vortexTier, rimRgb,
                    intensity, warn, flashBoost, alphaWeight);
        }

        if (warn > 0) {
            renderGourdWarningArcs(poseStack, vc, time, warn);
        }
    }

    private static void drawHorizontalRingDisc(PoseStack poseStack, VertexConsumer vc, float y,
                                               float innerRadius, float outerRadius,
                                               int innerRgb, int innerAlpha,
                                               int outerRgb, int outerAlpha,
                                               int segments, float angleOffset) {
        if (outerRadius <= innerRadius || (innerAlpha <= 0 && outerAlpha <= 0)) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        int ir = (innerRgb >> 16) & 0xFF, ig = (innerRgb >> 8) & 0xFF, ib = innerRgb & 0xFF;
        int or = (outerRgb >> 16) & 0xFF, og = (outerRgb >> 8) & 0xFF, ob = outerRgb & 0xFF;

        for (int i = 0; i < segments; i++) {
            float a0 = angleOffset + (float) (i * Math.PI * 2.0 / segments);
            float a1 = angleOffset + (float) ((i + 1) * Math.PI * 2.0 / segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            vc.addVertex(mat, 0.5f + c0 * innerRadius, y, 0.5f + s0 * innerRadius).setColor(ir, ig, ib, innerAlpha);
            vc.addVertex(mat, 0.5f + c0 * outerRadius, y, 0.5f + s0 * outerRadius).setColor(or, og, ob, outerAlpha);
            vc.addVertex(mat, 0.5f + c1 * outerRadius, y, 0.5f + s1 * outerRadius).setColor(or, og, ob, outerAlpha);
            vc.addVertex(mat, 0.5f + c1 * innerRadius, y, 0.5f + s1 * innerRadius).setColor(ir, ig, ib, innerAlpha);
        }
    }

    private static void drawSegmentedSpinRing(PoseStack poseStack, VertexConsumer vc, float y,
                                              float innerRadius, float outerRadius,
                                              int rgb, int alpha, int arcCount, float spinDeg) {
        if (alpha <= 0 || outerRadius <= innerRadius) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
        poseStack.translate(-0.5, 0.0, -0.5);

        Matrix4f mat = poseStack.last().pose();
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float arcSpan = (float) (Math.PI * 2.0 / arcCount) * 0.45f;
        for (int i = 0; i < arcCount; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / arcCount);
            float a1 = a0 + arcSpan;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            vc.addVertex(mat, 0.5f + c0 * innerRadius, y, 0.5f + s0 * innerRadius).setColor(r, g, b, alpha);
            vc.addVertex(mat, 0.5f + c0 * outerRadius, y, 0.5f + s0 * outerRadius).setColor(r, g, b, alpha);
            vc.addVertex(mat, 0.5f + c1 * outerRadius, y, 0.5f + s1 * outerRadius).setColor(r, g, b, alpha);
            vc.addVertex(mat, 0.5f + c1 * innerRadius, y, 0.5f + s1 * innerRadius).setColor(r, g, b, alpha);
        }
        poseStack.popPose();
    }

    private void renderVortexChurningLightning(PoseStack poseStack, VertexConsumer vc, float time,
                                               float vortexY, float innerR, int vortexTier, int rimRgb,
                                               float intensity, int warn, float flashBoost, float alphaWeight) {
        Matrix4f mat = poseStack.last().pose();
        float urgency = warn > 0
                ? Mth.clamp(1.0f - (warn / (float) AlchemyFurnaceBlockEntity.TRIBULATION_WARNING_WINDOW), 0.15f, 1.0f)
                : 0.0f;

        int boltCount = switch (vortexTier) {
            case 3 -> 12;
            case 2 -> 8;
            default -> 5;
        };
        int coreLightningRgb = vortexTier >= 3 ? 0xFFE680 : blendColors(rimRgb, 0xD2A8FF, 0.55f);
        int baseSpeed = (int) (time * (0.42f + 0.38f * intensity));
        float boltY = vortexY - 0.12f;

        for (int b = 0; b < boltCount; b++) {
            int seed = (baseSpeed + b * 29) / 2;
            float h0 = hash01(seed * 31 + b * 7);
            float h1 = hash01(seed * 57 + b * 13);
            float h2 = hash01(seed * 83 + b * 19);

            float angStart = (float) ((h0 + time * 0.008f) * Math.PI * 2.0);
            float angEnd = angStart + (1.1f + h1 * 2.2f) * (b % 2 == 0 ? 1.0f : -1.0f);
            float rStart = innerR * (0.68f + 0.25f * h1);
            float rEnd = innerR * (0.10f + 0.55f * h2);

            float sx = 0.5f + Mth.cos(angStart) * rStart;
            float sz = 0.5f + Mth.sin(angStart) * rStart;
            float ex = 0.5f + Mth.cos(angEnd) * rEnd;
            float ez = 0.5f + Mth.sin(angEnd) * rEnd;

            int segs = 5;
            float prevX = sx, prevY = boltY, prevZ = sz;
            float width = (vortexTier >= 3 ? 0.13f : (vortexTier == 2 ? 0.085f : 0.055f)) * (0.8f + 0.4f * urgency);
            int plasmaAlpha = Math.min(255, Math.round((155 + 95 * Math.max(urgency, flashBoost)) * alphaWeight));
            int whiteAlpha = Math.min(255, Math.round((195 + 60 * Math.max(urgency, flashBoost)) * alphaWeight));

            for (int s = 1; s <= segs; s++) {
                float t = s / (float) segs;
                float jScale = (s < segs) ? innerR * 0.18f : 0.0f;
                float jx = (hash01(seed * 101 + b * 17 + s * 23) - 0.5f) * 2.0f * jScale;
                float jz = (hash01(seed * 131 + b * 29 + s * 37) - 0.5f) * 2.0f * jScale;
                float jy = -0.35f * (float) Math.sin(t * Math.PI) * (0.6f + 0.6f * h2);

                float nx = Mth.lerp(t, sx, ex) + jx;
                float nz = Mth.lerp(t, sz, ez) + jz;
                float ny = boltY + jy;

                drawLightningRibbonSegment(vc, mat, prevX, prevY, prevZ, nx, ny, nz, width, coreLightningRgb, plasmaAlpha);
                drawLightningRibbonSegment(vc, mat, prevX, prevY, prevZ, nx, ny, nz, width * 0.42f, 0xFFFFFF, whiteAlpha);

                prevX = nx;
                prevY = ny;
                prevZ = nz;
            }
        }

        // Eye flash pulse on lightning impact
        if (flashBoost > 0.01f) {
            drawHorizontalRingDisc(poseStack, vc, vortexY - 0.08f, 0.001f, innerR * 0.95f,
                    0xFFFFFF, Math.round(200 * flashBoost), rimRgb, Math.round(90 * flashBoost), 36, 0.0f);
        }

        // Pre-strike descending focus conduit linking sky vortex eye down to cauldron gourd finial
        if (warn > 0 && urgency > 0.28f) {
            float beamStrength = (urgency - 0.28f) / 0.72f;
            float beamRadius = Mth.lerp(beamStrength, 0.045f, 0.14f);
            int beamAlpha = Math.min(255, Math.round(90 + 165 * beamStrength));
            int segments = 10;
            float topY = vortexY - 0.25f;
            float botY = 2.25f;
            float px = 0.5f, py = botY, pz = 0.5f;
            for (int s = 1; s <= segments; s++) {
                float t = s / (float) segments;
                float ny = Mth.lerp(t, botY, topY);
                float sway = (s < segments) ? 0.24f * (1.0f - beamStrength * 0.45f) : 0.0f;
                float nx = 0.5f + Mth.sin(time * 2.3f + s * 1.7f) * sway;
                float nz = 0.5f + Mth.cos(time * 2.1f + s * 2.1f) * sway;

                drawLightningRibbonSegment(vc, mat, px, py, pz, nx, ny, nz, beamRadius, rimRgb, beamAlpha);
                drawLightningRibbonSegment(vc, mat, px, py, pz, nx, ny, nz, beamRadius * 0.45f, 0xFFFFFF, beamAlpha);
                px = nx;
                py = ny;
                pz = nz;
            }
        }
    }

    private static void drawLightningRibbonSegment(VertexConsumer vc, Matrix4f mat,
                                                   float x0, float y0, float z0,
                                                   float x1, float y1, float z1,
                                                   float halfW, int rgb, int alpha) {
        if (alpha <= 0) {
            return;
        }
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float dx = x1 - x0;
        float dz = z1 - z0;
        float lenXZ = Mth.sqrt(dx * dx + dz * dz);
        float px = lenXZ > 1e-4f ? (-dz / lenXZ) * halfW : halfW;
        float pz = lenXZ > 1e-4f ? (dx / lenXZ) * halfW : 0.0f;

        // Horizontal ribbon
        vc.addVertex(mat, x0 - px, y0, z0 - pz).setColor(r, g, b, alpha);
        vc.addVertex(mat, x0 + px, y0, z0 + pz).setColor(r, g, b, alpha);
        vc.addVertex(mat, x1 + px, y1, z1 + pz).setColor(r, g, b, alpha);
        vc.addVertex(mat, x1 - px, y1, z1 - pz).setColor(r, g, b, alpha);

        // Vertical cross-ribbon so bolts remain thick from horizontal angles
        vc.addVertex(mat, x0, y0 - halfW, z0).setColor(r, g, b, alpha);
        vc.addVertex(mat, x0, y0 + halfW, z0).setColor(r, g, b, alpha);
        vc.addVertex(mat, x1, y1 + halfW, z1).setColor(r, g, b, alpha);
        vc.addVertex(mat, x1, y1 - halfW, z1).setColor(r, g, b, alpha);
    }

    private static float hash01(int n) {
        int x = n * 747796405 + 289133645;
        x = ((x >>> ((x >>> 28) + 4)) ^ x) * 277803737;
        x = (x >>> 22) ^ x;
        return (x & 0xFFFF) / 65535.0f;
    }

    private void renderGourdWarningArcs(PoseStack poseStack, VertexConsumer vc, float time, int warn) {
        float urgency = Mth.clamp(1.0f - (warn / (float) AlchemyFurnaceBlockEntity.TRIBULATION_WARNING_WINDOW), 0.25f, 1.0f);
        int alpha = Math.round(130 + 115 * urgency * (0.5f + 0.5f * Mth.sin(time * 1.4f)));
        Matrix4f mat = poseStack.last().pose();

        // Vertical violet-gold lightning conduits converging onto the gourd finial & dragon ears
        for (int s = 0; s < 4; s++) {
            float angle = time * 0.22f + s * 1.57f;
            float rx = 0.5f + Mth.cos(angle) * 0.55f;
            float rz = 0.5f + Mth.sin(angle) * 0.55f;
            float jitterX = Mth.sin(time * 2.7f + s * 3.1f) * 0.14f;
            float jitterZ = Mth.cos(time * 2.3f + s * 1.9f) * 0.14f;

            drawColoredBox(vc, mat,
                    rx - 0.022f, 1.25f, rz - 0.022f,
                    rx + 0.022f, 1.85f, rz + 0.022f,
                    195, 110, 255, alpha);
            drawColoredBox(vc, mat,
                    0.5f + jitterX - 0.028f, 1.82f, 0.5f + jitterZ - 0.028f,
                    0.5f + jitterX + 0.028f, 2.35f, 0.5f + jitterZ + 0.028f,
                    255, 232, 140, Math.min(255, alpha + 30));
        }
    }

    private void renderIntegrityDamage(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        int integrity = be.getIntegrity();
        int maxIntegrity = Math.max(1, be.getMaxIntegrity());
        if (integrity >= maxIntegrity) {
            return;
        }

        float damageRatio = Mth.clamp(1.0f - (integrity / (float) maxIntegrity), 0.0f, 1.0f);
        int alpha = Math.round(90 + 135 * damageRatio);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        // Dark charcoal lightning scars + smoldering orange fissures along front cornice & side ribs
        drawColoredBox(vc, mat, 0.18f, 0.72f, -0.37f, 0.25f, 0.98f, -0.34f, 22, 16, 18, alpha);
        drawColoredBox(vc, mat, 0.22f, 0.80f, -0.372f, 0.36f, 0.85f, -0.34f, 255, 105, 30, Math.round(alpha * 0.8f));

        if (damageRatio > 0.35f) {
            drawColoredBox(vc, mat, 0.72f, 0.66f, -0.37f, 0.80f, 0.94f, -0.34f, 20, 15, 16, alpha);
            drawColoredBox(vc, mat, 0.64f, 0.74f, -0.372f, 0.76f, 0.79f, -0.34f, 255, 130, 40, Math.round(alpha * 0.85f));
        }
        if (damageRatio > 0.65f) {
            float emberPulse = 0.65f + 0.35f * Mth.sin(time * 0.35f);
            drawColoredBox(vc, mat, 0.36f, 1.05f, -0.34f, 0.64f, 1.12f, -0.30f,
                    255, 70, 20, Math.round(180 * damageRatio * emberPulse));
        }
        if (be.isDisabled()) {
            // Disabled cauldron: bold scorched fracture across front arch to signal out-of-service until repaired
            drawColoredBox(vc, mat, 0.20f, 0.62f, -0.36f, 0.80f, 0.69f, -0.31f, 35, 22, 22, 225);
            drawColoredBox(vc, mat, 0.45f, 0.56f, -0.362f, 0.55f, 0.78f, -0.31f, 200, 45, 25, 195);
        }

        poseStack.popPose();
    }

    private void renderThermalMouthOverlay(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                           PoseStack poseStack, MultiBufferSource bufferSource) {
        if (!be.isAnyFlameLit() || be.hasNoIngredients() || be.isDisabled() || !be.isThermalEvaluationActive()) {
            return;
        }
        AlchemyThermalEvaluator.ThermalState thermalState = be.getThermalState();
        if (thermalState != AlchemyThermalEvaluator.ThermalState.OVERCOOLED
                && thermalState != AlchemyThermalEvaluator.ThermalState.OVERHEATED) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        if (thermalState == AlchemyThermalEvaluator.ThermalState.OVERCOOLED) {
            // Translucent frost-crust border around the front viewing mouth
            int frostAlpha = Math.round(125 + 25 * Mth.sin(time * 0.16f));
            drawColoredBox(vc, mat, 0.13f, -0.05f, -0.285f, 0.20f, 0.62f, -0.255f, 175, 232, 255, frostAlpha);
            drawColoredBox(vc, mat, 0.80f, -0.05f, -0.285f, 0.87f, 0.62f, -0.255f, 175, 232, 255, frostAlpha);
            drawColoredBox(vc, mat, 0.13f, 0.55f, -0.285f, 0.87f, 0.62f, -0.255f, 195, 240, 255, frostAlpha);
            drawColoredBox(vc, mat, 0.13f, -0.05f, -0.285f, 0.87f, 0.01f, -0.255f, 155, 220, 255, frostAlpha);
        } else {
            // Pulsing harsh crimson-white overheat flare around the front mouth
            float flash = 0.5f + 0.5f * Mth.sin(time * 0.85f);
            int rgb = blendColors(0xFF2818, 0xFFF2D6, flash * 0.55f);
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            int heatAlpha = Math.round(105 + 75 * flash);
            drawColoredBox(vc, mat, 0.13f, -0.05f, -0.285f, 0.18f, 0.62f, -0.255f, r, g, b, heatAlpha);
            drawColoredBox(vc, mat, 0.82f, -0.05f, -0.285f, 0.87f, 0.62f, -0.255f, r, g, b, heatAlpha);
            drawColoredBox(vc, mat, 0.13f, 0.57f, -0.285f, 0.87f, 0.62f, -0.255f, r, g, b, heatAlpha);
        }

        poseStack.popPose();
    }

    private static int thermalGlowColor(AlchemyThermalEvaluator.ThermalState state, float time) {
        return switch (state) {
            case OVERCOOLED -> 0x1A52B8;
            case COOL -> 0x4ED4F5;
            case BALANCED -> blendColors(0xF5FBE4, 0xFFE999, 0.5f + 0.5f * Mth.sin(time * 0.12f));
            case WARM -> 0xFFA430;
            case OVERHEATED -> blendColors(0xFF2214, 0xFFF2D6, 0.5f + 0.5f * Mth.sin(time * 0.9f));
        };
    }

    private static float frontRotationDegrees(Direction facing) {
        return switch (facing) {
            case NORTH -> 0.0f;
            case EAST -> -90.0f;
            case SOUTH -> 180.0f;
            case WEST -> 90.0f;
            default -> 0.0f;
        };
    }

    private static int ingredientOrbColor(ItemStack stack, int slotIndex) {
        if (stack.is(Items.POPPY)) return 0xFF4B5C;
        if (stack.is(Items.APPLE)) return 0xFF8C42;
        if (stack.is(Items.DANDELION)) return 0xFFE047;
        if (stack.is(Items.GLOWSTONE_DUST)) return 0xFFF07C;
        String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        int hash = Math.abs(key.hashCode() + slotIndex * 131);
        return switch (hash % 4) {
            case 0 -> 0x56E39F;
            case 1 -> 0x4FC3F7;
            case 2 -> 0xFF70A6;
            default -> 0xFFD166;
        };
    }

    private void renderFloatingPill(ItemStack displayPill, double x, double y, double z, float pillScale,
                                    float time, AlchemyFurnaceBlockEntity be, PoseStack poseStack,
                                    MultiBufferSource bufferSource, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.2f));
        poseStack.scale(pillScale, pillScale, pillScale);
        itemRenderer.renderStatic(displayPill, ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, packedOverlay,
                poseStack, bufferSource, be.getLevel(), (int) be.getBlockPos().asLong());
        poseStack.popPose();
    }

    private static void flushItemSheets(MultiBufferSource bufferSource) {
        if (bufferSource instanceof MultiBufferSource.BufferSource bs) {
            bs.endLastBatch();
            bs.endBatch(Sheets.solidBlockSheet());
            bs.endBatch(Sheets.cutoutBlockSheet());
            bs.endBatch(Sheets.translucentItemSheet());
        }
    }

    private void renderLihuoDynamicFlames(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                          PoseStack poseStack, MultiBufferSource bufferSource) {
        if (be.isDisabled()) {
            return;
        }
        boolean ord = be.isOrdinaryLit();
        boolean soul = be.isSoulLit();
        boolean lit = ord || soul;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        if (!lit) {
            // Unlit: dim smoldering dark-red ember bed inside the hollow volcanic mouth only
            float dimPulse = 0.75f + 0.25f * Mth.sin(time * 0.10f);
            drawColoredBox(vc, mat, 0.24f, 1.225f, 0.24f, 0.76f, 1.245f, 0.76f,
                    120, 26, 12, Math.round(95 * dimPulse));
            poseStack.popPose();
            return;
        }

        // Dynamic flame surge scaling from condensing state, palm-fan combo surge, and furnace pressure
        float surgeBoost = be.getFanSurgeTicks() > 0
                ? (0.28f + 0.16f * Math.max(1, be.getFanComboStage()))
                : 0.0f;
        float pressureBoost = (be.getFurnacePressure() / 100.0f) * 0.30f;
        float activeBoost = be.getBrewProgress() > 0 ? 0.18f : 0.0f;
        float intensity = 1.0f + surgeBoost + pressureBoost + activeBoost;

        int outerC = soul && !ord ? 0x0E55C8 : 0xD92B0E;
        int midC = soul && !ord ? 0x1FD8FF : 0xFF7A14;
        int coreC = soul && !ord ? 0xD8FFFF : 0xFFE878;
        int altOuter = 0x1278E6;
        int altMid = 0x38E8FF;

        // 1. Top recessed volcanic mouth roaring multi-layered flame column
        float mouthY = 1.23f;
        // Glowing molten pool surface inside mouth
        drawColoredBox(vc, mat, 0.14f, mouthY, 0.14f, 0.86f, mouthY + 0.045f, 0.86f,
                (midC >> 16) & 0xFF, (midC >> 8) & 0xFF, midC & 0xFF, 215);

        // 8 licking outer flame tongues around mouth rim
        for (int i = 0; i < 8; i++) {
            float ang = (float) (i * (Math.PI / 4.0)) + Mth.sin(time * 0.12f + i) * 0.08f;
            float r = 0.22f + 0.04f * Mth.sin(time * 0.24f + i * 1.4f);
            float fx = 0.5f + Mth.cos(ang) * r;
            float fz = 0.5f + Mth.sin(ang) * r;
            float swayX = Mth.sin(time * 0.32f + i * 1.7f) * 0.025f;
            float swayZ = Mth.cos(time * 0.29f + i * 1.3f) * 0.025f;
            float h = (0.34f + 0.16f * (0.5f + 0.5f * Mth.sin(time * 0.42f + i * 2.1f))) * intensity;
            float hw = 0.095f;
            boolean useSoulTint = ord && soul && (i % 2 == 1);
            int c1 = useSoulTint ? altOuter : outerC;
            int c2 = useSoulTint ? altMid : midC;

            drawColoredBox(vc, mat, fx - hw, mouthY, fz - hw, fx + hw, mouthY + h * 0.58f, fz + hw,
                    (c1 >> 16) & 0xFF, (c1 >> 8) & 0xFF, c1 & 0xFF, 185);
            drawColoredBox(vc, mat, fx + swayX - hw * 0.65f, mouthY + h * 0.32f, fz + swayZ - hw * 0.65f,
                    fx + swayX + hw * 0.65f, mouthY + h, fz + swayZ + hw * 0.65f,
                    (c2 >> 16) & 0xFF, (c2 >> 8) & 0xFF, c2 & 0xFF, 210);
        }

        // Tall central radiant flame heart rising out of volcanic pit
        float coreH = (0.56f + 0.16f * Mth.sin(time * 0.50f)) * intensity;
        drawColoredBox(vc, mat, 0.34f, mouthY, 0.34f, 0.66f, mouthY + coreH * 0.72f, 0.66f,
                (midC >> 16) & 0xFF, (midC >> 8) & 0xFF, midC & 0xFF, 215);
        drawColoredBox(vc, mat, 0.41f, mouthY + 0.05f, 0.41f, 0.59f, mouthY + coreH, 0.59f,
                (coreC >> 16) & 0xFF, (coreC >> 8) & 0xFF, coreC & 0xFF, 235);

        // 2. Four diagonal upper corner braziers (aligned with brazier_*_ember at x/z = 0.5 +/- 0.95, y = 1.18)
        float[][] braziers = {
                {-0.45f, -0.45f},
                {1.45f, -0.45f},
                {-0.45f, 1.45f},
                {1.45f, 1.45f}
        };
        for (int i = 0; i < braziers.length; i++) {
            float bx = braziers[i][0];
            float bz = braziers[i][1];
            float by = 1.185f;
            float flick = 0.85f + 0.25f * Mth.sin(time * 0.45f + i * 1.9f);
            float h = 0.28f * flick * Math.min(1.55f, intensity);
            boolean useSoulTint = ord && soul && (i == 1 || i == 2);
            int cOut = useSoulTint ? altOuter : outerC;
            int cMid = useSoulTint ? altMid : midC;

            drawColoredBox(vc, mat, bx - 0.105f, by, bz - 0.105f, bx + 0.105f, by + h * 0.62f, bz + 0.105f,
                    (cOut >> 16) & 0xFF, (cOut >> 8) & 0xFF, cOut & 0xFF, 195);
            drawColoredBox(vc, mat, bx - 0.068f, by + h * 0.28f, bz - 0.068f, bx + 0.068f, by + h, bz + 0.068f,
                    (cMid >> 16) & 0xFF, (cMid >> 8) & 0xFF, cMid & 0xFF, 220);
            drawColoredBox(vc, mat, bx - 0.036f, by + 0.02f, bz - 0.036f, bx + 0.036f, by + h * 0.65f, bz + 0.036f,
                    (coreC >> 16) & 0xFF, (coreC >> 8) & 0xFF, coreC & 0xFF, 235);
        }

        // 3. Four pillar wall sconces + back central sconce
        float[][] sconces = {
                {-0.37f, 0.63f, -0.37f},
                {1.37f, 0.63f, -0.37f},
                {-0.37f, 0.63f, 1.37f},
                {1.37f, 0.63f, 1.37f},
                {0.50f, 0.69f, 1.42f}
        };
        for (int i = 0; i < sconces.length; i++) {
            float sx = sconces[i][0];
            float sy = sconces[i][1];
            float sz = sconces[i][2];
            float h = 0.15f + 0.04f * Mth.sin(time * 0.48f + i * 2.3f);
            drawColoredBox(vc, mat, sx - 0.055f, sy, sz - 0.055f, sx + 0.055f, sy + h, sz + 0.055f,
                    (midC >> 16) & 0xFF, (midC >> 8) & 0xFF, midC & 0xFF, 205);
            drawColoredBox(vc, mat, sx - 0.028f, sy + 0.02f, sz - 0.028f, sx + 0.028f, sy + h * 0.68f, sz + 0.028f,
                    (coreC >> 16) & 0xFF, (coreC >> 8) & 0xFF, coreC & 0xFF, 230);
        }

        // 4. Overheat-alarm heat wave ring warning around lower perimeter (visible only when scorching alarm active)
        if (be.isOverheatAlarmActive()) {
            float wave = 0.5f + 0.5f * Mth.sin(time * 0.65f);
            int alpha = Math.round(55 + 75 * wave);
            float rad = 1.62f + 0.14f * wave;
            drawColoredBox(vc, mat, 0.5f - rad, -0.18f, 0.5f - rad, 0.5f + rad, -0.11f, 0.5f - rad + 0.05f, 255, 72, 22, alpha);
            drawColoredBox(vc, mat, 0.5f - rad, -0.18f, 0.5f + rad - 0.05f, 0.5f + rad, -0.11f, 0.5f + rad, 255, 72, 22, alpha);
            drawColoredBox(vc, mat, 0.5f - rad, -0.18f, 0.5f - rad, 0.5f - rad + 0.05f, -0.11f, 0.5f + rad, 255, 72, 22, alpha);
            drawColoredBox(vc, mat, 0.5f + rad - 0.05f, -0.18f, 0.5f - rad, 0.5f + rad, -0.11f, 0.5f + rad, 255, 72, 22, alpha);
        }

        poseStack.popPose();
    }

    private void renderXuanbingFrostAndSoulHearth(AlchemyFurnaceBlockEntity be, Direction facing, float time,
                                                  PoseStack poseStack, MultiBufferSource bufferSource) {
        if (be.isDisabled()) {
            return;
        }
        int coldTier = (be.getBehavior() instanceof XuanbingCauldronBehavior xb) ? xb.getColdTier() : 0;
        boolean showShield = be.getCloudIntensity() > 0.05f || be.getTribulationWarningTicks() > 0;
        if (coldTier <= 0 && !showShield) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(frontRotationDegrees(facing)));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        // 1. Frost Aura crystal shimmer around the front circular bezel when Cold Aura / Extreme Frost is active
        if (coldTier >= 1) {
            float pulse = 0.65f + 0.35f * Mth.sin(time * 0.18f);
            int alpha = Math.round((coldTier >= 2 ? 95 : 58) * pulse);
            int r = coldTier >= 2 ? 150 : 105;
            int g = coldTier >= 2 ? 242 : 218;
            int b = 255;
            // Subtle crystalline highlight strips hugging the front circular ring
            drawColoredBox(vc, mat, 0.19f, 0.60f, -0.415f, 0.81f, 0.66f, -0.405f, r, g, b, alpha);
            drawColoredBox(vc, mat, 0.19f, -0.10f, -0.415f, 0.81f, -0.04f, -0.405f, r, g, b, alpha);
            drawColoredBox(vc, mat, 0.06f, 0.03f, -0.415f, 0.13f, 0.54f, -0.405f, r, g, b, alpha);
            drawColoredBox(vc, mat, 0.87f, 0.03f, -0.415f, 0.94f, 0.54f, -0.405f, r, g, b, alpha);
        }

        // 2. Glacial Jade Tribulation Shield ring (visualizes -65% / -75% ultra-low shatter risk during storms)
        if (showShield) {
            float shieldPulse = 0.6f + 0.4f * Mth.sin(time * 0.45f);
            int alpha = Math.round(115 * shieldPulse);
            float rad = 1.48f;
            drawColoredBox(vc, mat, 0.5f - rad, 0.88f, 0.5f - rad, 0.5f + rad, 0.94f, 0.5f - rad + 0.04f, 130, 235, 255, alpha);
            drawColoredBox(vc, mat, 0.5f - rad, 0.88f, 0.5f + rad - 0.04f, 0.5f + rad, 0.94f, 0.5f + rad, 130, 235, 255, alpha);
            drawColoredBox(vc, mat, 0.5f - rad, 0.88f, 0.5f - rad, 0.5f - rad + 0.04f, 0.94f, 0.5f + rad, 130, 235, 255, alpha);
            drawColoredBox(vc, mat, 0.5f + rad - 0.04f, 0.88f, 0.5f - rad, 0.5f + rad, 0.94f, 0.5f + rad, 130, 235, 255, alpha);
        }

        poseStack.popPose();
    }

    private void renderJiuxiaoThunderArcs(AlchemyFurnaceBlockEntity be, float time,
                                          PoseStack poseStack, MultiBufferSource bufferSource) {
        if (be.isDisabled()) {
            return;
        }
        boolean lit = be.isAnyFlameLit();
        int effSpires = (be.getBehavior() instanceof JiuxiaoCauldronBehavior jb) ? jb.getEffectiveSpires() : 0;
        boolean grandActive = be.getActiveTribulationLevel() >= 3;
        boolean epilogue = be.isTribulationEpilogue();

        VertexConsumer vc = bufferSource.getBuffer(RenderType.debugStructureQuads());
        Matrix4f mat = poseStack.last().pose();

        // 1. Iconic crackling zigzag purple-white lightning spire rising from top conductor core (y = 1.18)
        float baseY = 1.18f;
        float intensity = (lit ? 1.0f : 0.45f) + effSpires * 0.16f + (grandActive ? 0.55f : 0.0f);
        int segCount = grandActive ? 9 : 6;
        float segH = (0.19f + 0.03f * effSpires) * (grandActive ? 1.25f : 1.0f);
        int outerR = epilogue ? 255 : 172;
        int outerG = epilogue ? 210 : 72;
        int outerB = epilogue ? 78 : 255;
        int coreR = epilogue ? 255 : 244;
        int coreG = epilogue ? 246 : 226;
        int coreB = epilogue ? 195 : 255;

        float prevX = 0.5f;
        float prevZ = 0.5f;
        int jitterStep = (int) (time * 0.55f);
        for (int i = 0; i < segCount; i++) {
            float y0 = baseY + i * segH;
            float y1 = y0 + segH + 0.02f;
            float seed = (i + 1) * 3.7f + jitterStep * 2.13f;
            float amp = (i == 0 ? 0.02f : (0.09f + 0.02f * i)) * Math.min(1.6f, intensity);
            float nx = 0.5f + Mth.sin(seed) * amp;
            float nz = 0.5f + Mth.cos(seed * 1.37f) * amp;
            float mx = (prevX + nx) * 0.5f;
            float mz = (prevZ + nz) * 0.5f;
            float taper = Math.max(0.35f, 1.0f - (i / (float) segCount) * 0.65f);
            float hwOut = (0.075f + (grandActive ? 0.035f : 0.0f)) * taper;
            float hwCore = hwOut * 0.52f;
            int aOut = Math.min(240, Math.round((lit ? 185 : 105) * taper));
            int aCore = Math.min(255, Math.round((lit ? 235 : 150) * taper));

            drawColoredBox(vc, mat, mx - hwOut, y0, mz - hwOut, mx + hwOut, y1, mz + hwOut, outerR, outerG, outerB, aOut);
            drawColoredBox(vc, mat, mx - hwCore, y0, mz - hwCore, mx + hwCore, y1, mz + hwCore, coreR, coreG, coreB, aCore);
            prevX = nx;
            prevZ = nz;
        }

        // 2. Crackling purple energy chains linking every active Amethyst+LightningRod spire to cauldron top!
        if (lit && effSpires > 0 && be.getBehavior() instanceof JiuxiaoCauldronBehavior jb) {
            var offsets = jb.getSpireOffsets();
            int drawn = Math.min(effSpires, offsets.size());
            for (int s = 0; s < drawn; s++) {
                var off = offsets.get(s);
                float sx = off.getX() + 0.5f;
                float sy = off.getY() + 1.05f;
                float sz = off.getZ() + 0.5f;
                float tx = 0.5f;
                float ty = 1.35f;
                float tz = 0.5f;
                int steps = 8;
                for (int k = 0; k < steps; k++) {
                    float f0 = k / (float) steps;
                    float f1 = (k + 1) / (float) steps;
                    float fm = (f0 + f1) * 0.5f;
                    float arcLift = Mth.sin(fm * (float) Math.PI) * 0.35f;
                    float jx = Mth.sin(time * 0.9f + s * 2.7f + k * 1.9f) * 0.07f;
                    float jy = Mth.cos(time * 0.85f + s * 1.9f + k * 2.3f) * 0.06f;
                    float jz = Mth.sin(time * 0.95f + s * 3.1f + k * 1.5f) * 0.07f;
                    float px = Mth.lerp(fm, sx, tx) + jx;
                    float py = Mth.lerp(fm, sy, ty) + arcLift + jy;
                    float pz = Mth.lerp(fm, sz, tz) + jz;
                    float rOut = grandActive ? 0.068f : 0.048f;
                    float rCore = rOut * 0.48f;
                    drawColoredBox(vc, mat, px - rOut, py - rOut, pz - rOut, px + rOut, py + rOut, pz + rOut,
                            outerR, outerG, outerB, 170);
                    drawColoredBox(vc, mat, px - rCore, py - rCore, pz - rCore, px + rCore, py + rCore, pz + rCore,
                            coreR, coreG, coreB, 230);
                }
            }
        }
    }

    private static int blendColors(int c1, int c2, float t) {
        int r = Math.round(Mth.lerp(t, (c1 >> 16) & 0xFF, (c2 >> 16) & 0xFF));
        int g = Math.round(Mth.lerp(t, (c1 >> 8) & 0xFF, (c2 >> 8) & 0xFF));
        int b = Math.round(Mth.lerp(t, c1 & 0xFF, c2 & 0xFF));
        return (r << 16) | (g << 8) | b;
    }
}
