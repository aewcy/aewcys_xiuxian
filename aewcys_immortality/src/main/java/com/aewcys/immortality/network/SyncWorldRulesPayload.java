package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.WorldCultivationRules;
import com.aewcys.immortality.client.ClientCultivationCache;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client sync for per-world cultivation balance rules.
 */
public record SyncWorldRulesPayload(WorldCultivationRules rules) implements CustomPacketPayload {
    public static final Type<SyncWorldRulesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "sync_world_rules"));

    public static final StreamCodec<ByteBuf, SyncWorldRulesPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncWorldRulesPayload decode(ByteBuf buf) {
            return new SyncWorldRulesPayload(WorldCultivationRules.STREAM_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, SyncWorldRulesPayload v) {
            WorldCultivationRules.STREAM_CODEC.encode(buf, v.rules());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncWorldRulesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientCultivationCache.setWorldRules(payload.rules()));
    }
}
