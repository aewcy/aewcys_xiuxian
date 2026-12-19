package com.aewcys.alchemy.block;

/**
 * Immutable data specification for each registered spirit herb block.
 */
public record SpiritHerbSpec(
        int tier,
        int thermal,
        boolean aquatic,
        boolean allowSoulSoil,
        boolean nightBloom,
        CenturyCondition centuryCondition,
        ParticleStyle particleStyle,
        String centuryConditionKey
) {
    /**
     * Seven shared 3x3 cultivation gardens unifying all 42 herbs:
     * bare ground yields 0.5x (never stalled), nearby lit cauldrons add +0.5x/+1.0x,
     * shared 3x3 gardens reach ~2.4-2.8x (+cauldron ~3.4-3.8x), and wonder setups push to 5.0x.
     */
    public enum CenturyCondition {
        COLD_JADE_ARRAY,
        SPRING_MIST_ARRAY,
        FLAME_SUN_ARRAY,
        EARTH_MYCELIUM_ARRAY,
        NETHER_SCULK_ARRAY,
        AMETHYST_THUNDER_ARRAY,
        STAR_BODHI_ARRAY
    }

    public enum ParticleStyle {
        DEW,
        EMBER,
        FROST,
        FLAME,
        ICE_LOTUS,
        SUN_GOLD,
        GHOST_SPORE,
        THUNDER,
        SPIRIT_GOLD,
        STARLIGHT
    }

    // Tier 1 (6 herbs)
    public static final SpiritHerbSpec DEWDROP_HERB = new SpiritHerbSpec(
            1, 0, false, false, false, CenturyCondition.SPRING_MIST_ARRAY, ParticleStyle.DEW,
            "tooltip.aewcys_alchemy.century_cond.spring_mist_array");
    public static final SpiritHerbSpec CRIMSON_BEARD_HERB = new SpiritHerbSpec(
            1, 8, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.EMBER,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec QINGLING_SPROUT = new SpiritHerbSpec(
            1, -8, false, false, false, CenturyCondition.SPRING_MIST_ARRAY, ParticleStyle.DEW,
            "tooltip.aewcys_alchemy.century_cond.spring_mist_array");
    public static final SpiritHerbSpec IRONBONE_VINE = new SpiritHerbSpec(
            1, 8, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.EMBER,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec GALE_GRASS = new SpiritHerbSpec(
            1, -8, false, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.FROST,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec NECTAR_MOSS = new SpiritHerbSpec(
            1, 0, false, false, false, CenturyCondition.SPRING_MIST_ARRAY, ParticleStyle.DEW,
            "tooltip.aewcys_alchemy.century_cond.spring_mist_array");

    // Tier 2 (6 herbs)
    public static final SpiritHerbSpec CLEARHEART_BAMBOO_SHOOT = new SpiritHerbSpec(
            2, -8, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.FROST,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec TINDER_BLOSSOM = new SpiritHerbSpec(
            2, 15, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.FLAME,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec YELLOWBUD_GINSENG = new SpiritHerbSpec(
            2, 0, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.SUN_GOLD,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec FROSTJADE_ORCHID = new SpiritHerbSpec(
            2, -15, false, false, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec STONEMARROW_MUSHROOM = new SpiritHerbSpec(
            2, 0, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec SUNBURST_FLOWER = new SpiritHerbSpec(
            2, 8, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.SUN_GOLD,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");

    // Tier 3 (6 herbs)
    public static final SpiritHerbSpec XUAN_TIDE_LOTUS = new SpiritHerbSpec(
            3, -15, true, false, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec PURPLE_SUN_GINSENG = new SpiritHerbSpec(
            3, 9, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.SUN_GOLD,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec DARKSCALE_FERN = new SpiritHerbSpec(
            3, 0, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec DRAGONBEARD_BLOODVINE = new SpiritHerbSpec(
            3, 15, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.FLAME,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec AZURE_PLUME_GRASS = new SpiritHerbSpec(
            3, -8, false, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.STARLIGHT,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec ICEHEART_SNOW_LOTUS = new SpiritHerbSpec(
            3, -9, false, false, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");

    // Tier 4 极品灵草 (6 herbs)
    public static final SpiritHerbSpec NETHER_MOSS = new SpiritHerbSpec(
            4, -16, false, true, false, CenturyCondition.NETHER_SCULK_ARRAY, ParticleStyle.GHOST_SPORE,
            "tooltip.aewcys_alchemy.century_cond.nether_sculk_array");
    public static final SpiritHerbSpec THUNDERVEIN_VINE = new SpiritHerbSpec(
            4, 16, false, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.THUNDER,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec BLOODJADE_CORAL_ZHI = new SpiritHerbSpec(
            4, 9, false, false, false, CenturyCondition.SPRING_MIST_ARRAY, ParticleStyle.DEW,
            "tooltip.aewcys_alchemy.century_cond.spring_mist_array");
    public static final SpiritHerbSpec AZURE_LOTUS_FRUIT = new SpiritHerbSpec(
            4, 0, false, false, false, CenturyCondition.SPRING_MIST_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.spring_mist_array");
    public static final SpiritHerbSpec XUANYIN_ICEMARROW_GRASS = new SpiritHerbSpec(
            4, -16, false, true, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec VAJRA_BODHI_LEAF = new SpiritHerbSpec(
            4, 0, false, false, false, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");

    // Tier 5 灵品灵草 (6 herbs)
    public static final SpiritHerbSpec NINE_LEAF_LINGZHI = new SpiritHerbSpec(
            5, 0, false, false, false, CenturyCondition.EARTH_MYCELIUM_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.earth_mycelium_array");
    public static final SpiritHerbSpec STARFALL_FLOWER = new SpiritHerbSpec(
            5, -9, false, false, true, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.STARLIGHT,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");
    public static final SpiritHerbSpec CHIXIAO_PHOENIX_GRASS = new SpiritHerbSpec(
            5, 18, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.FLAME,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec TAIYIN_PURIFYING_LOTUS = new SpiritHerbSpec(
            5, -18, true, false, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec ZIXIAO_ORCHID = new SpiritHerbSpec(
            5, 9, false, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.THUNDER,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec ZHENYUE_DARKROOT = new SpiritHerbSpec(
            5, 0, false, true, false, CenturyCondition.NETHER_SCULK_ARRAY, ParticleStyle.GHOST_SPORE,
            "tooltip.aewcys_alchemy.century_cond.nether_sculk_array");

    // Tier 6 天品灵草 (6 herbs)
    public static final SpiritHerbSpec TAIXU_STARMARROW_VINE = new SpiritHerbSpec(
            6, -10, false, false, false, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.STARLIGHT,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");
    public static final SpiritHerbSpec JIUYOU_PROFOUND_ICE_LOTUS = new SpiritHerbSpec(
            6, -20, true, false, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec SOLAR_TRUEFIRE_ZHI = new SpiritHerbSpec(
            6, 20, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.FLAME,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec GREAT_DAO_BODHI_HEART = new SpiritHerbSpec(
            6, 0, false, false, false, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");
    public static final SpiritHerbSpec TIANYUAN_DAOHARMONY_FLOWER = new SpiritHerbSpec(
            6, 10, false, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.THUNDER,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec DRAGONBLOOD_AGELESS_GINSENG = new SpiritHerbSpec(
            6, 0, false, false, false, CenturyCondition.NETHER_SCULK_ARRAY, ParticleStyle.SUN_GOLD,
            "tooltip.aewcys_alchemy.century_cond.nether_sculk_array");

    // Tier 7 仙品灵草 (6 herbs)
    public static final SpiritHerbSpec PRIMORDIAL_CREATION_LOTUS = new SpiritHerbSpec(
            7, 0, true, false, false, CenturyCondition.AMETHYST_THUNDER_ARRAY, ParticleStyle.STARLIGHT,
            "tooltip.aewcys_alchemy.century_cond.amethyst_thunder_array");
    public static final SpiritHerbSpec TAIYI_IMMORTAL_FLOWER = new SpiritHerbSpec(
            7, -10, false, false, false, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.STARLIGHT,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");
    public static final SpiritHerbSpec UNDYING_PHOENIX_PLUME = new SpiritHerbSpec(
            7, 22, false, false, false, CenturyCondition.FLAME_SUN_ARRAY, ParticleStyle.FLAME,
            "tooltip.aewcys_alchemy.century_cond.flame_sun_array");
    public static final SpiritHerbSpec XUANMING_PRIMORDIAL_ICE_SOUL = new SpiritHerbSpec(
            7, -22, false, true, false, CenturyCondition.COLD_JADE_ARRAY, ParticleStyle.ICE_LOTUS,
            "tooltip.aewcys_alchemy.century_cond.cold_jade_array");
    public static final SpiritHerbSpec ZIWEI_HEAVEN_FRUIT = new SpiritHerbSpec(
            7, 10, false, false, false, CenturyCondition.STAR_BODHI_ARRAY, ParticleStyle.THUNDER,
            "tooltip.aewcys_alchemy.century_cond.star_bodhi_array");
    public static final SpiritHerbSpec CHAOS_VAJRA_MARROW = new SpiritHerbSpec(
            7, 0, false, true, false, CenturyCondition.NETHER_SCULK_ARRAY, ParticleStyle.SPIRIT_GOLD,
            "tooltip.aewcys_alchemy.century_cond.nether_sculk_array");
}
