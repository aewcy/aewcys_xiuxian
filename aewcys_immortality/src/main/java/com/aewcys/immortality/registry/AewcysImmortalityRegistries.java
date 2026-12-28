package com.aewcys.immortality.registry;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.GongfaBookGrade;
import com.aewcys.immortality.api.GongfaData;
import com.aewcys.immortality.api.GongfaDefinition;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.SpiritStoneData;
import com.aewcys.immortality.api.SpiritStoneGrade;
import com.aewcys.immortality.block.PutuanBlock;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.item.DebugRealmItem;
import com.aewcys.immortality.item.GongfaBookItem;
import com.aewcys.immortality.item.GuidingJadeSlipItem;
import com.aewcys.immortality.item.SpiritStoneItem;
import com.aewcys.immortality.item.SpiritTestingOrbItem;
import com.aewcys.immortality.menu.CultivationMenu;
import com.aewcys.immortality.worldgen.SpiritStoneOreVeinFeature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Centralized NeoForge DeferredRegisters for aewcys_immortality.
 */
public final class AewcysImmortalityRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AewcysImmortalityMod.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AewcysImmortalityMod.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, AewcysImmortalityMod.MODID);
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, AewcysImmortalityMod.MODID);

    public static final DeferredHolder<Feature<?>, SpiritStoneOreVeinFeature> SPIRIT_STONE_ORE_VEIN = FEATURES.register(
            "spirit_stone_ore_vein",
            () -> new SpiritStoneOreVeinFeature(SpiritStoneOreVeinFeature.Config.CODEC)
    );

    public static final DeferredHolder<SoundEvent, SoundEvent> FLIGHT_WIND_LOOP = SOUND_EVENTS.register(
            "flight.wind_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight.wind_loop"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> FLIGHT_ESCAPE_TRANSFORM = SOUND_EVENTS.register(
            "flight.escape_transform",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight.escape_transform"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> FLIGHT_SONIC_BOOM = SOUND_EVENTS.register(
            "flight.sonic_boom",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight.sonic_boom"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> FLIGHT_ESCAPE_CHARGE = SOUND_EVENTS.register(
            "flight.escape_charge",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight.escape_charge"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> FLIGHT_SUPERSONIC_LOOP = SOUND_EVENTS.register(
            "flight.supersonic_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight.supersonic_loop"))
    );

    public static final Supplier<AttachmentType<PlayerCultivationData>> CULTIVATION_DATA = ATTACHMENT_TYPES.register(
            "cultivation_data",
            () -> AttachmentType.builder(() -> PlayerCultivationData.DEFAULT)
                    .serialize(PlayerCultivationData.CODEC)
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<CultivationLoadoutData>> CULTIVATION_LOADOUT = ATTACHMENT_TYPES.register(
            "cultivation_loadout",
            () -> AttachmentType.builder(() -> CultivationLoadoutData.EMPTY)
                    .serialize(CultivationLoadoutData.CODEC)
                    .copyOnDeath()
                    .build()
    );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SpiritStoneData>> SPIRIT_STONE_DATA =
            DATA_COMPONENTS.register("spirit_stone_data", () -> DataComponentType.<SpiritStoneData>builder()
                    .persistent(SpiritStoneData.CODEC)
                    .networkSynchronized(SpiritStoneData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GongfaData>> GONGFA_DATA =
            DATA_COMPONENTS.register("gongfa_data", () -> DataComponentType.<GongfaData>builder()
                    .persistent(GongfaData.CODEC)
                    .networkSynchronized(GongfaData.STREAM_CODEC)
                    .build());

    public static final Supplier<MenuType<CultivationMenu>> CULTIVATION_MENU = MENUS.register(
            "cultivation_menu",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new CultivationMenu(id, inv))
    );

    public static final DeferredHolder<Attribute, Attribute> MAX_SPIRIT_ENERGY = ATTRIBUTES.register(
            "max_spirit_energy",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.max_spirit_energy", 0.0, 0.0, 1_000_000.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> SPIRIT_REGEN = ATTRIBUTES.register(
            "spirit_regen",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.spirit_regen", 0.0, 0.0, 10_000.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> CULTIVATION_SPEED = ATTRIBUTES.register(
            "cultivation_speed",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.cultivation_speed", 1.0, 0.05, 100.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> SPIRITUAL_SENSE_RANGE = ATTRIBUTES.register(
            "spiritual_sense_range",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.spiritual_sense_range", 0.0, 0.0, 256.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> TOXICITY_RESISTANCE = ATTRIBUTES.register(
            "toxicity_resistance",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.toxicity_resistance", 1.0, 0.1, 20.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> TRIBULATION_MITIGATION = ATTRIBUTES.register(
            "tribulation_mitigation",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.tribulation_mitigation", 0.0, 0.0, 0.85).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> SPELL_POWER = ATTRIBUTES.register(
            "spell_power",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.spell_power", 1.0, 0.1, 100.0).setSyncable(true)
    );
    public static final DeferredHolder<Attribute, Attribute> INSIGHT = ATTRIBUTES.register(
            "insight",
            () -> new RangedAttribute("attribute.name.aewcys_immortality.insight", 10.0, 1.0, 500.0).setSyncable(true)
    );

    public static final DeferredBlock<PutuanBlock> PUTUAN_BLOCK = BLOCKS.registerBlock(
            "straw_putuan",
            PutuanBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW)
                    .sound(SoundType.GRASS)
                    .strength(0.5f)
                    .noOcclusion()
    );

    public static final DeferredBlock<DropExperienceBlock> LOW_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "low_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(1, 3), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(3.0f, 3.0f)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> DEEPSLATE_LOW_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "deepslate_low_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(1, 3), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE)
                    .strength(4.5f, 3.0f)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> MID_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "mid_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(2, 4), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(3.5f, 3.5f)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> DEEPSLATE_MID_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "deepslate_mid_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(2, 4), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE)
                    .strength(5.0f, 3.5f)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> HIGH_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "high_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(3, 6), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(4.5f, 4.5f)
                    .lightLevel(state -> 5)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> DEEPSLATE_HIGH_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "deepslate_high_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(3, 6), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE)
                    .strength(6.0f, 4.5f)
                    .lightLevel(state -> 5)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> SUPREME_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "supreme_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(5, 8), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(5.5f, 6.0f)
                    .lightLevel(state -> 9)
                    .requiresCorrectToolForDrops()
    );
    public static final DeferredBlock<DropExperienceBlock> DEEPSLATE_SUPREME_GRADE_SPIRIT_STONE_ORE = BLOCKS.registerBlock(
            "deepslate_supreme_grade_spirit_stone_ore",
            props -> new DropExperienceBlock(UniformInt.of(5, 8), props),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE)
                    .strength(7.5f, 6.0f)
                    .lightLevel(state -> 9)
                    .requiresCorrectToolForDrops()
    );

    public static final DeferredHolder<EntityType<?>, EntityType<PutuanSeatEntity>> PUTUAN_SEAT = ENTITY_TYPES.register(
            "putuan_seat",
            () -> EntityType.Builder.<PutuanSeatEntity>of(PutuanSeatEntity::new, MobCategory.MISC)
                    .sized(0.001f, 0.001f)
                    .noSummon()
                    .build("putuan_seat")
    );

    public static final DeferredItem<BlockItem> PUTUAN_ITEM = ITEMS.registerSimpleBlockItem("straw_putuan", PUTUAN_BLOCK);
    public static final DeferredItem<BlockItem> LOW_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("low_grade_spirit_stone_ore", LOW_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> DEEPSLATE_LOW_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("deepslate_low_grade_spirit_stone_ore", DEEPSLATE_LOW_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> MID_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("mid_grade_spirit_stone_ore", MID_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> DEEPSLATE_MID_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("deepslate_mid_grade_spirit_stone_ore", DEEPSLATE_MID_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> HIGH_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("high_grade_spirit_stone_ore", HIGH_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> DEEPSLATE_HIGH_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("deepslate_high_grade_spirit_stone_ore", DEEPSLATE_HIGH_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> SUPREME_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("supreme_grade_spirit_stone_ore", SUPREME_GRADE_SPIRIT_STONE_ORE);
    public static final DeferredItem<BlockItem> DEEPSLATE_SUPREME_GRADE_SPIRIT_STONE_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("deepslate_supreme_grade_spirit_stone_ore", DEEPSLATE_SUPREME_GRADE_SPIRIT_STONE_ORE);

    public static final DeferredItem<SpiritTestingOrbItem> SPIRIT_TESTING_ORB = ITEMS.registerItem(
            "spirit_testing_orb",
            props -> new SpiritTestingOrbItem(props.stacksTo(1).rarity(Rarity.RARE))
    );

    public static final DeferredItem<GuidingJadeSlipItem> GUIDING_JADE_SLIP = ITEMS.registerItem(
            "guiding_jade_slip",
            props -> new GuidingJadeSlipItem(props.stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<DebugRealmItem> DEBUG_REALM_JADE = ITEMS.registerItem(
            "debug_realm_jade",
            props -> new DebugRealmItem(props.stacksTo(1).rarity(Rarity.EPIC))
    );

    public static final DeferredItem<SpiritStoneItem> LOW_GRADE_SPIRIT_STONE = ITEMS.registerItem(
            SpiritStoneGrade.LOW.itemId(),
            props -> new SpiritStoneItem(SpiritStoneGrade.LOW, props.stacksTo(64).rarity(SpiritStoneGrade.LOW.rarity()))
    );

    public static final DeferredItem<SpiritStoneItem> MID_GRADE_SPIRIT_STONE = ITEMS.registerItem(
            SpiritStoneGrade.MID.itemId(),
            props -> new SpiritStoneItem(SpiritStoneGrade.MID, props.stacksTo(64).rarity(SpiritStoneGrade.MID.rarity()))
    );

    public static final DeferredItem<SpiritStoneItem> HIGH_GRADE_SPIRIT_STONE = ITEMS.registerItem(
            SpiritStoneGrade.HIGH.itemId(),
            props -> new SpiritStoneItem(SpiritStoneGrade.HIGH, props.stacksTo(64).rarity(SpiritStoneGrade.HIGH.rarity()))
    );

    public static final DeferredItem<SpiritStoneItem> SUPREME_GRADE_SPIRIT_STONE = ITEMS.registerItem(
            SpiritStoneGrade.SUPREME.itemId(),
            props -> new SpiritStoneItem(SpiritStoneGrade.SUPREME, props.stacksTo(64).rarity(SpiritStoneGrade.SUPREME.rarity()))
    );

    public static final DeferredItem<GongfaBookItem> LOW_GRADE_GONGFA_BOOK = ITEMS.registerItem(
            GongfaBookGrade.LOW.itemId(),
            props -> new GongfaBookItem(GongfaBookGrade.LOW, props.stacksTo(64).rarity(GongfaBookGrade.LOW.rarity()))
    );

    public static final DeferredItem<GongfaBookItem> MID_GRADE_GONGFA_BOOK = ITEMS.registerItem(
            GongfaBookGrade.MID.itemId(),
            props -> new GongfaBookItem(GongfaBookGrade.MID, props.stacksTo(64).rarity(GongfaBookGrade.MID.rarity()))
    );

    public static final DeferredItem<GongfaBookItem> HIGH_GRADE_GONGFA_BOOK = ITEMS.registerItem(
            GongfaBookGrade.HIGH.itemId(),
            props -> new GongfaBookItem(GongfaBookGrade.HIGH, props.stacksTo(64).rarity(GongfaBookGrade.HIGH.rarity()))
    );

    public static final DeferredItem<GongfaBookItem> HEAVEN_GRADE_GONGFA_BOOK = ITEMS.registerItem(
            GongfaBookGrade.HEAVEN.itemId(),
            props -> new GongfaBookItem(GongfaBookGrade.HEAVEN, props.stacksTo(64).rarity(GongfaBookGrade.HEAVEN.rarity()))
    );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AEWCYS_IMMORTALITY_TAB = CREATIVE_TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.aewcys_immortality"))
                    .icon(() -> new ItemStack(SPIRIT_TESTING_ORB.get()))
                    .displayItems((params, output) -> {
                        output.accept(GUIDING_JADE_SLIP.get());
                        output.accept(SPIRIT_TESTING_ORB.get());
                        output.accept(PUTUAN_ITEM.get());
                        output.accept(LOW_GRADE_SPIRIT_STONE.get());
                        output.accept(MID_GRADE_SPIRIT_STONE.get());
                        output.accept(HIGH_GRADE_SPIRIT_STONE.get());
                        output.accept(SUPREME_GRADE_SPIRIT_STONE.get());
                        output.accept(LOW_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(DEEPSLATE_LOW_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(MID_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(DEEPSLATE_MID_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(HIGH_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(DEEPSLATE_HIGH_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(SUPREME_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(DEEPSLATE_SUPREME_GRADE_SPIRIT_STONE_ORE_ITEM.get());
                        output.accept(GongfaDefinition.createBookStack(GongfaDefinition.YINQI_JUE));
                        output.accept(LOW_GRADE_GONGFA_BOOK.get());
                        output.accept(MID_GRADE_GONGFA_BOOK.get());
                        output.accept(HIGH_GRADE_GONGFA_BOOK.get());
                        output.accept(HEAVEN_GRADE_GONGFA_BOOK.get());
                        output.accept(DEBUG_REALM_JADE.get());
                    })
                    .build()
    );

    private AewcysImmortalityRegistries() {
    }

    public static void registerAll(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        ATTRIBUTES.register(modEventBus);
        ATTACHMENT_TYPES.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        MENUS.register(modEventBus);
        SOUND_EVENTS.register(modEventBus);
        FEATURES.register(modEventBus);
    }
}
