package com.aewcys.immortality.mixin;

import com.aewcys.immortality.client.FlightVisualRenderer;
import com.aewcys.immortality.client.ui.MeridianDantianRenderer;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.item.SpiritStoneItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Locks calm inner-vision posture in the UI, cross-legged lotus pose on Putuan cushions,
 * grounded Sword-Riding stance at Foundation, and aerodynamic flight poses at Golden Core+.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> extends HumanoidModel<T> {
    @Shadow @Final public ModelPart leftSleeve;
    @Shadow @Final public ModelPart rightSleeve;
    @Shadow @Final public ModelPart leftPants;
    @Shadow @Final public ModelPart rightPants;
    @Shadow @Final public ModelPart jacket;

    protected PlayerModelMixin(ModelPart root) {
        super(root);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void aewcys$applyXianxiaStances(T entity, float limbSwing, float limbSwingAmount,
                                            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }

        if (MeridianDantianRenderer.isRenderingPortrait()) {
            this.head.setRotation(0.0f, 0.0f, 0.0f);
            this.body.setRotation(0.0f, 0.0f, 0.0f);
            this.rightArm.setRotation(-0.08f, 0.0f, 0.08f);
            this.leftArm.setRotation(-0.08f, 0.0f, -0.08f);
            this.rightLeg.setRotation(0.0f, 0.0f, 0.03f);
            this.leftLeg.setRotation(0.0f, 0.0f, -0.03f);
            syncOverlays();
            return;
        }

        if (player.getVehicle() instanceof PutuanSeatEntity) {
            float breathe = Mth.sin(ageInTicks * 0.08f) * 0.025f;
            this.body.setRotation(0.02f, 0.0f, 0.0f);
            this.rightLeg.setRotation(-1.46f, -0.58f, 0.04f);
            this.leftLeg.setRotation(-1.44f, 0.58f, -0.04f);
            this.rightArm.setRotation(-0.62f + breathe, -0.24f, -0.10f);
            this.leftArm.setRotation(-0.62f + breathe, 0.24f, 0.10f);
            syncOverlays();
        } else if (FlightVisualRenderer.isSwordFlying(player)) {
            this.rightLeg.setRotation(-0.14f, 0.06f, 0.05f);
            this.leftLeg.setRotation(0.16f, -0.06f, -0.05f);
            this.body.xRot = 0.06f;
            this.body.yRot = 0.0f;
            this.rightArm.setRotation(-0.64f, -0.34f, 0.14f);
            this.leftArm.setRotation(0.36f, 0.12f, -0.16f);
            syncOverlays();
        } else if (FlightVisualRenderer.isFreeAirFlying(player)) {
            float flat = FlightVisualRenderer.getFlatBodyBlend(player);
            // Smoothly transition from upright Daoist float (flat=0) into sleek aerodynamic dive flight (flat=1)
            float windFlutter = Mth.sin(ageInTicks * 0.45f) * 0.04f * flat;
            this.head.xRot = Mth.lerp(flat, this.head.xRot, -1.08f);
            this.head.yRot = this.head.yRot * (1.0f - 0.85f * flat);
            this.body.xRot = Mth.lerp(flat, 0.06f, 0.02f);
            this.rightLeg.setRotation(Mth.lerp(flat, 0.14f, 0.06f) + windFlutter, 0.0f, Mth.lerp(flat, 0.04f, 0.015f));
            this.leftLeg.setRotation(Mth.lerp(flat, 0.18f, 0.06f) - windFlutter, 0.0f, Mth.lerp(flat, -0.04f, -0.015f));
            this.rightArm.setRotation(Mth.lerp(flat, 0.20f, 0.16f), 0.0f, Mth.lerp(flat, 0.16f, 0.09f));
            this.leftArm.setRotation(Mth.lerp(flat, 0.20f, 0.16f), 0.0f, Mth.lerp(flat, -0.16f, -0.09f));
            syncOverlays();
        }

        if (player.isUsingItem() && player.getUseItem().getItem() instanceof SpiritStoneItem) {
            boolean useRight = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
                    == (player.getMainArm() == HumanoidArm.RIGHT);
            ModelPart activeArm = useRight ? this.rightArm : this.leftArm;
            float side = useRight ? 1.0f : -1.0f;
            float bob = Mth.abs(Mth.cos(ageInTicks * 0.75f)) * 0.14f;
            activeArm.setRotation(-1.02f - bob, -0.44f * side, 0.08f * side);
            syncOverlays();
        }
    }

    private void syncOverlays() {
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
    }
}
