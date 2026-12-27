package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.CultivationRealm;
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
 * Client-to-server payload emitted by the Debug Realm Jade screen for creative/admin pill & state testing.
 */
public record DebugActionPayload(
        Op op,
        int arg1,
        int arg2,
        float floatArg,
        List<Integer> roots
) implements CustomPacketPayload {
    public enum Op {
        SET_REALM,
        SET_ROOTS,
        SET_AGE_YEARS,
        ADD_LIFESPAN_YEARS,
        SET_TOXICITY,
        SET_FOUNDATION_STABILITY,
        FILL_XP_AND_SPIRIT,
        TRIGGER_REINCARNATION,
        RESET_TO_UNDECIDED
    }

    public static final Type<DebugActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "debug_action"));

    public static final StreamCodec<ByteBuf, DebugActionPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public DebugActionPayload decode(ByteBuf buf) {
            int ord = Math.max(0, Math.min(Op.values().length - 1, buf.readInt()));
            return new DebugActionPayload(
                    Op.values()[ord],
                    buf.readInt(),
                    buf.readInt(),
                    buf.readFloat(),
                    ByteBufCodecs.INT.apply(ByteBufCodecs.list(5)).decode(buf)
            );
        }

        @Override
        public void encode(ByteBuf buf, DebugActionPayload v) {
            buf.writeInt(v.op().ordinal());
            buf.writeInt(v.arg1());
            buf.writeInt(v.arg2());
            buf.writeFloat(v.floatArg());
            ByteBufCodecs.INT.apply(ByteBufCodecs.list(5)).encode(buf, v.roots());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(DebugActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.isCreative() && !player.hasPermissions(2)) {
                return;
            }
            PlayerCultivationData data = CultivationLogic.getData(player);
            var p = data.progression();
            var lc = data.lifecycle();
            switch (payload.op()) {
                case SET_REALM -> CultivationLogic.debugSetRealm(
                        player,
                        CultivationRealm.fromLevel(payload.arg1()),
                        payload.arg2()
                );
                case SET_ROOTS -> {
                    List<Integer> norm = BodyElement.normalizeToList(BodyElement.toArray(payload.roots()));
                    CultivationLogic.saveAndSync(player, data.withIdentity(new PlayerCultivationData.IdentityState(
                            data.startMode() == StartMode.UNDECIDED ? StartMode.NORMAL : data.startMode(),
                            true, norm, data.aptitude(), data.reincarnationCount(), data.starterItemsGranted()
                    )));
                }
                case SET_AGE_YEARS -> CultivationAPI.debugSetAgeYears(player, payload.arg1());
                case ADD_LIFESPAN_YEARS -> CultivationAPI.addLifespanYears(player, payload.arg1());
                case SET_TOXICITY -> {
                    float safeTox = PlayerCultivationData.clampFinite(payload.floatArg(), 0.0f, 150.0f, p.pillToxicity());
                    CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                            p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                            p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                            safeTox,
                            p.bodyTemper(), p.breakthroughPity(), p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
                    )));
                }
                case SET_FOUNDATION_STABILITY -> {
                    float safeStab = PlayerCultivationData.clampFinite(payload.floatArg(), 0.0f, 150.0f, p.foundationStability());
                    CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                            p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                            safeStab,
                            p.foundationGrade(), p.goldenCoreGrade(),
                            p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                            p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
                    )));
                }
                case FILL_XP_AND_SPIRIT -> {
                    double targetXp = data.realm() == CultivationRealm.MORTAL
                            ? 100.0
                            : data.realm().xpRequiredForSubStage(3);
                    CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                            p.realm(), data.realm() == CultivationRealm.MORTAL ? 0 : 3,
                            targetXp, CultivationLogic.getMaxSpiritEnergy(player),
                            p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                            p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                            p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
                    )));
                }
                case TRIGGER_REINCARNATION -> CultivationLogic.triggerReincarnation(player, false);
                case RESET_TO_UNDECIDED -> {
                    com.aewcys.immortality.item.SpiritStoneItem.abortOrFinalizeSession(player);
                    com.aewcys.immortality.logic.FlightHandler.onPlayerDimensionOrRespawn(player);
                    CultivationLogic.ejectAndClearLoadout(player);
                    CultivationLogic.saveAndSync(player, new PlayerCultivationData(
                            new PlayerCultivationData.IdentityState(
                                    StartMode.UNDECIDED, false, PlayerCultivationData.BALANCED_ROOTS, 100,
                                    data.reincarnationCount(), data.starterItemsGranted()
                            ),
                            PlayerCultivationData.ProgressionState.DEFAULT,
                            new PlayerCultivationData.LifecycleState(
                                    16 * AewcysImmortalityConfig.ticksPerYear(), player.level().getDayTime(),
                                    lc.maxLifespanYears(), 0, 0.0f, false, 0L, -1L
                            )
                    ));
                }
            }
        });
    }
}
