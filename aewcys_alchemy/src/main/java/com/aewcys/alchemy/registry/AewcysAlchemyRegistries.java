package com.aewcys.alchemy.registry;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.AlchemyPlaqueData;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.KnownHerbsData;
import com.aewcys.alchemy.api.MedicinalLiquidData;
import com.aewcys.alchemy.api.PillAttributeData;
import com.aewcys.alchemy.api.PillBottleContents;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.BillboardFlowerBlock;
import com.aewcys.alchemy.block.FloatingSpiritHerbBlock;
import com.aewcys.alchemy.block.JiuxiaoThunderFurnaceBlock;
import com.aewcys.alchemy.block.LihuoCrimsonFurnaceBlock;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.SpiritHerbSpec;
import com.aewcys.alchemy.block.StarfallFlowerBlock;
import com.aewcys.alchemy.block.XuanbingJadeFurnaceBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.block.entity.BillboardFlowerBlockEntity;
import com.aewcys.alchemy.item.AlchemyFurnaceBlockItem;
import com.aewcys.alchemy.item.JadeHerbSpadeItem;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.item.PalmFanItem;
import com.aewcys.alchemy.item.PillBottleItem;
import com.aewcys.alchemy.item.PillItem;
import com.aewcys.alchemy.item.RecipePlaqueItem;
import com.aewcys.alchemy.item.SoulFlintAndSteelItem;
import com.aewcys.alchemy.item.SpiritHerbItem;
import com.aewcys.alchemy.item.TimeDialItem;
import com.aewcys.alchemy.loot.SpiritHerbChestLootModifier;
import com.aewcys.alchemy.recipe.AlchemyRecipe;
import com.aewcys.alchemy.worldgen.SpiritHerbClusterConfiguration;
import com.aewcys.alchemy.worldgen.SpiritHerbClusterFeature;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Centralized NeoForge DeferredRegisters for aewcys_alchemy.
 */
