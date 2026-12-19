package com.aewcys.alchemy.loot;

import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Adds a single bonus spirit herb drop (strictly max 1 plant per chest) to vanilla structure chests.
 * Tier 6-7 herbs appear exclusively in endgame chests with a combined ~1.4%-2.4% (~1 in 50-60 chests) chance.
 */
public class SpiritHerbChestLootModifier extends LootModifier {
    public static final MapCodec<SpiritHerbChestLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            codecStart(inst).apply(inst, SpiritHerbChestLootModifier::new));

    public record LootSegment(float probability, List<Supplier<? extends Item>> candidates) {
    }

    public record ChestDropProfile(List<LootSegment> segments) {
        public float totalChance() {
            float sum = 0.0f;
            for (LootSegment seg : segments) {
                sum += seg.probability();
            }
            return sum;
        }
    }

    private static final List<Supplier<? extends Item>> T1_VILLAGE = List.of(
            AewcysAlchemyRegistries.DEWDROP_HERB,
            AewcysAlchemyRegistries.QINGLING_SPROUT,
            AewcysAlchemyRegistries.NECTAR_MOSS,
            AewcysAlchemyRegistries.GALE_GRASS
    );
    private static final List<Supplier<? extends Item>> T2_VILLAGE = List.of(
            AewcysAlchemyRegistries.YELLOWBUD_GINSENG,
            AewcysAlchemyRegistries.SUNBURST_FLOWER,
            AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT
    );
    private static final List<Supplier<? extends Item>> T2_WARM_DRY = List.of(
            AewcysAlchemyRegistries.SUNBURST_FLOWER,
            AewcysAlchemyRegistries.TINDER_BLOSSOM
    );
    private static final List<Supplier<? extends Item>> T2_COLD_OCEAN = List.of(
            AewcysAlchemyRegistries.FROSTJADE_ORCHID,
            AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT
    );
    private static final List<Supplier<? extends Item>> T3_OCEAN = List.of(
            AewcysAlchemyRegistries.XUAN_TIDE_LOTUS,
            AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS
    );
    private static final List<Supplier<? extends Item>> T3_CAVE = List.of(
            AewcysAlchemyRegistries.DARKSCALE_FERN,
            AewcysAlchemyRegistries.AZURE_PLUME_GRASS
    );
    private static final List<Supplier<? extends Item>> T3_TEMPLE = List.of(
            AewcysAlchemyRegistries.PURPLE_SUN_GINSENG,
            AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE,
            AewcysAlchemyRegistries.DARKSCALE_FERN
    );
    private static final List<Supplier<? extends Item>> T3_HIGHLAND = List.of(
            AewcysAlchemyRegistries.PURPLE_SUN_GINSENG,
            AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS,
            AewcysAlchemyRegistries.AZURE_PLUME_GRASS
    );
    private static final List<Supplier<? extends Item>> T4_TEMPLE = List.of(
            AewcysAlchemyRegistries.VAJRA_BODHI_LEAF,
            AewcysAlchemyRegistries.VAJRA_BODHI_LEAF,
            AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT
    );
    private static final List<Supplier<? extends Item>> T4_MINESHAFT = List.of(
            AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT,
            AewcysAlchemyRegistries.THUNDERVEIN_VINE
    );
    private static final List<Supplier<? extends Item>> T5_TEMPLE = List.of(
            AewcysAlchemyRegistries.ZIXIAO_ORCHID,
            AewcysAlchemyRegistries.NINE_LEAF_LINGZHI
    );
    private static final List<Supplier<? extends Item>> T5_ANCIENT = List.of(
            AewcysAlchemyRegistries.ZHENYUE_DARKROOT,
            AewcysAlchemyRegistries.ZIXIAO_ORCHID,
            AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS
    );
    private static final List<Supplier<? extends Item>> T5_NETHER = List.of(
            AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS
    );
    private static final List<Supplier<? extends Item>> T6_LIBRARY = List.of(
            AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART,
            AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE
    );
    private static final List<Supplier<? extends Item>> T6_STRONGHOLD = List.of(
            AewcysAlchemyRegistries.DRAGONBLOOD_AGELESS_GINSENG,
            AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART
    );
    private static final List<Supplier<? extends Item>> T6_TRIAL_NORMAL = List.of(
            AewcysAlchemyRegistries.TIANYUAN_DAOHARMONY_FLOWER,
            AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART
    );
    private static final List<Supplier<? extends Item>> T6_TRIAL_OMINOUS = List.of(
            AewcysAlchemyRegistries.TIANYUAN_DAOHARMONY_FLOWER,
            AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART,
            AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE
    );
    private static final List<Supplier<? extends Item>> T6_ANCIENT = List.of(
            AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS,
            AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART
    );
    private static final List<Supplier<? extends Item>> T6_END_CITY = List.of(
            AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE,
            AewcysAlchemyRegistries.DRAGONBLOOD_AGELESS_GINSENG,
            AewcysAlchemyRegistries.TIANYUAN_DAOHARMONY_FLOWER
    );
    private static final List<Supplier<? extends Item>> T7_TRIAL_OMINOUS = List.of(
            AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS,
            AewcysAlchemyRegistries.TAIYI_IMMORTAL_FLOWER,
            AewcysAlchemyRegistries.CHAOS_VAJRA_MARROW
    );
    private static final List<Supplier<? extends Item>> T7_ANCIENT = List.of(
            AewcysAlchemyRegistries.CHAOS_VAJRA_MARROW,
            AewcysAlchemyRegistries.XUANMING_PRIMORDIAL_ICE_SOUL,
            AewcysAlchemyRegistries.ZIWEI_HEAVEN_FRUIT
    );
    private static final List<Supplier<? extends Item>> T7_END_CITY = List.of(
            AewcysAlchemyRegistries.TAIYI_IMMORTAL_FLOWER,
            AewcysAlchemyRegistries.ZIWEI_HEAVEN_FRUIT,
            AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS
    );

    private static final Map<ResourceLocation, ChestDropProfile> PROFILES = buildProfiles();

    public SpiritHerbChestLootModifier(LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ChestDropProfile profile = PROFILES.get(context.getQueriedLootTableId());
        if (profile == null) {
            return generatedLoot;
        }
        ItemStack rolled = rollChestHerb(profile, context.getRandom());
        if (!rolled.isEmpty()) {
            generatedLoot.add(rolled);
        }
        return generatedLoot;
    }

    /**
     * Performs a single mutually exclusive roll against {@code profile} and returns at most 1 herb stack.
     */
    public static ItemStack rollChestHerb(ChestDropProfile profile, RandomSource random) {
        float roll = random.nextFloat();
        float cumulative = 0.0f;
        for (LootSegment segment : profile.segments()) {
            cumulative += segment.probability();
            if (roll < cumulative) {
                List<Supplier<? extends Item>> pool = segment.candidates();
                if (pool.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                Item chosen = pool.get(random.nextInt(pool.size())).get();
                // Chest seedlings drop as Mature (65%) or Damaged/Sprout (35%), never Century
                HerbMaturityData.Tier maturity = random.nextFloat() < 0.65f
                        ? HerbMaturityData.Tier.MATURE
                        : HerbMaturityData.Tier.DAMAGED;
                return HerbMaturityData.createStack(chosen, maturity, 1);
            }
        }
        return ItemStack.EMPTY;
    }

    public static ChestDropProfile getProfile(ResourceKey<LootTable> lootTableKey) {
        return PROFILES.get(lootTableKey.location());
    }

    public static Map<ResourceLocation, ChestDropProfile> allProfiles() {
        return PROFILES;
    }

    @Override
    public MapCodec<? extends LootModifier> codec() {
        return CODEC;
    }

    private static Map<ResourceLocation, ChestDropProfile> buildProfiles() {
        Map<ResourceLocation, ChestDropProfile> map = new java.util.HashMap<>();

        // Early villages: 10.0% total (8.5% T1 + 1.5% T2)
        ChestDropProfile villageProfile = new ChestDropProfile(List.of(
                new LootSegment(0.085f, T1_VILLAGE),
                new LootSegment(0.015f, T2_VILLAGE)
        ));
        for (ResourceKey<LootTable> villageKey : List.of(
                BuiltInLootTables.VILLAGE_WEAPONSMITH, BuiltInLootTables.VILLAGE_TOOLSMITH,
                BuiltInLootTables.VILLAGE_ARMORER, BuiltInLootTables.VILLAGE_CARTOGRAPHER,
                BuiltInLootTables.VILLAGE_MASON, BuiltInLootTables.VILLAGE_SHEPHERD,
                BuiltInLootTables.VILLAGE_BUTCHER, BuiltInLootTables.VILLAGE_FLETCHER,
                BuiltInLootTables.VILLAGE_FISHER, BuiltInLootTables.VILLAGE_TANNERY,
                BuiltInLootTables.VILLAGE_TEMPLE, BuiltInLootTables.VILLAGE_DESERT_HOUSE,
                BuiltInLootTables.VILLAGE_PLAINS_HOUSE, BuiltInLootTables.VILLAGE_TAIGA_HOUSE,
                BuiltInLootTables.VILLAGE_SNOWY_HOUSE, BuiltInLootTables.VILLAGE_SAVANNA_HOUSE
        )) {
            map.put(villageKey.location(), villageProfile);
        }

        // Ruined portal / shipwrecks: 12.0% (6.0% T1 + 4.5% T2 + 1.5% T3)
        map.put(BuiltInLootTables.RUINED_PORTAL.location(), new ChestDropProfile(List.of(
                new LootSegment(0.060f, List.of(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB, AewcysAlchemyRegistries.IRONBONE_VINE)),
                new LootSegment(0.045f, T2_WARM_DRY),
                new LootSegment(0.015f, List.of(AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE))
        )));
        ChestDropProfile shipwreckProfile = new ChestDropProfile(List.of(
                new LootSegment(0.060f, List.of(AewcysAlchemyRegistries.DEWDROP_HERB, AewcysAlchemyRegistries.NECTAR_MOSS)),
                new LootSegment(0.045f, T2_COLD_OCEAN),
                new LootSegment(0.015f, T3_OCEAN)
        ));
        map.put(BuiltInLootTables.SHIPWRECK_SUPPLY.location(), shipwreckProfile);
        map.put(BuiltInLootTables.SHIPWRECK_TREASURE.location(), shipwreckProfile);
        map.put(BuiltInLootTables.SHIPWRECK_MAP.location(), shipwreckProfile);

        // Underwater ruins: 14.0% (6.0% T1-2 + 5.0% T3 + 3.0% T4 Bloodjade Coral Zhi)
        ChestDropProfile oceanRuinProfile = new ChestDropProfile(List.of(
                new LootSegment(0.060f, List.of(AewcysAlchemyRegistries.DEWDROP_HERB, AewcysAlchemyRegistries.FROSTJADE_ORCHID)),
                new LootSegment(0.050f, T3_OCEAN),
                new LootSegment(0.030f, List.of(AewcysAlchemyRegistries.BLOODJADE_CORAL_ZHI))
        ));
        map.put(BuiltInLootTables.UNDERWATER_RUIN_SMALL.location(), oceanRuinProfile);
        map.put(BuiltInLootTables.UNDERWATER_RUIN_BIG.location(), oceanRuinProfile);

        // Mineshaft: 12.0% (6.0% T1-2 + 4.5% T3 + 1.5% T4)
        map.put(BuiltInLootTables.ABANDONED_MINESHAFT.location(), new ChestDropProfile(List.of(
                new LootSegment(0.060f, List.of(AewcysAlchemyRegistries.IRONBONE_VINE, AewcysAlchemyRegistries.STONEMARROW_MUSHROOM)),
                new LootSegment(0.045f, T3_CAVE),
                new LootSegment(0.015f, T4_MINESHAFT)
        )));

        // Pillager outpost / Buried treasure: 15.0% (8.0% T2 + 5.5% T3 + 1.5% T4)
        ChestDropProfile explorationMidProfile = new ChestDropProfile(List.of(
                new LootSegment(0.080f, T2_VILLAGE),
                new LootSegment(0.055f, T3_HIGHLAND),
                new LootSegment(0.015f, List.of(AewcysAlchemyRegistries.BLOODJADE_CORAL_ZHI, AewcysAlchemyRegistries.VAJRA_BODHI_LEAF))
        ));
        map.put(BuiltInLootTables.PILLAGER_OUTPOST.location(), explorationMidProfile);
        map.put(BuiltInLootTables.BURIED_TREASURE.location(), explorationMidProfile);

        // Desert Pyramid / Jungle Temple: 16.0% (5.0% T2 + 5.5% T3 + 4.5% T4 + 1.0% T5)
        ChestDropProfile templeProfile = new ChestDropProfile(List.of(
                new LootSegment(0.050f, T2_WARM_DRY),
                new LootSegment(0.055f, T3_TEMPLE),
                new LootSegment(0.045f, T4_TEMPLE),
                new LootSegment(0.010f, List.of(AewcysAlchemyRegistries.ZIXIAO_ORCHID))
        ));
        map.put(BuiltInLootTables.DESERT_PYRAMID.location(), templeProfile);
        map.put(BuiltInLootTables.JUNGLE_TEMPLE.location(), templeProfile);

        // Woodland Mansion: 15.0% (6.0% T3 + 6.0% T4 + 3.0% T5)
        map.put(BuiltInLootTables.WOODLAND_MANSION.location(), new ChestDropProfile(List.of(
                new LootSegment(0.060f, T3_HIGHLAND),
                new LootSegment(0.060f, T4_TEMPLE),
                new LootSegment(0.030f, T5_TEMPLE)
        )));

        // Nether Bridge: 15.0% (7.0% T3 + 5.0% T4 + 3.0% T5)
        map.put(BuiltInLootTables.NETHER_BRIDGE.location(), new ChestDropProfile(List.of(
                new LootSegment(0.070f, List.of(AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE)),
                new LootSegment(0.050f, List.of(AewcysAlchemyRegistries.NETHER_MOSS)),
                new LootSegment(0.030f, T5_NETHER)
        )));

        // ==================== Endgame High-Risk Chests (T6-7 Exclusive: ~1.4% - 2.4%) ====================
        // Stronghold Library: T6 1.5%, T7 0.0%, T4-5 8.0%
        map.put(BuiltInLootTables.STRONGHOLD_LIBRARY.location(), new ChestDropProfile(List.of(
                new LootSegment(0.015f, T6_LIBRARY),
                new LootSegment(0.080f, List.of(AewcysAlchemyRegistries.VAJRA_BODHI_LEAF, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI))
        )));

        // Stronghold Crossing / Corridor: T6 1.0%, T7 0.4%, T3-5 6.0%
        ChestDropProfile strongholdCorridorProfile = new ChestDropProfile(List.of(
                new LootSegment(0.004f, List.of(AewcysAlchemyRegistries.TAIYI_IMMORTAL_FLOWER)),
                new LootSegment(0.010f, T6_STRONGHOLD),
                new LootSegment(0.060f, List.of(AewcysAlchemyRegistries.DARKSCALE_FERN, AewcysAlchemyRegistries.VAJRA_BODHI_LEAF, AewcysAlchemyRegistries.ZIXIAO_ORCHID))
        ));
        map.put(BuiltInLootTables.STRONGHOLD_CROSSING.location(), strongholdCorridorProfile);
        map.put(BuiltInLootTables.STRONGHOLD_CORRIDOR.location(), strongholdCorridorProfile);

        // Bastion Regular: T6 0.9%, T7 0.5%, T3-5 7.0%
        ChestDropProfile bastionRegularProfile = new ChestDropProfile(List.of(
                new LootSegment(0.005f, List.of(AewcysAlchemyRegistries.UNDYING_PHOENIX_PLUME)),
                new LootSegment(0.009f, List.of(AewcysAlchemyRegistries.SOLAR_TRUEFIRE_ZHI)),
                new LootSegment(0.070f, List.of(AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE, AewcysAlchemyRegistries.NETHER_MOSS, AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS))
        ));
        map.put(BuiltInLootTables.BASTION_OTHER.location(), bastionRegularProfile);
        map.put(BuiltInLootTables.BASTION_BRIDGE.location(), bastionRegularProfile);
        map.put(BuiltInLootTables.BASTION_HOGLIN_STABLE.location(), bastionRegularProfile);

        // Bastion Treasure: T6 1.3%, T7 0.8%, T4-5 10.0%
        map.put(BuiltInLootTables.BASTION_TREASURE.location(), new ChestDropProfile(List.of(
                new LootSegment(0.008f, List.of(AewcysAlchemyRegistries.UNDYING_PHOENIX_PLUME)),
                new LootSegment(0.013f, List.of(AewcysAlchemyRegistries.SOLAR_TRUEFIRE_ZHI)),
                new LootSegment(0.100f, List.of(AewcysAlchemyRegistries.NETHER_MOSS, AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS))
        )));

        // Trial Chambers Normal Vault: T6 1.0%, T7 0.4%, T3-5 8.0%
        map.put(BuiltInLootTables.TRIAL_CHAMBERS_REWARD.location(), new ChestDropProfile(List.of(
                new LootSegment(0.004f, List.of(AewcysAlchemyRegistries.ZIWEI_HEAVEN_FRUIT)),
                new LootSegment(0.010f, T6_TRIAL_NORMAL),
                new LootSegment(0.080f, List.of(AewcysAlchemyRegistries.THUNDERVEIN_VINE, AewcysAlchemyRegistries.VAJRA_BODHI_LEAF, AewcysAlchemyRegistries.ZIXIAO_ORCHID))
        )));

        // Trial Chambers Ominous Vault: T6 1.4%, T7 0.8%, T4-5 12.0%
        map.put(BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS.location(), new ChestDropProfile(List.of(
                new LootSegment(0.008f, T7_TRIAL_OMINOUS),
                new LootSegment(0.014f, T6_TRIAL_OMINOUS),
                new LootSegment(0.120f, List.of(AewcysAlchemyRegistries.THUNDERVEIN_VINE, AewcysAlchemyRegistries.VAJRA_BODHI_LEAF, AewcysAlchemyRegistries.ZIXIAO_ORCHID, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI))
        )));

        // Ancient City Regular: T6 1.1%, T7 0.7%, T4-5 9.0%
        map.put(BuiltInLootTables.ANCIENT_CITY.location(), new ChestDropProfile(List.of(
                new LootSegment(0.007f, T7_ANCIENT),
                new LootSegment(0.011f, T6_ANCIENT),
                new LootSegment(0.090f, T5_ANCIENT)
        )));

        // Ancient City Ice Box: T6 1.5%, T7 0.9%, T4-5 12.0%
        map.put(BuiltInLootTables.ANCIENT_CITY_ICE_BOX.location(), new ChestDropProfile(List.of(
                new LootSegment(0.009f, List.of(AewcysAlchemyRegistries.XUANMING_PRIMORDIAL_ICE_SOUL)),
                new LootSegment(0.015f, List.of(AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS)),
                new LootSegment(0.120f, List.of(AewcysAlchemyRegistries.XUANYIN_ICEMARROW_GRASS, AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS))
        )));

        // End City Treasure: T6 1.3%, T7 0.7%, T5 7.0%
        map.put(BuiltInLootTables.END_CITY_TREASURE.location(), new ChestDropProfile(List.of(
                new LootSegment(0.007f, T7_END_CITY),
                new LootSegment(0.013f, T6_END_CITY),
                new LootSegment(0.070f, List.of(AewcysAlchemyRegistries.STARFALL_FLOWER))
        )));

        return Map.copyOf(map);
    }
}
