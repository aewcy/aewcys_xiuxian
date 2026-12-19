package com.aewcys.alchemy.network;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.client.ClientKnownHerbsCache;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Set;

/**
 * Server-to-client sync packet carrying the player's identified herb item IDs.
 */
public record SyncKnownHerbsPayload(List<ResourceLocation> knownIds) implements CustomPacketPayload {
    public static final Type<SyncKnownHerbsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "sync_known_herbs"));

    public static final StreamCodec<ByteBuf, SyncKnownHerbsPayload> STREAM_CODEC =
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list())
                    .map(SyncKnownHerbsPayload::new, SyncKnownHerbsPayload::knownIds);

    public static SyncKnownHerbsPayload of(Set<ResourceLocation> ids) {
        return new SyncKnownHerbsPayload(List.copyOf(ids));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncKnownHerbsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientKnownHerbsCache.replaceAll(payload.knownIds()));
    }
}
