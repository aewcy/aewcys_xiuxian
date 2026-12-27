package com.aewcys.immortality.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Raises vanilla's hardcoded 1024.0 ceiling on generic.max_health to 1,000,000.0
 * without requiring an external AttributeFix dependency (uses Math.max so external mods remain compatible).
 */
@Mixin(RangedAttribute.class)
public abstract class RangedAttributeMixin {
    private static final double IMMORTAL_MAX_HEALTH_CAP = 1_000_000.0;

    @Shadow
    @Final
    @Mutable
    private double maxValue;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void aewcys$unlockMaxHealthCap(String descriptionId, double defaultValue, double min, double max, CallbackInfo ci) {
        if ("attribute.name.generic.max_health".equals(descriptionId) && this.maxValue < IMMORTAL_MAX_HEALTH_CAP) {
            this.maxValue = IMMORTAL_MAX_HEALTH_CAP;
        }
    }
}
