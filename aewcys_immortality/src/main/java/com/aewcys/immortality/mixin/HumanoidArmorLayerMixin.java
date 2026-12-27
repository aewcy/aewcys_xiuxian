package com.aewcys.immortality.mixin;

import com.aewcys.immortality.client.ui.SeatedLotusModelHelper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides stiff straight vanilla leg/boot armor pieces while a player is in articulated cross-legged
 * lotus meditation (on a Putuan cushion or inside the [K] portrait) so iron greaves do not poke
 * vertically through the cushion underneath folded lotus legs. Helmet & chestplate stay visible.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {
    @Inject(method = "setPartVisibility(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/EquipmentSlot;)V",
            at = @At("TAIL"))
    private void aewcys$hideStraightLegArmorWhileSeated(A model, EquipmentSlot slot, CallbackInfo ci) {
        if (SeatedLotusModelHelper.isSuppressingArmorLegs()
                && (slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET)) {
            model.rightLeg.visible = false;
            model.leftLeg.visible = false;
        }
    }
}
