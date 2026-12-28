package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.logic.CultivationLogic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to equip (non-empty id) or unequip (empty string) the player's main Gongfa.
 */
public record EquipGongfaPayload(String gongfaId) implements CustomPacketPayload {
    public static final Type<EquipGongfaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "equip_gongfa"));

    public static final StreamCodec<ByteBuf, EquipGongfaPayload> STREAM_CODEC = ByteBufCodecs.STRING_UTF8
            .map(EquipGongfaPayload::new, EquipGongfaPayload::gongfaId);

    public EquipGongfaPayload {
        gongfaId = gongfaId == null ? "" : gongfaId.trim();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(EquipGongfaPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                CultivationLogic.equipMainGongfa(player, payload.gongfaId());
            }
        });
    }
}
