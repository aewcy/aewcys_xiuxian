package com.aewcys.alchemy.recipe;

import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import com.mojang.serialization.Codec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Stateless thermal balance evaluator on the expanded [-25..+25] polarity scale,
 * with [-5..+5] as Neutral/Balanced and per-recipe preferred thermal bands
 * (Strong Cold / Mild Cold / Neutral / Mild Warm / Strong Warm).
 *
 * <p>Counts strictly once per non-empty slot (ignoring {@link ItemStack#getCount()} and without
 * deduplicating by item ID, so occupying multiple slots with the same catalyst stacks its thermal value).
 */
public final class AlchemyThermalEvaluator {
    public static final int MIN_THERMAL = -25;
    public static final int MAX_THERMAL = 25;
    public static final int ORDINARY_FLAME_OFFSET = 6;
    public static final int SOUL_FLAME_OFFSET = -6;
    public static final int FIERCE_HEAT_THRESHOLD = 12;

    public enum ThermalState implements StringRepresentable {
        OVERCOOLED("overcooled", "hud.aewcys_alchemy.thermal.overcooled"),
        COOL("cool", "hud.aewcys_alchemy.thermal.cool"),
        BALANCED("balanced", "hud.aewcys_alchemy.thermal.balanced"),
        WARM("warm", "hud.aewcys_alchemy.thermal.warm"),
        OVERHEATED("overheated", "hud.aewcys_alchemy.thermal.overheated");

        public static final Codec<ThermalState> CODEC = StringRepresentable.fromEnum(ThermalState::values);

        private final String serializedName;
        private final String translationKey;

        ThermalState(String serializedName, String translationKey) {
            this.serializedName = serializedName;
            this.translationKey = translationKey;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }

        public String translationKey() {
            return translationKey;
        }

        public static ThermalState fromNetThermal(int netThermal) {
            if (netThermal <= -16) {
                return OVERCOOLED;
            }
            if (netThermal <= -6) {
                return COOL;
            }
            if (netThermal <= 5) {
                return BALANCED;
            }
            if (netThermal <= 15) {
                return WARM;
            }
            return OVERHEATED;
        }

        public static ThermalState byOrdinal(int ordinal) {
            ThermalState[] values = values();
            if (ordinal < 0 || ordinal >= values.length) {
                return BALANCED;
            }
            return values[ordinal];
        }
    }

    public record ThermalAssessment(int netThermal, ThermalState state, ThermalState preferredState) {
        public static final ThermalAssessment NEUTRAL =
                new ThermalAssessment(0, ThermalState.BALANCED, ThermalState.BALANCED);

        public ThermalAssessment(int netThermal, ThermalState state) {
            this(netThermal, state, ThermalState.BALANCED);
        }

        public int stepDistance() {
            return Math.abs(state.ordinal() - preferredState.ordinal());
        }

        public boolean isIdealMatch() {
            return state == preferredState;
        }

        public boolean isOneStepOff() {
            return stepDistance() == 1;
        }

        public boolean isFatalFailure() {
            return stepDistance() >= 2;
        }

        public int purityBonus() {
            int dist = stepDistance();
            if (dist == 0) {
                return 12;
            }
            if (dist == 1) {
                return -15;
            }
            return -22;
        }

        public int cauldronWear() {
            if (stepDistance() < 2) {
                return 0;
            }
            return state.ordinal() < preferredState.ordinal() ? 15 : 18;
        }

        public boolean isUnstable() {
            return stepDistance() >= 2;
        }
    }

    private AlchemyThermalEvaluator() {
    }

    public static boolean isFierceHeat(int herbThermal) {
        return herbThermal >= FIERCE_HEAT_THRESHOLD;
    }

    public static int flameThermalOffset(boolean ordinaryLit, boolean soulLit) {
        if (ordinaryLit && soulLit) {
            return 0;
        }
        if (ordinaryLit) {
            return ORDINARY_FLAME_OFFSET;
        }
        if (soulLit) {
            return SOUL_FLAME_OFFSET;
        }
        return 0;
    }

    public static ThermalAssessment evaluate(List<ItemStack> slots, boolean ordinaryLit, boolean soulLit) {
        return evaluate(slots, ordinaryLit, soulLit, 0, ThermalState.BALANCED);
    }

    public static ThermalAssessment evaluate(List<ItemStack> slots, boolean ordinaryLit, boolean soulLit, int extraThermalOffset) {
        return evaluate(slots, ordinaryLit, soulLit, extraThermalOffset, ThermalState.BALANCED);
    }

    public static ThermalAssessment evaluate(List<ItemStack> slots, boolean ordinaryLit, boolean soulLit,
                                             int extraThermalOffset, ThermalState preferredState) {
        int herbThermalSum = 0;
        if (slots != null) {
            for (ItemStack stack : slots) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
                if (props != null) {
                    herbThermalSum += props.thermal();
                }
            }
        }
        int rawNet = herbThermalSum + flameThermalOffset(ordinaryLit, soulLit) + extraThermalOffset;
        int clampedNet = Mth.clamp(rawNet, MIN_THERMAL, MAX_THERMAL);
        ThermalState pref = preferredState == null ? ThermalState.BALANCED : preferredState;
        return new ThermalAssessment(clampedNet, ThermalState.fromNetThermal(clampedNet), pref);
    }
}
