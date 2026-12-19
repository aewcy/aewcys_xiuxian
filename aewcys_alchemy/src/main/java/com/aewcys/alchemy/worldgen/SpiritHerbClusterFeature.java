package com.aewcys.alchemy.worldgen;

import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.StarfallFlowerBlock;
import com.aewcys.alchemy.worldgen.SpiritHerbClusterConfiguration.CompanionFilter;
import com.aewcys.alchemy.worldgen.SpiritHerbClusterConfiguration.PlacementMode;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import java.util.function.Predicate;

/**
 * Places bounded wild clusters of Tier 1-5 spirit herbs respecting habitat soil,
 * geological companion conditions, tall-herb clearance, and strict per-cluster caps.
 */
public class SpiritHerbClusterFeature extends Feature<SpiritHerbClusterConfiguration> {
    private static final float WILD_CENTURY_CHANCE = 0.07f;
    private static final float HIGH_TIER_SPROUT_CHANCE = 0.20f;

    public SpiritHerbClusterFeature(Codec<SpiritHerbClusterConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<SpiritHerbClusterConfiguration> context) {
        SpiritHerbClusterConfiguration config = context.config();
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        if (!(config.herb().value() instanceof SpiritHerbBlock herbBlock)) {
            return false;
        }

        if (config.sectionFilterBeforeRoll()) {
            if (!chunkMatchesSectionFilter(level, origin, config)) {
                return false;
            }
            if (random.nextFloat() >= config.clusterChance()) {
                return false;
            }
        } else {
            if (random.nextFloat() >= config.clusterChance()) {
                return false;
            }
            if (!chunkMatchesSectionFilter(level, origin, config)) {
                return false;
            }
        }

        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;
        BlockPos anchor = findAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock);
        if (anchor == null) {
            return false;
        }

        int minCount = Math.min(config.minCount(), config.maxCount());
        int maxCount = Math.max(config.minCount(), config.maxCount());
        int targetCount = Mth.nextInt(random, minCount, maxCount);

