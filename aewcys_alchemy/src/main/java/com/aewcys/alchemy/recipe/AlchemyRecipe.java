package com.aewcys.alchemy.recipe;

import com.aewcys.alchemy.api.FiveElement;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.HerbTrait;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Data-driven recipe for the 7-slot 3x3x3 Alchemy Cauldron:
 * supports BOTH exact signature ingredients AND Mi Chang Sheng style free trait deduction
 * (primary trait 100% effective potency + secondary trait 50% effective potency),
 * plus per-recipe preferred thermal band on the [-25..+25] scale.
 */
public record AlchemyRecipe(
        NonNullList<Ingredient> ingredients,
        ItemStack result,
        int tier,
        int brewTicks,
        FlameRequirement flameRequirement,
        int auraColor,
        int tribulationStrikes,
        float tribulationDamage,
        int tribulationArmorWear,
        Optional<Ingredient> mutationCatalyst,
        Optional<ItemStack> mutationResult,
        AlchemyThermalEvaluator.ThermalState preferredThermal,
        List<TraitRequirement> traitRequirements,
        FiveElement element,
        Optional<FiveElement> requiredElement,
        boolean mutationRequiresCentury
) implements Recipe<AlchemyRecipeInput> {
    public static final int CHAMBER_SLOTS = 7;
    public static final int MAX_MAIN_INGREDIENTS = 5;
    public static final int ANCIENT_FORMULA_PURITY_BONUS = 4;
    public static final int FIVE_ELEMENT_RESONANCE_BONUS = 3;
    public static final float POTENCY_OVERLOAD_MULTIPLIER = 4.0f;
    public static final float ROOT_RESONANCE_MIN_RATIO = 0.75f;

    public AlchemyRecipe(
            NonNullList<Ingredient> ingredients,
            ItemStack result,
            int tier,
            int brewTicks,
            FlameRequirement flameRequirement,
            int auraColor,
            int tribulationStrikes,
            float tribulationDamage,
            int tribulationArmorWear,
            Optional<Ingredient> mutationCatalyst,
            Optional<ItemStack> mutationResult,
            AlchemyThermalEvaluator.ThermalState preferredThermal,
            List<TraitRequirement> traitRequirements,
            FiveElement element,
            Optional<FiveElement> requiredElement
    ) {
        this(ingredients, result, tier, brewTicks, flameRequirement, auraColor,
                tribulationStrikes, tribulationDamage, tribulationArmorWear,
                mutationCatalyst, mutationResult, preferredThermal, traitRequirements,
                element, requiredElement, false);
    }

    public enum TurbidDiagnosis {
        INSUFFICIENT_POTENCY("message.aewcys_alchemy.turbid_diag_potency"),
        MISSING_TRAIT("message.aewcys_alchemy.turbid_diag_missing_trait"),
        CONFLICTING_TRAITS("message.aewcys_alchemy.turbid_diag_conflict");

        private final String translationKey;

        TurbidDiagnosis(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public static float tierStandardPotency(int tier) {
        return switch (Mth.clamp(tier, 1, 7)) {
            case 1 -> 10.0f;
            case 2 -> 30.0f;
            case 3 -> 90.0f;
            case 4 -> 360.0f;
            case 5 -> 1440.0f;
            case 6 -> 5760.0f;
            default -> 23040.0f;
        };
    }

    /**
     * Minimum total effective base herb potency required to deduce a Spirit-Root pill of {@code tier}.
     * Strictly exceeds N Century herbs of {@code tier - 1} so players cannot skip tiers without at least
     * one genuine {@code tier} spirit herb, while allowing {@code tier} mains paired with {@code tier - 1}
     * generating-mother herbs.
     */
    public static float minSpiritRootPotencyForTier(int tier) {
        float mult = switch (Mth.clamp(tier, 1, 7)) {
            case 1 -> 2.0f;
            case 2, 3, 4 -> 1.6f;
            case 5, 6 -> 2.2f;
            default -> 2.8f;
        };
        return mult * tierStandardPotency(tier);
    }

    /**
     * Per-tier minimum number of DISTINCT main ingredients required to form a valid pill base:
     * Tier 1-2: >=2, Tier 3-4: >=3, Tier 5-6: >=4, Tier 7: 5.
     */
    public static int minDistinctMainsForTier(int tier) {
        if (tier <= 2) {
            return 2;
        }
        if (tier <= 4) {
            return 3;
        }
        if (tier <= 6) {
            return 4;
        }
        return 5;
    }

    public static int countDistinctItems(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return 0;
        }
        Set<Item> unique = new HashSet<>();
        for (ItemStack s : stacks) {
            if (s != null && !s.isEmpty()) {
                unique.add(s.getItem());
            }
        }
        return unique.size();
    }

    public enum MatchMode {
        EXACT,
        TRAIT_DEDUCTION
    }

    public record MatchPartition(List<ItemStack> mainStacks, List<ItemStack> auxStacks) {
    }

    public record MatchResult(MatchPartition partition, MatchMode mode, int impurityPenalty) {
    }

    public record TraitRequirement(HerbTrait trait, float minPotency) {
        public static final Codec<TraitRequirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                HerbTrait.CODEC.fieldOf("trait").forGetter(TraitRequirement::trait),
                Codec.FLOAT.fieldOf("min_potency").forGetter(TraitRequirement::minPotency)
        ).apply(instance, TraitRequirement::new));
    }

    public enum FlameRequirement implements StringRepresentable {
        ANY("any"),
        ORDINARY("ordinary"),
        SOUL("soul"),
        DUAL("dual");

        public static final Codec<FlameRequirement> CODEC = StringRepresentable.fromEnum(FlameRequirement::values);
        private final String serializedName;

        FlameRequirement(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }

        public boolean matches(boolean ordinaryLit, boolean soulLit) {
            return switch (this) {
                case ANY -> ordinaryLit || soulLit;
                case ORDINARY -> ordinaryLit;
                case SOUL -> soulLit;
                case DUAL -> ordinaryLit && soulLit;
            };
        }

        public String translationKey() {
            return "message.aewcys_alchemy.flame." + serializedName;
        }
    }

    public float totalRequiredTraitPotency() {
        float sum = 0.0f;
        for (TraitRequirement req : traitRequirements) {
            sum += Math.max(0.0f, req.minPotency());
        }
        return sum;
    }

    @Override
    public boolean matches(AlchemyRecipeInput input, Level level) {
        return matchPartitionWithDeduction(input).isPresent();
    }

    public Optional<MatchPartition> matchPartition(AlchemyRecipeInput input) {
        return matchPartitionExact(input);
    }

    public Optional<MatchPartition> matchPartitionExact(AlchemyRecipeInput input) {
        List<ItemStack> present = collectNonEmpty(input);
        if (present.size() < ingredients.size()) {
            return Optional.empty();
        }
        boolean[] used = new boolean[present.size()];
        if (!matchBacktrack(0, present, used)) {
            return Optional.empty();
        }
        List<ItemStack> mains = new ArrayList<>(ingredients.size());
        List<ItemStack> aux = new ArrayList<>();
        for (int i = 0; i < present.size(); i++) {
            if (used[i]) {
                mains.add(present.get(i));
            } else {
                aux.add(present.get(i));
            }
        }
        return Optional.of(new MatchPartition(mains, aux));
    }

    /**
     * Tries exact signature matching first; if not matched and traitRequirements are configured,
     * evaluates Mi Chang Sheng style free trait deduction on 1..5 main slots.
     */
    public Optional<MatchResult> matchPartitionWithDeduction(AlchemyRecipeInput input) {
        Optional<MatchPartition> exact = matchPartitionExact(input);
        if (exact.isPresent()) {
            return Optional.of(new MatchResult(exact.get(), MatchMode.EXACT, 0));
        }
        if (traitRequirements.isEmpty()) {
            return Optional.empty();
        }
        List<ItemStack> present = collectNonEmpty(input);
        if (present.isEmpty() || present.size() > MAX_MAIN_INGREDIENTS) {
            return Optional.empty();
        }
        Optional<Integer> penaltyOpt = evaluateTraitDeduction(present);
        if (penaltyOpt.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new MatchResult(new MatchPartition(present, List.of()), MatchMode.TRAIT_DEDUCTION, penaltyOpt.get()));
    }

    /**
     * Exact bijection match against an explicitly partitioned main-ingredient slice (1..5 slots),
     * enforcing per-tier minimum distinct main ingredient count.
     */
    public boolean matchesExplicitMains(List<ItemStack> mainStacks) {
        if (mainStacks == null || mainStacks.size() != ingredients.size()) {
            return false;
        }
        int distinct = countDistinctItems(mainStacks);
        if (distinct != mainStacks.size() || distinct < minDistinctMainsForTier(tier)) {
            return false;
        }
        boolean[] used = new boolean[mainStacks.size()];
        return matchBacktrack(0, mainStacks, used);
    }

    /**
     * Dual-mode explicit main matcher for melted [0 .. meltedMainCount-1] slots:
     * exact signature match yields MatchMode.EXACT (0 impurity); otherwise checks trait deduction.
     */
    public Optional<MatchResult> matchExplicitMainsWithDeduction(List<ItemStack> mainStacks, List<ItemStack> auxStacks) {
        if (mainStacks == null || mainStacks.isEmpty()) {
            return Optional.empty();
        }
        if (matchesExplicitMains(mainStacks)) {
            return Optional.of(new MatchResult(new MatchPartition(mainStacks, auxStacks), MatchMode.EXACT, 0));
        }
        if (traitRequirements.isEmpty() || mainStacks.size() > MAX_MAIN_INGREDIENTS) {
            return Optional.empty();
        }
        Optional<Integer> penaltyOpt = evaluateTraitDeduction(mainStacks);
        if (penaltyOpt.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new MatchResult(new MatchPartition(mainStacks, auxStacks), MatchMode.TRAIT_DEDUCTION, penaltyOpt.get()));
    }

    /**
     * Evaluates trait deduction potency sums (primary = 100%, secondary = 50% of effective maturity potency).
     * Enforces:
     * 1) Per-tier minimum distinct main ingredients (2/3/4/5) to eliminate single-herb brewing.
     * 2) Potency overload ceiling (> 4.0x total required potency) to prevent high-tier brute-forcing low-tier pills.
     * 3) Rejects toxic impurities or unmapped junk. Returns impurity purity penalty [0..20] when matched.
     */
    public Optional<Integer> evaluateTraitDeduction(List<ItemStack> mainStacks) {
        if (mainStacks == null || mainStacks.isEmpty() || mainStacks.size() > MAX_MAIN_INGREDIENTS) {
            return Optional.empty();
        }
        int distinct = countDistinctItems(mainStacks);
        if (distinct != mainStacks.size() || distinct < minDistinctMainsForTier(tier)) {
            return Optional.empty();
        }
        FiveElement reqElem = requiredElement.orElse(FiveElement.NONE);
        if (!reqElem.isConcreteElement() && traitRequirements.isEmpty()) {
            return Optional.empty();
        }

        int minAllowedHerbTier = Math.max(1, tier - 1);
        Map<HerbTrait, Float> traitTotals = new EnumMap<>(HerbTrait.class);
        Map<FiveElement, Float> elementWeights = new EnumMap<>(FiveElement.class);
        boolean hasPrimordial = false;
        boolean hasRequiredElementItem = false;
        float primordialWeight = 0.0f;
        float baseEffectiveSum = 0.0f;
        float totalTraitPotency = 0.0f;
        int validHerbCount = 0;

        for (ItemStack stack : mainStacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
            if (props == null || props.toxic() || props.tier() < minAllowedHerbTier) {
                return Optional.empty();
            }
            float eff = props.effectivePotency(stack);
            if (eff <= 0.0f) {
                return Optional.empty();
            }
            validHerbCount++;
            baseEffectiveSum += eff;
            FiveElement itemElem = props.element();
            if (itemElem == FiveElement.PRIMORDIAL) {
                hasPrimordial = true;
                primordialWeight += eff;
            } else if (itemElem.isConcreteElement()) {
                elementWeights.merge(itemElem, eff, Float::sum);
                if (itemElem == reqElem) {
                    hasRequiredElementItem = true;
                }
            }
            if (props.primaryTrait().isPresent()) {
                HerbTrait p = props.primaryTrait().get();
                traitTotals.merge(p, eff, Float::sum);
                totalTraitPotency += eff;
            }
            if (props.secondaryTrait().isPresent()) {
                HerbTrait s = props.secondaryTrait().get();
                float sec = eff * 0.5f;
                traitTotals.merge(s, sec, Float::sum);
                totalTraitPotency += sec;
            }
        }

        if (validHerbCount != distinct) {
            return Optional.empty();
        }

        // Intuitive Five-Element Origin Resonance rule for all 35 Spirit-Root pills:
        // target element must lead concrete weights AND (target + generating-mother + primordial) >= 75% of total potency
        if (reqElem.isConcreteElement()) {
            if (!hasRequiredElementItem && !hasPrimordial) {
                return Optional.empty();
            }
            float totalElemPotency = primordialWeight;
            float compatiblePotency = primordialWeight;
            float maxConcrete = 0.0f;
            for (Map.Entry<FiveElement, Float> e : elementWeights.entrySet()) {
                float w = e.getValue();
                totalElemPotency += w;
                if (w > maxConcrete) {
                    maxConcrete = w;
                }
                if (e.getKey().resonatesWith(reqElem)) {
                    compatiblePotency += w;
                }
            }
            if (!hasPrimordial) {
                float reqWeight = elementWeights.getOrDefault(reqElem, 0.0f);
                if (reqWeight + 0.01f < maxConcrete) {
                    return Optional.empty();
                }
            }
            if (totalElemPotency <= 0.0f || (compatiblePotency / totalElemPotency) + 0.001f < ROOT_RESONANCE_MIN_RATIO) {
                return Optional.empty();
            }
            float tierStd = tierStandardPotency(tier);
            float minRootPotency = minSpiritRootPotencyForTier(tier);
            float maxRootPotency = tierStd * 8.0f;
            if (baseEffectiveSum + 0.01f < minRootPotency || baseEffectiveSum > maxRootPotency + 0.01f) {
                return Optional.empty();
            }
            int rootPenalty = Math.round(Math.max(0.0f, 1.0f - (compatiblePotency / totalElemPotency)) * 24.0f);
            return Optional.of(Mth.clamp(rootPenalty, 0, 8));
        }

        Set<HerbTrait> requiredTraits = EnumSet.noneOf(HerbTrait.class);
        float requiredSum = 0.0f;
        for (TraitRequirement req : traitRequirements) {
            requiredTraits.add(req.trait());
            requiredSum += Math.max(0.0f, req.minPotency());
            float actual = traitTotals.getOrDefault(req.trait(), 0.0f);
            if (actual + 0.001f < req.minPotency()) {
                return Optional.empty();
            }
        }

        // Overload interception: violently excessive potency cannot form a fragile lower-tier pill base
        if (requiredSum > 0.0f && totalTraitPotency > requiredSum * POTENCY_OVERLOAD_MULTIPLIER + 0.01f) {
            return Optional.empty();
        }

        float unrelatedPotency = 0.0f;
        for (Map.Entry<HerbTrait, Float> entry : traitTotals.entrySet()) {
            if (!requiredTraits.contains(entry.getKey())) {
                unrelatedPotency += entry.getValue();
            }
        }
        int impurityPenalty = 0;
        if (totalTraitPotency > 0.0f) {
            float noiseRatio = unrelatedPotency / totalTraitPotency;
            if (noiseRatio > 0.55f) {
                impurityPenalty = Mth.clamp(Math.round(12.0f + ((noiseRatio - 0.55f) / 0.45f) * 8.0f), 12, 20);
            } else if (noiseRatio > 0.35f) {
                impurityPenalty = Mth.clamp(Math.round(3.0f + ((noiseRatio - 0.35f) / 0.20f) * 5.0f), 3, 8);
            }
        }
        return Optional.of(impurityPenalty);
    }

    /**
     * Produces a non-spoiling qualitative diagnosis when Phase-1 main melting turns into turbid liquid.
     */
    public static TurbidDiagnosis diagnoseFailedMains(Iterable<AlchemyRecipe> candidates, List<ItemStack> mainStacks) {
        if (mainStacks == null || mainStacks.isEmpty()) {
            return TurbidDiagnosis.CONFLICTING_TRAITS;
        }
        int distinct = countDistinctItems(mainStacks);
        if (distinct != mainStacks.size()) {
            return TurbidDiagnosis.CONFLICTING_TRAITS;
        }
        Map<HerbTrait, Float> traitTotals = new EnumMap<>(HerbTrait.class);
        int maxHerbTier = 1;
        int minHerbTier = 7;
        for (ItemStack s : mainStacks) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(s);
            if (props == null || props.toxic()) {
                return TurbidDiagnosis.CONFLICTING_TRAITS;
            }
            maxHerbTier = Math.max(maxHerbTier, props.tier());
            minHerbTier = Math.min(minHerbTier, props.tier());
            float eff = props.effectivePotency(s);
            props.primaryTrait().ifPresent(t -> traitTotals.merge(t, eff, Float::sum));
            props.secondaryTrait().ifPresent(t -> traitTotals.merge(t, eff * 0.5f, Float::sum));
        }

        boolean foundNearPotency = false;
        boolean foundMissingOneTrait = false;
        for (AlchemyRecipe rec : candidates) {
            if (rec.requiredElement().isPresent() || rec.traitRequirements().isEmpty()) {
                continue;
            }
            if (distinct < minDistinctMainsForTier(rec.tier()) || minHerbTier < Math.max(1, rec.tier() - 1)) {
                continue;
            }
            if (Math.abs(rec.tier() - maxHerbTier) > 1) {
                continue;
            }
            int presentTraits = 0;
            int satisfiedTraits = 0;
            float matchedActual = 0.0f;
            float reqSum = 0.0f;
            for (TraitRequirement req : rec.traitRequirements()) {
                float actual = traitTotals.getOrDefault(req.trait(), 0.0f);
                reqSum += req.minPotency();
                matchedActual += Math.min(actual, req.minPotency());
                if (actual > 0.001f) {
                    presentTraits++;
                }
                if (actual + 0.001f >= req.minPotency()) {
                    satisfiedTraits++;
                }
            }
            int totalReqs = rec.traitRequirements().size();
            if (presentTraits == totalReqs && reqSum > 0.0f && matchedActual >= reqSum * 0.60f) {
                foundNearPotency = true;
            } else if (totalReqs >= 2 && satisfiedTraits == totalReqs - 1) {
                foundMissingOneTrait = true;
            }
        }
        if (foundNearPotency) {
            return TurbidDiagnosis.INSUFFICIENT_POTENCY;
        }
        if (foundMissingOneTrait) {
            return TurbidDiagnosis.MISSING_TRAIT;
        }
        return TurbidDiagnosis.CONFLICTING_TRAITS;
    }

    /**
     * Positive-only Five-Element Resonance (+3 purity):
     * returns true when the cauldron's dominant concrete element matches or generates this recipe's element
     * (木生火 -> 火生土 -> 土生金 -> 金生水 -> 水生木), or when any Primordial Harmony (混元) material is present.
     * Never penalizes counter-elements.
     */
    public boolean hasFiveElementResonance(List<ItemStack> chamberStacks) {
        if (element == null || element == FiveElement.NONE || chamberStacks == null || chamberStacks.isEmpty()) {
            return false;
        }
        Map<FiveElement, Float> weights = new EnumMap<>(FiveElement.class);
        for (ItemStack stack : chamberStacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
            if (props == null || props.toxic()) {
                continue;
            }
            FiveElement itemElem = props.element();
            if (itemElem == FiveElement.PRIMORDIAL) {
                return true;
            }
            if (itemElem.isConcreteElement()) {
                float w = Math.max(1.0f, props.effectivePotency(stack));
                weights.merge(itemElem, w, Float::sum);
            }
        }
        float maxW = 0.0f;
        for (float w : weights.values()) {
            if (w > maxW) {
                maxW = w;
            }
        }
        if (maxW <= 0.0f) {
            return false;
        }
        for (Map.Entry<FiveElement, Float> entry : weights.entrySet()) {
            if (entry.getValue() + 0.01f >= maxW && entry.getKey().resonatesWith(element)) {
                return true;
            }
        }
        return false;
    }

    private static List<ItemStack> collectNonEmpty(AlchemyRecipeInput input) {
        List<ItemStack> present = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty()) {
                present.add(stack);
            }
        }
        return present;
    }

    private boolean matchBacktrack(int ingIndex, List<ItemStack> present, boolean[] used) {
        if (ingIndex == ingredients.size()) {
            return true;
        }
        Ingredient ingredient = ingredients.get(ingIndex);
        for (int i = 0; i < present.size(); i++) {
            if (!used[i] && ingredient.test(present.get(i))) {
                used[i] = true;
                if (matchBacktrack(ingIndex + 1, present, used)) {
                    return true;
                }
                used[i] = false;
            }
        }
        return false;
    }

    public boolean matchesMutationCatalyst(List<ItemStack> auxStacks) {
        if (mutationCatalyst.isEmpty() || mutationResult.isEmpty()) {
            return false;
        }
        Ingredient cat = mutationCatalyst.get();
        for (ItemStack aux : auxStacks) {
            if (!aux.isEmpty() && cat.test(aux)) {
                if (mutationRequiresCentury && HerbMaturityData.getTier(aux) != HerbMaturityData.Tier.CENTURY) {
                    continue;
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack assemble(AlchemyRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return ingredients;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return AewcysAlchemyRegistries.ALCHEMY_RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get();
    }

    public static class Serializer implements RecipeSerializer<AlchemyRecipe> {
        private static final MapCodec<AlchemyRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC_NONEMPTY.listOf().fieldOf("ingredients").flatXmap(
                        list -> {
                            if (list.isEmpty()) {
                                return DataResult.error(() -> "Alchemy recipe requires at least 1 main ingredient");
                            }
                            if (list.size() > MAX_MAIN_INGREDIENTS) {
                                return DataResult.error(() -> "Alchemy recipe supports at most " + MAX_MAIN_INGREDIENTS + " main ingredients (keeping >= 2 aux slots)");
                            }
                            return DataResult.success(NonNullList.of(Ingredient.EMPTY, list.toArray(Ingredient[]::new)));
                        },
                        DataResult::success
                ).forGetter(AlchemyRecipe::ingredients),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(AlchemyRecipe::result),
                Codec.INT.optionalFieldOf("tier", 1).forGetter(AlchemyRecipe::tier),
                Codec.INT.optionalFieldOf("brew_ticks", 140).forGetter(AlchemyRecipe::brewTicks),
                FlameRequirement.CODEC.optionalFieldOf("flame", FlameRequirement.ANY).forGetter(AlchemyRecipe::flameRequirement),
                Codec.INT.optionalFieldOf("aura_color", 0xFFD966).forGetter(AlchemyRecipe::auraColor),
                Codec.INT.optionalFieldOf("tribulation_strikes", 0).forGetter(AlchemyRecipe::tribulationStrikes),
                Codec.FLOAT.optionalFieldOf("tribulation_damage", 0.0f).forGetter(AlchemyRecipe::tribulationDamage),
                Codec.INT.optionalFieldOf("tribulation_armor_wear", 0).forGetter(AlchemyRecipe::tribulationArmorWear),
                Ingredient.CODEC_NONEMPTY.optionalFieldOf("mutation_catalyst").forGetter(AlchemyRecipe::mutationCatalyst),
                ItemStack.STRICT_CODEC.optionalFieldOf("mutation_result").forGetter(AlchemyRecipe::mutationResult),
                AlchemyThermalEvaluator.ThermalState.CODEC.optionalFieldOf("preferred_thermal", AlchemyThermalEvaluator.ThermalState.BALANCED)
                        .forGetter(AlchemyRecipe::preferredThermal),
                TraitRequirement.CODEC.listOf().optionalFieldOf("trait_requirements", List.of())
                        .forGetter(AlchemyRecipe::traitRequirements),
                FiveElement.CODEC.optionalFieldOf("element", FiveElement.NONE)
                        .forGetter(AlchemyRecipe::element),
                FiveElement.CODEC.optionalFieldOf("required_element")
                        .forGetter(AlchemyRecipe::requiredElement),
                Codec.BOOL.optionalFieldOf("mutation_requires_century", false)
                        .forGetter(AlchemyRecipe::mutationRequiresCentury)
        ).apply(instance, AlchemyRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, AlchemyRecipe> STREAM_CODEC = StreamCodec.of(
                Serializer::toNetwork,
                Serializer::fromNetwork
        );

        @Override
        public MapCodec<AlchemyRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AlchemyRecipe> streamCodec() {
            return STREAM_CODEC;
        }

        private static AlchemyRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
            int count = ByteBufCodecs.VAR_INT.decode(buf);
            NonNullList<Ingredient> ingredients = NonNullList.withSize(count, Ingredient.EMPTY);
            for (int i = 0; i < count; i++) {
                ingredients.set(i, Ingredient.CONTENTS_STREAM_CODEC.decode(buf));
            }
            ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
            int tier = ByteBufCodecs.VAR_INT.decode(buf);
            int brewTicks = ByteBufCodecs.VAR_INT.decode(buf);
            FlameRequirement flame = FlameRequirement.values()[ByteBufCodecs.VAR_INT.decode(buf)];
            int auraColor = ByteBufCodecs.VAR_INT.decode(buf);
            int tribStrikes = ByteBufCodecs.VAR_INT.decode(buf);
            float tribDmg = ByteBufCodecs.FLOAT.decode(buf);
            int tribWear = ByteBufCodecs.VAR_INT.decode(buf);
            Optional<Ingredient> mutCat = ByteBufCodecs.BOOL.decode(buf)
                    ? Optional.of(Ingredient.CONTENTS_STREAM_CODEC.decode(buf))
                    : Optional.empty();
            Optional<ItemStack> mutRes = ByteBufCodecs.BOOL.decode(buf)
                    ? Optional.of(ItemStack.STREAM_CODEC.decode(buf))
                    : Optional.empty();
            AlchemyThermalEvaluator.ThermalState prefThermal =
                    AlchemyThermalEvaluator.ThermalState.byOrdinal(ByteBufCodecs.VAR_INT.decode(buf));
            int traitCount = ByteBufCodecs.VAR_INT.decode(buf);
            List<TraitRequirement> traits = new ArrayList<>(traitCount);
            for (int i = 0; i < traitCount; i++) {
                HerbTrait trait = HerbTrait.values()[ByteBufCodecs.VAR_INT.decode(buf)];
                float minPot = ByteBufCodecs.FLOAT.decode(buf);
                traits.add(new TraitRequirement(trait, minPot));
            }
            FiveElement element = FiveElement.values()[ByteBufCodecs.VAR_INT.decode(buf)];
            Optional<FiveElement> reqElem = ByteBufCodecs.BOOL.decode(buf)
                    ? Optional.of(FiveElement.values()[ByteBufCodecs.VAR_INT.decode(buf)])
                    : Optional.empty();
            boolean reqCent = ByteBufCodecs.BOOL.decode(buf);
            return new AlchemyRecipe(ingredients, result, tier, brewTicks, flame, auraColor,
                    tribStrikes, tribDmg, tribWear, mutCat, mutRes, prefThermal, List.copyOf(traits),
                    element, reqElem, reqCent);
        }

        private static void toNetwork(RegistryFriendlyByteBuf buf, AlchemyRecipe recipe) {
            ByteBufCodecs.VAR_INT.encode(buf, recipe.ingredients.size());
            for (Ingredient ingredient : recipe.ingredients) {
                Ingredient.CONTENTS_STREAM_CODEC.encode(buf, ingredient);
            }
            ItemStack.STREAM_CODEC.encode(buf, recipe.result);
            ByteBufCodecs.VAR_INT.encode(buf, recipe.tier);
            ByteBufCodecs.VAR_INT.encode(buf, recipe.brewTicks);
            ByteBufCodecs.VAR_INT.encode(buf, recipe.flameRequirement.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, recipe.auraColor);
            ByteBufCodecs.VAR_INT.encode(buf, recipe.tribulationStrikes);
            ByteBufCodecs.FLOAT.encode(buf, recipe.tribulationDamage);
            ByteBufCodecs.VAR_INT.encode(buf, recipe.tribulationArmorWear);
            ByteBufCodecs.BOOL.encode(buf, recipe.mutationCatalyst.isPresent());
            recipe.mutationCatalyst.ifPresent(cat -> Ingredient.CONTENTS_STREAM_CODEC.encode(buf, cat));
            ByteBufCodecs.BOOL.encode(buf, recipe.mutationResult.isPresent());
            recipe.mutationResult.ifPresent(res -> ItemStack.STREAM_CODEC.encode(buf, res));
            ByteBufCodecs.VAR_INT.encode(buf, recipe.preferredThermal.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, recipe.traitRequirements.size());
            for (TraitRequirement req : recipe.traitRequirements) {
                ByteBufCodecs.VAR_INT.encode(buf, req.trait().ordinal());
                ByteBufCodecs.FLOAT.encode(buf, req.minPotency());
            }
            ByteBufCodecs.VAR_INT.encode(buf, recipe.element.ordinal());
            ByteBufCodecs.BOOL.encode(buf, recipe.requiredElement.isPresent());
            recipe.requiredElement.ifPresent(e -> ByteBufCodecs.VAR_INT.encode(buf, e.ordinal()));
            ByteBufCodecs.BOOL.encode(buf, recipe.mutationRequiresCentury);
        }
    }
}
