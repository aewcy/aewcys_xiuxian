package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server payload adjusting per-player extensible attribute tuning ratios
 * (cruise speed, Escape-Light speed via panel or scroll wheel, and reserved combat/mining ratios).
 */
public record UpdateTuningPayload(StatKey statKey, float scale, boolean quietScroll) implements CustomPacketPayload {
    public enum StatKey {
        CRUISE_FLIGHT_SCALE,
        ESCAPE_FLIGHT_SCALE,
        ATTACK_POWER_SCALE,
        MINING_SPEED_SCALE
    }

    public static final Type<UpdateTuningPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "update_tuning"));

    public static final StreamCodec<ByteBuf, UpdateTuningPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public UpdateTuningPayload decode(ByteBuf buf) {
            int ord = Math.max(0, Math.min(StatKey.values().length - 1, buf.readInt()));
            return new UpdateTuningPayload(StatKey.values()[ord], buf.readFloat(), buf.readBoolean());
        }

        @Override
        public void encode(ByteBuf buf, UpdateTuningPayload v) {
            buf.writeInt(v.statKey().ordinal());
            buf.writeFloat(v.scale());
            buf.writeBoolean(v.quietScroll());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(UpdateTuningPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !Float.isFinite(payload.scale())) {
                return;
            }
            PlayerCultivationData data = CultivationLogic.getData(player);
            int realm = data.realm().level();
            if (payload.statKey() == StatKey.CRUISE_FLIGHT_SCALE && realm < 3) {
                return;
            }
            if (payload.statKey() == StatKey.ESCAPE_FLIGHT_SCALE && realm < 4) {
                return;
            }
            if ((payload.statKey() == StatKey.ATTACK_POWER_SCALE || payload.statKey() == StatKey.MINING_SPEED_SCALE) && realm < 2) {
                return;
            }
            PlayerCultivationData.TuningState t = data.tuning();
            PlayerCultivationData.TuningState nextTuning = switch (payload.statKey()) {
                case CRUISE_FLIGHT_SCALE -> t.withCruiseFlightScale(payload.scale());
                case ESCAPE_FLIGHT_SCALE -> t.withEscapeFlightScale(payload.scale());
                case ATTACK_POWER_SCALE -> t.withAttackPowerScale(payload.scale());
                case MINING_SPEED_SCALE -> t.withMiningSpeedScale(payload.scale());
            };
            if (!nextTuning.equals(t)) {
                PlayerCultivationData updated = data.withTuning(nextTuning);
                if (payload.quietScroll()) {
                    // During rapid in-flight mouse scroll, avoid heavy chat feedback and resync cleanly
                    player.setData(AewcysImmortalityRegistries.CULTIVATION_DATA.get(), updated);
                    AewcysImmortalityNetwork.syncCultivationData(player);
                } else {
                    CultivationLogic.saveAndSync(player, updated);
                }
            }
        });
    }
}
