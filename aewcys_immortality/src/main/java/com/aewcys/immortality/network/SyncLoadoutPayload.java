package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.client.ClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Syncs the player's 4 Artifact/Spell loadout slots from server to client
 * so the pure-Screen Cultivation UI never triggers JEI container sidebars.
 */
public record SyncLoadoutPayload(CultivationLoadoutData loadout) implements CustomPacketPayload {
    public static final Type<SyncLoadoutPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "sync_loadout"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncLoadoutPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncLoadoutPayload decode(RegistryFriendlyByteBuf buf) {
            int count = Math.min(CultivationLoadoutData.SLOT_COUNT, Math.max(0, buf.readVarInt()));
            List<ItemStack> items = new ArrayList<>(CultivationLoadoutData.SLOT_COUNT);
            for (int i = 0; i < count; i++) {
                items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
            }
            while (items.size() < CultivationLoadoutData.SLOT_COUNT) {
                items.add(ItemStack.EMPTY);
            }
            return new SyncLoadoutPayload(new CultivationLoadoutData(items));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncLoadoutPayload payload) {
            buf.writeVarInt(CultivationLoadoutData.SLOT_COUNT);
            for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
                ItemStack stack = payload.loadout().get(i);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack == null ? ItemStack.EMPTY : stack);
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncLoadoutPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.applyClientLoadoutSync(payload.loadout()));
    }
}
