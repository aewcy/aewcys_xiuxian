package com.aewcys.immortality.logic;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationEvents;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.network.AewcysImmortalityNetwork;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/**
 * Core server-side cultivation mechanics: attribute scaling, world-time aging,
 * forced reincarnation, Spirit Testing Orb rolls, and tiered breakthroughs.
 */
public final class CultivationLogic {
    private static final ResourceLocation MOD_MAX_SPIRIT = id("realm_max_spirit");
    private static final ResourceLocation MOD_SPIRIT_REGEN = id("realm_spirit_regen");
    private static final ResourceLocation MOD_CULTIVATION_SPEED = id("root_cultivation_speed");
    private static final ResourceLocation MOD_SENSE_RANGE = id("realm_sense_range");
    private static final ResourceLocation MOD_TOXICITY_RES = id("realm_toxicity_resistance");
    private static final ResourceLocation MOD_TRIBULATION_MIT = id("dao_tribulation_mitigation");
    private static final ResourceLocation MOD_SPELL_POWER = id("dao_spell_power");
    private static final ResourceLocation MOD_INSIGHT = id("dao_insight");
    private static final ResourceLocation MOD_BODY_HEALTH = id("body_temper_health");
    private static final ResourceLocation MOD_BODY_ARMOR = id("body_temper_armor");

    public record BreakthroughOutcome(
            boolean attempted,
            boolean succeeded,
            boolean majorBreakthrough,
            CultivationRealm oldRealm,
            int oldSubStage,
            CultivationRealm newRealm,
            int newSubStage,
            float finalChance,
            FoundationGrade foundationGrade,
            int goldenCoreGrade
    ) {
    }

