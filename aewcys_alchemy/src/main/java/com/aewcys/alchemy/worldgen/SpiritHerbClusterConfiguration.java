package com.aewcys.alchemy.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for wild Tier 1-5 spirit herb clusters.
 */
public record SpiritHerbClusterConfiguration(
        Holder<Block> herb,
        float clusterChance,
        int minCount,
        int maxCount,
        int minY,
        int maxY,
        PlacementMode placementMode,
        CompanionFilter companionFilter,
        boolean tallClearance,
        boolean allowWildCentury,
        boolean sectionFilterBeforeRoll
) implements FeatureConfiguration {

    public static final Codec<SpiritHerbClusterConfiguration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.BLOCK.holderByNameCodec().fieldOf("herb").forGetter(SpiritHerbClusterConfiguration::herb),
            Codec.floatRange(0.0f, 1.0f).fieldOf("cluster_chance").forGetter(SpiritHerbClusterConfiguration::clusterChance),
            Codec.intRange(1, 10).fieldOf("min_count").forGetter(SpiritHerbClusterConfiguration::minCount),
            Codec.intRange(1, 10).fieldOf("max_count").forGetter(SpiritHerbClusterConfiguration::maxCount),
            Codec.INT.optionalFieldOf("min_y", -64).forGetter(SpiritHerbClusterConfiguration::minY),
            Codec.INT.optionalFieldOf("max_y", 320).forGetter(SpiritHerbClusterConfiguration::maxY),
            PlacementMode.CODEC.fieldOf("placement_mode").forGetter(SpiritHerbClusterConfiguration::placementMode),
            CompanionFilter.CODEC.optionalFieldOf("companion_filter", CompanionFilter.NONE)
                    .forGetter(SpiritHerbClusterConfiguration::companionFilter),
            Codec.BOOL.optionalFieldOf("tall_clearance", false).forGetter(SpiritHerbClusterConfiguration::tallClearance),
            Codec.BOOL.optionalFieldOf("allow_wild_century", false).forGetter(SpiritHerbClusterConfiguration::allowWildCentury),
            Codec.BOOL.optionalFieldOf("section_filter_before_roll", false)
                    .forGetter(SpiritHerbClusterConfiguration::sectionFilterBeforeRoll)
    ).apply(instance, SpiritHerbClusterConfiguration::new));

    public enum PlacementMode implements StringRepresentable {
        SURFACE("surface"),
        SURFACE_OR_SHALLOW_CAVE("surface_or_shallow_cave"),
        SURFACE_OR_CAVE("surface_or_cave"),
        AQUATIC_SURFACE("aquatic_surface"),
        CAVE_FLOOR("cave_floor"),
        NETHER_FLOOR("nether_floor"),
        END_SURFACE("end_surface");

        public static final EnumCodec<PlacementMode> CODEC = StringRepresentable.fromEnum(PlacementMode::values);

        private final String serializedName;

        PlacementMode(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    public enum CompanionFilter implements StringRepresentable {
        NONE("none"),
        NEAR_WATER("near_water"),
        NEAR_WATER_SHADE("near_water_shade"),
        NEAR_SAND("near_sand"),
        NEAR_IRON_OR_STONE("near_iron_or_stone"),
        HIGH_LIGHT_OPEN_SKY("high_light_open_sky"),
        LOW_LIGHT_SHADE("low_light_shade"),
        NEAR_DRIPSTONE_OR_REDSTONE("near_dripstone_or_redstone"),
        NEAR_LAVA("near_lava"),
        NEAR_ICE("near_ice"),
        DEEP_ICE_CAVE("deep_ice_cave"),
        NEAR_LAPIS_OR_OBSIDIAN("near_lapis_or_obsidian"),
        NEAR_MOSS_OR_GLOW("near_moss_or_glow"),
        NEAR_COPPER_OR_STONE("near_copper_or_stone"),
        ON_SOUL("on_soul"),
        NEAR_AMETHYST("near_amethyst"),
        NEAR_SCULK("near_sculk"),
        NEAR_MYCELIUM("near_mycelium");

        public static final EnumCodec<CompanionFilter> CODEC = StringRepresentable.fromEnum(CompanionFilter::values);

        private final String serializedName;

        CompanionFilter(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }
}
