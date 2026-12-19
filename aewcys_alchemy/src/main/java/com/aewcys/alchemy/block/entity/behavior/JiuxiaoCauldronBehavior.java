package com.aewcys.alchemy.block.entity.behavior;

import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Strategy encapsulating all Jiuxiao Thunder-Drawing Cauldron (九霄引雷鼎) mechanics:
 * - Throttled (20-tick) scan of surrounding Amethyst+LightningRod Thunder Spires vs plain Lightning Rods
 * - Option A 1-for-1 anti-cheese rule: each plain Lightning Rod cancels 1 Thunder Spire
 * - Black-Core Lightning quenching (+6 / +12 / +20 / +28 purity) ONLY for Tier 3-5 or rawPurity >= 85 pills
 * - Low-tier non-tribulation pills receive ZERO resonance bonus
 * - Exclusive access to breaking the 97 ceiling into [98..120] Heaven Grade & 18-strike Grand Tribulation
 * - Caps vanilla plain Lightning Rod shield at 25% so players must genuinely survive & repair through 18 strikes
 */
public final class JiuxiaoCauldronBehavior implements CauldronBehavior {
    public static final int SCAN_INTERVAL_TICKS = 20;
    public static final int MAX_SPIRES = 4;
    public static final int THUNDER_RESONANCE_PURITY_THRESHOLD = 85;
    private static final int[] SPIRE_PURITY_BONUS = {0, 6, 12, 18, 24};

    private int spireCount = 0;       // Lightning Rods directly atop Amethyst Blocks (0..4)
    private int normalRodCount = 0;   // Plain Lightning Rods (0..4)
    private int effectiveSpires = 0;  // max(0, spireCount - normalRodCount)
    private final List<BlockPos> spireOffsets = new ArrayList<>(); // Relative offsets from masterPos for client lightning chains
    private long lastScanGameTime = Long.MIN_VALUE;

    public int getSpireCount() {
        return spireCount;
    }

    public int getNormalRodCount() {
        return normalRodCount;
    }

    public int getEffectiveSpires() {
        return effectiveSpires;
    }

    public int getProjectedThunderBonus() {
        return SPIRE_PURITY_BONUS[Mth.clamp(effectiveSpires, 0, MAX_SPIRES)];
    }

    public List<BlockPos> getSpireOffsets() {
        return spireOffsets;
    }

    @Override
    public boolean serverTick(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        long now = level.getGameTime();
        if (lastScanGameTime != Long.MIN_VALUE && (now - lastScanGameTime) < SCAN_INTERVAL_TICKS) {
            return false;
        }
        return scanThunderArray(level, pos);
    }

    @Override
    public void refreshImmediate(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        scanThunderArray(level, pos);
    }

    private boolean scanThunderArray(ServerLevel level, BlockPos masterPos) {
        lastScanGameTime = level.getGameTime();

        int foundSpires = 0;
        int foundNormalRods = 0;
        List<BlockPos> newOffsets = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();

        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -2; dy <= 5; dy++) {
                    if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= -1 && dy <= 1) {
                        continue;
                    }
                    cursor.set(masterPos.getX() + dx, masterPos.getY() + dy, masterPos.getZ() + dz);
                    if (!level.getBlockState(cursor).is(Blocks.LIGHTNING_ROD)) {
                        continue;
                    }
                    below.set(cursor.getX(), cursor.getY() - 1, cursor.getZ());
                    if (level.getBlockState(below).is(Blocks.AMETHYST_BLOCK)) {
                        foundSpires++;
                        if (newOffsets.size() < MAX_SPIRES) {
                            newOffsets.add(new BlockPos(dx, dy, dz));
                        }
                    } else {
                        foundNormalRods++;
                    }
                }
            }
        }

        int cappedSpires = Math.min(MAX_SPIRES, foundSpires);
        int cappedRods = Math.min(MAX_SPIRES, foundNormalRods);
        int eff = Math.max(0, cappedSpires - cappedRods);

        boolean changed = (cappedSpires != spireCount)
                || (cappedRods != normalRodCount)
                || (eff != effectiveSpires)
                || !newOffsets.equals(spireOffsets);

        spireCount = cappedSpires;
        normalRodCount = cappedRods;
        effectiveSpires = eff;
        spireOffsets.clear();
        spireOffsets.addAll(newOffsets);
        return changed;
    }

    @Override
    public int bonusThunderQuenchPurity(int recipeTier, int rawPurityBeforeThunder) {
        if (effectiveSpires <= 0) {
            return 0;
        }
        // Low-tier non-tribulation pills (< Tier 3 AND rawPurity < 85) get ZERO thunder resonance
        if (recipeTier < 3 && rawPurityBeforeThunder < THUNDER_RESONANCE_PURITY_THRESHOLD) {
            return 0;
        }
        return SPIRE_PURITY_BONUS[Mth.clamp(effectiveSpires, 0, MAX_SPIRES)];
    }

    @Override
    public PillQualityData finalizePillQuality(int computedPurity,
                                                boolean ruinedByImpurity,
                                                List<ItemStack> mainStacks,
                                                List<ItemStack> allSlots,
                                                AlchemyFurnaceBlockEntity be) {
        int clamped = Mth.clamp(computedPurity, 5, PillQualityData.MAX_PURITY);
        boolean flawed = ruinedByImpurity || clamped <= 25;
        boolean grand = !flawed && clamped >= PillQualityData.GRAND_TRIBULATION_PURITY;
        return new PillQualityData(clamped, flawed, grand, 1.0f);
    }

    @Override
    public float maxVanillaRodShield() {
        // Option A: vanilla plain Lightning Rods cannot cheese the 18-strike Grand Tribulation
        return 0.25f;
    }

    @Override
    public float mutationCooldownMultiplier() {
        return effectiveSpires >= 3 ? 0.5f : 1.0f;
    }

    @Override
    public void save(CompoundTag behaviorTag) {
        behaviorTag.putInt("SpireCount", spireCount);
        behaviorTag.putInt("NormalRodCount", normalRodCount);
        behaviorTag.putInt("EffectiveSpires", effectiveSpires);
        int[] packed = new int[spireOffsets.size() * 3];
        for (int i = 0; i < spireOffsets.size(); i++) {
            BlockPos off = spireOffsets.get(i);
            packed[i * 3] = off.getX();
            packed[i * 3 + 1] = off.getY();
            packed[i * 3 + 2] = off.getZ();
        }
        behaviorTag.putIntArray("SpireOffsets", packed);
    }

    @Override
    public void load(CompoundTag behaviorTag) {
        spireCount = Mth.clamp(behaviorTag.getInt("SpireCount"), 0, MAX_SPIRES);
        normalRodCount = Mth.clamp(behaviorTag.getInt("NormalRodCount"), 0, MAX_SPIRES);
        effectiveSpires = Mth.clamp(behaviorTag.getInt("EffectiveSpires"), 0, MAX_SPIRES);
        spireOffsets.clear();
        int[] packed = behaviorTag.getIntArray("SpireOffsets");
        for (int i = 0; i + 2 < packed.length && spireOffsets.size() < MAX_SPIRES; i += 3) {
            spireOffsets.add(new BlockPos(packed[i], packed[i + 1], packed[i + 2]));
        }
        lastScanGameTime = Long.MIN_VALUE;
    }
}
