package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.item.TimeDialItem;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles range-based spirit herb catalysis hooks (Tribulation -> Thundervein Vine,
 * Dual-Flame Tier 4-5 condense -> Nine-Leaf Lingzhi) and TimeDial continuous speed-up ticking.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class SpiritHerbCatalysisHandler {
    // TODO(balance): Range-based catalysis constants marked for future probability/visual tuning.
    public static final int THUNDERVEIN_FURNACE_RADIUS = 6;
    public static final int THUNDERVEIN_ROD_RADIUS = 3;
    public static final int MAX_CATALYSIS_CONDUCTORS = 16;
    public static final int LINGZHI_FURNACE_RADIUS = 5;

    private static final Map<UUID, Integer> ACTIVE_TIME_RATES = new ConcurrentHashMap<>();

    private SpiritHerbCatalysisHandler() {
    }

    public static int cycleTimeDialRate(UUID playerId) {
        int current = ACTIVE_TIME_RATES.getOrDefault(playerId, 1);
        int next = switch (current) {
            case 1 -> 4;
            case 4 -> 16;
            default -> 1;
        };
        if (next == 1) {
            ACTIVE_TIME_RATES.remove(playerId);
        } else {
            ACTIVE_TIME_RATES.put(playerId, next);
        }
        return next;
    }

    public static int getTimeDialRate(UUID playerId) {
        return ACTIVE_TIME_RATES.getOrDefault(playerId, 1);
    }

    public static void clearTimeDialRates() {
        ACTIVE_TIME_RATES.clear();
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE_TIME_RATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (ACTIVE_TIME_RATES.isEmpty()) {
            return;
        }
        var server = event.getServer();
        for (Map.Entry<UUID, Integer> entry : ACTIVE_TIME_RATES.entrySet()) {
            int rate = entry.getValue();
            if (rate <= 1) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            ServerLevel level = player.serverLevel();
            // Advance world dayTime by extra (rate - 1) ticks
            level.setDayTime(level.getDayTime() + (rate - 1));
            // Every 5 ticks, apply accelerated herb growth around the player
            if (level.getGameTime() % 5 == 0) {
                TimeDialItem.accelerateHerbsInRadius(level, player.blockPosition(), 8, Math.max(1, rate / 2));
            }
        }
    }

    /**
     * Range-based catalysis triggered on tribulation lightning strikes:
     * Mature (age >= 1) Tier-3 spirit herbs within furnace radius 6 or lightning-rod radius 3 mutate into Thundervein Vine.
     *
     * @return number of herbs catalyzed into Thundervein Vine
     */
    public static int tryCatalyzeThunderveinVine(ServerLevel level, BlockPos furnacePos, List<BlockPos> lightningRods) {
        int converted = 0;
        converted += catalyzeTier3InRadius(level, furnacePos, THUNDERVEIN_FURNACE_RADIUS);
        if (lightningRods != null && !lightningRods.isEmpty()) {
            Set<Long> scanned = new HashSet<>();
            int outerScanned = 0;
            for (BlockPos rodPos : lightningRods) {
                if (!scanned.add(rodPos.asLong())) {
                    continue;
                }
                // Conductors whose entire 7x6x7 box lies strictly inside the furnace's 13x6x13 box need no rescan
                if (Math.abs(rodPos.getX() - furnacePos.getX()) <= 3
                        && Math.abs(rodPos.getZ() - furnacePos.getZ()) <= 3
                        && rodPos.getY() == furnacePos.getY()) {
                    continue;
                }
                if (outerScanned >= MAX_CATALYSIS_CONDUCTORS) {
                    break;
                }
                outerScanned++;
                converted += catalyzeTier3InRadius(level, rodPos, THUNDERVEIN_ROD_RADIUS);
            }
        }
        return converted;
    }

    private static int catalyzeTier3InRadius(ServerLevel level, BlockPos center, int radius) {
        int converted = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState state = level.getBlockState(cursor);
                    if (state.getBlock() instanceof SpiritHerbBlock herb
                            && herb.getSpec().tier() == 3
                            && !herb.getSpec().aquatic()
                            && state.getValue(SpiritHerbBlock.AGE) >= 1) {
                        BlockPos pos = cursor.immutable();
                        level.setBlock(pos,
                                AewcysAlchemyRegistries.THUNDERVEIN_VINE_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, 0),
                                Block.UPDATE_ALL);
                        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                                14, 0.3, 0.3, 0.3, 0.05);
                        level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.45f, 1.5f);
                        converted++;
                    }
                }
            }
        }
        return converted;
    }

    /**
     * Range-based catalysis triggered when a Dual-Flame furnace condenses a Tier 4-5 non-flawed pill:
     * Century (age == 2) Tier-4 herbs within radius 5 derive a Nine-Leaf Lingzhi sprout on an adjacent valid soil spot.
     *
     * @return number of Nine-Leaf Lingzhi sprouts derived
     */
    public static int tryDeriveNineLeafLingzhi(ServerLevel level, BlockPos furnacePos) {
        int derived = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState lingzhiState = AewcysAlchemyRegistries.NINE_LEAF_LINGZHI_BLOCK.get()
                .defaultBlockState().setValue(SpiritHerbBlock.AGE, 0);

        for (int dx = -LINGZHI_FURNACE_RADIUS; dx <= LINGZHI_FURNACE_RADIUS; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -LINGZHI_FURNACE_RADIUS; dz <= LINGZHI_FURNACE_RADIUS; dz++) {
                    cursor.set(furnacePos.getX() + dx, furnacePos.getY() + dy, furnacePos.getZ() + dz);
                    BlockState state = level.getBlockState(cursor);
                    if (state.getBlock() instanceof SpiritHerbBlock herb
                            && herb.getSpec().tier() == 4
                            && state.getValue(SpiritHerbBlock.AGE) >= SpiritHerbBlock.MAX_AGE) {
                        BlockPos host = cursor.immutable();
                        BlockPos target = findAdjacentPlantableSpot(level, host, lingzhiState);
                        if (target != null) {
                            level.setBlock(target, lingzhiState, Block.UPDATE_ALL);
                            level.sendParticles(ParticleTypes.END_ROD,
                                    target.getX() + 0.5, target.getY() + 0.45, target.getZ() + 0.5,
                                    14, 0.25, 0.25, 0.25, 0.03);
                            level.playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.35f);
                            derived++;
                            return derived; // At most 1 Lingzhi sprout derived per condense
                        }
                    }
                }
            }
        }
        return derived;
    }

    private static BlockPos findAdjacentPlantableSpot(ServerLevel level, BlockPos host, BlockState lingzhiState) {
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] off : offsets) {
            BlockPos cand = host.offset(off[0], 0, off[1]);
            if (level.getBlockState(cand).isAir() && lingzhiState.canSurvive(level, cand)) {
                return cand;
            }
        }
        return null;
    }
}
