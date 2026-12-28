package com.aewcys.immortality.api;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * Five Elements (金/木/水/火/土) matching the index order of aewcys_alchemy's FiveElement
 * (0=Metal, 1=Wood, 2=Water, 3=Fire, 4=Earth) and 1000-point Spirit Root normalization.
 */
public enum BodyElement {
    METAL(0, "metal", ChatFormatting.YELLOW),
    WOOD(1, "wood", ChatFormatting.GREEN),
    WATER(2, "water", ChatFormatting.AQUA),
    FIRE(3, "fire", ChatFormatting.RED),
    EARTH(4, "earth", ChatFormatting.GOLD);

    public static final int EFFECTIVE_ROOT_THRESHOLD = 100;
    public static final int PRIMORDIAL_MIN = 180;
    public static final int PRIMORDIAL_MAX = 220;

    private final int index;
    private final String serializedName;
    private final ChatFormatting color;

    BodyElement(int index, String serializedName, ChatFormatting color) {
        this.index = index;
        this.serializedName = serializedName;
        this.color = color;
    }

    public int index() {
        return index;
    }

    public String serializedName() {
        return serializedName;
    }

    public ChatFormatting color() {
        return color;
    }

    public MutableComponent displayName() {
        return Component.translatable("element.aewcys_immortality." + serializedName).withStyle(color);
    }

    public static BodyElement fromIndex(int index) {
        for (BodyElement e : values()) {
            if (e.index == index) {
                return e;
            }
        }
        return METAL;
    }

    public static BodyElement byName(String name) {
        if (name == null) {
            return null;
        }
        for (BodyElement e : values()) {
            if (e.serializedName.equalsIgnoreCase(name)) {
                return e;
            }
        }
        return null;
    }

    public enum RootGrade {
        PRIMORDIAL("root_grade.aewcys_immortality.primordial", ChatFormatting.LIGHT_PURPLE, 1.80f, 0.0f),
        HEAVENLY_SINGLE("root_grade.aewcys_immortality.heavenly_single", ChatFormatting.GOLD, 1.60f, 0.0f),
        DUAL("root_grade.aewcys_immortality.dual", ChatFormatting.AQUA, 1.15f, 0.03f),
        TRIPLE("root_grade.aewcys_immortality.triple", ChatFormatting.GREEN, 0.82f, 0.06f),
        QUAD("root_grade.aewcys_immortality.quad", ChatFormatting.WHITE, 0.58f, 0.10f),
        FIVE_MUDDLED("root_grade.aewcys_immortality.five_muddled", ChatFormatting.GRAY, 0.40f, 0.15f);

        private final String translationKey;
        private final ChatFormatting color;
        private final float cultivationMultiplier;
        private final float breakthroughPenalty;

        RootGrade(String translationKey, ChatFormatting color, float cultivationMultiplier, float breakthroughPenalty) {
            this.translationKey = translationKey;
            this.color = color;
            this.cultivationMultiplier = cultivationMultiplier;
            this.breakthroughPenalty = breakthroughPenalty;
        }

        public MutableComponent displayName() {
            return Component.translatable(translationKey).withStyle(color);
        }

        public float cultivationMultiplier() {
            return cultivationMultiplier;
        }

        public float breakthroughPenalty() {
            return breakthroughPenalty;
        }
    }

    public record RootClassification(RootGrade grade, int effectiveCount, BodyElement dominant, boolean primordial) {
    }

    public static int[] normalize1000(int[] raw5) {
        int[] out = new int[5];
        if (raw5 == null || raw5.length != 5) {
            return new int[]{200, 200, 200, 200, 200};
        }
        long total = 0L;
        int maxIdx = 0;
        long maxVal = 0L;
        for (int i = 0; i < 5; i++) {
            long val = Math.max(0L, raw5[i]);
            total += val;
            if (val > maxVal) {
                maxVal = val;
                maxIdx = i;
            }
        }
        if (total <= 0L) {
            return new int[]{200, 200, 200, 200, 200};
        }
        int sum = 0;
        for (int i = 0; i < 5; i++) {
            out[i] = (int) Math.round((Math.max(0L, raw5[i]) * 1000.0) / total);
            sum += out[i];
        }
        out[maxIdx] = Math.max(0, out[maxIdx] + (1000 - sum));
        return out;
    }

