package com.aewcys.alchemy.gametest;

import com.aewcys.alchemy.AewcysAlchemyConfig;
import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.AlchemyPlaqueData;
import com.aewcys.alchemy.api.FiveElement;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.KnownHerbsData;
import com.aewcys.alchemy.api.PillBottleContents;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.SpiritHerbBlock;
import com.aewcys.alchemy.block.StarfallFlowerBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.block.entity.TribulationSchedule;
import com.aewcys.alchemy.block.entity.behavior.JiuxiaoCauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.XuanbingCauldronBehavior;
import com.aewcys.alchemy.client.ClientKnownHerbsCache;
import com.aewcys.alchemy.compat.ImmortalitySoftBridge;
import com.aewcys.alchemy.compat.PatchouliCompat;
import com.aewcys.alchemy.event.ExplorationAndTradeHandler;
import com.aewcys.alchemy.event.GuideBookGiftHandler;
import com.aewcys.alchemy.event.HerbIdentificationHandler;
import com.aewcys.alchemy.event.SpiritHerbCatalysisHandler;
import com.aewcys.alchemy.event.TribulationWeatherManager;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.item.PillEffectDescriptors;
import com.aewcys.alchemy.item.PillItem;
import com.aewcys.alchemy.item.RecipePlaqueItem;
import com.aewcys.alchemy.item.SpiritHerbItem;
import com.aewcys.alchemy.item.TimeDialItem;
import com.aewcys.alchemy.loot.SpiritHerbChestLootModifier;
import com.aewcys.alchemy.recipe.AlchemyRecipe;
import com.aewcys.alchemy.recipe.AlchemyRecipeInput;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import com.aewcys.alchemy.recipe.AuxiliaryEvaluator;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.aewcys.alchemy.worldgen.SpiritHerbClusterConfiguration;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * End-to-end GameTests for the 3x3x3 Xianxia Cauldron:
 * 1) Ignition prerequisite + water extinguish
 * 2) Batch stack discount math & 25% cap at 64 sets
 * 3) Full stack Shift+Right-Click insert, simultaneous condense & bottle harvest
 * 4) 7-slot (<=5 mains + >=2 aux) synergy & full-chamber rejection
 * 5) Tier-gated plaque inscription, cauldron signboard mounting & 1-click loading
 * 6) Hidden mutation strict 1-per-batch cap & per-cauldron cooldown
 * 7) 5-block distance-decaying Tribulation lightning, Lightning Rod protection, repair & shatter
 * 8) Diamond Pickaxe+ mining tier enforcement
 */
@GameTestHolder(AewcysAlchemyMod.MODID)
@PrefixGameTestTemplate(false)
public class AlchemyFurnaceGameTests {
    // Master center at (1, 2, 1) so 3x3x3 occupies x:[0..2], y:[1..3], z:[0..2]
    private static final BlockPos MASTER_POS = new BlockPos(1, 2, 1);

