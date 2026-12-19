package com.aewcys.alchemy.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Aquatic floating spirit herb (Xuan Tide Lotus) that rests on still water source blocks.
 */
public class FloatingSpiritHerbBlock extends SpiritHerbBlock {
    private static final VoxelShape LOTUS_SHAPE_0 = Block.box(1.5, 0.0, 1.5, 14.5, 4.0, 14.5);
    private static final VoxelShape LOTUS_SHAPE_1 = Block.box(1.0, 0.0, 1.0, 15.0, 7.0, 15.0);
    private static final VoxelShape LOTUS_SHAPE_2 = Block.box(0.5, 0.0, 0.5, 15.5, 9.0, 15.5);

    public FloatingSpiritHerbBlock(Properties properties, SpiritHerbSpec spec) {
        super(properties, spec);
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return simpleCodec(props -> new FloatingSpiritHerbBlock(props, this.spec));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int age = state.getValue(AGE);
        if (age <= 0) {
            return LOTUS_SHAPE_0;
        }
        if (age >= MAX_AGE) {
            return LOTUS_SHAPE_2;
        }
        return LOTUS_SHAPE_1;
    }

    @Override
    public boolean canCultivateOn(BlockState floor, BlockGetter level, BlockPos pos) {
        FluidState belowFluid = level.getFluidState(pos);
        FluidState aboveFluid = level.getFluidState(pos.above());
        return belowFluid.getType() == Fluids.WATER && aboveFluid.getType() == Fluids.EMPTY;
    }

    @Override
    protected boolean mayPlaceOn(BlockState floor, BlockGetter level, BlockPos pos) {
        return canCultivateOn(floor, level, pos);
    }
}
