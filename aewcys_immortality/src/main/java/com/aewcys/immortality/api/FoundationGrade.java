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
 * Foundation Establishment tier achieved when crossing from Qi Refining into Foundation Establishment:
 * Mortal Dao (人道筑基) -> Earth Dao (地道筑基) -> Heaven Dao (天道筑基).
 */
public enum FoundationGrade implements StringRepresentable {
    NONE(0, "none", ChatFormatting.GRAY, 1.0f, 1.0f),
    MORTAL_DAO(1, "mortal_dao", ChatFormatting.WHITE, 1.05f, 1.0f),
    EARTH_DAO(2, "earth_dao", ChatFormatting.AQUA, 1.25f, 1.12f),
    HEAVEN_DAO(3, "heaven_dao", ChatFormatting.GOLD, 1.55f, 1.25f);

    public static final Codec<FoundationGrade> CODEC = StringRepresentable.fromEnum(FoundationGrade::values);
    public static final StreamCodec<ByteBuf, FoundationGrade> STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> values()[Mth.clamp(i, 0, values().length - 1)], FoundationGrade::level);

    private final int level;
    private final String serializedName;
    private final ChatFormatting color;
    private final float spiritCapMultiplier;
    private final float cultivationBonusMultiplier;

    FoundationGrade(int level, String serializedName, ChatFormatting color,
                    float spiritCapMultiplier, float cultivationBonusMultiplier) {
        this.level = level;
        this.serializedName = serializedName;
        this.color = color;
        this.spiritCapMultiplier = spiritCapMultiplier;
        this.cultivationBonusMultiplier = cultivationBonusMultiplier;
    }

    public int level() {
        return level;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public float spiritCapMultiplier() {
        return spiritCapMultiplier;
    }

    public float cultivationBonusMultiplier() {
        return cultivationBonusMultiplier;
    }

    public MutableComponent displayName() {
        return Component.translatable("foundation_grade.aewcys_immortality." + serializedName).withStyle(color);
    }
}
