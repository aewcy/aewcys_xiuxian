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
    private static final int USE_DURATION_TICKS = 24;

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
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer player) {
            PlayerCultivationData current = CultivationLogic.getData(player);
            boolean newlyTested = !current.rootTested();
            PlayerCultivationData updated = newlyTested
                    ? CultivationLogic.performSpiritRootTest(player, player.getRandom())
                    : current;

            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(),
                        28, 0.45, 0.55, 0.45, 0.12);
            }
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.1f);

            BodyElement.RootClassification rc = updated.rootClassification();
            player.sendSystemMessage(Component.translatable(
                    newlyTested ? "message.aewcys_immortality.orb_tested" : "message.aewcys_immortality.orb_inspected",
                    rc.grade().displayName(), updated.aptitude()
            ).withStyle(ChatFormatting.AQUA));

            List<Integer> roots = updated.spiritRoots();
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.orb_weights",
                    roots.get(0), roots.get(1), roots.get(2), roots.get(3), roots.get(4)
            ).withStyle(ChatFormatting.GRAY));
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_testing_orb.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_testing_orb.2").withStyle(ChatFormatting.AQUA));
    }
}
