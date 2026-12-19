package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;

/**
 * Player-selected start mode per lifetime:
 * - UNDECIDED: first join or fresh reincarnation awaiting player choice
 * - NORMAL: player freely chooses aptitude and Spirit Root preset
 * - TRUE_CULTIVATION: Spirit Roots stay hidden until tested with the Spirit Testing Orb
 */
public enum StartMode implements StringRepresentable {
    UNDECIDED(0, "undecided"),
    NORMAL(1, "normal"),
    TRUE_CULTIVATION(2, "true_cultivation");

    public static final Codec<StartMode> CODEC = StringRepresentable.fromEnum(StartMode::values);
    public static final StreamCodec<ByteBuf, StartMode> STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> values()[Mth.clamp(i, 0, values().length - 1)], StartMode::ordinal);

    private final int id;
    private final String serializedName;

    StartMode(int id, String serializedName) {
        this.id = id;
        this.serializedName = serializedName;
    }

    public int id() {
        return id;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
