package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;

/**
 * Eight cultivation tiers (0 Mortal + 1..7 Immortal progression),
 * directly aligned with the 7 pill ranks in aewcys_alchemy.
 */
public enum CultivationRealm implements StringRepresentable {
    MORTAL(0, "mortal", ChatFormatting.GRAY, 0, 0.0, 0.0, 0.0, 100.0),
    QI_REFINING(1, "qi_refining", ChatFormatting.WHITE, 25, 120.0, 1.0, 0.0, 200.0),
    FOUNDATION(2, "foundation", ChatFormatting.YELLOW, 100, 360.0, 2.5, 12.0, 500.0),
    GOLDEN_CORE(3, "golden_core", ChatFormatting.GREEN, 220, 900.0, 5.5, 22.0, 1200.0),
    NASCENT_SOUL(4, "nascent_soul", ChatFormatting.LIGHT_PURPLE, 450, 2400.0, 12.0, 36.0, 2800.0),
    DEITY_TRANSFORM(5, "deity_transform", ChatFormatting.AQUA, 900, 6000.0, 26.0, 52.0, 6000.0),
    DAO_HARMONY(6, "dao_harmony", ChatFormatting.GOLD, 1800, 14000.0, 55.0, 72.0, 12500.0),
    IMMORTAL(7, "immortal", ChatFormatting.LIGHT_PURPLE, 5000, 32000.0, 120.0, 96.0, 26000.0);

    public static final Codec<CultivationRealm> CODEC = StringRepresentable.fromEnum(CultivationRealm::values);
    public static final StreamCodec<ByteBuf, CultivationRealm> STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> CultivationRealm.values()[Mth.clamp(i, 0, values().length - 1)], CultivationRealm::level);

    private final int level;
    private final String serializedName;
    private final ChatFormatting color;
    private final int lifespanBonusYears;
    private final double baseMaxSpiritEnergy;
    private final double baseSpiritRegenPerSec;
    private final double baseSenseRange;
    private final double baseSubStageXp;

    CultivationRealm(int level, String serializedName, ChatFormatting color, int lifespanBonusYears,
                     double baseMaxSpiritEnergy, double baseSpiritRegenPerSec,
                     double baseSenseRange, double baseSubStageXp) {
        this.level = level;
        this.serializedName = serializedName;
        this.color = color;
        this.lifespanBonusYears = lifespanBonusYears;
        this.baseMaxSpiritEnergy = baseMaxSpiritEnergy;
        this.baseSpiritRegenPerSec = baseSpiritRegenPerSec;
        this.baseSenseRange = baseSenseRange;
        this.baseSubStageXp = baseSubStageXp;
    }

    public int level() {
        return level;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public ChatFormatting color() {
        return color;
    }

    public int lifespanBonusYears() {
        return lifespanBonusYears;
    }

    public double baseMaxSpiritEnergy() {
        return baseMaxSpiritEnergy;
    }

    public double baseSpiritRegenPerSec() {
        return baseSpiritRegenPerSec;
    }

    public double baseSenseRange() {
        return baseSenseRange;
    }

    public double xpRequiredForSubStage(int subStage) {
        int clamped = Mth.clamp(subStage, 0, 3);
        double factor = switch (clamped) {
            case 0 -> 1.0;
            case 1 -> 1.25;
            case 2 -> 1.55;
            default -> 2.0;
        };
        return Math.round(baseSubStageXp * factor);
    }

    public String translationKey() {
        return "realm.aewcys_immortality." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(color);
    }

    public boolean isHighest() {
        return this == IMMORTAL;
    }

    public CultivationRealm next() {
        return fromLevel(Math.min(IMMORTAL.level, this.level + 1));
    }

    public static CultivationRealm fromLevel(int level) {
        int clamped = Mth.clamp(level, 0, IMMORTAL.level);
        return values()[clamped];
    }

    public static Component subStageName(CultivationRealm realm, int subStage) {
        if (realm == MORTAL) {
            return Component.translatable("substage.aewcys_immortality.mortal");
        }
        int clamped = Mth.clamp(subStage, 0, 3);
        String key = switch (clamped) {
            case 0 -> "substage.aewcys_immortality.early";
            case 1 -> "substage.aewcys_immortality.middle";
            case 2 -> "substage.aewcys_immortality.late";
            default -> "substage.aewcys_immortality.peak";
        };
        return Component.translatable(key);
    }
}
