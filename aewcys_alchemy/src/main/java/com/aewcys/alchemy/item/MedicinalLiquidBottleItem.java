package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.MedicinalLiquidData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Glass bottle filled with scooped molten main-ingredient liquid from an Alchemy Cauldron.
 * Right-click an empty open cauldron window to pour the liquid back in and resume AUX_TUNING.
 */
public class MedicinalLiquidBottleItem extends Item {
    public MedicinalLiquidBottleItem(Properties properties) {
        super(properties);
    }

    public static MedicinalLiquidData getLiquidData(ItemStack stack) {
        return stack.getOrDefault(AewcysAlchemyRegistries.MEDICINAL_LIQUID_DATA.get(), MedicinalLiquidData.EMPTY);
    }

    public static ItemStack createFilled(MedicinalLiquidData data) {
        ItemStack stack = new ItemStack(AewcysAlchemyRegistries.MEDICINAL_LIQUID_BOTTLE.get(), 1);
        stack.set(AewcysAlchemyRegistries.MEDICINAL_LIQUID_DATA.get(), data);
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        MedicinalLiquidData data = getLiquidData(stack);
        if (data.turbid()) {
            return Component.translatable("item.aewcys_alchemy.medicinal_liquid_bottle.turbid");
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        MedicinalLiquidData data = getLiquidData(stack);
        if (!data.isValid()) {
            return;
        }
        if (data.turbid()) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.liquid_turbid", data.batchCount())
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.liquid_valid", data.batchCount())
                    .withStyle(ChatFormatting.AQUA));
        }
        for (String id : data.mainIngredientIds()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Item item = rl != null ? BuiltInRegistries.ITEM.get(rl) : Items.AIR;
            Component name = item != Items.AIR ? item.getDescription() : Component.literal(id);
            tooltip.add(Component.literal(" · ").append(name).withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.liquid_pour_hint")
                .withStyle(ChatFormatting.GRAY));
    }
}
