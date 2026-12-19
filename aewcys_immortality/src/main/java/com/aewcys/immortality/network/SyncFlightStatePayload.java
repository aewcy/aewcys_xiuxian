package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Lightweight Server-to-Client sync for active flight state (sword item under feet, Escape-Light active,
 * Golden Core endurance ratio) so nearby players/self see accurate sword & trail visuals without tick-by-tick NBT bloat.
 */
public record SyncFlightStatePayload(
        int entityId,
        boolean swordFlying,
        boolean escapeLightActive,
        boolean escapeCharging,
        float goldenCoreEnduranceRatio,
        int dominantElementIndex,
        ItemStack swordStack
) implements CustomPacketPayload {
    public static final Type<SyncFlightStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "sync_flight_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncFlightStatePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncFlightStatePayload decode(RegistryFriendlyByteBuf buf) {
            return new SyncFlightStatePayload(
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readFloat(),
                    buf.readInt(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncFlightStatePayload v) {
            buf.writeInt(v.entityId());
            buf.writeBoolean(v.swordFlying());
            buf.writeBoolean(v.escapeLightActive());
            buf.writeBoolean(v.escapeCharging());
            buf.writeFloat(v.goldenCoreEnduranceRatio());
            buf.writeInt(v.dominantElementIndex());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, v.swordStack() == null ? ItemStack.EMPTY : v.swordStack());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncFlightStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.aewcys.immortality.client.ClientCultivationCache.setFlightState(payload));
    }
}
