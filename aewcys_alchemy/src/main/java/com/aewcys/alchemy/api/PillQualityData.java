package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

import java.util.Optional;

/**
 * Structured pill quality metadata stored via NeoForge Data Components.
 * Decouples:
 * - {@link PillTier}: the 7 recipe/pill/plaque ranks (1 凡 -> 2 黄 -> 3 玄 -> 4 极 -> 5 灵 -> 6 天 -> 7 仙, Immortal supreme)
 * - {@link QualityTier}: the discrete condensed finish quality (废/粗/中/上/精/一纹/二纹/三纹·初/圆/极), quantized
 *   onto canonical purity values on condensed items so identical-quality pills stack cleanly to 64 while preserving
 *   100% backward compatibility with legacy numeric purity saves.
 */
public record PillQualityData(int purity, boolean flawed, boolean grandTribulation, float coldBoost) {
    public static final int MAX_PURITY = 120;
    public static final int MINOR_TRIBULATION_PURITY = 91;  // 91..94 -> 一纹劫丹 (普通雷劫 15s)
    public static final int MEDIUM_TRIBULATION_PURITY = 95; // 95..97 -> 二纹劫丹 (中雷劫 40s)
    public static final int GRAND_TRIBULATION_PURITY = 98;  // 98..120 -> 三纹道丹 (九霄大雷劫 70s)

    public static final int COLD_BOOST_MIN_PURITY = 40;
    public static final int COLD_BOOST_MAX_PURITY = 95;
    public static final float COLD_BOOST_MIN = 1.10f;
    public static final float COLD_BOOST_MAX = 1.80f;
    public static final float COLD_SHIFT_DISCOUNT = 0.80f;

    /**
     * 7-tier Xianxia rank hierarchy for recipes, pills, and recipe plaques (Immortal = Tier 7 highest).
     */
    public enum PillTier {
        MORTAL(1, "tooltip.aewcys_alchemy.tier.mortal", 3, 0),       // 1 阶 凡品
        YELLOW(2, "tooltip.aewcys_alchemy.tier.yellow", 4, -3),      // 2 阶 黄品
        MYSTIC(3, "tooltip.aewcys_alchemy.tier.mystic", 5, -6),      // 3 阶 玄品
        SUPREME(4, "tooltip.aewcys_alchemy.tier.supreme", 6, -10),   // 4 阶 极品
        SPIRIT(5, "tooltip.aewcys_alchemy.tier.spirit", 8, -14),     // 5 阶 灵品
        HEAVEN(6, "tooltip.aewcys_alchemy.tier.heaven", 10, -18),    // 6 阶 天品
        IMMORTAL(7, "tooltip.aewcys_alchemy.tier.immortal", 12, -22);// 7 阶 仙品 (最高)

        private final int level;
        private final String translationKey;
        private final int plaquePurityBonus;
        private final int tierDifficultyPenalty;

        PillTier(int level, String translationKey, int plaquePurityBonus, int tierDifficultyPenalty) {
            this.level = level;
            this.translationKey = translationKey;
            this.plaquePurityBonus = plaquePurityBonus;
            this.tierDifficultyPenalty = tierDifficultyPenalty;
        }

        public int level() {
            return level;
        }

        public String translationKey() {
            return translationKey;
        }

        public int plaquePurityBonus() {
            return plaquePurityBonus;
        }

        public int tierDifficultyPenalty() {
            return tierDifficultyPenalty;
        }

        /**
         * Top two tiers (Heaven 6 / Immortal 7) are reserved for future cultivation-mod special traits.
         */
        public boolean hasReservedTraitTier() {
            return this == HEAVEN || this == IMMORTAL;
        }

        public static PillTier fromLevel(int level) {
            int clamped = Mth.clamp(level, 1, 7);
            for (PillTier t : values()) {
                if (t.level == clamped) {
                    return t;
                }
            }
            return MORTAL;
        }
    }

