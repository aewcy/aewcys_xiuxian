package com.aewcys.alchemy.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * 3x3x3 Xuanbing Cold-Jade Cauldron (玄冰寒玉鼎) — frost-stabilized, ultra-safe cauldron
 * specializing in guaranteed purity floors (45..95) and cold-pill efficacy amplification (1.10x..1.80x).
 */
public class XuanbingJadeFurnaceBlock extends AlchemyFurnaceBlock {
    public static final MapCodec<XuanbingJadeFurnaceBlock> XUANBING_CODEC = simpleCodec(XuanbingJadeFurnaceBlock::new);

    public XuanbingJadeFurnaceBlock(Properties properties) {
        super(properties, CauldronType.XUANBING_JADE);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return XUANBING_CODEC;
    }
}
