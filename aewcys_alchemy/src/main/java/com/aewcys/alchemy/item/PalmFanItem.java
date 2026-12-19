package com.aewcys.alchemy.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Alchemy Palm Fan (蒲扇) — rhythm-based bellows tool for stoking the Lihuo Crimson-Gold Cauldron.
 * Fanning at a steady 2~4s cadence escalates progress boost from 2% -> 4% -> 6% -> 8%,
 * whereas rapid fanning (<= 2s) spikes furnace pressure and overheat risk.
 */
public class PalmFanItem extends Item {
    public PalmFanItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.palm_fan.usage").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.palm_fan.rhythm").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.palm_fan.warning").withStyle(ChatFormatting.RED));
    }
}
