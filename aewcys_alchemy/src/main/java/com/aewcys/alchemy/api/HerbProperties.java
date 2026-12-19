package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Unified data-driven herb & catalyst properties attached to items via NeoForge Data Maps
 * ({@code data/aewcys_alchemy/data_maps/item/herb_properties.json}).
 *
 * <p>Supports 7-tier exact integer potency scaling, expanded [-25..+25] thermal polarity,
 * primary/secondary medicinal traits for deduction-based alchemy, auxiliary tuning stats,
 * and anti-JEI fuzzy qualitative descriptions.
 */
public record HerbProperties(
        int tier,
        int potency,
        int thermal,
        boolean canBeAux,
        int purityDelta,
        float speedDelta,
        float tribulationGuard,
        int bonusYield,
        boolean toxic,
        String hintKey,
        Optional<HerbTrait> primaryTrait,
        Optional<HerbTrait> secondaryTrait,
        FiveElement element
) {
    public static final Codec<HerbProperties> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("tier", 1).forGetter(HerbProperties::tier),
            Codec.INT.optionalFieldOf("potency", 10).forGetter(HerbProperties::potency),
            Codec.INT.optionalFieldOf("thermal", 0).forGetter(HerbProperties::thermal),
            Codec.BOOL.optionalFieldOf("can_be_aux", false).forGetter(HerbProperties::canBeAux),
            Codec.INT.optionalFieldOf("purity_delta", 0).forGetter(HerbProperties::purityDelta),
            Codec.FLOAT.optionalFieldOf("speed_delta", 0.0f).forGetter(HerbProperties::speedDelta),
            Codec.FLOAT.optionalFieldOf("tribulation_guard", 0.0f).forGetter(HerbProperties::tribulationGuard),
            Codec.INT.optionalFieldOf("bonus_yield", 0).forGetter(HerbProperties::bonusYield),
            Codec.BOOL.optionalFieldOf("toxic", false).forGetter(HerbProperties::toxic),
            Codec.STRING.optionalFieldOf("hint_key", "").forGetter(HerbProperties::hintKey),
            HerbTrait.CODEC.optionalFieldOf("primary_trait").forGetter(HerbProperties::primaryTrait),
            HerbTrait.CODEC.optionalFieldOf("secondary_trait").forGetter(HerbProperties::secondaryTrait),
            FiveElement.CODEC.optionalFieldOf("element", FiveElement.NONE).forGetter(HerbProperties::element)
    ).apply(instance, HerbProperties::new));

    /**
     * Resolves the discrete herb maturity multiplier (damaged 0.6x / mature 1.0x / century 1.5x).
     * Defaults to 1.0f for items without a {@link HerbMaturityData} component.
     */
    public static float getMaturityMultiplier(ItemStack stack) {
        return HerbMaturityData.getMultiplier(stack);
    }

    public float effectivePotency(ItemStack stack) {
        return Math.max(0.0f, potency * getMaturityMultiplier(stack));
    }

    /**
     * Fuzzy qualitative potency tier key (no raw numeric potency shown on tooltips).
     */
    public static String fuzzyPotencyKey(float effectivePotency) {
        if (effectivePotency < 10.0f) {
            return "tooltip.aewcys_alchemy.potency.faint";
        }
        if (effectivePotency < 25.0f) {
            return "tooltip.aewcys_alchemy.potency.mild";
        }
        if (effectivePotency < 75.0f) {
            return "tooltip.aewcys_alchemy.potency.rich";
        }
        if (effectivePotency < 300.0f) {
            return "tooltip.aewcys_alchemy.potency.abundant";
        }
        if (effectivePotency < 1200.0f) {
            return "tooltip.aewcys_alchemy.potency.surging";
        }
        if (effectivePotency < 5000.0f) {
            return "tooltip.aewcys_alchemy.potency.vast";
        }
        if (effectivePotency < 20000.0f) {
            return "tooltip.aewcys_alchemy.potency.heavenly";
        }
        return "tooltip.aewcys_alchemy.potency.immortal";
    }

    /**
     * Fuzzy qualitative thermal band key on the [-25..+25] scale ([-5..+5] neutral).
     */
    public static String fuzzyThermalKey(int thermal) {
        if (thermal <= -15) {
            return "tooltip.aewcys_alchemy.thermal_band.strong_cold";
        }
        if (thermal <= -6) {
            return "tooltip.aewcys_alchemy.thermal_band.mild_cold";
        }
        if (thermal <= 5) {
            return "tooltip.aewcys_alchemy.thermal_band.neutral";
        }
        if (thermal <= 14) {
            return "tooltip.aewcys_alchemy.thermal_band.mild_warm";
        }
        return "tooltip.aewcys_alchemy.thermal_band.strong_warm";
    }

    /**
     * Resolves the qualitative anti-JEI hint translation key for unidentified items.
     */
    public String resolvedHintKey() {
        if (hintKey != null && !hintKey.isBlank()) {
            return hintKey;
        }
        if (toxic) {
            return "tooltip.aewcys_alchemy.herb_hint.toxic";
        }
        if (thermal <= -15) {
            return "tooltip.aewcys_alchemy.herb_hint.freezing";
        }
        if (thermal <= -6) {
            return "tooltip.aewcys_alchemy.herb_hint.cool";
        }
        if (thermal >= 15) {
            return "tooltip.aewcys_alchemy.herb_hint.scorching";
        }
        if (thermal >= 6) {
            return "tooltip.aewcys_alchemy.herb_hint.warm";
        }
        return "tooltip.aewcys_alchemy.herb_hint.neutral";
    }
}
