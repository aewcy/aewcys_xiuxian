package com.aewcys.alchemy;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common configuration values for the 3x3x3 cauldron brewing loop.
 */
public class AewcysAlchemyConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue BASE_PURITY = BUILDER
            .comment("Baseline pill purity (0-100) before thermal balance, herb maturity, auxiliary catalysts, and plaque modifiers.")
            .defineInRange("alchemy.basePurity", 58, 1, 100);

    public static final ModConfigSpec.IntValue SINGLE_FLAME_PURITY = BUILDER
            .comment("Legacy single-flame purity config (retained for config compatibility).")
            .defineInRange("alchemy.singleFlamePurity", 75, 1, 100);

    public static final ModConfigSpec.IntValue DUAL_FLAME_PURITY = BUILDER
            .comment("Legacy dual-flame purity config (retained for config compatibility).")
            .defineInRange("alchemy.dualFlamePurity", 95, 1, 100);

    public static final ModConfigSpec.IntValue MUTATION_COOLDOWN_TICKS = BUILDER
            .comment("Cooldown ticks between hidden pill mutations per cauldron (24000 = 1 MC day).")
            .defineInRange("alchemy.mutationCooldownTicks", 24000, 20, 1728000);

    public static final ModConfigSpec.BooleanValue GIVE_GUIDE_BOOK_ON_FIRST_JOIN = BUILDER
            .comment("Grant the Patchouli guidebook (Compendium of Immortal Alchemy) once on a player's first join when Patchouli is installed.")
            .define("alchemy.giveGuideBookOnFirstJoin", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HUD_ENABLED = CLIENT_BUILDER
            .comment("Show the compact top-center status HUD when aiming at an Alchemy Cauldron.")
            .define("hud.enabled", true);

    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    public static boolean isHudEnabled() {
        return CLIENT_SPEC.isLoaded() ? HUD_ENABLED.get() : true;
    }

    public static boolean toggleHudEnabled() {
        boolean next = !isHudEnabled();
        if (CLIENT_SPEC.isLoaded()) {
            HUD_ENABLED.set(next);
            HUD_ENABLED.save();
        }
        return next;
    }
}
