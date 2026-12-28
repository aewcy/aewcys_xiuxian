package com.aewcys.immortality.item;

import com.aewcys.immortality.api.GongfaBookGrade;
import com.aewcys.immortality.api.GongfaDefinition;
import com.aewcys.immortality.client.ClientCultivationCache;
import com.aewcys.immortality.logic.CultivationLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
 * Reusable carrier manual item (功法书) for the four tiers (下品/中品/上品/天品).
 * Identical blank copies stack up to 64; concrete manuals (e.g. 《引气诀》) attach a GongfaData
 * component and can be comprehended by holding right-click.
 */
public class GongfaBookItem extends Item {
    private static final int COMPREHEND_TICKS = 24;
    private final GongfaBookGrade grade;

    public GongfaBookItem(GongfaBookGrade grade, Properties properties) {
        super(properties);
        this.grade = grade;
    }

    public GongfaBookGrade grade() {
        return grade;
    }

    @Override
    public Component getName(ItemStack stack) {
        GongfaDefinition def = GongfaDefinition.fromStack(stack);
        if (def != null) {
            return def.displayName();
        }
        return super.getName(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return GongfaDefinition.fromStack(stack) != null ? COMPREHEND_TICKS : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return GongfaDefinition.fromStack(stack) != null ? UseAnim.BOW : UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        GongfaDefinition def = GongfaDefinition.fromStack(stack);
        if (def == null) {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer player) {
            GongfaDefinition def = GongfaDefinition.fromStack(stack);
            if (def != null && CultivationLogic.learnGongfa(player, def)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GongfaDefinition def = GongfaDefinition.fromStack(stack);
        if (def == null) {
            tooltip.add(Component.translatable("tooltip.aewcys_immortality.gongfa_book.carrier", grade.gradeLabel())
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.aewcys_immortality.gongfa_book.slot_hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.gongfa.meta",
                def.grade().gradeLabel(), def.elementLabel(), String.format("%.1f", def.cultivationMultiplier()))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(def.descKey()).withStyle(ChatFormatting.DARK_AQUA));
        boolean learned = context.level() != null && context.level().isClientSide()
                && ClientCultivationCache.get().hasLearnedGongfa(def.id());
        if (learned) {
            tooltip.add(Component.translatable("tooltip.aewcys_immortality.gongfa.already_learned")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.add(Component.translatable("tooltip.aewcys_immortality.gongfa.use_to_learn")
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
