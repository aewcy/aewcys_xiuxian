package com.aewcys.immortality.item;

import com.aewcys.immortality.client.ClientHooks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Creative / developer testing tool (造化试道简) that opens the Cultivation Debug Sandbox Screen
 * to jump directly to any realm, adjust Spirit Roots, test age/lifespan, toxicity, and reincarnation.
 */
public class DebugRealmItem extends Item {
    public DebugRealmItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isCreative() && !player.hasPermissions(2)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.debug_no_permission")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide()) {
            ClientHooks.openDebugScreen();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.debug_realm_jade.1").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.debug_realm_jade.2").withStyle(ChatFormatting.GRAY));
    }
}
