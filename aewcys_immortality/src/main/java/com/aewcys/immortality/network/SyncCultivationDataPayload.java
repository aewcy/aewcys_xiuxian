package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client sync packet carrying PlayerCultivationData.
 */
public record SyncCultivationDataPayload(PlayerCultivationData data) implements CustomPacketPayload {
    public static final Type<SyncCultivationDataPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "sync_cultivation"));

    public static final StreamCodec<ByteBuf, SyncCultivationDataPayload> STREAM_CODEC =
            PlayerCultivationData.STREAM_CODEC.map(SyncCultivationDataPayload::new, SyncCultivationDataPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncCultivationDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.applyClientCultivationSync(payload.data()));
    }
}
