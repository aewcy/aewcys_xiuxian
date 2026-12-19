package com.aewcys.immortality.block;

import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Woven Straw Meditation Cushion (蒲团): right-click to sit cross-legged and cultivate.
 */
public class PutuanBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<PutuanBlock> CODEC = simpleCodec(PutuanBlock::new);
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 1.35, 16.0);

    public PutuanBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player.getVehicle() instanceof PutuanSeatEntity) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            List<PutuanSeatEntity> existing = serverLevel.getEntitiesOfClass(PutuanSeatEntity.class, new AABB(pos));
            for (PutuanSeatEntity seat : existing) {
                if (!seat.getPassengers().isEmpty()) {
                    player.displayClientMessage(Component.translatable("message.aewcys_immortality.putuan_occupied")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResult.CONSUME;
                }
                seat.discard();
            }

            if (player instanceof ServerPlayer sp && sp.getAbilities().flying) {
                FlightHandler.forceExitEscapeLight(sp);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
            }

            PutuanSeatEntity seat = new PutuanSeatEntity(
                    AewcysImmortalityRegistries.PUTUAN_SEAT.get(), serverLevel, pos, player.getYRot());
            serverLevel.addFreshEntity(seat);
            if (player.startRiding(seat) && player instanceof ServerPlayer sp) {
                CultivationLogic.onEnterPutuanSeat(sp);
            } else if (seat.getPassengers().isEmpty()) {
                seat.discard();
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            List<PutuanSeatEntity> seats = level.getEntitiesOfClass(PutuanSeatEntity.class, new AABB(pos));
            for (PutuanSeatEntity seat : seats) {
                seat.ejectPassengers();
                seat.discard();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.straw_putuan.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.straw_putuan.2").withStyle(ChatFormatting.DARK_AQUA));
    }
}
