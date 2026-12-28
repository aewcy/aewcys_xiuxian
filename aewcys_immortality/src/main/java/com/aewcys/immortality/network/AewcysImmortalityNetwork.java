package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.logic.CultivationLogic;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers client-server network payloads for aewcys_immortality.
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID)
public final class AewcysImmortalityNetwork {
    private AewcysImmortalityNetwork() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                SyncCultivationDataPayload.TYPE,
                SyncCultivationDataPayload.STREAM_CODEC,
                SyncCultivationDataPayload::handleClient
        );
        registrar.playToServer(
                SelectStartModePayload.TYPE,
                SelectStartModePayload.STREAM_CODEC,
                SelectStartModePayload::handleServer
        );
        registrar.playToServer(
                CultivationActionPayload.TYPE,
                CultivationActionPayload.STREAM_CODEC,
                CultivationActionPayload::handleServer
        );
        registrar.playToServer(
                DebugActionPayload.TYPE,
                DebugActionPayload.STREAM_CODEC,
                DebugActionPayload::handleServer
        );
        registrar.playToServer(
                OpenCultivationMenuPayload.TYPE,
                OpenCultivationMenuPayload.STREAM_CODEC,
                OpenCultivationMenuPayload::handleServer
        );
        registrar.playToClient(
                SyncFlightStatePayload.TYPE,
                SyncFlightStatePayload.STREAM_CODEC,
                SyncFlightStatePayload::handleClient
        );
        registrar.playToClient(
                SyncLoadoutPayload.TYPE,
                SyncLoadoutPayload.STREAM_CODEC,
                SyncLoadoutPayload::handleClient
        );
        registrar.playToClient(
                StartSpiritOrbRitualPayload.TYPE,
                StartSpiritOrbRitualPayload.STREAM_CODEC,
                StartSpiritOrbRitualPayload::handleClient
        );
        registrar.playToServer(
                EquipLoadoutPayload.TYPE,
                EquipLoadoutPayload.STREAM_CODEC,
                EquipLoadoutPayload::handleServer
        );
        registrar.playToServer(
                EquipGongfaPayload.TYPE,
                EquipGongfaPayload.STREAM_CODEC,
                EquipGongfaPayload::handleServer
        );
        registrar.playToServer(
                UpdateTuningPayload.TYPE,
                UpdateTuningPayload.STREAM_CODEC,
                UpdateTuningPayload::handleServer
        );
        registrar.playToServer(
                AllocateStatPayload.TYPE,
                AllocateStatPayload.STREAM_CODEC,
                AllocateStatPayload::handleServer
        );
        registrar.playToClient(
                SyncWorldRulesPayload.TYPE,
                SyncWorldRulesPayload.STREAM_CODEC,
                SyncWorldRulesPayload::handleClient
        );
        registrar.playToServer(
                UpdateWorldRulesPayload.TYPE,
                UpdateWorldRulesPayload.STREAM_CODEC,
                UpdateWorldRulesPayload::handleServer
        );
    }

    public static void syncWorldRules(ServerPlayer player, com.aewcys.immortality.api.WorldCultivationRules rules) {
        if (player == null || player.connection == null
                || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(SyncWorldRulesPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new SyncWorldRulesPayload(rules));
    }

    public static void syncCultivationData(ServerPlayer player) {
        if (player == null || player.connection == null
                || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(SyncCultivationDataPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new SyncCultivationDataPayload(CultivationLogic.getData(player)));
    }

    public static void syncLoadout(ServerPlayer player) {
        if (player == null || player.connection == null
                || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(SyncLoadoutPayload.TYPE)) {
            return;
        }
        var loadout = player.getData(com.aewcys.immortality.registry.AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
        PacketDistributor.sendToPlayer(player, new SyncLoadoutPayload(loadout));
    }

    public static void sendSpiritOrbRitual(ServerPlayer player, StartSpiritOrbRitualPayload payload) {
        if (player == null || player.connection == null
                || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(StartSpiritOrbRitualPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void syncFlightState(ServerPlayer player, SyncFlightStatePayload payload) {
        if (player == null || player.connection == null
                || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(SyncFlightStatePayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
    }
}
