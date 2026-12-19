package com.aewcys.alchemy.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * 3x3x3 Lihuo Crimson-Gold Cauldron (离火赤金炉) — rapid mass-production fire-affinity cauldron.
 */
public class LihuoCrimsonFurnaceBlock extends AlchemyFurnaceBlock {
    public static final MapCodec<LihuoCrimsonFurnaceBlock> LIHUO_CODEC = simpleCodec(LihuoCrimsonFurnaceBlock::new);

    public LihuoCrimsonFurnaceBlock(Properties properties) {
        super(properties, CauldronType.LIHUO_CRIMSON);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return LIHUO_CODEC;
    }
}
