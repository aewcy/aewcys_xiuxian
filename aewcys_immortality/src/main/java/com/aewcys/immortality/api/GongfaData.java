package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Data component binding a concrete Gongfa manual entry onto one of the four reusable
 * GongfaBookItem carrier tiers so identical manuals stack cleanly up to 64.
 */
public record GongfaData(String gongfaId) {
    public static final GongfaData EMPTY = new GongfaData("");

    public static final Codec<GongfaData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.optionalFieldOf("gongfa_id", "").forGetter(GongfaData::gongfaId)
    ).apply(inst, GongfaData::new));

    public static final StreamCodec<ByteBuf, GongfaData> STREAM_CODEC = ByteBufCodecs.STRING_UTF8
            .map(GongfaData::new, GongfaData::gongfaId);

    public GongfaData {
        gongfaId = gongfaId == null ? "" : gongfaId.trim();
    }

    public boolean isEmpty() {
        return gongfaId.isEmpty();
    }
}
