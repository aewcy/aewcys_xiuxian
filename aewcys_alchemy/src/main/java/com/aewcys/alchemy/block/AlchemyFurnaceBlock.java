package com.aewcys.alchemy.block;

import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.event.HerbIdentificationHandler;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.item.PalmFanItem;
import com.aewcys.alchemy.item.PillBottleItem;
import com.aewcys.alchemy.item.RecipePlaqueItem;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 3x3x3 Xianxia Octagonal Alchemy Cauldron centered on part 0 (middle center block).
 * Supports dual flint ignition (ordinary + soul flames), water-bottle extinguishing,
 * single or full-stack ingredient insertion, glass sealing, and pill-bottle bulk harvesting.
 */
public class AlchemyFurnaceBlock extends BaseEntityBlock {
    public static final MapCodec<AlchemyFurnaceBlock> CODEC = simpleCodec(AlchemyFurnaceBlock::new);
    public static final int PART_COUNT = 27;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty SEALED = BooleanProperty.create("sealed");
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, PART_COUNT - 1);

    private static final ThreadLocal<Boolean> TEARING_DOWN = ThreadLocal.withInitial(() -> false);

    private final CauldronType cauldronType;

    public AlchemyFurnaceBlock(Properties properties) {
        this(properties, CauldronType.BAGUA);
    }

    protected AlchemyFurnaceBlock(Properties properties, CauldronType cauldronType) {
        super(properties);
        this.cauldronType = cauldronType;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(SEALED, false)
                .setValue(LIT, false)
                .setValue(PART, 0));
    }

    public CauldronType getCauldronType() {
        return cauldronType;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SEALED, LIT, PART);
    }

    public int getBottomCenterPart() {
        return toPart(0, -1, 0);
    }

    public boolean isMaster(BlockState state) {
        return state.getValue(PART) == 0;
    }

    public static int toPart(int u, int y, int d) {
        int raw = (y + 1) * 9 + (d + 1) * 3 + (u + 1);
        if (raw == 13) return 0;
        if (raw == 0) return 13;
        return raw;
    }

    public static int[] fromPart(int part) {
        int raw = part == 0 ? 13 : (part == 13 ? 0 : part);
        int u = (raw % 3) - 1;
        int d = ((raw / 3) % 3) - 1;
        int y = (raw / 9) - 1;
        return new int[]{u, y, d};
    }

    public BlockPos getMasterPos(BlockState state, BlockPos pos) {
        int part = state.getValue(PART);
        if (part == 0) {
            return pos;
        }
        Direction facing = state.getValue(FACING);
        Direction right = facing.getCounterClockWise();
        Direction back = facing.getOpposite();
        int[] offset = fromPart(part);
        return pos.relative(right, -offset[0]).below(offset[1]).relative(back, -offset[2]);
    }

    public BlockPos getPartPos(BlockPos masterPos, Direction facing, int part) {
        if (part == 0) {
            return masterPos;
        }
        Direction right = facing.getCounterClockWise();
        Direction back = facing.getOpposite();
        int[] offset = fromPart(part);
        return masterPos.relative(right, offset[0]).above(offset[1]).relative(back, offset[2]);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return isMaster(state) ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CauldronShapes.getShape(cauldronType, state.getValue(FACING), state.getValue(SEALED), state.getValue(PART));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        BlockPos masterPos = getMasterPos(state, pos);
        BlockState masterState = level.getBlockState(masterPos);
        if (!(level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace) || !masterState.is(this)) {
            return InteractionResult.PASS;
        }

        // Empty-hand click on front mounted plaque loads 1 set (or up to 64 sets with Shift)
        if (!furnace.getMountedPlaque().isEmpty() && isPlaqueHit(masterState, masterPos, hitResult)) {
            if (!level.isClientSide()) {
                furnace.tryOneClickLoadFromPlaque(player, player.isShiftKeyDown());
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        // Empty-hand Shift+Right-Click on front cavity advances the two-stage state machine; elsewhere unmounts plaque
        if (player.isShiftKeyDown()) {
            if (isCavityHit(masterState, masterPos, hitResult)) {
                if (!level.isClientSide()) {
                    boolean currentlySealed = masterState.getValue(SEALED);
                    if (currentlySealed) {
                        setStructureState(level, masterPos, masterState, false, masterState.getValue(LIT));
                        furnace.onUnsealedByPlayer();
                        level.playSound(null, masterPos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8f, 1.1f);
                        return InteractionResult.sidedSuccess(false);
                    }

                    if (furnace.isDisabled()) {
                        level.playSound(null, masterPos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 0.6f);
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
                        return InteractionResult.sidedSuccess(false);
                    }

                    AlchemyFurnaceBlockEntity.AlchemyStage stage = furnace.getStage();
                    if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN) {
                        // Ignore Shift+Right-Click during melting to prevent accidental double-click skip
                        return InteractionResult.sidedSuccess(false);
                    }

                    if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING) {
                        if (furnace.hasNoIngredients()) {
                            // Empty chamber: pure glass window toggle
                            setStructureState(level, masterPos, masterState, true, masterState.getValue(LIT));
                            furnace.syncToClient();
                            level.playSound(null, masterPos, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.8f, 1.25f);
                        } else {
                            // Unified two-stage flow (including plaque-loaded chambers): melt mains -> AUX_TUNING -> seal
                            furnace.tryStartMainMelt(player);
                        }
                        return InteractionResult.sidedSuccess(false);
                    }

                    if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING) {
                        if (furnace.tryStartCondensingFromAux(player)) {
                            sealAndPreview(level, masterPos, masterState, furnace, player);
                        }
                        return InteractionResult.sidedSuccess(false);
                    }

                    // FINISHED (or fallback): toggle glass window closed
                    setStructureState(level, masterPos, masterState, true, masterState.getValue(LIT));
                    furnace.syncToClient();
                    level.playSound(null, masterPos, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.8f, 1.25f);
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!furnace.getMountedPlaque().isEmpty()) {
                if (!level.isClientSide()) {
                    furnace.tryUnmountPlaque(player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.aim_cavity_to_seal"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (masterState.getValue(SEALED)) {
            if (!level.isClientSide()) {
                level.playSound(null, masterPos, SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f, 1.4f);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.furnace_sealed"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (!level.isClientSide()) {
            furnace.tryExtractSingle(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockPos masterPos = getMasterPos(state, pos);
        BlockState masterState = level.getBlockState(masterPos);
        if (!(level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace) || !masterState.is(this)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 0) Disabled cauldron (integrity == 0) allows repair materials from ANY hit zone immediately
        if (furnace.isDisabled()
                && (stack.is(Items.GOLD_INGOT) || stack.is(Items.COPPER_INGOT) || stack.is(Items.BRICK))) {
            if (!level.isClientSide()) {
                furnace.tryRepair(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 0b) Alchemy Palm Fan -> rhythm-based bellows stoking (works from any hit zone, open or sealed)
        if (stack.getItem() instanceof PalmFanItem) {
            if (!level.isClientSide()) {
                furnace.tryFanWithPalmFan(stack, player, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 1) Ordinary Flint & Steel -> ignite ordinary orange flame (Lihuo requires underneath lava/magma heat source)
        if (stack.is(Items.FLINT_AND_STEEL)) {
            if (!level.isClientSide()) {
                if (furnace.isDisabled()) {
                    level.playSound(null, masterPos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 0.6f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
                } else if (cauldronType.requiresStrongIgnition() && !furnace.hasUnderneathHeatSource(level, masterPos)) {
                    level.playSound(null, masterPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.7f, 0.55f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.lihuo_need_strong_heat"), true);
                } else if (furnace.igniteOrdinary()) {
                    setStructureState(level, masterPos, masterState, masterState.getValue(SEALED), true);
                    stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                    level.playSound(null, masterPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
                    player.displayClientMessage(Component.translatable(
                            cauldronType.isLihuo() ? "message.aewcys_alchemy.lit_lihuo_geothermal" : "message.aewcys_alchemy.lit_ordinary"), true);
                    HerbIdentificationHandler.unlockAllFromCauldron(player, furnace.getIngredients());
                    furnace.playThermalStateCueIfBalanced(level, masterPos);
                } else {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.already_lit_ordinary"), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 1b) Fire Charge -> direct strong ignition for Lihuo Crimson-Gold Cauldron (when ordinary flame is not yet lit)
        if (stack.is(Items.FIRE_CHARGE) && cauldronType.requiresStrongIgnition() && !furnace.isOrdinaryLit()) {
            if (!level.isClientSide()) {
                if (furnace.isDisabled()) {
                    level.playSound(null, masterPos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 0.6f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
                } else if (furnace.igniteOrdinary()) {
                    setStructureState(level, masterPos, masterState, masterState.getValue(SEALED), true);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    level.playSound(null, masterPos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0f, 0.95f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.lit_lihuo"), true);
                    HerbIdentificationHandler.unlockAllFromCauldron(player, furnace.getIngredients());
                    furnace.playThermalStateCueIfBalanced(level, masterPos);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 2) Soul Flint & Steel -> ignite cyan soul flame
        if (stack.is(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get())) {
            if (!level.isClientSide()) {
                if (furnace.isDisabled()) {
                    level.playSound(null, masterPos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 0.6f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
                } else if (furnace.igniteSoul()) {
                    setStructureState(level, masterPos, masterState, masterState.getValue(SEALED), true);
                    stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                    level.playSound(null, masterPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0f, 0.78f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.lit_soul"), true);
                    HerbIdentificationHandler.unlockAllFromCauldron(player, furnace.getIngredients());
                    furnace.playThermalStateCueIfBalanced(level, masterPos);
                } else {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.already_lit_soul"), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 3) Water Bottle -> dual-zone: aim at upper/mid liquid to wash chamber; aim at hearth/body to extinguish fire only
        if (isWaterBottle(stack)) {
            if (!level.isClientSide()) {
                boolean liquidHit = !masterState.getValue(SEALED) && isLiquidHit(masterState, masterPos, hitResult);
                if (liquidHit && furnace.canWashLiquid()) {
                    if (furnace.tryWashChamber(player)) {
                        consumeWaterReturnGlass(stack, player);
                    }
                } else if (furnace.extinguishAll(level, masterPos)) {
                    setStructureState(level, masterPos, masterState, masterState.getValue(SEALED), false);
                    consumeWaterReturnGlass(stack, player);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.extinguished"), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.not_lit"), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 3b) Empty Glass Bottle aimed at liquid zone in AUX_TUNING -> scoop molten main liquid into Medicinal Liquid Bottle
        if (stack.is(Items.GLASS_BOTTLE)
                && !masterState.getValue(SEALED)
                && isLiquidHit(masterState, masterPos, hitResult)
                && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING) {
            if (!level.isClientSide()) {
                furnace.tryScoopLiquidToBottle(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 3c) Medicinal Liquid Bottle aimed at open window -> pour stored molten liquid back into empty cauldron
        if (stack.getItem() instanceof MedicinalLiquidBottleItem) {
            if (masterState.getValue(SEALED)) {
                if (!level.isClientSide()) {
                    level.playSound(null, masterPos, SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f, 1.4f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.unseal_before_insert"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!level.isClientSide()) {
                furnace.tryPourLiquidFromBottle(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 4) Tiered Recipe Plaque -> inscribe finished pill recipe (if blank) or mount onto signboard (if recorded)
        if (stack.getItem() instanceof RecipePlaqueItem plaqueItem) {
            if (!level.isClientSide()) {
                if (plaqueItem.getPlaqueData(stack).recorded()) {
                    furnace.tryMountPlaque(stack, player);
                } else {
                    furnace.tryInscribePlaque(stack, player);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 5) Pill Bottle -> scoop ALL condensed pills at once when unsealed
        if (stack.getItem() instanceof PillBottleItem) {
            if (masterState.getValue(SEALED)) {
                if (!level.isClientSide()) {
                    level.playSound(null, masterPos, SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f, 1.4f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.unseal_before_harvest"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!level.isClientSide()) {
                furnace.tryHarvestToBottle(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        boolean cavityHit = isCavityHit(masterState, masterPos, hitResult);
        boolean openAndLit = !masterState.getValue(SEALED) && furnace.isAnyFlameLit();

        // 5b) Cold quench (snowball / ice / packed ice / blue ice) on Lihuo body or sealed window to vent pressure & cool
        if (cauldronType.supportsPressureAndFan()
                && (!cavityHit || masterState.getValue(SEALED))
                && isColdQuenchItem(stack)) {
            if (!level.isClientSide()) {
                furnace.tryCoolQuench(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 6) Structural repair when cauldron is damaged (aim outside open+lit cavity, or anytime unlit/sealed)
        if (furnace.getIntegrity() < furnace.getMaxIntegrity()
                && (!cavityHit || !openAndLit)
                && (stack.is(Items.GOLD_INGOT) || stack.is(Items.COPPER_INGOT) || stack.is(Items.BRICK))) {
            if (!level.isClientSide()) {
                furnace.tryRepair(stack, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 7) Ingredient insertion into 7-slot chamber (normal click = 1, Shift+click = full stack)
        if (!cavityHit) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.aim_cavity_to_insert"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        if (furnace.isDisabled()) {
            if (!level.isClientSide()) {
                level.playSound(null, masterPos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 0.6f);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        if (masterState.getValue(SEALED)) {
            if (!level.isClientSide()) {
                level.playSound(null, masterPos, SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f, 1.4f);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.unseal_before_insert"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // MAIN_LOADING allows inserting main ingredients even before ignition; AUX_TUNING allows aux anytime open
        if (!level.isClientSide()) {
            int maxToInsert = player.isShiftKeyDown() ? stack.getCount() : 1;
            furnace.tryInsertIngredient(stack, player, maxToInsert);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    private void sealAndPreview(Level level, BlockPos masterPos, BlockState masterState,
                                AlchemyFurnaceBlockEntity furnace, Player player) {
        setStructureState(level, masterPos, masterState, true, masterState.getValue(LIT));
        furnace.syncToClient();
        level.playSound(null, masterPos, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.8f, 1.25f);
        if (furnace.isTurbidLiquid()) {
            return;
        }
        furnace.previewBatch().ifPresent(preview -> {
            String seconds = String.format(Locale.ROOT, "%.1f", preview.totalTicks() / 20.0f);
            if (preview.discountPercent() > 0) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.sealed_batch",
                        preview.outputPillCount(), seconds, preview.discountPercent()), true);
            } else {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.sealed_single",
                        preview.outputPillCount(), seconds), true);
            }
        });
    }

    private static boolean isColdQuenchItem(ItemStack stack) {
        return stack.is(Items.SNOWBALL)
                || stack.is(Items.ICE)
                || stack.is(Items.PACKED_ICE)
                || stack.is(Items.BLUE_ICE);
    }

    private static void consumeWaterReturnGlass(ItemStack stack, Player player) {
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (!player.addItem(bottle)) {
                player.drop(bottle, false);
            }
        }
    }

    public void setStructureState(Level level, BlockPos masterPos, BlockState masterState, boolean sealed, boolean lit) {
        Direction facing = masterState.getValue(FACING);
        for (int part = 0; part < PART_COUNT; part++) {
            BlockPos partPos = getPartPos(masterPos, facing, part);
            BlockState partState = level.getBlockState(partPos);
            if (partState.is(this)) {
                BlockState updated = partState.setValue(SEALED, sealed).setValue(LIT, lit);
                if (!updated.equals(partState)) {
                    level.setBlock(partPos, updated, Block.UPDATE_ALL);
                }
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && !player.isCreative() && !isMaster(state) && state.canHarvestBlock(level, pos, player)) {
            Block.popResource(level, pos, new ItemStack(this));
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !TEARING_DOWN.get()) {
            TEARING_DOWN.set(true);
            try {
                Direction facing = state.getValue(FACING);
                BlockPos masterPos = getMasterPos(state, pos);
                if (!level.isClientSide() && level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace) {
                    Containers.dropContents(level, masterPos, furnace.getDrops());
                    level.updateNeighbourForOutputSignal(masterPos, this);
                }
                for (int part = 0; part < PART_COUNT; part++) {
                    BlockPos siblingPos = getPartPos(masterPos, facing, part);
                    if (!siblingPos.equals(pos) && level.getBlockState(siblingPos).is(this)) {
                        level.setBlock(siblingPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            } finally {
                TEARING_DOWN.set(false);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isMaster(state) ? new AlchemyFurnaceBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!isMaster(state)) {
            return null;
        }
        if (level.isClientSide()) {
            return createTickerHelper(type, AewcysAlchemyRegistries.ALCHEMY_FURNACE_BE.get(), AlchemyFurnaceBlockEntity::clientTick);
        }
        return createTickerHelper(type, AewcysAlchemyRegistries.ALCHEMY_FURNACE_BE.get(), AlchemyFurnaceBlockEntity::serverTick);
    }

    /**
     * Checks whether the click hits the front viewing cavity (or inner core accessed through it).
     */
    public static boolean isCavityHit(BlockState masterState, BlockPos masterPos, BlockHitResult hit) {
        Direction facing = masterState.getValue(FACING);
        Direction right = facing.getCounterClockWise();
        Direction back = facing.getOpposite();

        Vec3 rel = hit.getLocation().subtract(masterPos.getX() + 0.5, masterPos.getY() + 0.5, masterPos.getZ() + 0.5);
        double u = rel.x * right.getStepX() + rel.z * right.getStepZ();
        double d = rel.x * back.getStepX() + rel.z * back.getStepZ();
        double y = rel.y;

        return Math.abs(u) <= 0.72 && y >= -0.68 && y <= 0.30 && (hit.getDirection() == facing || d <= 0.78);
    }

    /**
     * Checks whether the click hits the upper/mid molten-liquid region inside the front window
     * (distinguished from the lower hearth flame bed where y < -0.28).
     */
    public static boolean isLiquidHit(BlockState masterState, BlockPos masterPos, BlockHitResult hit) {
        if (!isCavityHit(masterState, masterPos, hit)) {
            return false;
        }
        double relY = hit.getLocation().y - (masterPos.getY() + 0.5);
        return relY >= -0.28;
    }

    /**
     * Checks whether the click hits the front upper signboard area where recipe plaques mount.
     */
    public static boolean isPlaqueHit(BlockState masterState, BlockPos masterPos, BlockHitResult hit) {
        Direction facing = masterState.getValue(FACING);
        Direction right = facing.getCounterClockWise();
        Direction back = facing.getOpposite();

        Vec3 rel = hit.getLocation().subtract(masterPos.getX() + 0.5, masterPos.getY() + 0.5, masterPos.getZ() + 0.5);
        double u = rel.x * right.getStepX() + rel.z * right.getStepZ();
        double d = rel.x * back.getStepX() + rel.z * back.getStepZ();
        double y = rel.y;

        return Math.abs(u) <= 0.45 && y > 0.25 && y <= 0.75 && d <= 0.20 && hit.getDirection() == facing;
    }

    private static boolean isWaterBottle(ItemStack stack) {
        if (!stack.is(Items.POTION)) {
            return false;
        }
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        return contents.is(Potions.WATER);
    }
}
