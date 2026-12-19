package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.AlchemyPlaqueData;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 7-tier physical alchemy recipe carrier (1 凡 -> 2 黄 -> 3 玄 -> 4 极 -> 5 灵 -> 6 天 -> 7 仙, Immortal supreme).
 * Supports furnace inscription (higher-tier plaques accept lower-tier recipes), signboard mounting with scaled
 * purity bonuses (+3/+4/+5/+6), and one-click batch loading.
 */
public class RecipePlaqueItem extends Item {
    private final int tier;

    public RecipePlaqueItem(Properties properties, int tier) {
        super(properties);
        this.tier = tier;
    }

    public static ItemStack createRecordedStack(Item plaqueItem, int tier, String recipeId, String resultItemId,
                                                List<String> ingredientIds, boolean ord, boolean soul,
                                                int purity, boolean triggersTribulation) {
        return createRecordedStack(plaqueItem, tier, recipeId, resultItemId, ingredientIds, ord, soul, purity, triggersTribulation, 0);
    }

    public static ItemStack createRecordedStack(Item plaqueItem, int tier, String recipeId, String resultItemId,
                                                List<String> ingredientIds, boolean ord, boolean soul,
                                                int purity, boolean triggersTribulation, int mainCount) {
        ItemStack stack = new ItemStack(plaqueItem);
        stack.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(), new AlchemyPlaqueData(
                true, tier, recipeId, resultItemId, List.copyOf(ingredientIds), ord, soul, purity, triggersTribulation, mainCount
        ));
        return stack;
    }

    public int getTier() {
        return tier;
    }

    public PillQualityData.PillTier getPillTier() {
        return PillQualityData.PillTier.fromLevel(tier);
    }

    public AlchemyPlaqueData getPlaqueData(ItemStack stack) {
        return stack.getOrDefault(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(), AlchemyPlaqueData.blank(tier));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getPlaqueData(stack).recorded();
    }

    @Override
    public Component getName(ItemStack stack) {
        AlchemyPlaqueData data = getPlaqueData(stack);
        if (!data.recorded() || data.resultItemId().isBlank()) {
            return Component.translatable(getDescriptionId() + ".blank");
        }
        Item resultItem = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(data.resultItemId()));
        Component resultName = resultItem != Items.AIR
                ? resultItem.getDescription()
                : Component.literal(data.resultItemId());
        return Component.translatable("item.aewcys_alchemy.recipe_plaque.recorded_format",
                super.getName(stack), resultName);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AlchemyPlaqueData data = getPlaqueData(stack);
        PillQualityData.PillTier pillTier = getPillTier();
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_tier." + tier)
                .withStyle(PillItem.tierColor(pillTier)));

        if (!data.recorded()) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_blank_hint")
                    .withStyle(ChatFormatting.GRAY));
            if (tier >= 4) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_explore_only")
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
            return;
        }

        // Recorded recipe ingredients & requirements
        Component flameComp = data.ordinaryFlame() && data.soulFlame()
                ? Component.translatable("tooltip.aewcys_alchemy.flame_dual").withStyle(ChatFormatting.LIGHT_PURPLE)
                : data.soulFlame()
                ? Component.translatable("tooltip.aewcys_alchemy.flame_soul").withStyle(ChatFormatting.AQUA)
                : Component.translatable("tooltip.aewcys_alchemy.flame_ordinary").withStyle(ChatFormatting.GOLD);
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_flame", flameComp)
                .withStyle(ChatFormatting.GRAY));

        PillQualityData.QualityTier recordedFinish = PillQualityData.QualityTier.fromPurity(
                data.recordedPurity(), false, data.recordedPurity() >= PillQualityData.GRAND_TRIBULATION_PURITY);
        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_finish",
                Component.translatable(recordedFinish.translationKey()).withStyle(PillItem.qualityColor(recordedFinish)))
                .withStyle(ChatFormatting.GRAY));

        if (data.triggersTribulation()) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_tribulation_warn")
                    .withStyle(ChatFormatting.RED));
        }

        int totalRecorded = data.ingredientIds().size();
        int splitIdx = data.mainCount() > 0
                ? Math.min(totalRecorded, data.mainCount())
                : totalRecorded;

        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_ingredients_header")
                .withStyle(ChatFormatting.YELLOW));
        for (int i = 0; i < splitIdx; i++) {
            addIngredientLine(tooltip, data.ingredientIds().get(i));
        }
        if (splitIdx < totalRecorded) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_aux_header")
                    .withStyle(ChatFormatting.AQUA));
            for (int i = splitIdx; i < totalRecorded; i++) {
                addIngredientLine(tooltip, data.ingredientIds().get(i));
            }
        }

        tooltip.add(Component.translatable("tooltip.aewcys_alchemy.plaque_mount_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void addIngredientLine(List<Component> tooltip, String itemId) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        Item ing = rl != null ? BuiltInRegistries.ITEM.get(rl) : Items.AIR;
        Component ingName = ing != Items.AIR ? ing.getDescription() : Component.literal(itemId);
        tooltip.add(Component.literal("  • ").append(ingName).withStyle(ChatFormatting.WHITE));
    }
}
