package com.aewcys.alchemy.client;

import com.aewcys.alchemy.api.PillUsageData;

/**
 * Client-side mirror of the local player's {@link PillUsageData} for tooltip rendering and pre-use checks.
 */
public final class ClientPillUsageCache {
    private static volatile PillUsageData current = PillUsageData.EMPTY;

    private ClientPillUsageCache() {
    }

    public static PillUsageData get() {
        return current;
    }

    public static void set(PillUsageData data) {
        current = data != null ? data : PillUsageData.EMPTY;
    }

    public static void clear() {
        current = PillUsageData.EMPTY;
    }
}
