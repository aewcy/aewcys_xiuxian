package com.aewcys.alchemy.block.entity.behavior;

import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.CauldronType;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;

/**
 * Strategy encapsulating all Xuanbing Cold-Jade Cauldron (玄冰寒玉鼎) mechanics:
 * - Throttled (20-tick) environmental cold-source scanning (blue ice / packed ice / ice / powder snow / cold biome)
 * - Reverse heat-source gating: soul flame beneath + cold surround required to melt/condense
 * - Ultra-low shatter risk (-65% / -75% tribulation wear), OVERCOOLED -> steady frost bonus (+4, 0 wear)
 * - Purity bounds [45, 95]: guaranteed non-flawed floor for valid recipes (barring garbage impurities) & hard 95 cap
 * - Damaged (0.6x) & volatile/fierce (thermal >= +2) herb stabilization
 * - Cold-pill efficacy specialization (1.10x .. 1.80x across purity 40 .. 95, guarded against yang-pill exploits)
 */
public final class XuanbingCauldronBehavior implements CauldronBehavior {
    public static final int COLD_SCAN_INTERVAL_TICKS = 20;
    public static final int COLD_THRESHOLD_BASIC = 4;
    public static final int COLD_THRESHOLD_EXTREME = 8;
    public static final float COLD_BIOME_TEMP_THRESHOLD = 0.15f;
    public static final int MIN_STABLE_PURITY = 50;
    public static final int MAX_PURITY_CAP = 95;

    private int coldScore = 0;
    private boolean inColdBiome = false;
    private int coldTier = 0; // 0 = unmet, 1 = cold aura formed, 2 = extreme frost array
    private long lastScanGameTime = Long.MIN_VALUE;

    public int getColdScore() {
        return coldScore;
    }

    public boolean isInColdBiome() {
        return inColdBiome;
    }

    public int getColdTier() {
        return coldTier;
    }

    public boolean isColdAuraReady() {
        return coldTier >= 1;
    }

    @Override
    public boolean serverTick(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        long now = level.getGameTime();
        if (lastScanGameTime != Long.MIN_VALUE && (now - lastScanGameTime) < COLD_SCAN_INTERVAL_TICKS) {
            return false;
        }
        return scanColdEnvironment(level, pos);
    }

    @Override
    public void refreshImmediate(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        scanColdEnvironment(level, pos);
    }

