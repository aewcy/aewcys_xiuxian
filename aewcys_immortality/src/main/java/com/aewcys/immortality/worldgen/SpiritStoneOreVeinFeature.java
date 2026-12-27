package com.aewcys.immortality.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Places strictly face-connected small Spirit Stone ore veins within a single chunk
 * so high-grade veins stay in 1..5 blocks (mostly 2..4) and supreme-grade veins stay in 1..2 blocks.
 */
public class SpiritStoneOreVeinFeature extends Feature<SpiritStoneOreVeinFeature.Config> {
    private static final Direction[] DIRECTIONS = Direction.values();

    public record Config(
            List<OreConfiguration.TargetBlockState> targetStates,
            int minBlocks,
            int maxBlocks,
            boolean preferMiddleRange,
            float discardChanceOnAirExposure
    ) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.list(OreConfiguration.TargetBlockState.CODEC).fieldOf("targets").forGetter(Config::targetStates),
                Codec.intRange(1, 16).fieldOf("min_blocks").forGetter(Config::minBlocks),
                Codec.intRange(1, 16).fieldOf("max_blocks").forGetter(Config::maxBlocks),
                Codec.BOOL.optionalFieldOf("prefer_middle_range", false).forGetter(Config::preferMiddleRange),
                Codec.floatRange(0.0f, 1.0f).optionalFieldOf("discard_chance_on_air_exposure", 0.0f)
                        .forGetter(Config::discardChanceOnAirExposure)
        ).apply(instance, Config::new));
    }

    public SpiritStoneOreVeinFeature(Codec<Config> codec) {
        super(codec);
    }

    public static int sampleTargetCount(Config config, RandomSource random) {
        int min = Math.min(config.minBlocks(), config.maxBlocks());
        int max = Math.max(config.minBlocks(), config.maxBlocks());
        if (min == max) {
            return min;
        }
        // High-grade default: min=1, max=5, preferMiddleRange=true -> 10%/25%/30%/25%/10%
        if (config.preferMiddleRange() && min == 1 && max == 5) {
            int roll = random.nextInt(100);
            if (roll < 10) return 1;
            if (roll < 35) return 2;
            if (roll < 65) return 3;
            if (roll < 90) return 4;
            return 5;
        }
        // Supreme-grade default: min=1, max=2 -> 65% single, 35% pair (never > 2)
        if (!config.preferMiddleRange() && min == 1 && max == 2) {
            return random.nextInt(100) < 65 ? 1 : 2;
        }
        return min + random.nextInt(max - min + 1);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        Config config = context.config();
        return placeVein(level, random, origin, config) > 0;
    }

    public int placeVein(WorldGenLevel level, RandomSource random, BlockPos origin, Config config) {
        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;

        BlockPos start = findReplaceableStart(level, random, origin, config, chunkX, chunkZ, minY, maxY);
        if (start == null) {
            return 0;
        }

        int targetCount = sampleTargetCount(config, random);
        List<BlockPos> placedList = new ArrayList<>(targetCount);
        Set<BlockPos> visited = new HashSet<>();

        BlockState firstState = matchReplacement(level.getBlockState(start), random, config);
        if (firstState == null || shouldDiscardForAir(level, start, random, config)) {
            return 0;
        }
        level.setBlock(start, firstState, 2);
        placedList.add(start);
        visited.add(start);

        List<BlockPos> frontier = new ArrayList<>();
        enqueueNeighbors(start, frontier, visited, chunkX, chunkZ, minY, maxY);

        while (placedList.size() < targetCount && !frontier.isEmpty()) {
            int idx = random.nextInt(frontier.size());
            BlockPos candidate = frontier.remove(idx);
            BlockState replacement = matchReplacement(level.getBlockState(candidate), random, config);
            if (replacement != null && !shouldDiscardForAir(level, candidate, random, config)) {
                level.setBlock(candidate, replacement, 2);
                placedList.add(candidate);
                enqueueNeighbors(candidate, frontier, visited, chunkX, chunkZ, minY, maxY);
            }
        }
        return placedList.size();
    }

    private static boolean shouldDiscardForAir(WorldGenLevel level, BlockPos pos, RandomSource random, Config config) {
        if (config.discardChanceOnAirExposure() <= 0.0f) {
            return false;
        }
        for (Direction dir : DIRECTIONS) {
            BlockPos adj = pos.relative(dir);
            if (adj.getY() >= level.getMinBuildHeight() && adj.getY() < level.getMaxBuildHeight()
                    && level.getBlockState(adj).isAir()) {
                return config.discardChanceOnAirExposure() >= 1.0f
                        || random.nextFloat() < config.discardChanceOnAirExposure();
            }
        }
        return false;
    }

    private static BlockPos findReplaceableStart(WorldGenLevel level, RandomSource random, BlockPos origin,
                                                 Config config, int chunkX, int chunkZ, int minY, int maxY) {
        if (origin.getY() >= minY && origin.getY() <= maxY
                && matchReplacement(level.getBlockState(origin), random, config) != null) {
            return origin;
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            int dx = random.nextInt(7) - 3;
            int dy = random.nextInt(5) - 2;
            int dz = random.nextInt(7) - 3;
            BlockPos p = origin.offset(dx, dy, dz);
            if ((p.getX() >> 4) != chunkX || (p.getZ() >> 4) != chunkZ) {
                continue;
            }
            if (p.getY() < minY || p.getY() > maxY) {
                continue;
            }
            if (matchReplacement(level.getBlockState(p), random, config) != null) {
                return p;
            }
        }
        return null;
    }

    private static void enqueueNeighbors(BlockPos pos, List<BlockPos> frontier, Set<BlockPos> visited,
                                         int chunkX, int chunkZ, int minY, int maxY) {
        for (Direction dir : DIRECTIONS) {
            BlockPos next = pos.relative(dir);
            if ((next.getX() >> 4) != chunkX || (next.getZ() >> 4) != chunkZ) {
                continue;
            }
            if (next.getY() < minY || next.getY() > maxY) {
                continue;
            }
            if (visited.add(next)) {
                frontier.add(next);
            }
        }
    }

    private static BlockState matchReplacement(BlockState current, RandomSource random, Config config) {
        for (OreConfiguration.TargetBlockState target : config.targetStates()) {
            if (target.target.test(current, random)) {
                return target.state;
            }
        }
        return null;
    }
}
