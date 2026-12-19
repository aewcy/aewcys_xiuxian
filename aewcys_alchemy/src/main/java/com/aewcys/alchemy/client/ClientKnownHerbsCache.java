package com.aewcys.alchemy.client;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight client-side cache of the local player's identified herb item IDs.
 * Intentionally avoids Minecraft client-only imports so payload handlers stay dedicated-server safe.
 */
public final class ClientKnownHerbsCache {
    private static final Set<ResourceLocation> KNOWN = ConcurrentHashMap.newKeySet();

    private ClientKnownHerbsCache() {
    }

    public static void replaceAll(Collection<ResourceLocation> ids) {
        KNOWN.clear();
        if (ids != null) {
            KNOWN.addAll(ids);
        }
    }

    public static boolean isKnown(ResourceLocation id) {
        return id != null && KNOWN.contains(id);
    }

    public static Set<ResourceLocation> snapshot() {
        return Collections.unmodifiableSet(KNOWN);
    }

    public static void clear() {
        KNOWN.clear();
    }
}
