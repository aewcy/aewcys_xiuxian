package com.aewcys.immortality;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common and client configuration for aewcys_immortality.
 */
public final class AewcysImmortalityConfig {
    public enum OfflineAgingMode {
        ONLINE_WORLD_TIME,
        FULL_WORLD_TIME
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.LongValue TICKS_PER_YEAR = BUILDER
            .comment("World ticks elapsed per lifespan year (12000 = 0.5 Minecraft game day).")
            .defineInRange("lifespan.ticksPerYear", 12000L, 200L, 240000L);

    public static final ModConfigSpec.IntValue INITIAL_LIFESPAN_MIN = BUILDER
            .comment("Minimum initial mortal lifespan in years.")
            .defineInRange("lifespan.initialMin", 75, 20, 200);

    public static final ModConfigSpec.IntValue INITIAL_LIFESPAN_MAX = BUILDER
            .comment("Maximum initial mortal lifespan in years.")
            .defineInRange("lifespan.initialMax", 105, 20, 300);

    public static final ModConfigSpec.EnumValue<OfflineAgingMode> OFFLINE_AGING_MODE = BUILDER
            .comment("ONLINE_WORLD_TIME advances age by world time while the player is online (including sleeping skips); FULL_WORLD_TIME also catches up offline server time.")
            .defineEnum("lifespan.offlineAgingMode", OfflineAgingMode.ONLINE_WORLD_TIME);

    public static final ModConfigSpec.BooleanValue GRANT_STARTER_ITEMS = BUILDER
            .comment("Grant the Guiding Jade Slip on a player's first join or reincarnation.")
            .define("gameplay.grantStarterItems", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HUD_ENABLED = CLIENT_BUILDER
            .comment("Show the progressive cultivation HUD overlay.")
            .define("hud.enabled", true);

    public static final ModConfigSpec.IntValue HUD_OFFSET_Y = CLIENT_BUILDER
            .comment("Vertical pixel offset for the cultivation HUD.")
            .defineInRange("hud.offsetY", 8, 0, 240);

    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    private AewcysImmortalityConfig() {
    }

    public static long ticksPerYear() {
        return SPEC.isLoaded() ? TICKS_PER_YEAR.getAsLong() : 12000L;
    }

    public static int initialLifespanMin() {
        return SPEC.isLoaded() ? INITIAL_LIFESPAN_MIN.getAsInt() : 75;
    }

    public static int initialLifespanMax() {
        return SPEC.isLoaded() ? Math.max(initialLifespanMin(), INITIAL_LIFESPAN_MAX.getAsInt()) : 105;
    }

    public static boolean isHudEnabled() {
        return !CLIENT_SPEC.isLoaded() || HUD_ENABLED.get();
    }

    public static boolean toggleHudEnabled() {
        boolean next = !isHudEnabled();
        if (CLIENT_SPEC.isLoaded()) {
            HUD_ENABLED.set(next);
            HUD_ENABLED.save();
        }
        return next;
    }

    public static int hudOffsetY() {
        return CLIENT_SPEC.isLoaded() ? HUD_OFFSET_Y.getAsInt() : 8;
    }

    public static int adjustHudOffsetY(int delta) {
        int next = Math.max(0, Math.min(240, hudOffsetY() + delta));
        if (CLIENT_SPEC.isLoaded()) {
            HUD_OFFSET_Y.set(next);
            HUD_OFFSET_Y.save();
        }
        return next;
    }
}
