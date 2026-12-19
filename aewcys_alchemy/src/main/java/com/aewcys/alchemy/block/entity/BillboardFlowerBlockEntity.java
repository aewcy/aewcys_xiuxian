package com.aewcys.alchemy.block.entity;

import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lightweight zero-tick BlockEntity strictly for client-side sunflower-style
 * camera-facing flower head rendering.
 */
public class BillboardFlowerBlockEntity extends BlockEntity {
    public BillboardFlowerBlockEntity(BlockPos pos, BlockState state) {
        super(AewcysAlchemyRegistries.BILLBOARD_FLOWER_BE.get(), pos, state);
    }
}