    public static List<Integer> normalizeToList(int[] raw5) {
        int[] norm = normalize1000(raw5);
        return List.of(norm[0], norm[1], norm[2], norm[3], norm[4]);
    }

    public static int[] toArray(List<Integer> list) {
        int[] arr = new int[]{200, 200, 200, 200, 200};
        if (list != null && list.size() == 5) {
            for (int i = 0; i < 5; i++) {
                Integer v = list.get(i);
                arr[i] = v == null ? 0 : Math.max(0, v);
            }
        }
        return normalize1000(arr);
    }

    /**
     * Exact 1000-point Spirit Root boost formula matching aewcys_alchemy's FiveElement.applySpiritRootBoost1000.
     */
    public static int[] applySpiritRootBoost1000(int[] current5, int targetIndex, int delta) {
        int[] base = normalize1000(current5);
        long added = Math.max(0L, Math.min(100_000L, delta));
        if (added == 0L || targetIndex < 0 || targetIndex >= 5) {
            return base;
        }
        long denom = 1000L + added;
        int[] out = new int[5];
        int sum = 0;
        for (int i = 0; i < 5; i++) {
            long num = base[i] + (i == targetIndex ? added : 0L);
            out[i] = (int) Math.round((num * 1000.0) / denom);
            sum += out[i];
        }
        out[targetIndex] = Math.max(0, out[targetIndex] + (1000 - sum));
        return out;
    }

    /**
     * Reduces the weakest non-dominant positive element by {@code reduction} and renormalizes to 1000,
     * implementing spirit-root purification pills (星陨净脉丹 / 太虚洗灵丹).
     */
    public static int[] purifyWeakestRoot1000(int[] current5, int reduction) {
        int[] base = normalize1000(current5);
        int domIdx = 0;
        for (int i = 1; i < 5; i++) {
            if (base[i] > base[domIdx]) {
                domIdx = i;
            }
        }
        int weakestIdx = -1;
        int weakestVal = Integer.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            if (i != domIdx && base[i] > 0 && base[i] < weakestVal) {
                weakestVal = base[i];
                weakestIdx = i;
            }
        }
        if (weakestIdx < 0) {
            return base;
        }
        int[] adjusted = base.clone();
        adjusted[weakestIdx] = Math.max(0, adjusted[weakestIdx] - Math.max(1, reduction));
        return normalize1000(adjusted);
    }

    public static RootClassification classify(List<Integer> weights) {
        int[] arr = toArray(weights);
        boolean primordial = true;
        int effective = 0;
        int domIdx = 0;
        for (int i = 0; i < 5; i++) {
            if (arr[i] < PRIMORDIAL_MIN || arr[i] > PRIMORDIAL_MAX) {
                primordial = false;
            }
            if (arr[i] >= EFFECTIVE_ROOT_THRESHOLD) {
                effective++;
            }
            if (arr[i] > arr[domIdx]) {
                domIdx = i;
            }
        }
        RootGrade grade;
        if (primordial) {
            grade = RootGrade.PRIMORDIAL;
        } else {
            grade = switch (effective) {
                case 1 -> RootGrade.HEAVENLY_SINGLE;
                case 2 -> RootGrade.DUAL;
                case 3 -> RootGrade.TRIPLE;
                case 4 -> RootGrade.QUAD;
                default -> RootGrade.FIVE_MUDDLED;
            };
        }
        return new RootClassification(grade, effective, fromIndex(domIdx), primordial);
    }
}
