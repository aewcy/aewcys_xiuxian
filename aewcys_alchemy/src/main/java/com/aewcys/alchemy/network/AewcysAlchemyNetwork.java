package com.aewcys.alchemy.network;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.KnownHerbsData;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers custom network payloads for aewcys_alchemy.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class AewcysAlchemyNetwork {
    private AewcysAlchemyNetwork() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                SyncKnownHerbsPayload.TYPE,
                SyncKnownHerbsPayload.STREAM_CODEC,
                SyncKnownHerbsPayload::handleClient
        );
        registrar.playToClient(
                SyncPillUsagePayload.TYPE,
                SyncPillUsagePayload.STREAM_CODEC,
                SyncPillUsagePayload::handleClient
        );
    }

    public static void syncKnownHerbs(ServerPlayer player) {
        if (player == null || player.connection == null || !player.connection.hasChannel(SyncKnownHerbsPayload.TYPE)) {
            return;
        }
        KnownHerbsData data = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        PacketDistributor.sendToPlayer(player, SyncKnownHerbsPayload.of(data.knownIds()));
    }

    public static void syncPillUsage(ServerPlayer player) {
        if (player == null || player.connection == null || !player.connection.hasChannel(SyncPillUsagePayload.TYPE)) {
            return;
        }
        PillUsageData data = player.getData(AewcysAlchemyRegistries.PILL_USAGE.get());
        PacketDistributor.sendToPlayer(player, new SyncPillUsagePayload(data));
    }
}
