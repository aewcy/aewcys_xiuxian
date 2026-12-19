package com.aewcys.immortality.mixin;

import com.aewcys.immortality.logic.FlightHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Prevents "moved too quickly", Survival "moved wrongly!" rubber-banding, and blocking noBlocksAround
 * chunk checks during high-realm flight and post-flight 3x3 landing settle.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @WrapOperation(
            method = "handleMovePlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;isSingleplayerOwner()Z"),
            require = 0
    )
    private boolean aewcys$allowHighSpeedEscapeLight(ServerGamePacketListenerImpl instance, Operation<Boolean> original) {
        if (FlightHandler.isHighSpeedAuthorized(this.player)) {
            return true;
        }
        return original.call(instance);
    }

    @WrapOperation(
            method = "handleMovePlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;isCreative()Z"),
            require = 0
    )
    private boolean aewcys$suppressHighSpeedMovedWrongly(ServerPlayerGameMode instance, Operation<Boolean> original) {
        if (FlightHandler.isFlightPhysicsGraceActive(this.player)) {
            return true;
        }
        return original.call(instance);
    }

    @WrapOperation(
            method = "handleMovePlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;noBlocksAround(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 0
    )
    private boolean aewcys$nonBlockingNoBlocksAround(ServerGamePacketListenerImpl instance, Entity entity, Operation<Boolean> original) {
        if (FlightHandler.isFlightPhysicsGraceActive(this.player)) {
            return false;
        }
        return original.call(instance, entity);
    }
}
