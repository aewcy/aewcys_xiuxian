package com.aewcys.immortality.item;

import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.SpiritStoneData;
import com.aewcys.immortality.api.SpiritStoneGrade;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure Qi crystal item (灵石) in 4 tiers (下品/中品/上品/极品):
 * - Hold right-click to float it before the cultivator and slowly absorb pure Spirit Energy.
 * - Remembers remaining Spirit Energy capacity across partial draws, capped at 5 absorption uses per stone.
 * - Restores Spirit Energy only (no toxicity, no pills tolerance, no extra buffs).
 */
public class SpiritStoneItem extends Item {
    public static final int USE_DURATION_TICKS = 72000;

    private static final class ActiveSession {
        final InteractionHand hand;
        final SpiritStoneGrade grade;
        final ItemStack stackRef;
        final int startUses;
        double remainingSpirit;
        double absorbedThisHold;
        boolean committed;

        ActiveSession(InteractionHand hand, SpiritStoneGrade grade, ItemStack stackRef,
                      double remainingSpirit, int startUses) {
            this.hand = hand;
            this.grade = grade;
            this.stackRef = stackRef;
            this.remainingSpirit = remainingSpirit;
            this.startUses = startUses;
        }
    }

    private static final Map<UUID, ActiveSession> SERVER_SESSIONS = new ConcurrentHashMap<>();

    private final SpiritStoneGrade grade;
    private final DustParticleOptions auraDust;

    public SpiritStoneItem(SpiritStoneGrade grade, Properties properties) {
        super(properties);
        this.grade = grade;
        this.auraDust = new DustParticleOptions(grade.auraRgb(), 0.72f);
    }

    public SpiritStoneGrade grade() {
        return grade;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return stack.has(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get()) ? 1 : 64;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.EAT;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stack.has(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get());
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        SpiritStoneData data = SpiritStoneData.fromStack(stack, grade);
        if (data.isExhausted()) {
            return 0;
        }
        return Math.max(1, Math.min(13, (int) Math.round(13.0 * (data.remainingSpirit() / grade.maxSpirit()))));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return grade.barColorRgb();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        PlayerCultivationData cultData = CultivationLogic.getData(player);
        double maxSpirit = CultivationLogic.getMaxSpiritEnergy(player);

        if (!cultData.canCultivate() || cultData.realm().level() < 1 || maxSpirit <= 0.0) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.spirit_stone_requires_realm")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        SpiritStoneData stoneData = SpiritStoneData.fromStack(stack, grade);
        if (stoneData.isExhausted()) {
            if (!level.isClientSide()) {
                stack.shrink(1);
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.spirit_stone_empty")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (cultData.spiritEnergy() >= maxSpirit - 0.01) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.spirit_stone_spirit_full")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            SERVER_SESSIONS.remove(sp.getUUID());
            SERVER_SESSIONS.put(sp.getUUID(), new ActiveSession(
                    hand, grade, stack, stoneData.remainingSpirit(), stoneData.remainingUses()
            ));
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseTicks) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int ticksUsed = USE_DURATION_TICKS - remainingUseTicks + 1;

        if (level.isClientSide()) {
            if (ticksUsed >= 3 && ticksUsed % 2 == 0) {
                spawnDissipationWisps(level, player);
            }
            return;
        }

        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ActiveSession session = SERVER_SESSIONS.computeIfAbsent(sp.getUUID(), id -> {
            SpiritStoneData sd = SpiritStoneData.fromStack(stack, grade);
            return new ActiveSession(sp.getUsedItemHand(), grade, stack, sd.remainingSpirit(), sd.remainingUses());
        });
        if (session.committed) {
            return;
        }

        if (ticksUsed == 1) {
            level.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS,
                    0.35f, 1.0f + grade.tier() * 0.08f);
            return;
        }
        if (ticksUsed < 4) {
            return;
        }

        double maxSpirit = CultivationLogic.getMaxSpiritEnergy(sp);
        double curSpirit = CultivationLogic.getData(sp).spiritEnergy();
        double missing = Math.max(0.0, maxSpirit - curSpirit);
        double avail = Math.max(0.0, session.remainingSpirit);
        if (missing <= 0.001 || avail <= 0.001) {
            sp.stopUsingItem();
            return;
        }

        double rate = grade.absorbRateAtTick(ticksUsed);
        double gain = Math.min(avail, Math.min(missing, rate));
        if (gain > 0.001) {
            CultivationAPI.restoreSpiritEnergy(sp, gain);
            session.remainingSpirit = Math.max(0.0, session.remainingSpirit - gain);
            session.absorbedThisHold += gain;
        }

