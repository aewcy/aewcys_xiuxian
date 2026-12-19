package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.item.TimeDialItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Coordinates tactile cauldron interactions:
 * 1) Shift+Right-Click with an item on cavity/plaque enters useItemOn instead of placing blocks/flowers.
 * 2) Empty-hand Left-Click on a mounted front plaque unmounts it safely without damaging/breaking the cauldron.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class FurnaceInteractionHandler {
    private FurnaceInteractionHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || event.getItemStack().isEmpty()) {
            return;
        }
        Level level = event.getLevel();
        BlockPos clickedPos = event.getPos();
        BlockState state = level.getBlockState(clickedPos);
        if (!(state.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock)) {
            return;
        }

        BlockPos masterPos = furnaceBlock.getMasterPos(state, clickedPos);
        BlockState masterState = level.getBlockState(masterPos);
        if (!masterState.is(furnaceBlock)) {
            return;
        }
        if (AlchemyFurnaceBlock.isCavityHit(masterState, masterPos, event.getHitVec())
                || AlchemyFurnaceBlock.isPlaqueHit(masterState, masterPos, event.getHitVec())) {
            ItemStack held = event.getItemStack();
            if (!held.isEmpty() && !(held.getItem() instanceof TimeDialItem)) {
                event.setUseBlock(TriState.TRUE);
                event.setUseItem(TriState.FALSE);
            }
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!player.getMainHandItem().isEmpty()) {
            return;
        }
        Level level = event.getLevel();
        BlockPos clickedPos = event.getPos();
        BlockState state = level.getBlockState(clickedPos);
        if (!(state.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock)) {
            return;
        }

        BlockPos masterPos = furnaceBlock.getMasterPos(state, clickedPos);
        BlockState masterState = level.getBlockState(masterPos);
        if (!(level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace)
                || !masterState.is(furnaceBlock)
                || furnace.getMountedPlaque().isEmpty()) {
            return;
        }

        HitResult pick = player.pick(Math.max(5.0, player.blockInteractionRange()), 1.0f, false);
        if (!(pick instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState pickedState = level.getBlockState(bhr.getBlockPos());
        if (!(pickedState.getBlock() instanceof AlchemyFurnaceBlock)
                || !furnaceBlock.getMasterPos(pickedState, bhr.getBlockPos()).equals(masterPos)
                || !AlchemyFurnaceBlock.isPlaqueHit(masterState, masterPos, bhr)) {
            return;
        }

        event.setCanceled(true);
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        if (!level.isClientSide() && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            furnace.tryUnmountPlaque(player);
        }
    }
}
