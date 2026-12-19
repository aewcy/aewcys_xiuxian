package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.logic.CultivationLogic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Client-to-server selection of opening mode (Normal with custom/preset roots & aptitude vs True Cultivation).
 */
public record SelectStartModePayload(StartMode mode, List<Integer> roots, int aptitude) implements CustomPacketPayload {
    public static final Type<SelectStartModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "select_start_mode"));

    public static final StreamCodec<ByteBuf, SelectStartModePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SelectStartModePayload decode(ByteBuf buf) {
            return new SelectStartModePayload(
                    StartMode.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.INT.apply(ByteBufCodecs.list()).decode(buf),
                    buf.readInt()
            );
        }

        @Override
        public void encode(ByteBuf buf, SelectStartModePayload value) {
            StartMode.STREAM_CODEC.encode(buf, value.mode());
            ByteBufCodecs.INT.apply(ByteBufCodecs.list()).encode(buf, value.roots());
            buf.writeInt(value.aptitude());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(SelectStartModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            PlayerCultivationData current = CultivationLogic.getData(player);
            if (current.startMode() != StartMode.UNDECIDED && !player.isCreative()) {
                return;
            }
            if (payload.mode() == StartMode.NORMAL) {
                CultivationLogic.selectNormalMode(player, BodyElement.toArray(payload.roots()), payload.aptitude());
            } else if (payload.mode() == StartMode.TRUE_CULTIVATION) {
                CultivationLogic.selectTrueCultivationMode(player);
            }
        });
    }
}
