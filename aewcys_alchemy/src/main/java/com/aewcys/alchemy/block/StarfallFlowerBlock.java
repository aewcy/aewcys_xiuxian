package com.aewcys.alchemy.block;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Starfall Flower: sunflower-style camera-facing spirit flower that blooms permanently
 * in the End and at night in the Overworld, closing into an indigo bud during daytime.
 */
public class StarfallFlowerBlock extends BillboardFlowerBlock {
    public static final BooleanProperty BLOOMING = BooleanProperty.create("blooming");
    private static final ResourceLocation BUD_HEAD_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AewcysAlchemyMod.MODID, "textures/entity/flower/starfall_flower_bud_head.png");

    public StarfallFlowerBlock(Properties properties, SpiritHerbSpec spec) {
        super(properties, spec, "starfall_flower",
                0.34f, 0.58f, 0.66f, 0.42f, 0.76f, 0.88f, 20.0f);
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0).setValue(BLOOMING, true));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return simpleCodec(props -> new StarfallFlowerBlock(props, this.spec));
    }

    @Override
    public ResourceLocation getHeadTexture(BlockState state, boolean century) {
        if (!state.getValue(BLOOMING)) {
            return BUD_HEAD_TEXTURE;
        }
        return super.getHeadTexture(state, century);
    }

    @Override
    public float getHeadScale(BlockState state, int age) {
        float base = super.getHeadScale(state, age);
        return state.getValue(BLOOMING) ? base : base * 0.68f;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BLOOMING);
    }

    public static boolean shouldBloom(Level level) {
        return level.dimension() == Level.END || level.dimensionType().hasFixedTime() || level.isNight();
    }

    public boolean refreshBloomState(BlockState state, ServerLevel level, BlockPos pos) {
        boolean bloom = shouldBloom(level);
        if (state.getValue(BLOOMING) != bloom) {
            level.setBlock(pos, state.setValue(BLOOMING, bloom), Block.UPDATE_CLIENTS);
            return true;
        }
        return false;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            refreshBloomState(state, sl, pos);
        }
    }

    @Override
    public boolean advanceGrowthTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, float externalBoost) {
        boolean bloom = shouldBloom(level);
        if (state.getValue(BLOOMING) != bloom) {
            state = state.setValue(BLOOMING, bloom);
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
        return super.advanceGrowthTick(state, level, pos, random, externalBoost);
    }

    @Override
    public HerbMaturityData.Tier resolveHarvestTier(BlockState state) {
        int age = state.getValue(AGE);
        if (age <= 0) {
            return HerbMaturityData.Tier.DAMAGED;
        }
        if (age >= MAX_AGE && state.getValue(BLOOMING)) {
            return HerbMaturityData.Tier.CENTURY;
        }
        return HerbMaturityData.Tier.MATURE;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(BLOOMING)) {
            return;
        }
        super.animateTick(state, level, pos, random);
    }
}
