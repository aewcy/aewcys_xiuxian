package com.aewcys.alchemy.item;

import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.StarfallFlowerBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.event.SpiritHerbCatalysisHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Creative/testing Time Dial for accelerating spirit herb growth, day/night cycles, and cauldron brewing.
 */
public class TimeDialItem extends Item {
    public static final int HERB_BURST_RADIUS = 5;
    public static final int HERB_BURST_TICKS = 60;
    public static final int AIR_SKIP_TICKS = 6000;
    public static final int AIR_HERB_RADIUS = 8;

    public TimeDialItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        if (player == null) {
            return InteractionResult.PASS;
        }

        BlockState clicked = level.getBlockState(pos);

        // 1) Sneak + right-click cauldron: fast-forward active melting or condensing
        if (player.isShiftKeyDown() && clicked.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock) {
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                BlockPos masterPos = furnaceBlock.getMasterPos(clicked, pos);
                if (sl.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace) {
                    int advanced = furnace.accelerateForTesting(sl, masterPos, 40);
                    if (advanced > 0) {
                        sl.playSound(null, masterPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.5f);
                        sl.sendParticles(ParticleTypes.END_ROD, masterPos.getX() + 0.5, masterPos.getY() + 0.8, masterPos.getZ() + 0.5,
                                12, 0.4, 0.3, 0.4, 0.03);
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.time_dial_cauldron", advanced), true);
                    } else {
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.time_dial_cauldron_idle"), true);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        // 2) Right-click herb or soil: burst-accelerate herbs within radius 5
        boolean isHerbOrSoil = clicked.getBlock() instanceof SpiritHerbBlock
                || clicked.is(SpiritHerbBlock.SPIRIT_HERB_SOIL)
                || level.getBlockState(pos.above()).getBlock() instanceof SpiritHerbBlock;
        if (isHerbOrSoil) {
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                int progressed = accelerateHerbsInRadius(sl, pos, HERB_BURST_RADIUS, HERB_BURST_TICKS);
                sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.4f);
                sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                        18, 1.5, 0.4, 1.5, 0.08);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.time_dial_herbs", progressed), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            if (player.isShiftKeyDown()) {
                int rate = SpiritHerbCatalysisHandler.cycleTimeDialRate(player.getUUID());
                sl.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.7f, rate == 1 ? 0.9f : 1.35f);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.time_dial_rate", rate), true);
            } else {
                long newTime = sl.getDayTime() + AIR_SKIP_TICKS;
                sl.setDayTime(newTime);
                int progressed = accelerateHerbsInRadius(sl, player.blockPosition(), AIR_HERB_RADIUS, 24);
                String phaseKey = sl.isNight() ? "message.aewcys_alchemy.time_phase_night" : "message.aewcys_alchemy.time_phase_day";
                sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 1.2f);
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.time_dial_skip",
                        Component.translatable(phaseKey), progressed), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    public static int accelerateHerbsInRadius(ServerLevel level, BlockPos center, int radius, int ticksPerHerb) {
        int progressed = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState state = level.getBlockState(cursor);
                    if (state.getBlock() instanceof SpiritHerbBlock herb) {
                        BlockPos immutable = cursor.immutable();
                        boolean changed = false;
                        if (herb instanceof StarfallFlowerBlock starfall) {
                            changed |= starfall.refreshBloomState(state, level, immutable);
                            state = level.getBlockState(immutable);
                        }
                        float cachedMult = -1.0f;
                        for (int t = 0; t < ticksPerHerb; t++) {
                            int age = state.getValue(SpiritHerbBlock.AGE);
                            if (age >= SpiritHerbBlock.MAX_AGE) {
                                break;
                            }
                            if (age >= 1 && cachedMult < 0.0f) {
                                cachedMult = herb.computeCenturySpeedMultiplier(level, immutable);
                                if (cachedMult <= 0.0f) {
                                    break;
                                }
                            }
                            if (herb.advanceGrowthTickWithPrecomputedMult(state, level, immutable, level.random, 12.0f, cachedMult)) {
                                changed = true;
                                state = level.getBlockState(immutable);
                                if (state.getValue(SpiritHerbBlock.AGE) >= SpiritHerbBlock.MAX_AGE) {
                                    break;
                                }
                            }
                        }
                        if (changed) {
                            progressed++;
                        }
                    }
                }
            }
        }
        return progressed;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.time_dial_1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.time_dial_2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.time_dial_3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
