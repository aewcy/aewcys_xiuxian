package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server gameplay actions: toggle meditation, attempt breakthrough, toggle Qi shield / light body.
 */
public record CultivationActionPayload(Action action) implements CustomPacketPayload {
    public enum Action {
        TOGGLE_MEDITATE,
        ATTEMPT_BREAKTHROUGH,
        TOGGLE_QI_SHIELD,
        TOGGLE_LIGHT_BODY,
        TOGGLE_ESCAPE_LIGHT,
        FORCE_EXIT_ESCAPE_LIGHT,
        START_ESCAPE_LIGHT
    }

    public static final Type<CultivationActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "cultivation_action"));

    public static final StreamCodec<ByteBuf, CultivationActionPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CultivationActionPayload decode(ByteBuf buf) {
            int ord = Math.max(0, Math.min(Action.values().length - 1, buf.readInt()));
            return new CultivationActionPayload(Action.values()[ord]);
        }

        @Override
        public void encode(ByteBuf buf, CultivationActionPayload value) {
            buf.writeInt(value.action().ordinal());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(CultivationActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            PlayerCultivationData data = CultivationLogic.getData(player);
            var p = data.progression();
            switch (payload.action()) {
                case TOGGLE_MEDITATE -> player.displayClientMessage(
                        Component.translatable("message.aewcys_immortality.meditate_requires_putuan")
                                .withStyle(ChatFormatting.YELLOW),
                        true
                );
                case ATTEMPT_BREAKTHROUGH -> CultivationLogic.attemptBreakthrough(player);
                case TOGGLE_QI_SHIELD -> {
                    boolean next = !p.qiShieldEnabled();
                    CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                            p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                            p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                            p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                            p.meditating(), next, p.lightBodyEnabled()
                    )));
                }
                case TOGGLE_LIGHT_BODY -> {
                    boolean next = !p.lightBodyEnabled();
                    CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                            p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                            p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                            p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                            p.meditating(), p.qiShieldEnabled(), next
                    )));
                }
                case TOGGLE_ESCAPE_LIGHT -> FlightHandler.toggleEscapeLight(player);
                case FORCE_EXIT_ESCAPE_LIGHT -> FlightHandler.forceExitEscapeLight(player);
                case START_ESCAPE_LIGHT -> FlightHandler.startEscapeLight(player);
            }
        });
    }
}