    private CultivationLogic() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, path);
    }

    public static PlayerCultivationData getData(Player player) {
        return player.getData(AewcysImmortalityRegistries.CULTIVATION_DATA.get());
    }

    public static boolean isSittingOnPutuan(Player player) {
        return player != null && player.getVehicle() instanceof PutuanSeatEntity;
    }

    public static void onEnterPutuanSeat(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            stopMeditating(player, false);
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.cannot_meditate_mortal")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!data.meditating()) {
            setMeditatingInternal(player, data, true);
        }
        var p = data.progression();
        player.displayClientMessage(
                p.realm() == CultivationRealm.MORTAL && p.cultivationXp() >= 100.0
                        ? Component.literal("引气已圆融（100/100），打开 [K] 点击【冲击炼气】即可踏入仙途！")
                        : Component.translatable("message.aewcys_immortality.meditate_on"),
                true
        );
    }

    public static void stopMeditating(ServerPlayer player, boolean notify) {
        PlayerCultivationData data = getData(player);
        if (!data.meditating()) {
            return;
        }
        setMeditatingInternal(player, data, false);
        if (notify) {
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.meditate_off")
                    .withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void setMeditatingInternal(ServerPlayer player, PlayerCultivationData data, boolean meditating) {
        var p = data.progression();
        saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                meditating, p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void saveAndSync(ServerPlayer player, PlayerCultivationData updated) {
        PlayerCultivationData clamped = clampSpiritToMax(player, updated);
        player.setData(AewcysImmortalityRegistries.CULTIVATION_DATA.get(), clamped);
        recalculateAttributes(player, clamped);
        AewcysImmortalityNetwork.syncCultivationData(player);
    }

    public static void recalculateAttributes(ServerPlayer player, PlayerCultivationData data) {
        CultivationRealm realm = data.realm();
        FoundationGrade fGrade = data.foundationGrade();
        BodyElement.RootClassification rc = data.rootClassification();
        PlayerCultivationData.DaoState dao = data.dao();
        long now = player.level().getGameTime();
        boolean daoResonance = data.lifecycle().immortalTraitExpireTick() > now;
        boolean mindsetLocked = dao.isMindsetLocked(now);
        boolean calmMind = mindsetLocked || dao.isOptimalMindset();
        boolean chaoticMind = !mindsetLocked && (dao.mindset() < 20.0f || dao.mindset() > 85.0f);

        double insightVal = 10.0 + realm.level() * 3.0 + (data.aptitude() - 100) * 0.08
                + dao.effectiveInsightBonus(now)
                + (dao.hongmengPhysique() ? 10.0 : 0.0);

        double maxSpirit = (realm.baseMaxSpiritEnergy() * fGrade.spiritCapMultiplier()
                + data.bodyTemper() * 1.5
                + dao.bonusMaxSpirit()
                + (data.goldenCoreGrade() > 0 ? (10 - data.goldenCoreGrade()) * 80.0 : 0.0))
                * (dao.hongmengPhysique() ? 1.15 : 1.0);
        double regen = realm.baseSpiritRegenPerSec() * (0.8 + data.aptitude() / 250.0)
                * (daoResonance ? 1.20 : 1.0)
                * (dao.hongmengPhysique() ? 1.15 : 1.0);
        double speed = rc.grade().cultivationMultiplier() * fGrade.cultivationBonusMultiplier() * (data.aptitude() / 100.0)
                * (1.0 + Math.max(0.0, (insightVal - 10.0) * 0.01))
                * (calmMind ? 1.12 : (chaoticMind ? 0.85 : 1.0))
                * (daoResonance ? 1.25 : 1.0);
        if (data.pillToxicity() >= 50.0f) {
            speed *= 0.75;
        }
        double sense = realm.baseSenseRange() + (data.foundationStability() >= 80.0f && realm.level() >= 2 ? 4.0 : 0.0);
        double spellPow = 1.0 + realm.level() * 0.25 + (data.aptitude() - 100) * 0.002
                + (calmMind ? 0.08 : (chaoticMind ? -0.10 : 0.0))
                + (dao.hongmengPhysique() ? 0.20 : 0.0)
                + (daoResonance ? 0.25 : 0.0);
        double toxResBonus = realm.level() * 0.08 + (dao.hongmengPhysique() ? 0.35 : 0.0);
        double tribMit = Math.min(0.85, (realm.level() >= 5 ? (realm.level() - 4) * 0.05 : 0.0)
                + (dao.hongmengPhysique() ? 0.10 : 0.0)
                + (daoResonance ? 0.12 : 0.0)
                + dao.effectiveTribulationWard(now));

        setAttrModifier(player, AewcysImmortalityRegistries.MAX_SPIRIT_ENERGY, MOD_MAX_SPIRIT, maxSpirit);
        setAttrModifier(player, AewcysImmortalityRegistries.SPIRIT_REGEN, MOD_SPIRIT_REGEN, regen);
        setAttrModifier(player, AewcysImmortalityRegistries.CULTIVATION_SPEED, MOD_CULTIVATION_SPEED, speed - 1.0);
        setAttrModifier(player, AewcysImmortalityRegistries.SPIRITUAL_SENSE_RANGE, MOD_SENSE_RANGE, sense);
        setAttrModifier(player, AewcysImmortalityRegistries.TOXICITY_RESISTANCE, MOD_TOXICITY_RES, toxResBonus);
        setAttrModifier(player, AewcysImmortalityRegistries.TRIBULATION_MITIGATION, MOD_TRIBULATION_MIT, tribMit);
        setAttrModifier(player, AewcysImmortalityRegistries.SPELL_POWER, MOD_SPELL_POWER, Math.max(0.1, spellPow) - 1.0);
        setAttrModifier(player, AewcysImmortalityRegistries.INSIGHT, MOD_INSIGHT, Math.max(1.0, insightVal) - 10.0);

        double bonusHealth = Math.min(40.0, realm.level() * 2.0 + Math.floor(data.bodyTemper() / 12.0));
        double bonusArmor = Math.min(12.0, realm.level() * 0.8 + Math.floor(data.bodyTemper() / 20.0));
        setAttrModifier(player, Attributes.MAX_HEALTH, MOD_BODY_HEALTH, bonusHealth);
        setAttrModifier(player, Attributes.ARMOR, MOD_BODY_ARMOR, bonusArmor);
    }

    private static void setAttrModifier(ServerPlayer player, Holder<Attribute> attr, ResourceLocation modId, double value) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) {
            return;
        }
        inst.removeModifier(modId);
        if (Math.abs(value) > 1.0E-5) {
            inst.addPermanentModifier(new AttributeModifier(modId, value, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static PlayerCultivationData clampSpiritToMax(ServerPlayer player, PlayerCultivationData data) {
        recalculateAttributes(player, data);
        double maxSpirit = getMaxSpiritEnergy(player);
        double clampedSpirit = Mth.clamp(data.spiritEnergy(), 0.0, maxSpirit);
        if (Math.abs(clampedSpirit - data.spiritEnergy()) > 1.0E-6) {
            return data.withProgression(new PlayerCultivationData.ProgressionState(
                    data.realm(), data.subStage(), data.cultivationXp(), clampedSpirit,
                    data.foundationStability(), data.foundationGrade(), data.goldenCoreGrade(),
                    data.pillToxicity(), data.bodyTemper(), data.breakthroughPity(),
                    data.meditating(), data.qiShieldEnabled(), data.lightBodyEnabled()
            ));
        }
        return data;
    }

    public static double getMaxSpiritEnergy(Player player) {
        AttributeInstance inst = player.getAttribute(AewcysImmortalityRegistries.MAX_SPIRIT_ENERGY);
        return inst != null ? Math.max(0.0, inst.getValue()) : 0.0;
    }

    public static double getCultivationSpeed(Player player) {
        AttributeInstance inst = player.getAttribute(AewcysImmortalityRegistries.CULTIVATION_SPEED);
        return inst != null ? Math.max(0.1, inst.getValue()) : 1.0;
    }

    public static int rollInitialLifespan(RandomSource random) {
        int min = AewcysImmortalityConfig.initialLifespanMin();
        int max = AewcysImmortalityConfig.initialLifespanMax();
        return min + random.nextInt(Math.max(1, max - min + 1));
    }

    public static int[] rollRandomSpiritRoots(RandomSource random) {
        int roll = random.nextInt(100);
        int[] raw = new int[5];
        if (roll < 3) {
            // 3% Hidden Primordial Harmony inclination
            for (int i = 0; i < 5; i++) {
                raw[i] = 190 + random.nextInt(21);
            }
        } else if (roll < 15) {
            // 12% Heavenly Single Root
            int dom = random.nextInt(5);
            for (int i = 0; i < 5; i++) {
                raw[i] = i == dom ? 760 + random.nextInt(180) : 10 + random.nextInt(45);
            }
        } else if (roll < 42) {
            // 27% Dual Root
            int a = random.nextInt(5);
            int b = (a + 1 + random.nextInt(4)) % 5;
            for (int i = 0; i < 5; i++) {
                raw[i] = (i == a || i == b) ? 340 + random.nextInt(150) : 15 + random.nextInt(45);
            }
        } else if (roll < 75) {
            // 33% Triple Root
            int skip1 = random.nextInt(5);
            int skip2 = (skip1 + 1 + random.nextInt(4)) % 5;
            for (int i = 0; i < 5; i++) {
                raw[i] = (i != skip1 && i != skip2) ? 220 + random.nextInt(120) : 20 + random.nextInt(50);
            }
        } else {
            // 25% Quad/Five Muddled Root
            for (int i = 0; i < 5; i++) {
                raw[i] = 100 + random.nextInt(160);
            }
        }
        return BodyElement.normalize1000(raw);
    }

    public static void ensureInitializedOnJoin(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        long nowWorld = player.level().getDayTime();
        long ticksPerYear = AewcysImmortalityConfig.ticksPerYear();
        boolean changed = false;

        if (data.lifecycle().lastWorldTime() < 0L) {
            int lifespan = rollInitialLifespan(player.getRandom());
            data = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                    16 * ticksPerYear, nowWorld, lifespan,
                    data.lifecycle().breakthroughBoostTier(),
                    data.lifecycle().breakthroughBoostStrength(),
                    data.lifecycle().hasNirvanaShield(),
                    data.lifecycle().immortalTraitExpireTick(),
                    data.lifecycle().lastNirvanaTriggerTick()
            ));
            changed = true;
        } else if (AewcysImmortalityConfig.OFFLINE_AGING_MODE.get() == AewcysImmortalityConfig.OfflineAgingMode.ONLINE_WORLD_TIME) {
            // Anchor world clock cursor on login so offline server time does not kill players unexpectedly
            data = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                    data.lifecycle().ageTicks(), nowWorld, data.lifecycle().maxLifespanYears(),
                    data.lifecycle().breakthroughBoostTier(),
                    data.lifecycle().breakthroughBoostStrength(),
                    data.lifecycle().hasNirvanaShield(),
                    data.lifecycle().immortalTraitExpireTick(),
                    data.lifecycle().lastNirvanaTriggerTick()
            ));
            changed = true;
        }

        if (AewcysImmortalityConfig.GRANT_STARTER_ITEMS.get() && !data.starterItemsGranted()) {
            giveItemOrDrop(player, new ItemStack(AewcysImmortalityRegistries.GUIDING_JADE_SLIP.get()));
            data = data.withIdentity(new PlayerCultivationData.IdentityState(
                    data.startMode(), data.rootTested(), data.spiritRoots(),
                    data.aptitude(), data.reincarnationCount(), true
            ));
            changed = true;
        }

        if (changed) {
            saveAndSync(player, data);
        } else {
            recalculateAttributes(player, data);
            AewcysImmortalityNetwork.syncCultivationData(player);
        }
    }

    public static void selectNormalMode(ServerPlayer player, int[] roots5, int aptitude) {
        PlayerCultivationData data = getData(player);
        long ticksPerYear = AewcysImmortalityConfig.ticksPerYear();
        int lifespan = data.startMode() == StartMode.UNDECIDED
                ? rollInitialLifespan(player.getRandom())
                : data.maxLifespanYears();
        List<Integer> normalized = BodyElement.normalizeToList(roots5);

        PlayerCultivationData next = data
                .withIdentity(new PlayerCultivationData.IdentityState(
                        StartMode.NORMAL, true, normalized, Mth.clamp(aptitude, 60, 160),
                        data.reincarnationCount(), data.starterItemsGranted()
                ))
                .withLifecycle(new PlayerCultivationData.LifecycleState(
                        data.startMode() == StartMode.UNDECIDED ? 16 * ticksPerYear : data.ageTicks(),
                        player.level().getDayTime(),
                        lifespan,
                        data.lifecycle().breakthroughBoostTier(),
                        data.lifecycle().breakthroughBoostStrength(),
                        data.lifecycle().hasNirvanaShield(),
                        data.lifecycle().immortalTraitExpireTick(),
                        data.lifecycle().lastNirvanaTriggerTick()
                ));
        saveAndSync(player, next);
        BodyElement.RootClassification rc = next.rootClassification();
        player.sendSystemMessage(Component.translatable("message.aewcys_immortality.normal_start_confirmed",
                rc.grade().displayName(), next.maxLifespanYears()).withStyle(ChatFormatting.GREEN));
    }

    public static void selectTrueCultivationMode(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        long ticksPerYear = AewcysImmortalityConfig.ticksPerYear();
        int lifespan = data.startMode() == StartMode.UNDECIDED
                ? rollInitialLifespan(player.getRandom())
                : data.maxLifespanYears();

        PlayerCultivationData next = data
                .withIdentity(new PlayerCultivationData.IdentityState(
                        StartMode.TRUE_CULTIVATION, false, PlayerCultivationData.BALANCED_ROOTS,
                        100, data.reincarnationCount(), data.starterItemsGranted()
                ))
                .withLifecycle(new PlayerCultivationData.LifecycleState(
                        data.startMode() == StartMode.UNDECIDED ? 16 * ticksPerYear : data.ageTicks(),
                        player.level().getDayTime(),
                        lifespan,
                        data.lifecycle().breakthroughBoostTier(),
                        data.lifecycle().breakthroughBoostStrength(),
                        data.lifecycle().hasNirvanaShield(),
                        data.lifecycle().immortalTraitExpireTick(),
                        data.lifecycle().lastNirvanaTriggerTick()
                ));
        saveAndSync(player, next);

        if (!player.getInventory().contains(new ItemStack(AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get()))) {
            giveItemOrDrop(player, new ItemStack(AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get()));
        }
        player.sendSystemMessage(Component.translatable("message.aewcys_immortality.true_start_confirmed",
                next.maxLifespanYears()).withStyle(ChatFormatting.AQUA));
    }

    public static PlayerCultivationData performSpiritRootTest(ServerPlayer player, RandomSource random) {
        PlayerCultivationData data = getData(player);
        if (data.startMode() == StartMode.UNDECIDED) {
            selectTrueCultivationMode(player);
            data = getData(player);
        }
        if (data.rootTested()) {
            return data;
        }
        int[] rolled = rollRandomSpiritRoots(random);
        int aptitude = 80 + random.nextInt(46); // 80..125
        List<Integer> list = BodyElement.normalizeToList(rolled);

        PlayerCultivationData next = data.withIdentity(new PlayerCultivationData.IdentityState(
                data.startMode(), true, list, aptitude,
                data.reincarnationCount(), data.starterItemsGranted()
        ));
        saveAndSync(player, next);
        NeoForge.EVENT_BUS.post(new CultivationEvents.SpiritRootTestedEvent(player, list, aptitude));
        return next;
    }

    public static void tickPlayer(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        long nowWorld = player.level().getDayTime();
        long prevWorld = data.lifecycle().lastWorldTime();
        long ticksPerYear = AewcysImmortalityConfig.ticksPerYear();

        long deltaWorld = prevWorld < 0L ? 0L : (nowWorld >= prevWorld ? nowWorld - prevWorld : 0L);
        // Handle sleeping / day-time jumps: also check daytime delta if gameTime didn't advance on /time set or bed skip
        long nextAgeTicks = data.ageTicks() + deltaWorld;
        int oldAgeYears = data.ageYears();
        int newAgeYears = (int) (nextAgeTicks / ticksPerYear);

        boolean needsSync = false;
        var lc = data.lifecycle();
        if (deltaWorld > 0L || prevWorld < 0L) {
            data = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                    nextAgeTicks, nowWorld, lc.maxLifespanYears(),
                    lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                    lc.hasNirvanaShield(), lc.immortalTraitExpireTick(), lc.lastNirvanaTriggerTick()
            ));
            if (newAgeYears > oldAgeYears) {
                needsSync = true;
                int remaining = data.maxLifespanYears() - newAgeYears;
                if (remaining > 0 && remaining <= 10) {
                    player.displayClientMessage(Component.translatable("message.aewcys_immortality.lifespan_warning", remaining)
                            .withStyle(ChatFormatting.RED), true);
                }
            }
        }

        // Forced Reincarnation check when lifespan expires (skip in creative/spectator so builders don't accidentally wipe while testing)
        if (!player.isCreative() && !player.isSpectator() && data.ageYears() >= data.maxLifespanYears()) {
            triggerReincarnation(player, true);
            return;
        }

        // Enforce Putuan-only meditation: leaving a Putuan stops meditating; seated tested cultivators meditate automatically
        boolean onPutuan = isSittingOnPutuan(player);
        if (data.meditating() && !onPutuan) {
            var p = data.progression();
            data = data.withProgression(new PlayerCultivationData.ProgressionState(
                    p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                    p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                    p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                    false, p.qiShieldEnabled(), p.lightBodyEnabled()
            ));
            needsSync = true;
        } else if (onPutuan && data.canCultivate() && !data.meditating()) {
            var p = data.progression();
            data = data.withProgression(new PlayerCultivationData.ProgressionState(
                    p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                    p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                    p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                    true, p.qiShieldEnabled(), p.lightBodyEnabled()
            ));
            needsSync = true;
        }

        // Post-awakening Spirit Energy regen & Putuan Meditation loop (runs every 20 ticks = 1 second)
        if (data.canCultivate() && player.tickCount % 20 == 0) {
            double maxSpirit = getMaxSpiritEnergy(player);
            double regen = player.getAttributeValue(AewcysImmortalityRegistries.SPIRIT_REGEN);
            if (data.meditating() && onPutuan) {
                regen *= 2.5;
                double xpGain = (1.5 + data.realm().level() * 1.2) * getCultivationSpeed(player);
                data = addXpInternal(data, xpGain);
                if (player.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ENCHANT,
                            player.getX(), player.getY() + 0.85, player.getZ(),
                            3, 0.35, 0.25, 0.35, 0.02);
                }
            }
            double nextSpirit = data.realm().level() >= 1 ? Math.min(maxSpirit, data.spiritEnergy() + regen) : 0.0;
            // Gentle natural pill toxicity decay (0.05/sec -> 3/min)
            float nextTox = Math.max(0.0f, data.pillToxicity() - 0.05f);
            if (Math.abs(nextSpirit - data.spiritEnergy()) > 0.01 || Math.abs(nextTox - data.pillToxicity()) > 0.01f || data.meditating()) {
                var p = data.progression();
                data = data.withProgression(new PlayerCultivationData.ProgressionState(
                        p.realm(), p.subStage(), p.cultivationXp(), nextSpirit,
                        p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                        nextTox, p.bodyTemper(), p.breakthroughPity(),
                        p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
                ));
                needsSync = true;
            }

            // Expire timed buffs cleanly & gently stabilize unlocked mindset toward 50.0
            long gameNow = player.level().getGameTime();
            var dao = data.dao();
            var curLc = data.lifecycle();
            boolean traitExpired = curLc.immortalTraitExpireTick() > 0L && gameNow >= curLc.immortalTraitExpireTick();
            if (traitExpired) {
                data = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                        curLc.ageTicks(), curLc.lastWorldTime(), curLc.maxLifespanYears(),
                        curLc.breakthroughBoostTier(), curLc.breakthroughBoostStrength(),
                        curLc.hasNirvanaShield(), 0L, curLc.lastNirvanaTriggerTick()
                ));
                needsSync = true;
            }
            boolean timedInsExp = dao.timedInsightExpireTick() > 0L && gameNow >= dao.timedInsightExpireTick();
            boolean wardExp = dao.tribulationWardExpireTick() > 0L && gameNow >= dao.tribulationWardExpireTick();
            boolean lockExp = dao.mindsetLockExpireTick() > 0L && gameNow >= dao.mindsetLockExpireTick();
            float curMind = dao.mindset();
            float nextMind = curMind;
            if (!dao.isMindsetLocked(gameNow) && Math.abs(curMind - 50.0f) > 0.05f) {
                float step = 0.15f;
                nextMind = Math.abs(50.0f - curMind) <= step ? 50.0f : curMind + Math.signum(50.0f - curMind) * step;
            }
            if (timedInsExp || wardExp || lockExp || Math.abs(nextMind - curMind) > 0.01f) {
                data = data.withDao(new PlayerCultivationData.DaoState(
                        nextMind,
                        lockExp ? 0L : dao.mindsetLockExpireTick(),
                        dao.bonusInsight(),
                        timedInsExp ? 0 : dao.timedInsightBonus(),
                        timedInsExp ? 0L : dao.timedInsightExpireTick(),
                        dao.bonusMaxSpirit(),
                        wardExp ? 0.0f : dao.tribulationWardBonus(),
                        wardExp ? 0L : dao.tribulationWardExpireTick(),
                        dao.hongmengPhysique(),
                        dao.elementAffinities()
                ));
                needsSync = true;
            }
        }

        if (needsSync) {
            saveAndSync(player, data);
        }

        if (player.tickCount % 20 == 0 && player.getAbsorptionAmount() <= 0.01f) {
            AttributeInstance maxAbs = player.getAttribute(Attributes.MAX_ABSORPTION);
            ResourceLocation capId = id("absorption_shield_cap");
            if (maxAbs != null && maxAbs.getModifier(capId) != null) {
                maxAbs.removeModifier(capId);
            }
        }
    }

    /**
     * Also accounts for sleeping / time-skip jumps on WakeUp or DayTime advances.
     */
    public static void addWorldTimeTicks(ServerPlayer player, long extraTicks) {
        if (extraTicks <= 0L) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var lc = data.lifecycle();
        PlayerCultivationData updated = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                lc.ageTicks() + extraTicks, player.level().getDayTime(), lc.maxLifespanYears(),
                lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                lc.hasNirvanaShield(), lc.immortalTraitExpireTick(), lc.lastNirvanaTriggerTick()
        ));
        saveAndSync(player, updated);
    }

    private static PlayerCultivationData addXpInternal(PlayerCultivationData data, double amount) {
        if (!data.canCultivate() || amount <= 0.0) {
            return data;
        }
        var p = data.progression();
        CultivationRealm realm = p.realm();
        if (realm == CultivationRealm.MORTAL) {
            // Mortals accumulate pre-entry Qi up to 100 to enter Qi Refining
            double nextXp = Math.min(100.0, p.cultivationXp() + amount);
            return data.withProgression(new PlayerCultivationData.ProgressionState(
                    realm, p.subStage(), nextXp, p.spiritEnergy(),
                    p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                    p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                    p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
            ));
        }
        int sub = p.subStage();
        double xp = p.cultivationXp() + amount;
        // Auto-advance sub-stages 0->1->2->3 (Peak); major realm breakthrough requires deliberate attempt
        while (sub < 3 && xp >= realm.xpRequiredForSubStage(sub)) {
            xp -= realm.xpRequiredForSubStage(sub);
            sub++;
        }
        double cap = realm.xpRequiredForSubStage(3) * 1.25;
        xp = Math.min(cap, xp);
        return data.withProgression(new PlayerCultivationData.ProgressionState(
                realm, sub, xp, p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        ));
    }

    public static void addCultivationXp(ServerPlayer player, double rawXp, boolean fromPill) {
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            return;
        }
        double effective = rawXp * (fromPill ? (data.pillToxicity() >= 60.0f ? 0.65 : 1.0) : getCultivationSpeed(player));
        int oldSub = data.subStage();
        PlayerCultivationData updated = addXpInternal(data, effective);
        saveAndSync(player, updated);
        if (updated.subStage() > oldSub) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.substage_up",
                    updated.realm().displayName(),
                    CultivationRealm.subStageName(updated.realm(), updated.subStage())).withStyle(ChatFormatting.GREEN));
        }
    }

    public static BreakthroughOutcome attemptBreakthrough(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.cannot_cultivate_yet").withStyle(ChatFormatting.RED));
            return new BreakthroughOutcome(false, false, false, data.realm(), data.subStage(), data.realm(), data.subStage(), 0f, data.foundationGrade(), data.goldenCoreGrade());
        }
        CultivationRealm realm = data.realm();
        if (realm.isHighest() && data.subStage() >= 3) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.already_apex").withStyle(ChatFormatting.GOLD));
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), 1f, data.foundationGrade(), data.goldenCoreGrade());
        }

        boolean ready = realm == CultivationRealm.MORTAL
                ? data.cultivationXp() >= 60.0 || data.lifecycle().breakthroughBoostTier() >= 1
                : data.subStage() >= 3 && data.cultivationXp() >= realm.xpRequiredForSubStage(3);
        if (!ready) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.xp_not_full").withStyle(ChatFormatting.YELLOW));
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), 0f, data.foundationGrade(), data.goldenCoreGrade());
        }

        CultivationRealm target = realm.next();
        float baseChance = Math.max(0.30f, 0.85f - realm.level() * 0.08f);
        float pillBonus = data.lifecycle().breakthroughBoostTier() >= target.level()
                ? Math.min(0.45f, 0.18f * data.lifecycle().breakthroughBoostStrength())
                : 0.0f;
        float stabilityBonus = (data.foundationStability() - 50.0f) * 0.003f;
        float pityBonus = data.breakthroughPity() * 0.01f;
        float toxPenalty = data.pillToxicity() * 0.0025f;
        float rootPenalty = data.rootClassification().grade().breakthroughPenalty();
        long nowTime = player.level().getGameTime();
        boolean lockedMind = data.dao().isMindsetLocked(nowTime) || data.dao().hongmengPhysique();
        float mindsetAdj = lockedMind || data.dao().isOptimalMindset()
                ? 0.04f
                : ((data.mindset() < 20.0f || data.mindset() > 85.0f) ? -0.06f : 0.0f);

        float chance = Mth.clamp(baseChance + pillBonus + stabilityBonus + pityBonus + mindsetAdj - toxPenalty - rootPenalty, 0.10f, 1.0f);
        var preEvent = new CultivationEvents.BreakthroughPreEvent(player, realm, target, chance);
        if (NeoForge.EVENT_BUS.post(preEvent).isCanceled()) {
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), chance, data.foundationGrade(), data.goldenCoreGrade());
        }
        chance = preEvent.getSuccessChance();

        boolean success = player.getRandom().nextFloat() <= chance;
        if (success) {
            FoundationGrade nextFGrade = data.foundationGrade();
            if (target == CultivationRealm.FOUNDATION) {
                float score = data.foundationStability() + (data.lifecycle().breakthroughBoostStrength() * 18.0f) - data.pillToxicity() * 0.4f;
                if (score >= 100.0f && data.lifecycle().breakthroughBoostStrength() >= 1.55f) {
                    nextFGrade = FoundationGrade.HEAVEN_DAO;
                } else if (score >= 70.0f) {
                    nextFGrade = FoundationGrade.EARTH_DAO;
                } else {
                    nextFGrade = FoundationGrade.MORTAL_DAO;
                }
            }
            int nextCoreGrade = data.goldenCoreGrade();
            if (target == CultivationRealm.GOLDEN_CORE) {
                float score = data.foundationStability() + data.lifecycle().breakthroughBoostStrength() * 15.0f - data.pillToxicity() * 0.3f;
                nextCoreGrade = Mth.clamp(10 - Math.round(score / 13.0f), 1, 9);
            }

            int nextLifespan = data.maxLifespanYears() + target.lifespanBonusYears();
            // Major breakthrough clears pill toxicity and resets breakthrough pity
            PlayerCultivationData next = data
                    .withProgression(new PlayerCultivationData.ProgressionState(
                            target, 0, 0.0, getMaxSpiritEnergy(player),
                            Math.min(100.0f, data.foundationStability() + 5.0f),
                            nextFGrade, nextCoreGrade, 0.0f,
                            data.bodyTemper(), 0.0f,
                            false, data.qiShieldEnabled(), data.lightBodyEnabled()
                    ))
                    .withLifecycle(new PlayerCultivationData.LifecycleState(
                            data.ageTicks(), player.level().getDayTime(), nextLifespan,
                            0, 0.0f,
                            data.lifecycle().hasNirvanaShield(),
                            data.lifecycle().immortalTraitExpireTick(),
                            data.lifecycle().lastNirvanaTriggerTick()
                    ));
            saveAndSync(player, next);
            // Refill spirit energy to new realm cap
            saveAndSync(player, next.withProgression(new PlayerCultivationData.ProgressionState(
                    target, 0, 0.0, getMaxSpiritEnergy(player),
                    next.foundationStability(), nextFGrade, nextCoreGrade, 0.0f,
                    next.bodyTemper(), 0.0f, false, next.qiShieldEnabled(), next.lightBodyEnabled()
            )));
            if (player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 36, 0.5, 0.8, 0.5, 0.08);
            }
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9f, 1.1f);
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.breakthrough_success",
                    target.displayName(), target.lifespanBonusYears()).withStyle(ChatFormatting.GOLD));
            NeoForge.EVENT_BUS.post(new CultivationEvents.BreakthroughPostEvent(player, realm, target, nextFGrade, nextCoreGrade));
            return new BreakthroughOutcome(true, true, true, realm, data.subStage(), target, 0, chance, nextFGrade, nextCoreGrade);
        } else {
            // Failure: keep major realm, roll back 25% of current stage XP, grant +15% pity
            double nextXp = data.cultivationXp() * 0.75;
            float nextPity = Math.min(100.0f, data.breakthroughPity() + 15.0f);
            PlayerCultivationData next = data
                    .withProgression(new PlayerCultivationData.ProgressionState(
                            realm, data.subStage(), nextXp, data.spiritEnergy() * 0.3,
                            Math.max(20.0f, data.foundationStability() - 4.0f),
                            data.foundationGrade(), data.goldenCoreGrade(),
                            data.pillToxicity(), data.bodyTemper(), nextPity,
                            false, data.qiShieldEnabled(), data.lightBodyEnabled()
                    ))
                    .withLifecycle(new PlayerCultivationData.LifecycleState(
                            data.ageTicks(), player.level().getDayTime(), data.maxLifespanYears(),
                            0, 0.0f,
                            data.lifecycle().hasNirvanaShield(),
                            data.lifecycle().immortalTraitExpireTick(),
                            data.lifecycle().lastNirvanaTriggerTick()
                    ));
            saveAndSync(player, next);
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 0.7f);
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.breakthrough_failed",
                    Math.round(nextPity)).withStyle(ChatFormatting.RED));
            return new BreakthroughOutcome(true, false, false, realm, data.subStage(), realm, data.subStage(), chance, data.foundationGrade(), data.goldenCoreGrade());
        }
    }

    public static void triggerReincarnation(ServerPlayer player, boolean naturalOldAge) {
        PlayerCultivationData old = getData(player);
        int nextLifespan = rollInitialLifespan(player.getRandom());
        int nextCount = old.reincarnationCount() + 1;
        long ticksPerYear = AewcysImmortalityConfig.ticksPerYear();

        PlayerCultivationData reset = new PlayerCultivationData(
                new PlayerCultivationData.IdentityState(
                        StartMode.UNDECIDED, false, PlayerCultivationData.BALANCED_ROOTS, 100, nextCount, true
                ),
                PlayerCultivationData.ProgressionState.DEFAULT,
                new PlayerCultivationData.LifecycleState(
                        16 * ticksPerYear, player.level().getDayTime(), nextLifespan,
                        0, 0.0f, false, 0L, -1L
                )
        );
        saveAndSync(player, reset);
        NeoForge.EVENT_BUS.post(new CultivationEvents.ReincarnationEvent(player, nextCount, old.realm(), nextLifespan));
        if (!player.getInventory().contains(new ItemStack(AewcysImmortalityRegistries.GUIDING_JADE_SLIP.get()))) {
            giveItemOrDrop(player, new ItemStack(AewcysImmortalityRegistries.GUIDING_JADE_SLIP.get()));
        }
        player.setHealth(player.getMaxHealth());
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 0.85f);
        player.sendSystemMessage(Component.translatable(
                naturalOldAge ? "message.aewcys_immortality.reincarnation_natural" : "message.aewcys_immortality.reincarnation_forced",
                nextCount, nextLifespan
        ).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    public static void debugSetRealm(ServerPlayer player, CultivationRealm realm, int subStage) {
        PlayerCultivationData data = getData(player);
        int clampedSub = realm == CultivationRealm.MORTAL ? 0 : Mth.clamp(subStage, 0, 3);
        int extraLifespan = 0;
        for (int r = data.realm().level() + 1; r <= realm.level(); r++) {
            extraLifespan += CultivationRealm.fromLevel(r).lifespanBonusYears();
        }
        int nextLifespan = Math.max(data.maxLifespanYears(), 90 + extraLifespan);
        FoundationGrade fGrade = realm.level() >= 2
                ? (data.foundationGrade() == FoundationGrade.NONE ? FoundationGrade.EARTH_DAO : data.foundationGrade())
                : FoundationGrade.NONE;
        int coreGrade = realm.level() >= 3 ? (data.goldenCoreGrade() == 0 ? 5 : data.goldenCoreGrade()) : 0;

        PlayerCultivationData next = data
                .withIdentity(new PlayerCultivationData.IdentityState(
                        data.startMode() == StartMode.UNDECIDED ? StartMode.NORMAL : data.startMode(),
                        true, data.spiritRoots(), data.aptitude(), data.reincarnationCount(), data.starterItemsGranted()
                ))
                .withProgression(new PlayerCultivationData.ProgressionState(
                        realm, clampedSub, 0.0, Math.max(data.spiritEnergy(), realm.baseMaxSpiritEnergy()),
                        data.foundationStability(), fGrade, coreGrade,
                        data.pillToxicity(), data.bodyTemper(), data.breakthroughPity(),
                        data.meditating(), data.qiShieldEnabled(), data.lightBodyEnabled()
                ))
                .withLifecycle(new PlayerCultivationData.LifecycleState(
                        data.ageTicks(), player.level().getDayTime(), nextLifespan,
                        data.lifecycle().breakthroughBoostTier(),
                        data.lifecycle().breakthroughBoostStrength(),
                        data.lifecycle().hasNirvanaShield(),
                        data.lifecycle().immortalTraitExpireTick(),
                        data.lifecycle().lastNirvanaTriggerTick()
                ));
        saveAndSync(player, next);
    }

    private static void giveItemOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
