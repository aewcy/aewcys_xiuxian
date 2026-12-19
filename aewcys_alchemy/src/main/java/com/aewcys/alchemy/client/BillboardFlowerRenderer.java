package com.aewcys.alchemy.client;

import com.aewcys.alchemy.block.BillboardFlowerBlock;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.entity.BillboardFlowerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Renders a sunflower-style crisp pixel-art flower head atop the static crossed stem,
 * smoothly rotating horizontally to face the player's camera with an authentic upward tilt.
 */
public class BillboardFlowerRenderer implements BlockEntityRenderer<BillboardFlowerBlockEntity> {

    public BillboardFlowerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            BillboardFlowerBlockEntity be,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof BillboardFlowerBlock flower)) {
            return;
        }
        int age = state.hasProperty(SpiritHerbBlock.AGE) ? state.getValue(SpiritHerbBlock.AGE) : 1;
        boolean century = age >= SpiritHerbBlock.MAX_AGE;

        float headY = flower.getHeadY(age);
        float scale = flower.getHeadScale(state, age);
        if (scale <= 0.01f) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = camPos.x - (pos.getX() + 0.5);
        double dz = camPos.z - (pos.getZ() + 0.5);
        float yawRad = (float) Math.atan2(dx, dz);

        Level level = be.getLevel();
        float time = level != null ? (level.getGameTime() + partialTick) : 0.0f;
        float phase = (pos.getX() * 0.73f + pos.getZ() * 1.17f);
        float swayDeg = Mth.sin(time * 0.055f + phase) * (century ? 3.2f : 2.0f);

        poseStack.pushPose();
        // Anchor at the top of the crossed pixel-art stem (with a tiny forward offset like vanilla sunflower)
        poseStack.translate(0.5, headY, 0.5);
        poseStack.mulPose(Axis.YP.rotation(yawRad));
        poseStack.translate(0.0, 0.0, 0.045);
        // Upward sunflower tilt + gentle organic breeze roll
        poseStack.mulPose(Axis.XP.rotationDegrees(-flower.getTiltDegrees()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(swayDeg));

        ResourceLocation texture = flower.getHeadTexture(state, century);
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(texture));
        PoseStack.Pose pose = poseStack.last();

        int effectiveLight = century ? blendCenturyLight(packedLight) : packedLight;
        float half = scale * 0.5f;

        // Crisp double-sided cutout pixel-art quad facing +Z toward camera
        consumer.addVertex(pose, -half, -half, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(0.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(effectiveLight)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);
        consumer.addVertex(pose, half, -half, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(1.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(effectiveLight)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);
        consumer.addVertex(pose, half, half, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(1.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(effectiveLight)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);
        consumer.addVertex(pose, -half, half, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(0.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(effectiveLight)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);

        poseStack.popPose();
    }

    private static int blendCenturyLight(int packedLight) {
        int block = Math.max(12, LightTexture.block(packedLight));
        int sky = Math.max(12, LightTexture.sky(packedLight));
        return LightTexture.pack(block, sky);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