    private boolean scanColdEnvironment(ServerLevel level, BlockPos masterPos) {
        lastScanGameTime = level.getGameTime();

        boolean biomeCold = level.getBiome(masterPos).value().getBaseTemperature() <= COLD_BIOME_TEMP_THRESHOLD;
        int score = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // Scan perimeter ring & top roof around the 3x3x3 cauldron (skipping interior 3x3x3 cells)
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 3; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= -1 && dy <= 1) {
                        continue;
                    }
                    cursor.set(masterPos.getX() + dx, masterPos.getY() + dy, masterPos.getZ() + dz);
                    BlockState bs = level.getBlockState(cursor);
                    if (bs.is(Blocks.BLUE_ICE)) {
                        score += 3;
                    } else if (bs.is(Blocks.PACKED_ICE)) {
                        score += 2;
                    } else if (bs.is(Blocks.ICE) || bs.is(Blocks.FROSTED_ICE) || bs.is(Blocks.POWDER_SNOW)) {
                        score += 1;
                    }
                }
            }
        }

        int tier;
        if ((biomeCold && score >= COLD_THRESHOLD_BASIC) || score >= COLD_THRESHOLD_EXTREME) {
            tier = 2;
        } else if (biomeCold || score >= COLD_THRESHOLD_BASIC) {
            tier = 1;
        } else {
            tier = 0;
        }

        boolean changed = (score != coldScore) || (biomeCold != inColdBiome) || (tier != coldTier);
        coldScore = score;
        inColdBiome = biomeCold;
        coldTier = tier;
        return changed;
    }

    @Override
    public Optional<Component> validateCanStartMelt(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        scanColdEnvironment(level, pos);
        if (!be.isSoulLit()) {
            return Optional.of(Component.translatable("message.aewcys_alchemy.xuanbing_need_soul_flame"));
        }
        if (coldTier <= 0) {
            return Optional.of(Component.translatable("message.aewcys_alchemy.xuanbing_need_cold_aura"));
        }
        return Optional.empty();
    }

    @Override
    public Optional<Component> validateCanStartCondensing(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        scanColdEnvironment(level, pos);
        if (!be.isSoulLit()) {
            return Optional.of(Component.translatable("message.aewcys_alchemy.xuanbing_need_soul_flame"));
        }
        if (coldTier <= 0) {
            return Optional.of(Component.translatable("message.aewcys_alchemy.xuanbing_need_cold_aura"));
        }
        return Optional.empty();
    }

    @Override
    public boolean canContinueCondensing(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        return be.isSoulLit() && coldTier >= 1;
    }

    @Override
    public float effectiveBrewTimeMultiplier(AlchemyFurnaceBlockEntity be) {
        // Slowest cauldron: 1.65x base, slightly eased to 1.45x under Extreme Frost Array (Tier 2)
        return coldTier >= 2 ? 1.45f : CauldronType.XUANBING_JADE.brewTimeMultiplier();
    }

    @Override
    public int adjustThermalPurityDelta(AlchemyThermalEvaluator.ThermalAssessment thermal) {
        return switch (thermal.state()) {
            case OVERCOOLED -> Math.max(4, thermal.purityBonus()); // Steady frost affinity instead of -22 penalty, never downgrading ideal +12
            case OVERHEATED -> thermal.isUnstable() ? -10 : thermal.purityBonus(); // Jade absorbs thermal shock (-10 instead of -22)
            default -> thermal.purityBonus();
        };
    }

    @Override
    public int adjustThermalWear(AlchemyThermalEvaluator.ThermalAssessment thermal, CauldronType type) {
        return switch (thermal.state()) {
            case OVERCOOLED -> 0;
            case OVERHEATED -> thermal.isUnstable() ? type.overheatWear() : 0; // 9 when unstable
            default -> thermal.cauldronWear();
        };
    }

    @Override
    public int adjustMainMaturityPurity(List<ItemStack> mainStacks, int rawMaturityDelta) {
        if (rawMaturityDelta >= 0) {
            return rawMaturityDelta;
        }
        // Cushion damaged (0.6x) sprouts from -14 down to -6
        boolean hasDamaged = false;
        for (ItemStack s : mainStacks) {
            if (!s.isEmpty() && HerbMaturityData.getTier(s) == HerbMaturityData.Tier.DAMAGED) {
                hasDamaged = true;
                break;
            }
        }
        return hasDamaged ? Math.max(-6, rawMaturityDelta / 2) : rawMaturityDelta;
    }

    @Override
    public int bonusStabilizationPurity(List<ItemStack> mainStacks, AlchemyThermalEvaluator.ThermalAssessment thermal) {
        // Suppress volatile/fierce high-heat herbs (thermal >= +12 such as Tinder Blossom or Thundervein Vine)
        for (ItemStack s : mainStacks) {
            if (s.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(s);
            if (props != null && AlchemyThermalEvaluator.isFierceHeat(props.thermal())) {
                return 3;
            }
        }
        return 0;
    }

    @Override
    public PillQualityData finalizePillQuality(int computedPurity,
                                                boolean ruinedByImpurity,
                                                List<ItemStack> mainStacks,
                                                List<ItemStack> allSlots,
                                                AlchemyFurnaceBlockEntity be) {
        // Deliberate garbage impurity still ruins the pill (prevents dirt-aux laundering)
        if (ruinedByImpurity) {
            int flawedPurity = Mth.clamp(computedPurity, 5, 25);
            return new PillQualityData(flawedPurity, true, false, 1.0f);
        }

        // Guaranteed non-flawed purity floor (45) and hard ceiling (95, never triggering >=97 Grand Tribulation)
        int clamped = Mth.clamp(computedPurity, MIN_STABLE_PURITY, MAX_PURITY_CAP);

        float coldBoost = 1.0f;
        if (be.isSoulLit() && coldTier >= 1 && isEligibleForColdSpecialization(mainStacks, allSlots)) {
            coldBoost = PillQualityData.computeColdBoost(clamped);
        }
        return new PillQualityData(clamped, false, false, coldBoost);
    }

    /**
     * Prevents snowball-on-yang-pill exploits:
     * Eligible only if (a) recipe mains are natively net-cold (sum < 0, e.g. Bixie Pill), OR
     * (b) recipe mains include at least one cold herb (thermal <= -1) AND total cauldron herbs are deeply cold (sum <= -2).
     */
    public static boolean isEligibleForColdSpecialization(List<ItemStack> mainStacks, List<ItemStack> allSlots) {
        int mainSum = 0;
        boolean hasColdMain = false;
        if (mainStacks != null) {
            for (ItemStack stack : mainStacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
                if (props != null) {
                    mainSum += props.thermal();
                    if (props.thermal() <= -6) {
                        hasColdMain = true;
                    }
                }
            }
        }
        if (mainSum < 0) {
            return true;
        }
        if (!hasColdMain) {
            return false;
        }
        int totalHerbSum = 0;
        if (allSlots != null) {
            for (ItemStack stack : allSlots) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
                if (props != null) {
                    totalHerbSum += props.thermal();
                }
            }
        }
        return totalHerbSum <= -10;
    }

    @Override
    public float tribulationWearMultiplier(AlchemyFurnaceBlockEntity be) {
        // Ultra-low shatter risk: -65% base, -75% under Extreme Frost Array
        return coldTier >= 2 ? 0.25f : 0.35f;
    }

    @Override
    public float condenseSuccessRate(int recipeTier, PillQualityData.QualityTier qualityTier) {
        if (qualityTier == null || qualityTier == PillQualityData.QualityTier.FLAWED) {
            return 0.0f;
        }
        if (qualityTier.ordinal() >= PillQualityData.QualityTier.STANDARD.ordinal()) {
            return 1.0f;
        }
        return 0.78f;
    }

    @Override
    public void save(CompoundTag behaviorTag) {
        behaviorTag.putInt("ColdScore", coldScore);
        behaviorTag.putBoolean("InColdBiome", inColdBiome);
        behaviorTag.putInt("ColdTier", coldTier);
    }

    @Override
    public void load(CompoundTag behaviorTag) {
        coldScore = Math.max(0, behaviorTag.getInt("ColdScore"));
        inColdBiome = behaviorTag.getBoolean("InColdBiome");
        coldTier = Mth.clamp(behaviorTag.getInt("ColdTier"), 0, 2);
        // Reset scan timer so server refreshes cleanly after chunk reload
        lastScanGameTime = Long.MIN_VALUE;
    }
}
