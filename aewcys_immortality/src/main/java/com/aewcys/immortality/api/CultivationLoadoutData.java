package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Persistent 4-slot cultivation loadout attached to the player:
 * 0 = Natal Sword / Primary Artifact (accepts any vanilla sword for Foundation Sword Flight)
 * 1 = Defensive Artifact
 * 2 = Auxiliary Artifact
 * 3 = Technique / Spell Slot
 */
public record CultivationLoadoutData(List<ItemStack> items) {
    public static final int SLOT_COUNT = 4;
    public static final int SLOT_SWORD = 0;
    public static final int SLOT_DEFENSE = 1;
    public static final int SLOT_AUXILIARY = 2;
    public static final int SLOT_TECHNIQUE = 3;

    public static final CultivationLoadoutData EMPTY = new CultivationLoadoutData(
            List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY)
    );

    public static final Codec<CultivationLoadoutData> CODEC = ItemStack.OPTIONAL_CODEC.listOf()
            .xmap(CultivationLoadoutData::new, CultivationLoadoutData::items);

    public CultivationLoadoutData {
        List<ItemStack> fixed = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack st = (items != null && i < items.size() && items.get(i) != null)
                    ? items.get(i).copy()
                    : ItemStack.EMPTY;
            fixed.add(st);
        }
        items = Collections.unmodifiableList(fixed);
    }

    public ItemStack get(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return ItemStack.EMPTY;
        }
        return items.get(slot).copy();
    }

    public CultivationLoadoutData withSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return this;
        }
        List<ItemStack> next = new ArrayList<>(items);
        next.set(slot, stack == null ? ItemStack.EMPTY : stack.copy());
        return new CultivationLoadoutData(next);
    }

    public ItemStack getSwordSlot() {
        return get(SLOT_SWORD);
    }

    public ItemStack getDefenseSlot() {
        return get(SLOT_DEFENSE);
    }

    public ItemStack getAuxiliarySlot() {
        return get(SLOT_AUXILIARY);
    }

    public ItemStack getTechniqueSlot() {
        return get(SLOT_TECHNIQUE);
    }

    public boolean hasEquipped(int slot) {
        return !get(slot).isEmpty();
    }

    public boolean hasSwordEquipped() {
        ItemStack s = getSwordSlot();
        return !s.isEmpty() && s.is(ItemTags.SWORDS);
    }
}
