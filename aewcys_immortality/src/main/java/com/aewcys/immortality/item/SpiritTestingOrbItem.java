package com.aewcys.immortality.item;

import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.logic.CultivationLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Spirit Testing Orb (测灵球) inspired by Xiaoxiang Cultivation World:
 * reveals hidden Spirit Roots and aptitude in True Cultivation mode, and displays
 * full 1000-point Five-Element root breakdown when inspected again.
 */
public class SpiritTestingOrbItem extends Item {
    public static final int USE_DURATION_TICKS = 24; // 1.2s activation hold; ritual then runs hands-free (15s new / 5s inspect)

    public SpiritTestingOrbItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        int elapsed = USE_DURATION_TICKS - remainingUseDuration;
        if (!level.isClientSide() && (elapsed == 8 || elapsed == 18) && entity instanceof ServerPlayer player) {
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.PLAYERS, 0.35f, elapsed == 8 ? 0.85f : 1.05f);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer player) {
            CultivationLogic.startSpiritOrbRitual(player, level);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_testing_orb.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_testing_orb.2").withStyle(ChatFormatting.AQUA));
    }
}
