package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;

/**
 * Five Elements (五行: 金/木/水/火/土) plus Primordial Harmony (混元) and None (无),
 * powering herb/pill elemental identity, 1000-point Spirit Root nourishment pills,
 * and positive Five-Element generating-cycle (+3 purity) alchemy resonance.
 */
public enum FiveElement implements StringRepresentable {
    METAL("metal", ChatFormatting.YELLOW),
    WOOD("wood", ChatFormatting.GREEN),
    WATER("water", ChatFormatting.AQUA),
    FIRE("fire", ChatFormatting.RED),
    EARTH("earth", ChatFormatting.GOLD),
    PRIMORDIAL("primordial", ChatFormatting.LIGHT_PURPLE),
    NONE("none", ChatFormatting.GRAY);

    public static final Codec<FiveElement> CODEC = StringRepresentable.fromEnum(FiveElement::values);

    private final String serializedName;
    private final ChatFormatting color;

    FiveElement(String serializedName, ChatFormatting color) {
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
        return "tooltip.aewcys_alchemy.element." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(color);
    }

    public boolean isConcreteElement() {
        return this == METAL || this == WOOD || this == WATER || this == FIRE || this == EARTH;
    }

    /**
     * Five-Element generating cycle (五行相生):
     * 木生火 -> 火生土 -> 土生金 -> 金生水 -> 水生木.
     */
    public boolean generates(FiveElement target) {
        if (target == null || target == NONE) {
            return false;
        }
        return switch (this) {
            case WOOD -> target == FIRE;
            case FIRE -> target == EARTH;
            case EARTH -> target == METAL;
            case METAL -> target == WATER;
            case WATER -> target == WOOD;
            case PRIMORDIAL -> target.isConcreteElement() || target == PRIMORDIAL;
            case NONE -> false;
        };
    }

    /**
     * Returns true if {@code this} element matches or generates {@code target}
     * (either identical element, generating element, or Primordial Harmony).
     */
    public boolean resonatesWith(FiveElement target) {
        if (this == NONE || target == null || target == NONE) {
            return false;
        }
        if (this == PRIMORDIAL || target == PRIMORDIAL) {
            return true;
        }
        return this == target || this.generates(target);
    }

    /**
     * Computes updated 1000-point Spirit Root weights after adding {@code delta} weight points
     * to {@code targetIndex} (0..4 for Metal/Wood/Water/Fire/Earth) and re-normalizing to sum == 1000.
     */
    public static int[] applySpiritRootBoost1000(int[] current5, int targetIndex, int delta) {
        int[] out = new int[5];
        if (current5 == null || current5.length != 5) {
            return new int[]{200, 200, 200, 200, 200};
        }
        int total = 0;
        for (int i = 0; i < 5; i++) {
            total += Math.max(0, current5[i]);
        }
        if (total <= 0) {
            total = 1000;
            current5 = new int[]{200, 200, 200, 200, 200};
        }
        int added = Math.max(0, delta);
        int denom = total + added;
        int sum = 0;
        for (int i = 0; i < 5; i++) {
            int num = Math.max(0, current5[i]) + (i == targetIndex ? added : 0);
            out[i] = Math.round((num * 1000.0f) / denom);
            sum += out[i];
        }
        if (targetIndex >= 0 && targetIndex < 5) {
            out[targetIndex] = Math.max(0, out[targetIndex] + (1000 - sum));
        }
        return out;
    }

    public static FiveElement byName(String name) {
        if (name == null || name.isBlank()) {
            return NONE;
        }
        for (FiveElement e : values()) {
            if (e.serializedName.equals(name)) {
                return e;
            }
        }
        return NONE;
    }
}
