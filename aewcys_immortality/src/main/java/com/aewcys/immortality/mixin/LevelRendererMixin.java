package com.aewcys.immortality.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Ensures the local cultivator remains visible in third-person flight even while flying below build height
 * (Y < 320) over high-speed skipped/uncompiled client chunks.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @WrapOperation(
            method = "renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"),
            require = 0
    )
    private boolean aewcys$alwaysAllowThirdPersonLocalPlayerSection(
            LevelRenderer instance, BlockPos pos, Operation<Boolean> original) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null
                && (!mc.options.getCameraType().isFirstPerson() || mc.gameRenderer.getMainCamera().isDetached())
                && pos.equals(mc.player.blockPosition())) {
            return true;
        }
        return original.call(instance, pos);
    }
}
