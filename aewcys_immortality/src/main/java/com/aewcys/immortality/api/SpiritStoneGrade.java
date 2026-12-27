package com.aewcys.immortality.api;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Rarity;
import org.joml.Vector3f;

/**
 * Four classic Xianxia Spirit Stone grades with lossless 9-to-1 / 1-to-9 capacity scaling.
 */
public enum SpiritStoneGrade {
    LOW(
            0,
            "low_grade_spirit_stone",
            40.0,
            5,
            Rarity.COMMON,
            ChatFormatting.GRAY,
            0xB0BCB4,
            new Vector3f(0.69f, 0.75f, 0.71f)
    ),
    MID(
            1,
            "mid_grade_spirit_stone",
            360.0,
            5,
            Rarity.UNCOMMON,
            ChatFormatting.GREEN,
            0x68D2AF,
            new Vector3f(0.41f, 0.85f, 0.69f)
    ),
    HIGH(
            2,
            "high_grade_spirit_stone",
            3240.0,
            5,
            Rarity.RARE,
            ChatFormatting.AQUA,
            0x4BB8F0,
            new Vector3f(0.30f, 0.74f, 0.96f)
    ),
    SUPREME(
            3,
            "supreme_grade_spirit_stone",
            29160.0,
            5,
            Rarity.EPIC,
            ChatFormatting.LIGHT_PURPLE,
            0xE2F4FC,
            new Vector3f(0.88f, 0.96f, 1.00f)
    );

    public static final int DRAIN_DURATION_TICKS = 40; // 2.0 seconds to drain a full stone cleanly

    private final int tier;
    private final String itemId;
    private final double maxSpirit;
    private final int maxUses;
    private final Rarity rarity;
    private final ChatFormatting chatColor;
    private final int barColorRgb;
    private final Vector3f auraRgb;

    SpiritStoneGrade(int tier, String itemId, double maxSpirit, int maxUses,
                     Rarity rarity, ChatFormatting chatColor, int barColorRgb, Vector3f auraRgb) {
        this.tier = tier;
        this.itemId = itemId;
        this.maxSpirit = maxSpirit;
        this.maxUses = maxUses;
        this.rarity = rarity;
        this.chatColor = chatColor;
        this.barColorRgb = barColorRgb;
        this.auraRgb = auraRgb;
    }

    public int tier() {
        return tier;
    }

    public String itemId() {
        return itemId;
    }

    public double maxSpirit() {
        return maxSpirit;
    }

    public int maxUses() {
        return maxUses;
    }

    public Rarity rarity() {
        return rarity;
    }

    public ChatFormatting chatColor() {
        return chatColor;
    }

    public int barColorRgb() {
        return barColorRgb;
    }

    public Vector3f auraRgb() {
        return auraRgb;
    }

    /**
     * Exact spirit points restored per tick at peak channel speed:
     * 1.0 (Low) / 9.0 (Mid) / 81.0 (High) / 729.0 (Supreme).
     */
    public double absorbPerTick() {
        return maxSpirit / (double) DRAIN_DURATION_TICKS;
    }

    /**
     * Effective channel speed at a given hold tick, gently ramping up across ticks 4..8.
     */
    public double absorbRateAtTick(int ticksUsed) {
        if (ticksUsed < 4) {
            return 0.0;
        }
        float ramp = Mth.clamp((ticksUsed - 3) / 5.0f, 0.25f, 1.0f);
        return absorbPerTick() * ramp;
    }

    public MutableComponent displayName() {
        return Component.translatable("item.aewcys_immortality." + itemId).withStyle(chatColor);
    }
}