    private static AlchemyFurnaceBlockEntity setupCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlock block = AewcysAlchemyRegistries.ALCHEMY_FURNACE.get();
        BlockState masterState = block.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, Direction.NORTH)
                .setValue(AlchemyFurnaceBlock.SEALED, false)
                .setValue(AlchemyFurnaceBlock.LIT, false);
        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos p = block.getPartPos(MASTER_POS, Direction.NORTH, part);
            helper.setBlock(p, masterState.setValue(AlchemyFurnaceBlock.PART, part));
        }
        return (AlchemyFurnaceBlockEntity) helper.getBlockEntity(MASTER_POS);
    }

    private static void placeCornerLightningRods(GameTestHelper helper, int count) {
        BlockPos[] corners = {
                new BlockPos(0, 4, 0),
                new BlockPos(2, 4, 0),
                new BlockPos(0, 4, 2),
                new BlockPos(2, 4, 2)
        };
        for (int i = 0; i < Math.min(count, corners.length); i++) {
            helper.setBlock(corners[i], Blocks.LIGHTNING_ROD.defaultBlockState());
        }
    }

    private static BlockHitResult frontWindowHit(GameTestHelper helper) {
        BlockPos frontCell = helper.absolutePos(MASTER_POS.north());
        return new BlockHitResult(
                new Vec3(frontCell.getX() + 0.5, frontCell.getY() + 0.35, frontCell.getZ() + 0.7),
                Direction.NORTH,
                frontCell,
                false
        );
    }

    private static BlockHitResult frontHearthHit(GameTestHelper helper) {
        BlockPos frontCell = helper.absolutePos(MASTER_POS.north());
        return new BlockHitResult(
                new Vec3(frontCell.getX() + 0.5, frontCell.getY() + 0.08, frontCell.getZ() + 0.7),
                Direction.NORTH,
                frontCell,
                false
        );
    }

    private static void meltMainsToAux(GameTestHelper helper, AlchemyFurnaceBlockEntity furnace, Player player) {
        toggleSeal(helper, player);
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        for (int i = 0; i < AlchemyFurnaceBlockEntity.MELT_DURATION_TICKS; i++) {
            AlchemyFurnaceBlockEntity.serverTick(helper.getLevel(), masterAbs, helper.getBlockState(MASTER_POS), furnace);
        }
    }

    private static BlockHitResult frontPlaqueHit(GameTestHelper helper) {
        BlockPos frontCell = helper.absolutePos(MASTER_POS.north());
        return new BlockHitResult(
                new Vec3(frontCell.getX() + 0.5, frontCell.getY() + 0.92, frontCell.getZ() + 0.7),
                Direction.NORTH,
                frontCell,
                false
        );
    }

    private static BlockHitResult sideBodyHit(GameTestHelper helper) {
        BlockPos sideUpperCell = helper.absolutePos(MASTER_POS.west().above());
        return new BlockHitResult(
                new Vec3(sideUpperCell.getX() + 0.2, sideUpperCell.getY() + 0.5, sideUpperCell.getZ() + 0.5),
                Direction.WEST,
                sideUpperCell,
                false
        );
    }

    private static void lightBothFlames(GameTestHelper helper, Player player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
    }

    private static void toggleSeal(GameTestHelper helper, Player player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setShiftKeyDown(false);
    }

    private static void shiftInsert(GameTestHelper helper, Player player, Item item, int count) {
        shiftInsertStack(helper, player, new ItemStack(item, count));
    }

    private static void shiftInsertStack(GameTestHelper helper, Player player, ItemStack stack) {
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setShiftKeyDown(false);
    }

    private static void insertNineTurnMains(GameTestHelper helper, Player player, int countEach) {
        shiftInsert(helper, player, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), countEach);
        shiftInsert(helper, player, AewcysAlchemyRegistries.STARFALL_FLOWER.get(), countEach);
        shiftInsert(helper, player, AewcysAlchemyRegistries.ZHENYUE_DARKROOT.get(), countEach);
        shiftInsert(helper, player, AewcysAlchemyRegistries.ZIXIAO_ORCHID.get(), countEach);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS.get(), countEach);
    }

    private static void insertBixieMains(GameTestHelper helper, Player player, int countEach, HerbMaturityData.Tier mat) {
        if (mat == HerbMaturityData.Tier.MATURE) {
            shiftInsert(helper, player, AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS.get(), countEach);
            shiftInsert(helper, player, AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), countEach);
            shiftInsert(helper, player, AewcysAlchemyRegistries.DARKSCALE_FERN.get(), countEach);
        } else {
            shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS.get(), mat, countEach));
            shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), mat, countEach));
            shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DARKSCALE_FERN.get(), mat, countEach));
        }
    }

    /**
     * Simulates a real player click including PlayerInteractEvent.RightClickBlock (used by FurnaceInteractionHandler
     * to allow Shift+Right-Click stack insertion / plaque actions without placing blocks).
     */
    private static void simulatePlayerUse(GameTestHelper helper, Player player, BlockPos relativePos, BlockHitResult hit) {
        BlockPos abs = helper.absolutePos(relativePos);
        PlayerInteractEvent.RightClickBlock evt = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, abs, hit);
        NeoForge.EVENT_BUS.post(evt);
        if (evt.isCanceled()) {
            return;
        }
        boolean skipBlock = player.isSecondaryUseActive() && !player.getMainHandItem().isEmpty();
        if (evt.getUseBlock() == TriState.TRUE || (evt.getUseBlock() == TriState.DEFAULT && !skipBlock)) {
            helper.useBlock(relativePos, player, hit);
        }
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void igniteBeforeInsertAndWaterExtinguish(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Unlit cauldron NOW accepts main ingredients in MAIN_LOADING, but blocks starting melt until ignited
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 4));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(!furnace.hasNoIngredients() && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING,
                "Unlit cauldron must allow loading main ingredients");
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING,
                "Unlit cauldron must refuse starting melt until ignited");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isOrdinaryLit() && !furnace.isSoulLit(), "Ordinary flame should be lit");
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.LIT, true);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isOrdinaryLit() && furnace.isSoulLit(), "Both flames should coexist");

        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontHearthHit(helper));
        helper.assertTrue(!furnace.isAnyFlameLit(), "Water bottle on hearth must extinguish all flames");
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.LIT, false);
        helper.assertTrue(player.getInventory().contains(new ItemStack(Items.GLASS_BOTTLE)), "Empty bottle should be returned");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void stackDiscountCapAtQuarterFor64Sets(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertTrue(AlchemyFurnaceBlockEntity.computeBatchTargetTicks(140, 1) == 140,
                "1 set must keep full base duration");
        helper.assertTrue(AlchemyFurnaceBlockEntity.computeBatchTargetTicks(140, 64) == 6720,
                "64 sets must receive exact 1/4 (25%) reduction: 64*140*0.75 = 6720");
        helper.assertTrue(AlchemyFurnaceBlockEntity.computeBatchTargetTicks(140, 128) == 13440,
                "Counts beyond 64 must stay capped at 1/4 maximum reduction");

        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 64);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 64);

        helper.assertTrue(furnace.getIngredients().get(0).getCount() == 64, "Slot 0 should hold 64 dewdrop herbs");
        helper.assertTrue(furnace.getIngredients().get(1).getCount() == 64, "Slot 1 should hold 64 crimson beard herbs");

        var preview = furnace.previewBatch().orElseThrow();
        helper.assertTrue(preview.batchCount() == 64 && preview.totalTicks() == 6720 && preview.discountPercent() == 25,
                "Full stack batch preview must report 64 pills, 6720 ticks, and 25% discount");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 660)
    public static void shiftInsertStackBatchBrewAndBottleHarvest(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Soul Flame (-6) + Dewdrop(0) + Ironbone(+8) = netThermal +2 (BALANCED +12) + Honeycomb aux (+2) + Exact (+4) -> 58+12+4+2 = 76 (FINE)
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 4);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 4);

        helper.assertTrue(furnace.getIngredients().get(0).getCount() == 4, "Slot 0 should hold 4 dewdrop herbs");
        helper.assertTrue(furnace.getIngredients().get(1).getCount() == 4, "Slot 1 should hold 4 ironbone vines");

        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 4);
        toggleSeal(helper, player);
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, true);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getTotalOutputCount() == 4, "Expected all 4 condensed pills at once");
            helper.assertTrue(furnace.hasNoIngredients(), "All batch ingredients should be consumed together");
            helper.assertTrue(furnace.getBrewProgress() == 0, "Brew progress must reset after batch completion");

            toggleSeal(helper, player);

            // Empty-hand normal Right-Click takes ONLY 1 pill
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
            helper.assertTrue(furnace.getTotalOutputCount() == 3, "Empty hand must extract only 1 pill");

            // Pill Bottle Right-Click harvests ALL remaining 3 pills at once
            ItemStack bottle = new ItemStack(AewcysAlchemyRegistries.PILL_BOTTLE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
            helper.assertTrue(furnace.getTotalOutputCount() == 0, "Pill bottle must scoop all remaining pills");

            PillBottleContents contents = bottle.get(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get());
            helper.assertTrue(contents != null && contents.totalCount() == 3, "Bottle count must match harvested pills");
            PillQualityData q = contents.stacks().get(0).get(AewcysAlchemyRegistries.PILL_QUALITY.get());
            helper.assertTrue(q != null
                            && q.qualityTier() == PillQualityData.QualityTier.FINE
                            && q.purity() == PillQualityData.QualityTier.FINE.canonicalPurity(),
                    "Balanced Vitality brew (raw 70) must quantize cleanly to FINE canonical purity (got " + q + ")");

            helper.getLevel().destroyBlock(helper.absolutePos(MASTER_POS.north()), false);
            helper.assertBlockPresent(Blocks.AIR, MASTER_POS);
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void sevenSlotFiveMainPlusTwoAuxSynergy(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        lightBothFlames(helper, player);
        insertNineTurnMains(helper, player, 1);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TINDER_BLOSSOM.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get(), 1);

        // 7 distinct slots filled -> 8th different item must be rejected
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 2));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "8th distinct ingredient must be rejected when 7 slots are full");

        AlchemyRecipe matched = furnace.findPartitionedRecipe(helper.getLevel()).orElseThrow().holder().value();
        helper.assertTrue(matched.tier() == 5, "5 main + 2 aux must resolve to Tier 5 Nine-Turn recipe");

        AlchemyRecipe.MatchPartition part = matched.matchPartition(new AlchemyRecipeInput(furnace.getIngredients())).orElseThrow();
        helper.assertTrue(part.mainStacks().size() == 5 && part.auxStacks().size() == 2,
                "Chamber partition must preserve exact 5 main + 2 aux split");

        AuxiliaryEvaluator.AuxSummary aux = AuxiliaryEvaluator.evaluate(part.auxStacks(), true, true);
        helper.assertTrue(aux.purityDelta() > 0 && aux.speedMultiplier() < 1.0f && aux.tribulationReduction() > 0.0f && aux.hasValidCatalyst(),
                "Tinder Blossom + Taiyin Lotus aux must grant purity, speedup, catalyst validity, and tribulation protection");

        var preview = furnace.previewBatch().orElseThrow();
        helper.assertTrue(preview.tier() == 5 && !preview.hasTribulation() && preview.totalTicks() < 240,
                "Batch preview must reflect Tier 5 aux speedup and no tribulation below 91 purity");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 260)
    public static void plaqueTierGateInscribeMountAndOneClickLoad(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Brew 1 Tier 3 Bixie Pill on ordinary flame (Iceheart -9 + Clearheart -8 + Darkscale 0 = -17; +6 Ordinary = -11 COOL ★) + Honeycomb aux
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));

        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.MATURE);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getTotalOutputCount() == 1, "Tier 3 Bixie pill should finish brewing");
            toggleSeal(helper, player);

            // Tier 2 blank scroll cannot inscribe Tier 3 pill
            ItemStack tier2Blank = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER2.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tier2Blank);
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            RecipePlaqueItem t2Item = (RecipePlaqueItem) tier2Blank.getItem();
            helper.assertTrue(!t2Item.getPlaqueData(tier2Blank).recorded(), "Tier 2 plaque must reject Tier 3 inscription");

            // Tier 3 blank bronze plaque succeeds in inscribing while pill sits in open cauldron
            ItemStack tier3Blank = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tier3Blank);
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            RecipePlaqueItem t3Item = (RecipePlaqueItem) tier3Blank.getItem();
            AlchemyPlaqueData data = t3Item.getPlaqueData(tier3Blank);
            helper.assertTrue(data.recorded() && data.tier() == 3 && data.triggersTribulation()
                            && data.mainCount() == 3 && data.ingredientIds().size() == 4,
                    "Tier 3 plaque must record 3 mains + 1 catalyst (4 total), flame, and tribulation flag");

            // Right-clicking cauldron with recorded plaque mounts it onto the signboard
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            helper.assertTrue(!furnace.getMountedPlaque().isEmpty(), "Recorded plaque should mount onto cauldron");

            // Keep main hand empty (slot 0) and store 2 complete mature ingredient sets + catalyst in backpack slots 1-4
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.getInventory().setItem(1, new ItemStack(AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS.get(), 2));
            player.getInventory().setItem(2, new ItemStack(AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), 2));
            player.getInventory().setItem(3, new ItemStack(AewcysAlchemyRegistries.DARKSCALE_FERN.get(), 2));
            player.getInventory().setItem(4, new ItemStack(AewcysAlchemyRegistries.NECTAR_MOSS.get(), 2));

            // Empty hand normal Right-Click on plaque loads 1 set of MAINS only; Shift+Right-Click loads remaining main set (aux stays in backpack until AUX_TUNING)
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            helper.assertTrue(furnace.getIngredients().get(0).getCount() == 1
                            && furnace.getIngredients().get(3).isEmpty()
                            && player.getInventory().getItem(4).getCount() == 2,
                    "Main-phase plaque click must load 1 main set only and leave aux in backpack");

            player.setShiftKeyDown(true);
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            player.setShiftKeyDown(false);
            helper.assertTrue(furnace.getIngredients().get(0).getCount() == 2
                            && furnace.getIngredients().get(3).isEmpty()
                            && player.getInventory().getItem(4).getCount() == 2,
                    "Shift plaque click in MAIN_LOADING must load remaining main sets only");

            // Empty hand Shift+Right-Click on body side unmounts the plaque
            player.setShiftKeyDown(true);
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            player.setShiftKeyDown(false);
            helper.assertTrue(furnace.getMountedPlaque().isEmpty(), "Shift-clicking outside cavity/plaque must unmount plaque");
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 820)
    public static void hiddenMutationCapAtOneAndCooldown(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        lightBothFlames(helper, player);
        insertNineTurnMains(helper, player, 2);
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 2));
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 2);
        toggleSeal(helper, player);

        AtomicInteger stage = new AtomicInteger(0);
        helper.succeedWhen(() -> {
            if (stage.get() == 0) {
                helper.assertTrue(furnace.getTotalOutputCount() == 2, "Batch 1 (2 sets) must finish");

                List<ItemStack> outs = furnace.getOutputs();
                int mutatedCount = 0;
                int normalCount = 0;
                for (ItemStack s : outs) {
                    if (s.is(AewcysAlchemyRegistries.VIOLET_HEAVEN_PILL.get())) {
                        mutatedCount += s.getCount();
                    } else if (s.is(AewcysAlchemyRegistries.NINE_TURN_PILL.get())) {
                        normalCount += s.getCount();
                    }
                }
                helper.assertTrue(mutatedCount == 1 && normalCount == 1,
                        "2-set batch with echo shard must yield STRICTLY 1 mutated pill + 1 normal Nine-Turn pill");
                helper.assertTrue(furnace.getNextMutationReadyTick() > helper.getLevel().getGameTime(),
                        "Cauldron mutation cooldown must start after triggering a mutation");

                // Harvest Batch 1 cleanly and immediately start Batch 2 while cooldown is active
                toggleSeal(helper, player);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.PILL_BOTTLE.get()));
                simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
                helper.assertTrue(furnace.getTotalOutputCount() == 0, "Bottle should clear outputs for Batch 2");

                insertNineTurnMains(helper, player, 1);
                meltMainsToAux(helper, furnace, player);
                shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
                shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1);
                toggleSeal(helper, player);
                stage.set(1);
                helper.fail("Continuing to Batch 2 cooldown check");
                return;
            }

            helper.assertTrue(furnace.getTotalOutputCount() == 1, "Batch 2 must complete");
            ItemStack batch2Out = furnace.getOutputs().get(0);
            helper.assertTrue(batch2Out.is(AewcysAlchemyRegistries.NINE_TURN_PILL.get()),
                    "Repeat batch within cooldown must NOT trigger another hidden mutation");
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 420)
    public static void tribulationDistanceDecayProtectionAndRepair(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Pig near (2.5 blocks from cauldron center) vs Pig far (7.0 blocks away > 5.0 max radius)
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Pig pigNear = EntityType.PIG.create(helper.getLevel());
        Pig pigFar = EntityType.PIG.create(helper.getLevel());
        helper.assertTrue(pigNear != null && pigFar != null, "Pigs should spawn");
        // Ensure Pig far position (outside empty3x3x3) has clean air pockets regardless of worldgen
        BlockPos farBlock = BlockPos.containing(masterAbs.getX() + 0.5, masterAbs.getY() + 0.5, masterAbs.getZ() + 0.5 + 7.0);
        helper.getLevel().setBlock(farBlock, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(farBlock.above(), Blocks.AIR.defaultBlockState(), 3);
        pigNear.setNoGravity(true);
        pigFar.setNoGravity(true);
        pigNear.setNoAi(true);
        pigFar.setNoAi(true);
        pigNear.setPos(masterAbs.getX() + 0.5, masterAbs.getY() + 0.5, masterAbs.getZ() + 0.5 - 2.5);
        pigFar.setPos(masterAbs.getX() + 0.5, masterAbs.getY() + 0.5, masterAbs.getZ() + 0.5 + 7.0);
        helper.getLevel().addFreshEntity(pigNear);
        helper.getLevel().addFreshEntity(pigFar);

        java.util.concurrent.atomic.AtomicReference<String> farDamageDiag = new java.util.concurrent.atomic.AtomicReference<>("none");
        java.util.concurrent.atomic.AtomicInteger farPrevHp = new java.util.concurrent.atomic.AtomicInteger(Math.round(pigFar.getHealth() * 10));

        // 2 Century + 1 Mature Tier 3 Bixie (Iceheart -9 + Clearheart -8 + Darkscale 0 = -17) + Ordinary (+6) = -11 COOL ★ (+12)
        // Base 58 + Thermal 12 + Maturity 9 + Exact 4 + Five-Element Resonance 3 + Plaque 3 + HoneyBottle 2 = 91 (Minor Tribulation 91..94, 300t, 3 strikes)
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, false, 91, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DARKSCALE_FERN.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);

        helper.succeedWhen(() -> {
            int curHp10 = Math.round(pigFar.getHealth() * 10);
            if (curHp10 < farPrevHp.getAndSet(curHp10)) {
                var src = pigFar.getLastDamageSource();
                farDamageDiag.set("tick=" + helper.getTick()
                        + ",src=" + (src != null ? src.getMsgId() : "null")
                        + ",attacker=" + (src != null && src.getEntity() != null ? src.getEntity().getType() : "null")
                        + ",block=" + helper.getLevel().getBlockState(pigFar.blockPosition()).getBlock());
            }
            helper.assertTrue(furnace.getTotalOutputCount() == 1, "Minor Tribulation Spirit pill with 1 lightning rod must complete");
            helper.assertTrue(pigNear.getHealth() < pigNear.getMaxHealth(),
                    "Entity within 5 blocks of cauldron must suffer distance-decayed Tribulation damage");
            helper.assertTrue(pigFar.getHealth() == pigFar.getMaxHealth(),
                    "Entity beyond 5 blocks must take ZERO Tribulation damage (hp=" + pigFar.getHealth()
                            + ", diag=" + farDamageDiag.get() + ")");

            int damagedIntegrity = furnace.getIntegrity();
            helper.assertTrue(damagedIntegrity < AlchemyFurnaceBlockEntity.MAX_INTEGRITY && damagedIntegrity > 0,
                    "Cauldron with 1 rod should be scarred but intact (" + damagedIntegrity + "/100)");

            // Unseal cauldron and repair structure with Gold Ingot on outer body
            toggleSeal(helper, player);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 2));
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getIntegrity() > damagedIntegrity,
                    "Gold Ingot on outer body must restore cauldron integrity");
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 600)
    public static void unprotectedTier5TribulationShattersCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Century Tier 3 Bixie (-17) + Dual(0) + Century Crimson Beard (+8) = -9 COOL ★ (+12) -> purity 97 (Medium Tribulation, 8 strikes)
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, true, 96, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        lightBothFlames(helper, player);
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);

        // Without Lightning Rods or aux stabilizers, Medium Tribulation's 8 thunder strikes shatter the cauldron
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.AIR, MASTER_POS));
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void pillBottleCapacityLimit384AndWithdraw(GameTestHelper helper) {
        ItemStack bottle = new ItemStack(AewcysAlchemyRegistries.PILL_BOTTLE.get());
        PillBottleContents empty = PillBottleContents.EMPTY;

        java.util.List<ItemStack> batch = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            batch.add(new ItemStack(AewcysAlchemyRegistries.VITALITY_PILL.get(), 64));
        }
        PillBottleContents.InsertResult res = empty.insertAll(batch);
        helper.assertTrue(res.insertedCount() == 384, "Bottle capacity must equal 64*6 = 384");
        helper.assertTrue(res.updated().totalCount() == 384, "Stored total must equal 384");
        helper.assertTrue(res.leftovers().size() == 1 && res.leftovers().get(0).getCount() == 64, "Excess must remain as leftover");

        bottle.set(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), res.updated());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, bottle);

        bottle.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        PillBottleContents afterOne = bottle.get(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get());
        helper.assertTrue(afterOne != null && afterOne.totalCount() == 383, "Air right-click should withdraw 1 pill");

        player.setShiftKeyDown(true);
        bottle.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        PillBottleContents afterStack = bottle.get(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get());
        helper.assertTrue(afterStack != null && afterStack.totalCount() == 320, "Shift+Right-Click should withdraw 1 stack");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void diamondPickaxeRequiredToHarvestCauldron(GameTestHelper helper) {
        // 1) Starter Bagua Cauldron is Iron-tier harvestable (Stone Pickaxe fails, Iron Pickaxe succeeds)
        setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos siblingRel = MASTER_POS.north();
        BlockPos siblingAbs = helper.absolutePos(siblingRel);
        BlockState baguaState = helper.getBlockState(siblingRel);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
        helper.assertTrue(!baguaState.canHarvestBlock(helper.getLevel(), siblingAbs, player),
                "Stone pickaxe must not harvest Bagua cauldron");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(baguaState.canHarvestBlock(helper.getLevel(), siblingAbs, player),
                "Iron pickaxe must harvest starter Bagua cauldron");

        baguaState.getBlock().playerWillDestroy(helper.getLevel(), siblingAbs, baguaState, player);
        helper.assertItemEntityCountIs(AewcysAlchemyRegistries.ALCHEMY_FURNACE_ITEM.get(), siblingRel, 3.0, 1);

        // 2) High-tier Cauldrons (Lihuo / Xuanbing / Jiuxiao) require Diamond Pickaxe+
        helper.setBlock(MASTER_POS, Blocks.AIR);
        setupLihuoCauldron(helper);
        BlockState lihuoState = helper.getBlockState(siblingRel);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(!lihuoState.canHarvestBlock(helper.getLevel(), siblingAbs, player),
                "Iron pickaxe must not harvest diamond-tier Lihuo cauldron");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        helper.assertTrue(lihuoState.canHarvestBlock(helper.getLevel(), siblingAbs, player),
                "Diamond pickaxe must harvest Lihuo cauldron");

        lihuoState.getBlock().playerWillDestroy(helper.getLevel(), siblingAbs, lihuoState, player);
        helper.assertItemEntityCountIs(AewcysAlchemyRegistries.LIHUO_CRIMSON_FURNACE_ITEM.get(), siblingRel, 3.0, 1);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 1000)
    public static void tribulationCloudPhasesGatherPressAndFade(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 3);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Century Tier 3 Bixie (-17) + Dual(0) + Century Crimson Beard (+8) + Century Nine-Leaf Lingzhi (0) = -9 COOL ★ -> purity 97 (Medium Tribulation, 800t)
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, true, 96, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        lightBothFlames(helper, player);
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);

        java.util.concurrent.atomic.AtomicBoolean sawGatherPhase = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean sawFullStorm = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean sawEpiloguePhase = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean sawFadePhase = new java.util.concurrent.atomic.AtomicBoolean(false);

        helper.succeedWhen(() -> {
            int progress = furnace.getBrewProgress();
            int target = furnace.getBrewTargetTicks();
            float cloud = furnace.getCloudIntensity();

            if (furnace.getTotalOutputCount() == 0 && target > 0) {
                if (progress >= 20 && progress < 100 && cloud > 0.05f && cloud < 0.55f && furnace.getActiveTribulationLevel() == 2) {
                    sawGatherPhase.set(true);
                } else if (progress >= 240 && progress < 650 && cloud >= 0.70f && !furnace.isTribulationEpilogue()) {
                    sawFullStorm.set(true);
                } else if (progress >= 670 && furnace.isTribulationEpilogue()) {
                    sawEpiloguePhase.set(true);
                }
            }

            if (furnace.getTotalOutputCount() == 1 && cloud > 0.01f && furnace.getCloudFadeTicks() > 0) {
                sawFadePhase.set(true);
            }

            helper.assertTrue(sawGatherPhase.get(), "Act 1a (0-5s) must gradually build Medium Tribulation storm clouds");
            helper.assertTrue(sawFullStorm.get(), "Act 2 (12-33s) must sustain dense overhead storm clouds");
            helper.assertTrue(sawEpiloguePhase.get(), "Act 3 (33-40s) must enter golden parting epilogue phase");
            helper.assertTrue(sawFadePhase.get(), "After condensation, storm clouds must enter gradual fade-out");
            helper.assertTrue(furnace.getTotalOutputCount() == 1, "Medium Tribulation Bixie pill must complete cleanly");
            helper.assertTrue(cloud == 0.0f && furnace.getTribulationTier() == 0,
                    "Storm clouds must finish fading cleanly back to 0");
        });
    }

    @BeforeBatch(batch = "weather")
    public static void beforeWeatherBatch(ServerLevel level) {
        TribulationWeatherManager.clearForBatchSetup(level);
    }

    @BeforeBatch(batch = "weatherFine")
    public static void beforeWeatherFineBatch(ServerLevel level) {
        TribulationWeatherManager.clearForBatchSetup(level);
    }

    @BeforeBatch(batch = "weatherCommon")
    public static void beforeWeatherCommonBatch(ServerLevel level) {
        TribulationWeatherManager.clearForBatchSetup(level);
    }

    @BeforeBatch(batch = "weatherJiuxiao")
    public static void beforeWeatherJiuxiaoBatch(ServerLevel level) {
        TribulationWeatherManager.clearForBatchSetup(level);
    }

    @GameTest(batch = "weather", template = "empty3x3x3", timeoutTicks = 1060)
    public static void tribulationWorldWeatherAndTenSecondRestore(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 3);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Century Tier 3 Bixie (-17) + Dual(0) + Century Crimson Beard (+8) + Century Nine-Leaf Lingzhi (0) = -9 COOL ★ -> purity 97 (Medium Tribulation, 800t)
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, true, 96, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        lightBothFlames(helper, player);
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);

        ServerLevel level = helper.getLevel();
        java.util.concurrent.atomic.AtomicBoolean sawRainGather = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean sawThunderPress = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean sawGraceBuffer = new java.util.concurrent.atomic.AtomicBoolean(false);

        helper.succeedWhen(() -> {
            int progress = furnace.getBrewProgress();
            int target = furnace.getBrewTargetTicks();

            if (furnace.getTotalOutputCount() == 0 && target > 0) {
                if (progress >= 15 && progress < 95
                        && level.getLevelData().isRaining() && !level.getLevelData().isThundering()) {
                    helper.assertTrue(furnace.getSkyVortexTier() == 2, "Medium Tribulation (95..97) must select Tier 2 vortex");
                    helper.assertTrue(furnace.getSkyVortexDiameter() == 10.0f && furnace.getSkyVortexHeightOffset() == 20.0f,
                            "Medium vortex must have 10-block diameter at +20 height");
                    sawRainGather.set(true);
                } else if (progress >= 120 && progress < 650
                        && level.getLevelData().isRaining() && level.getLevelData().isThundering()) {
                    sawThunderPress.set(true);
                }
            }

            if (furnace.getTotalOutputCount() == 1
                    && TribulationWeatherManager.getGraceTicksRemaining(level) > 20
                    && level.getLevelData().isRaining()) {
                sawGraceBuffer.set(true);
            }

            helper.assertTrue(sawRainGather.get(), "Act 1a (0-5s) must switch world to rain with 10m@+20 medium vortex");
            helper.assertTrue(sawThunderPress.get(), "Act 1b/2 (5-33s) must escalate world weather to thunderstorm");
            helper.assertTrue(sawGraceBuffer.get(), "After epilogue releases storm, grace buffer must linger before clearing");
            helper.assertTrue(TribulationWeatherManager.getGraceTicksRemaining(level) == 0
                            && !TribulationWeatherManager.hasActiveStorm(level)
                            && !level.getLevelData().isRaining()
                            && !level.getLevelData().isThundering()
                            && !level.isRaining()
                            && !level.isThundering(),
                    "World weather must restore cleanly to clear sky after 10-second grace buffer");
        });
    }

    @GameTest(batch = "weatherFine", template = "empty3x3x3", timeoutTicks = 240)
    public static void finePillUsesTenBlockVortexAtHeightTwenty(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 3);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Purity 96 (Immortal / Medium Tribulation) -> 10-block vortex @ +20 height
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, true, 96, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        lightBothFlames(helper, player);
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getBrewTargetTicks() > 0 && furnace.getBrewProgress() >= 25,
                    "Wait until Medium Tribulation gather phase engages");
            helper.assertTrue(furnace.getSkyVortexTier() == 2, "Medium Tribulation (95..97) must select mid vortex");
            helper.assertTrue(furnace.getSkyVortexDiameter() == 10.0f && furnace.getSkyVortexHeightOffset() == 20.0f,
                    "Mid vortex must have 10-block diameter at +20 height");
            furnace.extinguishAll(helper.getLevel(), helper.absolutePos(MASTER_POS));
        });
    }

    @GameTest(batch = "weatherCommon", template = "empty3x3x3", timeoutTicks = 240)
    public static void commonOrFlawedPillUsesFiveBlockVortexAtHeightFifteen(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Purity 91 (Minor Tribulation 91..94) -> 5-block vortex @ +15 height (Base 58 + Thermal 12 + Maturity 9 + Exact 4 + Resonance 3 + Plaque 3 + HoneyBottle 2)
        ItemStack t3Plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                true, false, 91, true, 3);
        furnace.tryMountPlaque(t3Plaque, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DARKSCALE_FERN.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getBrewTargetTicks() > 0 && furnace.getBrewProgress() >= 25,
                    "Wait until Minor Tribulation gather phase engages");
            helper.assertTrue(furnace.getSkyVortexTier() == 1, "Minor Tribulation (91..94) must select small vortex");
            helper.assertTrue(furnace.getSkyVortexDiameter() == 5.0f && furnace.getSkyVortexHeightOffset() == 15.0f,
                    "Small vortex must have 5-block diameter at +15 height");
            furnace.extinguishAll(helper.getLevel(), helper.absolutePos(MASTER_POS));
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void leftClickPlaqueUnmountsSafelyWithoutBreakingCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.CREATIVE);

        ItemStack recorded = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get(), 3,
                "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                List.of("aewcys_alchemy:xuan_tide_lotus", "aewcys_alchemy:purple_sun_ginseng", "aewcys_alchemy:clearheart_bamboo_shoot"),
                false, true, 75, true, 3);
        helper.assertTrue(furnace.tryMountPlaque(recorded, player), "Mounted plaque setup should succeed");
        helper.assertTrue(!furnace.getMountedPlaque().isEmpty(), "Plaque should now sit on signboard");

        // Position bare-handed Creative player inside empty3x3x3 air gap directly facing the front collar plaque (y = +0.90)
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        BlockPos plaqueCellAbs = helper.absolutePos(MASTER_POS.north());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.moveTo(masterAbs.getX() + 0.5, masterAbs.getY() + 0.90 - player.getEyeHeight(), masterAbs.getZ() - 0.85, 0.0f, 0.0f);
        player.setYHeadRot(0.0f);

        var dbgPick = player.pick(5.0, 1.0f, false);
        String dbgInfo = dbgPick instanceof BlockHitResult bhr
                ? ("hit=" + bhr.getBlockPos() + "(" + helper.getLevel().getBlockState(bhr.getBlockPos()).getBlock() + "),expected=" + plaqueCellAbs + ",loc=" + bhr.getLocation() + ",dir=" + bhr.getDirection())
                : ("pick=" + dbgPick.getType());

        PlayerInteractEvent.LeftClickBlock leftClick = new PlayerInteractEvent.LeftClickBlock(
                player, plaqueCellAbs, Direction.NORTH, PlayerInteractEvent.LeftClickBlock.Action.START);
        NeoForge.EVENT_BUS.post(leftClick);

        helper.assertTrue(leftClick.isCanceled(), "Empty-hand LeftClick on mounted plaque must cancel block break (" + dbgInfo + ")");
        helper.assertTrue(furnace.getMountedPlaque().isEmpty(), "LeftClick on mounted plaque must unmount it");
        helper.assertBlockPresent(AewcysAlchemyRegistries.ALCHEMY_FURNACE.get(), MASTER_POS);
        helper.assertTrue(player.getInventory().contains(s -> s.getItem() instanceof RecipePlaqueItem),
                "Unmounted plaque must return to player inventory");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void liveProjectedMatchStateAndPurityPreviewWithoutRevealingUnmatched(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Ignite ordinary flame only at first
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));

        // Partial ingredients -> must NOT match or leak any recipe
        shiftInsert(helper, player, AewcysAlchemyRegistries.XUANYIN_ICEMARROW_GRASS.get(), 1);
        helper.assertTrue(furnace.getOccupiedSlotCount() == 1 && furnace.getProjectedMatchState() == 0,
                "Partial ingredients must remain unmatched (state 0)");

        // Complete Tier 4 Spirit Pill mains (Xuanyin -16 + Thundervein +16 + Azure Lotus 0 = 0) under ordinary-only flame -> valid liquid (state 1, needs DUAL)
        shiftInsert(helper, player, AewcysAlchemyRegistries.THUNDERVEIN_VINE.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT.get(), 1);
        meltMainsToAux(helper, furnace, player);
        helper.assertTrue(!furnace.isTurbidLiquid()
                        && furnace.getProjectedMatchState() == 1
                        && furnace.getProjectedRequiredFlame() == AlchemyRecipe.FlameRequirement.DUAL.ordinal()
                        && furnace.getProjectedTier() == 4
                        && !furnace.isProjectedTribulation(),
                "Matched Tier 4 recipe melted on single flame must stay valid liquid, report DUAL requirement, and not project tribulation below 91 purity");

        // Add Soul Flame -> state 2, netThermal = 0 (BALANCED +12), but missing Phase-2 catalyst -> expectedFlawed until catalyst added!
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getProjectedMatchState() == 2 && furnace.isExpectedFlawed(),
                "Missing mandatory Phase-2 catalyst must preview flawed until a valid catalyst is added");

        // Drop Nectar Moss catalyst (thermal 0, purity +2, dual-flame resonance +2, +3 Metal resonance) -> 58 + 12 + 4 + 3 - 10 + 4 = 71!
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        helper.assertTrue(furnace.getOccupiedSlotCount() == 4 && !furnace.isExpectedFlawed() && furnace.getExpectedPurity() == 71,
                "Adding mandatory aux catalyst must unlock live expected purity preview (expected 71, got " + furnace.getExpectedPurity() + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void herbDataMapLoadedAndLosslessMigrationWithNullSafeDegradation(GameTestHelper helper) {
        HerbProperties blaze = AewcysAlchemyDataMaps.getHerbProperties(Items.BLAZE_POWDER);
        HerbProperties blueIce = AewcysAlchemyDataMaps.getHerbProperties(Items.BLUE_ICE);
        HerbProperties lingzhi = AewcysAlchemyDataMaps.getHerbProperties(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get());
        HerbProperties chixiao = AewcysAlchemyDataMaps.getHerbProperties(AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS.get());
        HerbProperties taiyin = AewcysAlchemyDataMaps.getHerbProperties(AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get());
        HerbProperties rotten = AewcysAlchemyDataMaps.getHerbProperties(Items.ROTTEN_FLESH);
        HerbProperties unmapped = AewcysAlchemyDataMaps.getHerbProperties(Items.STICK);

        helper.assertTrue(blaze == null && blueIce == null && rotten == null && unmapped == null,
                "All vanilla items must be unmapped from chamber herb_properties DataMap (100% pure mod spirit-herb chamber)");
        helper.assertTrue(chixiao != null && chixiao.thermal() == 18 && chixiao.purityDelta() == 6 && chixiao.speedDelta() == -0.10f && chixiao.canBeAux(),
                "Chixiao Phoenix Grass DataMap entry must preserve thermal +18 and calibrated auxiliary stats");
        helper.assertTrue(taiyin != null && taiyin.thermal() == -18 && taiyin.purityDelta() == 7 && taiyin.tribulationGuard() == 0.24f,
                "Taiyin Purifying Lotus DataMap entry must preserve thermal -18 and tribulation guard 0.24");
        ItemStack centuryLingzhi = HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1);
        helper.assertTrue(lingzhi != null && lingzhi.tier() == 5 && lingzhi.potency() == 1440
                        && Math.abs(lingzhi.effectivePotency(centuryLingzhi) - 2160.0f) < 0.01f
                        && lingzhi.primaryTrait().orElse(null) == com.aewcys.alchemy.api.HerbTrait.LONGEVITY
                        && lingzhi.secondaryTrait().orElse(null) == com.aewcys.alchemy.api.HerbTrait.CULTIVATION,
                "Century Nine-Leaf Lingzhi must scale 7-tier potency 1440 by 1.5x to 2160.0 with Longevity/Cultivation traits");

        // Unmapped items must degrade safely with zero NPE in both evaluators
        AuxiliaryEvaluator.AuxSummary unmappedAux = AuxiliaryEvaluator.evaluate(List.of(new ItemStack(Items.STICK)), true, true);
        helper.assertTrue(unmappedAux.purityDelta() == -8 && !unmappedAux.ruinedByImpurity(),
                "Unmapped item in aux slot must safely degrade to -8 filler without throwing");
        AlchemyThermalEvaluator.ThermalAssessment unmappedThermal = AlchemyThermalEvaluator.evaluate(List.of(new ItemStack(Items.STICK)), false, false);
        helper.assertTrue(unmappedThermal.netThermal() == 0 && unmappedThermal.state() == AlchemyThermalEvaluator.ThermalState.BALANCED,
                "Unmapped item must contribute 0 thermal without throwing");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void thermalEvaluatorPerSlotStackingFlameOffsetAndFiveStates(GameTestHelper helper) {
        // 1) Stack count 64 in 1 slot must count strictly ONCE (+16), never 64*16
        var singleStacked = AlchemyThermalEvaluator.evaluate(List.of(new ItemStack(AewcysAlchemyRegistries.THUNDERVEIN_VINE.get(), 64)), false, false);
        helper.assertTrue(singleStacked.netThermal() == 16 && singleStacked.state() == AlchemyThermalEvaluator.ThermalState.OVERHEATED,
                "Single stacked slot of 64 Thundervein Vine must count once (+16, OVERHEATED)");

        // 2) Same item across 2 separate slots must stack (NOT deduplicated by item ID): Qingling(-8) + Qingling(-8) = -16
        var twoSameSlots = AlchemyThermalEvaluator.evaluate(
                List.of(new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1),
                        new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 16)), false, false);
        helper.assertTrue(twoSameSlots.netThermal() == -16 && twoSameSlots.state() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED,
                "Two separate Qingling Sprout slots must stack to -16 (OVERCOOLED) without ID deduplication");

        // 3) Flame offsets on [-25..+25]: Ordinary (+6), Soul (-6), Dual (0) -> test all 5 states live on cauldron
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Dual flame (0) + Vitality mains Dewdrop(0) + Ironbone(+8), melt to AUX_TUNING + NectarMoss(0) -> +8 (WARM, 1 step from BALANCED: -15)
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        helper.assertTrue(furnace.getNetThermal() == 8 && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.WARM,
                "Dual flame + Vitality herb mains (+8) in AUX_TUNING must evaluate to +8 (WARM)");
        int warmPurity = furnace.getExpectedPurity();

        // Extinguish to Soul-only (-6) -> netThermal +2 (BALANCED [-5..+5]), purity jumps from -15 to +12 (+27) minus dual-flame aux resonance (-2) = +25
        furnace.extinguishAll(helper.getLevel(), helper.absolutePos(MASTER_POS));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getNetThermal() == 2 && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.BALANCED,
                "Switching to Soul flame must live-update thermal to +2 (BALANCED [-5..+5])");
        helper.assertTrue(furnace.getExpectedPurity() == warmPurity + 25,
                "BALANCED ideal match (+12) vs 1-step-off WARM (-15) minus dual resonance (-2) must grant +25 purity (got "
                        + (furnace.getExpectedPurity() - warmPurity) + ")");

        // Add Qingling Sprout (-8) -> -6 (COOL [-15..-6])
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1);
        helper.assertTrue(furnace.getNetThermal() == -6 && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.COOL,
                "Adding 1 Qingling Sprout must live-update thermal to -6 (COOL)");

        // Add Frostjade Orchid (-15) -> -21 (OVERCOOLED [-25..-16])
        shiftInsert(helper, player, AewcysAlchemyRegistries.FROSTJADE_ORCHID.get(), 1);
        helper.assertTrue(furnace.getNetThermal() == -21 && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED,
                "Adding Frostjade Orchid must live-update thermal to -21 (OVERCOOLED)");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void nonTribulationWearDisablesCauldronBlocksAllActionsAndRepairs(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Mount a recorded plaque first and insert 1 Dewdrop Herb while lit
        ItemStack recorded = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER1.get(), 1,
                "aewcys_alchemy:vitality_pill", "aewcys_alchemy:vitality_pill",
                List.of("aewcys_alchemy:dewdrop_herb", "aewcys_alchemy:crimson_beard_herb"),
                true, false, 74, false, 2);
        helper.assertTrue(furnace.tryMountPlaque(recorded, player), "Plaque mount setup should succeed");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);

        // Apply lethal non-tribulation thermal wear (100) -> MUST NOT shatter; MUST disable in-place
        furnace.applyNonTribulationWear(helper.getLevel(), helper.absolutePos(MASTER_POS), 100,
                AlchemyThermalEvaluator.ThermalState.OVERHEATED);
        helper.assertBlockPresent(AewcysAlchemyRegistries.ALCHEMY_FURNACE.get(), MASTER_POS);
        helper.assertTrue(furnace.isDisabled() && furnace.getIntegrity() == 0 && !furnace.isAnyFlameLit(),
                "Non-tribulation 0 integrity must disable cauldron without shattering and extinguish flames");
        helper.assertTrue(!furnace.hasNoIngredients(), "Disabled cauldron must preserve existing contents");

        // 1) Block ordinary & soul ignition while disabled
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(!furnace.isAnyFlameLit(), "Disabled cauldron must block ignition");

        // 2) Block glass sealing while disabled
        toggleSeal(helper, player);
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, false);

        // 3) Block normal ingredient insertion while disabled
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 3));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(player.getMainHandItem().getCount() == 3 && furnace.getOccupiedSlotCount() == 1,
                "Disabled cauldron must reject normal ingredient insertion");

        // 4) Block plaque 1-click loading while disabled
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.getInventory().setItem(1, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 4));
        player.getInventory().setItem(2, new ItemStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 4));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        helper.assertTrue(furnace.getOccupiedSlotCount() == 1, "Disabled cauldron must reject plaque 1-click loading");

        // 5) Repair with Gold Ingot on front window immediately restores cauldron usability
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 1));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(!furnace.isDisabled() && furnace.getIntegrity() == 45,
                "Gold Ingot must repair disabled cauldron from any hit zone back to 45/100");

        // After repair, ignition & two-stage melt/seal work again
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isOrdinaryLit(), "Repaired cauldron must allow ignition again");
        meltMainsToAux(helper, furnace, player);
        toggleSeal(helper, player);
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, true);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void dualChannelHerbIdentificationTasteAndCauldronImmediateUnlock(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Channel A: Tasting a Spirit Herb (Dewdrop Herb) unlocks it immediately
        ItemStack dewdrop = new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get());
        helper.assertTrue(!HerbIdentificationHandler.isKnownBy(player, dewdrop), "Dewdrop Herb must start unidentified");
        NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(player, dewdrop, 0, ItemStack.EMPTY));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, dewdrop), "Tasting Dewdrop Herb must unlock identification");

        // Channel B1: Inserting a Spirit Herb (Frostjade Orchid) into a lit cauldron unlocks it immediately
        ItemStack frostjade = new ItemStack(AewcysAlchemyRegistries.FROSTJADE_ORCHID.get());
        helper.assertTrue(!HerbIdentificationHandler.isKnownBy(player, frostjade), "Frostjade Orchid must start unidentified");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.FROSTJADE_ORCHID.get(), 1);
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, frostjade),
                "Inserting Frostjade Orchid into a lit cauldron must immediately unlock it for the acting player");

        // Channel B2: Igniting a cauldron that already holds Tinder Blossom unlocks it immediately for the igniting player
        furnace.extinguishAll(helper.getLevel(), helper.absolutePos(MASTER_POS));
        furnace.getIngredients().set(1, new ItemStack(AewcysAlchemyRegistries.TINDER_BLOSSOM.get(), 1));
        ItemStack tinder = new ItemStack(AewcysAlchemyRegistries.TINDER_BLOSSOM.get());
        helper.assertTrue(!HerbIdentificationHandler.isKnownBy(player, tinder), "Tinder Blossom must start unidentified");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, tinder),
                "Igniting cauldron must immediately unlock all mapped items already inside for the acting player");

        // Verify copyOnDeath() copies all 3 unlocked herbs across PlayerEvent.Clone(wasDeath = true)
        Player respawned = helper.makeMockPlayer(GameType.SURVIVAL);
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, player, true));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(respawned, dewdrop)
                        && HerbIdentificationHandler.isKnownBy(respawned, frostjade)
                        && HerbIdentificationHandler.isKnownBy(respawned, tinder),
                "copyOnDeath() must preserve all unlocked herbs across death/respawn");

        // Verify world-save NBT persistence round-trip via full Player saveWithoutId/load
        net.minecraft.nbt.CompoundTag playerNbt = new net.minecraft.nbt.CompoundTag();
        player.saveWithoutId(playerNbt);
        Player reloaded = helper.makeMockPlayer(GameType.SURVIVAL);
        reloaded.load(playerNbt);
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(reloaded, dewdrop)
                        && HerbIdentificationHandler.isKnownBy(reloaded, frostjade)
                        && HerbIdentificationHandler.isKnownBy(reloaded, tinder),
                "Reloaded player NBT must retain all 3 unlocked herbs across world restart");

        // Codec persistence round-trip verification
        KnownHerbsData saved = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        var encoded = KnownHerbsData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        KnownHerbsData decoded = KnownHerbsData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        helper.assertTrue(decoded.knownIds().equals(saved.knownIds()) && decoded.knownIds().size() == 3,
                "KnownHerbsData Codec must round-trip all 3 unlocked herb IDs losslessly");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void patchouliCompendiumBookLoadedCraftableAndGrantedOnce(GameTestHelper helper) {
        helper.assertTrue(PatchouliCompat.isLoaded(), "Patchouli must be loaded in local dev/GameTest runtime");

        ItemStack book = PatchouliCompat.createCompendiumStack();
        helper.assertTrue(!book.isEmpty(), "PatchouliCompat must produce a valid Compendium book stack");

        // Verify conditional book crafting recipe loaded cleanly and produces the exact Compendium stack
        var recipeOpt = helper.getLevel().getRecipeManager()
                .byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "alchemy_compendium"));
        helper.assertTrue(recipeOpt.isPresent(), "Conditional alchemy_compendium book recipe must load when Patchouli is installed");
        ItemStack craftedBook = recipeOpt.get().value().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(ItemStack.isSameItemSameComponents(craftedBook, book),
                "Crafted alchemy_compendium recipe output must match PatchouliAPI book stack components");

        // Verify first-join gift grants exactly once and never duplicates
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(GuideBookGiftHandler.tryGrantGuideBookOnce(player), "First join must grant the Compendium once");
        helper.assertTrue(!GuideBookGiftHandler.tryGrantGuideBookOnce(player), "Subsequent joins must not grant duplicate books");
        int bookCount = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack slot = player.getInventory().getItem(i);
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, book)) {
                bookCount += slot.getCount();
            }
        }
        helper.assertTrue(bookCount == 1, "Player inventory must contain exactly 1 Compendium book (found " + bookCount + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void mainSlotCapMeltDoubleClickGuardAndUnlitLoad(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Load 5 distinct main items while UNLIT; 6th distinct item must be blocked in MAIN_LOADING
        insertNineTurnMains(helper, player, 2);
        helper.assertTrue(furnace.getOccupiedSlotCount() == 5 && !furnace.isAnyFlameLit(),
                "MAIN_LOADING must allow up to 5 main slots even before ignition");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 2));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(player.getMainHandItem().getCount() == 2 && furnace.getOccupiedSlotCount() == 5,
                "6th distinct ingredient must be blocked in MAIN_LOADING");

        // 2) Light both flames and start MELTING_MAIN (window stays OPEN)
        lightBothFlames(helper, player);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN,
                "First Shift+R-Click must enter MELTING_MAIN");
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, false);

        // 3) Double-click guard: Shift+R-Click during MELTING_MAIN must NOT seal or skip to AUX_TUNING
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN,
                "Second Shift+R-Click during MELTING_MAIN must be ignored");
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, false);

        // 4) Halfway extinguish pauses melt without clearing mains; relight resumes to AUX_TUNING
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        for (int i = 0; i < 20; i++) {
            AlchemyFurnaceBlockEntity.serverTick(helper.getLevel(), masterAbs, helper.getBlockState(MASTER_POS), furnace);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontHearthHit(helper));
        helper.assertTrue(!furnace.isAnyFlameLit() && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN && furnace.getMeltTicks() == 20,
                "Extinguishing mid-melt must pause progress without clearing mains");
        AlchemyFurnaceBlockEntity.serverTick(helper.getLevel(), masterAbs, helper.getBlockState(MASTER_POS), furnace);
        helper.assertTrue(furnace.getMeltTicks() == 20, "Paused melt must not advance while unlit");

        lightBothFlames(helper, player);
        for (int i = 0; i < 30; i++) {
            AlchemyFurnaceBlockEntity.serverTick(helper.getLevel(), masterAbs, helper.getBlockState(MASTER_POS), furnace);
        }
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && !furnace.isTurbidLiquid()
                        && furnace.getMeltedMainCount() == 5
                        && furnace.getTargetBatch() == 2,
                "Relighting must finish MELTING_MAIN into valid AUX_TUNING with targetBatch=2");

        // 5) Empty-hand extract in AUX_TUNING cannot extract irreversible melted mains
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getOccupiedSlotCount() == 5, "Melted mains must be irreversible to empty-hand extract");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void auxTuningLiveThermalAndImmediateIdentification(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // MAIN_LOADING stays thermally neutral (no misleading overheat/overcool before melt)
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 2);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 2);
        helper.assertTrue(!furnace.isThermalEvaluationActive()
                        && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.BALANCED,
                "MAIN_LOADING must keep thermal evaluation inactive");

        // Melt into AUX_TUNING -> thermal activates live (+1 WARM on Dual Flame + Dewdrop(0) + Crimson Beard(+1))
        meltMainsToAux(helper, furnace, player);
        helper.assertTrue(furnace.isThermalEvaluationActive()
                        && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.WARM,
                "AUX_TUNING must immediately activate live thermal state (+1 WARM)");

        // Insert Qingling Sprout (-8) -> balances +8 to 0 AND immediately unlocks Qingling Sprout in KnownHerbsData
        ItemStack qingling = new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get());
        helper.assertTrue(!HerbIdentificationHandler.isKnownBy(player, qingling), "Qingling Sprout starts unidentified");
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1);
        helper.assertTrue(furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.BALANCED,
                "Qingling Sprout must immediately balance netThermal to 0");
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, qingling),
                "Inserting aux in AUX_TUNING must immediately unlock KnownHerbsData");

        // NBT save/load round-trip preserves AUX_TUNING state completely
        net.minecraft.nbt.CompoundTag tag = furnace.saveWithoutMetadata(helper.getLevel().registryAccess());
        AlchemyFurnaceBlockEntity reloaded = new AlchemyFurnaceBlockEntity(helper.absolutePos(MASTER_POS), helper.getBlockState(MASTER_POS));
        reloaded.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertTrue(reloaded.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && reloaded.getMeltedMainCount() == 2
                        && reloaded.getTargetBatch() == 2
                        && !reloaded.isTurbidLiquid(),
                "NBT persistence must preserve full two-stage AUX_TUNING state across reload");

        // Extract aux back to 0 aux slots -> 0-aux sealing MUST still be allowed (non-mandatory aux)
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getAuxSlotCount() == 0, "Aux slot should be removable in AUX_TUNING");
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING,
                "AUX_TUNING must allow sealing with 0 auxiliaries");
        helper.assertBlockProperty(MASTER_POS, AlchemyFurnaceBlock.SEALED, true);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void waterBottleDualZoneAndEmptyBottleScoopPour(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 3);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 3);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 2);

        // 1) Water bottle on lower hearth -> extinguishes fire ONLY, keeps molten liquid & aux
        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontHearthHit(helper));
        helper.assertTrue(!furnace.isAnyFlameLit()
                        && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && furnace.getMeltedMainCount() == 2,
                "Water bottle on hearth must extinguish fire while preserving molten liquid");

        // 2) Empty glass bottle on upper/mid liquid -> scoops MedicinalLiquidBottle, refunds aux, resets to MAIN_LOADING
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 1));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING
                        && furnace.hasNoIngredients(),
                "Empty glass bottle on liquid must scoop liquid and reset cauldron to MAIN_LOADING");
        helper.assertTrue(player.getInventory().contains(new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get())),
                "Scooping liquid must safely return unmelted aux items to player");

        ItemStack scoopedBottle = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof MedicinalLiquidBottleItem) {
                scoopedBottle = s;
                break;
            }
        }
        helper.assertTrue(!scoopedBottle.isEmpty()
                        && MedicinalLiquidBottleItem.getLiquidData(scoopedBottle).batchCount() == 3
                        && !MedicinalLiquidBottleItem.getLiquidData(scoopedBottle).turbid(),
                "Player must receive filled MedicinalLiquidBottle with batchCount=3");

        // 3) Pour MedicinalLiquidBottle back into empty cauldron -> restores AUX_TUNING & returns empty glass bottle
        player.setItemInHand(InteractionHand.MAIN_HAND, scoopedBottle);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && furnace.getMeltedMainCount() == 2
                        && furnace.getTargetBatch() == 3,
                "Pouring MedicinalLiquidBottle must restore AUX_TUNING with batchCount=3");

        // 4) Water bottle on upper/mid liquid -> washes & clears liquid completely, resetting to MAIN_LOADING
        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING
                        && furnace.hasNoIngredients(),
                "Water bottle on liquid zone must wash and clear the chamber back to MAIN_LOADING");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void turbidLiquidFastCondenseNoTribulationAndCompostable(GameTestHelper helper) {
        // Verify Charred Pill is compostable (0.5 chance) via NeoForge COMPOSTABLES DataMap
        var compost = AewcysAlchemyRegistries.CHARRED_PILL.get().builtInRegistryHolder()
                .getData(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.COMPOSTABLES);
        helper.assertTrue(compost != null && Math.abs(compost.chance() - 0.5f) < 0.001f,
                "Charred Pill must have 0.5 compostable chance registered in NeoForge DataMap");

        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        // Mundane items (Stick) are rejected outright; clashing T1 herbs (Gale Grass [Wood] + Ironbone Vine [Metal]) melt into turbidLiquid
        shiftInsert(helper, player, Items.STICK, 2);
        helper.assertTrue(furnace.hasNoIngredients(), "Mundane Stick must be rejected from pure spirit-herb chamber");
        shiftInsert(helper, player, AewcysAlchemyRegistries.GALE_GRASS.get(), 2);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 2);
        meltMainsToAux(helper, furnace, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && furnace.isTurbidLiquid(),
                "Invalid mains must melt into turbidLiquid without error");

        // Seal -> fast-condense in 50 ticks with NO tribulation/weather -> produces 2 Charred Pills & blocks plaque inscription
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING,
                "Turbid liquid must allow sealing for fast-condense");

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getCloudIntensity() == 0.0f && !furnace.isProjectedTribulation(),
                    "Turbid fast-condense must never trigger tribulation storm");
            helper.assertTrue(furnace.getTotalOutputCount() == 2
                            && furnace.getOutputs().get(0).is(AewcysAlchemyRegistries.CHARRED_PILL.get()),
                    "Turbid fast-condense must produce 2 Charred Pills cleanly");
            toggleSeal(helper, player);
            ItemStack blankT1 = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER1.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, blankT1);
            simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
            helper.assertTrue(!((RecipePlaqueItem) blankT1.getItem()).getPlaqueData(blankT1).recorded(),
                    "Turbid Charred Pill output must NOT allow inscribing a blank plaque");
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 360)
    public static void plaqueDirectCondenseAndBatchExcessAuxRefund(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Part 1: Mounted plaque 1-click load follows unified two-stage flow (MAIN_LOADING -> MELTING_MAIN -> AUX_TUNING)
        // preserving main/aux partition even when plaque also includes an aux item, and letting players add aux before sealing
        ItemStack plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER1.get(), 1,
                "aewcys_alchemy:vitality_pill", "aewcys_alchemy:vitality_pill",
                List.of("aewcys_alchemy:dewdrop_herb", "aewcys_alchemy:crimson_beard_herb", "aewcys_alchemy:nectar_moss"),
                true, true, 74, false, 2);
        helper.assertTrue(furnace.tryMountPlaque(plaque, player), "Plaque mount must succeed");
        lightBothFlames(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.getInventory().setItem(1, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 4));
        player.getInventory().setItem(2, new ItemStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 4));
        player.getInventory().setItem(3, new ItemStack(AewcysAlchemyRegistries.NECTAR_MOSS.get(), 4));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING
                        && !furnace.isPlaqueReady()
                        && furnace.getPlaqueMainCount() == 2,
                "Plaque 1-click load must remain in MAIN_LOADING with mainCount=2");
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN
                        && !helper.getBlockState(MASTER_POS).getValue(AlchemyFurnaceBlock.SEALED),
                "First Shift+R-Click after plaque load must start MELTING_MAIN with window OPEN");
        for (int i = 0; i < AlchemyFurnaceBlockEntity.MELT_DURATION_TICKS; i++) {
            AlchemyFurnaceBlockEntity.serverTick(helper.getLevel(), helper.absolutePos(MASTER_POS), helper.getBlockState(MASTER_POS), furnace);
        }
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && !furnace.isTurbidLiquid()
                        && furnace.getMeltedMainCount() == 2
                        && furnace.getIngredients().get(2).isEmpty(),
                "Plaque main load must melt into AUX_TUNING cleanly without pre-loading aux slots");
        // Step 2 in AUX_TUNING: clicking the mounted plaque loads the inscribed Nectar Moss aux into slot [2]
        player.setShiftKeyDown(false);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        helper.assertTrue(furnace.getIngredients().get(2).is(AewcysAlchemyRegistries.NECTAR_MOSS.get()),
                "Second-stage plaque click in AUX_TUNING must load inscribed Nectar Moss into aux slot [2]");
        // Player can still add extra auxiliary ingredients in AUX_TUNING after plaque aux load
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getIngredients().get(3).is(AewcysAlchemyRegistries.QINGLING_SPROUT.get()),
                "Player must be able to add extra auxiliary ingredients in AUX_TUNING after plaque load");
        // Wash chamber & unmount plaque to test Part 2 cleanly
        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        furnace.tryUnmountPlaque(player);

        // Part 2: Manual AUX_TUNING Shift+R-Click aux auto-caps at targetBatch (2); single-click excess (4) refunds 2 on finish
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 2);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 2);
        meltMainsToAux(helper, furnace, player);

        // Shift+R-Click stack of 16 Qingling Sprout -> auto-capped at targetBatch=2!
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 16);
        helper.assertTrue(furnace.getIngredients().get(2).getCount() == 2 && player.getMainHandItem().getCount() == 14,
                "Shift+R-Click aux in AUX_TUNING must auto-cap to targetBatch=2");

        // Single-click 2 extra Qingling Sprouts into slot 2 -> total 4 (2 excess over actualBatch=2)
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 2));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.getIngredients().get(2).getCount() == 4, "Slot 2 should hold 4 Qingling Sprouts (2 excess)");

        player.getInventory().clearContent();
        toggleSeal(helper, player);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getTotalOutputCount() == 2 && furnace.hasNoIngredients(),
                    "Batch of 2 Vitality pills must complete and clear chamber");
            int refundedAux = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(AewcysAlchemyRegistries.QINGLING_SPROUT.get())) {
                    refundedAux += s.getCount();
                }
            }
            for (var entity : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(MASTER_POS)).inflate(4.0))) {
                if (entity.getItem().is(AewcysAlchemyRegistries.QINGLING_SPROUT.get())) {
                    refundedAux += entity.getItem().getCount();
                }
            }
            helper.assertTrue(refundedAux == 2,
                    "Exactly 2 excess Qingling Sprouts above actualBatch=2 must be safely refunded (found " + refundedAux + ")");
        });
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void spiritHerbPlantingSpadeHarvestAndCenturyGuard(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();
        BlockPos soilRel = new BlockPos(1, 1, 1);
        BlockPos plantRel = soilRel.above();
        BlockPos soilAbs = helper.absolutePos(soilRel);
        BlockPos plantAbs = helper.absolutePos(plantRel);

        helper.setBlock(soilRel, Blocks.FARMLAND);

        // 1) Century herb cannot be directly transplanted (prevents accidental downgrade)
        ItemStack centuryDew = HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, centuryDew);
        BlockHitResult soilHit = new BlockHitResult(Vec3.atCenterOf(soilAbs).add(0, 0.5, 0), Direction.UP, soilAbs, false);
        centuryDew.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, soilHit));
        helper.assertBlockPresent(Blocks.AIR, plantRel);

        // 2) Mature Dewdrop Herb plants cleanly onto Farmland at Stage 0
        ItemStack matureDew = new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, matureDew);
        matureDew.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, soilHit));
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get(), plantRel);
        helper.assertBlockProperty(plantRel, SpiritHerbBlock.AGE, 0);

        // 3) Bonemeal advances Stage 0 -> Stage 1, and MUST refuse Stage 1 -> Stage 2 Century
        SpiritHerbBlock dewBlock = AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get();
        helper.assertTrue(dewBlock.isValidBonemealTarget(level, plantAbs, level.getBlockState(plantAbs)),
                "Stage 0 herb must be valid bonemeal target");
        dewBlock.performBonemeal(level, level.random, plantAbs, level.getBlockState(plantAbs));
        helper.assertBlockProperty(plantRel, SpiritHerbBlock.AGE, 1);
        helper.assertTrue(!dewBlock.isValidBonemealTarget(level, plantAbs, level.getBlockState(plantAbs)),
                "Bonemeal must NEVER push Stage 1 herb to Century Stage 2");

        // 4) Jade Herb Spade right-click on Century herb harvests Century AND keeps root at Age 0
        level.setBlock(plantAbs, dewBlock.defaultBlockState().setValue(SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE), 3);
        player.getInventory().clearContent();
        ItemStack spade = new ItemStack(AewcysAlchemyRegistries.JADE_HERB_SPADE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, spade);
        BlockHitResult plantHit = new BlockHitResult(Vec3.atCenterOf(plantAbs), Direction.UP, plantAbs, false);
        helper.useBlock(plantRel, player, plantHit);
        helper.assertBlockProperty(plantRel, SpiritHerbBlock.AGE, 0);
        boolean gotCentury = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(AewcysAlchemyRegistries.DEWDROP_HERB.get())
                    && HerbMaturityData.getTier(s) == HerbMaturityData.Tier.CENTURY) {
                gotCentury = true;
            }
        }
        helper.assertTrue(gotCentury, "Jade Herb Spade right-click must harvest Century herb while keeping root at Stage 0");

        // 5) Tier 3-5 herb broken WITHOUT Jade Herb Spade drops ONLY Damaged (0.6x)
        SpiritHerbBlock ginsengBlock = AewcysAlchemyRegistries.PURPLE_SUN_GINSENG_BLOCK.get();
        BlockState matureGinseng = ginsengBlock.defaultBlockState().setValue(SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE);
        level.setBlock(plantAbs, matureGinseng, 3);
        var noSpadeDrops = net.minecraft.world.level.block.Block.getDrops(matureGinseng, level, plantAbs, null, player, ItemStack.EMPTY);
        helper.assertTrue(noSpadeDrops.size() == 1
                        && HerbMaturityData.getTier(noSpadeDrops.get(0)) == HerbMaturityData.Tier.DAMAGED,
                "Breaking Tier 3-5 herb without Jade Herb Spade must yield only a Damaged (0.6x) stalk");

        // 6) Starfall Flower closed daytime bud yields Mature instead of Century
        BlockState closedStarfall = AewcysAlchemyRegistries.STARFALL_FLOWER_BLOCK.get().defaultBlockState()
                .setValue(SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE)
                .setValue(StarfallFlowerBlock.BLOOMING, false);
        helper.assertTrue(AewcysAlchemyRegistries.STARFALL_FLOWER_BLOCK.get().resolveHarvestTier(closedStarfall)
                        == HerbMaturityData.Tier.MATURE,
                "Closed daytime Starfall Flower must harvest Mature instead of Century");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void spiritHerbTastingAndCatalysisRangeHooks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();

        // 1) Channel A tasting: finishing a Spirit Herb unlocks KnownHerbsData
        ItemStack dew = new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get());
        helper.assertTrue(!HerbIdentificationHandler.isKnownBy(player, dew), "Dewdrop Herb starts unidentified");
        NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(player, dew, 0, ItemStack.EMPTY));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, dew), "Tasting Dewdrop Herb must unlock KnownHerbsData");

        // 2) Charred Pill on Clearheart Bamboo Shoot on Soul Soil mutates to Nether Moss
        BlockPos soulRel = new BlockPos(0, 1, 0);
        BlockPos coldRel = soulRel.above();
        helper.setBlock(soulRel, Blocks.SOUL_SOIL);
        helper.setBlock(coldRel, AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get(), 16));
        BlockHitResult coldHit = new BlockHitResult(Vec3.atCenterOf(helper.absolutePos(coldRel)), Direction.UP, helper.absolutePos(coldRel), false);
        for (int i = 0; i < 16 && !level.getBlockState(helper.absolutePos(coldRel)).is(AewcysAlchemyRegistries.NETHER_MOSS_BLOCK.get()); i++) {
            helper.useBlock(coldRel, player, coldHit);
        }
        helper.assertBlockPresent(AewcysAlchemyRegistries.NETHER_MOSS_BLOCK.get(), coldRel);

        // 3) Range catalysis: Tribulation converts nearby mature Tier-3 Purple Sun Ginseng -> Thundervein Vine
        BlockPos gSoilRel = new BlockPos(2, 1, 0);
        BlockPos gPlantRel = gSoilRel.above();
        helper.setBlock(gSoilRel, Blocks.FARMLAND);
        helper.setBlock(gPlantRel, AewcysAlchemyRegistries.PURPLE_SUN_GINSENG_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        int converted = SpiritHerbCatalysisHandler.tryCatalyzeThunderveinVine(level, helper.absolutePos(MASTER_POS), List.of());
        helper.assertTrue(converted >= 1, "Tribulation catalysis must convert nearby mature Tier-3 herb");
        helper.assertBlockPresent(AewcysAlchemyRegistries.THUNDERVEIN_VINE_BLOCK.get(), gPlantRel);

        // 4) Range catalysis: Dual-Flame T4-5 condense derives Nine-Leaf Lingzhi next to Century Tier-4 herb
        BlockPos adjSoilRel = new BlockPos(2, 1, 1);
        BlockPos adjPlantRel = adjSoilRel.above();
        helper.setBlock(adjSoilRel, Blocks.FARMLAND);
        helper.setBlock(adjPlantRel, Blocks.AIR);
        level.setBlock(helper.absolutePos(gPlantRel),
                AewcysAlchemyRegistries.THUNDERVEIN_VINE_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE), 3);
        int derived = SpiritHerbCatalysisHandler.tryDeriveNineLeafLingzhi(level, helper.absolutePos(MASTER_POS));
        helper.assertTrue(derived == 1, "Dual-Flame condense catalysis must derive 1 Nine-Leaf Lingzhi sprout");
        helper.assertBlockPresent(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI_BLOCK.get(), adjPlantRel);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 260)
    public static void purityCalibrationNormalCenturyAndGrandTribulationDoubleEfficacy(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Normal 1.0x Vitality mains (Dewdrop 0 + Ironbone +8) + Soul Flame (-6) = +2 (BALANCED +12) + 2 normal aux (0)
        //    58 + 12(thermal) + 4(exact) + 5(aux: 2+2+1) = 79 -> [70, 79] FINE without tribulation!
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        int normalPurity = furnace.getExpectedPurity();
        helper.assertTrue(normalPurity >= 70 && normalPurity <= 82 && !furnace.isProjectedTribulation(),
                "Normal 1.0x balanced Vitality must land in FINE band without tribulation (got " + normalPurity + ")");

        // Wash & reset for Century mains test
        player.setItemInHand(InteractionHand.MAIN_HAND, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));

        // 2) Century 1.5x Vitality mains (+14) + Soul Flame (-6) + Stonemarrow aux (Earth 30 -> leads over Water 15, +0 Wood resonance, +2 aux) -> 58+12+14+4+2 = 90 (REFINED, no tribulation)
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.IRONBONE_VINE.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.STONEMARROW_MUSHROOM.get(), 1);
        int centuryMainsPurity = furnace.getExpectedPurity();
        helper.assertTrue(centuryMainsPurity >= 84 && centuryMainsPurity <= 90 && !furnace.isProjectedTribulation(),
                "Century 1.5x mains + neutral non-resonating Stonemarrow catalyst must land in REFINED [84..90] (got " + centuryMainsPurity + ")");

        // 3) Swap to 2 Century neutral aux (Dewdrop + Nine-Leaf Lingzhi) -> caps at Bagua's 97 (TRIB_TWO Medium Tribulation, 2.40x, +1 amp)!
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        helper.assertTrue(furnace.getExpectedPurity() == 97 && furnace.isProjectedTribulation(),
                "Bagua Cauldron must cap Century Tier 1 Vitality Pill at 97 (Immortal Medium Tribulation, got " + furnace.getExpectedPurity() + ")");

        toggleSeal(helper, player);
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 820);
        helper.assertTrue(furnace.getTotalOutputCount() == 1, "Immortal Medium Tribulation Vitality Pill must complete");
        ItemStack pill = furnace.getOutputs().get(0);
        PillQualityData q = pill.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(q != null && q.purity() == 95 && q.qualityTier() == PillQualityData.QualityTier.TRIB_TWO
                        && !q.grandTribulation() && Math.abs(q.efficacyMultiplier() - 2.40f) < 0.01f && q.amplifierBoost() == 1,
                "Condensed 97 Bagua pill must quantize to TRIB_TWO (2.40x efficacy, +1 amp, non-grand; got " + q + ")");

        // Consume on damaged player -> must still grant scaled instant heal while vanilla MobEffects remain disabled
        player.setHealth(4.0f);
        pill.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(player.getHealth() > 10.0f && !player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION),
                "Consuming Immortal Grade pill must scale instant heal while suppressing vanilla MobEffects");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void plaqueMatureOnlyLoadAndMainMaturityMismatchGuard(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        lightBothFlames(helper, player);

        // 1) Main maturity mismatch guard: inserting Century Dewdrop when Mature Dewdrop is already in slot 0 must be blocked
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        ItemStack centuryDew = HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1);
        shiftInsertStack(helper, player, centuryDew);
        helper.assertTrue(furnace.getOccupiedSlotCount() == 1 && !player.getMainHandItem().isEmpty(),
                "Inserting different maturity of an existing main herb must be blocked cleanly");
        furnace.getIngredients().clear();

        // 2) Plaque 1-click load must strictly pull MATURE (1.0x) only: never touches Century (1.5x) or Damaged (0.6x)
        ItemStack plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER1.get(), 1,
                "aewcys_alchemy:vitality_pill", "aewcys_alchemy:vitality_pill",
                List.of("aewcys_alchemy:dewdrop_herb", "aewcys_alchemy:crimson_beard_herb"),
                true, true, 74, false, 2);
        furnace.tryMountPlaque(plaque, player);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.getInventory().setItem(1, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 3));
        player.getInventory().setItem(2, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.DAMAGED, 3));
        player.getInventory().setItem(3, new ItemStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 2));

        // No Mature Dewdrop -> must refuse load and preserve Century & Damaged stacks untouched
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        helper.assertTrue(furnace.hasNoIngredients()
                        && player.getInventory().getItem(1).getCount() == 3
                        && player.getInventory().getItem(2).getCount() == 3,
                "Plaque auto-load must refuse when only Century/Damaged herbs are present");

        // Add 1 Mature Dewdrop -> loads strictly 1 set, leaving Century & Damaged completely untouched
        player.getInventory().setItem(4, new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1));
        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        player.setShiftKeyDown(false);
        helper.assertTrue(furnace.getIngredients().get(0).getCount() == 1
                        && player.getInventory().getItem(1).getCount() == 3
                        && player.getInventory().getItem(2).getCount() == 3
                        && player.getInventory().getItem(4).isEmpty(),
                "Plaque auto-load must consume ONLY 1.0x Mature herbs and leave Century/Damaged untouched");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void timeDialAccelerationHerbsSkyAndCauldron(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Plant Dewdrop Herb beside Water -> TimeDial right-click bursts it from Stage 0 straight to Stage 2 Century
        BlockPos waterRel = new BlockPos(0, 1, 1);
        BlockPos soilRel = new BlockPos(1, 1, 1);
        BlockPos plantRel = soilRel.above();
        helper.setBlock(waterRel, Blocks.WATER);
        helper.setBlock(soilRel, Blocks.FARMLAND);
        helper.setBlock(plantRel, AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, 0));

        ItemStack dial = new ItemStack(AewcysAlchemyRegistries.TIME_DIAL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, dial);
        BlockPos plantAbs = helper.absolutePos(plantRel);
        BlockHitResult herbHit = new BlockHitResult(Vec3.atCenterOf(plantAbs), Direction.UP, plantAbs, false);
        dial.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, herbHit));
        helper.assertBlockProperty(plantRel, SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE);

        // 2) Right-click air skips +6000 dayTime ticks; Sneak+Right-click air cycles rate 1 -> 4 -> 16 -> 1
        long beforeTime = level.getDayTime();
        dial.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(level.getDayTime() == beforeTime + TimeDialItem.AIR_SKIP_TICKS,
                "TimeDial air right-click must advance dayTime by 6000 ticks");

        player.setShiftKeyDown(true);
        dial.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(SpiritHerbCatalysisHandler.getTimeDialRate(player.getUUID()) == 4, "First cycle must set 4x");
        dial.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(SpiritHerbCatalysisHandler.getTimeDialRate(player.getUUID()) == 16, "Second cycle must set 16x");
        dial.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(SpiritHerbCatalysisHandler.getTimeDialRate(player.getUUID()) == 1, "Third cycle must reset to 1x");
        player.setShiftKeyDown(false);

        // 3) Sneak+Right-click cauldron fast-forwards active MELTING_MAIN cleanly
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 1);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN, "Should enter MELTING_MAIN");

        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, dial);
        dial.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, frontWindowHit(helper)));
        dial.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, frontWindowHit(helper)));
        player.setShiftKeyDown(false);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING,
                "TimeDial Sneak+R-Click on cauldron must fast-forward MELTING_MAIN into AUX_TUNING");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void herbIdentificationUnlocksCompendiumAdvancements(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var server = level.getServer();
        var advManager = server.getAdvancements();

        // 1) All 10 spirit herbs must have silent hidden advancements loaded in ServerAdvancementManager
        List<Item> allHerbs = List.of(
                AewcysAlchemyRegistries.DEWDROP_HERB.get(),
                AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(),
                AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(),
                AewcysAlchemyRegistries.TINDER_BLOSSOM.get(),
                AewcysAlchemyRegistries.XUAN_TIDE_LOTUS.get(),
                AewcysAlchemyRegistries.PURPLE_SUN_GINSENG.get(),
                AewcysAlchemyRegistries.NETHER_MOSS.get(),
                AewcysAlchemyRegistries.THUNDERVEIN_VINE.get(),
                AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(),
                AewcysAlchemyRegistries.STARFALL_FLOWER.get()
        );
        for (Item herb : allHerbs) {
            var itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(herb);
            var advId = HerbIdentificationHandler.herbAdvancementId(itemId);
            var holder = advManager.get(advId);
            helper.assertTrue(holder != null && holder.value().display().isEmpty(),
                    "Silent hidden Compendium advancement must be loaded for " + advId);
        }

        // 2) Create a connected mock ServerPlayer: tasting Dewdrop Herb unlocks its Compendium advancement
        net.minecraft.server.level.ServerPlayer sp = helper.makeMockServerPlayerInLevel();
        ItemStack dew = new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get());
        var dewAdv = advManager.get(HerbIdentificationHandler.herbAdvancementId(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(dew.getItem())));
        helper.assertTrue(dewAdv != null && !sp.getAdvancements().getOrStartProgress(dewAdv).isDone(),
                "Dewdrop Compendium entry advancement must start locked");

        NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(sp, dew, 0, ItemStack.EMPTY));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(sp, dew)
                        && sp.getAdvancements().getOrStartProgress(dewAdv).isDone(),
                "Tasting Dewdrop Herb must both identify it and grant its Compendium unlock advancement");

        // 3) Reconciling KnownHerbsData on login/sync grants any missing herb advancements automatically
        var starId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(AewcysAlchemyRegistries.STARFALL_FLOWER.get());
        var starAdv = advManager.get(HerbIdentificationHandler.herbAdvancementId(starId));
        sp.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(),
                sp.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get()).withAdded(starId));
        helper.assertTrue(starAdv != null && !sp.getAdvancements().getOrStartProgress(starAdv).isDone(),
                "Pre-existing KnownHerbs entry without advancement starts ungranted");
        int synced = HerbIdentificationHandler.syncHerbAdvancements(sp);
        helper.assertTrue(synced == 1 && sp.getAdvancements().getOrStartProgress(starAdv).isDone(),
                "syncHerbAdvancements must backfill missing Compendium unlock advancements from KnownHerbsData");

        // 4) Obtaining a herb into inventory triggers inventory_changed advancement and unlocks BOTH Patchouli details & Tooltip KnownHerbsData
        sp.initInventoryMenu();
        sp.inventoryMenu.broadcastChanges();
        ItemStack frost = new ItemStack(AewcysAlchemyRegistries.FROSTJADE_ORCHID.get());
        var frostAdv = advManager.get(HerbIdentificationHandler.herbAdvancementId(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(frost.getItem())));
        helper.assertTrue(frostAdv != null && !sp.getAdvancements().getOrStartProgress(frostAdv).isDone()
                        && !HerbIdentificationHandler.isKnownBy(sp, frost),
                "Frostjade Orchid must start unknown before obtaining");
        sp.getInventory().add(frost.copy());
        sp.inventoryMenu.broadcastChanges();
        helper.assertTrue(sp.getAdvancements().getOrStartProgress(frostAdv).isDone()
                        && HerbIdentificationHandler.isKnownBy(sp, frost),
                "Obtaining Frostjade Orchid into inventory must award obtain advancement and unlock KnownHerbsData");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void centuryPacingTieredCompanionBonusesAndPillInfusion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Verify tiered baseline Century step chance gradient (T1-2 fastest -> T3-4 -> T5 -> T6-7 longest)
        helper.assertTrue(
                SpiritHerbBlock.stage1StepChanceForTier(1) > SpiritHerbBlock.stage1StepChanceForTier(3)
                        && SpiritHerbBlock.stage1StepChanceForTier(3) > SpiritHerbBlock.stage1StepChanceForTier(5)
                        && SpiritHerbBlock.stage1StepChanceForTier(5) > SpiritHerbBlock.stage1StepChanceForTier(7),
                "Century baseline growth step chance must decrease cleanly from Tier 1-2 to Tier 6-7");

        // 2) Moderate baseline (0.5x bare) + shared 3x3 Cold-Jade array speed tiers on Xuan Tide Lotus:
        //    bare(0.5) < Ice(1.4) < Packed Ice(1.8) < 1x Blue Ice(2.5) < 3x Blue Ice(2.8)
        BlockPos waterRel = new BlockPos(1, 1, 1);
        BlockPos lotusRel = waterRel.above();
        BlockPos lotusAbs = helper.absolutePos(lotusRel);
        helper.setBlock(waterRel, Blocks.WATER);
        SpiritHerbBlock lotusBlock = AewcysAlchemyRegistries.XUAN_TIDE_LOTUS_BLOCK.get();
        helper.setBlock(lotusRel, lotusBlock.defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        boolean coldBiome = level.getBiome(lotusAbs).value().getBaseTemperature() <= 0.15f;
        boolean darkPos = level.getMaxLocalRawBrightness(lotusAbs) <= 7;
        boolean nightOrEnd = level.dimension() == net.minecraft.world.level.Level.END || level.dimensionType().hasFixedTime() || level.isNight();
        float wonderDelta = (darkPos ? 0.6f : 0.0f) + ((coldBiome || nightOrEnd) ? 0.5f : 0.0f);

        helper.assertTrue(Math.abs(lotusBlock.computeCenturySpeedMultiplier(level, lotusAbs) - 0.5f) < 0.01f,
                "Lotus on bare water must never stall (expected 0.5x baseline)");

        helper.setBlock(new BlockPos(0, 1, 1), Blocks.ICE);
        helper.assertTrue(Math.abs(lotusBlock.computeCenturySpeedMultiplier(level, lotusAbs) - Math.min(5.0f, 1.4f + wonderDelta)) < 0.01f,
                "Ice companion must grant 1.4x (+wonder) speed");

        helper.setBlock(new BlockPos(0, 1, 1), Blocks.PACKED_ICE);
        helper.assertTrue(Math.abs(lotusBlock.computeCenturySpeedMultiplier(level, lotusAbs) - Math.min(5.0f, 1.8f + wonderDelta)) < 0.01f,
                "Packed Ice companion must grant 1.8x (+wonder) speed");

        helper.setBlock(new BlockPos(0, 1, 1), Blocks.BLUE_ICE);
        helper.assertTrue(Math.abs(lotusBlock.computeCenturySpeedMultiplier(level, lotusAbs) - Math.min(5.0f, 2.5f + wonderDelta)) < 0.01f,
                "Single Blue Ice companion must grant 2.5x (+wonder) speed");

        helper.setBlock(new BlockPos(2, 1, 1), Blocks.BLUE_ICE);
        helper.setBlock(new BlockPos(1, 1, 0), Blocks.BLUE_ICE);
        helper.assertTrue(Math.abs(lotusBlock.computeCenturySpeedMultiplier(level, lotusAbs) - Math.min(5.0f, 2.8f + wonderDelta)) < 0.01f,
                "3x Blue Ice surround must grant 2.8x (+wonder) speed");

        // 3) Empty-hand inspection does NOT damage/alter plant
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockHitResult lotusHit = new BlockHitResult(Vec3.atCenterOf(lotusAbs), Direction.UP, lotusAbs, false);
        helper.useBlock(lotusRel, player, lotusHit);
        helper.assertBlockProperty(lotusRel, SpiritHerbBlock.AGE, 1);

        // 4) Pill Spirit Infusion: works smoothly even without surrounding array blocks (tier guard still enforced)
        helper.setBlock(new BlockPos(0, 1, 1), Blocks.AIR);
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.AIR);
        helper.setBlock(new BlockPos(1, 1, 0), Blocks.AIR);

        // Tier 1 Vitality Pill must still be rejected on Tier 3 Xuan Tide Lotus (anti cross-tier exploit!)
        ItemStack t1Pills = new ItemStack(AewcysAlchemyRegistries.VITALITY_PILL.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, t1Pills);
        helper.useBlock(lotusRel, player, lotusHit);
        helper.assertTrue(t1Pills.getCount() == 3 && level.getBlockState(lotusAbs).getValue(SpiritHerbBlock.AGE) == 1,
                "Tier 1 pill must NOT infuse a Tier 3 herb (requires >= Tier 2)");

        ItemStack t3Pills = new ItemStack(AewcysAlchemyRegistries.BIXIE_PILL.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, t3Pills);
        helper.useBlock(lotusRel, player, lotusHit);
        helper.assertBlockProperty(lotusRel, SpiritHerbBlock.AGE, 2);
        helper.useBlock(lotusRel, player, lotusHit);
        helper.assertBlockProperty(lotusRel, SpiritHerbBlock.AGE, 3);
        helper.useBlock(lotusRel, player, lotusHit);
        helper.assertBlockProperty(lotusRel, SpiritHerbBlock.AGE, SpiritHerbBlock.MAX_AGE);
        helper.assertTrue(t3Pills.isEmpty(), "3 same-tier pills must advance mature herb 1->2->3->4 Century even on bare water");
        helper.succeed();
    }

    private static AlchemyFurnaceBlockEntity setupLihuoCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlock block = AewcysAlchemyRegistries.LIHUO_CRIMSON_FURNACE.get();
        BlockState masterState = block.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, Direction.NORTH)
                .setValue(AlchemyFurnaceBlock.SEALED, false)
                .setValue(AlchemyFurnaceBlock.LIT, false);
        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos p = block.getPartPos(MASTER_POS, Direction.NORTH, part);
            helper.setBlock(p, masterState.setValue(AlchemyFurnaceBlock.PART, part));
        }
        return (AlchemyFurnaceBlockEntity) helper.getBlockEntity(MASTER_POS);
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 80)
    public static void lihuoIgnitionAndColdHerbCharring(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupLihuoCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertTrue(furnace.getMaxIntegrity() == 120 && furnace.getIntegrity() == 120,
                "Lihuo Cauldron must initialize with 120 max integrity");
        helper.assertTrue(!furnace.isOverheatAlarmActive(),
                "Unlit Lihuo Cauldron must not have overheat alarm active");

        // 1) Plain Flint & Steel must be rejected without geothermal heat source beneath
        helper.setBlock(MASTER_POS.below(2), Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(!furnace.isOrdinaryLit(),
                "Plain Flint & Steel must NOT ignite Lihuo Cauldron without lava/magma underneath");

        // 2) Fire Charge directly ignites Lihuo flame; normal ignition MUST NOT trigger overheat alarm/scorching
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FIRE_CHARGE, 2));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isOrdinaryLit() && player.getMainHandItem().getCount() == 1,
                "Fire Charge must ignite Lihuo Cauldron and consume 1 charge");
        helper.assertTrue(!furnace.isOverheatAlarmActive(),
                "Normal idle ignition on Lihuo Cauldron must NEVER trigger overheat-alarm scorching");

        // 3) Loading cold recipe (Bixie Pill: Iceheart -9, Clearheart -8, Darkscale 0 -> net -17)
        //    must melt in 25 ticks and immediately char into turbid waste with -15 integrity wear!
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.MATURE);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setShiftKeyDown(false);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN,
                "Should enter MELTING_MAIN");

        // Fast-forward 25 ticks (Lihuo 2x melt speed)
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 25);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && furnace.isTurbidLiquid(),
                "Cold recipe (Bixie Pill) must melt in 25t and immediately char into turbid waste on Lihuo Cauldron");
        helper.assertTrue(furnace.getIntegrity() == 105,
                "Instant cold-herb charring must deal 15 integrity wear (expected 105, got " + furnace.getIntegrity() + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "lihuo_heat", timeoutTicks = 420)
    public static void lihuoPalmFanRhythmPressureQuenchAndBatchBonus(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupLihuoCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Magma block underneath allows plain Flint & Steel geothermal ignition
        helper.setBlock(MASTER_POS.below(2), Blocks.MAGMA_BLOCK);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isOrdinaryLit(), "Geothermal magma block must allow Flint & Steel ignition");

        // Ignite Soul Flame too (dual flame = 0 offset, +1 inherent Lihuo, +1 Vitality mains, -1 aux = +1 WARM safe!)
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(furnace.isSoulLit(), "Soul Flint & Steel must ignite soul flame on Lihuo Cauldron");

        // 2) Load 4 sets of Vitality Pill (Dewdrop 0 + Ironbone +8 = +8; +6 Lihuo inherent + Dual 0 + Snowball -8 = +6 WARM, or Packed Ice -12 = +2 BALANCED ★)
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 4);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        player.setShiftKeyDown(false);
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 25);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && !furnace.isTurbidLiquid(),
                "Non-cold Vitality Pill must melt cleanly in 25t on Lihuo Cauldron");

        shiftInsert(helper, player, AewcysAlchemyRegistries.FROSTJADE_ORCHID.get(), 4);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING,
                "Lihuo Cauldron must enter CONDENSING after sealing");

        // 3) Palm Fan rhythm cadence test:
        //    t=5: first stroke -> stage 1 (2%), mild pressure
        //    t=55 (+50t = 2.5s optimal): stroke 2 -> stage 2 (4%)
        //    t=105 (+50t = 2.5s optimal): stroke 3 -> stage 3 (6%)
        //    t=120 (+15t = 0.75s too fast!): stroke 4 -> stage stays 3, pressure spikes >= 70 -> overheat alarm!
        //    t=125: snowball cold quench on side body -> pressure drops & alarm clears!
        ItemStack fan = new ItemStack(AewcysAlchemyRegistries.PALM_FAN.get());
        helper.runAfterDelay(5, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, fan);
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getFanComboStage() == 1 && furnace.getFurnacePressure() > 0,
                    "First fan stroke must start at stage 1 (2%) with mild pressure (stage="
                            + furnace.getFanComboStage() + ", pressure=" + furnace.getFurnacePressure()
                            + ", alchemyStage=" + furnace.getStage()
                            + ", sealed=" + furnace.getBlockState().getValue(AlchemyFurnaceBlock.SEALED)
                            + ", lit=" + furnace.isAnyFlameLit()
                            + ", disabled=" + furnace.isDisabled()
                            + ", empty=" + furnace.hasNoIngredients() + ")");
        });
        helper.runAfterDelay(55, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, fan);
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getFanComboStage() == 2,
                    "Fanning after 2.5s (2 < x < 4s) must escalate combo stage to 2 (4%), got " + furnace.getFanComboStage());
        });
        helper.runAfterDelay(105, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, fan);
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getFanComboStage() == 3,
                    "Second optimal beat must escalate combo stage to 3 (6%), got " + furnace.getFanComboStage());
        });
        helper.runAfterDelay(120, () -> {
            int beforeP = furnace.getFurnacePressure();
            player.setItemInHand(InteractionHand.MAIN_HAND, fan);
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            // Trigger one more rapid stroke to guarantee crossing danger threshold >= 70
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getFanComboStage() == 3,
                    "Rapid fanning (<=2s) must NOT escalate combo stage beyond 3");
            helper.assertTrue(furnace.getFurnacePressure() >= AlchemyFurnaceBlockEntity.PRESSURE_DANGER_THRESHOLD
                            && furnace.getFurnacePressure() > beforeP + 30
                            && furnace.isOverheatAlarmActive(),
                    "Rapid fanning must spike pressure into Overheat Alarm (>=70, got " + furnace.getFurnacePressure() + ")");
        });
        helper.runAfterDelay(125, () -> {
            int beforeQuench = furnace.getFurnacePressure();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLUE_ICE, 2));
            simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
            helper.assertTrue(furnace.getFurnacePressure() < beforeQuench && furnace.getQuenchCoolTicks() > 0,
                    "Cold quench on furnace body must vent pressure and activate cooling buffer");
            helper.assertTrue(!furnace.isOverheatAlarmActive(),
                    "Cold quench must clear Overheat Alarm");
        });

        // 4) Wait for rapid condensing to finish and assert mass-production yield bonus (4 batch -> 4 + 1 = 5 pills!)
        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.FINISHED
                            && furnace.getTotalOutputCount() == 5,
                    "4-set Lihuo batch must yield 5 Vitality Pills (+1 mass-production bonus, got " + furnace.getTotalOutputCount() + ")");
        });
    }

    private static AlchemyFurnaceBlockEntity setupXuanbingCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlock block = AewcysAlchemyRegistries.XUANBING_JADE_FURNACE.get();
        BlockState masterState = block.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, Direction.NORTH)
                .setValue(AlchemyFurnaceBlock.SEALED, false)
                .setValue(AlchemyFurnaceBlock.LIT, false);
        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos p = block.getPartPos(MASTER_POS, Direction.NORTH, part);
            helper.setBlock(p, masterState.setValue(AlchemyFurnaceBlock.PART, part));
        }
        return (AlchemyFurnaceBlockEntity) helper.getBlockEntity(MASTER_POS);
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void xuanbingReverseColdSourceGatingAndMidBrewPause(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupXuanbingCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertTrue(furnace.getMaxIntegrity() == 160 && furnace.getIntegrity() == 160,
                "Xuanbing Cauldron must initialize with 160 max integrity");
        helper.assertTrue(furnace.getBehavior() instanceof XuanbingCauldronBehavior,
                "Xuanbing Cauldron must attach XuanbingCauldronBehavior strategy");
        XuanbingCauldronBehavior xb = (XuanbingCauldronBehavior) furnace.getBehavior();

        // Load Bixie Pill (true cold recipe: Iceheart -9 + Clearheart -8 + Darkscale 0 = -17)
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.MATURE);

        // 1) Ordinary flame alone must NOT allow melting (needs Soul Flame beneath)
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING,
                "Xuanbing Cauldron must require Soul Flame before melting");

        // 2) Ignite Soul Flame, still NO blue ice surround -> blocked by missing cold aura
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        toggleSeal(helper, player);
        if (!xb.isInColdBiome()) {
            helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING && xb.getColdTier() == 0,
                    "Xuanbing Cauldron in non-cold biome must require blue ice/snow surround before melting");
        }

        // 3) Place 2 Blue Ice blocks on top roof (score = 6 >= 4 -> coldTier >= 1)
        BlockPos ice1 = MASTER_POS.above(2);
        BlockPos ice2 = MASTER_POS.above(2).east();
        BlockPos ice3 = MASTER_POS.above(2).west();
        helper.setBlock(ice1, Blocks.BLUE_ICE);
        helper.setBlock(ice2, Blocks.BLUE_ICE);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN && xb.getColdTier() >= 1,
                "2 Blue Ice blocks must activate Cold Aura and allow melting");

        // 4) Verify slowest melt speed (90 ticks: still melting at 50t, finishes at 90t)
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 50);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN,
                "Xuanbing melt must take 90t (still melting after 50t)");
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 40);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING && !furnace.isTurbidLiquid(),
                "Xuanbing melt must finish cleanly at 90t");

        // 5) Add mandatory catalyst (Crimson Beard Herb +8 -> -17 - 6 + 8 = -15 COOL ★), seal -> CONDENSING, then remove ice mid-brew & verify pause!
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 1);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING,
                "Should enter CONDENSING");
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 10);
        int progressBeforeBreak = furnace.getBrewProgress();
        helper.assertTrue(progressBeforeBreak >= 10, "Condensing should progress while ice is present");

        if (!xb.isInColdBiome()) {
            helper.setBlock(ice1, Blocks.AIR);
            helper.setBlock(ice2, Blocks.AIR);
            xb.refreshImmediate(helper.getLevel(), helper.absolutePos(MASTER_POS), furnace);
            int pAtPause = furnace.getBrewProgress();
            furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 15);
            helper.assertTrue(furnace.getBrewProgress() <= pAtPause && xb.getColdTier() == 0,
                    "Removing Blue Ice mid-brew must pause condensing (no free bypass)");
        }

        // 6) Restore 3 Blue Ice blocks -> Extreme Frost (tier 2, score 9 >= 8) and finish Bixie Pill
        helper.setBlock(ice1, Blocks.BLUE_ICE);
        helper.setBlock(ice2, Blocks.BLUE_ICE);
        helper.setBlock(ice3, Blocks.BLUE_ICE);
        xb.refreshImmediate(helper.getLevel(), helper.absolutePos(MASTER_POS), furnace);
        helper.assertTrue(xb.getColdTier() == 2, "3 Blue Ice blocks must form Extreme Frost Array (tier 2)");

        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 600);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.FINISHED
                        && furnace.getTotalOutputCount() == 1,
                "Xuanbing Cauldron must condense Bixie Pill cleanly");
        ItemStack outPill = furnace.getOutputs().get(0);
        PillQualityData q = outPill.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(q != null && !q.flawed() && q.purity() >= 45 && q.purity() <= 95,
                "Xuanbing Bixie Pill must stay inside [45..95] non-flawed bounds");
        helper.assertTrue(q.hasColdSpecialization() && q.coldBoost() >= 1.10f && q.coldBoost() <= 1.80f,
                "Xuanbing Bixie Pill must receive [1.10..1.80] cold efficacy specialization (got " + q.coldBoost() + ")");
        helper.assertTrue(!q.grandTribulation(),
                "Xuanbing Cauldron capped at 95 purity must NEVER trigger >=97 Grand Tribulation");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 80)
    public static void xuanbingPurityCap95YangNoExploitAndLegacyCodecCompat(GameTestHelper helper) {
        // 1) Archive backward compatibility: old NBT with NO cold_boost or grand_tribulation must decode cleanly to 1.0f
        net.minecraft.nbt.CompoundTag legacyTag = new net.minecraft.nbt.CompoundTag();
        legacyTag.putInt("purity", 82);
        legacyTag.putBoolean("flawed", false);
        PillQualityData decoded = PillQualityData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, legacyTag)
                .getOrThrow();
        helper.assertTrue(decoded.purity() == 82 && !decoded.flawed() && !decoded.grandTribulation()
                        && decoded.coldBoost() == 1.0f && !decoded.hasColdSpecialization(),
                "Legacy PillQualityData without cold_boost must decode safely with coldBoost=1.0f");

        // 2) Hard 95 purity cap (Medium Tribulation, 800t) + max 1.80x coldBoost on Century Bixie Pill with Century aux + mounted Tier 3 plaque
        AlchemyFurnaceBlockEntity furnace = setupXuanbingCauldron(helper);
        placeCornerLightningRods(helper, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(MASTER_POS.above(2), Blocks.BLUE_ICE);
        helper.setBlock(MASTER_POS.above(2).east(), Blocks.BLUE_ICE);
        helper.setBlock(MASTER_POS.above(2).west(), Blocks.BLUE_ICE);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));

        // Mount a Tier 3 plaque (+3 purity, avoids -12 penalty)
        ItemStack plaque = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get());
        plaque.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(),
                new AlchemyPlaqueData(true, 3, "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                        java.util.List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                        false, true, 90, false, 3));
        player.setItemInHand(InteractionHand.MAIN_HAND, plaque);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));

        // Century Bixie (-17) + Soul(-6) + Century Crimson Beard (+8) = -15 COOL ★ (+12)!
        // Raw purity = 58 + 12 + 14 + 4 + 3 + 15 = 106 -> MUST hard-cap at 95 with coldBoost = 1.80 (and NO Grand Tribulation)!
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        toggleSeal(helper, player);
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 90);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 860);

        helper.assertTrue(furnace.getTotalOutputCount() == 1, "Century Bixie Pill must finish");
        PillQualityData cappedQ = furnace.getOutputs().get(0).get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(cappedQ != null && cappedQ.purity() == 95 && !cappedQ.grandTribulation()
                        && Math.abs(cappedQ.coldBoost() - 1.80f) < 0.001f,
                "Xuanbing peak cold pill must cap at purity=95 (no grand tribulation) with coldBoost=1.80 (got " + cappedQ + ")");

        // 3) Pure yang recipe (Vitality Pill: Dewdrop 0 + Ironbone +8) + Soul(-6) + Honeycomb(0) -> +2 BALANCED ★, NO cold specialization (coldBoost == 1.0f)!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace2 = setupXuanbingCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 90);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 600);

        helper.assertTrue(furnace2.getTotalOutputCount() == 1, "Vitality Pill on Xuanbing must finish");
        PillQualityData yangQ = furnace2.getOutputs().get(0).get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(yangQ != null && !yangQ.flawed() && yangQ.purity() >= 50 && yangQ.purity() <= 95
                        && !yangQ.hasColdSpecialization() && yangQ.coldBoost() == 1.0f,
                "Pure yang Vitality Pill on Xuanbing must NOT trigger cold specialization (got " + yangQ + ")");
        helper.succeed();
    }

    private static AlchemyFurnaceBlockEntity setupJiuxiaoCauldron(GameTestHelper helper) {
        AlchemyFurnaceBlock block = AewcysAlchemyRegistries.JIUXIAO_THUNDER_FURNACE.get();
        BlockState masterState = block.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, Direction.NORTH)
                .setValue(AlchemyFurnaceBlock.SEALED, false)
                .setValue(AlchemyFurnaceBlock.LIT, false);
        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            BlockPos p = block.getPartPos(MASTER_POS, Direction.NORTH, part);
            helper.setBlock(p, masterState.setValue(AlchemyFurnaceBlock.PART, part));
        }
        return (AlchemyFurnaceBlockEntity) helper.getBlockEntity(MASTER_POS);
    }

    private static void placeAmethystSpire(GameTestHelper helper, BlockPos basePos) {
        helper.setBlock(basePos, Blocks.AMETHYST_BLOCK);
        helper.setBlock(basePos.above(), Blocks.LIGHTNING_ROD);
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void jiuxiaoSevenGradesSpireCancellationLowTierZeroBonusAndMaxBatch3(GameTestHelper helper) {
        // 1) Verify discrete QualityTier progression & 3-Vein Dao scaling
        helper.assertTrue(new PillQualityData(40, false).qualityTier() == PillQualityData.QualityTier.COARSE, "40 -> Coarse");
        helper.assertTrue(new PillQualityData(55, false).qualityTier() == PillQualityData.QualityTier.STANDARD, "55 -> Standard");
        helper.assertTrue(new PillQualityData(75, false).qualityTier() == PillQualityData.QualityTier.FINE, "75 -> Fine");
        helper.assertTrue(new PillQualityData(88, false).qualityTier() == PillQualityData.QualityTier.REFINED, "88 -> Refined");
        helper.assertTrue(new PillQualityData(92, false).qualityTier() == PillQualityData.QualityTier.TRIB_ONE, "92 -> 1-Vein");
        helper.assertTrue(new PillQualityData(96, false).qualityTier() == PillQualityData.QualityTier.TRIB_TWO, "96 -> 2-Vein");
        PillQualityData daoApex = new PillQualityData(120, false, true, 1.0f);
        helper.assertTrue(daoApex.qualityTier() == PillQualityData.QualityTier.DAO_APEX
                        && Math.abs(daoApex.efficacyMultiplier() - 4.20f) < 0.01f
                        && daoApex.amplifierBoost() == 2,
                "120 3-Vein Dao Apex pill must have 4.20x efficacy and +2 amplifier");

        // 2) Verify Option A: Amethyst+LightningRod Spire vs Plain Lightning Rod 1-for-1 cancellation
        AlchemyFurnaceBlockEntity furnace = setupJiuxiaoCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(furnace.getBehavior() instanceof JiuxiaoCauldronBehavior, "Must attach JiuxiaoCauldronBehavior");
        JiuxiaoCauldronBehavior jb = (JiuxiaoCauldronBehavior) furnace.getBehavior();

        placeAmethystSpire(helper, new BlockPos(0, 4, 0));
        placeAmethystSpire(helper, new BlockPos(2, 4, 0));
        placeAmethystSpire(helper, new BlockPos(0, 4, 2));
        jb.refreshImmediate(helper.getLevel(), helper.absolutePos(MASTER_POS), furnace);
        helper.assertTrue(jb.getSpireCount() == 3 && jb.getEffectiveSpires() == 3 && jb.getProjectedThunderBonus() == 18,
                "3 Amethyst+Rod spires must yield 3 effective spires (+18 purity)");

        // Add 1 plain Lightning Rod (NOT atop Amethyst) -> cancels 1 spire (3 - 1 = 2 effective)
        helper.setBlock(new BlockPos(2, 4, 2), Blocks.LIGHTNING_ROD);
        jb.refreshImmediate(helper.getLevel(), helper.absolutePos(MASTER_POS), furnace);
        helper.assertTrue(jb.getNormalRodCount() == 1 && jb.getEffectiveSpires() == 2 && jb.getProjectedThunderBonus() == 12,
                "Option A: 1 plain Lightning Rod must cancel 1 Thunder Spire (expected 2 effective, got " + jb.getEffectiveSpires() + ")");
        helper.setBlock(new BlockPos(2, 4, 2), Blocks.AIR);
        jb.refreshImmediate(helper.getLevel(), helper.absolutePos(MASTER_POS), furnace);

        // 3) Low-tier non-tribulation pill (Tier 1 Vitality, raw purity < 85) gets ZERO spire bonus AND max batch caps at 3!
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 8);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 8);
        toggleSeal(helper, player);
        helper.assertTrue(furnace.getTargetBatch() == 3,
                "Jiuxiao Cauldron must cap single-pot batch at 3 pills (got " + furnace.getTargetBatch() + ")");
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 55);
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 3);
        toggleSeal(helper, player);
        furnace.accelerateForTesting(helper.getLevel(), helper.absolutePos(MASTER_POS), 700);
        helper.assertTrue(furnace.getTotalOutputCount() == 3,
                "Low-tier Vitality batch on Jiuxiao must condense exactly 3 pills (got " + furnace.getTotalOutputCount() + ")");
        PillQualityData lowQ = furnace.getOutputs().get(0).get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(lowQ != null && lowQ.purity() < 85 && !lowQ.grandTribulation(),
                "Low-tier non-tribulation pill (<85) must receive ZERO spire thunder bonus (got " + lowQ + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "weatherJiuxiao", timeoutTicks = 120)
    public static void jiuxiaoGrandTribulation18StrikesRepairSurvivalAndShatter(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupJiuxiaoCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);

        // Place 4 Amethyst+LightningRod spires (+24 thunder quench -> Century Bixie reaches >=100 Dao Grade!)
        placeAmethystSpire(helper, new BlockPos(0, 4, 0));
        placeAmethystSpire(helper, new BlockPos(2, 4, 0));
        placeAmethystSpire(helper, new BlockPos(0, 4, 2));
        placeAmethystSpire(helper, new BlockPos(2, 4, 2));
        ((JiuxiaoCauldronBehavior) furnace.getBehavior()).refreshImmediate(level, masterAbs, furnace);
        lightBothFlames(helper, player);

        // Load Century Tier 3 Bixie Pill + mounted Tier 3 plaque + Century Crimson Beard aux -> >=100 Dao Grade!
        ItemStack plaque = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get());
        plaque.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(),
                new AlchemyPlaqueData(true, 3, "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                        java.util.List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                        true, true, 105, true, 3));
        player.setItemInHand(InteractionHand.MAIN_HAND, plaque);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));

        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        toggleSeal(helper, player);
        furnace.accelerateForTesting(level, masterAbs, 55);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);

        // Step through the full 70s (1400t) 18-strike Grand Tribulation while actively repairing with Gold Ingots after strikes!
        int repairsUsed = 0;
        int minIntegritySeen = 100;
        boolean sawGrandVortex = false;
        for (int t = 0; t < 1420; t++) {
            if (furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.FINISHED || furnace.isRemoved()) {
                break;
            }
            AlchemyFurnaceBlockEntity.serverTick(level, masterAbs, helper.getBlockState(MASTER_POS), furnace);
            if (!furnace.isRemoved() && furnace.getSkyVortexTier() == 3
                    && furnace.getSkyVortexDiameter() == 20.0f && furnace.getSkyVortexHeightOffset() == 30.0f) {
                sawGrandVortex = true;
            }
            if (!furnace.isRemoved() && furnace.getIntegrity() < minIntegritySeen) {
                minIntegritySeen = furnace.getIntegrity();
            }
            // Repair mid-tribulation with Gold Ingot whenever integrity drops below 90
            while (!furnace.isRemoved() && furnace.getIntegrity() > 0 && furnace.getIntegrity() < 90) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 4));
                simulatePlayerUse(helper, player, MASTER_POS.west().above(), sideBodyHit(helper));
                repairsUsed++;
            }
        }

        helper.assertTrue(sawGrandVortex, "Grand Tribulation must project 20-block sky vortex at +30 height");
        helper.assertTrue(!furnace.isRemoved() && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.FINISHED
                        && furnace.getTotalOutputCount() == 1,
                "Actively repairing through all 18 Grand Tribulation strikes must survive and produce 1 Heaven pill");
        helper.assertTrue(minIntegritySeen <= 40 && repairsUsed >= 18,
                "18 high-wear strikes must repeatedly drop cauldron to critical HP and require active repairs (minHP="
                        + minIntegritySeen + ", repairs=" + repairsUsed + ")");
        PillQualityData daoQ = furnace.getOutputs().get(0).get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(daoQ != null && daoQ.qualityTier().isDaoTier()
                        && daoQ.purity() >= 100 && daoQ.grandTribulation(),
                "Jiuxiao Grand Tribulation must condense a >=100 3-Vein Dao pill (got " + daoQ + ")");

        // Part 2: Verify failing to repair during Grand Tribulation SHATTERS the cauldron!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace2 = setupJiuxiaoCauldron(helper);
        ((JiuxiaoCauldronBehavior) furnace2.getBehavior()).refreshImmediate(level, masterAbs, furnace2);
        lightBothFlames(helper, player);
        ItemStack plaque2 = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER3.get());
        plaque2.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(),
                new AlchemyPlaqueData(true, 3, "aewcys_alchemy:bixie_pill", "aewcys_alchemy:bixie_pill",
                        java.util.List.of("aewcys_alchemy:iceheart_snow_lotus", "aewcys_alchemy:clearheart_bamboo_shoot", "aewcys_alchemy:darkscale_fern"),
                        true, true, 105, true, 3));
        player.setItemInHand(InteractionHand.MAIN_HAND, plaque2);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        insertBixieMains(helper, player, 1, HerbMaturityData.Tier.CENTURY);
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(level, masterAbs, 55);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        // Advance 450 ticks WITHOUT repairing -> 2nd Grand strike (at tick 360) must shatter the cauldron!
        furnace2.accelerateForTesting(level, masterAbs, 450);
        helper.assertBlockPresent(Blocks.AIR, MASTER_POS);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void sevenTierPlaquesNewPillsAndStackableQualityQuantization(GameTestHelper helper) {
        // 1) Verify 7-tier PillTier order (1 凡 -> 6 天 -> 7 仙 supreme) & scaled mounted plaque bonuses
        helper.assertTrue(PillQualityData.PillTier.fromLevel(6) == PillQualityData.PillTier.HEAVEN
                        && PillQualityData.PillTier.fromLevel(7) == PillQualityData.PillTier.IMMORTAL,
                "Tier 6 must be Heaven and Tier 7 must be Immortal (highest)");
        helper.assertTrue(PillQualityData.PillTier.MORTAL.plaquePurityBonus() == 3
                        && PillQualityData.PillTier.SPIRIT.plaquePurityBonus() == 8
                        && PillQualityData.PillTier.HEAVEN.plaquePurityBonus() == 10
                        && PillQualityData.PillTier.IMMORTAL.plaquePurityBonus() == 12,
                "Plaque purity bonuses must scale +3..+12 across tiers");

        // 2) Brew Tier 6 Heaven Pill (Taixu Star Pill: Taixu -10 + Jiuyou -20 + Solar +20 + Starfall -9 = -19; Dual 0 + Century Zixiao +9 = -10 COOL ★, purity >= 70 FINE!)
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        lightBothFlames(helper, player);

        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.SOLAR_TRUEFIRE_ZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, furnace, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ZIXIAO_ORCHID.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        furnace.accelerateForTesting(level, masterAbs, 360);
        toggleSeal(helper, player);

        helper.assertTrue(furnace.getTotalOutputCount() == 1
                        && furnace.getOutputs().get(0).is(AewcysAlchemyRegistries.TAIXU_STAR_PILL.get()),
                "Tier 6 Taixu Star Pill must condense cleanly");

        ItemStack blankT5 = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER5.get());
        ItemStack blankT6 = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER6.get());
        ItemStack blankT7 = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER7.get());
        helper.assertFalse(furnace.tryInscribePlaque(blankT5, player), "Tier 5 plaque must NOT inscribe Tier 6 Heaven pill");
        helper.assertTrue(furnace.tryInscribePlaque(blankT6, player), "Tier 6 Heaven plaque must inscribe Tier 6 Heaven pill");
        helper.assertTrue(furnace.tryInscribePlaque(blankT7, player), "Tier 7 Immortal plaque must downward-inscribe Tier 6 pill");

        // Consume Taixu Star Pill -> timed movement speed applies cleanly, vanilla Speed/Night Vision remain disabled
        double beforeStarSpeed = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        ItemStack starPill = furnace.getOutputs().get(0).copy();
        starPill.finishUsingItem(level, player);
        helper.assertTrue(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > beforeStarSpeed + 0.09
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED)
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION),
                "Consuming Tier 6 Taixu Star Pill must grant speed boost while suppressing vanilla potion effects");

        // 3) Brew Tier 7 Immortal Pill (Taiyi Immortal Pill: 5 Century Tier-7 herbs net 0 + Dual 0 + Century Primordial Lotus 0 = BALANCED ★, >= 70 FINE!)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace2 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.UNDYING_PHOENIX_PLUME.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.XUANMING_PRIMORDIAL_ICE_SOUL.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ZIWEI_HEAVEN_FRUIT.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIYI_IMMORTAL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, furnace2, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CHAOS_VAJRA_MARROW.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(level, masterAbs, 450);
        toggleSeal(helper, player);

        helper.assertTrue(furnace2.getTotalOutputCount() == 1
                        && furnace2.getOutputs().get(0).is(AewcysAlchemyRegistries.TAIYI_IMMORTAL_PILL.get()),
                "Tier 7 Taiyi Immortal Pill must condense cleanly");
        ItemStack blankT6b = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER6.get());
        ItemStack blankT7b = new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER7.get());
        helper.assertFalse(furnace2.tryInscribePlaque(blankT6b, player), "Tier 6 Heaven plaque must NOT inscribe Tier 7 Immortal pill");
        helper.assertTrue(furnace2.tryInscribePlaque(blankT7b, player), "Tier 7 Immortal plaque must inscribe Tier 7 Immortal pill");
        helper.assertTrue(furnace2.tryMountPlaque(blankT7b, player) && furnace2.mountedPlaquePurityBonus() == 12,
                "Mounted Tier 7 Immortal plaque must grant +12 purity bonus");

        ItemStack immortalPill = furnace2.getOutputs().get(0).copy();
        player.setHealth(2.0f);
        immortalPill.finishUsingItem(level, player);
        helper.assertTrue(player.getHealth() >= player.getMaxHealth() - 0.1f
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST)
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE),
                "Consuming Tier 7 Taiyi Immortal Pill must heal without adding vanilla Strength/Resistance potions");

        // 4) Verify Stackable Quality Quantization: raw purity 76 vs 79 (both FINE 70..82) quantize identically and stack cleanly!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace3 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        // Pot A: Mature Vitality (Dewdrop 0 + Ironbone +8) + Soul (-6) + Honeycomb (0, +2) -> 58+12+4+2 = 76 (FINE)
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, furnace3, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);
        furnace3.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        ItemStack pillA = furnace3.getOutputs().get(0).copy();

        // Pot B: Mature Vitality + Nectar Moss (+2) + Dewdrop (+2) + dual aux (+1) -> 79 (also FINE)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace4 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, furnace4, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        toggleSeal(helper, player);
        furnace4.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        ItemStack pillB = furnace4.getOutputs().get(0).copy();

        PillQualityData qA = pillA.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        PillQualityData qB = pillB.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(qA != null && qB != null
                        && qA.qualityTier() == PillQualityData.QualityTier.FINE
                        && qA.equals(qB)
                        && ItemStack.isSameItemSameComponents(pillA, pillB),
                "Different raw purities in the same FINE tier must quantize identically and stack cleanly (qA=" + qA + ", qB=" + qB + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void traitDeductionEngineCenturyTierUpAndToxicRejection(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Anti-single-herb rule: 1 Century Dewdrop ALONE must unlock Century record AND turn into turbid waste (cannot brew solo!)
        AlchemyFurnaceBlockEntity furnace1 = setupCauldron(helper);
        lightBothFlames(helper, player);
        ItemStack centuryDewdrop = HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1);
        helper.assertFalse(HerbIdentificationHandler.isCenturyKnownBy(player, centuryDewdrop),
                "Century herb record must stay locked before tasting or brewing a Century herb");
        player.setItemInHand(InteractionHand.MAIN_HAND, centuryDewdrop.copy());
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(player, centuryDewdrop)
                        && HerbIdentificationHandler.isCenturyKnownBy(player, centuryDewdrop),
                "Inserting a Century herb into a lit cauldron must unlock BOTH base and Century herb records");
        meltMainsToAux(helper, furnace1, player);
        helper.assertTrue(furnace1.isTurbidLiquid(),
                "Single Century Dewdrop alone must NEVER form a valid pill base (min 2 distinct mains required)");

        // 2) Free trait deduction with >=2 distinct herbs + mandatory Phase-2 catalyst:
        //    Century Dewdrop (vit 15, spi 7.5) + Stonemarrow (breakthrough 30, fortify 15) -> deduces Vitality Pill (vit>=15, fortify>=5)!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace2 = setupCauldron(helper);
        lightBothFlames(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, centuryDewdrop.copy());
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.STONEMARROW_MUSHROOM.get(), 1);
        meltMainsToAux(helper, furnace2, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NECTAR_MOSS.get(), HerbMaturityData.Tier.CENTURY, 1));
        helper.assertTrue(!furnace2.isTurbidLiquid() && furnace2.getProjectedTier() == 1 && !furnace2.isExpectedFlawed(),
                "Century Dewdrop + Stonemarrow + Nectar Moss must freely deduce Tier 1 Vitality Pill");
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        helper.assertTrue(furnace2.getTotalOutputCount() == 1
                        && furnace2.getOutputs().get(0).is(AewcysAlchemyRegistries.VITALITY_PILL.get()),
                "Trait-deduced Vitality Pill must condense cleanly");

        // 3) Overload interception (> 4.0x total required potency): 2 high-tier herbs (Nine-Leaf + Zhenyue) must NOT brute-force Tier 1 Vitality Pill!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace3 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.ZHENYUE_DARKROOT.get(), 1);
        meltMainsToAux(helper, furnace3, player);
        helper.assertTrue(furnace3.isTurbidLiquid(),
                "2 Tier-5 herbs (4320 total potency > 4x Tier-1 requirement) must be blocked by potency overload interception");

        // 4) Mundane/toxic vanilla items rejected at chamber door; low-tier T1 herb dilution in Tier 6 pot rejected into turbid liquid
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace4 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, Items.ROTTEN_FLESH, 1);
        helper.assertTrue(furnace4.hasNoIngredients(), "Vanilla Rotten Flesh must be blocked from entering chamber");
        shiftInsert(helper, player, AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TIANYUAN_DAOHARMONY_FLOWER.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DRAGONBLOOD_AGELESS_GINSENG.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1); // T1 filler in T6 pot!
        meltMainsToAux(helper, furnace4, player);
        helper.assertTrue(furnace4.isTurbidLiquid(),
                "Tier-1 cheap herb mixed as filler into Tier-6 pot must be rejected into turbid liquid");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 60)
    public static void perPillPreferredThermalZoneAndFuzzyDisplayHelpers(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Qingling Pill (Tier 2) prefers COOL (-15..-6):
        // Mains: Clearheart(-8) + Frostjade(-15) + NectarMoss(0) = -23
        // Dual flame(0) + Honeycomb(0, +2) -> -23 OVERCOOLED (1 step from COOL -> -15 thermal penalty, capped at REFINED!)
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.FROSTJADE_ORCHID.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        meltMainsToAux(helper, furnace, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        helper.assertTrue(furnace.getProjectedPreferredThermal() == AlchemyThermalEvaluator.ThermalState.COOL
                        && furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED,
                "Qingling Pill must prefer COOL and sit in OVERCOOLED (-23) under Dual flame");
        int oneStepPurity = furnace.getExpectedPurity();

        // Add Thundervein Vine (+16, +3 aux +1 multi-aux, Metal potency 360 overrides Wood +3 resonance -> +1 net aux/resonance) -> -23 + 16 = -7 COOL ★!
        // Jump = +27 thermal (-15 -> +12) + 1 = +28 purity!
        shiftInsert(helper, player, AewcysAlchemyRegistries.THUNDERVEIN_VINE.get(), 1);
        helper.assertTrue(furnace.getThermalState() == AlchemyThermalEvaluator.ThermalState.COOL,
                "Thundervein Vine (+16) must shift Qingling Pill into its ideal COOL zone (-7)");
        helper.assertTrue(furnace.getExpectedPurity() == oneStepPurity + 28,
                "Moving from 1-step-off (-15) to ideal COOL (+12) with Thundervein Vine must jump by +28 purity (expected "
                        + (oneStepPurity + 28) + ", got " + furnace.getExpectedPurity() + ")");

        // Verify fuzzy display tier helpers cover the full [-25..+25] & 7-tier potency scales cleanly
        helper.assertTrue("tooltip.aewcys_alchemy.thermal_band.strong_cold".equals(HerbProperties.fuzzyThermalKey(-16))
                        && "tooltip.aewcys_alchemy.thermal_band.mild_cold".equals(HerbProperties.fuzzyThermalKey(-6))
                        && "tooltip.aewcys_alchemy.thermal_band.neutral".equals(HerbProperties.fuzzyThermalKey(-5))
                        && "tooltip.aewcys_alchemy.thermal_band.neutral".equals(HerbProperties.fuzzyThermalKey(5))
                        && "tooltip.aewcys_alchemy.thermal_band.mild_warm".equals(HerbProperties.fuzzyThermalKey(6))
                        && "tooltip.aewcys_alchemy.thermal_band.strong_warm".equals(HerbProperties.fuzzyThermalKey(16)),
                "Fuzzy thermal band boundaries must align with -25..+25 and [-5..+5] neutral");
        helper.assertTrue("tooltip.aewcys_alchemy.potency.faint".equals(HerbProperties.fuzzyPotencyKey(6.0f))
                        && "tooltip.aewcys_alchemy.potency.mild".equals(HerbProperties.fuzzyPotencyKey(15.0f))
                        && "tooltip.aewcys_alchemy.potency.vast".equals(HerbProperties.fuzzyPotencyKey(2160.0f))
                        && "tooltip.aewcys_alchemy.potency.immortal".equals(HerbProperties.fuzzyPotencyKey(23040.0f)),
                "Fuzzy potency bands must cleanly span damaged T1 through T7 immortal herbs");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 100)
    public static void batch2HerbsPillsDeductionExtremeThermalAndDetox(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) All 42 registered Spirit Herbs must carry valid HerbProperties + primary & secondary traits
        var allHerbs = AewcysAlchemyRegistries.allSpiritHerbs();
        helper.assertTrue(allHerbs.size() == 42, "Expected 42 registered Spirit Herbs (full 7-tier encyclopedia), got " + allHerbs.size());
        for (var holder : allHerbs) {
            HerbProperties p = AewcysAlchemyDataMaps.getHerbProperties(holder.get());
            helper.assertTrue(p != null && p.primaryTrait().isPresent() && p.secondaryTrait().isPresent(),
                    "Every Spirit Herb must have DataMap HerbProperties with primary & secondary traits: " + holder.getId());
        }

        // 2) Brew Tier 2 Foundation Pill (筑基丹): Stonemarrow(0) + Yellowbud(0) + Sunburst(+8), Dual Flame + Snowball(-8) = 0 BALANCED ★
        AlchemyFurnaceBlockEntity furnace1 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.STONEMARROW_MUSHROOM.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.YELLOWBUD_GINSENG.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.SUNBURST_FLOWER.get(), 1);
        meltMainsToAux(helper, furnace1, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 1);
        helper.assertTrue(!furnace1.isTurbidLiquid() && furnace1.getProjectedTier() == 2 && !furnace1.isExpectedFlawed(),
                "Stonemarrow + Yellowbud + Sunburst + Qingling must form Tier 2 Foundation Pill");
        toggleSeal(helper, player);
        furnace1.accelerateForTesting(level, masterAbs, 220);
        toggleSeal(helper, player);
        helper.assertTrue(furnace1.getTotalOutputCount() == 1
                        && furnace1.getOutputs().get(0).is(AewcysAlchemyRegistries.FOUNDATION_PILL.get()),
                "Foundation Pill must condense cleanly");

        // 3) Extreme-thermal Pill (离火燃灵丹, prefers OVERHEATED): Tinder Blossom(+15) + Crimson Beard(+8) on Ordinary(+6) + Nectar Moss(0) -> +25 OVERHEATED ★ (0 wear!)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace2 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.TINDER_BLOSSOM.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CRIMSON_BEARD_HERB.get(), 1);
        meltMainsToAux(helper, furnace2, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        helper.assertTrue(!furnace2.isTurbidLiquid()
                        && furnace2.getProjectedPreferredThermal() == AlchemyThermalEvaluator.ThermalState.OVERHEATED
                        && furnace2.getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERHEATED,
                "Tinder Blossom + Crimson Beard + Ordinary must hit Lihuo Surge Pill's ideal OVERHEATED band");
        toggleSeal(helper, player);
        furnace2.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        helper.assertTrue(furnace2.getTotalOutputCount() == 1
                        && furnace2.getOutputs().get(0).is(AewcysAlchemyRegistries.LIHUO_SURGE_PILL.get())
                        && furnace2.getIntegrity() == furnace2.getMaxIntegrity(),
                "Brewing an OVERHEATED-preferred pill in OVERHEATED must deal 0 thermal wear and yield Lihuo Surge Pill");

        // 4) Tier 3 Dragonblood Restore Pill (3 distinct mains: Dragonbeard + Tinder + Darkscale, Ordinary + Nectar Moss -> OVERHEATED ★)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity furnace3 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TINDER_BLOSSOM.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DARKSCALE_FERN.get(), 1);
        meltMainsToAux(helper, furnace3, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        toggleSeal(helper, player);
        furnace3.accelerateForTesting(level, masterAbs, 240);
        toggleSeal(helper, player);
        helper.assertTrue(furnace3.getTotalOutputCount() == 1
                        && furnace3.getOutputs().get(0).is(AewcysAlchemyRegistries.DRAGONBLOOD_RESTORE_PILL.get()),
                "Dragonbeard + Tinder + Darkscale + Honeycomb must condense Tier 3 Dragonblood Restore Pill");

        // 5) Nectar Detox Pill must cleanse harmful Poison while preserving beneficial Regeneration
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200, 0));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 200, 0));
        ItemStack detox = new ItemStack(AewcysAlchemyRegistries.NECTAR_DETOX_PILL.get());
        detox.finishUsingItem(level, player);
        helper.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                        && player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION),
                "Nectar Detox Pill must remove harmful Poison without stripping beneficial Regeneration");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void batch3And4HighTierHerbsPillsDeductionAndAquaticLotuses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        placeCornerLightningRods(helper, 4);

        // 1) Tier 4 Azure Lotus Nascent Pill (3 mains: Azure Lotus 0 + Xuanyin -16 + Purple Sun +9 = -7 COOL ★, Dual + Century Primordial Lotus -> FINE >= 70)
        AlchemyFurnaceBlockEntity f1 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.XUANYIN_ICEMARROW_GRASS.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.PURPLE_SUN_GINSENG.get(), 1);
        meltMainsToAux(helper, f1, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f1.accelerateForTesting(level, masterAbs, 600);
        toggleSeal(helper, player);
        helper.assertTrue(f1.getTotalOutputCount() == 1
                        && f1.getOutputs().get(0).is(AewcysAlchemyRegistries.AZURE_LOTUS_NASCENT_PILL.get()),
                "Tier 4 Azure Lotus Nascent Pill must condense cleanly");

        // 2) Tier 4 Nascent Soul Pill (4 mains: Azure Lotus 0 + Nether Moss -16 + Bloodjade +9 + Bodhi 0 = -7; Dual + Century Zixiao +9 = +2 BALANCED ★, FINE >= 70)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f2 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NETHER_MOSS.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.BLOODJADE_CORAL_ZHI.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.VAJRA_BODHI_LEAF.get(), 1);
        meltMainsToAux(helper, f2, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.ZIXIAO_ORCHID.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f2.accelerateForTesting(level, masterAbs, 600);
        toggleSeal(helper, player);
        helper.assertTrue(f2.getTotalOutputCount() == 1
                        && f2.getOutputs().get(0).is(AewcysAlchemyRegistries.NASCENT_SOUL_PILL.get()),
                "Tier 4 Nascent Soul Pill must condense cleanly");

        // 3) Tier 5 Deity Transformation Pill (4 mains: Zixiao +9 + Nine-Leaf 0 + Starfall -9 + Azure Lotus 0 = 0 BALANCED ★, Dual + Century Primordial Lotus -> FINE >= 70)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f4 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.ZIXIAO_ORCHID.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.STARFALL_FLOWER.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT.get(), 1);
        meltMainsToAux(helper, f4, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f4.accelerateForTesting(level, masterAbs, 700);
        toggleSeal(helper, player);
        helper.assertTrue(f4.getTotalOutputCount() == 1
                        && f4.getOutputs().get(0).is(AewcysAlchemyRegistries.DEITY_TRANSFORM_PILL.get()),
                "Tier 5 Deity Transformation Pill must condense cleanly");

        // 4) Tier 6 Taixu Spirit-Root Washing Pill (4 Century mains + Dual + Century Primordial Lotus -> FINE >= 70)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f5 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.GREAT_DAO_BODHI_HEART.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, f5, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f5.accelerateForTesting(level, masterAbs, 850);
        toggleSeal(helper, player);
        helper.assertTrue(f5.getTotalOutputCount() == 1
                        && f5.getOutputs().get(0).is(AewcysAlchemyRegistries.TAIXU_SPIRIT_WASH_PILL.get()),
                "Tier 6 Taixu Spirit-Root Washing Pill must condense cleanly");

        // 5) Tier 7 Hongmeng Physique-Reforging Elixir (5 Century mains + Century Primordial Lotus -> FINE >= 70)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f6 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIYI_IMMORTAL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.XUANMING_PRIMORDIAL_ICE_SOUL.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, f6, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.CHAOS_VAJRA_MARROW.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f6.accelerateForTesting(level, masterAbs, 950);
        toggleSeal(helper, player);
        helper.assertTrue(f6.getTotalOutputCount() == 1
                        && f6.getOutputs().get(0).is(AewcysAlchemyRegistries.HONGMENG_PHYSIQUE_PILL.get()),
                "Tier 7 Hongmeng Physique-Reforging Elixir must condense cleanly with 5 full mains + catalyst");

        // 6) Verify aquatic lotus spec flags on Taiyin, Jiuyou, and Primordial Creation Lotuses
        helper.assertTrue(AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS_BLOCK.get().getSpec().aquatic()
                        && AewcysAlchemyRegistries.JIUYOU_PROFOUND_ICE_LOTUS_BLOCK.get().getSpec().aquatic()
                        && AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS_BLOCK.get().getSpec().aquatic(),
                "Taiyin, Jiuyou, and Primordial Creation Lotuses must all be registered as aquatic floating lotuses");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void fiveLockedAlchemyRulesEnforcement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // Rule A: Missing mandatory Phase-2 catalyst turns valid melted Vitality Pill into CHARRED_PILL
        AlchemyFurnaceBlockEntity f1 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, f1, player);
        helper.assertTrue(!f1.isTurbidLiquid() && !f1.hasValidAuxCatalyst() && f1.isExpectedFlawed(),
                "Valid melted liquid with 0 Phase-2 catalysts must flag missing catalyst as flawed");
        toggleSeal(helper, player);
        f1.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        helper.assertTrue(f1.getTotalOutputCount() == 1 && f1.getOutputs().get(0).is(AewcysAlchemyRegistries.CHARRED_PILL.get()),
                "Condensing without a Phase-2 catalyst must produce CHARRED_PILL");

        // Rule B: Fatal thermal failure (>= 2 steps off) on Bagua turns valid Vitality Pill (BALANCED) in OVERCOOLED into CHARRED_PILL
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f2 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, f2, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get(), 1); // +8 - 6 - 18 = -16 OVERCOOLED (2 steps away from BALANCED!)
        helper.assertTrue(f2.getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED && f2.isExpectedFlawed(),
                "Thermal offset >= 2 steps on Bagua must be fatal (expectedFlawed)");
        toggleSeal(helper, player);
        f2.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        helper.assertTrue(f2.getTotalOutputCount() == 1 && f2.getOutputs().get(0).is(AewcysAlchemyRegistries.CHARRED_PILL.get()),
                "Fatal >=2 step thermal failure on Bagua must yield CHARRED_PILL");

        // Rule C: Xuanbing Cold-Jade Cauldron overcooled (>= 2 steps below BALANCED) shifts to nearest cold pill with 0.80x discount & 0 wear!
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f3 = setupXuanbingCauldron(helper);
        helper.setBlock(MASTER_POS.above(2), Blocks.BLUE_ICE);
        helper.setBlock(MASTER_POS.above(2).east(), Blocks.BLUE_ICE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        toggleSeal(helper, player);
        f3.accelerateForTesting(level, masterAbs, 90);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get(), 1); // -16 OVERCOOLED (2 steps below Vitality's BALANCED!)
        toggleSeal(helper, player);
        f3.accelerateForTesting(level, masterAbs, 600);
        toggleSeal(helper, player);
        helper.assertTrue(f3.getTotalOutputCount() == 1 && f3.getIntegrity() == f3.getMaxIntegrity(),
                "Xuanbing overcooled cold-shift must preserve 100% integrity and produce 1 discounted cold-leaning pill");
        ItemStack shifted = f3.getOutputs().get(0);
        PillQualityData shiftedQ = shifted.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(!shifted.is(AewcysAlchemyRegistries.CHARRED_PILL.get())
                        && !shifted.is(AewcysAlchemyRegistries.VITALITY_PILL.get())
                        && shiftedQ != null && !shiftedQ.flawed()
                        && shiftedQ.hasColdDiscount() && Math.abs(shiftedQ.coldBoost() - PillQualityData.COLD_SHIFT_DISCOUNT) < 0.01f,
                "Xuanbing overcooled Vitality must cold-shift to a cold-leaning Tier 1 pill with 0.80x coldDiscount (got "
                        + shifted.getItem() + ", q=" + shiftedQ + ")");

        // Rule D: 1-step thermal offset caps quality at REFINED (90, NO tribulation even with Century + Jiuxiao spires!)
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f4 = setupJiuxiaoCauldron(helper);
        placeAmethystSpire(helper, new BlockPos(0, 4, 0));
        placeAmethystSpire(helper, new BlockPos(2, 4, 0));
        placeAmethystSpire(helper, new BlockPos(0, 4, 2));
        ((JiuxiaoCauldronBehavior) f4.getBehavior()).refreshImmediate(level, masterAbs, f4);
        lightBothFlames(helper, player);
        // Vitality (BALANCED) on Dual(0) + Dewdrop(0) + Ironbone(+8) + Century Honeycomb? Use Century Dewdrop + Century Ironbone + Honeycomb(0) -> +8 WARM (1 step off!)
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.IRONBONE_VINE.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f4.accelerateForTesting(level, masterAbs, 55);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        helper.assertTrue(f4.getThermalState() == AlchemyThermalEvaluator.ThermalState.WARM
                        && !f4.isExpectedFlawed()
                        && f4.getExpectedPurity() <= PillQualityData.QualityTier.REFINED.maxPurity()
                        && !f4.isProjectedTribulation(),
                "1-step thermal offset must apply -15 and hard-cap quality at REFINED (90) with NO tribulation (got purity=" + f4.getExpectedPurity() + ")");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void fiveElementsResonanceAndSpiritRootPills(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Verify 1000-point Spirit Root weight normalization math & generating cycle
        helper.assertTrue(FiveElement.WOOD.generates(FiveElement.FIRE)
                        && FiveElement.FIRE.generates(FiveElement.EARTH)
                        && FiveElement.EARTH.generates(FiveElement.METAL)
                        && FiveElement.METAL.generates(FiveElement.WATER)
                        && FiveElement.WATER.generates(FiveElement.WOOD)
                        && FiveElement.PRIMORDIAL.resonatesWith(FiveElement.METAL),
                "Five-Element generating cycle and Primordial harmony must be intact");
        int[] boosted = FiveElement.applySpiritRootBoost1000(new int[]{200, 200, 200, 200, 200}, 0, 200);
        int sum = boosted[0] + boosted[1] + boosted[2] + boosted[3] + boosted[4];
        helper.assertTrue(sum == 1000 && boosted[0] == 332 && boosted[1] == 167,
                "1000-pt Spirit Root normalization must preserve sum==1000 and lift target weight ratio (got "
                        + java.util.Arrays.toString(boosted) + ")");

        // 2) Verify all 42 spirit herbs have a non-NONE FiveElement assigned in DataMap
        for (var herbHolder : AewcysAlchemyRegistries.allSpiritHerbs()) {
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(new ItemStack(herbHolder.get()));
            helper.assertTrue(props != null && props.element() != FiveElement.NONE,
                    "Spirit herb " + herbHolder.getId() + " must have a valid FiveElement");
        }

        // 3) Verify Tier-1 Metal Spirit-Root Pill (锐金培根丹: ironbone_vine[金] + nectar_moss[土, 土生金]) condenses cleanly & gets +3 resonance
        AlchemyFurnaceBlockEntity f1 = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.SOUL_FLINT_AND_STEEL.get()));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        meltMainsToAux(helper, f1, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1); // +8 - 6 + 0 = +2 BALANCED!
        // Expected purity: 58 (base) + 12 (ideal) + 4 (EXACT) + 3 (Five-Element resonance) + 2 (nectar moss) = 79
        helper.assertTrue(f1.getExpectedPurity() == 79,
                "Metal Root Pill T1 with Earth-generates-Metal resonance must project 79 purity (got " + f1.getExpectedPurity() + ")");
        toggleSeal(helper, player);
        f1.accelerateForTesting(level, masterAbs, 200);
        toggleSeal(helper, player);
        helper.assertTrue(f1.getTotalOutputCount() == 1
                        && f1.getOutputs().get(0).is(AewcysAlchemyRegistries.METAL_ROOT_PILL_T1.get()),
                "Tier 1 Metal Spirit-Root Pill must condense cleanly");

        // 4) Verify Tier-5 Water Spirit-Root Pill (太阴葵水衍根丹) condenses cleanly with 4 mains + overcooled catalyst
        helper.setBlock(MASTER_POS, Blocks.AIR);
        AlchemyFurnaceBlockEntity f2 = setupCauldron(helper);
        lightBothFlames(helper, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.XUANYIN_ICEMARROW_GRASS.get(), HerbMaturityData.Tier.CENTURY, 1));
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.XUAN_TIDE_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        meltMainsToAux(helper, f2, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.TAIYIN_PURIFYING_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        toggleSeal(helper, player);
        f2.accelerateForTesting(level, masterAbs, 950);
        toggleSeal(helper, player);
        helper.assertTrue(f2.getTotalOutputCount() == 1
                        && f2.getOutputs().get(0).is(AewcysAlchemyRegistries.WATER_ROOT_PILL_T5.get()),
                "Tier 5 Water Spirit-Root Pill must condense cleanly");

        // 5) Verify all 82 alchemy recipes are loaded in RecipeManager (57 base + 25 Spirit-Root)
        int totalRecipes = level.getRecipeManager().getAllRecipesFor(AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get()).size();
        helper.assertTrue(totalRecipes == 82,
                "Expected 82 alchemy recipes loaded (57 base + 25 Spirit-Root), found " + totalRecipes);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void balanceOverhaulToleranceTopUpAttritionAndRootDeduction(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Tiered Pill Consumption Cap & High-Quality Marrow Top-Up (洗髓补差):
        //    Meridian Opening Pill (T1 breakthrough) has maxDoses == 2.
        Item meridianItem = AewcysAlchemyRegistries.MERIDIAN_OPENING_PILL.get();
        net.minecraft.resources.ResourceLocation meridianId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(meridianItem);

        ItemStack stdPills = new ItemStack(meridianItem, 3);
        stdPills.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), new PillQualityData(60, false)); // 1.00x STANDARD
        player.setItemInHand(InteractionHand.MAIN_HAND, stdPills);
        helper.assertTrue(meridianItem.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "1st Standard Meridian Opening Pill must be allowed");
        stdPills.finishUsingItem(level, player);
        helper.assertTrue(meridianItem.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "2nd Standard Meridian Opening Pill must be allowed");
        stdPills.finishUsingItem(level, player);
        helper.assertTrue(stdPills.getCount() == 1, "2 doses consumed -> 1 pill remaining");

        // 3rd right-click at equal/lower quality (1.00x) MUST be intercepted before eating without wasting the pill!
        helper.assertFalse(meridianItem.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "3rd Standard pill at saturated tolerance (2/2 @ 1.00x) must be blocked on right-click");
        helper.assertTrue(stdPills.getCount() == 1, "Blocked right-click must NOT consume the pill");

        // Higher-quality 3-Vein Dao Apex (4.20x) MUST be allowed via Marrow Top-Up, upgrading [1.00, 1.00] -> [1.00, 4.20]!
        ItemStack apexPills = new ItemStack(meridianItem, 3);
        apexPills.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), new PillQualityData(120, false, true, 1.0f));
        player.setItemInHand(InteractionHand.MAIN_HAND, apexPills);
        helper.assertTrue(meridianItem.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Higher-quality 4.20x Dao Apex pill must be allowed to top up 1.00x slot");
        apexPills.finishUsingItem(level, player);
        PillUsageData afterOneTopUp = player.getData(AewcysAlchemyRegistries.PILL_USAGE.get());
        helper.assertTrue(afterOneTopUp.countFor(meridianId) == 2
                        && Math.abs(afterOneTopUp.minMultiplierFor(meridianId) - 1.00f) < 0.01f,
                "After 1st top-up, slots should be [1.00, 4.20] (min still 1.00)");

        // 2nd 4.20x pill upgrades the remaining 1.00x slot -> [4.20, 4.20]; 3rd 4.20x pill is now fully saturated!
        apexPills.finishUsingItem(level, player);
        PillUsageData afterTwoTopUps = player.getData(AewcysAlchemyRegistries.PILL_USAGE.get());
        helper.assertTrue(Math.abs(afterTwoTopUps.minMultiplierFor(meridianId) - 4.20f) < 0.01f,
                "After 2nd top-up, min recorded multiplier must reach 4.20x");
        helper.assertFalse(meridianItem.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Fully maxed [4.20, 4.20] tolerance must block even another 4.20x pill");

        // 2) Single-function Body Defense + Vanilla Potion Effects Disabled: Tier 7 Chaos Saint Body Dao Apex
        //    grants permanent armor (+4.5 * 4.20 = +18.9) without vanilla MobEffects or extra heal clutter.
        double beforeSaintArmor = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        ItemStack saintApex = new ItemStack(AewcysAlchemyRegistries.CHAOS_SAINT_BODY_PILL.get(), 1);
        saintApex.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), new PillQualityData(120, false, true, 1.0f));
        saintApex.finishUsingItem(level, player);
        double afterSaintArmor = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        helper.assertTrue(Math.abs((afterSaintArmor - beforeSaintArmor) - 18.9) < 0.05
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE)
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.HEALTH_BOOST),
                "Chaos Saint Body Pill must grant permanent armor (+18.9) without vanilla Damage Resistance or Health Boost");

        // 3) Two-Layer Condense Attrition Curve & Xuanbing Zero-Waste Stabilization
        var noop = com.aewcys.alchemy.block.entity.behavior.CauldronBehavior.NOOP;
        XuanbingCauldronBehavior xb = new XuanbingCauldronBehavior();
        helper.assertTrue(noop.condenseSuccessRate(6, PillQualityData.QualityTier.FINE) == 1.0f
                        && noop.condenseSuccessRate(6, PillQualityData.QualityTier.STANDARD) == 0.70f
                        && noop.condenseSuccessRate(6, PillQualityData.QualityTier.COARSE) == 0.55f
                        && xb.condenseSuccessRate(6, PillQualityData.QualityTier.STANDARD) == 1.0f,
                "Condense attrition curve must guarantee 100% at FINE+ and Xuanbing STANDARD, while taxing low-purity brews");

        // 4) Intuitive Five-Element Origin Resonance Deduction for Spirit-Root Pills:
        //    Dragonbeard (T3 Fire) + Tinder Blossom (T2 Fire) + Clearheart Bamboo (T2 Wood, Wood->Fire) -> Fire Root Pill T3!
        AlchemyFurnaceBlockEntity f = setupCauldron(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.TINDER_BLOSSOM.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), 1);
        meltMainsToAux(helper, f, player);
        shiftInsertStack(helper, player, HerbMaturityData.createStack(AewcysAlchemyRegistries.PRIMORDIAL_CREATION_LOTUS.get(), HerbMaturityData.Tier.CENTURY, 1));
        helper.assertTrue(!f.isTurbidLiquid() && f.getProjectedTier() == 3,
                "Pure Fire + Wood-generates-Fire herbs must intuitively deduce Tier 3 Fire Spirit-Root Pill");
        toggleSeal(helper, player);
        f.accelerateForTesting(level, masterAbs, 260);
        toggleSeal(helper, player);
        helper.assertTrue(f.getTotalOutputCount() == 1
                        && f.getOutputs().get(0).is(AewcysAlchemyRegistries.FIRE_ROOT_PILL_T3.get()),
                "Elemental resonance deduction must condense Vermilion Bird Fire Root Pill (T3)");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void extremeWorkloadCacheOverflowAndCatalysisDedup(GameTestHelper helper) {
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);

        lightBothFlames(helper, player);
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 16);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 16);
        meltMainsToAux(helper, furnace, player);
        // Qingling (-8) balances Ironbone (+8) to BALANCED (purity >= 70 FINE = 100% zero-charred);
        // Nine-Leaf Lingzhi grants bonus_yield=1 (+1 pill per 4 batch)
        shiftInsert(helper, player, AewcysAlchemyRegistries.QINGLING_SPROUT.get(), 16);
        shiftInsert(helper, player, AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), 16);

        // Pre-fill 5 slots of 64 Qi Gathering Pills + 58 matching Vitality Pills in slot 6 -> remaining capacity = 6
        PillQualityData predQuality = new PillQualityData(furnace.getExpectedPurity(), false).quantizedForStacking();
        for (int i = 0; i < 5; i++) {
            furnace.getOutputs().add(new ItemStack(AewcysAlchemyRegistries.QI_GATHERING_PILL.get(), 64));
        }
        ItemStack partialVitality = new ItemStack(AewcysAlchemyRegistries.VITALITY_PILL.get(), 58);
        partialVitality.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), predQuality);
        furnace.getOutputs().add(partialVitality);
        furnace.syncToClient();

        toggleSeal(helper, player);
        furnace.accelerateForTesting(level, masterAbs, 1500);
        toggleSeal(helper, player);

        // Batch=6 + bonusYield(6/4=1) = 7 pills produced: 6 fill slot 6 to 384, and 1 overflow pill pops into the world!
        helper.assertTrue(furnace.getTotalOutputCount() == AlchemyFurnaceBlockEntity.MAX_OUTPUT_PILLS,
                "Outputs must saturate cleanly at MAX_OUTPUT_PILLS (384, got " + furnace.getTotalOutputCount() + ")");
        int poppedOverflow = 0;
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(masterAbs).inflate(4.0))) {
            if (entity.getItem().is(AewcysAlchemyRegistries.VITALITY_PILL.get())) {
                poppedOverflow += entity.getItem().getCount();
            }
        }
        helper.assertTrue(poppedOverflow >= 1,
                "Overflow pills beyond MAX_OUTPUT_SLOTS (6) must pop out into world instead of vanishing");

        // Verify SpiritHerbCatalysisHandler deduplicates dense duplicate conductor lists & TimeDial burst caches multiplier
        BlockPos soilRel = new BlockPos(0, 1, 0);
        BlockPos herbRel = soilRel.above();
        BlockPos herbAbs = helper.absolutePos(herbRel);
        helper.setBlock(soilRel, Blocks.FARMLAND);
        helper.setBlock(herbRel, AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE_BLOCK.get()
                .defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        List<BlockPos> denseConductors = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) {
            denseConductors.add(masterAbs);
            denseConductors.add(masterAbs.offset(4, 0, 0));
        }
        int catalyzed = com.aewcys.alchemy.event.SpiritHerbCatalysisHandler.tryCatalyzeThunderveinVine(
                level, masterAbs, denseConductors);
        helper.assertTrue(catalyzed == 1
                        && level.getBlockState(herbAbs).is(AewcysAlchemyRegistries.THUNDERVEIN_VINE_BLOCK.get()),
                "Dense duplicate conductor list must catalyze nearby Tier-3 herb cleanly once");

        // Advance Thundervein Vine from sprout -> Age 1+ via TimeDial burst helper (exercising cached Century multiplier)
        helper.setBlock(herbRel, AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get()
                .defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        helper.setBlock(herbRel.north(), Blocks.WATER);
        int accelerated = com.aewcys.alchemy.item.TimeDialItem.accelerateHerbsInRadius(level, herbAbs, 2, 100);
        helper.assertTrue(accelerated >= 1
                        && level.getBlockState(herbAbs).getValue(SpiritHerbBlock.AGE) >= 2,
                "TimeDial burst acceleration with cached companion multiplier must advance herb growth");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void perCauldronDistinctHitboxesAndRotation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        var ctx = net.minecraft.world.phys.shapes.CollisionContext.empty();

        AlchemyFurnaceBlock bagua = AewcysAlchemyRegistries.ALCHEMY_FURNACE.get();
        AlchemyFurnaceBlock lihuo = AewcysAlchemyRegistries.LIHUO_CRIMSON_FURNACE.get();
        AlchemyFurnaceBlock xuanbing = AewcysAlchemyRegistries.XUANBING_JADE_FURNACE.get();
        AlchemyFurnaceBlock jiuxiao = AewcysAlchemyRegistries.JIUXIAO_THUNDER_FURNACE.get();

        int topCenterPart = AlchemyFurnaceBlock.toPart(0, 1, 0);
        int bottomFrontPart = AlchemyFurnaceBlock.toPart(0, -1, -1);
        int bottomDiagFLPart = AlchemyFurnaceBlock.toPart(1, -1, -1);
        int topDiagFLPart = AlchemyFurnaceBlock.toPart(1, 1, -1);
        int midFrontPart = AlchemyFurnaceBlock.toPart(0, 0, -1);
        int midWestPart = AlchemyFurnaceBlock.toPart(1, 0, 0);

        // 1) Top center height distinguishes golden gourd (~0.9875), volcanic mouth (~0.475), frost finial (~0.80), conductor (~0.175)
        double baguaTopMaxY = bagua.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topCenterPart)
                .getCollisionShape(level, masterAbs, ctx).max(Direction.Axis.Y);
        double lihuoTopMaxY = lihuo.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topCenterPart)
                .getCollisionShape(level, masterAbs, ctx).max(Direction.Axis.Y);
        double xuanbingTopMaxY = xuanbing.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topCenterPart)
                .getCollisionShape(level, masterAbs, ctx).max(Direction.Axis.Y);
        double jiuxiaoTopMaxY = jiuxiao.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topCenterPart)
                .getCollisionShape(level, masterAbs, ctx).max(Direction.Axis.Y);

        helper.assertTrue(baguaTopMaxY > 0.95 && lihuoTopMaxY < 0.50
                        && xuanbingTopMaxY > 0.75 && xuanbingTopMaxY < 0.85
                        && jiuxiaoTopMaxY < 0.25,
                "Top center collision heights must differ per cauldron (bagua=" + baguaTopMaxY
                        + ", lihuo=" + lihuoTopMaxY + ", xuanbing=" + xuanbingTopMaxY
                        + ", jiuxiao=" + jiuxiaoTopMaxY + ")");

        // 2) Leg layout: Bagua has cardinal legs (minY=0), Lihuo & Xuanbing have diagonal corner legs (minY=0) & open cardinal floors
        helper.assertTrue(bagua.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) == 0.0,
                "Bagua front cardinal part must touch ground");
        helper.assertTrue(lihuo.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) > 0.35,
                "Lihuo front cardinal part must NOT spawn phantom ground leg");
        helper.assertTrue(lihuo.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomDiagFLPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) == 0.0,
                "Lihuo diagonal corner leg must reach ground");
        helper.assertTrue(xuanbing.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) > 0.40,
                "Xuanbing front cardinal part must NOT spawn phantom ground leg");
        helper.assertTrue(xuanbing.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomDiagFLPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) == 0.0,
                "Xuanbing diagonal jade leg must reach ground");

        // 3) Corner braziers / obsidian horns / flared ice ears / Jiuxiao altar steps
        helper.assertTrue(!lihuo.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topDiagFLPart)
                .getCollisionShape(level, masterAbs, ctx).isEmpty(),
                "Lihuo top diagonal cell must include its corner brazier");
        helper.assertTrue(jiuxiao.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, topDiagFLPart)
                .getCollisionShape(level, masterAbs, ctx).max(Direction.Axis.Y) > 0.60,
                "Jiuxiao top diagonal cell must cover its tall obsidian horn");
        helper.assertTrue(jiuxiao.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Y) == 0.0
                        && jiuxiao.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                        .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.Z) <= 0.38,
                "Jiuxiao bottom cardinal cell must cover its wide stepped altar base");
        helper.assertTrue(xuanbing.defaultBlockState().setValue(AlchemyFurnaceBlock.PART, midWestPart)
                .getCollisionShape(level, masterAbs, ctx).min(Direction.Axis.X) < 0.15,
                "Xuanbing side cell must reach outward to cover sculpted ice ears");

        // 4) Open viewing window vs sealed glass pane + world placement & EAST rotation check on Jiuxiao
        for (AlchemyFurnaceBlock cauldron : List.of(bagua, lihuo, xuanbing, jiuxiao)) {
            var openWin = cauldron.defaultBlockState()
                    .setValue(AlchemyFurnaceBlock.PART, midFrontPart)
                    .setValue(AlchemyFurnaceBlock.SEALED, false)
                    .getCollisionShape(level, masterAbs, ctx);
            var sealedWin = cauldron.defaultBlockState()
                    .setValue(AlchemyFurnaceBlock.PART, midFrontPart)
                    .setValue(AlchemyFurnaceBlock.SEALED, true)
                    .getCollisionShape(level, masterAbs, ctx);
            boolean hitOpen = openWin.clip(new Vec3(0.5, 0.35, 0.2), new Vec3(0.5, 0.35, 0.9), BlockPos.ZERO) != null;
            boolean hitSealed = sealedWin.clip(new Vec3(0.5, 0.35, 0.2), new Vec3(0.5, 0.35, 0.9), BlockPos.ZERO) != null;
            helper.assertTrue(!hitOpen && hitSealed,
                    "Front viewing cavity must stay pass-through when unsealed and block when sealed for " + cauldron.getCauldronType());
        }

        // Verify multiblock placed in world with EAST facing rotates Jiuxiao's top-front-left horn to (master + east + south + above)
        setupJiuxiaoCauldron(helper);
        BlockPos placedHornRel = MASTER_POS.north().west().above();
        helper.assertTrue(helper.getBlockState(placedHornRel).getCollisionShape(level, helper.absolutePos(placedHornRel)).max(Direction.Axis.Y) > 0.60,
                "In-world placed Jiuxiao multiblock must expose obsidian horn collision shape on top diagonal cell");
        var eastRotated = jiuxiao.defaultBlockState()
                .setValue(AlchemyFurnaceBlock.FACING, Direction.EAST)
                .setValue(AlchemyFurnaceBlock.PART, bottomFrontPart)
                .getCollisionShape(level, masterAbs, ctx);
        helper.assertTrue(eastRotated.max(Direction.Axis.X) >= 0.62 && eastRotated.min(Direction.Axis.Z) == 0.0,
                "Rotated EAST shape must place stepped altar front edge along +X");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 80)
    public static void creativePreRecordedPlaquesAllSevenTiersValid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AlchemyFurnaceBlockEntity furnace = setupJiuxiaoCauldron(helper);
        placeAmethystSpire(helper, new BlockPos(0, 4, 0));
        Player creativePlayer = helper.makeMockPlayer(GameType.CREATIVE);

        var tab = AewcysAlchemyRegistries.AEWCYS_ALCHEMY_TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                level.enabledFeatures(), true, level.registryAccess()));
        List<ItemStack> recordedPlaques = tab.getDisplayItems().stream()
                .filter(s -> s.getItem() instanceof RecipePlaqueItem rpi && rpi.getPlaqueData(s).recorded())
                .toList();
        helper.assertTrue(recordedPlaques.size() == 7,
                "Creative tab must expose 7 pre-recorded Tier 1..7 plaques (got " + recordedPlaques.size() + ")");

        lightBothFlames(helper, creativePlayer);
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        for (ItemStack plaque : recordedPlaques) {
            AlchemyPlaqueData data = ((RecipePlaqueItem) plaque.getItem()).getPlaqueData(plaque);
            furnace.tryUnmountPlaque(creativePlayer);
            furnace.tryMountPlaque(plaque.copy(), creativePlayer);

            helper.assertTrue(furnace.tryOneClickLoadFromPlaque(creativePlayer, false),
                    "Creative plaque T" + data.tier() + " must one-click load mains cleanly");
            helper.assertTrue(furnace.tryStartMainMelt(creativePlayer),
                    "Creative plaque T" + data.tier() + " mains must start melting");
            for (int i = 0; i < furnace.getMeltDurationTicks(); i++) {
                AlchemyFurnaceBlockEntity.serverTick(level, masterAbs, helper.getBlockState(MASTER_POS), furnace);
            }
            helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                            && !furnace.isTurbidLiquid(),
                    "Creative plaque T" + data.tier() + " (" + data.recipeId() + ") must NOT turn into turbid waste!");
            var explicit = furnace.findExplicitMainRecipe(level);
            helper.assertTrue(explicit.isPresent()
                            && explicit.get().id().toString().equals(data.recipeId()),
                    "Creative plaque T" + data.tier() + " must resolve exact recipe " + data.recipeId());

            // Clear liquid back to clean state for next plaque
            furnace.tryWashChamber(creativePlayer);
        }

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 420)
    public static void twoStagePlaqueLoadIsolatesMainAndSharedAux(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        placeCornerLightningRods(helper, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        lightBothFlames(helper, player);

        // Plaque records Nine Turn Pill (5 mains including Starfall Flower) + 1 shared aux (Starfall Flower catalyst)
        ItemStack plaque = RecipePlaqueItem.createRecordedStack(
                AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER5.get(), 5,
                "aewcys_alchemy:nine_turn_pill", "aewcys_alchemy:nine_turn_pill",
                List.of(
                        "aewcys_alchemy:nine_leaf_lingzhi",
                        "aewcys_alchemy:starfall_flower",
                        "aewcys_alchemy:zhenyue_darkroot",
                        "aewcys_alchemy:zixiao_orchid",
                        "aewcys_alchemy:chixiao_phoenix_grass",
                        "aewcys_alchemy:starfall_flower"
                ),
                true, true, 90, true, 5);
        furnace.tryMountPlaque(plaque, player);

        // Give survival player 2 full sets: 2 of each unique main + 4 Starfall Flowers total (2 for mains + 2 for aux)
        player.getInventory().setItem(1, new ItemStack(AewcysAlchemyRegistries.NINE_LEAF_LINGZHI.get(), 2));
        player.getInventory().setItem(2, new ItemStack(AewcysAlchemyRegistries.STARFALL_FLOWER.get(), 4));
        player.getInventory().setItem(3, new ItemStack(AewcysAlchemyRegistries.ZHENYUE_DARKROOT.get(), 2));
        player.getInventory().setItem(4, new ItemStack(AewcysAlchemyRegistries.ZIXIAO_ORCHID.get(), 2));
        player.getInventory().setItem(5, new ItemStack(AewcysAlchemyRegistries.CHIXIAO_PHOENIX_GRASS.get(), 2));

        // Phase 1 (MAIN_LOADING): Shift+R-Click plaque loads ONLY 2 sets of the 5 mains; aux slots [5..6] stay empty!
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        player.setShiftKeyDown(false);

        helper.assertTrue(furnace.getIngredients().get(1).is(AewcysAlchemyRegistries.STARFALL_FLOWER.get())
                        && furnace.getIngredients().get(1).getCount() == 2,
                "Main slot must hold exactly 2 Starfall Flowers (must NOT merge aux into main slot)");
        helper.assertTrue(furnace.getIngredients().get(5).isEmpty() && furnace.getIngredients().get(6).isEmpty(),
                "Aux slots [5..6] must stay empty during MAIN_LOADING plaque click");
        helper.assertTrue(player.getInventory().getItem(2).getCount() == 2,
                "Remaining 2 Starfall Flowers for aux phase must still be in backpack");

        // Melt mains into AUX_TUNING (2 sets)
        meltMainsToAux(helper, furnace, player);
        helper.assertTrue(furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING
                        && !furnace.isTurbidLiquid()
                        && furnace.getMeltedMainCount() == 5
                        && furnace.getTargetBatch() == 2,
                "Plaque mains must melt cleanly to AUX_TUNING with batch=2");

        // Phase 2 (AUX_TUNING): Normal R-Click plaque loads 1 aux Starfall Flower into slot [5]; Shift+R-Click tops up to batch=2!
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        helper.assertTrue(furnace.getIngredients().get(5).is(AewcysAlchemyRegistries.STARFALL_FLOWER.get())
                        && furnace.getIngredients().get(5).getCount() == 1
                        && furnace.getIngredients().get(1).getCount() == 2,
                "First aux plaque click must add 1 Starfall Flower into aux slot [5] without modifying melted mains");

        player.setShiftKeyDown(true);
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontPlaqueHit(helper));
        player.setShiftKeyDown(false);
        helper.assertTrue(furnace.getIngredients().get(5).getCount() == 2
                        && player.getInventory().getItem(2).isEmpty(),
                "Second aux Shift-click must top up aux slot [5] to targetBatch=2");

        // Extra Shift-click after already matching targetBatch=2 must reject cleanly without wasting items
        helper.assertTrue(!furnace.tryOneClickLoadFromPlaque(player, true),
                "Aux plaque click when already at targetBatch must stop cleanly");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void allPillsRenderEffectTooltipsAccurately(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item.TooltipContext ctx = Item.TooltipContext.of(level);
        boolean linkedLoaded = ImmortalitySoftBridge.isModLoaded();

        // 1) Every registered PillItem must safely render tooltips matching mod presence without spurious hints
        int pillCount = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof PillItem pill)) {
                continue;
            }
            pillCount++;
            ItemStack bare = new ItemStack(pill);
            List<Component> bareLines = new java.util.ArrayList<>();
            pill.appendHoverText(bare, ctx, bareLines, TooltipFlag.Default.NORMAL);
            boolean hasImmortalityLine = bareLines.stream().anyMatch(c ->
                    c.getContents() instanceof TranslatableContents tc
                            && tc.getKey().contains("immortality"));
            boolean expectedImmortalityLine = linkedLoaded && !PillEffectDescriptors.buildImmortalityLines(pill.getPillKind(), 1.0f).isEmpty();
            helper.assertTrue(hasImmortalityLine == expectedImmortalityLine,
                    "Immortality tooltip line presence must strictly match loaded mod state & pill linkage for "
                            + BuiltInRegistries.ITEM.getKey(pill) + " (linked=" + linkedLoaded + ")");
            if (pill.getPillKind() == PillItem.PillKind.CHARRED) {
                helper.assertTrue(bareLines.size() == (linkedLoaded ? 2 : 1),
                        "Charred pill line count must match linkage presence");
            } else {
                boolean hasEffectOrRoleOrRoot = bareLines.stream().anyMatch(c ->
                        c.getContents() instanceof TranslatableContents tc
                                && ("tooltip.aewcys_alchemy.pill_direct_line".equals(tc.getKey())
                                || "tooltip.aewcys_alchemy.pill_role_line".equals(tc.getKey())
                                || "tooltip.aewcys_alchemy.pill_root_boost_line".equals(tc.getKey())
                                || "tooltip.aewcys_alchemy.pill_immortality_active".equals(tc.getKey())));
                helper.assertTrue(hasEffectOrRoleOrRoot,
                        "Pill " + BuiltInRegistries.ITEM.getKey(pill) + " must display effect, role, root boost, or linked cultivation line");

                ItemStack refined = new ItemStack(pill);
                refined.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), new PillQualityData(86, false, false, 1.0f));
                List<Component> refinedLines = new java.util.ArrayList<>();
                pill.appendHoverText(refined, ctx, refinedLines, TooltipFlag.Default.NORMAL);
                helper.assertTrue(refinedLines.size() > bareLines.size(),
                        "Quality stack must render finish tier & multiplier alongside effect lines");
            }
        }
        helper.assertTrue(pillCount == 84, "Expected 84 registered PillItems (83 functional + charred), got " + pillCount);

        // 2) Verify NECTAR_DETOX single-function detox clears poison without mutating HP
        ItemStack detox = new ItemStack(AewcysAlchemyRegistries.NECTAR_DETOX_PILL.get());
        detox.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), new PillQualityData(86, false, false, 1.0f));
        Component directDetox = PillEffectDescriptors.buildDirectEffectLine(PillItem.PillKind.NECTAR_DETOX, 1.55f, false).orElseThrow();
        helper.assertTrue(directDetox.getContents() instanceof TranslatableContents tcDetox
                        && "tooltip.aewcys_alchemy.pill_direct_line".equals(tcDetox.getKey()),
                "NECTAR_DETOX must display direct clear-harmful line");

        Player tester = helper.makeMockPlayer(GameType.SURVIVAL);
        tester.setHealth(10.0f);
        tester.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 0));
        AewcysAlchemyRegistries.NECTAR_DETOX_PILL.get().finishUsingItem(detox.copy(), level, tester);
        helper.assertTrue(!tester.hasEffect(MobEffects.POISON) && Math.abs(tester.getHealth() - 10.0f) < 0.01f,
                "NECTAR_DETOX single-function cleanse must clear Poison without healing HP (hp=" + tester.getHealth() + ")");

        // 3) Verify CONDENSED_WATER (pure spirit energy) shows role line standalone & skips it when linked
        Component directMana = PillEffectDescriptors.buildDirectEffectLine(PillItem.PillKind.CONDENSED_WATER, 1.0f, false).orElseThrow();
        helper.assertTrue(directMana.getContents() instanceof TranslatableContents tcMana
                        && "tooltip.aewcys_alchemy.pill_role_line".equals(tcMana.getKey()),
                "CONDENSED_WATER must show concise role line when standalone");
        helper.assertTrue(PillEffectDescriptors.buildDirectEffectLine(PillItem.PillKind.CONDENSED_WATER, 1.0f, true).isEmpty(),
                "CONDENSED_WATER skips redundant role line when linked Immortality effects are shown");

        // 4) Verify timed combat burst (CRIMSON_VIGOR: +3 atk & optional spell_power, NO armor),
        //    timed speed (GALE_STRIDE: +0.025), permanent armor (MORTAL_BONE_TEMPER: +0.5),
        //    and soft-cap repeatable mana pills (XUANCHAO_ICE: 1 bonus cap, still repeatable afterward)
        double baseArmor = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        double baseAtk = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        double baseSpd = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);

        AewcysAlchemyRegistries.CRIMSON_VIGOR_PILL.get().finishUsingItem(
                new ItemStack(AewcysAlchemyRegistries.CRIMSON_VIGOR_PILL.get()), level, tester);
        AewcysAlchemyRegistries.GALE_STRIDE_PILL.get().finishUsingItem(
                new ItemStack(AewcysAlchemyRegistries.GALE_STRIDE_PILL.get()), level, tester);
        AewcysAlchemyRegistries.MORTAL_BONE_TEMPER_PILL.get().finishUsingItem(
                new ItemStack(AewcysAlchemyRegistries.MORTAL_BONE_TEMPER_PILL.get()), level, tester);

        double curAtk = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        double curArmor = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        double curSpd = tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        helper.assertTrue(Math.abs((curAtk - baseAtk) - 3.0) < 0.05
                        && Math.abs((curArmor - baseArmor) - 0.5) < 0.05
                        && Math.abs((curSpd - baseSpd) - 0.025) < 0.002,
                "Combat (+3 atk, no armor), speed (+0.025), and permanent armor (+0.5) must apply cleanly without vanilla potions");
        helper.assertTrue(tester.getActiveEffects().isEmpty(),
                "Single-function direct attribute pills must not add vanilla potion MobEffects");

        // Verify soft-capped mana pill XUANCHAO_ICE remains usable even after its 1-dose bonus cap is full
        ItemStack xuanIce1 = new ItemStack(AewcysAlchemyRegistries.XUANCHAO_ICE_PILL.get());
        ItemStack xuanIce2 = new ItemStack(AewcysAlchemyRegistries.XUANCHAO_ICE_PILL.get());
        helper.assertTrue(AewcysAlchemyRegistries.XUANCHAO_ICE_PILL.get().use(level, tester, InteractionHand.MAIN_HAND).getResult() != net.minecraft.world.InteractionResult.FAIL,
                "1st XUANCHAO_ICE must be usable");
        xuanIce1.finishUsingItem(level, tester);
        tester.setItemInHand(InteractionHand.MAIN_HAND, xuanIce2);
        helper.assertTrue(AewcysAlchemyRegistries.XUANCHAO_ICE_PILL.get().use(level, tester, InteractionHand.MAIN_HAND).getResult() != net.minecraft.world.InteractionResult.FAIL,
                "2nd XUANCHAO_ICE at 1/1 bonus cap must STILL be usable for repeatable mana restore");

        // Verify expired timed buffs clean up cleanly while permanent armor stays intact
        long futureExpire = level.getGameTime() + 1000L;
        com.aewcys.alchemy.event.PillAttributeHandler.syncModifiers(tester, futureExpire);
        helper.assertTrue(Math.abs(tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) - baseAtk) < 0.05
                        && Math.abs((tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - baseArmor) - 0.5) < 0.05
                        && Math.abs(tester.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - baseSpd) < 0.002,
                "Expired timed buffs must clean up completely while preserving permanent armor");

        // 5) Verify Immortality linkage text generator never throws for any PillKind
        for (PillItem.PillKind k : PillItem.PillKind.values()) {
            List<Component> linked = PillEffectDescriptors.buildImmortalityLines(k, 1.55f);
            boolean hasLinkage = k.isSpiritRootPill()
                    || k == PillItem.PillKind.CHARRED
                    || k.rankLevel() >= 6
                    || k == PillItem.PillKind.STARFALL_PURIFY
                    || k == PillItem.PillKind.QI_GATHERING || k == PillItem.PillKind.YELLOWBUD
                    || k == PillItem.PillKind.PURPLE_SUN_CONDENSE || k == PillItem.PillKind.AZURE_LOTUS_NASCENT
                    || k == PillItem.PillKind.NINE_TURN
                    || k == PillItem.PillKind.MERIDIAN_OPENING || k == PillItem.PillKind.FOUNDATION
                    || k == PillItem.PillKind.GOLDEN_CORE || k == PillItem.PillKind.NASCENT_SOUL
                    || k == PillItem.PillKind.DEITY_TRANSFORM
                    || k == PillItem.PillKind.PURPLE_SUN_LONGEVITY || k == PillItem.PillKind.NINE_LEAF_LONGEVITY
                    || k == PillItem.PillKind.NECTAR_DETOX || k == PillItem.PillKind.QINGLING
                    || k == PillItem.PillKind.BIXIE || k == PillItem.PillKind.NETHER_DEMON_QUELL
                    || k == PillItem.PillKind.TAIYIN_DUST_CLEANSE
                    || k == PillItem.PillKind.CONDENSED_WATER || k == PillItem.PillKind.FROSTJADE_SPIRIT
                    || k == PillItem.PillKind.XUANCHAO_ICE || k == PillItem.PillKind.SPIRIT
                    || k == PillItem.PillKind.XUANYIN_COLD_MARROW
                    || k == PillItem.PillKind.CRIMSON_VIGOR || k == PillItem.PillKind.LIHUO_SURGE
                    || k == PillItem.PillKind.THUNDERVEIN_BREAKER || k == PillItem.PillKind.CHIXIAO_SKYBURN
                    || k == PillItem.PillKind.ENLIGHTENMENT || k == PillItem.PillKind.BODHI_ENLIGHTENMENT;
            helper.assertTrue(linked.isEmpty() != hasLinkage,
                    "Immortality linkage line presence mismatch for " + k + " (lines=" + linked.size() + ")");
        }

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wildSoilVsCultivatedTransplantSeparation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos grassFloor = new BlockPos(0, 0, 0);
        BlockPos sandFloor = new BlockPos(1, 0, 0);
        BlockPos snowFloor = new BlockPos(2, 0, 0);
        BlockPos endFloor = new BlockPos(0, 0, 1);
        BlockPos farmlandFloor = new BlockPos(1, 0, 1);
        BlockPos soulSoilFloor = new BlockPos(2, 0, 1);
        BlockPos waterFloor = new BlockPos(1, 0, 2);

        helper.setBlock(grassFloor, Blocks.GRASS_BLOCK.defaultBlockState());
        helper.setBlock(sandFloor, Blocks.SAND.defaultBlockState());
        helper.setBlock(snowFloor, Blocks.SNOW_BLOCK.defaultBlockState());
        helper.setBlock(endFloor, Blocks.END_STONE.defaultBlockState());
        helper.setBlock(farmlandFloor, Blocks.FARMLAND.defaultBlockState());
        helper.setBlock(soulSoilFloor, Blocks.SOUL_SOIL.defaultBlockState());
        helper.setBlock(waterFloor, Blocks.WATER.defaultBlockState());
        helper.setBlock(waterFloor.above(), Blocks.AIR.defaultBlockState());

        // 1) Wild herbs survive cleanly on their natural terrain blocks
        helper.assertTrue(AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get().defaultBlockState()
                        .canSurvive(level, helper.absolutePos(grassFloor.above())),
                "Wild herb must survive on GRASS_BLOCK");
        helper.assertTrue(AewcysAlchemyRegistries.CRIMSON_BEARD_HERB_BLOCK.get().defaultBlockState()
                        .canSurvive(level, helper.absolutePos(sandFloor.above())),
                "Wild herb must survive on SAND");
        helper.assertTrue(AewcysAlchemyRegistries.FROSTJADE_ORCHID_BLOCK.get().defaultBlockState()
                        .canSurvive(level, helper.absolutePos(snowFloor.above())),
                "Wild cold herb must survive on SNOW_BLOCK");
        helper.assertTrue(AewcysAlchemyRegistries.TAIXU_STARMARROW_VINE_BLOCK.get().defaultBlockState()
                        .canSurvive(level, helper.absolutePos(endFloor.above())),
                "End herb must survive on END_STONE");
        helper.assertTrue(AewcysAlchemyRegistries.XUAN_TIDE_LOTUS_BLOCK.get().defaultBlockState()
                        .canSurvive(level, helper.absolutePos(waterFloor.above())),
                "Aquatic lotus must survive on still WATER");

        // 2) Manual player Shift+right-click planting still rejects wild grass/end_stone and requires farmland/soul_soil
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                HerbMaturityData.createStack(AewcysAlchemyRegistries.DEWDROP_HERB.get(), HerbMaturityData.Tier.MATURE, 1));
        BlockPos absGrass = helper.absolutePos(grassFloor);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absGrass), Direction.UP, absGrass, false)));
        helper.assertTrue(helper.getBlockState(grassFloor.above()).isAir(),
                "Manual player transplant on GRASS_BLOCK must be rejected");

        BlockPos absFarmland = helper.absolutePos(farmlandFloor);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absFarmland), Direction.UP, absFarmland, false)));
        helper.assertTrue(helper.getBlockState(farmlandFloor.above()).is(AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get()),
                "Manual player transplant on FARMLAND must succeed");

        // Soul soil still works for Tier 2-3 cold herbs when transplanting manually
        player.setItemInHand(InteractionHand.MAIN_HAND,
                HerbMaturityData.createStack(AewcysAlchemyRegistries.FROSTJADE_ORCHID.get(), HerbMaturityData.Tier.MATURE, 1));
        BlockPos absSoul = helper.absolutePos(soulSoilFloor);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absSoul), Direction.UP, absSoul, false)));
        helper.assertTrue(helper.getBlockState(soulSoilFloor.above()).is(AewcysAlchemyRegistries.FROSTJADE_ORCHID_BLOCK.get()),
                "Manual cold herb transplant on SOUL_SOIL must succeed");

        // 3) Wild herb on GRASS_BLOCK harvested with Jade Herb Spade keeps its root alive at Age 0
        helper.setBlock(grassFloor.above(),
                AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get().defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AewcysAlchemyRegistries.JADE_HERB_SPADE.get()));
        BlockPos absWildHerb = helper.absolutePos(grassFloor.above());
        helper.useBlock(grassFloor.above(), player, new BlockHitResult(Vec3.atCenterOf(absWildHerb), Direction.UP, absWildHerb, false));
        helper.assertTrue(helper.getBlockState(grassFloor.above()).is(AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get())
                        && helper.getBlockState(grassFloor.above()).getValue(SpiritHerbBlock.AGE) == 0,
                "Jade Herb Spade right-click harvest on wild grass must reset root to AGE=0 without uprooting");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void herbWorldgenFeaturesLoadedAndClusterCapped(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Registry<ConfiguredFeature<?, ?>> configuredReg = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        Registry<PlacedFeature> placedReg = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE);

        int herbFeatureCount = 0;
        for (var entry : configuredReg.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            if (!id.getNamespace().equals(AewcysAlchemyMod.MODID) || !id.getPath().startsWith("herb_")) {
                continue;
            }
            herbFeatureCount++;
            helper.assertTrue(placedReg.containsKey(id), "Missing matching PlacedFeature for " + id);
            helper.assertTrue(entry.getValue().config() instanceof SpiritHerbClusterConfiguration cfg,
                    "Unexpected feature config type for " + id);
            SpiritHerbClusterConfiguration cfg = (SpiritHerbClusterConfiguration) entry.getValue().config();
            helper.assertTrue(cfg.herb().value() instanceof SpiritHerbBlock hb,
                    "Configured herb block must be a SpiritHerbBlock for " + id);
            SpiritHerbBlock hb = (SpiritHerbBlock) cfg.herb().value();
            int tier = hb.getSpec().tier();
            helper.assertTrue(tier >= 1 && tier <= 5,
                    "Tier 6-7 herbs MUST NEVER appear in worldgen features (found tier " + tier + " in " + id + ")");
            helper.assertTrue(cfg.minCount() >= 1 && cfg.minCount() <= cfg.maxCount(),
                    "Invalid min/max cluster count for " + id);
            if (tier <= 3) {
                helper.assertTrue(cfg.maxCount() <= 10, "Tier 1-3 cluster maxCount must be <= 10 for " + id);
            } else {
                helper.assertTrue(cfg.maxCount() <= 5, "Tier 4-5 cluster maxCount must be <= 5 for " + id);
                helper.assertTrue(!cfg.allowWildCentury(), "Tier 4-5 wild spawns must not spawn as Century for " + id);
            }
            if (tier == 5) {
                helper.assertTrue(cfg.maxCount() <= 3, "Tier 5 cluster maxCount must be <= 3 for " + id);
            }
        }
        helper.assertTrue(herbFeatureCount == 31,
                "Expected 31 Tier 1-5 worldgen herb features (30 herbs + Overworld/End Starfall split), found " + herbFeatureCount);

        // Verify cluster placement honors strict max_count=4 and non-century Tier 4 constraint inside local 3x3 patch
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
                helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR.defaultBlockState());
            }
        }
        BlockPos anchor = helper.absolutePos(new BlockPos(1, 1, 1));
        int chunkMinX = anchor.getX() & ~15;
        int chunkMinZ = anchor.getZ() & ~15;
        SpiritHerbClusterConfiguration testCfg = new SpiritHerbClusterConfiguration(
                BuiltInRegistries.BLOCK.wrapAsHolder(AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT_BLOCK.get()),
                1.0f, 2, 4, -64, 320,
                SpiritHerbClusterConfiguration.PlacementMode.SURFACE,
                SpiritHerbClusterConfiguration.CompanionFilter.NONE,
                false, false, false
        );
        int placed = AewcysAlchemyRegistries.SPIRIT_HERB_CLUSTER_FEATURE.get().placeClusterAtAnchor(
                level, level.getRandom(), chunkMinX, chunkMinZ, anchor, 4, testCfg,
                AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT_BLOCK.get());
        helper.assertTrue(placed >= 1 && placed <= 4,
                "Cluster placement must place between 1 and capped max=4 herbs, placed=" + placed);
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                var bs = helper.getBlockState(new BlockPos(x, 1, z));
                if (bs.is(AewcysAlchemyRegistries.AZURE_LOTUS_FRUIT_BLOCK.get())) {
                    helper.assertTrue(bs.getValue(SpiritHerbBlock.AGE) <= 1,
                            "Tier 4 wild herb must spawn as sprout(0) or mature(1), never century(4)");
                }
            }
        }

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void chestLootModifierRarityAndWanderingTraderFallback(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        // 1) Verify every chest drop profile sums cleanly and keeps endgame T6-7 probability at ~1.4% - 2.4%
        java.util.Set<ResourceLocation> foundT67 = new java.util.HashSet<>();
        for (var key : List.of(
                BuiltInLootTables.END_CITY_TREASURE, BuiltInLootTables.ANCIENT_CITY, BuiltInLootTables.ANCIENT_CITY_ICE_BOX,
                BuiltInLootTables.BASTION_TREASURE, BuiltInLootTables.BASTION_OTHER, BuiltInLootTables.STRONGHOLD_LIBRARY,
                BuiltInLootTables.STRONGHOLD_CORRIDOR, BuiltInLootTables.TRIAL_CHAMBERS_REWARD,
                BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS
        )) {
            SpiritHerbChestLootModifier.ChestDropProfile profile = SpiritHerbChestLootModifier.getProfile(key);
            helper.assertTrue(profile != null && profile.totalChance() <= 0.25f,
                    "Missing or excessive profile on " + key.location());
            float highTierRate = 0.0f;
            for (SpiritHerbChestLootModifier.LootSegment seg : profile.segments()) {
                for (var sup : seg.candidates()) {
                    if (sup.get() instanceof SpiritHerbItem hi && hi.getHerbBlock().getSpec().tier() >= 6) {
                        highTierRate += seg.probability() / seg.candidates().size();
                        foundT67.add(BuiltInRegistries.ITEM.getKey(hi));
                    }
                }
            }
            helper.assertTrue(highTierRate >= 0.013f && highTierRate <= 0.025f,
                    "Endgame T6-7 chest drop rate out of 1/40..1/75 target range on " + key.location() + ": " + highTierRate);
        }
        helper.assertTrue(foundT67.size() == 12,
                "All 12 Tier 6-7 herbs must be obtainable across endgame chests, found=" + foundT67.size());

        // 2) Run real NeoForge LootTable evaluation on END_CITY_TREASURE & ANCIENT_CITY & BASTION_TREASURE
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(MASTER_POS)))
                .create(LootContextParamSets.CHEST);
        int highTierHits = 0;
        int totalRolls = 3000;
        LootTable endCityTable = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.END_CITY_TREASURE);
        LootTable ancientCityTable = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.ANCIENT_CITY);
        LootTable bastionTreasureTable = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.BASTION_TREASURE);
        List<LootTable> tables = List.of(endCityTable, ancientCityTable, bastionTreasureTable);

        for (int i = 0; i < totalRolls; i++) {
            LootTable table = tables.get(i % tables.size());
            List<ItemStack> drops = table.getRandomItems(params);
            int herbsInChest = 0;
            for (ItemStack drop : drops) {
                if (drop.getItem() instanceof SpiritHerbItem hi) {
                    herbsInChest += drop.getCount();
                    helper.assertTrue(HerbMaturityData.getTier(drop) != HerbMaturityData.Tier.CENTURY,
                            "Chest drops must never drop as Century");
                    if (hi.getHerbBlock().getSpec().tier() >= 6) {
                        highTierHits++;
                    }
                }
            }
            helper.assertTrue(herbsInChest <= 1,
                    "Chest loot modifier must yield strictly AT MOST 1 herb per chest, got=" + herbsInChest);
        }
        // Across 3000 endgame rolls (~2.0% mean -> expected ~60 hits; allow broad deterministic 3-sigma+ window 25..105)
        helper.assertTrue(highTierHits >= 25 && highTierHits <= 105,
                "3000 endgame chest rolls expected ~55-65 Tier 6-7 hits (~1/50-60), got=" + highTierHits);

        // 3) Verify WanderingTrader fallback spawns ONLY T1-3 herbs at ~18% rate, strictly 1 seedling, maxUses=1
        RandomSource traderRng = RandomSource.create(20261218L);
        int traderHits = 0;
        for (int i = 0; i < 500; i++) {
            MerchantOffer offer = ExplorationAndTradeHandler.rollBonusHerbOffer(traderRng);
            if (offer != null) {
                traderHits++;
                ItemStack res = offer.getResult();
                helper.assertTrue(res.getItem() instanceof SpiritHerbItem hi
                                && hi.getHerbBlock().getSpec().tier() <= 3
                                && res.getCount() == 1
                                && offer.getMaxUses() == 1,
                        "Wandering trader fallback offer must strictly sell 1x Tier 1-3 herb with maxUses=1");
            }
        }
        helper.assertTrue(traderHits >= 60 && traderHits <= 125,
                "Wandering trader herb offer rate over 500 rolls expected ~90 (18%), got=" + traderHits);

        WanderingTrader trader = EntityType.WANDERING_TRADER.create(level);
        helper.assertTrue(trader != null, "Failed to construct WanderingTrader entity");
        trader.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(MASTER_POS)));
        level.addFreshEntity(trader);
        helper.assertTrue(trader.getPersistentData().getBoolean("aewcys_alchemy:herb_trade_rolled"),
                "WanderingTrader join event must mark herb fallback roll as processed");
        trader.discard();

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void patchouliCompendiumEntriesAndMultiblocksValid(GameTestHelper helper) {
        // 1) Orphaned alchemy_manual directory must no longer exist on classpath
        helper.assertTrue(
                AewcysAlchemyMod.class.getResource("/assets/aewcys_alchemy/patchouli_books/alchemy_manual/zh_cn/entries/herbs/azure_lotus_fruit.json") == null,
                "Orphaned alchemy_manual folder must be merged into alchemy_compendium and removed");

        var blockLookup = BuiltInRegistries.BLOCK.asLookup();
        for (String lang : List.of("zh_cn", "en_us")) {
            int count = 0;
            for (var herbHolder : AewcysAlchemyRegistries.allSpiritHerbs()) {
                count++;
                SpiritHerbItem herbItem = herbHolder.get();
                SpiritHerbBlock herbBlock = herbItem.getHerbBlock();
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(herbItem);
                String path = "/assets/aewcys_alchemy/patchouli_books/alchemy_compendium/"
                        + lang + "/entries/herbs/" + key.getPath() + ".json";

                JsonObject root;
                try (var stream = AewcysAlchemyMod.class.getResourceAsStream(path)) {
                    helper.assertTrue(stream != null, "Missing Patchouli herb entry: " + path);
                    String raw = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    root = JsonParser.parseString(raw).getAsJsonObject();
                } catch (Exception ex) {
                    throw new AssertionError("Failed reading Patchouli entry " + path, ex);
                }

                helper.assertTrue(!root.has("advancement"),
                        "Herb entry root must stay unlocked from start so players can view wild biomes in " + path);

                String expectedGate = AewcysAlchemyMod.MODID + ":herbs/" + key.getPath();
                JsonArray pages = root.getAsJsonArray("pages");
                helper.assertTrue(pages != null && pages.size() == 4,
                        "Expected 4 pages (biome_spotlight, traits, cultivation, multiblock) in " + path);

                JsonObject originPage = pages.get(0).getAsJsonObject();
                helper.assertTrue("patchouli:spotlight".equals(originPage.get("type").getAsString())
                                && !originPage.has("advancement"),
                        "Page 0 must be unlocked patchouli:spotlight in " + path);
                String originText = originPage.get("text").getAsString();
                helper.assertTrue(!originText.contains("$(l)药性") && !originText.contains("$(l)Traits")
                                && !originText.contains("寒热") && !originText.contains("Thermal"),
                        "Page 0 biome preview must not spoil detailed traits before obtain in " + path);

                JsonObject traitsPage = pages.get(1).getAsJsonObject();
                helper.assertTrue("patchouli:text".equals(traitsPage.get("type").getAsString())
                                && traitsPage.has("advancement")
                                && expectedGate.equals(traitsPage.get("advancement").getAsString()),
                        "Page 1 traits page must be advancement-gated in " + path);

                JsonObject infoPage = pages.get(2).getAsJsonObject();
                helper.assertTrue("patchouli:text".equals(infoPage.get("type").getAsString())
                                && infoPage.has("advancement")
                                && expectedGate.equals(infoPage.get("advancement").getAsString()),
                        "Page 2 cultivation page must be advancement-gated in " + path);
                String infoText = infoPage.get("text").getAsString();
                helper.assertTrue(!infoText.contains("野生分布") && !infoText.contains("炉周 4 格已燃宝鼎")
                                && infoText.length() <= ("zh_cn".equals(lang) ? 180 : 230),
                        "Page 2 text must stay concise and non-duplicated in " + path + " (len=" + infoText.length() + ")");

                JsonObject mbPage = pages.get(3).getAsJsonObject();
                helper.assertTrue("patchouli:multiblock".equals(mbPage.get("type").getAsString())
                                && mbPage.has("advancement")
                                && expectedGate.equals(mbPage.get("advancement").getAsString()),
                        "Page 3 must be advancement-gated patchouli:multiblock in " + path);
                JsonObject mb = mbPage.getAsJsonObject("multiblock");
                JsonObject mapping = mb.getAsJsonObject("mapping");
                JsonArray pattern = mb.getAsJsonArray("pattern");
                helper.assertTrue(mapping != null && pattern != null && pattern.size() >= 2,
                        "Invalid multiblock mapping/pattern in " + path);

                // Parse every BlockState in mapping through Mojang's official BlockStateParser
                java.util.Map<Character, BlockState> parsedMapping = new java.util.HashMap<>();
                for (var mapEntry : mapping.entrySet()) {
                    helper.assertTrue(mapEntry.getKey().length() == 1, "Invalid mapping char key in " + path);
                    char ch = mapEntry.getKey().charAt(0);
                    String stateStr = mapEntry.getValue().getAsString();
                    try {
                        BlockState parsed = BlockStateParser.parseForBlock(blockLookup, stateStr, true).blockState();
                        parsedMapping.put(ch, parsed);
                    } catch (Exception ex) {
                        throw new AssertionError("Invalid Patchouli multiblock state '" + stateStr + "' in " + path, ex);
                    }
                }

                // Validate exact row widths, layer uniformity, single '0' center, and floor support beneath '0'
                int layers = pattern.size();
                int expectedRows = -1;
                int expectedCols = -1;
                int centerCount = 0;
                int centerLayer = -1;
                int centerRow = -1;
                int centerCol = -1;

                for (int ly = 0; ly < layers; ly++) {
                    JsonArray rows = pattern.get(ly).getAsJsonArray();
                    if (expectedRows < 0) {
                        expectedRows = rows.size();
                    } else {
                        helper.assertTrue(rows.size() == expectedRows, "Inconsistent layer row count in " + path);
                    }
                    for (int r = 0; r < rows.size(); r++) {
                        String rowStr = rows.get(r).getAsString();
                        if (expectedCols < 0) {
                            expectedCols = rowStr.length();
                        } else {
                            helper.assertTrue(rowStr.length() == expectedCols, "Inconsistent row width in " + path);
                        }
                        for (int c = 0; c < rowStr.length(); c++) {
                            char ch = rowStr.charAt(c);
                            if (ch == ' ' || ch == '_') {
                                continue;
                            }
                            helper.assertTrue(parsedMapping.containsKey(ch),
                                    "Unmapped pattern char '" + ch + "' in " + path);
                            if (ch == '0') {
                                centerCount++;
                                centerLayer = ly;
                                centerRow = r;
                                centerCol = c;
                            }
                        }
                    }
                }

                helper.assertTrue(expectedRows == 3 && expectedCols == 3,
                        "Expected compact 3x3 multiblock footprint (got " + expectedRows + "x" + expectedCols + ") in " + path);
                helper.assertTrue(centerCount == 1, "Multiblock must have exactly one '0' center in " + path);
                helper.assertTrue(parsedMapping.get('0').is(herbBlock),
                        "Multiblock center '0' must match herb block in " + path);
                helper.assertTrue(centerLayer + 1 < layers,
                        "Multiblock herb center must stand above a floor layer in " + path);

                char floorChar = pattern.get(centerLayer + 1).getAsJsonArray().get(centerRow).getAsString().charAt(centerCol);
                BlockState floorState = parsedMapping.get(floorChar);
                helper.assertTrue(floorState != null, "Floor directly below '0' must be mapped in " + path);
                if (herbBlock.getSpec().aquatic()) {
                    helper.assertTrue(floorState.is(Blocks.WATER),
                            "Aquatic herb multiblock must rest on WATER in " + path);
                } else {
                    helper.assertTrue(floorState.is(Blocks.FARMLAND)
                                    || (herbBlock.getSpec().allowSoulSoil() && floorState.is(Blocks.SOUL_SOIL)),
                            "Terrestrial herb multiblock must rest on FARMLAND (or SOUL_SOIL where allowed) in " + path);
                }
            }
            helper.assertTrue(count == 42, "Expected 42 Patchouli herb entries for " + lang + ", verified=" + count);
        }

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void herbTastingZeroVanillaEffectsAndAntiSpoilerInspectAndShiftTooltip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item.TooltipContext ctx = Item.TooltipContext.of(level);

        // 1) Tasting herbs (cold / warm / neutral) must unlock KNOWN_HERBS with zero vanilla MobEffects
        Player taster = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack coldHerb = new ItemStack(AewcysAlchemyRegistries.FROSTJADE_ORCHID.get());
        ItemStack warmHerb = new ItemStack(AewcysAlchemyRegistries.TINDER_BLOSSOM.get());
        ItemStack neutralHerb = new ItemStack(AewcysAlchemyRegistries.DEWDROP_HERB.get());
        for (ItemStack sample : List.of(coldHerb, warmHerb, neutralHerb)) {
            NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(taster, sample, 0, sample.copy()));
        }
        helper.assertTrue(HerbIdentificationHandler.isKnownBy(taster, coldHerb)
                        && HerbIdentificationHandler.isKnownBy(taster, warmHerb)
                        && HerbIdentificationHandler.isKnownBy(taster, neutralHerb),
                "Tasting all 3 thermal herb types must unlock them in KNOWN_HERBS");
        helper.assertTrue(taster.getActiveEffects().isEmpty(),
                "Tasting herbs must NOT apply any vanilla MobEffects (got " + taster.getActiveEffects().size() + ")");

        // 2) Shift tooltip must hide century array condition while unidentified, then reveal once known
        TooltipFlag shiftFlag = new TooltipFlag() {
            @Override
            public boolean isAdvanced() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public boolean hasShiftDown() {
                return true;
            }
        };
        try {
            ClientKnownHerbsCache.clear();
            List<Component> hiddenLines = new java.util.ArrayList<>();
            AewcysAlchemyRegistries.FROSTJADE_ORCHID.get().appendHoverText(coldHerb, ctx, hiddenLines, shiftFlag);
            boolean hasLockedHint = hiddenLines.stream().anyMatch(c ->
                    c.getContents() instanceof TranslatableContents tc
                            && "tooltip.aewcys_alchemy.herb_century_array_locked".equals(tc.getKey()));
            boolean leakedCondition = hiddenLines.stream().anyMatch(c ->
                    c.getContents() instanceof TranslatableContents tc
                            && tc.getKey().startsWith("tooltip.aewcys_alchemy.century_cond."));
            helper.assertTrue(hasLockedHint && !leakedCondition,
                    "Shift tooltip on unidentified herb must hide 3x3 century array key behind lock hint");

            ResourceLocation frostId = BuiltInRegistries.ITEM.getKey(AewcysAlchemyRegistries.FROSTJADE_ORCHID.get());
            ClientKnownHerbsCache.replaceAll(List.of(frostId));
            List<Component> knownLines = new java.util.ArrayList<>();
            AewcysAlchemyRegistries.FROSTJADE_ORCHID.get().appendHoverText(coldHerb, ctx, knownLines, shiftFlag);
            boolean revealedCondition = knownLines.stream().anyMatch(c ->
                    c.getContents() instanceof TranslatableContents tc
                            && "tooltip.aewcys_alchemy.century_cond.cold_jade_array".equals(tc.getKey()));
            helper.assertTrue(revealedCondition,
                    "Shift tooltip must reveal century array condition once herb is identified");
        } finally {
            ClientKnownHerbsCache.clear();
        }

        // 3) Empty-hand inspecting planted herb hides growth multiplier until identified
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.FARMLAND.defaultBlockState());
        BlockPos herbPos = new BlockPos(1, 1, 1);
        helper.setBlock(herbPos, AewcysAlchemyRegistries.DEWDROP_HERB_BLOCK.get()
                .defaultBlockState().setValue(SpiritHerbBlock.AGE, 1));
        java.util.List<String> msgKeys = new java.util.ArrayList<>();
        Player inspector = new Player(level, helper.absolutePos(herbPos), 0.0f,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "herb_inspector")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public void displayClientMessage(Component chatComponent, boolean actionBar) {
                if (chatComponent.getContents() instanceof TranslatableContents tc) {
                    msgKeys.add(tc.getKey());
                }
            }
        };
        BlockPos absHerb = helper.absolutePos(herbPos);
        BlockHitResult herbHit = new BlockHitResult(Vec3.atCenterOf(absHerb), Direction.UP, absHerb, false);
        helper.getBlockState(herbPos).useWithoutItem(level, inspector, herbHit);
        helper.assertTrue(msgKeys.size() == 1 && "message.aewcys_alchemy.herb_inspect_unidentified".equals(msgKeys.get(0)),
                "Unidentified empty-hand herb inspect must hide multiplier (got " + msgKeys + ")");

        ResourceLocation dewId = BuiltInRegistries.ITEM.getKey(AewcysAlchemyRegistries.DEWDROP_HERB.get());
        inspector.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(),
                inspector.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get()).withAdded(dewId));
        helper.getBlockState(herbPos).useWithoutItem(level, inspector, herbHit);
        helper.assertTrue(msgKeys.size() == 2 && "message.aewcys_alchemy.herb_inspect_growing".equals(msgKeys.get(1)),
                "Identified empty-hand herb inspect must reveal exact multiplier (got " + msgKeys + ")");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 120)
    public static void updateTagPrivacyCreativeStandardStackingAndWeatherRecovery(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AlchemyFurnaceBlockEntity furnace = setupCauldron(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        // 1) Brew Standard (purity ~51..54 -> quantized 60) Vitality Pill in Bagua cauldron
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        simulatePlayerUse(helper, player, MASTER_POS.north(), frontWindowHit(helper));
        shiftInsert(helper, player, AewcysAlchemyRegistries.DEWDROP_HERB.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.IRONBONE_VINE.get(), 1);
        meltMainsToAux(helper, furnace, player);
        // Dewdrop(0) + Ironbone(+8) + Ordinary(+6) + NectarMoss(0) + ClearheartBamboo(-8) = +6 WARM (-15) -> ~54 (STANDARD)
        shiftInsert(helper, player, AewcysAlchemyRegistries.NECTAR_MOSS.get(), 1);
        shiftInsert(helper, player, AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT.get(), 1);
        toggleSeal(helper, player);
        BlockPos masterAbs = helper.absolutePos(MASTER_POS);
        int safety = 0;
        while (furnace.getOutputs().isEmpty() && safety++ < 260) {
            AlchemyFurnaceBlockEntity.serverTick(level, masterAbs, helper.getBlockState(MASTER_POS), furnace);
        }
        helper.assertTrue(furnace.getOutputs().size() == 1, "Vitality pill must finish condensing");
        ItemStack brewedPill = furnace.getOutputs().get(0);
        PillQualityData brewedQuality = brewedPill.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        helper.assertTrue(brewedPill.is(AewcysAlchemyRegistries.VITALITY_PILL.get())
                        && brewedQuality != null
                        && brewedQuality.qualityTier() == PillQualityData.QualityTier.STANDARD,
                "Brewed Vitality pill must be STANDARD (60) (got " + brewedPill + " / " + brewedQuality + ")");

        // Verify network getUpdateTag omits last-brew recipe ingredients & operator UUID, while full save keeps them
        net.minecraft.nbt.CompoundTag clientTag = furnace.getUpdateTag(level.registryAccess());
        helper.assertTrue(!clientTag.contains("LastBrewIngredientIds")
                        && !clientTag.contains("LastBrewRecipeId")
                        && !clientTag.contains("LastBrewResultId")
                        && !clientTag.contains("LastOperator"),
                "Client BlockEntity update tag must NOT leak server-only lastBrew recipe ingredients or operator UUID");
        net.minecraft.nbt.CompoundTag diskTag = furnace.saveWithoutMetadata(level.registryAccess());
        helper.assertTrue(diskTag.contains("LastBrewIngredientIds") && diskTag.contains("LastBrewRecipeId"),
                "Disk persistence saveWithoutMetadata must still retain lastBrew snapshot for plaque inscription");

        // 2) Creative Tab functional pills must carry STANDARD (60) quality and stack with brewed STANDARD pills
        var tab = AewcysAlchemyRegistries.AEWCYS_ALCHEMY_TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                level.enabledFeatures(), true, level.registryAccess()));
        int standardCount = 0;
        ItemStack creativeVitality = ItemStack.EMPTY;
        ItemStack creativeCharred = ItemStack.EMPTY;
        for (ItemStack display : tab.getDisplayItems()) {
            if (display.getItem() instanceof PillItem pi) {
                if (pi.getPillKind() == PillItem.PillKind.CHARRED) {
                    creativeCharred = display;
                    helper.assertTrue(display.get(AewcysAlchemyRegistries.PILL_QUALITY.get()) == null,
                            "Creative Charred Pill must omit PILL_QUALITY to stack with brewed charred pills");
                } else {
                    standardCount++;
                    PillQualityData q = display.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
                    helper.assertTrue(q != null && PillQualityData.DEFAULT.equals(q),
                            "Creative functional pill " + pi + " must carry STANDARD (60) PILL_QUALITY");
                    if (pi.getPillKind() == PillItem.PillKind.VITALITY) {
                        creativeVitality = display;
                    }
                }
            }
        }
        helper.assertTrue(standardCount == 83 && !creativeCharred.isEmpty() && !creativeVitality.isEmpty(),
                "Creative tab must hold 83 Standard functional pills + 1 Charred pill (got " + standardCount + ")");
        helper.assertTrue(ItemStack.isSameItemSameComponents(creativeVitality, brewedPill),
                "Creative Vitality Pill must stack identically with brewed STANDARD Vitality Pill");
        helper.assertTrue(ItemStack.isSameItemSameComponents(creativeCharred, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get())),
                "Creative Charred Pill must stack identically with brewed Charred Pill");

        // 3) TribulationWeatherManager SavedData persistence + orphan storm recovery after simulated restart
        TribulationWeatherManager.clearForBatchSetup(level);
        level.setWeatherParameters(12000, 0, false, false);
        BlockPos fakeCauldronPos = helper.absolutePos(MASTER_POS);
        TribulationWeatherManager.reportStormDemand(level, fakeCauldronPos, TribulationWeatherManager.StormDemand.THUNDER);
        helper.assertTrue(level.getLevelData().isRaining() && level.getLevelData().isThundering(),
                "Storm demand must immediately activate world rain & thunder");

        // Simulate server restart: drop in-memory manager maps while SavedData persists on disk, then trigger LevelLoad + 42 ticks
        TribulationWeatherManager.onLevelUnload(new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
        TribulationWeatherManager.onLevelLoad(new net.neoforged.neoforge.event.level.LevelEvent.Load(level));
        for (int t = 0; t < 45; t++) {
            TribulationWeatherManager.onLevelTick(new net.neoforged.neoforge.event.tick.LevelTickEvent.Post(() -> true, level));
        }
        helper.assertTrue(!level.getLevelData().isRaining() && !level.getLevelData().isThundering(),
                "Persisted storm SavedData must cleanly restore pre-storm clear weather after server restart without active cauldrons");

        // 4) Tier 6/7 top-up trait scale defaults to highest consumed multiplier while main effects keep differential delta
        ResourceLocation saintId = BuiltInRegistries.ITEM.getKey(AewcysAlchemyRegistries.CHAOS_SAINT_BODY_PILL.get());
        PillUsageData usageSeq = PillUsageData.EMPTY;
        var d1 = usageSeq.recordConsumption(saintId, 2, 4.20f);
        usageSeq = d1.updated();
        var d2 = usageSeq.recordConsumption(saintId, 2, 1.00f);
        usageSeq = d2.updated();
        helper.assertTrue(Math.abs(usageSeq.maxMultiplierFor(saintId) - 4.20f) < 0.001f
                        && Math.abs(usageSeq.minMultiplierFor(saintId) - 1.00f) < 0.001f,
                "PillUsageData must retain [1.00, 4.20] bounds cleanly");
        var topUp = usageSeq.recordConsumption(saintId, 2, 2.40f);
        float expectedDelta = (2.40f - 1.00f) / 2.40f;
        float resolvedTrait = topUp.updated().resolveTraitScale(saintId, 2.40f);
        helper.assertTrue(topUp.allowed() && topUp.toppedUp()
                        && Math.abs(topUp.effectiveScaleRatio() - expectedDelta) < 0.005f
                        && Math.abs(resolvedTrait - 4.20f) < 0.001f,
                "Top-up replacement must apply differential main delta while preserving highest consumed multiplier (4.20f) for Tier 6/7 resonance trait (got trait=" + resolvedTrait + ")");

        helper.succeed();
    }
}
