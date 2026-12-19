package com.aewcys.immortality.menu;

import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Container menu backing the Cultivation Panel's Artifact & Spell Loadout tab:
 * Slots stay inactive (hidden) on Inner-Vision / Details / Settings tabs so the 85% scroll stays spacious.
 */
public class CultivationMenu extends AbstractContainerMenu {
    private final Container loadoutContainer;
    private boolean loadoutActive = false;

    // Client constructor
    public CultivationMenu(int containerId, Inventory playerInv) {
        this(containerId, playerInv, new SimpleContainer(CultivationLoadoutData.SLOT_COUNT));
    }

    // Server constructor
    public CultivationMenu(int containerId, Inventory playerInv, Player serverPlayer) {
        this(containerId, playerInv, createServerContainer(serverPlayer));
    }

    private CultivationMenu(int containerId, Inventory playerInv, Container loadoutContainer) {
        super(AewcysImmortalityRegistries.CULTIVATION_MENU.get(), containerId);
        this.loadoutContainer = loadoutContainer;

        // 4 Artifact/Spell Loadout slots (positioned cleanly inside the right panel area)
        // Positions are relative to screen guiLeft/guiTop; screen adjusts slot x/y dynamically on resize.
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            final int slotIdx = i;
            this.addSlot(new ToggleableSlot(loadoutContainer, slotIdx, 180 + i * 38, 68,
                    slotIdx == CultivationLoadoutData.SLOT_SWORD));
        }

        // Standard 3x9 Player Inventory + 9 Hotbar slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new ToggleableSlot(playerInv, col + row * 9 + 9, 160 + col * 18, 128 + row * 18, false));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new ToggleableSlot(playerInv, col, 160 + col * 18, 186, false));
        }
    }

    private static Container createServerContainer(Player player) {
        CultivationLoadoutData data = player.getData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
        SimpleContainer box = new SimpleContainer(CultivationLoadoutData.SLOT_COUNT) {
            @Override
            public void setChanged() {
                super.setChanged();
                CultivationLoadoutData updated = CultivationLoadoutData.EMPTY;
                for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
                    updated = updated.withSlot(i, this.getItem(i));
                }
                player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), updated);
            }
        };
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            box.setItem(i, data.get(i).copy());
        }
        return box;
    }

    public void setLoadoutActive(boolean active) {
        this.loadoutActive = active;
    }

    public void layoutSlots(int loadoutX, int loadoutY, int invX, int invY) {
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            if (this.slots.get(i) instanceof ToggleableSlot ts) {
                this.slots.set(i, ts.relocated(loadoutX + i * 44, loadoutY));
            }
        }
        int idx = CultivationLoadoutData.SLOT_COUNT;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotPos = idx++;
                if (this.slots.get(slotPos) instanceof ToggleableSlot ts) {
                    this.slots.set(slotPos, ts.relocated(invX + col * 18, invY + row * 18));
                }
            }
        }
        for (int col = 0; col < 9; col++) {
            int slotPos = idx++;
            if (this.slots.get(slotPos) instanceof ToggleableSlot ts) {
                this.slots.set(slotPos, ts.relocated(invX + col * 18, invY + 58));
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < CultivationLoadoutData.SLOT_COUNT) {
                if (!this.moveItemStackTo(stack, CultivationLoadoutData.SLOT_COUNT, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (stack.is(ItemTags.SWORDS)) {
                    if (!this.moveItemStackTo(stack, 0, CultivationLoadoutData.SLOT_COUNT, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stack, 1, CultivationLoadoutData.SLOT_COUNT, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    private class ToggleableSlot extends Slot {
        private final boolean swordOnly;

        public ToggleableSlot(Container container, int slot, int x, int y, boolean swordOnly) {
            super(container, slot, x, y);
            this.swordOnly = swordOnly;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !swordOnly || stack.is(ItemTags.SWORDS);
        }

        @Override
        public boolean isActive() {
            return loadoutActive;
        }

        public ToggleableSlot relocated(int nx, int ny) {
            ToggleableSlot copy = new ToggleableSlot(this.container, this.getContainerSlot(), nx, ny, this.swordOnly);
            copy.index = this.index;
            return copy;
        }
    }
}