    /**
     * Discrete finished-pill quality tiers (non-overlapping with PillTier names) with canonical stacking purity.
     */
    public enum QualityTier {
        FLAWED("tooltip.aewcys_alchemy.finish.flawed", 0, 0, 25, 0.50f, 0),
        COARSE("tooltip.aewcys_alchemy.finish.coarse", 40, 26, 49, 0.75f, 0),
        STANDARD("tooltip.aewcys_alchemy.finish.standard", 60, 50, 69, 1.00f, 0),
        FINE("tooltip.aewcys_alchemy.finish.fine", 76, 70, 82, 1.25f, 0),
        REFINED("tooltip.aewcys_alchemy.finish.refined", 86, 83, 90, 1.55f, 0),
        TRIB_ONE("tooltip.aewcys_alchemy.finish.trib_one", 92, 91, 94, 1.90f, 0),
        TRIB_TWO("tooltip.aewcys_alchemy.finish.trib_two", 95, 95, 97, 2.40f, 1),
        DAO_INITIAL("tooltip.aewcys_alchemy.finish.dao_initial", 100, 98, 105, 3.20f, 2),
        DAO_FULL("tooltip.aewcys_alchemy.finish.dao_full", 110, 106, 113, 3.70f, 2),
        DAO_APEX("tooltip.aewcys_alchemy.finish.dao_apex", 120, 114, 120, 4.20f, 2);

        private final String translationKey;
        private final int canonicalPurity;
        private final int minPurity;
        private final int maxPurity;
        private final float baseMultiplier;
        private final int amplifierBoost;

        QualityTier(String translationKey, int canonicalPurity, int minPurity, int maxPurity,
                    float baseMultiplier, int amplifierBoost) {
            this.translationKey = translationKey;
            this.canonicalPurity = canonicalPurity;
            this.minPurity = minPurity;
            this.maxPurity = maxPurity;
            this.baseMultiplier = baseMultiplier;
            this.amplifierBoost = amplifierBoost;
        }

        public String translationKey() {
            return translationKey;
        }

        public int canonicalPurity() {
            return canonicalPurity;
        }

        public int minPurity() {
            return minPurity;
        }

        public int maxPurity() {
            return maxPurity;
        }

        public float baseMultiplier() {
            return baseMultiplier;
        }

        public int amplifierBoost() {
            return amplifierBoost;
        }

        public boolean isDaoTier() {
            return this == DAO_INITIAL || this == DAO_FULL || this == DAO_APEX;
        }

        public boolean isTribulationTier() {
            return this == TRIB_ONE || this == TRIB_TWO || isDaoTier();
        }

        public Optional<QualityTier> nextTier(int cauldronMaxPurity) {
            QualityTier[] all = values();
            int nextIdx = this.ordinal() + 1;
            if (nextIdx >= all.length) {
                return Optional.empty();
            }
            QualityTier candidate = all[nextIdx];
            if (candidate.minPurity > cauldronMaxPurity) {
                return Optional.empty();
            }
            return Optional.of(candidate);
        }

        public static QualityTier fromPurity(int purity, boolean flawed, boolean grandTribulation) {
            if (flawed || purity <= 25) {
                return FLAWED;
            }
            if (purity >= 114) {
                return DAO_APEX;
            }
            if (purity >= 106) {
                return DAO_FULL;
            }
            if (grandTribulation || purity >= GRAND_TRIBULATION_PURITY) {
                return DAO_INITIAL;
            }
            if (purity >= MEDIUM_TRIBULATION_PURITY) {
                return TRIB_TWO;
            }
            if (purity >= MINOR_TRIBULATION_PURITY) {
                return TRIB_ONE;
            }
            if (purity >= 83) {
                return REFINED;
            }
            if (purity >= 70) {
                return FINE;
            }
            if (purity >= 50) {
                return STANDARD;
            }
            return COARSE;
        }
    }

    public static final PillQualityData DEFAULT = new PillQualityData(60, false, false, 1.0f);
    public static final PillQualityData BURNED = new PillQualityData(0, true, false, 1.0f);

    public PillQualityData(int purity, boolean flawed) {
        this(purity, flawed, !flawed && purity >= GRAND_TRIBULATION_PURITY, 1.0f);
    }

    public PillQualityData(int purity, boolean flawed, boolean grandTribulation) {
        this(purity, flawed, grandTribulation, 1.0f);
    }

