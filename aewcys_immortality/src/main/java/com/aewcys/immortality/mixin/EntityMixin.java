package com.aewcys.immortality.mixin;

import com.aewcys.immortality.logic.FlightHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Prevents the integrated/dedicated Server thread from deadlocking inside ServerChunkCache.getChunkBlocking
 * when a flying or landing cultivator traverses or settles above ungenerated chunks.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @WrapOperation(
            method = "setPosRaw(DDD)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getChunk(II)Lnet/minecraft/world/level/chunk/LevelChunk;")
    )
    private LevelChunk aewcys$nonBlockingSetPosChunk(Level level, int chunkX, int chunkZ, Operation<LevelChunk> original) {
        if ((Object) this instanceof ServerPlayer sp && FlightHandler.shouldNonBlockEntitySetPos(sp)) {
            return sp.serverLevel().getChunkSource().getChunkNow(chunkX, chunkZ);
        }
        return original.call(level, chunkX, chunkZ);
    }

    @WrapOperation(
            method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;")
    )
    private BlockHitResult aewcys$nonBlockingMoveClip(Level level, ClipContext context, Operation<BlockHitResult> original) {
        if ((Object) this instanceof ServerPlayer sp && FlightHandler.shouldNonBlockEntitySetPos(sp)) {
            if (sp.getAbilities().flying || !aewcys$isClipPathLoaded(sp.serverLevel(), context.getFrom(), context.getTo())) {
                return BlockHitResult.miss(context.getTo(), Direction.UP, BlockPos.containing(context.getTo()));
            }
        }
        return original.call(level, context);
    }

    @WrapOperation(
            method = {
                    "getInBlockState()Lnet/minecraft/world/level/block/state/BlockState;",
                    "getBlockStateOn()Lnet/minecraft/world/level/block/state/BlockState;",
                    "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
                    "checkInsideBlocks()V",
                    "getOnPos(F)Lnet/minecraft/core/BlockPos;",
                    "getBlockSpeedFactor()F",
                    "getBlockJumpFactor()F"
            },
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
    )
    private BlockState aewcys$nonBlockingBlockState(Level level, BlockPos pos, Operation<BlockState> original) {
        if ((Object) this instanceof ServerPlayer sp && FlightHandler.shouldNonBlockEntitySetPos(sp)
                && sp.serverLevel().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            return Blocks.AIR.defaultBlockState();
        }
        return original.call(level, pos);
    }

    @WrapOperation(
            method = {
                    "updateFluidOnEyes()V",
                    "updateFluidHeightAndDoFluidPushing()V"
            },
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;")
    )
    private FluidState aewcys$nonBlockingFluidOnEyes(Level level, BlockPos pos, Operation<FluidState> original) {
        if ((Object) this instanceof ServerPlayer sp && FlightHandler.shouldNonBlockEntitySetPos(sp)
                && sp.serverLevel().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            return Fluids.EMPTY.defaultFluidState();
        }
        return original.call(level, pos);
    }

    @Unique
    private static boolean aewcys$isClipPathLoaded(ServerLevel level, Vec3 from, Vec3 to) {
        ServerChunkCache chunkSource = level.getChunkSource();
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = Mth.clamp((int) Math.ceil(len / 8.0), 1, 64);
        int prevCx = Integer.MIN_VALUE;
        int prevCz = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int cx = Mth.floor(from.x + dx * t) >> 4;
            int cz = Mth.floor(from.z + dz * t) >> 4;
            if (cx != prevCx || cz != prevCz) {
                if (chunkSource.getChunkNow(cx, cz) == null) {
                    return false;
                }
                prevCx = cx;
                prevCz = cz;
            }
        }
        return true;
    }
}
