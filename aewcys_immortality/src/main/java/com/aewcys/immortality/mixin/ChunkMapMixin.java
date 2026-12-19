package com.aewcys.immortality.mixin;

import com.aewcys.immortality.logic.FlightHandler;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Throttles intermediate ChunkMap#move ticket thrashing during high-speed flight,
 * stages a 3x3 priority window on landing before expanding full render distance,
 * and avoids vanilla NPE on untracked mock/transitional players.
 * Never touches client rendering (safe with Sodium + Iris + Voxy).
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow
    @Final
    private PlayerMap playerMap;

    @Inject(method = "move(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), cancellable = true)
    private void aewcys$skipHighSpeedChunkMove(ServerPlayer player, CallbackInfo ci) {
        if (!this.playerMap.getAllPlayers().contains(player) || FlightHandler.shouldSkipChunkMove(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "getPlayerViewDistance(Lnet/minecraft/server/level/ServerPlayer;)I", at = @At("HEAD"), cancellable = true)
    private void aewcys$clampLandingViewDistance(ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        if (FlightHandler.isLanding3x3Focus(player)) {
            cir.setReturnValue(1);
        }
    }

    @Inject(method = "skipPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z", at = @At("HEAD"), cancellable = true)
    private void aewcys$deferOuterPlayerTickets(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (FlightHandler.isLanding3x3Focus(player)) {
            cir.setReturnValue(true);
        }
    }
}
