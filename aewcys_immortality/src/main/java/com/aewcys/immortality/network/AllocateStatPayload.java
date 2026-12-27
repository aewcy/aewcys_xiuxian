package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.logic.CultivationLogic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to invest unspent five-stat cultivation points.
 * Strictly validated server-side against remaining unspentPoints.
 */
public record AllocateStatPayload(int statIndex, int amount) implements CustomPacketPayload {
    public static final Type<AllocateStatPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "allocate_stat"));

    public static final StreamCodec<ByteBuf, AllocateStatPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public AllocateStatPayload decode(ByteBuf buf) {
            return new AllocateStatPayload(buf.readInt(), buf.readInt());
        }

        @Override
        public void encode(ByteBuf buf, AllocateStatPayload v) {
            buf.writeInt(v.statIndex());
            buf.writeInt(v.amount());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(AllocateStatPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (payload.statIndex() < 0 || payload.statIndex() >= 5 || payload.amount() <= 0 || payload.amount() > 50) {
                return;
            }
            PlayerCultivationData data = CultivationLogic.getData(player);
            if (!data.canCultivate() || data.realm().level() < 1) {
                return;
            }
            PlayerCultivationData.StatsState updatedStats = data.stats().allocate(payload.statIndex(), payload.amount());
            if (!updatedStats.equals(data.stats())) {
                CultivationLogic.saveAndSync(player, data.withStats(updatedStats));
            }
        });
    }
}
