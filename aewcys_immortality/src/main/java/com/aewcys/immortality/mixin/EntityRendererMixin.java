package com.aewcys.immortality.mixin;

import com.aewcys.immortality.entity.PutuanSeatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents single-frame third-person player disappearance at high velocity when the un-interpolated culling AABB
 * momentarily leads the interpolated camera frustum cone during steep downward pitch or lateral turns.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity> {
    @Inject(
            method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void aewcys$keepThirdPersonPlayerInFrustum(
            T entity, Frustum frustum, double camX, double camY, double camZ,
            CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (entity instanceof LocalPlayer lp
                && lp == mc.player
                && (!mc.options.getCameraType().isFirstPerson() || mc.gameRenderer.getMainCamera().isDetached())
                && (lp.getAbilities().flying
                        || lp.getDeltaMovement().lengthSqr() > 0.25
                        || lp.getVehicle() instanceof PutuanSeatEntity)) {
            cir.setReturnValue(true);
        }
    }
}
