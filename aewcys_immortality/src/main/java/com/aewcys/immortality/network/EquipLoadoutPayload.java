package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationEvents;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-validated one-click equip/unequip between the player's inventory and Cultivation Loadout slots.
 */
public record EquipLoadoutPayload(int backpackSlot, int loadoutSlot, boolean unequipOnly) implements CustomPacketPayload {
    public static final Type<EquipLoadoutPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "equip_loadout"));

    public static final StreamCodec<ByteBuf, EquipLoadoutPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public EquipLoadoutPayload decode(ByteBuf buf) {
            return new EquipLoadoutPayload(buf.readInt(), buf.readInt(), buf.readBoolean());
        }

        @Override
        public void encode(ByteBuf buf, EquipLoadoutPayload payload) {
            buf.writeInt(payload.backpackSlot());
            buf.writeInt(payload.loadoutSlot());
            buf.writeBoolean(payload.unequipOnly());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(EquipLoadoutPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (CultivationLogic.getData(player).realm().level() < 2
                    || player.containerMenu != player.inventoryMenu) {
                return;
            }
            int lSlot = payload.loadoutSlot();
            if (lSlot < 0 || lSlot >= CultivationLoadoutData.SLOT_COUNT) {
                return;
            }

            CultivationLoadoutData loadout = player.getData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
            Inventory inv = player.getInventory();

            if (payload.unequipOnly()) {
                ItemStack existing = loadout.get(lSlot);
                if (existing.isEmpty()) {
                    return;
                }
                CultivationLoadoutData updated = loadout.withSlot(lSlot, ItemStack.EMPTY);
                player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), updated);
                if (!inv.add(existing.copy())) {
                    player.drop(existing.copy(), false);
                }
                inv.setChanged();
                AewcysImmortalityNetwork.syncLoadout(player);
                NeoForge.EVENT_BUS.post(new CultivationEvents.LoadoutChangedEvent(player, lSlot, existing, ItemStack.EMPTY));
                return;
            }

            int bSlot = payload.backpackSlot();
            if (bSlot < 0 || bSlot >= 36) {
                return;
            }
            ItemStack picked = inv.getItem(bSlot);
            if (picked.isEmpty()) {
                return;
            }
            if (lSlot == CultivationLoadoutData.SLOT_SWORD && !picked.is(ItemTags.SWORDS)) {
                player.displayClientMessage(Component.literal("本命剑匣仅可温养长剑类法器").withStyle(ChatFormatting.YELLOW), true);
                return;
            }

            ItemStack prevEquipped = loadout.get(lSlot).copy();
            ItemStack toEquip = picked.copyWithCount(1);
            picked.shrink(1);
            if (picked.isEmpty()) {
                inv.setItem(bSlot, prevEquipped);
            } else if (!prevEquipped.isEmpty() && !inv.add(prevEquipped)) {
                player.drop(prevEquipped, false);
            }

            CultivationLoadoutData updated = loadout.withSlot(lSlot, toEquip);
            player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), updated);
            inv.setChanged();
            AewcysImmortalityNetwork.syncLoadout(player);
            NeoForge.EVENT_BUS.post(new CultivationEvents.LoadoutChangedEvent(player, lSlot, prevEquipped, toEquip));
        });
    }
}
