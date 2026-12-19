package com.aewcys.alchemy.item;

import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Places the 3x3x3 Alchemy Cauldron resting cleanly on the clicked surface,
 * positioning its master center block one block above the bottom footprint.
 */
public class AlchemyFurnaceBlockItem extends BlockItem {
    public AlchemyFurnaceBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Nullable
    @Override
    protected BlockState getPlacementState(BlockPlaceContext context) {
        if (!(getBlock() instanceof AlchemyFurnaceBlock furnaceBlock)) {
            return super.getPlacementState(context);
        }
        BlockPos bottomCenter = context.getClickedPos();
        BlockPos masterCenter = bottomCenter.above();
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();

        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos target = furnaceBlock.getPartPos(masterCenter, facing, part);
            if (!level.isInWorldBounds(target) || !level.getBlockState(target).canBeReplaced(context)) {
                return null;
            }
        }
        // Return bottom-center part state so vanilla BlockItem.place succeeds at clickedPos, then placeBlock populates all 27 cells
        return furnaceBlock.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, facing)
                .setValue(AlchemyFurnaceBlock.SEALED, false)
                .setValue(AlchemyFurnaceBlock.LIT, false)
                .setValue(AlchemyFurnaceBlock.PART, furnaceBlock.getBottomCenterPart());
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState bottomCenterState) {
        if (!(getBlock() instanceof AlchemyFurnaceBlock furnaceBlock)) {
            return super.placeBlock(context, bottomCenterState);
        }
        Level level = context.getLevel();
        BlockPos masterCenter = context.getClickedPos().above();
        Direction facing = bottomCenterState.getValue(AlchemyFurnaceBlock.FACING);

        // Place master (part 0) at center first, then all remaining 26 structural cells
        BlockState masterState = bottomCenterState.setValue(AlchemyFurnaceBlock.PART, 0);
        if (!level.setBlock(masterCenter, masterState, 11)) {
            return false;
        }
        for (int part = 1; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos target = furnaceBlock.getPartPos(masterCenter, facing, part);
            level.setBlock(target, masterState.setValue(AlchemyFurnaceBlock.PART, part), 11);
        }
        return true;
    }
}
