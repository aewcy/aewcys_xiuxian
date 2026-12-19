package com.aewcys.alchemy.block.entity;

import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.CauldronType;

/**
 * Pure stateless 3-Act Tribulation timeline & escalation math shared by server brewing and client rendering:
 * - MINOR  (91..94 Spirit):   15s (300t)  = 5s rain buildup + 3 single strikes (5-12s) + 3s epilogue
 * - MEDIUM (95..97 Immortal): 40s (800t)  = 12s storm buildup + 8 wave/double-burst strikes + scatter sparks (12-33s) + 7s epilogue
 * - GRAND  (98..120 Heaven):  70s (1400t) = 15s apocalyptic buildup + 18 triple-6 high-wear strikes (15-60s) + 10s golden epilogue
 */
public final class TribulationSchedule {
    public enum TribulationLevel {
        NONE(0, 0, 0, 0, 0, 0.0f, 0.0f),
        MINOR(1, 300, 100, 240, 3, 6.0f, 5.0f),
        MEDIUM(2, 800, 240, 660, 8, 10.0f, 10.0f),
        GRAND(3, 1400, 300, 1200, 18, 16.0f, 20.0f);

        private final int code;
        private final int durationTicks;
        private final int strikeStartTick;
        private final int epilogueStartTick;
        private final int totalStrikes;
        private final float baseEntityDamage;
        private final float vortexDiameter;

        TribulationLevel(int code, int durationTicks, int strikeStartTick, int epilogueStartTick,
                         int totalStrikes, float baseEntityDamage, float vortexDiameter) {
            this.code = code;
            this.durationTicks = durationTicks;
            this.strikeStartTick = strikeStartTick;
            this.epilogueStartTick = epilogueStartTick;
            this.totalStrikes = totalStrikes;
            this.baseEntityDamage = baseEntityDamage;
            this.vortexDiameter = vortexDiameter;
        }

        public int code() {
            return code;
        }

        public int durationTicks() {
            return durationTicks;
        }

        public int strikeStartTick() {
            return strikeStartTick;
        }

        public int epilogueStartTick() {
            return epilogueStartTick;
        }

        public int totalStrikes() {
            return totalStrikes;
        }

        public float baseEntityDamage() {
            return baseEntityDamage;
        }

        public float vortexDiameter() {
            return vortexDiameter;
        }

        public static TribulationLevel byCode(int code) {
            return switch (code) {
                case 1 -> MINOR;
                case 2 -> MEDIUM;
                case 3 -> GRAND;
                default -> NONE;
            };
        }

        public static TribulationLevel fromQuality(PillQualityData quality, CauldronType cauldronType) {
            if (quality == null || quality.flawed()) {
                return NONE;
            }
            int p = quality.purity();
            if (p >= PillQualityData.GRAND_TRIBULATION_PURITY && cauldronType.canTriggerGrandTribulation()) {
                return GRAND;
            }
            if (p >= PillQualityData.MEDIUM_TRIBULATION_PURITY) {
                return MEDIUM;
            }
            if (p >= PillQualityData.MINOR_TRIBULATION_PURITY) {
                return MINOR;
            }
            return NONE;
        }
    }

    private static final int[] MINOR_OFFSETS = {115, 170, 225};
    private static final int[] MEDIUM_OFFSETS = {250, 310, 370, 430, 500, 530, 600, 630};
    private static final int[] GRAND_OFFSETS = {
            // Wave 1 (6 tempering bolts, every 2.5s = 50t)
            310, 360, 410, 460, 510, 560,
            // Wave 2 (6 fierce black-core bolts, every 2.4s = 48t)
            610, 658, 706, 754, 802, 850,
            // Wave 3 (5 apocalyptic bolts every 2.3s = 46t + 18th climax bolt after 3.5s charge)
            898, 944, 990, 1036, 1082, 1152
    };

    private TribulationSchedule() {
    }

    /**
     * Ensures short brews expand to fit the full 15s/40s/70s 3-act tribulation, while long large-batch brews
     * retain their full duration and run the tribulation at the final 15s/40s/70s climax window.
     */
    public static int adjustBrewTargetTicks(int baseBatchTicks, TribulationLevel level) {
        if (level == TribulationLevel.NONE) {
            return Math.max(1, baseBatchTicks);
        }
        return Math.max(baseBatchTicks, level.durationTicks());
    }

    public static int windowStartTick(int brewTargetTicks, TribulationLevel level) {
        if (level == TribulationLevel.NONE) {
            return brewTargetTicks;
        }
        return Math.max(0, brewTargetTicks - level.durationTicks());
    }

    public static int strikeTickFor(int brewTargetTicks, TribulationLevel level, int strikeIndex0Based) {
        int[] offsets = switch (level) {
            case MINOR -> MINOR_OFFSETS;
            case MEDIUM -> MEDIUM_OFFSETS;
            case GRAND -> GRAND_OFFSETS;
            case NONE -> null;
        };
        if (offsets == null || strikeIndex0Based < 0 || strikeIndex0Based >= offsets.length) {
            return -1;
        }
        return windowStartTick(brewTargetTicks, level) + offsets[strikeIndex0Based];
    }

    /**
     * Structural cauldron wear per strike before vanilla rod / canopy / aux / strategy multipliers.
     * For GRAND (18 strikes), escalates 62 -> 72 -> 78..84 -> climax 84..90 so every bolt leaves
     * the 100-HP Jiuxiao Cauldron critically wounded (10-38 HP), demanding relentless active repair.
     */
    public static int baseStructuralWearFor(TribulationLevel level, int strikeIndex0Based, int purity) {
        return switch (level) {
            case NONE -> 0;
            case MINOR -> 14;
            case MEDIUM -> strikeIndex0Based < 4 ? 20 : 24;
            case GRAND -> {
                int overCap = Math.min(6, Math.max(0, (purity - 100) / 3));
                if (strikeIndex0Based < 6) {
                    yield 62;
                }
                if (strikeIndex0Based < 12) {
                    yield 72;
                }
                if (strikeIndex0Based < 17) {
                    yield 78 + overCap;
                }
                yield 84 + overCap; // 18th climax bolt: leaves 10..16 HP from full 100!
            }
        };
    }

    /**
     * Entity AoE lightning damage per strike.
     */
    public static float baseEntityDamageFor(TribulationLevel level, int strikeIndex0Based) {
        return switch (level) {
            case NONE -> 0.0f;
            case MINOR -> 6.0f;
            case MEDIUM -> strikeIndex0Based < 4 ? 9.0f : 11.5f;
            case GRAND -> strikeIndex0Based < 6 ? 12.0f : (strikeIndex0Based < 12 ? 15.0f : 18.0f);
        };
    }
}
