package com.aewcys.alchemy.block;

import com.aewcys.alchemy.block.entity.behavior.CauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.JiuxiaoCauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.XuanbingCauldronBehavior;

/**
 * Defines functional profile differences across all 4 cauldron tiers sharing the 3x3x3 multiblock engine:
 * - BAGUA: balanced workhorse, ceiling 97 (Immortal / Medium Tribulation)
 * - LIHUO_CRIMSON: rapid mass-production + Palm Fan rhythm, ceiling 94 (Spirit / Minor Tribulation)
 * - XUANBING_JADE: safest stabilization & cold specialization, [50..95] (Yellow floor -> Immortal + 1.80x cold)
 * - JIUXIAO_THUNDER: Amethyst+Rod Thunder Spire array, max batch 3, exclusive [98..120] Heaven & 18-strike Grand Tribulation
 */
public enum CauldronType {
    BAGUA(
            100, 97, 64,
            50, 1.0f, 0.25f,
            0, 18, 0, 0,
            false, false, false, false
    ),

    LIHUO_CRIMSON(
            120, 94, 64,
            25, 0.55f, 0.45f,
            6, 32, 4, 4,
            true, true, true, false
    ),

    XUANBING_JADE(
            160, 95, 64,
            90, 1.65f, 0.15f,
            0, 9, 0, 0,
            false, false, false, false
    ),

    JIUXIAO_THUNDER(
            100, 120, 3,
            55, 1.15f, 0.0f,
            0, 22, 0, 0,
            false, false, false, true
    );

    private final int maxIntegrity;
    private final int maxPurity;
    private final int maxBatch;
    private final int meltDurationTicks;
    private final float brewTimeMultiplier;
    private final float maxBatchDiscount;
    private final int inherentThermalOffset;
    private final int overheatWear;
    private final int batchBonusDivisor;
    private final int yangPurityBonus;
    private final boolean requiresStrongIgnition;
    private final boolean charsColdOrDelicate;
    private final boolean supportsPressureAndFan;
    private final boolean canTriggerGrandTribulation;

    CauldronType(int maxIntegrity,
                 int maxPurity,
                 int maxBatch,
                 int meltDurationTicks,
                 float brewTimeMultiplier,
                 float maxBatchDiscount,
                 int inherentThermalOffset,
                 int overheatWear,
                 int batchBonusDivisor,
                 int yangPurityBonus,
                 boolean requiresStrongIgnition,
                 boolean charsColdOrDelicate,
                 boolean supportsPressureAndFan,
                 boolean canTriggerGrandTribulation) {
        this.maxIntegrity = maxIntegrity;
        this.maxPurity = maxPurity;
        this.maxBatch = maxBatch;
        this.meltDurationTicks = meltDurationTicks;
        this.brewTimeMultiplier = brewTimeMultiplier;
        this.maxBatchDiscount = maxBatchDiscount;
        this.inherentThermalOffset = inherentThermalOffset;
        this.overheatWear = overheatWear;
        this.batchBonusDivisor = batchBonusDivisor;
        this.yangPurityBonus = yangPurityBonus;
        this.requiresStrongIgnition = requiresStrongIgnition;
        this.charsColdOrDelicate = charsColdOrDelicate;
        this.supportsPressureAndFan = supportsPressureAndFan;
        this.canTriggerGrandTribulation = canTriggerGrandTribulation;
    }

    public int maxIntegrity() {
        return maxIntegrity;
    }

    public int maxPurity() {
        return maxPurity;
    }

    public int maxBatch() {
        return maxBatch;
    }

    public int meltDurationTicks() {
        return meltDurationTicks;
    }

    public float brewTimeMultiplier() {
        return brewTimeMultiplier;
    }

    public float maxBatchDiscount() {
        return maxBatchDiscount;
    }

    public int inherentThermalOffset() {
        return inherentThermalOffset;
    }

    public int overheatWear() {
        return overheatWear;
    }

    public int batchBonusDivisor() {
        return batchBonusDivisor;
    }

    public int yangPurityBonus() {
        return yangPurityBonus;
    }

    public boolean requiresStrongIgnition() {
        return requiresStrongIgnition;
    }

    public boolean charsColdOrDelicate() {
        return charsColdOrDelicate;
    }

    public boolean supportsPressureAndFan() {
        return supportsPressureAndFan;
    }

    public boolean canTriggerGrandTribulation() {
        return canTriggerGrandTribulation;
    }

    public boolean isLihuo() {
        return this == LIHUO_CRIMSON;
    }

    public boolean isXuanbing() {
        return this == XUANBING_JADE;
    }

    public boolean isJiuxiao() {
        return this == JIUXIAO_THUNDER;
    }

    public CauldronBehavior createBehavior() {
        return switch (this) {
            case XUANBING_JADE -> new XuanbingCauldronBehavior();
            case JIUXIAO_THUNDER -> new JiuxiaoCauldronBehavior();
            default -> CauldronBehavior.NOOP;
        };
    }
}
