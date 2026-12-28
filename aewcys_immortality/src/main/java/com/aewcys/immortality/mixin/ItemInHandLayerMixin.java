package com.aewcys.immortality.mixin;

import com.aewcys.immortality.client.ui.MeridianDantianRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides held tools/weapons/blocks while rendering the cultivator inside the [K] inner-vision
 * and artifact-loadout UI portraits so pickaxes do not clip through the seated chest or Dantian.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin<T extends LivingEntity> {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void aewcys$hideHeldItemInPortrait(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                               T livingEntity, float limbSwing, float limbSwingAmount,
                                               float partialTick, float ageInTicks, float netHeadYaw,
                                               float headPitch, CallbackInfo ci) {
        if (MeridianDantianRenderer.isRenderingPortrait()) {
            ci.cancel();
        }
    }
}
