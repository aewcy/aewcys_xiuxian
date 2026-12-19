package com.aewcys.alchemy.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * 3x3x3 Jiuxiao Thunder-Drawing Cauldron (九霄引雷鼎) — exclusive endgame crucible capable of breaking
 * the 97 purity ceiling into Heaven Grade (98..120) via Amethyst+LightningRod Thunder Spires and 18-strike Grand Tribulation.
 */
public class JiuxiaoThunderFurnaceBlock extends AlchemyFurnaceBlock {
    public static final MapCodec<JiuxiaoThunderFurnaceBlock> JIUXIAO_CODEC = simpleCodec(JiuxiaoThunderFurnaceBlock::new);

    public JiuxiaoThunderFurnaceBlock(Properties properties) {
        super(properties, CauldronType.JIUXIAO_THUNDER);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return JIUXIAO_CODEC;
    }
}
