package com.aewcys.alchemy.client;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.FiveElement;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.HerbTrait;
import com.aewcys.alchemy.api.KnownHerbsData;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-only anti-JEI herb tooltip renderer:
 * - Unidentified items show only a qualitative flavor hint + unlock guidance.
 * - Identified items show fuzzy qualitative tier, potency band, thermal band (no raw numbers),
 *   plus primary/secondary medicinal traits for deduction-based alchemy.
 * - Century herbs that have been tasted or brewed unlock their exact Century potency & thermal record.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID, value = Dist.CLIENT)
public final class HerbTooltipHandler {
    private HerbTooltipHandler() {
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientKnownHerbsCache.clear();
        ClientPillUsageCache.clear();
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
        if (props == null) {
            return;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!ClientKnownHerbsCache.isKnown(id)) {
            event.getToolTip().add(Component.translatable(props.resolvedHintKey())
                    .withStyle(hintColor(props)));
            boolean edible = stack.getFoodProperties(event.getEntity()) != null;
            String unlockKey = edible
                    ? "tooltip.aewcys_alchemy.herb_unlock_taste_or_cauldron"
                    : "tooltip.aewcys_alchemy.herb_unlock_cauldron_only";
            event.getToolTip().add(Component.translatable(unlockKey)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            return;
        }

        float effectivePotency = props.effectivePotency(stack);
        boolean isCentury = HerbMaturityData.getTier(stack) == HerbMaturityData.Tier.CENTURY;
        boolean centuryKnown = isCentury && ClientKnownHerbsCache.isKnown(KnownHerbsData.centuryKey(id));

        Component tierText = Component.translatable("tooltip.aewcys_alchemy.tier." + Math.max(1, Math.min(7, props.tier())));
        MutableComponent thermalComp = Component.translatable(HerbProperties.fuzzyThermalKey(props.thermal()))
                .withStyle(thermalColor(props.thermal()));

        MutableComponent line;
        if (centuryKnown) {
            int exactPotency = Math.max(1, Math.round(effectivePotency));
            String thermalSign = props.thermal() > 0 ? "+" + props.thermal() : Integer.toString(props.thermal());
            MutableComponent exactPotComp = Component.translatable("tooltip.aewcys_alchemy.herb_century_potency", exactPotency)
                    .withStyle(ChatFormatting.GOLD);
            MutableComponent exactThermalComp = thermalComp.copy()
                    .append(Component.literal(" (" + thermalSign + ")").withStyle(thermalColor(props.thermal())));
            line = Component.translatable("tooltip.aewcys_alchemy.herb_identified_fuzzy",
                            tierText, exactPotComp, exactThermalComp)
                    .withStyle(ChatFormatting.GRAY);
        } else {
            MutableComponent potencyComp = Component.translatable(HerbProperties.fuzzyPotencyKey(effectivePotency))
                    .withStyle(potencyColor(effectivePotency));
            line = Component.translatable("tooltip.aewcys_alchemy.herb_identified_fuzzy",
                            tierText, potencyComp, thermalComp)
                    .withStyle(ChatFormatting.GRAY);
        }

        if (props.element() != FiveElement.NONE) {
            line.append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY))
                    .append(props.element().displayName())
                    .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
        }

        if (props.toxic()) {
            line.append(Component.literal(" "))
                    .append(Component.translatable("tooltip.aewcys_alchemy.herb_badge_toxic")
                            .withStyle(ChatFormatting.RED));
        } else if (props.canBeAux()) {
            line.append(Component.literal(" "))
                    .append(Component.translatable("tooltip.aewcys_alchemy.herb_badge_aux")
                            .withStyle(ChatFormatting.AQUA));
        }
        event.getToolTip().add(line);

        if (props.primaryTrait().isPresent() || props.secondaryTrait().isPresent()) {
            MutableComponent traitLine = Component.empty();
            if (props.primaryTrait().isPresent()) {
                HerbTrait primary = props.primaryTrait().get();
                MutableComponent primaryVal = primary.displayName();
                if (centuryKnown) {
                    primaryVal = primaryVal.copy().append(Component.literal(" " + formatCompact(effectivePotency))
                            .withStyle(ChatFormatting.GOLD));
                }
                traitLine.append(Component.translatable("tooltip.aewcys_alchemy.herb_primary_trait", primaryVal)
                        .withStyle(ChatFormatting.GRAY));
            }
            if (props.secondaryTrait().isPresent()) {
                if (props.primaryTrait().isPresent()) {
                    traitLine.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                }
                HerbTrait secondary = props.secondaryTrait().get();
                MutableComponent secondaryVal = secondary.displayName();
                if (centuryKnown) {
                    secondaryVal = secondaryVal.copy().append(Component.literal(" " + formatCompact(effectivePotency * 0.5f))
                            .withStyle(ChatFormatting.GOLD));
                }
                traitLine.append(Component.translatable("tooltip.aewcys_alchemy.herb_secondary_trait", secondaryVal)
                        .withStyle(ChatFormatting.GRAY));
            }
            event.getToolTip().add(traitLine);
        }

        if (isCentury && !centuryKnown) {
            event.getToolTip().add(Component.translatable("tooltip.aewcys_alchemy.herb_unlock_century")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    private static String formatCompact(float val) {
        if (Math.abs(val - Math.round(val)) < 0.05f) {
            return Integer.toString(Math.round(val));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", val);
    }

    private static ChatFormatting hintColor(HerbProperties props) {
        if (props.toxic()) {
            return ChatFormatting.DARK_RED;
        }
        return thermalColor(props.thermal());
    }

    private static ChatFormatting thermalColor(int thermal) {
        if (thermal <= -15) {
            return ChatFormatting.BLUE;
        }
        if (thermal <= -6) {
            return ChatFormatting.AQUA;
        }
        if (thermal <= 5) {
            return ChatFormatting.GREEN;
        }
        if (thermal <= 14) {
            return ChatFormatting.GOLD;
        }
        return ChatFormatting.RED;
    }

    private static ChatFormatting potencyColor(float effectivePotency) {
        if (effectivePotency < 10.0f) {
            return ChatFormatting.DARK_GRAY;
        }
        if (effectivePotency < 75.0f) {
            return ChatFormatting.WHITE;
        }
        if (effectivePotency < 300.0f) {
            return ChatFormatting.AQUA;
        }
        if (effectivePotency < 1200.0f) {
            return ChatFormatting.LIGHT_PURPLE;
        }
        if (effectivePotency < 5000.0f) {
            return ChatFormatting.GOLD;
        }
        return ChatFormatting.YELLOW;
    }
}
