package com.aewcys.immortality.api;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Rarity;

/**
 * Four reusable cultivation technique manual (功法书) carrier tiers.
 * Concrete techniques will later attach onto these four base carrier items via data components.
 */
public enum GongfaBookGrade {
    LOW(0, "low_grade_gongfa_book", Rarity.COMMON, ChatFormatting.WHITE),
    MID(1, "mid_grade_gongfa_book", Rarity.UNCOMMON, ChatFormatting.YELLOW),
    HIGH(2, "high_grade_gongfa_book", Rarity.RARE, ChatFormatting.AQUA),
    HEAVEN(3, "heaven_grade_gongfa_book", Rarity.EPIC, ChatFormatting.LIGHT_PURPLE);

    private final int tier;
    private final String itemId;
    private final Rarity rarity;
    private final ChatFormatting chatColor;

    GongfaBookGrade(int tier, String itemId, Rarity rarity, ChatFormatting chatColor) {
        this.tier = tier;
        this.itemId = itemId;
        this.rarity = rarity;
        this.chatColor = chatColor;
    }

    public int tier() {
        return tier;
    }

    public String itemId() {
        return itemId;
    }

    public Rarity rarity() {
        return rarity;
    }

    public ChatFormatting chatColor() {
        return chatColor;
    }

    public Component gradeLabel() {
        return Component.translatable("gongfa_grade.aewcys_immortality." + name().toLowerCase())
                .withStyle(chatColor);
    }
}
