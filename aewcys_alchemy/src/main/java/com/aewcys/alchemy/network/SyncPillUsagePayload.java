package com.aewcys.alchemy.network;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.client.ClientPillUsageCache;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client sync packet carrying the player's per-pill consumption cap & top-up history.
 */
public record SyncPillUsagePayload(PillUsageData data) implements CustomPacketPayload {
    public static final Type<SyncPillUsagePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "sync_pill_usage"));

    public static final StreamCodec<ByteBuf, SyncPillUsagePayload> STREAM_CODEC =
            PillUsageData.STREAM_CODEC.map(SyncPillUsagePayload::new, SyncPillUsagePayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncPillUsagePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientPillUsageCache.set(payload.data()));
    }
}
