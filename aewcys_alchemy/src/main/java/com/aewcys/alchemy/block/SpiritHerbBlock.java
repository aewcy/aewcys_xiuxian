package com.aewcys.alchemy.block;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.event.HerbIdentificationHandler;
import com.aewcys.alchemy.item.JadeHerbSpadeItem;
import com.aewcys.alchemy.item.PillItem;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Universal spirit herb plant block with 3-step Century accumulation:
 * - Age 0: sprout (bonemealable to Age 1)
 * - Age 1 / 2 / 3: mature 1.0x (initial -> nurturing -> near-century; visually Stage 1)
 * - Age 4: century 1.5x (visually Stage 2; requires environmental companion or pill infusion)
 *
 * <p>Baseline 1->4 duration scales gently by herb tier (~50 min for Tier 1-2, ~1.5h for Tier 3-4,
 * ~2.2h for Tier 5, ~3.2h for Tier 6-7 at 1.0x). Bare soil progresses at 0.5x (never deadlocked),
 * lit cauldrons add +0.5x/+1.0x, shared 3x3 gardens grant ~2.2x-2.8x, and wonder conditions push to 5.0x.
 */
public class SpiritHerbBlock extends BushBlock implements BonemealableBlock {
    public static final TagKey<Block> SPIRIT_HERB_SOIL = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "spirit_herb_soil"));
    public static final TagKey<Block> WILD_HERB_SOIL = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "wild_herb_soil"));

    public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 4);
    public static final int MAX_AGE = 4;

    // 0 -> 1: avg 4 randomTicks (~4.5 min). 1 -> 4 baseline scales by herb tier.
    public static final float STAGE0_TO_1_CHANCE = 0.25f;
    public static final float STAGE1_STEP_CHANCE_T12 = 0.068f;  // ~50 min at 1.0x
    public static final float STAGE1_STEP_CHANCE_T34 = 0.038f;  // ~1.5 h at 1.0x
    public static final float STAGE1_STEP_CHANCE_T5  = 0.026f;  // ~2.2 h at 1.0x
    public static final float STAGE1_STEP_CHANCE_T67 = 0.0178f; // ~3.2 h at 1.0x
    public static final float STAGE1_STEP_CHANCE = STAGE1_STEP_CHANCE_T67;
    public static final float CENTURY_BARE_BASE_MULT = 0.5f;
    public static final float MAX_CENTURY_SPEED_MULT = 5.0f;
    public static final float SPADE_OFFSHOOT_CHANCE = 0.40f;
    public static final float CHARRED_PILL_MOSS_MUTATION_CHANCE = 0.65f;

    public static float stage1StepChanceForTier(int tier) {
        return switch (tier) {
            case 1, 2 -> STAGE1_STEP_CHANCE_T12;
            case 3, 4 -> STAGE1_STEP_CHANCE_T34;
            case 5 -> STAGE1_STEP_CHANCE_T5;
            default -> STAGE1_STEP_CHANCE_T67;
        };
    }

    protected static final VoxelShape SHAPE_STAGE0 = Block.box(4.0, 0.0, 4.0, 12.0, 7.0, 12.0);
    protected static final VoxelShape SHAPE_STAGE1 = Block.box(3.0, 0.0, 3.0, 13.0, 12.0, 13.0);
    protected static final VoxelShape SHAPE_STAGE2 = Block.box(2.0, 0.0, 2.0, 14.0, 14.0, 14.0);

    protected final SpiritHerbSpec spec;

    public SpiritHerbBlock(Properties properties, SpiritHerbSpec spec) {
        super(properties);
        this.spec = spec;
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return simpleCodec(props -> new SpiritHerbBlock(props, this.spec));
    }

    public SpiritHerbSpec getSpec() {
        return spec;
    }

    @Override
    public Item asItem() {
        return BuiltInRegistries.ITEM.get(BuiltInRegistries.BLOCK.getKey(this));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int age = state.getValue(AGE);
        if (age <= 0) {
            return SHAPE_STAGE0;
        }
        if (age >= MAX_AGE) {
            return SHAPE_STAGE2;
        }
        return SHAPE_STAGE1;
    }

    /**
     * Soil check enforced for manual player transplanting and soul-soil catalysis.
     */
    public boolean canCultivateOn(BlockState floor, BlockGetter level, BlockPos floorPos) {
        if (floor.is(SPIRIT_HERB_SOIL)) {
            return true;
        }
        // Nether Moss and Tier 2-3 cold herbs (for charred-pill mutation) may also grow on soul soil/sand
        boolean canUseSoulSoil = spec.allowSoulSoil() || (spec.tier() >= 2 && spec.tier() <= 3 && spec.thermal() <= -1);
        return canUseSoulSoil && (floor.is(Blocks.SOUL_SOIL) || floor.is(Blocks.SOUL_SAND));
    }

    @Override
    protected boolean mayPlaceOn(BlockState floor, BlockGetter level, BlockPos pos) {
        return canCultivateOn(floor, level, pos) || floor.is(WILD_HERB_SOIL);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < MAX_AGE || spec.nightBloom();
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        advanceGrowthTick(state, level, pos, random, 1.0f);
    }

    public boolean advanceGrowthTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        return advanceGrowthTick(state, level, pos, random, 1.0f);
    }

    /**
     * Advances a single growth tick (shared by vanilla randomTick and TimeDial acceleration).
     */
    public boolean advanceGrowthTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, float externalBoost) {
        return advanceGrowthTickWithPrecomputedMult(state, level, pos, random, externalBoost, -1.0f);
    }

    /**
     * Advances a single growth tick using an optional precomputed Century speed multiplier (&gt;= 0)
     * to avoid re-scanning companion blocks inside burst acceleration loops.
     */
    public boolean advanceGrowthTickWithPrecomputedMult(BlockState state, ServerLevel level, BlockPos pos,
                                                        RandomSource random, float externalBoost, float precomputedCenturyMult) {
        int age = state.getValue(AGE);
        if (age == 0) {
            if (random.nextFloat() < Math.min(1.0f, STAGE0_TO_1_CHANCE * externalBoost)) {
                level.setBlock(pos, state.setValue(AGE, 1), Block.UPDATE_CLIENTS);
                return true;
            }
            return false;
        }
        if (age < MAX_AGE) {
            float mult = precomputedCenturyMult >= 0.0f ? precomputedCenturyMult : computeCenturySpeedMultiplier(level, pos);
            float stepChance = stage1StepChanceForTier(spec.tier());
            if (mult > 0.0f && random.nextFloat() < Math.min(1.0f, stepChance * mult * externalBoost)) {
                int nextAge = age + 1;
                level.setBlock(pos, state.setValue(AGE, nextAge), Block.UPDATE_CLIENTS);
                if (nextAge >= MAX_AGE) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            10, 0.25, 0.25, 0.25, 0.02);
                }
                return true;
            }
        }
        return false;
    }

    public boolean canAdvanceToCentury(LevelReader level, BlockPos pos) {
        return computeCenturySpeedMultiplier(level, pos) > 0.0f;
    }

    /**
     * Computes environmental Century growth speed multiplier:
     * 0.5f baseline on bare soil (never stalls), +0.5f/+1.0f from nearby lit cauldrons,
     * ~2.2f-2.8f inside a shared 3x3 garden array, and up to 5.0f with wonder bonuses.
     */
    public float computeCenturySpeedMultiplier(LevelReader level, BlockPos pos) {
        float gardenAndWonder = switch (spec.centuryCondition()) {
            case COLD_JADE_ARRAY -> {
                int blueIce = countNearby(level, pos, 3, (s, p) -> s.is(Blocks.BLUE_ICE));
                int packedIce = countNearby(level, pos, 3, (s, p) -> s.is(Blocks.PACKED_ICE));
                boolean plainIce = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.ICE) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.FROSTED_ICE));
                float g = CENTURY_BARE_BASE_MULT;
                if (blueIce >= 3) {
                    g = 2.8f;
                } else if (blueIce >= 1) {
                    g = 2.5f;
                } else if (packedIce >= 2) {
                    g = 2.2f;
                } else if (packedIce >= 1) {
                    g = 1.8f;
                } else if (plainIce) {
                    g = 1.4f;
                }
                boolean hasAnyIce = blueIce > 0 || packedIce > 0 || plainIce;
                float wonder = 0.0f;
                if (hasAnyIce && level.getMaxLocalRawBrightness(pos) <= 7) {
                    wonder += 0.6f;
                }
                boolean coldBiome = level.getBiome(pos).value().getBaseTemperature() <= 0.15f;
                boolean nightOrEnd = level instanceof Level l && (l.dimension() == Level.END || l.dimensionType().hasFixedTime() || l.isNight());
                if (hasAnyIce && (coldBiome || nightOrEnd)) {
                    wonder += 0.5f;
                }
                if (hasNearby(level, pos, 4, (s, p) -> s.is(AewcysAlchemyRegistries.XUANBING_JADE_FURNACE.get()))) {
                    wonder += 0.4f;
                }
                yield g + wonder;
            }
            case SPRING_MIST_ARRAY -> {
                int water = countNearby(level, pos, 3, (s, p) -> s.getFluidState().is(FluidTags.WATER) || s.is(Blocks.WATER));
                boolean lush = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.PRISMARINE) || s.is(Blocks.SEA_LANTERN) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET)
                                || s.is(BlockTags.LEAVES) || s.is(Blocks.CAVE_VINES) || s.is(Blocks.CAVE_VINES_PLANT) || s.is(Blocks.GLOW_LICHEN));
                float g = CENTURY_BARE_BASE_MULT;
                if (water > 0 && lush) {
                    g = 2.5f;
                } else if (water > 0) {
                    g = 1.6f;
                } else if (lush) {
                    g = 1.4f;
                }
                float wonder = 0.0f;
                if (hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.CONDUIT))) {
                    wonder += 1.2f;
                }
                if (water > 0 && (level.getMaxLocalRawBrightness(pos) <= 9 || hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.SEA_LANTERN)))) {
                    wonder += 0.5f;
                }
                yield g + wonder;
            }
            case FLAME_SUN_ARRAY -> {
                boolean heatCore = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE) || s.is(Blocks.MAGMA_BLOCK)
                                || s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.FIRE));
                boolean support = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.SAND) || s.is(Blocks.RED_SAND) || s.is(Blocks.NETHERRACK) || s.is(Blocks.NETHER_BRICKS)
                                || s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.GLOWSTONE) || s.is(Blocks.SHROOMLIGHT)
                                || s.is(BlockTags.FLOWERS) || s.is(Blocks.BEEHIVE) || s.is(Blocks.BEE_NEST));
                float g = CENTURY_BARE_BASE_MULT;
                if (heatCore && support) {
                    g = 2.5f;
                } else if (heatCore || support) {
                    g = 1.8f;
                }
                float wonder = 0.0f;
                boolean skyDay = level.canSeeSky(pos) && (!(level instanceof Level l) || l.isDay());
                boolean sunnyFlowers = hasNearby(level, pos, 3, (s, p) ->
                        s.is(BlockTags.FLOWERS) || s.is(Blocks.BEEHIVE) || s.is(Blocks.BEE_NEST) || s.is(Blocks.GLOWSTONE) || s.is(Blocks.GOLD_BLOCK));
                if (skyDay && sunnyFlowers) {
                    wonder += 0.8f;
                }
                int lavaCount = countNearby(level, pos, 3, (s, p) -> s.getFluidState().is(FluidTags.LAVA));
                if (lavaCount >= 3) {
                    wonder += 1.0f;
                } else if (lavaCount >= 1) {
                    wonder += 0.6f;
                }
                if (hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.ANCIENT_DEBRIS) || s.is(Blocks.NETHERITE_BLOCK))) {
                    wonder += 1.0f;
                }
                yield g + wonder;
            }
            case EARTH_MYCELIUM_ARRAY -> {
                boolean flora = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.PODZOL) || s.is(Blocks.ROOTED_DIRT)
                                || s.is(Blocks.MYCELIUM) || s.is(Blocks.BAMBOO) || s.is(BlockTags.LEAVES));
                boolean mineral = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.IRON_BLOCK) || s.is(Blocks.RAW_IRON_BLOCK) || s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE)
                                || s.is(Blocks.REDSTONE_BLOCK) || s.is(Blocks.REDSTONE_ORE) || s.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                                || s.is(Blocks.LAPIS_BLOCK) || s.is(Blocks.LAPIS_ORE) || s.is(Blocks.DEEPSLATE_LAPIS_ORE)
                                || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.OBSIDIAN) || s.is(Blocks.ANVIL));
                float g = CENTURY_BARE_BASE_MULT;
                if (flora && mineral) {
                    g = 2.5f;
                } else if (flora || mineral) {
                    g = 1.8f;
                }
                float wonder = 0.0f;
                if (level.getMaxLocalRawBrightness(pos) <= 4) {
                    wonder += 0.7f;
                }
                if (hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.MYCELIUM)) && mineral) {
                    wonder += 0.5f;
                }
                yield g + wonder;
            }
            case NETHER_SCULK_ARRAY -> {
                BlockState below = level.getBlockState(pos.below());
                boolean onSoul = below.is(Blocks.SOUL_SOIL) || below.is(Blocks.SOUL_SAND);
                boolean darkBase = onSoul || hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.SOUL_SOIL) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.CRYING_OBSIDIAN)
                                || s.is(Blocks.OBSIDIAN) || s.is(Blocks.SCULK) || s.is(Blocks.PURPUR_BLOCK));
                boolean spiritLight = hasNearby(level, pos, 3, (s, p) ->
                        s.is(Blocks.SOUL_FIRE) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.SOUL_CAMPFIRE)
                                || s.is(Blocks.CRYING_OBSIDIAN) || s.is(Blocks.AMETHYST_BLOCK));
                float g = CENTURY_BARE_BASE_MULT;
                if (darkBase && spiritLight) {
                    g = 2.6f;
                } else if (darkBase || spiritLight) {
                    g = 1.8f;
                }
                float wonder = 0.0f;
                if (hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.SCULK_CATALYST) || s.is(Blocks.SCULK_SHRIEKER))) {
                    wonder += 0.9f;
                }
                if (hasNearby(level, pos, 3, (s, p) -> s.is(Blocks.DRAGON_HEAD) || s.is(Blocks.DRAGON_WALL_HEAD) || s.is(Blocks.DRAGON_EGG))) {
                    wonder += 1.2f;
                }
                yield g + wonder;
            }
            case AMETHYST_THUNDER_ARRAY -> {
                int rods = countNearby(level, pos, 4, (s, p) -> s.is(Blocks.LIGHTNING_ROD));
                int catalystBlocks = countNearby(level, pos, 4, (s, p) ->
                        s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.BUDDING_AMETHYST) || s.is(Blocks.AMETHYST_CLUSTER)
                                || s.is(Blocks.COPPER_BLOCK) || s.is(Blocks.WAXED_COPPER_BLOCK) || s.is(Blocks.CUT_COPPER));
                float g = CENTURY_BARE_BASE_MULT;
                if (rods >= 3 && catalystBlocks >= 3) {
                    g = 2.9f;
                } else if (rods >= 1 && catalystBlocks >= 1) {
                    g = 2.6f;
                } else if (rods >= 1 || catalystBlocks >= 1) {
                    g = 1.8f;
                }
                float wonder = 0.0f;
                if (level instanceof Level l && l.isThundering()) {
                    wonder += 1.0f;
                }
                if (hasNearby(level, pos, 4, (s, p) -> s.is(Blocks.BUDDING_AMETHYST))) {
                    wonder += 0.7f;
                }
                if (level.canSeeSky(pos)) {
                    if (pos.getY() >= 150) {
                        wonder += 0.9f;
                    } else if (pos.getY() >= 120) {
                        wonder += 0.5f;
                    }
                }
                yield g + wonder;
            }
            case STAR_BODHI_ARRAY -> {
                int shelves = countNearby(level, pos, 4, (s, p) ->
                        s.is(Blocks.BOOKSHELF) || s.is(Blocks.CHISELED_BOOKSHELF) || s.is(Blocks.PURPUR_BLOCK)
                                || s.is(Blocks.END_STONE) || s.is(Blocks.OBSIDIAN));
                boolean catalyst = hasNearby(level, pos, 4, (s, p) ->
                        s.is(Blocks.ENCHANTING_TABLE) || s.is(Blocks.END_ROD) || s.is(Blocks.BEACON));
                float g = CENTURY_BARE_BASE_MULT;
                if (catalyst && shelves >= 2) {
                    g = 2.5f;
                } else if (catalyst || shelves >= 1) {
                    g = 1.7f;
                }
                float wonder = 0.0f;
                if (level instanceof Level l) {
                    if (l.dimension() == Level.END || l.dimensionType().hasFixedTime()) {
                        wonder += 1.2f;
                    } else if (l.isNight()) {
                        wonder += (level.canSeeSky(pos) && pos.getY() >= 150) ? 1.0f : 0.6f;
                    }
                }
                if (hasNearby(level, pos, 4, (s, p) -> s.is(Blocks.BEACON))) {
                    wonder += 0.9f;
                }
                if (hasNearby(level, pos, 4, (s, p) -> s.is(Blocks.DRAGON_HEAD) || s.is(Blocks.DRAGON_WALL_HEAD) || s.is(Blocks.DRAGON_EGG))) {
                    wonder += 0.6f;
                }
                yield g + wonder;
            }
        };

        float furnaceBonus = scanNearbyFurnaceAura(level, pos, 4);
        return Math.min(MAX_CENTURY_SPEED_MULT, gardenAndWonder + furnaceBonus);
    }

    /**
     * Scans radius for any lit Alchemy Cauldron master/part and returns 0.5f (single flame) or 1.0f (dual flame).
     */
    protected static float scanNearbyFurnaceAura(LevelReader level, BlockPos center, int radius) {
        float best = 0.0f;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                        continue;
                    }
                    BlockState bs = level.getBlockState(cursor);
                    if (bs.getBlock() instanceof AlchemyFurnaceBlock fb) {
                        BlockPos masterPos = fb.getMasterPos(bs, cursor);
                        if (level.hasChunk(masterPos.getX() >> 4, masterPos.getZ() >> 4)
                                && level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity be
                                && be.isAnyFlameLit()) {
                            if (be.isOrdinaryLit() && be.isSoulLit()) {
                                return 1.0f;
                            }
                            best = Math.max(best, 0.5f);
                        }
                    }
                }
            }
        }
        return best;
    }

    @FunctionalInterface
    protected interface BlockMatcher {
        boolean test(BlockState state, BlockPos pos);
    }

    protected static boolean hasNearby(LevelReader level, BlockPos center, int radius, BlockMatcher matcher) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                        continue;
                    }
                    if (matcher.test(level.getBlockState(cursor), cursor)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    protected static int countNearby(LevelReader level, BlockPos center, int radius, BlockMatcher matcher) {
        int count = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                        continue;
                    }
                    if (matcher.test(level.getBlockState(cursor), cursor)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Resolves the maturity tier produced when harvesting this block cleanly with proper tools.
     */
    public HerbMaturityData.Tier resolveHarvestTier(BlockState state) {
        int age = state.getValue(AGE);
        if (age <= 0) {
            return HerbMaturityData.Tier.DAMAGED;
        }
        if (age >= MAX_AGE) {
            return HerbMaturityData.Tier.CENTURY;
        }
        return HerbMaturityData.Tier.MATURE;
    }

    // Bonemeal can only accelerate Age 0 -> Age 1 (never accelerates Century accumulation!)
    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return state.getValue(AGE) == 0;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return state.getValue(AGE) == 0;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        if (state.getValue(AGE) == 0) {
            level.setBlock(pos, state.setValue(AGE, 1), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Zero-GUI empty-hand inspection: reports sprout, Century readiness, current nurturing step, and speed multiplier.
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            int age = state.getValue(AGE);
            Component name = this.getName();
            if (!HerbIdentificationHandler.isKnownBy(player, new ItemStack(this.asItem()))) {
                String stageKey = age <= 0
                        ? "message.aewcys_alchemy.herb_stage_sprout"
                        : (age >= MAX_AGE && resolveHarvestTier(state) == HerbMaturityData.Tier.CENTURY
                        ? "message.aewcys_alchemy.herb_stage_century"
                        : "message.aewcys_alchemy.herb_stage_mature");
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_inspect_unidentified",
                        name, Component.translatable(stageKey)), true);
                return InteractionResult.sidedSuccess(false);
            }
            if (age <= 0) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_inspect_sprout", name), true);
            } else if (age >= MAX_AGE) {
                if (resolveHarvestTier(state) != HerbMaturityData.Tier.CENTURY) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.starfall_closed_day"), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_inspect_century", name), true);
                }
            } else {
                float mult = computeCenturySpeedMultiplier(level, pos);
                if (mult <= 0.0f) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_inspect_unmet",
                            name, Component.translatable(spec.centuryConditionKey())), true);
                } else {
                    String stageKey = switch (age) {
                        case 1 -> "message.aewcys_alchemy.herb_stage_mature";
                        case 2 -> "message.aewcys_alchemy.herb_stage_nurturing";
                        default -> "message.aewcys_alchemy.herb_stage_near_century";
                    };
                    String multStr = String.format(Locale.ROOT, "%.1f", mult);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_inspect_growing",
                            name, Component.translatable(stageKey), multStr), true);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        // 1) Jade Herb Spade right-click: harvest cleanly and keep root (resets to Age 0)
        if (stack.getItem() instanceof JadeHerbSpadeItem) {
            int age = state.getValue(AGE);
            if (age <= 0) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_not_mature"), true);
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                HerbMaturityData.Tier tier = resolveHarvestTier(state);
                if (age >= MAX_AGE && tier != HerbMaturityData.Tier.CENTURY) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.starfall_closed_day"), true);
                }
                ItemStack harvested = HerbMaturityData.createStack(this.asItem(), tier, 1);
                if (!player.addItem(harvested)) {
                    Block.popResource(level, pos, harvested);
                }
                if (tier == HerbMaturityData.Tier.CENTURY && level.random.nextFloat() < 0.25f) {
                    ItemStack offshoot = HerbMaturityData.createStack(this.asItem(), HerbMaturityData.Tier.DAMAGED, 1);
                    if (!player.addItem(offshoot)) {
                        Block.popResource(level, pos, offshoot);
                    }
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_century_offshoot", this.getName()), true);
                }
                level.setBlock(pos, state.setValue(AGE, 0), Block.UPDATE_ALL);
                if (!player.getAbilities().instabuild) {
                    stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                }
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.9f, 1.25f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(tier == HerbMaturityData.Tier.CENTURY ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
                            8, 0.25, 0.2, 0.25, 0.03);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 2) Charred Pill fertilization: Tier 2-3 cold herbs on Soul Soil/Sand mutate into Nether Moss
        // TODO(balance): Tune mutation probability and add dedicated visual cue later.
        if (stack.is(AewcysAlchemyRegistries.CHARRED_PILL.get())
                && spec.tier() >= 2 && spec.tier() <= 3 && spec.thermal() <= -1) {
            BlockState floor = level.getBlockState(pos.below());
            if (!floor.is(Blocks.SOUL_SOIL) && !floor.is(Blocks.SOUL_SAND)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.nether_moss_need_soul_soil"), true);
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                ServerLevel sl = (ServerLevel) level;
                if (sl.random.nextFloat() < CHARRED_PILL_MOSS_MUTATION_CHANCE) {
                    sl.setBlock(pos, AewcysAlchemyRegistries.NETHER_MOSS_BLOCK.get().defaultBlockState().setValue(AGE, 0), Block.UPDATE_ALL);
                    sl.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                            12, 0.25, 0.2, 0.25, 0.03);
                    sl.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.9f, 1.1f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.nether_moss_mutated"), true);
                } else {
                    sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                            8, 0.25, 0.2, 0.25, 0.02);
                    sl.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.7f, 0.7f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.nether_moss_mutate_fail"), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // 3) Pill Spirit Infusion ("以丹灌灵"): tier-gated non-charred finished pill advances a mature herb toward Century
        if (stack.getItem() instanceof PillItem pillItem && !stack.is(AewcysAlchemyRegistries.CHARRED_PILL.get())) {
            int age = state.getValue(AGE);
            if (age <= 0 || age >= MAX_AGE) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            PillQualityData quality = stack.getOrDefault(AewcysAlchemyRegistries.PILL_QUALITY.get(), PillQualityData.DEFAULT);
            int minRequiredRank = Math.max(1, spec.tier() - 1);
            if (quality.flawed() || pillItem.getPillRankLevel() < minRequiredRank) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_infuse_tier_too_low",
                            this.getName(), Component.translatable(PillQualityData.PillTier.fromLevel(minRequiredRank).translationKey())), true);
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                boolean lowerTierAttempt = pillItem.getPillRankLevel() < spec.tier();
                boolean succeeded = !lowerTierAttempt || quality.purity() >= 83 || level.random.nextFloat() < 0.50f;
                if (!succeeded) {
                    if (level instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
                                8, 0.25, 0.2, 0.25, 0.02);
                    }
                    level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.7f, 0.75f);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_infuse_weak_fail", this.getName()), true);
                    return ItemInteractionResult.SUCCESS;
                }
                int step = (pillItem.getPillRankLevel() >= spec.tier() && quality.qualityTier().isDaoTier()) ? 2 : 1;
                int nextAge = Math.min(MAX_AGE, age + step);
                level.setBlock(pos, state.setValue(AGE, nextAge), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, nextAge >= MAX_AGE ? 1.45f : 1.15f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(nextAge >= MAX_AGE ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
                            nextAge >= MAX_AGE ? 14 : 8, 0.25, 0.25, 0.25, 0.03);
                }
                String msgKey = nextAge >= MAX_AGE
                        ? "message.aewcys_alchemy.pill_infuse_century"
                        : "message.aewcys_alchemy.pill_infuse_step";
                player.displayClientMessage(Component.translatable(msgKey, this.getName()), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        int age = state.getValue(AGE);
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        Entity entity = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        boolean hasSpade = tool != null && tool.getItem() instanceof JadeHerbSpadeItem;

        if (age <= 0) {
            drops.add(HerbMaturityData.createStack(this.asItem(), HerbMaturityData.Tier.DAMAGED, 1));
            return drops;
        }

        if (spec.tier() >= 3 && !hasSpade) {
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herb_damaged_no_spade"), true);
            }
            drops.add(HerbMaturityData.createStack(this.asItem(), HerbMaturityData.Tier.DAMAGED, 1));
            return drops;
        }

        HerbMaturityData.Tier harvestTier = resolveHarvestTier(state);
        drops.add(HerbMaturityData.createStack(this.asItem(), harvestTier, 1));

        float offshootChance = harvestTier == HerbMaturityData.Tier.CENTURY ? 1.0f : SPADE_OFFSHOOT_CHANCE;
        if (hasSpade && params.getLevel().random.nextFloat() < offshootChance) {
            drops.add(HerbMaturityData.createStack(this.asItem(), HerbMaturityData.Tier.DAMAGED, 1));
        }
        return drops;
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide() && tool.getItem() instanceof JadeHerbSpadeItem && !player.getAbilities().instabuild) {
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int age = state.getValue(AGE);
        if (age <= 0) {
            return;
        }
        boolean century = age >= MAX_AGE;
        if (!century) {
            int divisor = age == 1 ? 14 : (age == 2 ? 9 : 5);
            if (random.nextInt(divisor) != 0) {
                return;
            }
            // Emit subtle gathering particles once herb receives cauldron aura or array boost (>= 1.0x)
            if (computeCenturySpeedMultiplier(level, pos) < 1.0f) {
                return;
            }
        } else if (random.nextInt(2) != 0) {
            return;
        }

        double x = pos.getX() + 0.25 + random.nextDouble() * 0.5;
        double y = pos.getY() + 0.25 + random.nextDouble() * 0.45;
        double z = pos.getZ() + 0.25 + random.nextDouble() * 0.5;
        ParticleOptions particle = resolveAmbientParticle(century);
        double vy = century ? 0.025 : 0.012;
        level.addParticle(particle, x, y, z, 0.0, vy, 0.0);
    }

    protected ParticleOptions resolveAmbientParticle(boolean century) {
        return switch (spec.particleStyle()) {
            case DEW -> century ? ParticleTypes.END_ROD : ParticleTypes.SPLASH;
            case EMBER -> century ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME;
            case FROST, ICE_LOTUS -> ParticleTypes.SNOWFLAKE;
            case FLAME -> ParticleTypes.FLAME;
            case SUN_GOLD, SPIRIT_GOLD -> ParticleTypes.END_ROD;
            case GHOST_SPORE -> century ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.WARPED_SPORE;
            case THUNDER -> ParticleTypes.ELECTRIC_SPARK;
            case STARLIGHT -> century ? ParticleTypes.END_ROD : ParticleTypes.GLOW;
        };
    }
}
