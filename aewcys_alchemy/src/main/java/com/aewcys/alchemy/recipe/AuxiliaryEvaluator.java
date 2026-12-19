package com.aewcys.alchemy.recipe;

import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Evaluates auxiliary ingredients placed into the remaining chamber slots alongside a recipe's
 * fixed main ingredients (7 total slots: up to 5 main, remaining 2..5 slots available for auxiliary tuning).
 *
 * <p>Calibrated so normal 1.0x herbs + balance land in the ~72-79 band (Fine), Century 1.5x mains +
 * balance land in ~84-90 (Heavenly), and Century mains + Century auxiliaries + balance break >=97
 * to trigger Grand Tribulation (2x pill efficacy).
 */
public final class AuxiliaryEvaluator {
    public static final int NORMAL_AUX_PURITY_CAP = 6;
    public static final int CENTURY_AUX_PURITY_CAP = 10;

    public record AuxSummary(
            int auxSlotCount,
            int purityDelta,
            float speedMultiplier,
            float tribulationReduction,
            int bonusYieldPerBatch,
            float totalEffectivePotency,
            boolean ruinedByImpurity,
            boolean hasValidCatalyst
    ) {
        public static final AuxSummary NONE = new AuxSummary(0, 0, 1.0f, 0.0f, 0, 0.0f, false, false);
    }

    private AuxiliaryEvaluator() {
    }

    /**
     * Computes linear purity delta from the average maturity multiplier of main ingredients:
     * 0.6x -> -14, 1.0x -> 0, 1.5x -> +14.
     */
    public static int evaluateMainMaturityPurity(List<ItemStack> mainStacks) {
        if (mainStacks == null || mainStacks.isEmpty()) {
            return 0;
        }
        float sum = 0.0f;
        int count = 0;
        for (ItemStack stack : mainStacks) {
            if (stack != null && !stack.isEmpty()) {
                sum += HerbProperties.getMaturityMultiplier(stack);
                count++;
            }
        }
        if (count <= 0) {
            return 0;
        }
        float avg = sum / count;
        if (avg >= 1.0f) {
            return Math.round((avg - 1.0f) * 28.0f);
        }
        return Math.round((avg - 1.0f) * 35.0f);
    }

    public static AuxSummary evaluate(List<ItemStack> auxStacks, boolean ordinaryLit, boolean soulLit) {
        if (auxStacks == null || auxStacks.isEmpty()) {
            return AuxSummary.NONE;
        }

        int normalPositivePurity = 0;
        int centuryExtraPurity = 0;
        int negativePurity = 0;
        float speedDelta = 0.0f;
        float tribGuard = 0.0f;
        int bonusYield = 0;
        float totalPotency = 0.0f;
        int positiveTypes = 0;
        int toxicCount = 0;

        for (ItemStack stack : auxStacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
            if (props == null) {
                negativePurity -= 8;
                continue;
            }
            if (props.toxic()) {
                toxicCount++;
                negativePurity += props.purityDelta();
                speedDelta += props.speedDelta();
                tribGuard += props.tribulationGuard();
                bonusYield += props.bonusYield();
                continue;
            }
            if (!props.canBeAux()) {
                negativePurity -= 8;
                continue;
            }

            positiveTypes++;
            if (props.purityDelta() >= 0) {
                normalPositivePurity += props.purityDelta();
            } else {
                negativePurity += props.purityDelta();
            }

            HerbMaturityData.Tier maturity = HerbMaturityData.getTier(stack);
            if (maturity == HerbMaturityData.Tier.CENTURY) {
                centuryExtraPurity += 4;
            } else if (maturity == HerbMaturityData.Tier.DAMAGED) {
                negativePurity -= 4;
            }

            speedDelta += props.speedDelta();
            tribGuard += props.tribulationGuard();
            bonusYield += props.bonusYield();
            totalPotency += props.effectivePotency(stack);
        }

        int cappedNormal = Math.min(NORMAL_AUX_PURITY_CAP, normalPositivePurity);
        int cappedCentury = Math.min(CENTURY_AUX_PURITY_CAP, centuryExtraPurity);
        int purityDelta = cappedNormal + cappedCentury + negativePurity;

        // Dual-flame resonance & multi-aux synergy
        if (ordinaryLit && soulLit && positiveTypes >= 1) {
            purityDelta += 2;
        }
        if (positiveTypes >= 2) {
            purityDelta += 1;
            tribGuard += 0.08f;
        }

        boolean ruined = toxicCount >= 2 || (toxicCount >= 1 && positiveTypes == 0 && purityDelta <= -28);
        float speedMult = Math.max(0.60f, Math.min(1.40f, 1.0f + speedDelta));
        float clampedGuard = Math.max(0.0f, Math.min(0.65f, tribGuard));
        return new AuxSummary(auxStacks.size(), purityDelta, speedMult, clampedGuard, Math.min(2, bonusYield), totalPotency, ruined, positiveTypes >= 1);
    }
}
