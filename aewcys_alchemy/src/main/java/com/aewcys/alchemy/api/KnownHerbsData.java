package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistent player attachment storing the set of item IDs whose alchemy properties
 * have been identified through tasting or cauldron practice.
 */
public record KnownHerbsData(Set<ResourceLocation> knownIds) {
    public static final KnownHerbsData EMPTY = new KnownHerbsData(Set.of());

    public static final Codec<KnownHerbsData> CODEC = ResourceLocation.CODEC.listOf()
            .xmap(list -> new KnownHerbsData(Set.copyOf(list)), data -> List.copyOf(data.knownIds));

    public KnownHerbsData {
        knownIds = Set.copyOf(knownIds);
    }

    public boolean contains(ResourceLocation id) {
        return id != null && knownIds.contains(id);
    }

    public static ResourceLocation centuryKey(ResourceLocation itemId) {
        if (itemId == null) {
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(itemId.getNamespace(), "century/" + itemId.getPath());
    }

    public boolean containsCentury(ResourceLocation itemId) {
        return itemId != null && knownIds.contains(centuryKey(itemId));
    }

    public KnownHerbsData withAdded(ResourceLocation id) {
        if (id == null || knownIds.contains(id)) {
            return this;
        }
        Set<ResourceLocation> next = new LinkedHashSet<>(knownIds);
        next.add(id);
        return new KnownHerbsData(next);
    }

    public KnownHerbsData withAllAdded(Iterable<ResourceLocation> ids) {
        Set<ResourceLocation> next = null;
        for (ResourceLocation id : ids) {
            if (id != null && !knownIds.contains(id)) {
                if (next == null) {
                    next = new LinkedHashSet<>(knownIds);
                }
                next.add(id);
            }
        }
        return next == null ? this : new KnownHerbsData(next);
    }
}