        return placeClusterAtAnchor(level, random, chunkMinX, chunkMinZ, anchor, targetCount, config, herbBlock) > 0;
    }

    /**
     * Places up to {@code targetCount} herbs within +/-4 blocks of {@code anchor} inside chunk bounds.
     */
    public int placeClusterAtAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            BlockPos anchor,
            int targetCount,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        int clampedTarget = Math.min(targetCount, config.maxCount());
        int placed = 0;

        if (tryPlaceSingleHerb(level, random, anchor, config, herbBlock)) {
            placed++;
        }
        if (placed >= clampedTarget) {
            return placed;
        }

        int attempts = Math.max(24, clampedTarget * 10);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < attempts && placed < clampedTarget; i++) {
            int x = anchor.getX() + random.nextInt(9) - 4;
            int z = anchor.getZ() + random.nextInt(9) - 4;
            if (x < chunkMinX || x > chunkMinX + 15 || z < chunkMinZ || z > chunkMinZ + 15) {
                continue;
            }

            if (isHeightmapMode(config.placementMode())) {
                int y = resolveHeightmapY(level, x, z, config.placementMode());
                if (y < config.minY() || y > config.maxY()) {
                    continue;
                }
                cursor.set(x, y, z);
                if (tryPlaceSatellite(level, random, cursor, config, herbBlock)) {
                    placed++;
                }
            } else {
                for (int dy = -2; dy <= 2 && placed < clampedTarget; dy++) {
                    int y = anchor.getY() + dy;
                    if (y < config.minY() || y > config.maxY()) {
                        continue;
                    }
                    cursor.set(x, y, z);
                    if (tryPlaceSatellite(level, random, cursor, config, herbBlock)) {
                        placed++;
                        break;
                    }
                }
            }
        }
        return placed;
    }

    private static boolean isHeightmapMode(PlacementMode mode) {
        return mode == PlacementMode.SURFACE
                || mode == PlacementMode.AQUATIC_SURFACE
                || mode == PlacementMode.END_SURFACE;
    }

    private boolean tryPlaceSatellite(
            WorldGenLevel level,
            RandomSource random,
            BlockPos pos,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        if (!canOccupyAndSurvive(level, pos, config, herbBlock)) {
            return false;
        }
        if (config.placementMode() == PlacementMode.NETHER_FLOOR && level.getBlockState(pos.below()).is(Blocks.BEDROCK)) {
            return false;
        }
        if (config.companionFilter() == CompanionFilter.ON_SOUL) {
            BlockState below = level.getBlockState(pos.below());
            if (!below.is(Blocks.SOUL_SOIL) && !below.is(Blocks.SOUL_SAND)) {
                return false;
            }
        }
        return tryPlaceSingleHerb(level, random, pos, config, herbBlock);
    }

    private boolean tryPlaceSingleHerb(
            WorldGenLevel level,
            RandomSource random,
            BlockPos pos,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        if (!canOccupyAndSurvive(level, pos, config, herbBlock)) {
            return false;
        }
        int age;
        if (config.allowWildCentury()) {
            age = random.nextFloat() < WILD_CENTURY_CHANCE ? SpiritHerbBlock.MAX_AGE : 1;
        } else {
            age = random.nextFloat() < HIGH_TIER_SPROUT_CHANCE ? 0 : 1;
        }

        BlockState state = herbBlock.defaultBlockState().setValue(SpiritHerbBlock.AGE, age);
        if (herbBlock instanceof StarfallFlowerBlock) {
            state = state.setValue(StarfallFlowerBlock.BLOOMING, StarfallFlowerBlock.shouldBloom(level.getLevel()));
        }
        if (!state.canSurvive(level, pos)) {
            return false;
        }
        return level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private BlockPos findAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        return switch (config.placementMode()) {
            case SURFACE, END_SURFACE -> findSurfaceAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 28);
            case AQUATIC_SURFACE -> findSurfaceAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 48);
            case SURFACE_OR_SHALLOW_CAVE -> {
                BlockPos surface = findSurfaceAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 18);
                yield surface != null ? surface : findCaveAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 28);
            }
            case SURFACE_OR_CAVE -> {
                BlockPos cave = findCaveAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 32);
                yield cave != null ? cave : findSurfaceAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 16);
            }
            case CAVE_FLOOR -> findCaveAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 48);
            case NETHER_FLOOR -> findNetherAnchor(level, random, chunkMinX, chunkMinZ, config, herbBlock, 48);
        };
    }

    private BlockPos findSurfaceAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock,
            int tries
    ) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < tries; i++) {
            int x = chunkMinX + random.nextInt(16);
            int z = chunkMinZ + random.nextInt(16);
            int y = resolveHeightmapY(level, x, z, config.placementMode());
            if (y < config.minY() || y > config.maxY()) {
                continue;
            }
            cursor.set(x, y, z);
            if (matchesCandidate(level, cursor, config, herbBlock)) {
                return cursor.immutable();
            }
        }
        return null;
    }

    private BlockPos findCaveAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock,
            int columnTries
    ) {
        int clampedMinY = Math.max(level.getMinBuildHeight() + 2, config.minY());
        int clampedMaxY = Math.min(level.getMaxBuildHeight() - 3, config.maxY());
        if (clampedMinY > clampedMaxY) {
            return null;
        }

        // Targeted amethyst/lava pre-scan skips straight to matching sections to save CPU
        if (config.companionFilter() == CompanionFilter.NEAR_AMETHYST
                || config.companionFilter() == CompanionFilter.NEAR_LAVA
                || config.companionFilter() == CompanionFilter.NEAR_LAPIS_OR_OBSIDIAN) {
            BlockPos targeted = findTargetedSectionAnchor(level, random, chunkMinX, chunkMinZ, clampedMinY, clampedMaxY, config, herbBlock);
            if (targeted != null) {
                return targeted;
            }
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int surfaceLimitCap = Math.min(clampedMaxY, 96);
        for (int i = 0; i < columnTries; i++) {
            int x = chunkMinX + random.nextInt(16);
            int z = chunkMinZ + random.nextInt(16);
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            int colTop = Math.min(surfaceLimitCap, surfaceY - 4);
            if (clampedMinY >= colTop) {
                continue;
            }
            int startY = Mth.nextInt(random, clampedMinY, colTop);
            // Walk up/down locally from startY to find solid floor under air cavity
            for (int step = 0; step <= 18; step++) {
                int y = startY + (step % 2 == 0 ? step / 2 : -(step + 1) / 2);
                if (y < clampedMinY || y > colTop) {
                    continue;
                }
                cursor.set(x, y, z);
                if (matchesCandidate(level, cursor, config, herbBlock)) {
                    return cursor.immutable();
                }
            }
        }
        return null;
    }

    private BlockPos findTargetedSectionAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            int minY,
            int maxY,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        Predicate<BlockState> targetPred = sectionTargetPredicate(config.companionFilter());
        if (targetPred == null) {
            return null;
        }
        ChunkAccess chunk = level.getChunk(chunkMinX >> 4, chunkMinZ >> 4);
        LevelChunkSection[] sections = chunk.getSections();
        int minSec = Math.max(0, level.getSectionIndex(minY));
        int maxSec = Math.min(sections.length - 1, level.getSectionIndex(maxY));
        int startSec = Mth.nextInt(random, minSec, maxSec);
        int count = maxSec - minSec + 1;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int offset = 0; offset < count; offset++) {
            int secIdx = minSec + ((startSec - minSec + offset) % count);
            LevelChunkSection section = sections[secIdx];
            if (section == null || section.hasOnlyAir() || !section.maybeHas(targetPred)) {
                continue;
            }
            int secBottomY = level.getMinBuildHeight() + secIdx * 16;
            int localMinY = Math.max(minY, secBottomY);
            int localMaxY = Math.min(maxY, secBottomY + 15);
            if (localMinY > localMaxY) {
                continue;
            }

            // Sample spots within matching 16x16x16 section
            for (int tries = 0; tries < 96; tries++) {
                int x = chunkMinX + random.nextInt(16);
                int y = Mth.nextInt(random, localMinY, localMaxY);
                int z = chunkMinZ + random.nextInt(16);
                cursor.set(x, y, z);
                if (matchesCandidate(level, cursor, config, herbBlock)) {
                    return cursor.immutable();
                }
            }
        }
        return null;
    }

    private BlockPos findNetherAnchor(
            WorldGenLevel level,
            RandomSource random,
            int chunkMinX,
            int chunkMinZ,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock,
            int tries
    ) {
        int minY = Math.max(30, config.minY());
        int maxY = Math.min(115, config.maxY());
        if (minY > maxY) {
            return null;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < tries; i++) {
            int x = chunkMinX + random.nextInt(16);
            int z = chunkMinZ + random.nextInt(16);
            int startY = Mth.nextInt(random, minY, maxY);
            for (int dy = 0; dy <= 16; dy++) {
                int y = startY + (dy % 2 == 0 ? dy / 2 : -(dy + 1) / 2);
                if (y < minY || y > maxY) {
                    continue;
                }
                cursor.set(x, y, z);
                if (level.getBlockState(cursor.below()).is(Blocks.BEDROCK)) {
                    continue;
                }
                if (matchesCandidate(level, cursor, config, herbBlock)) {
                    return cursor.immutable();
                }
            }
        }
        return null;
    }

    private static int resolveHeightmapY(WorldGenLevel level, int x, int z, PlacementMode mode) {
        Heightmap.Types type = mode == PlacementMode.AQUATIC_SURFACE
                ? Heightmap.Types.WORLD_SURFACE_WG
                : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        return level.getHeight(type, x, z);
    }

    private boolean matchesCandidate(
            WorldGenLevel level,
            BlockPos pos,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        if (!canOccupyAndSurvive(level, pos, config, herbBlock)) {
            return false;
        }
        return matchesCompanionFilter(level, pos, config.companionFilter());
    }

    private boolean canOccupyAndSurvive(
            WorldGenLevel level,
            BlockPos pos,
            SpiritHerbClusterConfiguration config,
            SpiritHerbBlock herbBlock
    ) {
        BlockState existing = level.getBlockState(pos);
        if (config.placementMode() == PlacementMode.AQUATIC_SURFACE) {
            if (!existing.isAir()) {
                return false;
            }
            if (!level.getFluidState(pos.below()).is(FluidTags.WATER) || !level.getFluidState(pos.below()).isSource()) {
                return false;
            }
        } else {
            if (!existing.isAir() && !(existing.canBeReplaced() && existing.getFluidState().isEmpty())) {
                return false;
            }
            if (!level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()) {
                return false;
            }
        }

        if (config.tallClearance() && !level.getBlockState(pos.above()).isAir()) {
            return false;
        }

        BlockState checkState = herbBlock.defaultBlockState();
        if (herbBlock instanceof StarfallFlowerBlock) {
            checkState = checkState.setValue(StarfallFlowerBlock.BLOOMING, true);
        }
        return checkState.canSurvive(level, pos);
    }

    private static boolean chunkMatchesSectionFilter(
            WorldGenLevel level,
            BlockPos origin,
            SpiritHerbClusterConfiguration config
    ) {
        Predicate<BlockState> predicate = sectionTargetPredicate(config.companionFilter());
        if (predicate == null) {
            return true;
        }
        ChunkAccess chunk = level.getChunk(origin);
        LevelChunkSection[] sections = chunk.getSections();
        int minSec = Math.max(0, level.getSectionIndex(Math.max(level.getMinBuildHeight(), config.minY())));
        int maxSec = Math.min(sections.length - 1, level.getSectionIndex(Math.min(level.getMaxBuildHeight() - 1, config.maxY())));
        for (int i = minSec; i <= maxSec; i++) {
            LevelChunkSection section = sections[i];
            if (section != null && !section.hasOnlyAir() && section.maybeHas(predicate)) {
                return true;
            }
        }
        return false;
    }

    private static Predicate<BlockState> sectionTargetPredicate(CompanionFilter filter) {
        return switch (filter) {
            case NEAR_AMETHYST -> s -> s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.BUDDING_AMETHYST);
            case NEAR_LAVA -> s -> s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.MAGMA_BLOCK);
            case NEAR_LAPIS_OR_OBSIDIAN -> s -> s.is(Blocks.LAPIS_ORE)
                    || s.is(Blocks.DEEPSLATE_LAPIS_ORE)
                    || s.is(Blocks.OBSIDIAN)
                    || s.is(Blocks.CRYING_OBSIDIAN);
            default -> null;
        };
    }

    private static boolean matchesCompanionFilter(WorldGenLevel level, BlockPos pos, CompanionFilter filter) {
        return switch (filter) {
            case NONE -> true;
            case NEAR_WATER -> hasNearbyBlock(level, pos, 3, -1, 1, s -> s.getFluidState().is(FluidTags.WATER));
            case NEAR_WATER_SHADE -> hasNearbyBlock(level, pos, 3, -1, 1, s -> s.getFluidState().is(FluidTags.WATER))
                    && hasStructuralShade(level, pos);
            case NEAR_SAND -> {
                BlockState floor = level.getBlockState(pos.below());
                yield floor.is(BlockTags.SAND) || floor.is(BlockTags.TERRACOTTA)
                        || hasNearbyBlock(level, pos, 3, -1, 1, s -> s.is(BlockTags.SAND));
            }
            case NEAR_IRON_OR_STONE -> hasNearbyBlock(level, pos, 4, -2, 2, s ->
                    s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE) || s.is(Blocks.RAW_IRON_BLOCK))
                    || level.getBlockState(pos.below()).is(BlockTags.BASE_STONE_OVERWORLD)
                    || hasNearbyBlock(level, pos, 3, -1, 2, s -> s.is(BlockTags.BASE_STONE_OVERWORLD));
            case HIGH_LIGHT_OPEN_SKY -> level.canSeeSky(pos);
            case LOW_LIGHT_SHADE -> hasStructuralShade(level, pos);
            case NEAR_DRIPSTONE_OR_REDSTONE -> hasNearbyBlock(level, pos, 4, -2, 3, s ->
                    s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.POINTED_DRIPSTONE)
                            || s.is(Blocks.REDSTONE_ORE) || s.is(Blocks.DEEPSLATE_REDSTONE_ORE))
                    || (!level.canSeeSky(pos) && pos.getY() <= 40);
            case NEAR_LAVA -> hasNearbyBlock(level, pos, 4, -2, 2, s ->
                    s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.MAGMA_BLOCK));
            case NEAR_ICE -> hasNearbyBlock(level, pos, 4, -1, 2, s ->
                    s.is(BlockTags.ICE) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW));
            case DEEP_ICE_CAVE -> !level.canSeeSky(pos) && pos.getY() <= 58;
            case NEAR_LAPIS_OR_OBSIDIAN -> !level.canSeeSky(pos) && hasNearbyBlock(level, pos, 5, -2, 3, s ->
                    s.is(Blocks.LAPIS_ORE) || s.is(Blocks.DEEPSLATE_LAPIS_ORE)
                            || s.is(Blocks.OBSIDIAN) || s.is(Blocks.CRYING_OBSIDIAN));
            case NEAR_MOSS_OR_GLOW -> hasNearbyBlock(level, pos, 4, -2, 3, s ->
                    s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.CAVE_VINES)
                            || s.is(Blocks.CAVE_VINES_PLANT) || s.is(Blocks.GLOW_LICHEN));
            case NEAR_COPPER_OR_STONE -> hasNearbyBlock(level, pos, 4, -2, 2, s ->
                    s.is(Blocks.COPPER_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE) || s.is(Blocks.RAW_COPPER_BLOCK))
                    || (level.canSeeSky(pos) && pos.getY() >= 120);
            case ON_SOUL -> {
                BlockState floor = level.getBlockState(pos.below());
                yield floor.is(Blocks.SOUL_SOIL) || floor.is(Blocks.SOUL_SAND);
            }
            case NEAR_AMETHYST -> hasNearbyBlock(level, pos, 4, -2, 3, s ->
                    s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.BUDDING_AMETHYST) || s.is(Blocks.AMETHYST_CLUSTER));
            case NEAR_SCULK -> hasNearbyBlock(level, pos, 4, -2, 2, s ->
                    s.is(Blocks.SCULK) || s.is(Blocks.SCULK_VEIN) || s.is(Blocks.SCULK_CATALYST))
                    && !level.getBlockState(pos.below()).is(Blocks.SCULK_SHRIEKER);
            case NEAR_MYCELIUM -> level.getBlockState(pos.below()).is(Blocks.MYCELIUM)
                    || hasNearbyBlock(level, pos, 3, -1, 1, s -> s.is(Blocks.MYCELIUM));
        };
    }

    private static boolean hasStructuralShade(WorldGenLevel level, BlockPos pos) {
        if (!level.canSeeSky(pos)) {
            return true;
        }
        // Under tree canopy/bamboo even if leaves weren't part of MOTION_BLOCKING_NO_LEAVES
        BlockPos.MutableBlockPos up = new BlockPos.MutableBlockPos(pos.getX(), pos.getY(), pos.getZ());
        int maxCheck = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + 12);
        for (int y = pos.getY() + 1; y <= maxCheck; y++) {
            up.setY(y);
            BlockState s = level.getBlockState(up);
            if (!s.isAir()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNearbyBlock(
            WorldGenLevel level,
            BlockPos center,
            int radiusXZ,
            int minDy,
            int maxDy,
            Predicate<BlockState> predicate
    ) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = minDy; dy <= maxDy; dy++) {
            int y = center.getY() + dy;
            if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
                continue;
            }
            for (int dx = -radiusXZ; dx <= radiusXZ; dx++) {
                for (int dz = -radiusXZ; dz <= radiusXZ; dz++) {
                    cursor.set(center.getX() + dx, y, center.getZ() + dz);
                    if (predicate.test(level.getBlockState(cursor))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