        if (ticksUsed % 5 == 0) {
            float usedFraction = (float) Math.min(1.0, session.absorbedThisHold / Math.max(1.0, grade.maxSpirit()));
            level.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.24f, 1.10f + usedFraction * 0.35f);
        }

        if (session.remainingSpirit <= 0.01 || (missing - gain) <= 0.001) {
            sp.stopUsingItem();
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!level.isClientSide() && entity instanceof ServerPlayer sp) {
            finalizeServerSession(sp, stack);
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (!entity.level().isClientSide() && entity instanceof ServerPlayer sp) {
            finalizeServerSession(sp, stack);
        }
    }

    public static void abortOrFinalizeOnLogout(ServerPlayer player) {
        abortOrFinalizeSession(player);
    }

    public static void abortOrFinalizeSession(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ActiveSession session = SERVER_SESSIONS.get(player.getUUID());
        if (session != null && !session.committed) {
            if (player.isUsingItem() && player.getUseItem() == session.stackRef) {
                player.stopUsingItem();
            } else {
                finalizeServerSession(player, session.stackRef);
            }
        }
    }

    private static void finalizeServerSession(ServerPlayer sp, ItemStack stack) {
        ActiveSession session = SERVER_SESSIONS.remove(sp.getUUID());
        if (session == null || session.committed) {
            return;
        }
        session.committed = true;

        if (session.absorbedThisHold <= 0.001) {
            return;
        }

        SpiritStoneGrade grade = session.grade;
        int nextUses = Math.max(0, session.startUses - 1);
        double nextSpirit = session.remainingSpirit <= 0.05
                ? 0.0
                : Math.round(session.remainingSpirit * 100.0) / 100.0;
        String gainedStr = formatSpirit(session.absorbedThisHold);

        ItemStack target = resolveTargetStack(sp, session, stack);
        boolean exhausted = nextSpirit <= 0.0 || nextUses <= 0;

        if (exhausted) {
            if (!target.isEmpty()) {
                target.shrink(1);
            }
            ServerLevel sl = sp.serverLevel();
            Vec3 origin = sp.getEyePosition().add(sp.getLookAngle().scale(0.65)).add(0.0, -0.18, 0.0);
            sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 12, 0.14, 0.14, 0.14, 0.03);
            sl.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.45f, 1.28f);

            Component msg = nextSpirit <= 0.0
                    ? Component.translatable("message.aewcys_immortality.spirit_stone_drained", gainedStr)
                    .withStyle(grade.chatColor())
                    : Component.translatable("message.aewcys_immortality.spirit_stone_uses_exhausted",
                    gainedStr, grade.maxUses()).withStyle(ChatFormatting.YELLOW);
            sp.displayClientMessage(msg, true);
        } else {
            SpiritStoneData nextData = new SpiritStoneData(nextSpirit, nextUses);
            if (!target.isEmpty()) {
                if (target.getCount() == 1) {
                    target.set(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get(), nextData);
                } else {
                    target.shrink(1);
                    ItemStack partial = new ItemStack(target.getItem(), 1);
                    partial.set(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get(), nextData);
                    if (!sp.getInventory().add(partial)) {
                        sp.drop(partial, false);
                    }
                }
            }
            sp.serverLevel().playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.42f, 1.38f);
            sp.displayClientMessage(Component.translatable(
                    "message.aewcys_immortality.spirit_stone_absorbed",
                    gainedStr, formatSpirit(nextSpirit), formatSpirit(grade.maxSpirit()), nextUses, grade.maxUses()
            ).withStyle(grade.chatColor()), true);
        }
    }

    private static ItemStack resolveTargetStack(ServerPlayer sp, ActiveSession session, ItemStack fallback) {
        // Strict reference identity prevents mutating a swapped-in or scrolled-onto stone of the same grade.
        if (session.stackRef != null && !session.stackRef.isEmpty()) {
            if (sp.getMainHandItem() == session.stackRef) {
                return sp.getMainHandItem();
            }
            if (sp.getOffhandItem() == session.stackRef) {
                return sp.getOffhandItem();
            }
            for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
                if (sp.getInventory().getItem(i) == session.stackRef) {
                    return session.stackRef;
                }
            }
            return session.stackRef;
        }
        ItemStack inHand = sp.getItemInHand(session.hand);
        if (!inHand.isEmpty() && inHand.getItem() instanceof SpiritStoneItem item && item.grade() == session.grade) {
            return inHand;
        }
        return fallback;
    }

    private void spawnDissipationWisps(Level level, Player player) {
        Vec3 look = player.getLookAngle();
        Vec3 floatPos = player.getEyePosition()
                .add(look.scale(0.65))
                .add(0.0, -0.18, 0.0);
        Vec3 towardBody = player.position().add(0.0, player.getBbHeight() * 0.62, 0.0).subtract(floatPos).scale(0.08);

        var rand = level.getRandom();
        double ox = (rand.nextDouble() - 0.5) * 0.22;
        double oy = (rand.nextDouble() - 0.5) * 0.20;
        double oz = (rand.nextDouble() - 0.5) * 0.22;
        level.addParticle(auraDust, floatPos.x + ox, floatPos.y + oy, floatPos.z + oz,
                towardBody.x, towardBody.y, towardBody.z);

        if (rand.nextFloat() < 0.45f) {
            level.addParticle(ParticleTypes.END_ROD,
                    floatPos.x + ox * 0.7, floatPos.y + oy * 0.7, floatPos.z + oz * 0.7,
                    towardBody.x * 0.7, towardBody.y * 0.7, towardBody.z * 0.7);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        SpiritStoneData data = SpiritStoneData.fromStack(stack, grade);
        tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_stone.usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(
                "tooltip.aewcys_immortality.spirit_stone.capacity",
                formatSpirit(data.remainingSpirit()),
                formatSpirit(grade.maxSpirit())
        ).withStyle(grade.chatColor()));

        ChatFormatting usesColor = data.remainingUses() <= 1 ? ChatFormatting.RED
                : (data.remainingUses() < grade.maxUses() ? ChatFormatting.GOLD : ChatFormatting.AQUA);
        tooltip.add(Component.translatable(
                "tooltip.aewcys_immortality.spirit_stone.uses",
                data.remainingUses(), grade.maxUses()
        ).withStyle(usesColor));

        if (data.isPristine(grade) && stack.getComponentsPatch().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.aewcys_immortality.spirit_stone.craftable")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    public static String formatSpirit(double value) {
        long rounded = Math.round(value);
        if (Math.abs(value - rounded) < 0.05) {
            return Long.toString(rounded);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
