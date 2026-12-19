package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Data component storing up to 6 stacks of 64 pills (max 384 pills) inside a Pill Bottle.
 */
public record PillBottleContents(List<ItemStack> stacks) {
    public static final int MAX_SLOTS = 6;
    public static final int MAX_STACK_PER_SLOT = 64;
    public static final int MAX_TOTAL_CAPACITY = MAX_SLOTS * MAX_STACK_PER_SLOT;

    public static final PillBottleContents EMPTY = new PillBottleContents(List.of());

    public static final Codec<PillBottleContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.CODEC.listOf().fieldOf("stacks").forGetter(PillBottleContents::stacks)
    ).apply(instance, PillBottleContents::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PillBottleContents> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()),
            PillBottleContents::stacks,
            PillBottleContents::new
    );

    public PillBottleContents {
        List<ItemStack> sanitized = new ArrayList<>();
        for (ItemStack s : stacks) {
            if (!s.isEmpty() && sanitized.size() < MAX_SLOTS) {
                ItemStack copy = s.copy();
                copy.setCount(Math.min(MAX_STACK_PER_SLOT, copy.getCount()));
                sanitized.add(copy);
            }
        }
        stacks = List.copyOf(sanitized);
    }

    public int totalCount() {
        int sum = 0;
        for (ItemStack s : stacks) {
            sum += s.getCount();
        }
        return sum;
    }

    public boolean isEmpty() {
        return stacks.isEmpty();
    }

    public record InsertResult(PillBottleContents updated, List<ItemStack> leftovers, int insertedCount) {
    }

    public InsertResult insertAll(List<ItemStack> incoming) {
        List<ItemStack> working = new ArrayList<>(stacks.size());
        for (ItemStack s : stacks) {
            working.add(s.copy());
        }
        List<ItemStack> leftovers = new ArrayList<>();
        int inserted = 0;

        for (ItemStack raw : incoming) {
            if (raw.isEmpty()) {
                continue;
            }
            ItemStack rem = raw.copy();

            // First merge with existing matching pill stacks
            for (ItemStack slot : working) {
                if (!rem.isEmpty() && ItemStack.isSameItemSameComponents(slot, rem) && slot.getCount() < MAX_STACK_PER_SLOT) {
                    int space = MAX_STACK_PER_SLOT - slot.getCount();
                    int move = Math.min(space, rem.getCount());
                    slot.grow(move);
                    rem.shrink(move);
                    inserted += move;
                }
            }

            // Then fill new slots up to MAX_SLOTS
            while (!rem.isEmpty() && working.size() < MAX_SLOTS) {
                int move = Math.min(MAX_STACK_PER_SLOT, rem.getCount());
                working.add(rem.split(move));
                inserted += move;
            }

            if (!rem.isEmpty()) {
                leftovers.add(rem);
            }
        }

        return new InsertResult(new PillBottleContents(working), leftovers, inserted);
    }

    public record ExtractResult(PillBottleContents updated, ItemStack extracted) {
    }

    public ExtractResult extractOne() {
        if (stacks.isEmpty()) {
            return new ExtractResult(this, ItemStack.EMPTY);
        }
        List<ItemStack> working = new ArrayList<>(stacks.size());
        for (ItemStack s : stacks) {
            working.add(s.copy());
        }
        int lastIdx = working.size() - 1;
        ItemStack last = working.get(lastIdx);
        ItemStack out = last.split(1);
        if (last.isEmpty()) {
            working.remove(lastIdx);
        }
        return new ExtractResult(new PillBottleContents(working), out);
    }

    public ExtractResult extractOneStack() {
        if (stacks.isEmpty()) {
            return new ExtractResult(this, ItemStack.EMPTY);
        }
        List<ItemStack> working = new ArrayList<>(stacks.size());
        for (ItemStack s : stacks) {
            working.add(s.copy());
        }
        ItemStack out = working.remove(working.size() - 1);
        return new ExtractResult(new PillBottleContents(working), out);
    }
}
