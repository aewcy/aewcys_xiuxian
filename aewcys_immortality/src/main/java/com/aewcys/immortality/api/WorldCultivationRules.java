package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * Per-world server cultivation rules editable live via the OP/Creative-only [\] 天道调律 panel.
 * Synced to all clients on login and whenever saved by an operator.
 */
public record WorldCultivationRules(
        float healthScale,
        float powerScale,
        float spiritScale,
        float realmSuppressionRatio,
        float flightCostScale,
        int pointsPerSubStage,
        int majorBreakthroughPointsScalePct,
        boolean grantQualityBonusPoints,
        float statPointEffectScale,
        boolean fallImmuneAtGoldenCore,
        boolean envResistAtGoldenCore,
        boolean vanillaBossAsQiRefining,
        int deathPenaltyMode
) {
    public static final int DEATH_REINCARNATE = 0; // 一死重修（默认）
    public static final int DEATH_DROP_REALM = 1;  // 跌落一境
    public static final int DEATH_KEEP_ALL = 2;    // 保留修为

    public WorldCultivationRules(
            float healthScale, float powerScale, float spiritScale,
            float realmSuppressionRatio, float flightCostScale,
            int pointsPerSubStage, int majorBreakthroughPointsScalePct,
            boolean grantQualityBonusPoints, float statPointEffectScale,
            boolean fallImmuneAtGoldenCore, boolean envResistAtGoldenCore,
            boolean vanillaBossAsQiRefining
    ) {
        this(healthScale, powerScale, spiritScale, realmSuppressionRatio, flightCostScale,
                pointsPerSubStage, majorBreakthroughPointsScalePct, grantQualityBonusPoints,
                statPointEffectScale, fallImmuneAtGoldenCore, envResistAtGoldenCore,
                vanillaBossAsQiRefining, DEATH_REINCARNATE);
    }

    public static final WorldCultivationRules DEFAULT = new WorldCultivationRules(
            1.0f, 1.0f, 1.0f, 0.50f, 1.0f,
            1, 100, true, 1.0f,
            true, true, true, DEATH_REINCARNATE
    );

    public static final WorldCultivationRules PRESET_RESTRAINED = new WorldCultivationRules(
            0.25f, 0.20f, 1.0f, 0.35f, 1.0f,
            1, 100, true, 0.8f,
            true, true, true, DEATH_REINCARNATE
    );

    public static final WorldCultivationRules PRESET_OVERPOWERED = new WorldCultivationRules(
            2.0f, 2.5f, 1.5f, 0.65f, 0.8f,
            2, 125, true, 1.25f,
            true, true, true, DEATH_REINCARNATE
    );

    public static final Codec<WorldCultivationRules> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.FLOAT.optionalFieldOf("health_scale", 1.0f).forGetter(WorldCultivationRules::healthScale),
            Codec.FLOAT.optionalFieldOf("power_scale", 1.0f).forGetter(WorldCultivationRules::powerScale),
            Codec.FLOAT.optionalFieldOf("spirit_scale", 1.0f).forGetter(WorldCultivationRules::spiritScale),
            Codec.FLOAT.optionalFieldOf("realm_suppression_ratio", 0.50f).forGetter(WorldCultivationRules::realmSuppressionRatio),
            Codec.FLOAT.optionalFieldOf("flight_cost_scale", 1.0f).forGetter(WorldCultivationRules::flightCostScale),
            Codec.INT.optionalFieldOf("points_per_sub_stage", 1).forGetter(WorldCultivationRules::pointsPerSubStage),
            Codec.INT.optionalFieldOf("major_breakthrough_points_scale_pct", 100).forGetter(WorldCultivationRules::majorBreakthroughPointsScalePct),
            Codec.BOOL.optionalFieldOf("grant_quality_bonus_points", true).forGetter(WorldCultivationRules::grantQualityBonusPoints),
            Codec.FLOAT.optionalFieldOf("stat_point_effect_scale", 1.0f).forGetter(WorldCultivationRules::statPointEffectScale),
            Codec.BOOL.optionalFieldOf("fall_immune_at_golden_core", true).forGetter(WorldCultivationRules::fallImmuneAtGoldenCore),
            Codec.BOOL.optionalFieldOf("env_resist_at_golden_core", true).forGetter(WorldCultivationRules::envResistAtGoldenCore),
            Codec.BOOL.optionalFieldOf("vanilla_boss_as_qi_refining", true).forGetter(WorldCultivationRules::vanillaBossAsQiRefining),
            Codec.INT.optionalFieldOf("death_penalty_mode", DEATH_REINCARNATE).forGetter(WorldCultivationRules::deathPenaltyMode)
    ).apply(inst, WorldCultivationRules::new));

    public static final StreamCodec<ByteBuf, WorldCultivationRules> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public WorldCultivationRules decode(ByteBuf buf) {
            return new WorldCultivationRules(
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readFloat(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readInt()
            );
        }

        @Override
        public void encode(ByteBuf buf, WorldCultivationRules v) {
            buf.writeFloat(v.healthScale());
            buf.writeFloat(v.powerScale());
            buf.writeFloat(v.spiritScale());
            buf.writeFloat(v.realmSuppressionRatio());
            buf.writeFloat(v.flightCostScale());
            buf.writeInt(v.pointsPerSubStage());
            buf.writeInt(v.majorBreakthroughPointsScalePct());
            buf.writeBoolean(v.grantQualityBonusPoints());
            buf.writeFloat(v.statPointEffectScale());
            buf.writeBoolean(v.fallImmuneAtGoldenCore());
            buf.writeBoolean(v.envResistAtGoldenCore());
            buf.writeBoolean(v.vanillaBossAsQiRefining());
            buf.writeInt(v.deathPenaltyMode());
        }
    };

    public WorldCultivationRules {
        healthScale = PlayerCultivationData.clampFinite(healthScale, 0.1f, 5.0f, 1.0f);
        powerScale = PlayerCultivationData.clampFinite(powerScale, 0.1f, 5.0f, 1.0f);
        spiritScale = PlayerCultivationData.clampFinite(spiritScale, 0.1f, 5.0f, 1.0f);
        realmSuppressionRatio = PlayerCultivationData.clampFinite(realmSuppressionRatio, 0.0f, 0.90f, 0.50f);
        flightCostScale = PlayerCultivationData.clampFinite(flightCostScale, 0.1f, 5.0f, 1.0f);
        pointsPerSubStage = Mth.clamp(pointsPerSubStage, 0, 5);
        majorBreakthroughPointsScalePct = Mth.clamp(majorBreakthroughPointsScalePct, 0, 300);
        statPointEffectScale = PlayerCultivationData.clampFinite(statPointEffectScale, 0.1f, 3.0f, 1.0f);
        deathPenaltyMode = Mth.clamp(deathPenaltyMode, DEATH_REINCARNATE, DEATH_KEEP_ALL);
    }

    public WorldCultivationRules withDeathPenalty(int mode) {
        return new WorldCultivationRules(healthScale, powerScale, spiritScale, realmSuppressionRatio,
                flightCostScale, pointsPerSubStage, majorBreakthroughPointsScalePct,
                grantQualityBonusPoints, statPointEffectScale,
                fallImmuneAtGoldenCore, envResistAtGoldenCore, vanillaBossAsQiRefining, mode);
    }

    public String deathPenaltyLabel() {
        return deathPenaltyLabel(deathPenaltyMode);
    }

    public static String deathPenaltyLabel(int mode) {
        return switch (Mth.clamp(mode, DEATH_REINCARNATE, DEATH_KEEP_ALL)) {
            case DEATH_DROP_REALM -> "跌落一境";
            case DEATH_KEEP_ALL -> "保留修为";
            default -> "一死重修";
        };
    }

    public int majorBreakthroughPoints(CultivationRealm targetRealm) {
        int base = switch (targetRealm) {
            case QI_REFINING -> 3;
            case FOUNDATION -> 4;
            case GOLDEN_CORE -> 5;
            case NASCENT_SOUL -> 6;
            case DEITY_TRANSFORM -> 7;
            case DAO_HARMONY -> 8;
            case IMMORTAL -> 10;
            default -> 0;
        };
        return Math.max(0, Math.round(base * (majorBreakthroughPointsScalePct / 100.0f)));
    }
}
