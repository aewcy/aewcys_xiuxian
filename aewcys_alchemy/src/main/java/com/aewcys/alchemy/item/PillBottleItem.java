package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.PillBottleContents;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Jade Pill Bottle storing up to 64 * 6 = 384 pills across 6 internal slots.
 * Right-click an unsealed Alchemy Furnace to harvest all condensed pills at once;
 * right-click in air to withdraw 1 pill (or Shift+Right-Click for 1 full stack) to eat manually.
 */
public class PillBottleItem extends Item {
    public PillBottleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bottleStack = player.getItemInHand(hand);
        PillBottleContents contents = bottleStack.getOrDefault(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), PillBottleContents.EMPTY);
        if (contents.isEmpty()) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.bottle_empty"), true);
            }
            return InteractionResultHolder.pass(bottleStack);
        }

        if (!level.isClientSide()) {
            PillBottleContents.ExtractResult result = player.isShiftKeyDown()
                    ? contents.extractOneStack()
                    : contents.extractOne();
            if (!result.extracted().isEmpty()) {
                bottleStack.set(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), result.updated());
                if (!player.addItem(result.extracted())) {
                    player.drop(result.extracted(), false);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7f, 1.3f);
            }
        }
        return InteractionResultHolder.sidedSuccess(bottleStack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        PillBottleContents contents = stack.getOrDefault(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), PillBottleContents.EMPTY);
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.bottle_capacity",
                contents.totalCount(), PillBottleContents.MAX_TOTAL_CAPACITY).withStyle(ChatFormatting.AQUA));

        for (ItemStack stored : contents.stacks()) {
            tooltip.add(Component.literal(" - ")
                    .append(stored.getHoverName())
                    .append(Component.literal(" ×" + stored.getCount()).withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (contents.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.bottle_hint_collect").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.bottle_hint_withdraw").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