    public PillQualityData {
        purity = Mth.clamp(purity, 0, MAX_PURITY);
        if (flawed || (coldBoost >= 0.995f && coldBoost <= 1.005f)) {
            coldBoost = 1.0f;
        } else {
            coldBoost = Math.round(Mth.clamp(coldBoost, 0.50f, COLD_BOOST_MAX) * 100.0f) / 100.0f;
        }
    }

    public static final Codec<PillQualityData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("purity").forGetter(PillQualityData::purity),
            Codec.BOOL.fieldOf("flawed").forGetter(PillQualityData::flawed),
            Codec.BOOL.optionalFieldOf("grand_tribulation", false).forGetter(PillQualityData::grandTribulation),
            Codec.FLOAT.optionalFieldOf("cold_boost", 1.0f).forGetter(PillQualityData::coldBoost)
    ).apply(instance, PillQualityData::new));

    public static final StreamCodec<ByteBuf, PillQualityData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PillQualityData::purity,
            ByteBufCodecs.BOOL, PillQualityData::flawed,
            ByteBufCodecs.BOOL, PillQualityData::grandTribulation,
            ByteBufCodecs.FLOAT, PillQualityData::coldBoost,
            PillQualityData::new
    );

    public static float computeColdBoost(int purity) {
        float t = Mth.clamp((purity - COLD_BOOST_MIN_PURITY) / (float) (COLD_BOOST_MAX_PURITY - COLD_BOOST_MIN_PURITY), 0.0f, 1.0f);
        float raw = Mth.lerp(t, COLD_BOOST_MIN, COLD_BOOST_MAX);
        return Math.round(raw * 100.0f) / 100.0f;
    }

    public QualityTier qualityTier() {
        return QualityTier.fromPurity(purity, flawed, grandTribulation);
    }

    /**
     * Quantizes raw internal brewing score onto the discrete canonical purity value for its QualityTier
     * (and snaps coldBoost to the same canonical purity) so finished pills of the same finish tier
     * stack cleanly to 64 in inventories and pill bottles.
     */
    public PillQualityData quantizedForStacking() {
        QualityTier qt = qualityTier();
        if (qt == QualityTier.FLAWED) {
            return BURNED;
        }
        int canon = qt.canonicalPurity();
        boolean dao = qt.isDaoTier();
        float snappedCold = hasColdSpecialization()
                ? computeColdBoost(canon)
                : (hasColdDiscount() ? coldBoost : 1.0f);
        return new PillQualityData(canon, false, dao, snappedCold);
    }

    /**
     * Fractional progress [0.0 .. 1.0] within the current QualityTier toward the next tier, for cauldron HUD display.
     */
    public float progressTowardNextTier(int cauldronMaxPurity) {
        QualityTier qt = qualityTier();
        Optional<QualityTier> next = qt.nextTier(cauldronMaxPurity);
        if (next.isEmpty()) {
            return 1.0f;
        }
        int span = Math.max(1, next.get().minPurity() - qt.minPurity());
        return Mth.clamp((purity - qt.minPurity()) / (float) span, 0.0f, 0.99f);
    }

    public boolean hasColdSpecialization() {
        return !flawed && coldBoost > 1.005f;
    }

    public boolean hasColdDiscount() {
        return !flawed && coldBoost < 0.995f;
    }

    public int amplifierBoost() {
        return flawed ? 0 : qualityTier().amplifierBoost();
    }

    /**
     * Progressive efficacy multiplier across discrete QualityTiers (0.75x .. 4.20x),
     * compounded with Xuanbing coldBoost (or overcooled cold-shift discount) when applicable.
     */
    public float efficacyMultiplier() {
        QualityTier qt = qualityTier();
        if (qt == QualityTier.FLAWED) {
            return qt.baseMultiplier();
        }
        float mult = qt.baseMultiplier();
        if (hasColdSpecialization() || hasColdDiscount()) {
            mult *= coldBoost;
        }
        return mult;
    }

    public String gradeTranslationKey() {
        return qualityTier().translationKey();
    }
}