public final class AewcysAlchemyRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AewcysAlchemyMod.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AewcysAlchemyMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, AewcysAlchemyMod.MODID);
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIER_SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, AewcysAlchemyMod.MODID);

    public static final DeferredHolder<Feature<?>, SpiritHerbClusterFeature> SPIRIT_HERB_CLUSTER_FEATURE =
            FEATURES.register("spirit_herb_cluster", () -> new SpiritHerbClusterFeature(SpiritHerbClusterConfiguration.CODEC));
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<SpiritHerbChestLootModifier>> SPIRIT_HERB_CHEST_LOOT =
            LOOT_MODIFIER_SERIALIZERS.register("spirit_herb_chest_loot", () -> SpiritHerbChestLootModifier.CODEC);

    public static final DeferredBlock<AlchemyFurnaceBlock> ALCHEMY_FURNACE = BLOCKS.registerBlock(
            "alchemy_furnace",
            AlchemyFurnaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(5.0f, 12.0f)
                    .sound(SoundType.COPPER)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(AlchemyFurnaceBlock.LIT) ? 13 : 0)
                    .requiresCorrectToolForDrops()
    );

    public static final DeferredItem<AlchemyFurnaceBlockItem> ALCHEMY_FURNACE_ITEM = ITEMS.registerItem(
            "alchemy_furnace",
            props -> new AlchemyFurnaceBlockItem(ALCHEMY_FURNACE.get(), props)
    );

    public static final DeferredBlock<LihuoCrimsonFurnaceBlock> LIHUO_CRIMSON_FURNACE = BLOCKS.registerBlock(
            "lihuo_crimson_furnace",
            LihuoCrimsonFurnaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(6.0f, 16.0f)
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(AlchemyFurnaceBlock.LIT) ? 15 : 0)
                    .requiresCorrectToolForDrops()
    );

    public static final DeferredItem<AlchemyFurnaceBlockItem> LIHUO_CRIMSON_FURNACE_ITEM = ITEMS.registerItem(
            "lihuo_crimson_furnace",
            props -> new AlchemyFurnaceBlockItem(LIHUO_CRIMSON_FURNACE.get(), props)
    );

    public static final DeferredBlock<XuanbingJadeFurnaceBlock> XUANBING_JADE_FURNACE = BLOCKS.registerBlock(
            "xuanbing_jade_furnace",
            XuanbingJadeFurnaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.ICE)
                    .strength(6.0f, 18.0f)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(AlchemyFurnaceBlock.LIT) ? 12 : 4)
                    .requiresCorrectToolForDrops()
    );

    public static final DeferredItem<AlchemyFurnaceBlockItem> XUANBING_JADE_FURNACE_ITEM = ITEMS.registerItem(
            "xuanbing_jade_furnace",
            props -> new AlchemyFurnaceBlockItem(XUANBING_JADE_FURNACE.get(), props)
    );

    public static final DeferredBlock<JiuxiaoThunderFurnaceBlock> JIUXIAO_THUNDER_FURNACE = BLOCKS.registerBlock(
            "jiuxiao_thunder_furnace",
            JiuxiaoThunderFurnaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(7.0f, 20.0f)
                    .sound(SoundType.AMETHYST)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(AlchemyFurnaceBlock.LIT) ? 14 : 6)
                    .requiresCorrectToolForDrops()
    );

    public static final DeferredItem<AlchemyFurnaceBlockItem> JIUXIAO_THUNDER_FURNACE_ITEM = ITEMS.registerItem(
            "jiuxiao_thunder_furnace",
            props -> new AlchemyFurnaceBlockItem(JIUXIAO_THUNDER_FURNACE.get(), props)
    );

    public static final DeferredItem<PalmFanItem> PALM_FAN = ITEMS.registerItem(
            "palm_fan",
            props -> new PalmFanItem(props.durability(128))
    );

    public static final DeferredItem<SoulFlintAndSteelItem> SOUL_FLINT_AND_STEEL = ITEMS.registerItem(
            "soul_flint_and_steel",
            props -> new SoulFlintAndSteelItem(props.durability(64))
    );

    public static final DeferredItem<PillBottleItem> PILL_BOTTLE = ITEMS.registerItem(
            "pill_bottle",
            props -> new PillBottleItem(props.stacksTo(1))
    );

    public static final DeferredItem<MedicinalLiquidBottleItem> MEDICINAL_LIQUID_BOTTLE = ITEMS.registerItem(
            "medicinal_liquid_bottle",
            props -> new MedicinalLiquidBottleItem(props.stacksTo(1))
    );

    public static final DeferredItem<JadeHerbSpadeItem> JADE_HERB_SPADE = ITEMS.registerItem(
            "jade_herb_spade",
            props -> new JadeHerbSpadeItem(props.durability(256))
    );

    public static final DeferredItem<TimeDialItem> TIME_DIAL = ITEMS.registerItem(
            "time_dial",
            props -> new TimeDialItem(props.stacksTo(1))
    );

    // 10 Spirit Herb Blocks (Stage 0 sprout / Stage 1 mature / Stage 2 century)
    private static BlockBehaviour.Properties herbProps(int lightCentury) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.PLANT)
                .noCollission()
                .randomTicks()
                .instabreak()
                .sound(SoundType.CROP)
                .pushReaction(PushReaction.DESTROY)
                .lightLevel(state -> state.hasProperty(SpiritHerbBlock.AGE) && state.getValue(SpiritHerbBlock.AGE) >= SpiritHerbBlock.MAX_AGE ? lightCentury : 0);
    }

    public static final DeferredBlock<SpiritHerbBlock> DEWDROP_HERB_BLOCK = BLOCKS.registerBlock(
            "dewdrop_herb", props -> new SpiritHerbBlock(props, SpiritHerbSpec.DEWDROP_HERB), herbProps(3));
    public static final DeferredBlock<SpiritHerbBlock> CRIMSON_BEARD_HERB_BLOCK = BLOCKS.registerBlock(
            "crimson_beard_herb", props -> new SpiritHerbBlock(props, SpiritHerbSpec.CRIMSON_BEARD_HERB), herbProps(4));
    public static final DeferredBlock<SpiritHerbBlock> QINGLING_SPROUT_BLOCK = BLOCKS.registerBlock(
            "qingling_sprout", props -> new SpiritHerbBlock(props, SpiritHerbSpec.QINGLING_SPROUT), herbProps(3));
    public static final DeferredBlock<SpiritHerbBlock> IRONBONE_VINE_BLOCK = BLOCKS.registerBlock(
            "ironbone_vine", props -> new SpiritHerbBlock(props, SpiritHerbSpec.IRONBONE_VINE), herbProps(3));
    public static final DeferredBlock<SpiritHerbBlock> GALE_GRASS_BLOCK = BLOCKS.registerBlock(
            "gale_grass", props -> new SpiritHerbBlock(props, SpiritHerbSpec.GALE_GRASS), herbProps(3));
    public static final DeferredBlock<SpiritHerbBlock> NECTAR_MOSS_BLOCK = BLOCKS.registerBlock(
            "nectar_moss", props -> new SpiritHerbBlock(props, SpiritHerbSpec.NECTAR_MOSS), herbProps(4));

    public static final DeferredBlock<SpiritHerbBlock> CLEARHEART_BAMBOO_SHOOT_BLOCK = BLOCKS.registerBlock(
            "clearheart_bamboo_shoot", props -> new SpiritHerbBlock(props, SpiritHerbSpec.CLEARHEART_BAMBOO_SHOOT), herbProps(3));
    public static final DeferredBlock<BillboardFlowerBlock> TINDER_BLOSSOM_BLOCK = BLOCKS.registerBlock(
            "tinder_blossom",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.TINDER_BLOSSOM, "tinder_blossom",
                    0.34f, 0.58f, 0.66f, 0.42f, 0.74f, 0.86f, 20.0f),
            herbProps(7));
    public static final DeferredBlock<SpiritHerbBlock> YELLOWBUD_GINSENG_BLOCK = BLOCKS.registerBlock(
            "yellowbud_ginseng", props -> new SpiritHerbBlock(props, SpiritHerbSpec.YELLOWBUD_GINSENG), herbProps(4));
    public static final DeferredBlock<BillboardFlowerBlock> FROSTJADE_ORCHID_BLOCK = BLOCKS.registerBlock(
            "frostjade_orchid",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.FROSTJADE_ORCHID, "frostjade_orchid",
                    0.34f, 0.60f, 0.68f, 0.42f, 0.74f, 0.86f, 18.0f),
            herbProps(5));
    public static final DeferredBlock<SpiritHerbBlock> STONEMARROW_MUSHROOM_BLOCK = BLOCKS.registerBlock(
            "stonemarrow_mushroom", props -> new SpiritHerbBlock(props, SpiritHerbSpec.STONEMARROW_MUSHROOM), herbProps(5));
    public static final DeferredBlock<BillboardFlowerBlock> SUNBURST_FLOWER_BLOCK = BLOCKS.registerBlock(
            "sunburst_flower",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.SUNBURST_FLOWER, "sunburst_flower",
                    0.34f, 0.58f, 0.66f, 0.42f, 0.72f, 0.84f, 22.0f),
            herbProps(6));

    public static final DeferredBlock<FloatingSpiritHerbBlock> XUAN_TIDE_LOTUS_BLOCK = BLOCKS.registerBlock(
            "xuan_tide_lotus", props -> new FloatingSpiritHerbBlock(props, SpiritHerbSpec.XUAN_TIDE_LOTUS), herbProps(5));
    public static final DeferredBlock<SpiritHerbBlock> PURPLE_SUN_GINSENG_BLOCK = BLOCKS.registerBlock(
            "purple_sun_ginseng", props -> new SpiritHerbBlock(props, SpiritHerbSpec.PURPLE_SUN_GINSENG), herbProps(5));
    public static final DeferredBlock<SpiritHerbBlock> DARKSCALE_FERN_BLOCK = BLOCKS.registerBlock(
            "darkscale_fern", props -> new SpiritHerbBlock(props, SpiritHerbSpec.DARKSCALE_FERN), herbProps(5));
    public static final DeferredBlock<SpiritHerbBlock> DRAGONBEARD_BLOODVINE_BLOCK = BLOCKS.registerBlock(
            "dragonbeard_bloodvine", props -> new SpiritHerbBlock(props, SpiritHerbSpec.DRAGONBEARD_BLOODVINE), herbProps(6));
    public static final DeferredBlock<SpiritHerbBlock> AZURE_PLUME_GRASS_BLOCK = BLOCKS.registerBlock(
            "azure_plume_grass", props -> new SpiritHerbBlock(props, SpiritHerbSpec.AZURE_PLUME_GRASS), herbProps(6));
    public static final DeferredBlock<BillboardFlowerBlock> ICEHEART_SNOW_LOTUS_BLOCK = BLOCKS.registerBlock(
            "iceheart_snow_lotus",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.ICEHEART_SNOW_LOTUS, "iceheart_snow_lotus",
                    0.32f, 0.56f, 0.64f, 0.44f, 0.76f, 0.88f, 22.0f),
            herbProps(6));

    public static final DeferredBlock<SpiritHerbBlock> NETHER_MOSS_BLOCK = BLOCKS.registerBlock(
            "nether_moss", props -> new SpiritHerbBlock(props, SpiritHerbSpec.NETHER_MOSS), herbProps(6));
    public static final DeferredBlock<SpiritHerbBlock> THUNDERVEIN_VINE_BLOCK = BLOCKS.registerBlock(
            "thundervein_vine", props -> new SpiritHerbBlock(props, SpiritHerbSpec.THUNDERVEIN_VINE), herbProps(7));
    public static final DeferredBlock<SpiritHerbBlock> BLOODJADE_CORAL_ZHI_BLOCK = BLOCKS.registerBlock(
            "bloodjade_coral_zhi", props -> new SpiritHerbBlock(props, SpiritHerbSpec.BLOODJADE_CORAL_ZHI), herbProps(7));
    public static final DeferredBlock<BillboardFlowerBlock> AZURE_LOTUS_FRUIT_BLOCK = BLOCKS.registerBlock(
            "azure_lotus_fruit",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.AZURE_LOTUS_FRUIT, "azure_lotus_fruit",
                    0.34f, 0.58f, 0.66f, 0.44f, 0.76f, 0.88f, 20.0f),
            herbProps(7));
    public static final DeferredBlock<SpiritHerbBlock> XUANYIN_ICEMARROW_GRASS_BLOCK = BLOCKS.registerBlock(
            "xuanyin_icemarrow_grass", props -> new SpiritHerbBlock(props, SpiritHerbSpec.XUANYIN_ICEMARROW_GRASS), herbProps(7));
    public static final DeferredBlock<SpiritHerbBlock> VAJRA_BODHI_LEAF_BLOCK = BLOCKS.registerBlock(
            "vajra_bodhi_leaf", props -> new SpiritHerbBlock(props, SpiritHerbSpec.VAJRA_BODHI_LEAF), herbProps(7));

    public static final DeferredBlock<SpiritHerbBlock> NINE_LEAF_LINGZHI_BLOCK = BLOCKS.registerBlock(
            "nine_leaf_lingzhi", props -> new SpiritHerbBlock(props, SpiritHerbSpec.NINE_LEAF_LINGZHI), herbProps(8));
    public static final DeferredBlock<StarfallFlowerBlock> STARFALL_FLOWER_BLOCK = BLOCKS.registerBlock(
            "starfall_flower", props -> new StarfallFlowerBlock(props, SpiritHerbSpec.STARFALL_FLOWER), herbProps(8));
    public static final DeferredBlock<SpiritHerbBlock> CHIXIAO_PHOENIX_GRASS_BLOCK = BLOCKS.registerBlock(
            "chixiao_phoenix_grass", props -> new SpiritHerbBlock(props, SpiritHerbSpec.CHIXIAO_PHOENIX_GRASS), herbProps(9));
    public static final DeferredBlock<FloatingSpiritHerbBlock> TAIYIN_PURIFYING_LOTUS_BLOCK = BLOCKS.registerBlock(
            "taiyin_purifying_lotus", props -> new FloatingSpiritHerbBlock(props, SpiritHerbSpec.TAIYIN_PURIFYING_LOTUS), herbProps(9));
    public static final DeferredBlock<BillboardFlowerBlock> ZIXIAO_ORCHID_BLOCK = BLOCKS.registerBlock(
            "zixiao_orchid",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.ZIXIAO_ORCHID, "zixiao_orchid",
                    0.34f, 0.62f, 0.70f, 0.44f, 0.74f, 0.86f, 18.0f),
            herbProps(9));
    public static final DeferredBlock<SpiritHerbBlock> ZHENYUE_DARKROOT_BLOCK = BLOCKS.registerBlock(
            "zhenyue_darkroot", props -> new SpiritHerbBlock(props, SpiritHerbSpec.ZHENYUE_DARKROOT), herbProps(8));

    // Tier 6 天品灵草 (6)
    public static final DeferredBlock<SpiritHerbBlock> TAIXU_STARMARROW_VINE_BLOCK = BLOCKS.registerBlock(
            "taixu_starmarrow_vine", props -> new SpiritHerbBlock(props, SpiritHerbSpec.TAIXU_STARMARROW_VINE), herbProps(10));
    public static final DeferredBlock<FloatingSpiritHerbBlock> JIUYOU_PROFOUND_ICE_LOTUS_BLOCK = BLOCKS.registerBlock(
            "jiuyou_profound_ice_lotus", props -> new FloatingSpiritHerbBlock(props, SpiritHerbSpec.JIUYOU_PROFOUND_ICE_LOTUS), herbProps(11));
    public static final DeferredBlock<SpiritHerbBlock> SOLAR_TRUEFIRE_ZHI_BLOCK = BLOCKS.registerBlock(
            "solar_truefire_zhi", props -> new SpiritHerbBlock(props, SpiritHerbSpec.SOLAR_TRUEFIRE_ZHI), herbProps(12));
    public static final DeferredBlock<BillboardFlowerBlock> GREAT_DAO_BODHI_HEART_BLOCK = BLOCKS.registerBlock(
            "great_dao_bodhi_heart",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.GREAT_DAO_BODHI_HEART, "great_dao_bodhi_heart",
                    0.32f, 0.54f, 0.62f, 0.44f, 0.78f, 0.90f, 20.0f),
            herbProps(11));
    public static final DeferredBlock<BillboardFlowerBlock> TIANYUAN_DAOHARMONY_FLOWER_BLOCK = BLOCKS.registerBlock(
            "tianyuan_daoharmony_flower",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.TIANYUAN_DAOHARMONY_FLOWER, "tianyuan_daoharmony_flower",
                    0.34f, 0.60f, 0.68f, 0.44f, 0.78f, 0.90f, 22.0f),
            herbProps(11));
    public static final DeferredBlock<SpiritHerbBlock> DRAGONBLOOD_AGELESS_GINSENG_BLOCK = BLOCKS.registerBlock(
            "dragonblood_ageless_ginseng", props -> new SpiritHerbBlock(props, SpiritHerbSpec.DRAGONBLOOD_AGELESS_GINSENG), herbProps(10));

    // Tier 7 仙品灵草 (6)
    public static final DeferredBlock<FloatingSpiritHerbBlock> PRIMORDIAL_CREATION_LOTUS_BLOCK = BLOCKS.registerBlock(
            "primordial_creation_lotus", props -> new FloatingSpiritHerbBlock(props, SpiritHerbSpec.PRIMORDIAL_CREATION_LOTUS), herbProps(14));
    public static final DeferredBlock<BillboardFlowerBlock> TAIYI_IMMORTAL_FLOWER_BLOCK = BLOCKS.registerBlock(
            "taiyi_immortal_flower",
            props -> new BillboardFlowerBlock(props, SpiritHerbSpec.TAIYI_IMMORTAL_FLOWER, "taiyi_immortal_flower",
                    0.34f, 0.62f, 0.70f, 0.44f, 0.78f, 0.92f, 18.0f),
            herbProps(14));
    public static final DeferredBlock<SpiritHerbBlock> UNDYING_PHOENIX_PLUME_BLOCK = BLOCKS.registerBlock(
            "undying_phoenix_plume", props -> new SpiritHerbBlock(props, SpiritHerbSpec.UNDYING_PHOENIX_PLUME), herbProps(14));
    public static final DeferredBlock<SpiritHerbBlock> XUANMING_PRIMORDIAL_ICE_SOUL_BLOCK = BLOCKS.registerBlock(
            "xuanming_primordial_ice_soul", props -> new SpiritHerbBlock(props, SpiritHerbSpec.XUANMING_PRIMORDIAL_ICE_SOUL), herbProps(13));
    public static final DeferredBlock<SpiritHerbBlock> ZIWEI_HEAVEN_FRUIT_BLOCK = BLOCKS.registerBlock(
            "ziwei_heaven_fruit", props -> new SpiritHerbBlock(props, SpiritHerbSpec.ZIWEI_HEAVEN_FRUIT), herbProps(13));
    public static final DeferredBlock<SpiritHerbBlock> CHAOS_VAJRA_MARROW_BLOCK = BLOCKS.registerBlock(
            "chaos_vajra_marrow", props -> new SpiritHerbBlock(props, SpiritHerbSpec.CHAOS_VAJRA_MARROW), herbProps(13));

    // 42 Spirit Herb Items (dual-purpose: normal right-click taste, sneak+right-click transplant)
    public static final DeferredItem<SpiritHerbItem> DEWDROP_HERB = ITEMS.registerItem(
            "dewdrop_herb", props -> new SpiritHerbItem(DEWDROP_HERB_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> CRIMSON_BEARD_HERB = ITEMS.registerItem(
            "crimson_beard_herb", props -> new SpiritHerbItem(CRIMSON_BEARD_HERB_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> QINGLING_SPROUT = ITEMS.registerItem(
            "qingling_sprout", props -> new SpiritHerbItem(QINGLING_SPROUT_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> IRONBONE_VINE = ITEMS.registerItem(
            "ironbone_vine", props -> new SpiritHerbItem(IRONBONE_VINE_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> GALE_GRASS = ITEMS.registerItem(
            "gale_grass", props -> new SpiritHerbItem(GALE_GRASS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> NECTAR_MOSS = ITEMS.registerItem(
            "nectar_moss", props -> new SpiritHerbItem(NECTAR_MOSS_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> CLEARHEART_BAMBOO_SHOOT = ITEMS.registerItem(
            "clearheart_bamboo_shoot", props -> new SpiritHerbItem(CLEARHEART_BAMBOO_SHOOT_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> TINDER_BLOSSOM = ITEMS.registerItem(
            "tinder_blossom", props -> new SpiritHerbItem(TINDER_BLOSSOM_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> YELLOWBUD_GINSENG = ITEMS.registerItem(
            "yellowbud_ginseng", props -> new SpiritHerbItem(YELLOWBUD_GINSENG_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> FROSTJADE_ORCHID = ITEMS.registerItem(
            "frostjade_orchid", props -> new SpiritHerbItem(FROSTJADE_ORCHID_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> STONEMARROW_MUSHROOM = ITEMS.registerItem(
            "stonemarrow_mushroom", props -> new SpiritHerbItem(STONEMARROW_MUSHROOM_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> SUNBURST_FLOWER = ITEMS.registerItem(
            "sunburst_flower", props -> new SpiritHerbItem(SUNBURST_FLOWER_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> XUAN_TIDE_LOTUS = ITEMS.registerItem(
            "xuan_tide_lotus", props -> new SpiritHerbItem(XUAN_TIDE_LOTUS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> PURPLE_SUN_GINSENG = ITEMS.registerItem(
            "purple_sun_ginseng", props -> new SpiritHerbItem(PURPLE_SUN_GINSENG_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> DARKSCALE_FERN = ITEMS.registerItem(
            "darkscale_fern", props -> new SpiritHerbItem(DARKSCALE_FERN_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> DRAGONBEARD_BLOODVINE = ITEMS.registerItem(
            "dragonbeard_bloodvine", props -> new SpiritHerbItem(DRAGONBEARD_BLOODVINE_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> AZURE_PLUME_GRASS = ITEMS.registerItem(
            "azure_plume_grass", props -> new SpiritHerbItem(AZURE_PLUME_GRASS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> ICEHEART_SNOW_LOTUS = ITEMS.registerItem(
            "iceheart_snow_lotus", props -> new SpiritHerbItem(ICEHEART_SNOW_LOTUS_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> NETHER_MOSS = ITEMS.registerItem(
            "nether_moss", props -> new SpiritHerbItem(NETHER_MOSS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> THUNDERVEIN_VINE = ITEMS.registerItem(
            "thundervein_vine", props -> new SpiritHerbItem(THUNDERVEIN_VINE_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> BLOODJADE_CORAL_ZHI = ITEMS.registerItem(
            "bloodjade_coral_zhi", props -> new SpiritHerbItem(BLOODJADE_CORAL_ZHI_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> AZURE_LOTUS_FRUIT = ITEMS.registerItem(
            "azure_lotus_fruit", props -> new SpiritHerbItem(AZURE_LOTUS_FRUIT_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> XUANYIN_ICEMARROW_GRASS = ITEMS.registerItem(
            "xuanyin_icemarrow_grass", props -> new SpiritHerbItem(XUANYIN_ICEMARROW_GRASS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> VAJRA_BODHI_LEAF = ITEMS.registerItem(
            "vajra_bodhi_leaf", props -> new SpiritHerbItem(VAJRA_BODHI_LEAF_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> NINE_LEAF_LINGZHI = ITEMS.registerItem(
            "nine_leaf_lingzhi", props -> new SpiritHerbItem(NINE_LEAF_LINGZHI_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> STARFALL_FLOWER = ITEMS.registerItem(
            "starfall_flower", props -> new SpiritHerbItem(STARFALL_FLOWER_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> CHIXIAO_PHOENIX_GRASS = ITEMS.registerItem(
            "chixiao_phoenix_grass", props -> new SpiritHerbItem(CHIXIAO_PHOENIX_GRASS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> TAIYIN_PURIFYING_LOTUS = ITEMS.registerItem(
            "taiyin_purifying_lotus", props -> new SpiritHerbItem(TAIYIN_PURIFYING_LOTUS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> ZIXIAO_ORCHID = ITEMS.registerItem(
            "zixiao_orchid", props -> new SpiritHerbItem(ZIXIAO_ORCHID_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> ZHENYUE_DARKROOT = ITEMS.registerItem(
            "zhenyue_darkroot", props -> new SpiritHerbItem(ZHENYUE_DARKROOT_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> TAIXU_STARMARROW_VINE = ITEMS.registerItem(
            "taixu_starmarrow_vine", props -> new SpiritHerbItem(TAIXU_STARMARROW_VINE_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> JIUYOU_PROFOUND_ICE_LOTUS = ITEMS.registerItem(
            "jiuyou_profound_ice_lotus", props -> new SpiritHerbItem(JIUYOU_PROFOUND_ICE_LOTUS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> SOLAR_TRUEFIRE_ZHI = ITEMS.registerItem(
            "solar_truefire_zhi", props -> new SpiritHerbItem(SOLAR_TRUEFIRE_ZHI_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> GREAT_DAO_BODHI_HEART = ITEMS.registerItem(
            "great_dao_bodhi_heart", props -> new SpiritHerbItem(GREAT_DAO_BODHI_HEART_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> TIANYUAN_DAOHARMONY_FLOWER = ITEMS.registerItem(
            "tianyuan_daoharmony_flower", props -> new SpiritHerbItem(TIANYUAN_DAOHARMONY_FLOWER_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> DRAGONBLOOD_AGELESS_GINSENG = ITEMS.registerItem(
            "dragonblood_ageless_ginseng", props -> new SpiritHerbItem(DRAGONBLOOD_AGELESS_GINSENG_BLOCK, props));

    public static final DeferredItem<SpiritHerbItem> PRIMORDIAL_CREATION_LOTUS = ITEMS.registerItem(
            "primordial_creation_lotus", props -> new SpiritHerbItem(PRIMORDIAL_CREATION_LOTUS_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> TAIYI_IMMORTAL_FLOWER = ITEMS.registerItem(
            "taiyi_immortal_flower", props -> new SpiritHerbItem(TAIYI_IMMORTAL_FLOWER_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> UNDYING_PHOENIX_PLUME = ITEMS.registerItem(
            "undying_phoenix_plume", props -> new SpiritHerbItem(UNDYING_PHOENIX_PLUME_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> XUANMING_PRIMORDIAL_ICE_SOUL = ITEMS.registerItem(
            "xuanming_primordial_ice_soul", props -> new SpiritHerbItem(XUANMING_PRIMORDIAL_ICE_SOUL_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> ZIWEI_HEAVEN_FRUIT = ITEMS.registerItem(
            "ziwei_heaven_fruit", props -> new SpiritHerbItem(ZIWEI_HEAVEN_FRUIT_BLOCK, props));
    public static final DeferredItem<SpiritHerbItem> CHAOS_VAJRA_MARROW = ITEMS.registerItem(
            "chaos_vajra_marrow", props -> new SpiritHerbItem(CHAOS_VAJRA_MARROW_BLOCK, props));

    public static java.util.List<DeferredItem<SpiritHerbItem>> allSpiritHerbs() {
        return java.util.List.of(
                DEWDROP_HERB, CRIMSON_BEARD_HERB, QINGLING_SPROUT, IRONBONE_VINE, GALE_GRASS, NECTAR_MOSS,
                CLEARHEART_BAMBOO_SHOOT, TINDER_BLOSSOM, YELLOWBUD_GINSENG, FROSTJADE_ORCHID, STONEMARROW_MUSHROOM, SUNBURST_FLOWER,
                XUAN_TIDE_LOTUS, PURPLE_SUN_GINSENG, DARKSCALE_FERN, DRAGONBEARD_BLOODVINE, AZURE_PLUME_GRASS, ICEHEART_SNOW_LOTUS,
                NETHER_MOSS, THUNDERVEIN_VINE, BLOODJADE_CORAL_ZHI, AZURE_LOTUS_FRUIT, XUANYIN_ICEMARROW_GRASS, VAJRA_BODHI_LEAF,
                NINE_LEAF_LINGZHI, STARFALL_FLOWER, CHIXIAO_PHOENIX_GRASS, TAIYIN_PURIFYING_LOTUS, ZIXIAO_ORCHID, ZHENYUE_DARKROOT,
                TAIXU_STARMARROW_VINE, JIUYOU_PROFOUND_ICE_LOTUS, SOLAR_TRUEFIRE_ZHI, GREAT_DAO_BODHI_HEART, TIANYUAN_DAOHARMONY_FLOWER, DRAGONBLOOD_AGELESS_GINSENG,
                PRIMORDIAL_CREATION_LOTUS, TAIYI_IMMORTAL_FLOWER, UNDYING_PHOENIX_PLUME, XUANMING_PRIMORDIAL_ICE_SOUL, ZIWEI_HEAVEN_FRUIT, CHAOS_VAJRA_MARROW
        );
    }

    // Tier 1 凡品丹药 (8)
    public static final DeferredItem<PillItem> VITALITY_PILL = ITEMS.registerItem(
            "vitality_pill", props -> new PillItem(props, PillItem.PillKind.VITALITY));
    public static final DeferredItem<PillItem> QI_GATHERING_PILL = ITEMS.registerItem(
            "qi_gathering_pill", props -> new PillItem(props, PillItem.PillKind.QI_GATHERING));
    public static final DeferredItem<PillItem> MERIDIAN_OPENING_PILL = ITEMS.registerItem(
            "meridian_opening_pill", props -> new PillItem(props, PillItem.PillKind.MERIDIAN_OPENING));
    public static final DeferredItem<PillItem> GALE_STRIDE_PILL = ITEMS.registerItem(
            "gale_stride_pill", props -> new PillItem(props, PillItem.PillKind.GALE_STRIDE));
    public static final DeferredItem<PillItem> MORTAL_BONE_TEMPER_PILL = ITEMS.registerItem(
            "mortal_bone_temper_pill", props -> new PillItem(props, PillItem.PillKind.MORTAL_BONE_TEMPER));
    public static final DeferredItem<PillItem> NECTAR_DETOX_PILL = ITEMS.registerItem(
            "nectar_detox_pill", props -> new PillItem(props, PillItem.PillKind.NECTAR_DETOX));
    public static final DeferredItem<PillItem> CRIMSON_VIGOR_PILL = ITEMS.registerItem(
            "crimson_vigor_pill", props -> new PillItem(props, PillItem.PillKind.CRIMSON_VIGOR));
    public static final DeferredItem<PillItem> CONDENSED_WATER_PILL = ITEMS.registerItem(
            "condensed_water_pill", props -> new PillItem(props, PillItem.PillKind.CONDENSED_WATER));

    // Tier 2 黄品丹药 (8)
    public static final DeferredItem<PillItem> QINGLING_PILL = ITEMS.registerItem(
            "qingling_pill", props -> new PillItem(props, PillItem.PillKind.QINGLING));
    public static final DeferredItem<PillItem> FROSTJADE_SPIRIT_PILL = ITEMS.registerItem(
            "frostjade_spirit_pill", props -> new PillItem(props, PillItem.PillKind.FROSTJADE_SPIRIT));
    public static final DeferredItem<PillItem> YELLOWBUD_PILL = ITEMS.registerItem(
            "yellowbud_pill", props -> new PillItem(props, PillItem.PillKind.YELLOWBUD));
    public static final DeferredItem<PillItem> FOUNDATION_PILL = ITEMS.registerItem(
            "foundation_pill", props -> new PillItem(props, PillItem.PillKind.FOUNDATION));
    public static final DeferredItem<PillItem> LIHUO_SURGE_PILL = ITEMS.registerItem(
            "lihuo_surge_pill", props -> new PillItem(props, PillItem.PillKind.LIHUO_SURGE));
    public static final DeferredItem<PillItem> YELLOW_FORTIFY_PILL = ITEMS.registerItem(
            "yellow_fortify_pill", props -> new PillItem(props, PillItem.PillKind.YELLOW_FORTIFY));
    public static final DeferredItem<PillItem> ENLIGHTENMENT_PILL = ITEMS.registerItem(
            "enlightenment_pill", props -> new PillItem(props, PillItem.PillKind.ENLIGHTENMENT));
    public static final DeferredItem<PillItem> ICEHEART_WIND_PILL = ITEMS.registerItem(
            "iceheart_wind_pill", props -> new PillItem(props, PillItem.PillKind.ICEHEART_WIND));

    // Tier 3 玄品丹药 (8)
    public static final DeferredItem<PillItem> BIXIE_PILL = ITEMS.registerItem(
            "bixie_pill", props -> new PillItem(props, PillItem.PillKind.BIXIE));
    public static final DeferredItem<PillItem> DRAGONBLOOD_RESTORE_PILL = ITEMS.registerItem(
            "dragonblood_restore_pill", props -> new PillItem(props, PillItem.PillKind.DRAGONBLOOD_RESTORE));
    public static final DeferredItem<PillItem> PURPLE_SUN_CONDENSE_PILL = ITEMS.registerItem(
            "purple_sun_condense_pill", props -> new PillItem(props, PillItem.PillKind.PURPLE_SUN_CONDENSE));
    public static final DeferredItem<PillItem> GOLDEN_CORE_PILL = ITEMS.registerItem(
            "golden_core_pill", props -> new PillItem(props, PillItem.PillKind.GOLDEN_CORE));
    public static final DeferredItem<PillItem> AZURE_PLUME_WIND_PILL = ITEMS.registerItem(
            "azure_plume_wind_pill", props -> new PillItem(props, PillItem.PillKind.AZURE_PLUME_WIND));
    public static final DeferredItem<PillItem> DARKSCALE_TEMPER_PILL = ITEMS.registerItem(
            "darkscale_temper_pill", props -> new PillItem(props, PillItem.PillKind.DARKSCALE_TEMPER));
    public static final DeferredItem<PillItem> PURPLE_SUN_LONGEVITY_PILL = ITEMS.registerItem(
            "purple_sun_longevity_pill", props -> new PillItem(props, PillItem.PillKind.PURPLE_SUN_LONGEVITY));
    public static final DeferredItem<PillItem> XUANCHAO_ICE_PILL = ITEMS.registerItem(
            "xuanchao_ice_pill", props -> new PillItem(props, PillItem.PillKind.XUANCHAO_ICE));

    // Tier 4 极品丹药 (8)
    public static final DeferredItem<PillItem> SPIRIT_PILL = ITEMS.registerItem(
            "spirit_pill", props -> new PillItem(props, PillItem.PillKind.SPIRIT));
    public static final DeferredItem<PillItem> AZURE_LOTUS_NASCENT_PILL = ITEMS.registerItem(
            "azure_lotus_nascent_pill", props -> new PillItem(props, PillItem.PillKind.AZURE_LOTUS_NASCENT));
    public static final DeferredItem<PillItem> NASCENT_SOUL_PILL = ITEMS.registerItem(
            "nascent_soul_pill", props -> new PillItem(props, PillItem.PillKind.NASCENT_SOUL));
    public static final DeferredItem<PillItem> THUNDERVEIN_BREAKER_PILL = ITEMS.registerItem(
            "thundervein_breaker_pill", props -> new PillItem(props, PillItem.PillKind.THUNDERVEIN_BREAKER));
    public static final DeferredItem<PillItem> BLOODJADE_BONE_PILL = ITEMS.registerItem(
            "bloodjade_bone_pill", props -> new PillItem(props, PillItem.PillKind.BLOODJADE_BONE));
    public static final DeferredItem<PillItem> NETHER_DEMON_QUELL_PILL = ITEMS.registerItem(
            "nether_demon_quell_pill", props -> new PillItem(props, PillItem.PillKind.NETHER_DEMON_QUELL));
    public static final DeferredItem<PillItem> BODHI_ENLIGHTENMENT_PILL = ITEMS.registerItem(
            "bodhi_enlightenment_pill", props -> new PillItem(props, PillItem.PillKind.BODHI_ENLIGHTENMENT));
    public static final DeferredItem<PillItem> XUANYIN_COLD_MARROW_PILL = ITEMS.registerItem(
            "xuanyin_cold_marrow_pill", props -> new PillItem(props, PillItem.PillKind.XUANYIN_COLD_MARROW));

    // Tier 5 灵品丹药 (8)
    public static final DeferredItem<PillItem> NINE_TURN_PILL = ITEMS.registerItem(
            "nine_turn_pill", props -> new PillItem(props, PillItem.PillKind.NINE_TURN));
    public static final DeferredItem<PillItem> TAIXUAN_REVIVE_PILL = ITEMS.registerItem(
            "taixuan_revive_pill", props -> new PillItem(props, PillItem.PillKind.TAIXUAN_REVIVE));
    public static final DeferredItem<PillItem> DEITY_TRANSFORM_PILL = ITEMS.registerItem(
            "deity_transform_pill", props -> new PillItem(props, PillItem.PillKind.DEITY_TRANSFORM));
    public static final DeferredItem<PillItem> CHIXIAO_SKYBURN_PILL = ITEMS.registerItem(
            "chixiao_skyburn_pill", props -> new PillItem(props, PillItem.PillKind.CHIXIAO_SKYBURN));
    public static final DeferredItem<PillItem> ZHENYUE_IMMORTAL_BODY_PILL = ITEMS.registerItem(
            "zhenyue_immortal_body_pill", props -> new PillItem(props, PillItem.PillKind.ZHENYUE_IMMORTAL_BODY));
    public static final DeferredItem<PillItem> TAIYIN_DUST_CLEANSE_PILL = ITEMS.registerItem(
            "taiyin_dust_cleanse_pill", props -> new PillItem(props, PillItem.PillKind.TAIYIN_DUST_CLEANSE));
    public static final DeferredItem<PillItem> NINE_LEAF_LONGEVITY_PILL = ITEMS.registerItem(
            "nine_leaf_longevity_pill", props -> new PillItem(props, PillItem.PillKind.NINE_LEAF_LONGEVITY));
    public static final DeferredItem<PillItem> STARFALL_PURIFY_PILL = ITEMS.registerItem(
            "starfall_purify_pill", props -> new PillItem(props, PillItem.PillKind.STARFALL_PURIFY));

    // Tier 6 天品丹药 (8 + 异变紫霄神丹)
    public static final DeferredItem<PillItem> TAIXU_STAR_PILL = ITEMS.registerItem(
            "taixu_star_pill", props -> new PillItem(props, PillItem.PillKind.TAIXU_STAR));
    public static final DeferredItem<PillItem> VIOLET_HEAVEN_PILL = ITEMS.registerItem(
            "violet_heaven_pill", props -> new PillItem(props, PillItem.PillKind.VIOLET_HEAVEN));
    public static final DeferredItem<PillItem> JIUYOU_MERIDIAN_PILL = ITEMS.registerItem(
            "jiuyou_meridian_pill", props -> new PillItem(props, PillItem.PillKind.JIUYOU_MERIDIAN));
    public static final DeferredItem<PillItem> TIANYUAN_HARMONY_QI_PILL = ITEMS.registerItem(
            "tianyuan_harmony_qi_pill", props -> new PillItem(props, PillItem.PillKind.TIANYUAN_HARMONY_QI));
    public static final DeferredItem<PillItem> DAO_HARMONY_PILL = ITEMS.registerItem(
            "dao_harmony_pill", props -> new PillItem(props, PillItem.PillKind.DAO_HARMONY));
    public static final DeferredItem<PillItem> SOLAR_TRUEFLAME_PILL = ITEMS.registerItem(
            "solar_trueflame_pill", props -> new PillItem(props, PillItem.PillKind.SOLAR_TRUEFLAME));
    public static final DeferredItem<PillItem> GREAT_DAO_MIND_PILL = ITEMS.registerItem(
            "great_dao_mind_pill", props -> new PillItem(props, PillItem.PillKind.GREAT_DAO_MIND));
    public static final DeferredItem<PillItem> DRAGONBLOOD_LONGEVITY_PILL = ITEMS.registerItem(
            "dragonblood_longevity_pill", props -> new PillItem(props, PillItem.PillKind.DRAGONBLOOD_LONGEVITY));
    public static final DeferredItem<PillItem> TAIXU_SPIRIT_WASH_PILL = ITEMS.registerItem(
            "taixu_spirit_wash_pill", props -> new PillItem(props, PillItem.PillKind.TAIXU_SPIRIT_WASH));

    // Tier 7 仙品丹药 (8 + 终极九霄太乙仙丹) & 废丹
    public static final DeferredItem<PillItem> TAIYI_IMMORTAL_PILL = ITEMS.registerItem(
            "taiyi_immortal_pill", props -> new PillItem(props, PillItem.PillKind.TAIYI_IMMORTAL));
    public static final DeferredItem<PillItem> NIRVANA_UNDYING_PILL = ITEMS.registerItem(
            "nirvana_undying_pill", props -> new PillItem(props, PillItem.PillKind.NIRVANA_UNDYING));
    public static final DeferredItem<PillItem> ZIWEI_CREATION_PILL = ITEMS.registerItem(
            "ziwei_creation_pill", props -> new PillItem(props, PillItem.PillKind.ZIWEI_CREATION));
    public static final DeferredItem<PillItem> ASCENSION_TRIBULATION_PILL = ITEMS.registerItem(
            "ascension_tribulation_pill", props -> new PillItem(props, PillItem.PillKind.ASCENSION_TRIBULATION));
    public static final DeferredItem<PillItem> ZIWEI_STAR_DOME_PILL = ITEMS.registerItem(
            "ziwei_star_dome_pill", props -> new PillItem(props, PillItem.PillKind.ZIWEI_STAR_DOME));
    public static final DeferredItem<PillItem> CHAOS_SAINT_BODY_PILL = ITEMS.registerItem(
            "chaos_saint_body_pill", props -> new PillItem(props, PillItem.PillKind.CHAOS_SAINT_BODY));
    public static final DeferredItem<PillItem> TAICHU_IMMACULATE_PILL = ITEMS.registerItem(
            "taichu_immaculate_pill", props -> new PillItem(props, PillItem.PillKind.TAICHU_IMMACULATE));
    public static final DeferredItem<PillItem> TAIYI_LONGEVITY_PILL = ITEMS.registerItem(
            "taiyi_longevity_pill", props -> new PillItem(props, PillItem.PillKind.TAIYI_LONGEVITY));
    public static final DeferredItem<PillItem> HONGMENG_PHYSIQUE_PILL = ITEMS.registerItem(
            "hongmeng_physique_pill", props -> new PillItem(props, PillItem.PillKind.HONGMENG_PHYSIQUE));

    // 五行灵根丹（1~7 阶 × 金/木/水/火/土 = 35 种独立丹药）
    public static final DeferredItem<PillItem> METAL_ROOT_PILL_T1 = ITEMS.registerItem(
            "metal_root_pill_t1", props -> new PillItem(props, PillItem.PillKind.METAL_ROOT_T1));
    public static final DeferredItem<PillItem> WOOD_ROOT_PILL_T1 = ITEMS.registerItem(
            "wood_root_pill_t1", props -> new PillItem(props, PillItem.PillKind.WOOD_ROOT_T1));
    public static final DeferredItem<PillItem> WATER_ROOT_PILL_T1 = ITEMS.registerItem(
            "water_root_pill_t1", props -> new PillItem(props, PillItem.PillKind.WATER_ROOT_T1));
    public static final DeferredItem<PillItem> FIRE_ROOT_PILL_T1 = ITEMS.registerItem(
            "fire_root_pill_t1", props -> new PillItem(props, PillItem.PillKind.FIRE_ROOT_T1));
    public static final DeferredItem<PillItem> EARTH_ROOT_PILL_T1 = ITEMS.registerItem(
            "earth_root_pill_t1", props -> new PillItem(props, PillItem.PillKind.EARTH_ROOT_T1));

    public static final DeferredItem<PillItem> METAL_ROOT_PILL_T2 = ITEMS.registerItem(
            "metal_root_pill_t2", props -> new PillItem(props, PillItem.PillKind.METAL_ROOT_T2));
    public static final DeferredItem<PillItem> WOOD_ROOT_PILL_T2 = ITEMS.registerItem(
            "wood_root_pill_t2", props -> new PillItem(props, PillItem.PillKind.WOOD_ROOT_T2));
    public static final DeferredItem<PillItem> WATER_ROOT_PILL_T2 = ITEMS.registerItem(
            "water_root_pill_t2", props -> new PillItem(props, PillItem.PillKind.WATER_ROOT_T2));
    public static final DeferredItem<PillItem> FIRE_ROOT_PILL_T2 = ITEMS.registerItem(
            "fire_root_pill_t2", props -> new PillItem(props, PillItem.PillKind.FIRE_ROOT_T2));
    public static final DeferredItem<PillItem> EARTH_ROOT_PILL_T2 = ITEMS.registerItem(
            "earth_root_pill_t2", props -> new PillItem(props, PillItem.PillKind.EARTH_ROOT_T2));

    public static final DeferredItem<PillItem> METAL_ROOT_PILL_T3 = ITEMS.registerItem(
            "metal_root_pill_t3", props -> new PillItem(props, PillItem.PillKind.METAL_ROOT_T3));
    public static final DeferredItem<PillItem> WOOD_ROOT_PILL_T3 = ITEMS.registerItem(
            "wood_root_pill_t3", props -> new PillItem(props, PillItem.PillKind.WOOD_ROOT_T3));
    public static final DeferredItem<PillItem> WATER_ROOT_PILL_T3 = ITEMS.registerItem(
            "water_root_pill_t3", props -> new PillItem(props, PillItem.PillKind.WATER_ROOT_T3));
    public static final DeferredItem<PillItem> FIRE_ROOT_PILL_T3 = ITEMS.registerItem(
            "fire_root_pill_t3", props -> new PillItem(props, PillItem.PillKind.FIRE_ROOT_T3));
    public static final DeferredItem<PillItem> EARTH_ROOT_PILL_T3 = ITEMS.registerItem(
            "earth_root_pill_t3", props -> new PillItem(props, PillItem.PillKind.EARTH_ROOT_T3));

    public static final DeferredItem<PillItem> METAL_ROOT_PILL_T4 = ITEMS.registerItem(
            "metal_root_pill_t4", props -> new PillItem(props, PillItem.PillKind.METAL_ROOT_T4));
    public static final DeferredItem<PillItem> WOOD_ROOT_PILL_T4 = ITEMS.registerItem(
            "wood_root_pill_t4", props -> new PillItem(props, PillItem.PillKind.WOOD_ROOT_T4));
    public static final DeferredItem<PillItem> WATER_ROOT_PILL_T4 = ITEMS.registerItem(
            "water_root_pill_t4", props -> new PillItem(props, PillItem.PillKind.WATER_ROOT_T4));
    public static final DeferredItem<PillItem> FIRE_ROOT_PILL_T4 = ITEMS.registerItem(
            "fire_root_pill_t4", props -> new PillItem(props, PillItem.PillKind.FIRE_ROOT_T4));
    public static final DeferredItem<PillItem> EARTH_ROOT_PILL_T4 = ITEMS.registerItem(
            "earth_root_pill_t4", props -> new PillItem(props, PillItem.PillKind.EARTH_ROOT_T4));

    public static final DeferredItem<PillItem> METAL_ROOT_PILL_T5 = ITEMS.registerItem(
            "metal_root_pill_t5", props -> new PillItem(props, PillItem.PillKind.METAL_ROOT_T5));
    public static final DeferredItem<PillItem> WOOD_ROOT_PILL_T5 = ITEMS.registerItem(
            "wood_root_pill_t5", props -> new PillItem(props, PillItem.PillKind.WOOD_ROOT_T5));
    public static final DeferredItem<PillItem> WATER_ROOT_PILL_T5 = ITEMS.registerItem(
            "water_root_pill_t5", props -> new PillItem(props, PillItem.PillKind.WATER_ROOT_T5));
    public static final DeferredItem<PillItem> FIRE_ROOT_PILL_T5 = ITEMS.registerItem(
            "fire_root_pill_t5", props -> new PillItem(props, PillItem.PillKind.FIRE_ROOT_T5));
    public static final DeferredItem<PillItem> EARTH_ROOT_PILL_T5 = ITEMS.registerItem(
            "earth_root_pill_t5", props -> new PillItem(props, PillItem.PillKind.EARTH_ROOT_T5));

    public static final DeferredItem<PillItem> CHARRED_PILL = ITEMS.registerItem(
            "charred_pill", props -> new PillItem(props, PillItem.PillKind.CHARRED));

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER1 = ITEMS.registerItem(
            "recipe_plaque_tier1",
            props -> new RecipePlaqueItem(props.stacksTo(16), 1)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER2 = ITEMS.registerItem(
            "recipe_plaque_tier2",
            props -> new RecipePlaqueItem(props.stacksTo(16), 2)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER3 = ITEMS.registerItem(
            "recipe_plaque_tier3",
            props -> new RecipePlaqueItem(props.stacksTo(16), 3)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER4 = ITEMS.registerItem(
            "recipe_plaque_tier4",
            props -> new RecipePlaqueItem(props.stacksTo(16), 4)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER5 = ITEMS.registerItem(
            "recipe_plaque_tier5",
            props -> new RecipePlaqueItem(props.stacksTo(16), 5)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER6 = ITEMS.registerItem(
            "recipe_plaque_tier6",
            props -> new RecipePlaqueItem(props.stacksTo(16), 6)
    );

    public static final DeferredItem<RecipePlaqueItem> RECIPE_PLAQUE_TIER7 = ITEMS.registerItem(
            "recipe_plaque_tier7",
            props -> new RecipePlaqueItem(props.stacksTo(16), 7)
    );

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AlchemyFurnaceBlockEntity>> ALCHEMY_FURNACE_BE =
            BLOCK_ENTITIES.register("alchemy_furnace", () -> BlockEntityType.Builder
                    .of(AlchemyFurnaceBlockEntity::new,
                            ALCHEMY_FURNACE.get(),
                            LIHUO_CRIMSON_FURNACE.get(),
                            XUANBING_JADE_FURNACE.get(),
                            JIUXIAO_THUNDER_FURNACE.get())
                    .build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BillboardFlowerBlockEntity>> BILLBOARD_FLOWER_BE =
            BLOCK_ENTITIES.register("billboard_flower", () -> BlockEntityType.Builder
                    .of(BillboardFlowerBlockEntity::new,
                            TINDER_BLOSSOM_BLOCK.get(),
                            FROSTJADE_ORCHID_BLOCK.get(),
                            SUNBURST_FLOWER_BLOCK.get(),
                            ICEHEART_SNOW_LOTUS_BLOCK.get(),
                            AZURE_LOTUS_FRUIT_BLOCK.get(),
                            STARFALL_FLOWER_BLOCK.get(),
                            ZIXIAO_ORCHID_BLOCK.get(),
                            GREAT_DAO_BODHI_HEART_BLOCK.get(),
                            TIANYUAN_DAOHARMONY_FLOWER_BLOCK.get(),
                            TAIYI_IMMORTAL_FLOWER_BLOCK.get())
                    .build(null));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PillQualityData>> PILL_QUALITY =
            DATA_COMPONENTS.register("pill_quality", () -> DataComponentType.<PillQualityData>builder()
                    .persistent(PillQualityData.CODEC)
                    .networkSynchronized(PillQualityData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PillBottleContents>> PILL_BOTTLE_CONTENTS =
            DATA_COMPONENTS.register("pill_bottle_contents", () -> DataComponentType.<PillBottleContents>builder()
                    .persistent(PillBottleContents.CODEC)
                    .networkSynchronized(PillBottleContents.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AlchemyPlaqueData>> ALCHEMY_PLAQUE_DATA =
            DATA_COMPONENTS.register("alchemy_plaque_data", () -> DataComponentType.<AlchemyPlaqueData>builder()
                    .persistent(AlchemyPlaqueData.CODEC)
                    .networkSynchronized(AlchemyPlaqueData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MedicinalLiquidData>> MEDICINAL_LIQUID_DATA =
            DATA_COMPONENTS.register("medicinal_liquid_data", () -> DataComponentType.<MedicinalLiquidData>builder()
                    .persistent(MedicinalLiquidData.CODEC)
                    .networkSynchronized(MedicinalLiquidData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HerbMaturityData>> HERB_MATURITY =
            DATA_COMPONENTS.register("herb_maturity", () -> DataComponentType.<HerbMaturityData>builder()
                    .persistent(HerbMaturityData.CODEC)
                    .networkSynchronized(HerbMaturityData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<RecipeType<?>, RecipeType<AlchemyRecipe>> ALCHEMY_RECIPE_TYPE =
            RECIPE_TYPES.register("alchemy", () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "alchemy")));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AlchemyRecipe>> ALCHEMY_RECIPE_SERIALIZER =
            RECIPE_SERIALIZERS.register("alchemy", AlchemyRecipe.Serializer::new);

    public static final Supplier<AttachmentType<KnownHerbsData>> KNOWN_HERBS = ATTACHMENT_TYPES.register(
            "known_herbs",
            () -> AttachmentType.builder(() -> KnownHerbsData.EMPTY)
                    .serialize(KnownHerbsData.CODEC)
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<PillUsageData>> PILL_USAGE = ATTACHMENT_TYPES.register(
            "pill_usage",
            () -> AttachmentType.builder(() -> PillUsageData.EMPTY)
                    .serialize(PillUsageData.CODEC)
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<PillAttributeData>> PILL_ATTRIBUTES = ATTACHMENT_TYPES.register(
            "pill_attributes",
            () -> AttachmentType.builder(() -> PillAttributeData.EMPTY)
                    .serialize(PillAttributeData.CODEC)
                    .copyOnDeath()
                    .build()
    );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AEWCYS_ALCHEMY_TAB = CREATIVE_TABS.register("aewcys_alchemy_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.aewcys_alchemy"))
                    .icon(() -> new ItemStack(ALCHEMY_FURNACE_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ALCHEMY_FURNACE_ITEM.get());
                        output.accept(LIHUO_CRIMSON_FURNACE_ITEM.get());
                        output.accept(XUANBING_JADE_FURNACE_ITEM.get());
                        output.accept(JIUXIAO_THUNDER_FURNACE_ITEM.get());
                        output.accept(PALM_FAN.get());
                        output.accept(SOUL_FLINT_AND_STEEL.get());
                        output.accept(PILL_BOTTLE.get());
                        output.accept(JADE_HERB_SPADE.get());
                        output.accept(TIME_DIAL.get());

                        // 22 Spirit Herbs (Mature 1.0x + Century 1.5x for convenient creative testing)
                        java.util.List<DeferredItem<SpiritHerbItem>> allHerbs = allSpiritHerbs();
                        for (var h : allHerbs) {
                            output.accept(h.get());
                        }
                        for (var h : allHerbs) {
                            output.accept(HerbMaturityData.createStack(h.get(), HerbMaturityData.Tier.CENTURY, 1));
                        }

                        // Blank plaques (7 Tiers: 凡/黄/玄/极/灵/天/仙)
                        output.accept(RECIPE_PLAQUE_TIER1.get());
                        output.accept(RECIPE_PLAQUE_TIER2.get());
                        output.accept(RECIPE_PLAQUE_TIER3.get());
                        output.accept(RECIPE_PLAQUE_TIER4.get());
                        output.accept(RECIPE_PLAQUE_TIER5.get());
                        output.accept(RECIPE_PLAQUE_TIER6.get());
                        output.accept(RECIPE_PLAQUE_TIER7.get());

                        // Pre-recorded plaques directly available in Creative (Tiers 1-7, synced with recipe JSONs)
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER1.get(), 1,
                                "aewcys_alchemy:vitality_pill", "aewcys_alchemy:vitality_pill",
                                java.util.List.of("aewcys_alchemy:dewdrop_herb", "aewcys_alchemy:ironbone_vine"),
                                true, false, 76, false, 2));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER2.get(), 2,
                                "aewcys_alchemy:qingling_pill", "aewcys_alchemy:qingling_pill",
                                java.util.List.of("aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:frostjade_orchid", "aewcys_alchemy:nectar_moss"),
                                true, false, 76, false, 3));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER3.get(), 3,
                                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                                java.util.List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                                true, false, 76, true, 3));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER4.get(), 4,
                                "aewcys_alchemy:spirit_pill", "aewcys_alchemy:spirit_pill",
                                java.util.List.of("aewcys_alchemy:xuanyin_icemarrow_grass", "aewcys_alchemy:thundervein_vine", "aewcys_alchemy:azure_lotus_fruit"),
                                true, true, 82, true, 3));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER5.get(), 5,
                                "aewcys_alchemy:nine_turn_pill", "aewcys_alchemy:nine_turn_pill",
                                java.util.List.of("aewcys_alchemy:nine_leaf_lingzhi", "aewcys_alchemy:starfall_flower", "aewcys_alchemy:zhenyue_darkroot", "aewcys_alchemy:zixiao_orchid", "aewcys_alchemy:chixiao_phoenix_grass"),
                                true, true, 88, true, 5));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER6.get(), 6,
                                "aewcys_alchemy:taixu_star_pill", "aewcys_alchemy:taixu_star_pill",
                                java.util.List.of("aewcys_alchemy:taixu_starmarrow_vine", "aewcys_alchemy:jiuyou_profound_ice_lotus", "aewcys_alchemy:solar_truefire_zhi", "aewcys_alchemy:starfall_flower"),
                                true, true, 92, true, 4));
                        output.accept(RecipePlaqueItem.createRecordedStack(RECIPE_PLAQUE_TIER7.get(), 7,
                                "aewcys_alchemy:taiyi_immortal_pill", "aewcys_alchemy:taiyi_immortal_pill",
                                java.util.List.of("aewcys_alchemy:primordial_creation_lotus", "aewcys_alchemy:undying_phoenix_plume", "aewcys_alchemy:xuanming_primordial_ice_soul", "aewcys_alchemy:ziwei_heaven_fruit", "aewcys_alchemy:taiyi_immortal_flower"),
                                true, true, 98, true, 5));

                        // Pills grouped by category, ordered low -> high tier within each category (Standard 60 quality so creative pills stack with brewed Standard pills)
                        // 1) 疗伤回血 (1 -> 3 -> 5 -> 6 -> 7)
                        acceptStandardPill(output, VITALITY_PILL);
                        acceptStandardPill(output, DRAGONBLOOD_RESTORE_PILL);
                        acceptStandardPill(output, TAIXUAN_REVIVE_PILL);
                        acceptStandardPill(output, JIUYOU_MERIDIAN_PILL);
                        acceptStandardPill(output, NIRVANA_UNDYING_PILL);

                        // 2) 清毒净煞 (1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7)
                        acceptStandardPill(output, NECTAR_DETOX_PILL);
                        acceptStandardPill(output, QINGLING_PILL);
                        acceptStandardPill(output, BIXIE_PILL);
                        acceptStandardPill(output, NETHER_DEMON_QUELL_PILL);
                        acceptStandardPill(output, TAIYIN_DUST_CLEANSE_PILL);
                        acceptStandardPill(output, GREAT_DAO_MIND_PILL);
                        acceptStandardPill(output, TAICHU_IMMACULATE_PILL);

                        // 3) 破境核心 (1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7)
                        acceptStandardPill(output, MERIDIAN_OPENING_PILL);
                        acceptStandardPill(output, FOUNDATION_PILL);
                        acceptStandardPill(output, GOLDEN_CORE_PILL);
                        acceptStandardPill(output, NASCENT_SOUL_PILL);
                        acceptStandardPill(output, DEITY_TRANSFORM_PILL);
                        acceptStandardPill(output, DAO_HARMONY_PILL);
                        acceptStandardPill(output, ASCENSION_TRIBULATION_PILL);

                        // 4) 修为积累 (1 -> 2 -> 3 -> 4 -> 6 -> 7)
                        acceptStandardPill(output, QI_GATHERING_PILL);
                        acceptStandardPill(output, YELLOWBUD_PILL);
                        acceptStandardPill(output, PURPLE_SUN_CONDENSE_PILL);
                        acceptStandardPill(output, AZURE_LOTUS_NASCENT_PILL);
                        acceptStandardPill(output, TIANYUAN_HARMONY_QI_PILL);
                        acceptStandardPill(output, ZIWEI_CREATION_PILL);

                        // 5) 灵力滋养 (1 -> 2 -> 3 -> 4)
                        acceptStandardPill(output, CONDENSED_WATER_PILL);
                        acceptStandardPill(output, FROSTJADE_SPIRIT_PILL);
                        acceptStandardPill(output, XUANCHAO_ICE_PILL);
                        acceptStandardPill(output, SPIRIT_PILL);
                        acceptStandardPill(output, XUANYIN_COLD_MARROW_PILL);

                        // 6) 锻体护道 (1 -> 2 -> 3 -> 4 -> 5 -> 7)
                        acceptStandardPill(output, MORTAL_BONE_TEMPER_PILL);
                        acceptStandardPill(output, YELLOW_FORTIFY_PILL);
                        acceptStandardPill(output, DARKSCALE_TEMPER_PILL);
                        acceptStandardPill(output, BLOODJADE_BONE_PILL);
                        acceptStandardPill(output, ZHENYUE_IMMORTAL_BODY_PILL);
                        acceptStandardPill(output, CHAOS_SAINT_BODY_PILL);

                        // 7) 攻伐爆发 (1 -> 2 -> 4 -> 5 -> 6 -> 7)
                        acceptStandardPill(output, CRIMSON_VIGOR_PILL);
                        acceptStandardPill(output, LIHUO_SURGE_PILL);
                        acceptStandardPill(output, THUNDERVEIN_BREAKER_PILL);
                        acceptStandardPill(output, CHIXIAO_SKYBURN_PILL);
                        acceptStandardPill(output, SOLAR_TRUEFLAME_PILL);
                        acceptStandardPill(output, ZIWEI_STAR_DOME_PILL);

                        // 8) 御风遁速 (1 -> 2 -> 3 -> 6)
                        acceptStandardPill(output, GALE_STRIDE_PILL);
                        acceptStandardPill(output, ICEHEART_WIND_PILL);
                        acceptStandardPill(output, AZURE_PLUME_WIND_PILL);
                        acceptStandardPill(output, TAIXU_STAR_PILL);

                        // 9) 悟道开窍 (2 -> 4)
                        acceptStandardPill(output, ENLIGHTENMENT_PILL);
                        acceptStandardPill(output, BODHI_ENLIGHTENMENT_PILL);

                        // 10) 延年益寿 (3 -> 5 -> 6 -> 7)
                        acceptStandardPill(output, PURPLE_SUN_LONGEVITY_PILL);
                        acceptStandardPill(output, NINE_LEAF_LONGEVITY_PILL);
                        acceptStandardPill(output, DRAGONBLOOD_LONGEVITY_PILL);
                        acceptStandardPill(output, TAIYI_LONGEVITY_PILL);

                        // 11) 洗髓易体 (5 -> 6 -> 7)
                        acceptStandardPill(output, STARFALL_PURIFY_PILL);
                        acceptStandardPill(output, TAIXU_SPIRIT_WASH_PILL);
                        acceptStandardPill(output, HONGMENG_PHYSIQUE_PILL);

                        // 12) 全能奇丹 (5 -> 6 异变 -> 7)
                        acceptStandardPill(output, NINE_TURN_PILL);
                        acceptStandardPill(output, VIOLET_HEAVEN_PILL);
                        acceptStandardPill(output, TAIYI_IMMORTAL_PILL);

                        // 13) 五行灵根丹 (25 味：按金/木/水/火/土各 1 -> 5 阶)
                        acceptStandardPill(output, METAL_ROOT_PILL_T1);
                        acceptStandardPill(output, METAL_ROOT_PILL_T2);
                        acceptStandardPill(output, METAL_ROOT_PILL_T3);
                        acceptStandardPill(output, METAL_ROOT_PILL_T4);
                        acceptStandardPill(output, METAL_ROOT_PILL_T5);

                        acceptStandardPill(output, WOOD_ROOT_PILL_T1);
                        acceptStandardPill(output, WOOD_ROOT_PILL_T2);
                        acceptStandardPill(output, WOOD_ROOT_PILL_T3);
                        acceptStandardPill(output, WOOD_ROOT_PILL_T4);
                        acceptStandardPill(output, WOOD_ROOT_PILL_T5);

                        acceptStandardPill(output, WATER_ROOT_PILL_T1);
                        acceptStandardPill(output, WATER_ROOT_PILL_T2);
                        acceptStandardPill(output, WATER_ROOT_PILL_T3);
                        acceptStandardPill(output, WATER_ROOT_PILL_T4);
                        acceptStandardPill(output, WATER_ROOT_PILL_T5);

                        acceptStandardPill(output, FIRE_ROOT_PILL_T1);
                        acceptStandardPill(output, FIRE_ROOT_PILL_T2);
                        acceptStandardPill(output, FIRE_ROOT_PILL_T3);
                        acceptStandardPill(output, FIRE_ROOT_PILL_T4);
                        acceptStandardPill(output, FIRE_ROOT_PILL_T5);

                        acceptStandardPill(output, EARTH_ROOT_PILL_T1);
                        acceptStandardPill(output, EARTH_ROOT_PILL_T2);
                        acceptStandardPill(output, EARTH_ROOT_PILL_T3);
                        acceptStandardPill(output, EARTH_ROOT_PILL_T4);
                        acceptStandardPill(output, EARTH_ROOT_PILL_T5);

                        output.accept(CHARRED_PILL.get());
                    })
                    .build());

    private static void acceptStandardPill(CreativeModeTab.Output output, DeferredItem<PillItem> pillHolder) {
        ItemStack stack = new ItemStack(pillHolder.get());
        stack.set(PILL_QUALITY.get(), PillQualityData.DEFAULT);
        output.accept(stack);
    }

    private AewcysAlchemyRegistries() {
    }

    public static void registerAll(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        RECIPE_TYPES.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        ATTACHMENT_TYPES.register(modEventBus);
        FEATURES.register(modEventBus);
        LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
    }
}
