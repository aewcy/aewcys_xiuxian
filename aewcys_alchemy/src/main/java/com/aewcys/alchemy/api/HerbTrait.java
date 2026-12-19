package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;

/**
 * The 14 canonical Xianxia herb medicinal traits anchored to the 12 cultivation dimensions
 * for deduction-based alchemy (primary trait = 100% effective potency, secondary trait = 50%).
 */
public enum HerbTrait implements StringRepresentable {
    VITALITY("vitality", ChatFormatting.RED),
    SPIRIT("spirit", ChatFormatting.AQUA),
    FORTIFY("fortify", ChatFormatting.GOLD),
    SHARP("sharp", ChatFormatting.DARK_RED),
    ARCANE("arcane", ChatFormatting.LIGHT_PURPLE),
    SWIFT("swift", ChatFormatting.GREEN),
    CULTIVATION("cultivation", ChatFormatting.YELLOW),
    BREAKTHROUGH("breakthrough", ChatFormatting.DARK_PURPLE),
    INSIGHT("insight", ChatFormatting.BLUE),
    SERENITY("serenity", ChatFormatting.DARK_AQUA),
    PURIFY("purify", ChatFormatting.WHITE),
    LONGEVITY("longevity", ChatFormatting.DARK_GREEN),
    MARROW("marrow", ChatFormatting.LIGHT_PURPLE),
    HEAVEN_SEIZE("heaven_seize", ChatFormatting.GOLD);

    public static final Codec<HerbTrait> CODEC = StringRepresentable.fromEnum(HerbTrait::values);

    private final String serializedName;
    private final ChatFormatting color;

    HerbTrait(String serializedName, ChatFormatting color) {
        this.serializedName = serializedName;
        this.color = color;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public ChatFormatting color() {
        return color;
    }

    public String translationKey() {
        return "tooltip.aewcys_alchemy.trait." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(color);
    }

    public static HerbTrait byName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (HerbTrait trait : values()) {
            if (trait.serializedName.equals(name)) {
                return trait;
            }
        }
        return null;
    }
}
