package com.aewcys.immortality.gametest;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.CultivationEvents;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.SpiritStoneData;
import com.aewcys.immortality.api.SpiritStoneGrade;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.item.SpiritStoneItem;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Automated GameTests verifying dual start modes, Spirit Testing Orb, 1000-point Spirit Roots,
 * world-time aging & forced reincarnation, tiered breakthroughs, and Nirvana Shield.
 */
@GameTestHolder(AewcysImmortalityMod.MODID)
@PrefixGameTestTemplate(false)
public class ImmortalityGameTests {
    private static ServerPlayer makeTestPlayer(GameTestHelper helper, String name) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(
                level.getServer(),
                level,
                new GameProfile(UUID.nameUUIDFromBytes(("test_" + name).getBytes()), name),
                ClientInformation.createDefault()
        );
        player.connection = new ServerGamePacketListenerImpl(
                level.getServer(),
                new Connection(PacketFlow.SERVERBOUND),
                player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)
        );
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2.0, 1.5)));
        CultivationLogic.ensureInitializedOnJoin(player);
        return player;
    }

    @GameTest(template = "empty3x3x3")
    public static void trueCultivationModeAndSpiritTestingOrb(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "orb_tester");
        CultivationLogic.selectTrueCultivationMode(player);

        PlayerCultivationData before = CultivationAPI.getData(player);
        helper.assertTrue(before.startMode() == StartMode.TRUE_CULTIVATION, "StartMode should be TRUE_CULTIVATION");
        helper.assertFalse(before.rootTested(), "Roots must be hidden before Spirit Testing Orb");
        helper.assertFalse(before.canCultivate(), "Cannot cultivate before testing roots");
        helper.assertTrue(before.maxLifespanYears() >= 75 && before.maxLifespanYears() <= 105,
                "Initial lifespan must be 75..105, got " + before.maxLifespanYears());

        // Attempt XP gain before testing -> blocked
        CultivationAPI.addCultivationXp(player, 80.0, false);
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() == 0.0, "Untested mortal must not gain XP");

        // Use Spirit Testing Orb -> locks root immediately, starts ritual, delivers 《引气诀》 cleanly on Act 3 flush
        ItemStack orb = new ItemStack(AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, orb);
        orb.getItem().finishUsingItem(orb, helper.getLevel(), player);
        CultivationLogic.flushPendingOrbAnnouncement(player);

        // Orb must grant 1x starter 《引气诀》 manual (NOT auto-learned or auto-equipped)
        PlayerCultivationData after = CultivationAPI.getData(player);
        helper.assertTrue(after.rootTested(), "Spirit Testing Orb must mark rootTested=true");
        helper.assertTrue(after.canCultivate(), "Player can cultivate after testing roots");
        helper.assertFalse(after.hasEquippedMainGongfa(), "Testing orb must not auto-equip starter Gongfa");
        boolean gotStarterBook = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var gd = com.aewcys.immortality.api.GongfaDefinition.fromStack(player.getInventory().getItem(i));
            if (gd != null && com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID.equals(gd.id())) {
                gotStarterBook = true;
                break;
            }
        }
        helper.assertTrue(gotStarterBook, "Spirit Testing Orb must grant starter 《引气诀》 book");
        int sum = after.spiritRoots().stream().mapToInt(Integer::intValue).sum();
        helper.assertTrue(sum == 1000, "Normalized Spirit Root weights must sum to 1000, got " + sum);

        // Air meditation without Putuan must be auto-cleared and grant 0 XP
        var p = after.progression();
        CultivationLogic.saveAndSync(player, after.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                true, p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
        player.tickCount = 20;
        CultivationLogic.tickPlayer(player);
        helper.assertFalse(CultivationAPI.getData(player).meditating(),
                "Meditating flag without sitting on a Putuan must be cleared");
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() == 0.0,
                "Player must not gain meditation XP without sitting on a Putuan");

        // Place Putuan and sit BEFORE learning/equipping 《引气诀》 -> enters meditation seat, 0 XP
        BlockPos absPos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(absPos, AewcysImmortalityRegistries.PUTUAN_BLOCK.get().defaultBlockState());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        helper.getLevel().getBlockState(absPos).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertTrue(player.getVehicle() instanceof PutuanSeatEntity, "Right-clicking Putuan must seat player");
        helper.assertTrue(CultivationAPI.getData(player).meditating(), "Sitting on Putuan must start meditation");
        player.tickCount = 40;
        CultivationLogic.tickPlayer(player);
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() == 0.0,
                "Sitting on Putuan WITHOUT an equipped Gongfa must grant 0 XP");
        CultivationAPI.addCultivationXp(player, 50.0, true);
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() == 0.0,
                "Pill XP WITHOUT an equipped Gongfa must be rejected");

        // Learn and equip 《引气诀》 -> meditation now grants pre-Qi XP
        ItemStack yinqiBook = com.aewcys.immortality.api.GongfaDefinition.createBookStack(
                com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
        player.setItemInHand(InteractionHand.MAIN_HAND, yinqiBook);
        yinqiBook.getItem().finishUsingItem(yinqiBook, helper.getLevel(), player);
        helper.assertTrue(yinqiBook.isEmpty(), "Learning 《引气诀》 must consume 1 book copy");
        helper.assertTrue(CultivationAPI.getData(player).hasLearnedGongfa(
                com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID), "Must record learned 《引气诀》");
        helper.assertFalse(CultivationAPI.getData(player).hasEquippedMainGongfa(),
                "Learning book must not auto-equip before player chooses it");
        // Duplicate copy is preserved cleanly without waste
        ItemStack dupBook = com.aewcys.immortality.api.GongfaDefinition.createBookStack(
                com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
        dupBook.getItem().finishUsingItem(dupBook, helper.getLevel(), player);
        helper.assertTrue(dupBook.getCount() == 1, "Duplicate learned book must not be consumed");

        helper.assertTrue(CultivationLogic.equipMainGongfa(player,
                com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID), "Equipping learned 《引气诀》 must succeed");
        player.tickCount = 60;
        CultivationLogic.tickPlayer(player);
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() > 0.0,
                "Tested mortal sitting on Putuan WITH equipped 《引气诀》 must gain pre-Qi XP");

        // Dismounting / standing up must end meditation immediately
        player.stopRiding();
        player.tickCount = 61;
        CultivationLogic.tickPlayer(player);
        helper.assertFalse(CultivationAPI.getData(player).meditating(),
                "Leaving Putuan must end meditation");

        // Reincarnation must clear learned & equipped Gongfa
        CultivationLogic.triggerReincarnation(player, false);
        PlayerCultivationData reborn = CultivationAPI.getData(player);
        helper.assertFalse(reborn.hasLearnedGongfa(com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID),
                "Reincarnation must clear learned Gongfa");
        helper.assertFalse(reborn.hasEquippedMainGongfa(),
                "Reincarnation must clear equipped main Gongfa");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void spiritRootBoostAndPurifyNormalization(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "root_booster");
        CultivationLogic.selectNormalMode(player, new int[]{260, 240, 210, 170, 120}, 100);

        PlayerCultivationData init = CultivationAPI.getData(player);
        helper.assertTrue(init.rootClassification().grade() == BodyElement.RootGrade.FIVE_MUDDLED,
                "All 5 roots >= 100 should classify as FIVE_MUDDLED");

        // Boost Metal (0) by +450 and purify weakest root
        CultivationAPI.boostSpiritRoot(player, BodyElement.METAL.index(), 450);
        CultivationAPI.purifySpiritRoots(player, 160);

        PlayerCultivationData after = CultivationAPI.getData(player);
        int sum = after.spiritRoots().stream().mapToInt(Integer::intValue).sum();
        helper.assertTrue(sum == 1000, "Spirit Root sum must remain 1000, got " + sum);
        helper.assertTrue(after.spiritRoots().get(0) > 450, "Metal root weight should dominate after boost + purify");
        helper.assertTrue(after.spiritRoots().get(4) == 0, "Weakest Earth root should be purified to 0");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void lifespanAgingAndForcedReincarnation(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "reincarnator");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 115);
        CultivationAPI.debugSetRealm(player, CultivationRealm.FOUNDATION, 1);

        int maxYears = CultivationAPI.getData(player).maxLifespanYears();
        CultivationAPI.debugSetAgeYears(player, maxYears - 1);
        helper.assertTrue(CultivationAPI.getData(player).ageYears() == maxYears - 1, "Age set to 1 year before limit");

        AtomicBoolean eventFired = new AtomicBoolean(false);
        AtomicInteger reincarnatedRealmPrev = new AtomicInteger(-1);
        NeoForge.EVENT_BUS.addListener((CultivationEvents.ReincarnationEvent ev) -> {
            if (ev.getPlayer() == player) {
                eventFired.set(true);
                reincarnatedRealmPrev.set(ev.getPreviousRealm().level());
            }
        });

        // Advance world time by 1 year (12000 ticks = 0.5 MC game day) and tick player
        CultivationLogic.addWorldTimeTicks(player, AewcysImmortalityConfig.ticksPerYear());
        CultivationLogic.tickPlayer(player);

        PlayerCultivationData reborn = CultivationAPI.getData(player);
        helper.assertTrue(eventFired.get(), "ReincarnationEvent must fire when lifespan expires");
        helper.assertTrue(reincarnatedRealmPrev.get() == CultivationRealm.FOUNDATION.level(),
                "ReincarnationEvent should report previous realm FOUNDATION");
        helper.assertTrue(reborn.realm() == CultivationRealm.MORTAL, "Realm must reset to MORTAL on forced reincarnation");
        helper.assertTrue(reborn.startMode() == StartMode.UNDECIDED, "StartMode must reset to UNDECIDED on reincarnation");
        helper.assertTrue(reborn.reincarnationCount() == 1, "Reincarnation count must increment to 1");
        helper.assertTrue(reborn.maxLifespanYears() >= 75 && reborn.maxLifespanYears() <= 105,
                "Reborn initial lifespan must be 75..105, got " + reborn.maxLifespanYears());
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void tieredBreakthroughAndHeavenDaoFoundation(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "breakthrough_tester");
        CultivationLogic.selectNormalMode(player, new int[]{200, 200, 200, 200, 200}, 125);
        CultivationLogic.learnGongfa(player, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
        CultivationLogic.equipMainGongfa(player, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID);
        helper.assertTrue(CultivationAPI.getData(player).rootClassification().primordial(),
                "200x5 must classify as hidden Primordial Harmony Dao Root");

        // Mortal -> Qi Refining
        CultivationAPI.addCultivationXp(player, 100.0, true);
        CultivationAPI.applyBreakthroughPillBoost(player, 1, 1.90f);
        var out1 = CultivationAPI.attemptBreakthrough(player);
        helper.assertTrue(out1.succeeded() && out1.newRealm() == CultivationRealm.QI_REFINING,
                "Breakthrough into Qi Refining must succeed with boost");

        // Fill Qi Refining to Peak and take a 2.40x Foundation Pill + high stability -> Heaven Dao Foundation
        CultivationAPI.addCultivationXp(player, 2000.0, true);
        CultivationAPI.addFoundationStability(player, 35.0f);
        CultivationAPI.applyBreakthroughPillBoost(player, 2, 2.40f);
        var out2 = CultivationAPI.attemptBreakthrough(player);
        helper.assertTrue(out2.succeeded() && out2.newRealm() == CultivationRealm.FOUNDATION,
                "Breakthrough into Foundation must succeed");
        helper.assertTrue(out2.foundationGrade() == FoundationGrade.HEAVEN_DAO,
                "High stability + 2.40x Foundation Pill must yield HEAVEN_DAO foundation");
        helper.assertTrue(CultivationAPI.getMaxSpiritEnergy(player) > CultivationRealm.FOUNDATION.baseMaxSpiritEnergy(),
                "Heaven Dao Foundation must boost Max Spirit Energy attribute");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void immortalNirvanaShieldSavesLifeOnce(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "nirvana_tester");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 110);
        CultivationAPI.debugSetRealm(player, CultivationRealm.IMMORTAL, 0);
        CultivationAPI.grantHeavenImmortalTrait(player, 7, 2.0f);

        helper.assertTrue(CultivationAPI.getData(player).lifecycle().hasNirvanaShield(),
                "Tier 7 trait must grant Nirvana Shield");

        player.hurt(helper.getLevel().damageSources().genericKill(), player.getMaxHealth() + 1000.0f);
        helper.assertTrue(player.isAlive(), "Nirvana Shield must prevent lethal death once");
        helper.assertFalse(CultivationAPI.getData(player).lifecycle().hasNirvanaShield(),
                "Nirvana Shield must be consumed after saving life");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void progressiveFlightAndLoadoutSwordSupport(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "flight_tester");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 110);

        // Foundation without sword -> locked
        CultivationAPI.debugSetRealm(player, CultivationRealm.FOUNDATION, 0);
        FlightHandler.tickServer(player);
        helper.assertFalse(player.getAbilities().mayfly, "Foundation player without sword must not fly");

        // Holding a vanilla sword in hand -> Sword Flight unlocked
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        FlightHandler.tickServer(player);
        helper.assertTrue(player.getAbilities().mayfly, "Foundation player holding a vanilla sword must be able to fly");
        helper.assertTrue(FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player)).swordFlight(),
                "Held vanilla sword must enable Sword Flight");

        // Empty hand + vanilla sword inside Loadout Slot 0 -> still flies at vanilla creative speed, NO Escape-Light!
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(),
                CultivationLoadoutData.EMPTY.withSlot(CultivationLoadoutData.SLOT_SWORD, new ItemStack(Items.DIAMOND_SWORD)));
        FlightHandler.tickServer(player);
        helper.assertTrue(player.getAbilities().mayfly, "Foundation player with sword in Loadout Slot 0 must fly");
        var foundElig = FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player));
        helper.assertTrue(Math.abs(foundElig.baseBps() - 10.8f) < 0.05f,
                "Foundation sword flight must match vanilla creative speed 10.8 b/s, got " + foundElig.baseBps());
        helper.assertTrue(foundElig.escapeBps() == 0.0f, "Foundation must disable Escape-Light speed");
        player.getAbilities().flying = true;
        FlightHandler.toggleEscapeLight(player);
        FlightHandler.tickServer(player);
        helper.assertFalse(FlightHandler.isEscapeLightActive(player), "Foundation must never enter Escape-Light");

        // Clear sword -> Golden Core bare-handed flight gated strictly by Spirit Energy, NO Escape-Light until Nascent Soul
        player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), CultivationLoadoutData.EMPTY);
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        FlightHandler.tickServer(player);
        var coreElig = FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player));
        helper.assertTrue(player.getAbilities().mayfly && !coreElig.limitedDuration() && coreElig.escapeBps() == 0.0f,
                "Golden Core bare-handed flight must enable mayfly with Escape-Light locked until Nascent Soul");

        player.getAbilities().flying = true;
        FlightHandler.startEscapeLight(player);
        for (int i = 0; i < FlightHandler.ESCAPE_CHARGE_TICKS + 1; i++) {
            FlightHandler.tickServer(player);
        }
        helper.assertFalse(FlightHandler.isEscapeLightActive(player), "Golden Core must NEVER enter Escape-Light");
        double startSpirit = CultivationAPI.getData(player).spiritEnergy();
        for (int i = 0; i < 10; i++) {
            FlightHandler.tickServer(player);
        }
        helper.assertTrue(CultivationAPI.getData(player).spiritEnergy() < startSpirit - 10.0,
                "Bare-handed Golden Core flying must consume fixed Spirit Energy every 0.5s");

        // Nascent Soul / Dao Harmony / Immortal -> progressively higher Escape-Light tiers
        CultivationAPI.debugSetRealm(player, CultivationRealm.NASCENT_SOUL, 0);
        FlightHandler.tickServer(player);
        var soulElig = FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player));
        helper.assertTrue(player.getAbilities().mayfly && !soulElig.limitedDuration() && soulElig.escapeBps() >= 480.0f,
                "Nascent Soul+ must grant unlimited flight with Escape-Light >= 480");

        CultivationAPI.debugSetRealm(player, CultivationRealm.IMMORTAL, 0);
        var immortalElig = FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player));
        helper.assertTrue(immortalElig.escapeBps() >= 1100.0f && FlightHandler.clampMaxBptSpeed(immortalElig.escapeBps()) >= 55.0f,
                "Immortal Escape-Light must reach 1100 b/s without old 640 b/s clamp");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void tuningScaleBoundsAndEffectiveFlightSpeeds(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "tuning_tester");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 120);
        CultivationAPI.debugSetRealm(player, CultivationRealm.NASCENT_SOUL, 0);

        PlayerCultivationData baseData = CultivationAPI.getData(player);
        CultivationLogic.saveAndSync(player, baseData.withTuning(new PlayerCultivationData.TuningState(0.001f, 0.01f, 0.0f, 2.0f)));

        PlayerCultivationData updated = CultivationAPI.getData(player);
        helper.assertTrue(Math.abs(updated.tuning().cruiseFlightScale() - 0.01f) < 0.001f, "Cruise scale clamps cleanly to 0.01");
        helper.assertTrue(Math.abs(updated.tuning().escapeFlightScale() - 0.01f) < 0.001f, "Escape scale supports 0.01 minimum");
        helper.assertTrue(Math.abs(updated.tuning().attackPowerScale() - 0.01f) < 0.001f, "Reserved attack scale clamps cleanly to 0.01");
        helper.assertTrue(Math.abs(updated.tuning().miningSpeedScale() - 1.00f) < 0.001f, "Reserved mining scale clamps cleanly to 1.00");
        helper.assertTrue(Math.abs(FlightHandler.getEffectiveBaseBps(updated) - 1.2f) < 0.05f, "1% Nascent Soul cruise must be 1.2 b/s");
        helper.assertTrue(Math.abs(FlightHandler.getEffectiveEscapeBps(updated) - 4.8f) < 0.05f, "1% Nascent Soul Escape-Light must be 4.8 b/s");
        helper.assertTrue(Math.abs(PlayerCultivationData.TuningState.stepScale10Pct(0.10f, -1) - 0.01f) < 0.001f, "Stepping down from 10% lands on 1%");
        helper.assertTrue(Math.abs(PlayerCultivationData.TuningState.stepScale10Pct(0.01f, 1) - 0.10f) < 0.001f, "Stepping up from 1% lands on 10%");
        helper.assertTrue(FlightHandler.clampMaxBptSpeed(1.2f) < 0.07f, "Low-end flight speed floor must allow 1% cruise");

        // Foundation ignores high tuning scale and locks strictly to vanilla creative speed
        CultivationAPI.debugSetRealm(player, CultivationRealm.FOUNDATION, 0);
        PlayerCultivationData foundData = CultivationAPI.getData(player);
        helper.assertTrue(Math.abs(FlightHandler.getEffectiveBaseBps(foundData) - 10.8f) < 0.05f,
                "Foundation cruise must stay locked at 10.8 b/s regardless of tuning scale");
        helper.assertTrue(FlightHandler.getEffectiveEscapeBps(foundData) == 0.0f,
                "Foundation escape speed must stay 0 b/s regardless of tuning scale");

        // Flying cultivator Entity#setPosRaw across far ungenerated chunk must NOT blockingly generate ChunkStatus.FULL
        CultivationAPI.debugSetRealm(player, CultivationRealm.IMMORTAL, 0);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.setOnGround(false);
        int farX = 32000;
        int farZ = 32000;
        player.setPosRaw(farX + 0.5, 220.0, farZ + 0.5);
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(farX >> 4, farZ >> 4) == null,
                "Airborne Entity#setPosRaw must not synchronously block-generate far chunk");

        // Decelerating / stopping flight over far ungenerated chunks must keep non-blocking grace & engage 3x3 focus
        int landingX = 64000;
        int landingZ = 64000;
        player.setPos(landingX + 0.5, 180.0, landingZ + 0.5);
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(landingX >> 4, landingZ >> 4) == null,
                "Airborne Entity#setPos before startEscapeLight must not synchronously block-generate landing origin chunk");
        FlightHandler.startEscapeLight(player);
        FlightHandler.startEscapeLight(player); // idempotent start must stay active, never toggle OFF
        for (int i = 0; i < FlightHandler.ESCAPE_CHARGE_TICKS + 1; i++) {
            FlightHandler.tickServer(player);
        }
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(landingX >> 4, landingZ >> 4) == null,
                "Escape-Light charging/tickServer over ungenerated chunks must not synchronously block-generate origin chunk");
        helper.assertTrue(FlightHandler.isEscapeLightActive(player),
                "Idempotent startEscapeLight must enter active Escape-Light without accidental toggle-off");
        helper.assertTrue(FlightHandler.shouldSkipChunkMove(player),
                "Active Escape-Light must skip mid-flight ChunkMap#move");

        // Fast Entity#move with fallDistance > 0 over ungenerated chunks must never block-generate via Level#clip
        player.fallDistance = 12.0f;
        player.move(net.minecraft.world.entity.MoverType.PLAYER, new net.minecraft.world.phys.Vec3(32.0, -8.0, 32.0));
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(landingX >> 4, landingZ >> 4) == null,
                "Airborne Entity#move across ungenerated chunks must not synchronously block-generate origin chunk");
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow((landingX + 32) >> 4, (landingZ + 32) >> 4) == null,
                "Airborne Entity#move across ungenerated chunks must not synchronously block-generate destination chunk");

        FlightHandler.forceExitEscapeLight(player);
        helper.assertTrue(FlightHandler.isLanding3x3Focus(player),
                "Stopping Escape-Light over ungenerated chunks must enter 3x3 landing priority focus");

        // Even after turning off creative/spirit flight mid-air above an ungenerated chunk, Entity#getInBlockState must stay non-blocking
        int farUnloadedX = 64400;
        int farUnloadedZ = 64400;
        player.getAbilities().flying = false;
        player.setOnGround(false);
        player.setPosRaw(farUnloadedX + 0.5, 180.0, farUnloadedZ + 0.5);
        helper.assertTrue(FlightHandler.shouldNonBlockEntitySetPos(player),
                "Landing focus / unloaded air state must keep Entity chunk access non-blocking after flight toggle off");
        helper.assertTrue(FlightHandler.isFlightPhysicsGraceActive(player),
                "Post-flight landing settle must keep Survival anti-rubberband grace active");
        helper.assertTrue(player.getInBlockState().isAir(),
                "Non-blocking Entity#getInBlockState above unloaded chunk must safely return AIR");
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(farUnloadedX >> 4, farUnloadedZ >> 4) == null,
                "Non-blocking Entity#getInBlockState must not synchronously force-generate unloaded chunk");

        FlightHandler.onPlayerDimensionOrRespawn(player);
        helper.assertFalse(FlightHandler.isLanding3x3Focus(player),
                "Dimension change or respawn must cleanly clear 3x3 landing focus and ticket");
        FlightHandler.onPlayerLoggedOut(player);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void daoMindsetInsightSpellAndTuningApis(GameTestHelper helper) {
        ServerPlayer player = makeTestPlayer(helper, "dao_api_tester");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 120);
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);

        // 1) Permanent spirit cap, insight, elemental affinity, toxicity zeroing, tribulation ward, Hongmeng physique
        double spiritCapBefore = CultivationAPI.getMaxSpiritEnergy(player);
        CultivationAPI.addPermanentMaxSpirit(player, 320.0);
        helper.assertTrue(CultivationAPI.getMaxSpiritEnergy(player) >= spiritCapBefore + 319.9,
                "addPermanentMaxSpirit must increase MAX_SPIRIT_ENERGY attribute");

        double insightBefore = CultivationAPI.getInsight(player);
        CultivationAPI.addInsight(player, 8);
        CultivationAPI.applyTimedInsightBuff(player, 6, 400);
        helper.assertTrue(Math.abs((CultivationAPI.getInsight(player) - insightBefore) - 14.0) < 0.05,
                "Permanent + timed insight must reflect live in INSIGHT attribute");

        CultivationAPI.boostElementAffinity(player, BodyElement.METAL.index(), 30);
        helper.assertTrue(CultivationAPI.getElementAffinity(player, 0) == 30,
                "Metal affinity must boost to 30%");

        CultivationAPI.addToxicity(player, 42.0f);
        helper.assertTrue(CultivationAPI.getData(player).pillToxicity() > 10.0f, "Toxicity should accumulate");
        CultivationAPI.clearAllToxicity(player);
        helper.assertTrue(CultivationAPI.getData(player).pillToxicity() == 0.0f,
                "clearAllToxicity must reset pillToxicity to 0");

        double tribBefore = player.getAttributeValue(AewcysImmortalityRegistries.TRIBULATION_MITIGATION);
        CultivationAPI.applyTribulationWardBuff(player, 0.45f, 600);
        double tribAfter = player.getAttributeValue(AewcysImmortalityRegistries.TRIBULATION_MITIGATION);
        helper.assertTrue(tribAfter - tribBefore >= 0.44,
                "applyTribulationWardBuff must increase TRIBULATION_MITIGATION attribute");

        // Personal lightning strikes must be reduced by player's TRIBULATION_MITIGATION attribute (0.45 ward -> <= 5.5 from 10.0)
        var lightningContainer = new net.neoforged.neoforge.common.damagesource.DamageContainer(
                helper.getLevel().damageSources().lightningBolt(), 10.0f);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(player, lightningContainer));
        float afterMitigation = lightningContainer.getNewDamage();
        helper.assertTrue(afterMitigation > 0.0f && afterMitigation < 5.6f,
                "Personal Tribulation Ward must mitigate lightning damage on the player (remaining=" + afterMitigation + ")");

        // 2) Mindset bounds, neutral convergence & optimal lock
        CultivationAPI.adjustMindset(player, 40.0f);
        helper.assertTrue(CultivationAPI.getMindset(player) >= 89.0f, "adjustMindset should push mindset upward");
        CultivationAPI.convergeMindsetTowardNeutral(player, 25.0f, 15.0f);
        helper.assertTrue(CultivationAPI.getData(player).isMindsetOptimal(),
                "convergeMindsetTowardNeutral should pull extreme mindset back into 40..65 neutral band");
        CultivationAPI.lockMindsetOptimal(player, 1200);
        CultivationAPI.adjustMindset(player, 50.0f);
        helper.assertTrue(CultivationAPI.getMindset(player) <= 65.0f,
                "Locked mindset must resist spikes above 65");

        // 3) Hongmeng Physique & Absorption Shield
        CultivationAPI.unlockHongmengPhysique(player);
        CultivationAPI.grantAbsorptionShield(player, 10.0f, 200);
        helper.assertTrue(CultivationAPI.getData(player).hongmengPhysique(), "unlockHongmengPhysique must set flag");
        helper.assertTrue(player.getAbsorptionAmount() >= 9.9f, "grantAbsorptionShield must grant non-potion shield");

        // 4) Spell casting bus + SpellCastPreEvent / SpellCastPostEvent + Loadout slots 1..3 + LoadoutChangedEvent
        AtomicBoolean preFired = new AtomicBoolean(false);
        AtomicBoolean postFired = new AtomicBoolean(false);
        AtomicBoolean loadoutChanged = new AtomicBoolean(false);
        net.minecraft.resources.ResourceLocation testSpell =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test_spells", "azure_sword_qi");
        NeoForge.EVENT_BUS.addListener((CultivationEvents.SpellCastPreEvent ev) -> {
            if (ev.getPlayer() == player && ev.getSpellId().equals(testSpell)) {
                preFired.set(true);
                ev.setPowerMultiplier(ev.getPowerMultiplier() * 1.5f);
            }
        });
        NeoForge.EVENT_BUS.addListener((CultivationEvents.SpellCastPostEvent ev) -> {
            if (ev.getPlayer() == player && ev.getSpellId().equals(testSpell)) {
                postFired.set(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((CultivationEvents.LoadoutChangedEvent ev) -> {
            if (ev.getPlayer() == player && ev.getSlotIndex() == CultivationLoadoutData.SLOT_TECHNIQUE) {
                loadoutChanged.set(true);
            }
        });

        double spBefore = CultivationAPI.getData(player).spiritEnergy();
        double castPow = CultivationAPI.tryCastSpellSimple(player, testSpell.toString(), BodyElement.METAL.index(), 50.0, 10.0f);
        helper.assertTrue(preFired.get() && postFired.get() && castPow > 15.0,
                "tryCastSpellSimple must fire pre/post events and compute scaled spell power (got " + castPow + ")");
        helper.assertTrue(Math.abs((spBefore - CultivationAPI.getData(player).spiritEnergy()) - 50.0) < 0.05,
                "Successful spell cast must consume spirit energy cleanly");

        helper.assertTrue(CultivationAPI.setLoadoutSlot(player, CultivationLoadoutData.SLOT_TECHNIQUE, new ItemStack(Items.BOOK)),
                "Technique slot must accept technique scroll/book items");
        helper.assertTrue(loadoutChanged.get()
                        && CultivationAPI.getLoadoutSlot(player, CultivationLoadoutData.SLOT_TECHNIQUE).is(Items.BOOK),
                "LoadoutChangedEvent must fire and persist technique slot");

        // 5) Attack & Mining Tuning Scales apply live
        double atk100 = CultivationAPI.getEffectiveAttackMultiplier(player);
        float mine100 = CultivationAPI.getEffectiveMiningSpeedMultiplier(player);
        CultivationLogic.saveAndSync(player, CultivationAPI.getData(player).withTuning(
                CultivationAPI.getData(player).tuning().withAttackPowerScale(0.01f).withMiningSpeedScale(0.01f)));
        double atk01 = CultivationAPI.getEffectiveAttackMultiplier(player);
        float mine01 = CultivationAPI.getEffectiveMiningSpeedMultiplier(player);
        helper.assertTrue(atk100 > atk01 && mine100 > mine01,
                "100% tuning must yield stronger melee/mining multipliers than 1% tuning");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void putuanCraftAndSeatMeditation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        // 1) Verify 6 wheat crafting recipe yields 1 straw_putuan
        CraftingInput recipeInput = CraftingInput.of(3, 2, java.util.List.of(
                new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT),
                new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT)
        ));
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, recipeInput, level);
        helper.assertTrue(match.isPresent(), "Six wheat crafting recipe for straw_putuan must exist");
        ItemStack crafted = match.get().value().assemble(recipeInput, level.registryAccess());
        helper.assertTrue(crafted.is(AewcysImmortalityRegistries.PUTUAN_ITEM.get()) && crafted.getCount() == 1,
                "Crafting 6 wheat must yield 1 straw_putuan");

        // 2) Verify Qi Refining cultivator gains XP & 2.5x Qi regen only when seated, and block removal cleans seat
        ServerPlayer player = makeTestPlayer(helper, "putuan_sitter");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 110);
        CultivationLogic.learnGongfa(player, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
        CultivationLogic.equipMainGongfa(player, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID);
        CultivationAPI.debugSetRealm(player, CultivationRealm.QI_REFINING, 0);
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());

        BlockPos absPos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(absPos, AewcysImmortalityRegistries.PUTUAN_BLOCK.get().defaultBlockState());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        level.getBlockState(absPos).useWithoutItem(level, player, hit);

        helper.assertTrue(player.getVehicle() instanceof PutuanSeatEntity, "Player must mount PutuanSeatEntity");
        helper.assertTrue(CultivationAPI.getData(player).meditating(), "Cultivator must enter meditation on Putuan");

        player.tickCount = 20;
        CultivationLogic.tickPlayer(player);
        double xpSeated = CultivationAPI.getData(player).cultivationXp();
        double qiSeated = CultivationAPI.getData(player).spiritEnergy();
        helper.assertTrue(xpSeated > 0.0 && qiSeated > 0.0,
                "Cultivator seated on Putuan must gain XP (" + xpSeated + ") and Qi (" + qiSeated + ")");

        // Removing the Putuan block must eject passenger, discard seat entity, and halt meditation
        level.setBlockAndUpdate(absPos, Blocks.AIR.defaultBlockState());
        player.tickCount = 21;
        CultivationLogic.tickPlayer(player);
        helper.assertFalse(player.isPassenger(), "Breaking Putuan must unmount player");
        helper.assertFalse(CultivationAPI.getData(player).meditating(), "Breaking Putuan must stop meditation");
        helper.assertTrue(level.getEntitiesOfClass(PutuanSeatEntity.class, new AABB(absPos)).isEmpty(),
                "Breaking Putuan must discard PutuanSeatEntity");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void spiritStonesAbsorptionAndConversions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = makeTestPlayer(helper, "spirit_stone_tester");

        // 1) Mortal cannot absorb Spirit Stones
        ItemStack lowStack = new ItemStack(AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, lowStack);
        var mortalRes = lowStack.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertFalse(mortalRes.getResult().consumesAction(), "Mortal must not be able to absorb Spirit Stones");

        // 2) Full Qi cultivator also cannot waste a stone
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 110);
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        CultivationAPI.restoreSpiritEnergy(player, CultivationLogic.getMaxSpiritEnergy(player));
        var fullRes = lowStack.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertFalse(fullRes.getResult().consumesAction(), "Full-spirit cultivator must not waste a Spirit Stone");

        // 3) Stack-of-2 partial absorption splits out 1 partial stone cleanly & records remainingSpirit + uses (5 -> 4)
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
        ItemStack midPair = new ItemStack(AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, midPair);
        var midUse = midPair.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(midUse.getResult().consumesAction() && player.isUsingItem(), "Should start absorbing MID Spirit Stone");
        for (int i = 0; i < 10 && player.isUsingItem(); i++) {
            midPair.onUseTick(level, player, SpiritStoneItem.USE_DURATION_TICKS - i);
        }
        player.releaseUsingItem();

        double absorbedMid = CultivationAPI.getData(player).spiritEnergy();
        helper.assertTrue(absorbedMid > 30.0 && CultivationAPI.getData(player).pillToxicity() == 0.0f,
                "Absorbing MID Spirit Stone must restore spirit without adding toxicity (got " + absorbedMid + ")");
        helper.assertTrue(player.getMainHandItem().getCount() == 1
                        && !player.getMainHandItem().has(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get()),
                "Untouched duplicate should remain cleanly stacked in hand");

        ItemStack partialMid = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack invStack = player.getInventory().getItem(slot);
            if (invStack.is(AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get())
                    && invStack.has(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get())) {
                partialMid = invStack;
                break;
            }
        }
        helper.assertFalse(partialMid.isEmpty(), "Partial MID stone must be returned to inventory");
        SpiritStoneData partialMidData = SpiritStoneData.fromStack(partialMid, SpiritStoneGrade.MID);
        helper.assertTrue(partialMidData.remainingUses() == 4
                        && partialMidData.remainingSpirit() < SpiritStoneGrade.MID.maxSpirit()
                        && partialMid.getMaxStackSize() == 1
                        && partialMid.isBarVisible(),
                "Partial MID stone must retain leftover capacity, 4/5 uses, maxStackSize=1, and bar visible");

        // 4) 5-use limit breaks HIGH stone after 5 separate partial holds even with leftover spirit capacity
        ItemStack highStone = new ItemStack(AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, highStone);
        for (int hold = 1; hold <= 5; hold++) {
            CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
            var r = highStone.use(level, player, InteractionHand.MAIN_HAND);
            helper.assertTrue(r.getResult().consumesAction(), "Hold #" + hold + " must start cleanly");
            for (int t = 0; t < 6 && player.isUsingItem(); t++) {
                highStone.onUseTick(level, player, SpiritStoneItem.USE_DURATION_TICKS - t);
            }
            player.releaseUsingItem();
            if (hold < 5) {
                helper.assertFalse(highStone.isEmpty(), "HIGH stone must remain after use #" + hold);
                helper.assertTrue(SpiritStoneData.fromStack(highStone, SpiritStoneGrade.HIGH).remainingUses() == 5 - hold,
                        "Remaining uses after hold #" + hold + " must be " + (5 - hold));
            } else {
                helper.assertTrue(player.getMainHandItem().isEmpty(),
                        "HIGH stone must shatter/dissipate on reaching 5-use cap even with capacity remaining");
            }
        }

        // 5) Full-capacity drain via real ServerPlayer.doTick() consumes LOW stone (exact 40.0 Qi + expected 20-tick passive regen)
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
        ItemStack lowDrain = new ItemStack(AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, lowDrain);
        lowDrain.use(level, player, InteractionHand.MAIN_HAND);
        double expectedPassive = 0.0;
        double regenPerSec = player.getAttributeValue(AewcysImmortalityRegistries.SPIRIT_REGEN);
        for (int t = 0; t < 60 && player.isUsingItem(); t++) {
            player.doTick();
            if (player.tickCount % 20 == 0) {
                expectedPassive += regenPerSec;
            }
        }
        double totalAfterDrain = CultivationAPI.getData(player).spiritEnergy();
        helper.assertTrue(Math.abs(totalAfterDrain - (40.0 + expectedPassive)) < 0.1,
                "Full LOW stone drain via doTick() must restore 40.0 Qi + passive " + expectedPassive + " (got " + totalAfterDrain + ")");
        helper.assertTrue(player.getMainHandItem().isEmpty(),
                "Fully drained LOW stone must disappear cleanly");

        // 5b) Counterexample regression: F-swap between two same-grade stones must deduct the active Stone A, NOT swapped-in Stone B
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
        ItemStack stoneA = new ItemStack(AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), 1);
        ItemStack stoneB = new ItemStack(AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, stoneA);
        player.setItemInHand(InteractionHand.OFF_HAND, stoneB);
        stoneA.use(level, player, InteractionHand.MAIN_HAND);
        for (int t = 0; t < 8; t++) {
            player.doTick();
        }
        // Replicate ServerGamePacketListenerImpl SWAP_ITEM_WITH_OFFHAND ordering: swap hands BEFORE stopUsingItem()
        player.setItemInHand(InteractionHand.OFF_HAND, stoneA);
        player.setItemInHand(InteractionHand.MAIN_HAND, stoneB);
        player.stopUsingItem();
        helper.assertTrue(!stoneB.has(AewcysImmortalityRegistries.SPIRIT_STONE_DATA.get()),
                "Swapped-in untouched Stone B must NOT be mutated on F-swap");
        SpiritStoneData stoneAData = SpiritStoneData.fromStack(stoneA, SpiritStoneGrade.MID);
        helper.assertTrue(stoneAData.remainingUses() == 4 && stoneAData.remainingSpirit() < SpiritStoneGrade.MID.maxSpirit(),
                "Original Stone A now in OFF_HAND must have 4/5 uses and reduced spirit");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        // 5c) Counterexample regression: Death mid-absorption must commit uses BEFORE loot drops
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
        ItemStack deathStone = new ItemStack(AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE.get(), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, deathStone);
        deathStone.use(level, player, InteractionHand.MAIN_HAND);
        for (int t = 0; t < 8; t++) {
            player.doTick();
        }
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                player, level.damageSources().generic()));
        SpiritStoneData postDeathData = SpiritStoneData.fromStack(deathStone, SpiritStoneGrade.SUPREME);
        helper.assertFalse(player.isUsingItem(), "Death must stop active Spirit Stone channeling");
        helper.assertTrue(postDeathData.remainingUses() == 4
                        && postDeathData.remainingSpirit() < SpiritStoneGrade.SUPREME.maxSpirit(),
                "Death mid-absorption must deduct 1 use and absorbed spirit before loot drops");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 6) Verify all 6 conversion recipes (9<->1) accept pristine stones and reject partially-used stones
        verifyStoneMergeRecipe(helper, level,
                AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), partialMid);
        verifyStoneSplitRecipe(helper, level,
                AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(), partialMid);
        verifyStoneMergeRecipe(helper, level,
                AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(), partialMid);
        verifyStoneSplitRecipe(helper, level,
                AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), null);
        verifyStoneMergeRecipe(helper, level,
                AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE.get(), null);
        verifyStoneSplitRecipe(helper, level,
                AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE.get(),
                AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(), null);

        helper.succeed();
    }

    private static void verifyStoneMergeRecipe(GameTestHelper helper, ServerLevel level,
                                               net.minecraft.world.item.Item inputItem,
                                               net.minecraft.world.item.Item expectedOut,
                                               ItemStack badPartialSample) {
        var grid = new java.util.ArrayList<ItemStack>(9);
        for (int i = 0; i < 9; i++) {
            grid.add(new ItemStack(inputItem));
        }
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(match.isPresent(), "9-into-1 recipe must exist for " + inputItem);
        ItemStack out = match.get().value().assemble(input, level.registryAccess());
        helper.assertTrue(out.is(expectedOut) && out.getCount() == 1,
                "9 pristine stones must craft into 1 " + expectedOut);

        if (badPartialSample != null && badPartialSample.is(inputItem)) {
            grid.set(4, badPartialSample.copy());
            CraftingInput impure = CraftingInput.of(3, 3, grid);
            var blocked = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, impure, level);
            helper.assertFalse(blocked.isPresent(),
                    "Partially-used stone must NOT be craftable in 9-into-1 merge recipe");
        }
    }

    private static void verifyStoneSplitRecipe(GameTestHelper helper, ServerLevel level,
                                               net.minecraft.world.item.Item inputItem,
                                               net.minecraft.world.item.Item expectedOut,
                                               ItemStack badPartialSample) {
        CraftingInput input = CraftingInput.of(1, 1, java.util.List.of(new ItemStack(inputItem)));
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(match.isPresent(), "1-into-9 split recipe must exist for " + inputItem);
        ItemStack out = match.get().value().assemble(input, level.registryAccess());
        helper.assertTrue(out.is(expectedOut) && out.getCount() == 9,
                "1 pristine stone must split into 9 " + expectedOut);

        if (badPartialSample != null && badPartialSample.is(inputItem)) {
            CraftingInput impure = CraftingInput.of(1, 1, java.util.List.of(badPartialSample.copy()));
            var blocked = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, impure, level);
            helper.assertFalse(blocked.isPresent(),
                    "Partially-used stone must NOT be split into 9 pristine stones");
        }
    }

    @GameTest(template = "empty3x3x3")
    public static void criticalHardFixesRegression(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = makeTestPlayer(helper, "hardfix_tester");
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 115);

        // 1) NaN / negative / overflow guards
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        double spStart = CultivationAPI.getData(player).spiritEnergy();
        helper.assertFalse(CultivationAPI.consumeSpiritEnergy(player, -50.0), "Negative spirit consume must fail");
        helper.assertFalse(CultivationAPI.consumeSpiritEnergy(player, Double.NaN), "NaN spirit consume must fail");
        CultivationAPI.restoreSpiritEnergy(player, Double.NaN);
        CultivationAPI.addCultivationXp(player, Double.NaN, false);
        CultivationAPI.addToxicity(player, Float.NaN);
        PlayerCultivationData afterNan = CultivationAPI.getData(player);
        helper.assertTrue(Math.abs(afterNan.spiritEnergy() - spStart) < 0.01
                        && Double.isFinite(afterNan.cultivationXp())
                        && Float.isFinite(afterNan.pillToxicity()),
                "NaN/negative API inputs must never corrupt player cultivation state");
        PlayerCultivationData.TuningState cleanTuning = new PlayerCultivationData.TuningState(
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN);
        helper.assertTrue(cleanTuning.cruiseFlightScale() == 1.0f && cleanTuning.escapeFlightScale() == 1.0f
                        && cleanTuning.attackPowerScale() == 1.0f && cleanTuning.miningSpeedScale() == 1.0f,
                "Non-finite TuningState must fall back to safe default 1.0f");
        int[] overflowNorm = BodyElement.normalize1000(new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0, 0});
        int overflowSum = overflowNorm[0] + overflowNorm[1] + overflowNorm[2] + overflowNorm[3] + overflowNorm[4];
        helper.assertTrue(overflowSum == 1000 && overflowNorm[0] == 500 && overflowNorm[1] == 500,
                "Large root values must normalize without int overflow");

        // 2) Tier-1 breakthrough pill must NOT grant Heaven Dao Foundation (target=2)
        CultivationAPI.debugSetRealm(player, CultivationRealm.QI_REFINING, 3);
        PlayerCultivationData qiPeak = CultivationAPI.getData(player);
        CultivationLogic.saveAndSync(player, qiPeak.withProgression(new PlayerCultivationData.ProgressionState(
                CultivationRealm.QI_REFINING, 3, CultivationRealm.QI_REFINING.xpRequiredForSubStage(3),
                CultivationLogic.getMaxSpiritEnergy(player), 100.0f,
                FoundationGrade.NONE, 0, 0.0f, 0.0f, 100.0f, false, true, true)));
        CultivationAPI.applyBreakthroughPillBoost(player, 1, 4.0f);
        var fOut = CultivationAPI.attemptBreakthrough(player);
        helper.assertTrue(fOut.succeeded() && fOut.newRealm() == CultivationRealm.FOUNDATION,
                "Breakthrough with 100% pity must succeed");
        helper.assertTrue(fOut.foundationGrade() != FoundationGrade.HEAVEN_DAO,
                "Tier-1 pill must NOT qualify for Heaven Dao Foundation");

        // 3) Defensive loadout get() copy + live menu backing (no snapshot dupe) + reincarnation ejection
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        helper.assertTrue(CultivationAPI.setLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD, sword),
                "Foundation+ must allow equipping sword");
        ItemStack gotCopy = CultivationAPI.getLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD);
        gotCopy.setCount(0);
        helper.assertFalse(CultivationAPI.getLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD).isEmpty(),
                "Mutating returned loadout stack must not corrupt internal loadout");
        var menu = new com.aewcys.immortality.menu.CultivationMenu(1, player.getInventory(), player);
        helper.assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND_SWORD), "Menu slot 0 must show live sword");
        CultivationAPI.setLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD, ItemStack.EMPTY);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(),
                "Clearing live loadout must immediately reflect empty in open CultivationMenu (no dupe snapshot)");
        CultivationAPI.setLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD, new ItemStack(Items.DIAMOND_SWORD));
        CultivationLogic.triggerReincarnation(player, false);
        helper.assertTrue(CultivationAPI.getLoadoutSlot(player, CultivationLoadoutData.SLOT_SWORD).isEmpty(),
                "Reincarnation must clear Cultivation Loadout");
        helper.assertTrue(player.getInventory().contains(new ItemStack(Items.DIAMOND_SWORD)),
                "Reincarnation must eject equipped sword back to inventory");

        // 4) Flight hard fixes: grounded start blocked, 0-spirit Realm 3 blocked, Golden Core exhaustion hysteresis
        CultivationLogic.selectNormalMode(player, new int[]{820, 45, 45, 45, 45}, 115);
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        player.getAbilities().flying = false;
        FlightHandler.startEscapeLight(player);
        helper.assertFalse(FlightHandler.isEscapeLightActive(player), "Grounded startEscapeLight must be ignored");

        player.getAbilities().flying = true;
        helper.assertFalse(FlightHandler.isHighSpeedAuthorized(player),
                "Idle Golden Core normal flying (115 b/s) must not bypass anti-cheat unconditionally");
        // Exhaust Nascent Soul Spirit Energy to 0 -> verify fixed scroll drain scaling, Qi-cap duration gain & 10% relaunch threshold
        CultivationAPI.debugSetRealm(player, CultivationRealm.NASCENT_SOUL, 0);
        CultivationAPI.restoreSpiritEnergy(player, CultivationLogic.getMaxSpiritEnergy(player));
        double maxSoulSp = CultivationLogic.getMaxSpiritEnergy(player);
        double costFull = FlightHandler.getFlightSpiritCostPerSec(CultivationAPI.getData(player), true, false);
        CultivationLogic.saveAndSync(player, CultivationAPI.getData(player).withTuning(
                CultivationAPI.getData(player).tuning().withEscapeFlightScale(0.20f)));
        double cost20 = FlightHandler.getFlightSpiritCostPerSec(CultivationAPI.getData(player), true, false);
        helper.assertTrue(Math.abs(costFull - 175.0) < 0.01 && cost20 < costFull
                        && cost20 > FlightHandler.getFlightCruiseCostPerSec(4),
                "Nascent Soul Escape-Light fixed drain must scale 55..175/s with scroll throttle (20%=" + cost20 + ", 100%=" + costFull + ")");
        // Higher max Qi (via Qi Sea points) must NOT increase fixed drain -> genuinely extends flight duration!
        var moreQiStats = CultivationAPI.getData(player).stats().addPoints(15)
                .allocate(PlayerCultivationData.StatsState.STAT_QI_SEA, 15);
        CultivationLogic.saveAndSync(player, CultivationAPI.getData(player).withStats(moreQiStats));
        helper.assertTrue(CultivationLogic.getMaxSpiritEnergy(player) > maxSoulSp * 1.5
                        && Math.abs(FlightHandler.getFlightSpiritCostPerSec(CultivationAPI.getData(player), false, false) - 55.0) < 0.01,
                "Raising max Spirit Energy via Qi Sea must keep fixed drain rate unchanged so flight lasts longer");
        maxSoulSp = CultivationLogic.getMaxSpiritEnergy(player);

        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy() - 1.5);
        for (int i = 0; i < 12; i++) {
            FlightHandler.tickServer(player);
        }
        helper.assertTrue(FlightHandler.isSpiritExhausted(player) && !player.getAbilities().mayfly,
                "Draining Spirit Energy while flying must exhaust flight and disable mayfly");
        // Restoring below 10% must keep flight locked; >= 10% unlocks re-launch cleanly
        CultivationAPI.restoreSpiritEnergy(player, maxSoulSp * 0.05);
        FlightHandler.tickServer(player);
        helper.assertTrue(FlightHandler.isSpiritExhausted(player) && !player.getAbilities().mayfly,
                "Recovering below 10% max spirit must keep flight locked");
        CultivationAPI.restoreSpiritEnergy(player, maxSoulSp * 0.07);
        FlightHandler.tickServer(player);
        helper.assertTrue(!FlightHandler.isSpiritExhausted(player) && player.getAbilities().mayfly,
                "Recovering >= 10% max spirit must unlock flight again");

        // Drain spirit to 0 -> Realm 3 survival flight eligibility must disable
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        CultivationAPI.consumeSpiritEnergy(player, CultivationAPI.getData(player).spiritEnergy());
        helper.assertFalse(FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player)).canFly(),
                "Zero-spirit Survival Golden Core cultivator must not fly freely");

        // 5) Spectator mode must completely suppress cultivation flight & clear active Escape-Light
        CultivationAPI.debugSetRealm(player, CultivationRealm.NASCENT_SOUL, 0);
        CultivationAPI.restoreSpiritEnergy(player, CultivationLogic.getMaxSpiritEnergy(player));
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        FlightHandler.startEscapeLight(player);
        for (int i = 0; i < FlightHandler.ESCAPE_CHARGE_TICKS + 1; i++) {
            FlightHandler.tickServer(player);
        }
        helper.assertTrue(FlightHandler.isEscapeLightActive(player), "Precondition: Escape-Light active before Spectator switch");
        player.setGameMode(GameType.SPECTATOR);
        FlightHandler.tickServer(player);
        helper.assertFalse(FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player)).canFly(),
                "Spectator must disable cultivation flight eligibility");
        helper.assertFalse(FlightHandler.isEscapeLightActive(player),
                "Switching to Spectator must clear active Escape-Light");
        helper.assertFalse(FlightHandler.shouldSkipChunkMove(player),
                "Spectator must not suppress chunk loading via Escape-Light skip");
        helper.assertFalse(FlightHandler.isHighSpeedAuthorized(player),
                "Spectator must not hold Escape-Light high-speed authorization");
        FlightHandler.startEscapeLight(player);
        helper.assertFalse(FlightHandler.isEscapeLightActive(player),
                "Spectator must ignore startEscapeLight");

        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void spiritStoneOresLootAndWorldgen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer miner = makeTestPlayer(helper, "ore_miner");
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var enchants = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var silkTouch = enchants.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH);
        var fortune = enchants.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);

        ItemStack woodPick = new ItemStack(Items.WOODEN_PICKAXE);
        ItemStack stonePick = new ItemStack(Items.STONE_PICKAXE);
        ItemStack ironPick = new ItemStack(Items.IRON_PICKAXE);
        ItemStack plainPick = new ItemStack(Items.DIAMOND_PICKAXE);
        ItemStack silkPick = new ItemStack(Items.DIAMOND_PICKAXE);
        silkPick.enchant(silkTouch, 1);
        ItemStack fortune1Pick = new ItemStack(Items.DIAMOND_PICKAXE);
        fortune1Pick.enchant(fortune, 1);
        ItemStack fortune2Pick = new ItemStack(Items.DIAMOND_PICKAXE);
        fortune2Pick.enchant(fortune, 2);
        ItemStack fortune3Pick = new ItemStack(Items.DIAMOND_PICKAXE);
        fortune3Pick.enchant(fortune, 3);

        var spiritOreTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "spirit_stone_ores"));
        var spiritOreItemTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "spirit_stone_ores"));
        var cOresBlockTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores"));
        var cOresItemTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores"));
        var cStoneOreBlockTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/stone"));
        var cStoneOreItemTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/stone"));
        var cDeepOreBlockTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/deepslate"));
        var cDeepOreItemTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/deepslate"));

        record OreCheck(net.minecraft.world.level.block.Block block,
                        net.minecraft.world.item.Item dropItem,
                        int expectedLight,
                        net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tierTag,
                        int maxFortune3,
                        boolean deepslate) {}

        var checks = java.util.List.of(
                new OreCheck(AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(), 0,
                        net.minecraft.tags.BlockTags.NEEDS_STONE_TOOL, 4, false),
                new OreCheck(AewcysImmortalityRegistries.DEEPSLATE_LOW_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE.get(), 0,
                        net.minecraft.tags.BlockTags.NEEDS_STONE_TOOL, 4, true),
                new OreCheck(AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), 0,
                        net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL, 3, false),
                new OreCheck(AewcysImmortalityRegistries.DEEPSLATE_MID_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE.get(), 0,
                        net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL, 3, true),
                new OreCheck(AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(), 5,
                        net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL, 2, false),
                new OreCheck(AewcysImmortalityRegistries.DEEPSLATE_HIGH_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE.get(), 5,
                        net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL, 2, true),
                new OreCheck(AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE.get(), 9,
                        net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL, 2, false),
                new OreCheck(AewcysImmortalityRegistries.DEEPSLATE_SUPREME_GRADE_SPIRIT_STONE_ORE.get(),
                        AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE.get(), 9,
                        net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL, 2, true)
        );

        double lowF3Sum = 0.0;
        double midF3Sum = 0.0;
        double highF3Sum = 0.0;
        double supF3Sum = 0.0;

        for (OreCheck c : checks) {
            var state = c.block.defaultBlockState();
            ItemStack oreItem = new ItemStack(c.block.asItem());
            helper.assertTrue(state.getLightEmission(level, origin) == c.expectedLight,
                    "Unexpected light level for " + c.block);
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE),
                    "Ore must be mineable with pickaxe: " + c.block);
            helper.assertTrue(state.is(c.tierTag),
                    "Ore must carry expected tool tier tag: " + c.block);
            helper.assertTrue(state.is(spiritOreTag) && oreItem.is(spiritOreItemTag),
                    "Ore block & item must be in #aewcys_immortality:spirit_stone_ores: " + c.block);
            helper.assertTrue(state.is(cOresBlockTag) && oreItem.is(cOresItemTag),
                    "Ore block & item must be in common tag #c:ores: " + c.block);
            if (c.deepslate) {
                helper.assertTrue(state.is(cDeepOreBlockTag) && oreItem.is(cDeepOreItemTag),
                        "Deepslate ore must be in #c:ores_in_ground/deepslate: " + c.block);
            } else {
                helper.assertTrue(state.is(cStoneOreBlockTag) && oreItem.is(cStoneOreItemTag),
                        "Stone ore must be in #c:ores_in_ground/stone: " + c.block);
            }

            // Wrong-tool drop gating via exact ServerPlayer#hasCorrectToolForDrops
            miner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertFalse(miner.hasCorrectToolForDrops(state), "Bare hand must not harvest " + c.block);
            miner.setItemInHand(InteractionHand.MAIN_HAND, woodPick);
            helper.assertFalse(miner.hasCorrectToolForDrops(state), "Wooden pickaxe must not harvest " + c.block);
            miner.setItemInHand(InteractionHand.MAIN_HAND, stonePick);
            boolean expectStoneOk = c.tierTag == net.minecraft.tags.BlockTags.NEEDS_STONE_TOOL;
            helper.assertTrue(miner.hasCorrectToolForDrops(state) == expectStoneOk,
                    "Stone pickaxe gate mismatch for " + c.block);
            miner.setItemInHand(InteractionHand.MAIN_HAND, ironPick);
            boolean expectIronOk = c.tierTag != net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL;
            helper.assertTrue(miner.hasCorrectToolForDrops(state) == expectIronOk,
                    "Iron pickaxe gate mismatch for " + c.block);
            miner.setItemInHand(InteractionHand.MAIN_HAND, plainPick);
            helper.assertTrue(miner.hasCorrectToolForDrops(state), "Diamond pickaxe must harvest " + c.block);

            // Plain pickaxe -> exact 1 fresh stackable Spirit Stone
            var plainDrops = state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, plainPick));
            int plainTotal = plainDrops.stream().filter(s -> s.is(c.dropItem) && s.getComponentsPatch().isEmpty())
                    .mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(plainDrops.size() == 1 && plainTotal == 1,
                    "Plain mining must yield exactly 1 pristine stone for " + c.block + " (got " + plainDrops + ")");

            // Explosion drops (no tool, radius 4.0) -> 0 or 1 pristine stone, decays stochastically, never leaks bonus pool
            int expDropped = 0;
            int expLost = 0;
            for (int r = 0; r < 100; r++) {
                var eDrops = state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 4.0f));
                int count = eDrops.stream().filter(s -> s.is(c.dropItem) && s.getComponentsPatch().isEmpty())
                        .mapToInt(ItemStack::getCount).sum();
                helper.assertTrue(count == 0 || count == 1,
                        "Explosion drop must be 0 or 1 pristine stone for " + c.block + ", got " + count);
                if (count == 1) expDropped++;
                else expLost++;
            }
            helper.assertTrue(expDropped > 0 && expLost > 0,
                    "Explosion decay should both drop some and destroy some for " + c.block
                            + " (dropped=" + expDropped + ", lost=" + expLost + ")");

            // Silk Touch -> exact 1 self ore block (no extra bonus pool leak!)
            var silkDrops = state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, silkPick));
            int silkSelf = silkDrops.stream().filter(s -> s.is(c.block.asItem()))
                    .mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(silkDrops.size() == 1 && silkSelf == 1,
                    "Silk Touch must yield exactly 1 ore block for " + c.block + " (got " + silkDrops + ")");

            // Smelting & Blasting recipes -> 1 pristine matching Spirit Stone
            var cookInput = new net.minecraft.world.item.crafting.SingleRecipeInput(oreItem);
            var smeltMatch = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, cookInput, level);
            helper.assertTrue(smeltMatch.isPresent(), "Missing smelting recipe for " + c.block);
            ItemStack smeltOut = smeltMatch.get().value().assemble(cookInput, level.registryAccess());
            helper.assertTrue(smeltOut.is(c.dropItem) && smeltOut.getCount() == 1 && smeltOut.getComponentsPatch().isEmpty(),
                    "Smelting " + c.block + " must yield 1 pristine " + c.dropItem);

            var blastMatch = level.getRecipeManager().getRecipeFor(RecipeType.BLASTING, cookInput, level);
            helper.assertTrue(blastMatch.isPresent(), "Missing blasting recipe for " + c.block);
            ItemStack blastOut = blastMatch.get().value().assemble(cookInput, level.registryAccess());
            helper.assertTrue(blastOut.is(c.dropItem) && blastOut.getCount() == 1 && blastOut.getComponentsPatch().isEmpty(),
                    "Blasting " + c.block + " must yield 1 pristine " + c.dropItem);

            // Fortune I, II, III bounds checks (120 rolls for F3, 60 rolls for F1/F2)
            for (var fPick : java.util.List.of(fortune1Pick, fortune2Pick)) {
                for (int r = 0; r < 60; r++) {
                    var fDrops = state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, fPick));
                    int count = fDrops.stream().filter(s -> s.is(c.dropItem) && s.getComponentsPatch().isEmpty())
                            .mapToInt(ItemStack::getCount).sum();
                    helper.assertTrue(count >= 1 && count <= c.maxFortune3,
                            "Fortune I/II drop out of bounds for " + c.block + ": " + count);
                }
            }
            int totalF3 = 0;
            int maxSeen = 0;
            for (int r = 0; r < 400; r++) {
                var fDrops = state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, fortune3Pick));
                int count = fDrops.stream().filter(s -> s.is(c.dropItem) && s.getComponentsPatch().isEmpty())
                        .mapToInt(ItemStack::getCount).sum();
                helper.assertTrue(count >= 1 && count <= c.maxFortune3,
                        "Fortune III drop out of bounds [1.." + c.maxFortune3 + "] for " + c.block + ": " + count);
                totalF3 += count;
                maxSeen = Math.max(maxSeen, count);
            }
            helper.assertTrue(maxSeen >= 2, "Fortune III should grant bonus drops on " + c.block);
            if (c.block == AewcysImmortalityRegistries.LOW_GRADE_SPIRIT_STONE_ORE.get()) lowF3Sum = totalF3;
            if (c.block == AewcysImmortalityRegistries.MID_GRADE_SPIRIT_STONE_ORE.get()) midF3Sum = totalF3;
            if (c.block == AewcysImmortalityRegistries.HIGH_GRADE_SPIRIT_STONE_ORE.get()) highF3Sum = totalF3;
            if (c.block == AewcysImmortalityRegistries.SUPREME_GRADE_SPIRIT_STONE_ORE.get()) supF3Sum = totalF3;
        }
        helper.assertTrue(lowF3Sum > midF3Sum && midF3Sum > highF3Sum && highF3Sum > supF3Sum,
                "Fortune III average must strictly taper LOW > MID > HIGH > SUP (low=" + lowF3Sum
                        + ", mid=" + midF3Sum + ", high=" + highF3Sum + ", sup=" + supF3Sum + ")");

        // Verify all 4 configured features & 5 placed features resolve cleanly AND are actually injected into Overworld biomes
        var cfgReg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        var placedReg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        var biomeReg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        for (String id : java.util.List.of("ore_low_spirit_stone", "ore_mid_spirit_stone",
                "ore_high_spirit_stone", "ore_supreme_spirit_stone")) {
            var rl = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, id);
            helper.assertTrue(cfgReg.containsKey(rl), "Missing configured_feature: " + rl);
        }
        var expectedPlacedIds = java.util.List.of("ore_low_spirit_stone", "ore_mid_spirit_stone",
                "ore_high_spirit_stone", "ore_supreme_spirit_stone_deep", "ore_supreme_spirit_stone_mountain");
        for (String id : expectedPlacedIds) {
            var rl = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, id);
            helper.assertTrue(placedReg.containsKey(rl), "Missing placed_feature: " + rl);
        }
        var undergroundOresIdx = net.minecraft.world.level.levelgen.GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
        for (var biomeKey : java.util.List.of(
                net.minecraft.world.level.biome.Biomes.PLAINS,
                net.minecraft.world.level.biome.Biomes.DEEP_DARK,
                net.minecraft.world.level.biome.Biomes.JAGGED_PEAKS)) {
            var biome = biomeReg.getOrThrow(biomeKey);
            var stepFeatures = biome.getGenerationSettings().features().get(undergroundOresIdx);
            var injectedKeys = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
            stepFeatures.forEach(holder -> holder.unwrapKey().ifPresent(k -> injectedKeys.add(k.location())));
            for (String id : expectedPlacedIds) {
                var rl = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, id);
                helper.assertTrue(injectedKeys.contains(rl),
                        "Biome modifier failed to inject " + rl + " into " + biomeKey.location());
            }
        }

        // Verify custom SpiritStoneOreVeinFeature strictly honors 1..5 (high buried), air-exposure discard, & 1..2 (supreme)
        var veinFeature = AewcysImmortalityRegistries.SPIRIT_STONE_ORE_VEIN.get();
        var highCfg = (com.aewcys.immortality.worldgen.SpiritStoneOreVeinFeature.Config) cfgReg.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "ore_high_spirit_stone")).config();
        var supCfg = (com.aewcys.immortality.worldgen.SpiritStoneOreVeinFeature.Config) cfgReg.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "ore_supreme_spirit_stone")).config();
        helper.assertTrue(highCfg.discardChanceOnAirExposure() == 0.0f,
                "High-grade ore vein must disable air-exposure discard (only supreme hides from air)");
        helper.assertTrue(supCfg.discardChanceOnAirExposure() > 0.0f,
                "Supreme-grade ore vein must enable air-exposure discard check");

        // Solid 7x7x7 stone buffer -> buried center vein must always be 1..5 blocks
        BlockPos stoneBase = new BlockPos((origin.getX() & ~15) + 8, origin.getY() + 10, (origin.getZ() & ~15) + 8);
        for (int trial = 0; trial < 20; trial++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        level.setBlock(stoneBase.offset(dx, dy, dz), Blocks.STONE.defaultBlockState(), 2);
                    }
                }
            }
            int placedHigh = veinFeature.placeVein(level, level.getRandom(), stoneBase, highCfg);
            helper.assertTrue(placedHigh >= 1 && placedHigh <= 5,
                    "Buried high-grade ore vein must place 1..5 connected blocks, got " + placedHigh);
        }
        // Single exposed stone block surrounded by air with discardChance = 1.0f -> MUST discard (0 placed)
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setBlock(stoneBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(stoneBase, Blocks.STONE.defaultBlockState(), 2);
        var alwaysDiscardCfg = new com.aewcys.immortality.worldgen.SpiritStoneOreVeinFeature.Config(
                highCfg.targetStates(), 1, 5, true, 1.0f);
        helper.assertTrue(veinFeature.placeVein(level, level.getRandom(), stoneBase, alwaysDiscardCfg) == 0,
                "Exposed stone with discardChance=1.0f must discard ore placement");

        for (int trial = 0; trial < 20; trial++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        level.setBlock(stoneBase.offset(dx, dy, dz), Blocks.DEEPSLATE.defaultBlockState(), 2);
                    }
                }
            }
            int placedSup = veinFeature.placeVein(level, level.getRandom(), stoneBase, supCfg);
            helper.assertTrue(placedSup >= 1 && placedSup <= 2,
                    "Supreme-grade ore vein must place 1..2 connected blocks, got " + placedSup);
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setBlock(stoneBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3")
    public static void fiveStatsRealHealthSuppressionAndWorldRules(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Reset persisted Overworld SavedData in case a previous failed run left a preset saved
        com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                level, com.aewcys.immortality.api.WorldCultivationRules.DEFAULT);
        ServerPlayer immortal = makeTestPlayer(helper, "immortal_stats");
        ServerPlayer mortal = makeTestPlayer(helper, "mortal_attacker");
        CultivationLogic.selectNormalMode(immortal, new int[]{820, 45, 45, 45, 45}, 100);
        CultivationLogic.selectNormalMode(mortal, new int[]{820, 45, 45, 45, 45}, 100);

        // 1) Immortal real MAX_HEALTH breaks 1,024 ceiling cleanly (>= 3,000 HP) & attack curve hits ~120x
        CultivationAPI.debugSetRealm(immortal, CultivationRealm.IMMORTAL, 0);
        helper.assertTrue(immortal.getMaxHealth() >= 3199.0f,
                "Immortal real MAX_HEALTH must bypass 1024 cap and reach >= 3200 (got " + immortal.getMaxHealth() + ")");
        double immAtk = CultivationAPI.getEffectiveAttackMultiplier(immortal);
        helper.assertTrue(immAtk >= 119.0,
                "Immortal attack multiplier must reach ~120x (got " + immAtk + ")");

        // 2) Award & allocate 5-stat points (sub-stage + quality bonus + 15/30 diminishing returns)
        var baseStats = CultivationAPI.getData(immortal).stats();
        helper.assertTrue(baseStats.unspentPoints() >= 60,
                "debugSetRealm to Immortal must grant cumulative 5-stat points (got " + baseStats.unspentPoints() + ")");
        double eff15 = PlayerCultivationData.StatsState.effectivePoints(15);
        double eff30 = PlayerCultivationData.StatsState.effectivePoints(30);
        double eff40 = PlayerCultivationData.StatsState.effectivePoints(40);
        helper.assertTrue(Math.abs(eff15 - 15.0) < 0.001 && Math.abs(eff30 - 25.5) < 0.001 && Math.abs(eff40 - 29.5) < 0.001,
                "Three-tier soft diminishing returns must match 15/25.5/29.5");

        double hpBefore = immortal.getMaxHealth();
        double qiBefore = CultivationAPI.getMaxSpiritEnergy(immortal);
        var invested = baseStats
                .allocate(PlayerCultivationData.StatsState.STAT_PHYSIQUE, 15)
                .allocate(PlayerCultivationData.StatsState.STAT_QI_SEA, 15);
        CultivationLogic.saveAndSync(immortal, CultivationAPI.getData(immortal).withStats(invested));
        helper.assertTrue(immortal.getMaxHealth() > hpBefore * 1.50,
                "15 Physique points must scale Immortal MAX_HEALTH by ~60% (" + hpBefore + " -> " + immortal.getMaxHealth() + ")");
        helper.assertTrue(CultivationAPI.getMaxSpiritEnergy(immortal) > qiBefore * 1.55,
                "15 Qi Sea points must scale Immortal MAX_SPIRIT_ENERGY by ~60%");

        // Verify forced reincarnation clears all 5-stat points cleanly
        CultivationLogic.triggerReincarnation(immortal, false);
        var rebornStats = CultivationAPI.getData(immortal).stats();
        helper.assertTrue(rebornStats.unspentPoints() == 0 && rebornStats.totalAllocated() == 0,
                "Forced reincarnation must reset unspent and allocated 5-stat points to 0");

        // 3) Cross-realm damage halving per gap, fall immunity at Golden Core, lava/explosion 10%, lightning unreduced by realm
        CultivationLogic.selectNormalMode(immortal, new int[]{820, 45, 45, 45, 45}, 100);
        CultivationAPI.debugSetRealm(immortal, CultivationRealm.GOLDEN_CORE, 0);
        CultivationLogic.saveAndSync(immortal, CultivationAPI.getData(immortal).withProgression(
                new PlayerCultivationData.ProgressionState(
                        CultivationRealm.GOLDEN_CORE, 0, 0.0, 0.0,
                        50.0f, FoundationGrade.EARTH_DAO, 5, 0.0f, 0.0f, 0.0f, false, false, false))); // Qi shield OFF for exact math

        // Mortal (0) vs Golden Core (3) -> 0.5^3 = 0.125x (100 -> 12.5)
        var mobHit = new net.neoforged.neoforge.common.damagesource.DamageContainer(
                level.damageSources().mobAttack(mortal), 100.0f);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(immortal, mobHit));
        helper.assertTrue(Math.abs(mobHit.getNewDamage() - 12.5f) < 0.1f,
                "Mortal attacking Golden Core (gap 3) must deal 0.5^3 = 12.5% damage (got " + mobHit.getNewDamage() + ")");

        // Fall damage at Golden Core -> canceled (0)
        var fallEvent = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                immortal, new net.neoforged.neoforge.common.damagesource.DamageContainer(level.damageSources().fall(), 20.0f));
        NeoForge.EVENT_BUS.post(fallEvent);
        helper.assertTrue(fallEvent.isCanceled(), "Golden Core must be immune to fall damage");

        // Lava damage at Golden Core -> 10%
        var lavaHit = new net.neoforged.neoforge.common.damagesource.DamageContainer(level.damageSources().lava(), 20.0f);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(immortal, lavaHit));
        helper.assertTrue(Math.abs(lavaHit.getNewDamage() - 2.0f) < 0.05f,
                "Golden Core lava damage must drop to 10% (got " + lavaHit.getNewDamage() + ")");

        // Lightning at Golden Core with 0 tribulation ward -> FULL 100% damage (NO realm mitigation)
        var boltHit = new net.neoforged.neoforge.common.damagesource.DamageContainer(level.damageSources().lightningBolt(), 20.0f);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(immortal, boltHit));
        helper.assertTrue(Math.abs(boltHit.getNewDamage() - 20.0f) < 0.05f,
                "Lightning must NOT be reduced by realm or physique mitigation (got " + boltHit.getNewDamage() + ")");

        // 4) WorldCultivationRules live update & permission gate + slow % HP regen while meditating
        helper.assertFalse(com.aewcys.immortality.network.UpdateWorldRulesPayload.canEditRules(immortal),
                "Survival non-OP player must NOT edit world rules");
        immortal.setGameMode(GameType.CREATIVE);
        helper.assertTrue(com.aewcys.immortality.network.UpdateWorldRulesPayload.canEditRules(immortal),
                "Creative player must be allowed to edit world rules");
        immortal.setGameMode(GameType.SURVIVAL);

        try {
            com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                    level, com.aewcys.immortality.api.WorldCultivationRules.PRESET_RESTRAINED);
            // Detached fake GameTest ServerPlayer isn't in server PlayerList, so invoke recalculateAttributes directly
            CultivationLogic.recalculateAttributes(immortal, CultivationLogic.getData(immortal));
            helper.assertTrue(immortal.getMaxHealth() < 100.0f,
                    "Applying restrained preset must live-recalculate Golden Core MAX_HEALTH (got " + immortal.getMaxHealth() + ")");

            // Verify all 3 world death penalty modes behave strictly according to rule
            ServerPlayer victim = makeTestPlayer(helper, "death_rule_tester");
            CultivationLogic.selectNormalMode(victim, new int[]{820, 45, 45, 45, 45}, 100);
            CultivationLogic.learnGongfa(victim, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
            CultivationLogic.equipMainGongfa(victim, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID);
            CultivationAPI.debugSetRealm(victim, CultivationRealm.GOLDEN_CORE, 2);

            // KEEP_ALL -> preserves realm & Gongfa
            com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                    level, com.aewcys.immortality.api.WorldCultivationRules.DEFAULT.withDeathPenalty(
                            com.aewcys.immortality.api.WorldCultivationRules.DEATH_KEEP_ALL));
            CultivationLogic.applyDeathPenalty(victim);
            helper.assertTrue(CultivationAPI.getData(victim).realm() == CultivationRealm.GOLDEN_CORE
                    && CultivationAPI.getData(victim).hasEquippedMainGongfa(),
                    "DEATH_KEEP_ALL must preserve realm and equipped Gongfa");

            // DROP_REALM -> Golden Core -> Foundation, subStage 0, keeps Gongfa
            com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                    level, com.aewcys.immortality.api.WorldCultivationRules.DEFAULT.withDeathPenalty(
                            com.aewcys.immortality.api.WorldCultivationRules.DEATH_DROP_REALM));
            CultivationLogic.applyDeathPenalty(victim);
            helper.assertTrue(CultivationAPI.getData(victim).realm() == CultivationRealm.FOUNDATION
                    && CultivationAPI.getData(victim).subStage() == 0
                    && CultivationAPI.getData(victim).hasEquippedMainGongfa(),
                    "DEATH_DROP_REALM must drop one major realm while keeping learned Gongfa");

            // REINCARNATE (default) -> back to Mortal, UNDECIDED, clears Gongfa & 5-stats
            com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                    level, com.aewcys.immortality.api.WorldCultivationRules.DEFAULT);
            CultivationLogic.applyDeathPenalty(victim);
            PlayerCultivationData afterDeath = CultivationAPI.getData(victim);
            helper.assertTrue(afterDeath.realm() == CultivationRealm.MORTAL
                    && afterDeath.startMode() == StartMode.UNDECIDED
                    && !afterDeath.hasEquippedMainGongfa()
                    && afterDeath.stats().unspentPoints() == 0,
                    "DEATH_REINCARNATE (default) must fully reset to Mortal/UNDECIDED and clear Gongfa & stats");
        } finally {
            com.aewcys.immortality.logic.WorldRulesSavedData.updateAndBroadcast(
                    level, com.aewcys.immortality.api.WorldCultivationRules.DEFAULT);
            CultivationLogic.recalculateAttributes(immortal, CultivationLogic.getData(immortal));
        }

        // Out-of-combat slow % HP regen
        immortal.setHealth(immortal.getMaxHealth() * 0.5f);
        float beforeHeal = immortal.getHealth();
        immortal.tickCount = 200;
        CultivationLogic.tickPlayer(immortal);
        helper.assertTrue(immortal.getHealth() > beforeHeal,
                "Out-of-combat cultivator must slowly regenerate % HP");

        // 5) Bigu (辟谷): Foundation+ keeps food at 20 (zero saturation/exhaustion), Qi Refining still gets hungry
        CultivationAPI.debugSetRealm(immortal, CultivationRealm.QI_REFINING, 0);
        immortal.getFoodData().setFoodLevel(8);
        immortal.getFoodData().setSaturation(2.0f);
        CultivationLogic.tickPlayer(immortal);
        helper.assertTrue(immortal.getFoodData().getFoodLevel() == 8,
                "Qi Refining cultivator (< Foundation) must still consume mortal food");

        CultivationAPI.debugSetRealm(immortal, CultivationRealm.FOUNDATION, 0);
        immortal.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.HUNGER, 200, 0));
        immortal.getFoodData().setFoodLevel(8);
        immortal.getFoodData().setSaturation(5.0f);
        immortal.getFoodData().setExhaustion(3.0f);
        CultivationLogic.tickPlayer(immortal);
        helper.assertTrue(immortal.getFoodData().getFoodLevel() == 20
                        && immortal.getFoodData().getSaturationLevel() == 0.0f
                        && immortal.getFoodData().getExhaustionLevel() == 0.0f
                        && !immortal.hasEffect(net.minecraft.world.effect.MobEffects.HUNGER),
                "Foundation+ cultivator must maintain Bigu (food=20, sat=0, exh=0, no Hunger effect)");

        // 6) Four reusable Gongfa book carrier tiers (下/中/上/天品), stackable up to 64 & slotable in SLOT_TECHNIQUE
        com.aewcys.immortality.item.GongfaBookItem[] books = {
                AewcysImmortalityRegistries.LOW_GRADE_GONGFA_BOOK.get(),
                AewcysImmortalityRegistries.MID_GRADE_GONGFA_BOOK.get(),
                AewcysImmortalityRegistries.HIGH_GRADE_GONGFA_BOOK.get(),
                AewcysImmortalityRegistries.HEAVEN_GRADE_GONGFA_BOOK.get()
        };
        for (int i = 0; i < books.length; i++) {
            ItemStack s1 = new ItemStack(books[i], 2);
            ItemStack s2 = new ItemStack(books[i], 3);
            helper.assertTrue(books[i].grade().tier() == i,
                    "GongfaBook tier mismatch at index " + i);
            helper.assertTrue(s1.getMaxStackSize() == 64,
                    "GongfaBook must stack up to 64 for identical copies: " + books[i].grade().itemId());
            helper.assertTrue(ItemStack.isSameItemSameComponents(s1, s2),
                    "Same-tier blank GongfaBooks must be stackable: " + books[i].grade().itemId());
            helper.assertTrue(CultivationAPI.setLoadoutSlot(immortal, CultivationLoadoutData.SLOT_TECHNIQUE, s1.copyWithCount(1)),
                    "GongfaBook must fit in SLOT_TECHNIQUE: " + books[i].grade().itemId());
        }
        helper.assertFalse(ItemStack.isSameItemSameComponents(new ItemStack(books[0]), new ItemStack(books[1])),
                "Different-tier GongfaBooks must not stack together");
        CultivationAPI.setLoadoutSlot(immortal, CultivationLoadoutData.SLOT_TECHNIQUE, ItemStack.EMPTY);

        // 7) Research-backed Qi Refining pacing & 4x root gap check (Heavenly ~15m vs Five-Muddled ~93m; Tier-1 pill saves >5m for pseudo root)
        double qiTotalXp = 0.0;
        for (int s = 0; s < 4; s++) {
            qiTotalXp += CultivationRealm.QI_REFINING.xpRequiredForSubStage(s);
        }
        double fastBase = CultivationLogic.getBaseMeditationXpPerSecond(CultivationRealm.QI_REFINING)
                * com.aewcys.immortality.api.BodyElement.RootGrade.HEAVENLY_SINGLE.cultivationMultiplier() * 1.25;
        double slowBase = CultivationLogic.getBaseMeditationXpPerSecond(CultivationRealm.QI_REFINING)
                * com.aewcys.immortality.api.BodyElement.RootGrade.FIVE_MUDDLED.cultivationMultiplier() * 0.80;
        double fastMin = qiTotalXp / (fastBase * 60.0);
        double slowMin = qiTotalXp / (slowBase * 60.0);
        double rootGap = com.aewcys.immortality.api.BodyElement.RootGrade.HEAVENLY_SINGLE.cultivationMultiplier()
                / com.aewcys.immortality.api.BodyElement.RootGrade.FIVE_MUDDLED.cultivationMultiplier();
        double pillSavedMinSlow = 65.0 / (slowBase * 60.0);
        helper.assertTrue(rootGap >= 3.8, "Heavenly vs Five-Muddled root multiplier gap must be >= 3.8x, got " + rootGap);
        helper.assertTrue(fastMin >= 13.0 && fastMin <= 17.0,
                "Qi Refining Heavenly+125 pacing should be ~15 min, got " + fastMin);
        helper.assertTrue(slowMin >= 85.0 && slowMin <= 100.0,
                "Qi Refining Five-Muddled+80 pacing should be ~93 min, got " + slowMin);
        helper.assertTrue(pillSavedMinSlow >= 4.5,
                "1 Tier-1 Qi Gathering Pill must save >= 4.5 min for Five-Muddled root, got " + pillSavedMinSlow);

        // 8) Cultivation XP pill right-click blocker when no Gongfa is equipped
        if (net.neoforged.fml.ModList.get().isLoaded("aewcys_alchemy")) {
            net.minecraft.world.item.Item qiPill = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "qi_gathering_pill"));
            helper.assertTrue(qiPill != net.minecraft.world.item.Items.AIR, "qi_gathering_pill must resolve when alchemy loaded");
            ServerPlayer bare = makeTestPlayer(helper, "pill_gate_tester");
            CultivationLogic.selectNormalMode(bare, new int[]{820, 45, 45, 45, 45}, 100);
            helper.assertTrue(com.aewcys.immortality.event.CultivationEventHandler.isCultivationXpPillBlocked(
                    bare, new ItemStack(qiPill)), "Pure XP pill must be blocked without equipped Gongfa");
            CultivationLogic.learnGongfa(bare, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE);
            CultivationLogic.equipMainGongfa(bare, com.aewcys.immortality.api.GongfaDefinition.YINQI_JUE_ID);
            helper.assertFalse(com.aewcys.immortality.event.CultivationEventHandler.isCultivationXpPillBlocked(
                    bare, new ItemStack(qiPill)), "Pure XP pill must be allowed once main Gongfa is equipped");
        }

        helper.succeed();
    }
}
