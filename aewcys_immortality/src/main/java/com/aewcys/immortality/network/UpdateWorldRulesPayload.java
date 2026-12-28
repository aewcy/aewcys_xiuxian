package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.WorldCultivationRules;
import com.aewcys.immortality.logic.WorldRulesSavedData;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server update for per-world rules from the [\] 天道调律 screen.
 * Strictly gated to Creative mode OR operator permission level >= 2.
 */
public record UpdateWorldRulesPayload(WorldCultivationRules rules) implements CustomPacketPayload {
    public static final Type<UpdateWorldRulesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "update_world_rules"));

    public static final StreamCodec<ByteBuf, UpdateWorldRulesPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public UpdateWorldRulesPayload decode(ByteBuf buf) {
            return new UpdateWorldRulesPayload(WorldCultivationRules.STREAM_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, UpdateWorldRulesPayload v) {
            WorldCultivationRules.STREAM_CODEC.encode(buf, v.rules());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static boolean canEditRules(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        return player.isCreative()
                || player.hasPermissions(2)
                || (player.getServer() != null && player.getServer().isSingleplayerOwner(player.getGameProfile()));
    }

    public static void handleServer(UpdateWorldRulesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!canEditRules(player)) {
                player.displayClientMessage(
                        Component.translatable("message.aewcys_immortality.world_rules_no_permission")
                                .withStyle(ChatFormatting.RED),
                        true
                );
                AewcysImmortalityNetwork.syncWorldRules(player, WorldRulesSavedData.getCurrent(player.serverLevel()));
                return;
            }
            WorldRulesSavedData.updateAndBroadcast(player.serverLevel(), payload.rules());
            player.displayClientMessage(
                    Component.translatable("message.aewcys_immortality.world_rules_saved")
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
        });
    }
}
