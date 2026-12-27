package com.aewcys.immortality.api;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Persistent remaining spirit capacity and remaining absorption count stored on a partially-used Spirit Stone.
 * Pristine untouched stones omit this component so they stack cleanly up to 64 and remain craftable.
 */
public record SpiritStoneData(double remainingSpirit, int remainingUses) {
    public static final Codec<SpiritStoneData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.DOUBLE.fieldOf("remaining_spirit").forGetter(SpiritStoneData::remainingSpirit),
            Codec.INT.fieldOf("remaining_uses").forGetter(SpiritStoneData::remainingUses)
    ).apply(inst, SpiritStoneData::new));

    public static final StreamCodec<ByteBuf, SpiritStoneData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, SpiritStoneData::remainingSpirit,
            ByteBufCodecs.VAR_INT, SpiritStoneData::remainingUses,
            SpiritStoneData::new
    );

    public static SpiritStoneData full(SpiritStoneGrade grade) {
        return new SpiritStoneData(grade.maxSpirit(), grade.maxUses());
    }

    public static SpiritStoneData fromStack(ItemStack stack, SpiritStoneGrade grade) {
        SpiritStoneData data = stack.get(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get());
        if (data == null) {
            return full(grade);
        }
        return data.clamped(grade);
    }

    public SpiritStoneData clamped(SpiritStoneGrade grade) {
        double spirit = Double.isFinite(remainingSpirit) ? Mth.clamp(remainingSpirit, 0.0, grade.maxSpirit()) : 0.0;
        int uses = Mth.clamp(remainingUses, 0, grade.maxUses());
        return new SpiritStoneData(spirit, uses);
    }

    public boolean isPristine(SpiritStoneGrade grade) {
        return remainingUses >= grade.maxUses() && remainingSpirit >= grade.maxSpirit() - 0.01;
    }

    public boolean isExhausted() {
        return remainingUses <= 0 || remainingSpirit <= 0.01;
    }
}
