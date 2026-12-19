package com.aewcys.alchemy.block.entity.behavior;

import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.CauldronType;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * Decoupled per-cauldron behavior strategy so specialized cauldrons (Xuanbing Cold-Jade,
 * Jiuxiao Thunder-Drawing, etc.) keep their state, throttled environmental scans, and brewing rules
 * cleanly outside {@link AlchemyFurnaceBlockEntity}.
 */
public interface CauldronBehavior {
    CauldronBehavior NOOP = new CauldronBehavior() {
    };

    default boolean serverTick(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        return false;
    }

    default void refreshImmediate(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
    }

    default Optional<Component> validateCanStartMelt(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        return Optional.empty();
    }

    default Optional<Component> validateCanStartCondensing(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        return Optional.empty();
    }

    default boolean canContinueCondensing(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        return true;
    }

    default float effectiveBrewTimeMultiplier(AlchemyFurnaceBlockEntity be) {
        return be.getCauldronType().brewTimeMultiplier();
    }

    default int adjustThermalPurityDelta(AlchemyThermalEvaluator.ThermalAssessment thermal) {
        return thermal.purityBonus();
    }

    default int adjustThermalWear(AlchemyThermalEvaluator.ThermalAssessment thermal, CauldronType type) {
        if (thermal.isUnstable() && thermal.state() == AlchemyThermalEvaluator.ThermalState.OVERHEATED) {
            return type.overheatWear();
        }
        return thermal.cauldronWear();
    }

    default int adjustMainMaturityPurity(List<ItemStack> mainStacks, int rawMaturityDelta) {
        return rawMaturityDelta;
    }

    default int bonusStabilizationPurity(List<ItemStack> mainStacks, AlchemyThermalEvaluator.ThermalAssessment thermal) {
        return 0;
    }

    /**
     * Optional extra purity from thunder-drawing spire resonance (only active on Jiuxiao Cauldron).
     */
    default int bonusThunderQuenchPurity(int recipeTier, int rawPurityBeforeThunder) {
        return 0;
    }

    /**
     * Finalizes PillQualityData respecting this cauldron's purity ceiling and specialization.
     */
    default PillQualityData finalizePillQuality(int computedPurity,
                                                boolean ruinedByImpurity,
                                                List<ItemStack> mainStacks,
                                                List<ItemStack> allSlots,
                                                AlchemyFurnaceBlockEntity be) {
        int maxCap = be.getCauldronType().maxPurity();
        int clamped = Mth.clamp(computedPurity, 5, maxCap);
        boolean flawed = ruinedByImpurity || clamped <= 25;
        boolean grand = !flawed && be.getCauldronType().canTriggerGrandTribulation()
                && clamped >= PillQualityData.GRAND_TRIBULATION_PURITY;
        return new PillQualityData(clamped, flawed, grand, 1.0f);
    }

    /**
     * Multiplier applied to tribulation structural wear.
     */
    default float tribulationWearMultiplier(AlchemyFurnaceBlockEntity be) {
        return 1.0f;
    }

    /**
     * Maximum damage/wear reduction vanilla plain Lightning Rods may provide on this cauldron.
     */
    default float maxVanillaRodShield() {
        return 0.85f;
    }

    /**
     * Cooldown multiplier for hidden mutation (e.g. Violet Heaven Pill cooldown halved on full Jiuxiao spire array).
     */
    default float mutationCooldownMultiplier() {
        return 1.0f;
    }

    /**
     * Per-pill condense success rate [0.0 .. 1.0]:
     * FINE (>= 70 purity) and above guarantee 100% zero-waste condensation;
     * STANDARD (50..69) and COARSE (26..49) incur partial charred-pill attrition.
     */
    default float condenseSuccessRate(int recipeTier, PillQualityData.QualityTier qualityTier) {
        if (qualityTier == null || qualityTier == PillQualityData.QualityTier.FLAWED) {
            return 0.0f;
        }
        if (qualityTier.ordinal() >= PillQualityData.QualityTier.FINE.ordinal()) {
            return 1.0f;
        }
        if (qualityTier == PillQualityData.QualityTier.STANDARD) {
            if (recipeTier <= 2) {
                return 0.90f;
            }
            if (recipeTier <= 5) {
                return 0.80f;
            }
            return 0.70f;
        }
        return 0.55f;
    }

    default void save(CompoundTag behaviorTag) {
    }

    default void load(CompoundTag behaviorTag) {
    }
}
