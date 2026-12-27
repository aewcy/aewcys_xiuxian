package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.SpiritHerbSpec;
import com.aewcys.alchemy.block.StarfallFlowerBlock;
import com.aewcys.alchemy.client.ClientKnownHerbsCache;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.function.Supplier;

/**
 * Dual-purpose spirit herb item:
 * - Normal right-click: fast light tasting (Channel A herb identification).
 * - Sneak + right-click valid soil (or water for aquatic herbs): transplants as Stage 0 sprout.
 *   Century (1.5x) herbs cannot be directly transplanted to prevent accidental downgrade.
 */
public class SpiritHerbItem extends Item {
    public static final FoodProperties HERB_TASTE_FOOD = new FoodProperties.Builder()
            .alwaysEdible()
            .fast()
            .nutrition(1)
            .saturationModifier(0.1f)
            .build();

    private final Supplier<? extends SpiritHerbBlock> blockSupplier;

    public SpiritHerbItem(Supplier<? extends SpiritHerbBlock> blockSupplier, Properties properties) {
        super(properties.food(HERB_TASTE_FOOD));
        this.blockSupplier = blockSupplier;
    }

    public SpiritHerbBlock getHerbBlock() {
        return blockSupplier.get();
    }

    @Override
    public Component getName(ItemStack stack) {
        HerbMaturityData.Tier tier = HerbMaturityData.getTier(stack);
        Component base = super.getName(stack);
        if (tier == HerbMaturityData.Tier.DAMAGED) {
            return Component.translatable("item.aewcys_alchemy.herb_prefix.damaged", base).withStyle(ChatFormatting.GRAY);
        }
        if (tier == HerbMaturityData.Tier.CENTURY) {
            return Component.translatable("item.aewcys_alchemy.herb_prefix.century", base).withStyle(ChatFormatting.GOLD);
        }
        return base;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            // Normal right-click falls through to tasting
            return InteractionResult.PASS;
        }
        SpiritHerbBlock herbBlock = blockSupplier.get();
        if (herbBlock.getSpec().aquatic()) {
            return InteractionResult.PASS;
        }

        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        BlockPos placePos = context.getClickedPos().relative(context.getClickedFace());
        return tryPlantAt(level, player, stack, placePos, herbBlock);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        SpiritHerbBlock herbBlock = blockSupplier.get();
        if (player.isShiftKeyDown() && herbBlock.getSpec().aquatic()) {
            BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos placePos = hit.getBlockPos().above();
                InteractionResult res = tryPlantAt(level, player, stack, placePos, herbBlock);
                if (res.consumesAction()) {
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
                }
            }
            return InteractionResultHolder.pass(stack);
        }
        return super.use(level, player, hand);
    }

    private InteractionResult tryPlantAt(Level level, Player player, ItemStack stack, BlockPos placePos, SpiritHerbBlock herbBlock) {
        if (HerbMaturityData.getTier(stack) == HerbMaturityData.Tier.CENTURY) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cannot_plant_century"), true);
            }
            return InteractionResult.FAIL;
        }

        BlockState existing = level.getBlockState(placePos);
        if (!existing.canBeReplaced()) {
            return InteractionResult.PASS;
        }

        BlockState plantState = herbBlock.defaultBlockState().setValue(SpiritHerbBlock.AGE, 0);
        if (herbBlock instanceof StarfallFlowerBlock) {
            plantState = plantState.setValue(StarfallFlowerBlock.BLOOMING, StarfallFlowerBlock.shouldBloom(level));
        }

        BlockPos floorPos = placePos.below();
        boolean cultivatedSoil = herbBlock.canCultivateOn(level.getBlockState(floorPos), level, floorPos);
        if (!cultivatedSoil || !plantState.canSurvive(level, placePos)) {
            if (!level.isClientSide()) {
                String key = herbBlock.getSpec().aquatic()
                        ? "message.aewcys_alchemy.herb_need_water"
                        : "message.aewcys_alchemy.herb_need_soil";
                player.displayClientMessage(Component.translatable(key), true);
            }
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide()) {
            level.setBlock(placePos, plantState, Block.UPDATE_ALL);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, placePos,
                    herbBlock.getSpec().aquatic() ? SoundEvents.LILY_PAD_PLACE : SoundEvents.CROP_PLANTED,
                    SoundSource.BLOCKS, 0.85f, 1.05f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        HerbMaturityData.Tier tier = HerbMaturityData.getTier(stack);
        ChatFormatting matColor = switch (tier) {
            case DAMAGED -> ChatFormatting.DARK_GRAY;
            case MATURE -> ChatFormatting.GREEN;
            case CENTURY -> ChatFormatting.GOLD;
        };
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.herb_maturity_line",
                Component.translatable(tier.translationKey()).withStyle(matColor)).withStyle(ChatFormatting.GRAY));

        SpiritHerbSpec spec = blockSupplier.get().getSpec();
        if (flag.hasShiftDown()) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.herb_plant_hint").withStyle(ChatFormatting.DARK_GRAY));
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(this);
            if (ClientKnownHerbsCache.isKnown(id)) {
                tooltip.add(Component.translatable(spec.centuryConditionKey()).withStyle(ChatFormatting.DARK_AQUA));
            } else {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.herb_century_array_locked")
                        .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
        }
    }
}
