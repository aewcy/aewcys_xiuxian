package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Articulated two-segment (thigh + shin) Daoist cross-legged lotus leg skeleton
 * mapped directly to the player's own 64x64 skin leg & outer-pants UVs.
 * Shared across the [K] portrait, the miniature Nascent Soul, and in-world Putuan meditation.
 */
public final class SeatedLotusModelHelper {
    private static final ThreadLocal<Boolean> SUPPRESS_ARMOR_LEGS = ThreadLocal.withInitial(() -> false);
    private static ModelPart cachedRoot;
    private static ModelPart rightThigh;
    private static ModelPart leftThigh;
    private static ModelPart rightPantsThigh;
    private static ModelPart leftPantsThigh;

    private SeatedLotusModelHelper() {
    }

    public static boolean shouldUseLotusLegs(LivingEntity entity) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return false;
        }
        return MeridianDantianRenderer.isRenderingPortrait() || player.getVehicle() instanceof PutuanSeatEntity;
    }

    public static void setSuppressArmorLegs(boolean suppress) {
        SUPPRESS_ARMOR_LEGS.set(suppress);
    }

    public static boolean isSuppressingArmorLegs() {
        return SUPPRESS_ARMOR_LEGS.get();
    }

    private static void ensureBuilt() {
        if (cachedRoot != null) {
            return;
        }
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Inner right leg (skin UV 0,16..32): upper thigh (6px) + articulated lower shin/foot (6px)
        PartDefinition rThigh = root.addOrReplaceChild("r_thigh",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f),
                PartPose.offsetAndRotation(-1.9f, 11.7f, 0.0f, -1.52f, 0.58f, 0.0f));
        rThigh.addOrReplaceChild("r_shin",
                CubeListBuilder.create().texOffs(0, 22).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f),
                PartPose.offsetAndRotation(0.0f, 5.2f, 0.0f, -0.06f, 0.0f, -2.18f));

        // Inner left leg (skin UV 16,48..64): upper thigh (6px) + articulated lower shin/foot (6px)
        PartDefinition lThigh = root.addOrReplaceChild("l_thigh",
                CubeListBuilder.create().texOffs(16, 48).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f),
                PartPose.offsetAndRotation(1.9f, 11.7f, 0.0f, -1.52f, -0.58f, 0.0f));
        lThigh.addOrReplaceChild("l_shin",
                CubeListBuilder.create().texOffs(16, 54).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f),
                PartPose.offsetAndRotation(0.0f, 5.2f, 0.0f, 0.12f, 0.0f, 2.18f));

        // Outer pants layers (inflated 0.25f) matching exact skin pants UVs
        CubeDeformation outer = new CubeDeformation(0.25f);
        PartDefinition rpThigh = root.addOrReplaceChild("rp_thigh",
                CubeListBuilder.create().texOffs(0, 32).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, outer),
                PartPose.offsetAndRotation(-1.9f, 11.7f, 0.0f, -1.52f, 0.58f, 0.0f));
        rpThigh.addOrReplaceChild("rp_shin",
                CubeListBuilder.create().texOffs(0, 38).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, outer),
                PartPose.offsetAndRotation(0.0f, 5.2f, 0.0f, -0.06f, 0.0f, -2.18f));

        PartDefinition lpThigh = root.addOrReplaceChild("lp_thigh",
                CubeListBuilder.create().texOffs(0, 48).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, outer),
                PartPose.offsetAndRotation(1.9f, 11.7f, 0.0f, -1.52f, -0.58f, 0.0f));
        lpThigh.addOrReplaceChild("lp_shin",
                CubeListBuilder.create().texOffs(0, 54).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, outer),
                PartPose.offsetAndRotation(0.0f, 5.2f, 0.0f, 0.12f, 0.0f, 2.18f));

        cachedRoot = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        rightThigh = cachedRoot.getChild("r_thigh");
        leftThigh = cachedRoot.getChild("l_thigh");
        rightPantsThigh = cachedRoot.getChild("rp_thigh");
        leftPantsThigh = cachedRoot.getChild("lp_thigh");
    }

    public static void renderLotusLegs(AbstractClientPlayer player, PoseStack poseStack, VertexConsumer buffer,
                                       int packedLight, int packedOverlay, int color) {
        ensureBuilt();
        rightThigh.render(poseStack, buffer, packedLight, packedOverlay, color);
        leftThigh.render(poseStack, buffer, packedLight, packedOverlay, color);
        if (player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG)) {
            rightPantsThigh.render(poseStack, buffer, packedLight, packedOverlay, color);
        }
        if (player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG)) {
            leftPantsThigh.render(poseStack, buffer, packedLight, packedOverlay, color);
        }
    }
}
