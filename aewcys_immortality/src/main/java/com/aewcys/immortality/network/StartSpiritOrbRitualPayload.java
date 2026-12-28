package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Server-to-client trigger launching the hands-free Spirit Testing Orb ritual choreography:
 * 15 seconds on first-time Spirit Root awakening, 5 seconds on repeat inspection.
 */
public record StartSpiritOrbRitualPayload(
        boolean newlyTested,
        int durationMs,
        List<Integer> spiritRoots,
        boolean primordial
) implements CustomPacketPayload {
    public static final Type<StartSpiritOrbRitualPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "start_spirit_orb_ritual"));

    public static final StreamCodec<ByteBuf, StartSpiritOrbRitualPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public StartSpiritOrbRitualPayload decode(ByteBuf buf) {
            return new StartSpiritOrbRitualPayload(
                    buf.readBoolean(),
                    buf.readInt(),
                    ByteBufCodecs.INT.apply(ByteBufCodecs.list(5)).decode(buf),
                    buf.readBoolean()
            );
        }

        @Override
        public void encode(ByteBuf buf, StartSpiritOrbRitualPayload v) {
            buf.writeBoolean(v.newlyTested());
            buf.writeInt(v.durationMs());
            ByteBufCodecs.INT.apply(ByteBufCodecs.list(5)).encode(buf, v.spiritRoots());
            buf.writeBoolean(v.primordial());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(StartSpiritOrbRitualPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.startSpiritOrbRitual(
                payload.newlyTested(), payload.durationMs(), payload.spiritRoots(), payload.primordial()));
    }
}
