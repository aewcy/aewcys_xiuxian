package com.aewcys.immortality.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Renders the articulated two-segment lotus legs onto players both inside the [K] panel portrait
 * and in-world when sitting on a Putuan meditation cushion (singleplayer & multiplayer).
 */
public class SeatedLotusRenderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public SeatedLotusRenderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!SeatedLotusModelHelper.shouldUseLotusLegs(player) || player.isInvisible()) {
            return;
        }
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
        SeatedLotusModelHelper.renderLotusLegs(player, poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        SeatedLotusModelHelper.setSuppressArmorLegs(false);
    }
}
