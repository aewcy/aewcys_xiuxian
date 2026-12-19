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
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.entity.PutuanSeatEntity;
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

        // Use Spirit Testing Orb
        ItemStack orb = new ItemStack(AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, orb);
        orb.getItem().finishUsingItem(orb, helper.getLevel(), player);

        PlayerCultivationData after = CultivationAPI.getData(player);
        helper.assertTrue(after.rootTested(), "Spirit Testing Orb must mark rootTested=true");
        helper.assertTrue(after.canCultivate(), "Player can cultivate after testing roots");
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

        // Place Putuan and sit via block interaction -> enters meditation & gains pre-Qi XP
        BlockPos absPos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(absPos, AewcysImmortalityRegistries.PUTUAN_BLOCK.get().defaultBlockState());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        helper.getLevel().getBlockState(absPos).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertTrue(player.getVehicle() instanceof PutuanSeatEntity, "Right-clicking Putuan must seat player");
        helper.assertTrue(CultivationAPI.getData(player).meditating(), "Sitting on Putuan must start meditation");

        player.tickCount = 40;
        CultivationLogic.tickPlayer(player);
        helper.assertTrue(CultivationAPI.getData(player).cultivationXp() > 0.0,
                "Tested mortal sitting on Putuan must gain pre-Qi XP while meditating");

        // Dismounting / standing up must end meditation immediately
        player.stopRiding();
        player.tickCount = 41;
        CultivationLogic.tickPlayer(player);
        helper.assertFalse(CultivationAPI.getData(player).meditating(),
                "Leaving Putuan must end meditation");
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

        player.hurt(helper.getLevel().damageSources().genericKill(), 999.0f);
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

        // Clear sword -> Golden Core bare-handed short-duration flight
        player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), CultivationLoadoutData.EMPTY);
        CultivationAPI.debugSetRealm(player, CultivationRealm.GOLDEN_CORE, 0);
        FlightHandler.tickServer(player);
        var coreElig = FlightHandler.getFlightEligibility(player, CultivationAPI.getData(player));
        helper.assertTrue(player.getAbilities().mayfly && coreElig.limitedDuration() && coreElig.escapeBps() >= 280.0f,
                "Golden Core bare-handed flight must enable mayfly with timed endurance and Escape-Light >= 280");

        player.getAbilities().flying = true;
        int startEndurance = FlightHandler.getGoldenCoreEndurance(player);
        FlightHandler.tickServer(player);
        helper.assertTrue(FlightHandler.getGoldenCoreEndurance(player) < startEndurance,
                "Bare-handed Golden Core flying must consume flight endurance");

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
}
