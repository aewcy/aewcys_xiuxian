package com.aewcys.alchemy.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Jade Herb Spade: dedicated harvesting tool for Tier 3-5 spirit herbs.
 * - Right-click mature/century plant: harvests cleanly and keeps the root (resets to Stage 0).
 * - Left-click break: uproots full maturity with a chance for a bonus 0.6x offshoot.
 */
public class JadeHerbSpadeItem extends Item {
    public JadeHerbSpadeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.jade_herb_spade_1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.jade_herb_spade_2").withStyle(ChatFormatting.GRAY));
    }
}
