package com.aewcys.immortality.logic;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationEvents;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.GongfaDefinition;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.item.SpiritStoneItem;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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

    private record PendingOrbAnnouncement(long announceAtGameTime, boolean newlyTested) {
    }

    private static final Map<UUID, PendingOrbAnnouncement> PENDING_ORB_ANNOUNCEMENTS = new ConcurrentHashMap<>();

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

    public static double getRealmBaseHealth(int realmLevel) {
        return switch (realmLevel) {
            case 0 -> 20.0;
            case 1 -> 35.0;
            case 2 -> 80.0;
            case 3 -> 200.0;
            case 4 -> 480.0;
            case 5 -> 980.0;
            case 6 -> 1850.0;
            default -> 3200.0;
        };
    }

    public static double getRealmBasePowerMultiplier(int realmLevel) {
        return switch (realmLevel) {
            case 0 -> 1.0;
            case 1 -> 1.6;
            case 2 -> 3.2;
            case 3 -> 6.5;
            case 4 -> 13.0;
            case 5 -> 26.0;
            case 6 -> 55.0;
            default -> 120.0;
        };
    }

    public static double getSubStageHealthFactor(int realmLevel, int subStage) {
        if (realmLevel <= 0) {
            return 1.0;
        }
        return switch (Mth.clamp(subStage, 0, 3)) {
            case 1 -> 1.10;
            case 2 -> 1.20;
            case 3 -> 1.35;
            default -> 1.0;
        };
    }

    public static double getSubStagePowerFactor(int realmLevel, int subStage) {
        if (realmLevel <= 0) {
            return 1.0;
        }
        return switch (Mth.clamp(subStage, 0, 3)) {
            case 1 -> 1.08;
            case 2 -> 1.18;
            case 3 -> 1.30;
            default -> 1.0;
        };
    }

    public static double getPhysicalMitigation(PlayerCultivationData data, com.aewcys.immortality.api.WorldCultivationRules rules) {
        double effPhys = PlayerCultivationData.StatsState.effectivePoints(data.stats().physique());
        return Math.min(0.60, effPhys * 0.012 * rules.statPointEffectScale());
    }

    public static double computeQualityBonusPoints(FoundationGrade fGrade, int coreGrade,
                                                   com.aewcys.immortality.api.WorldCultivationRules rules) {
        if (!rules.grantQualityBonusPoints()) {
            return 0;
        }
        int bonus = 0;
        if (fGrade == FoundationGrade.HEAVEN_DAO) {
            bonus += 2;
        } else if (fGrade == FoundationGrade.EARTH_DAO) {
            bonus += 1;
        }
        if (coreGrade >= 1 && coreGrade <= 3) {
            bonus += 2;
        } else if (coreGrade >= 4 && coreGrade <= 6) {
            bonus += 1;
        }
        return bonus;
    }

    public static void recalculateAttributes(ServerPlayer player, PlayerCultivationData data) {
        CultivationRealm realm = data.realm();
        int rLevel = realm.level();
        FoundationGrade fGrade = data.foundationGrade();
        BodyElement.RootClassification rc = data.rootClassification();
        PlayerCultivationData.DaoState dao = data.dao();
        PlayerCultivationData.StatsState st = data.stats();
        var rules = WorldRulesSavedData.getCurrent(player.serverLevel());
        float statScale = rules.statPointEffectScale();

        double effPhys = PlayerCultivationData.StatsState.effectivePoints(st.physique());
        double effSense = PlayerCultivationData.StatsState.effectivePoints(st.spiritSense());
        double effQi = PlayerCultivationData.StatsState.effectivePoints(st.qiSea());
        double effDao = PlayerCultivationData.StatsState.effectivePoints(st.daoHeart());

        long now = player.level().getGameTime();
        boolean daoResonance = data.lifecycle().immortalTraitExpireTick() > now;
        boolean mindsetLocked = dao.isMindsetLocked(now);
        boolean calmMind = mindsetLocked || dao.isOptimalMindset();
        boolean chaoticMind = !mindsetLocked && (dao.mindset() < 20.0f || dao.mindset() > 85.0f);

        double insightVal = (10.0 + rLevel * 3.0 + (data.aptitude() - 100) * 0.08
                + dao.effectiveInsightBonus(now)
                + (dao.hongmengPhysique() ? 10.0 : 0.0))
                * (1.0 + effDao * 0.025 * statScale);

        double maxSpirit = (realm.baseMaxSpiritEnergy() * fGrade.spiritCapMultiplier() * rules.spiritScale()
                + data.bodyTemper() * 1.5
                + dao.bonusMaxSpirit()
                + (data.goldenCoreGrade() > 0 ? (10 - data.goldenCoreGrade()) * 80.0 : 0.0))
                * (dao.hongmengPhysique() ? 1.15 : 1.0)
                * (1.0 + effQi * 0.04 * statScale);
        double regen = realm.baseSpiritRegenPerSec() * rules.spiritScale()
                * (0.8 + data.aptitude() / 250.0)
                * (daoResonance ? 1.20 : 1.0)
                * (dao.hongmengPhysique() ? 1.15 : 1.0)
                * (1.0 + effQi * 0.035 * statScale);
        GongfaDefinition equippedGongfa = data.equippedGongfa();
        double gongfaMult = equippedGongfa != null ? equippedGongfa.effectiveMultiplierForRealm(realm) : 1.0;
        double speed = rc.grade().cultivationMultiplier() * fGrade.cultivationBonusMultiplier() * (data.aptitude() / 100.0)
                * gongfaMult
                * (1.0 + Math.max(0.0, (insightVal - 10.0) * 0.01))
                * (calmMind ? 1.12 : (chaoticMind ? 0.85 : 1.0))
                * (daoResonance ? 1.25 : 1.0)
                * (1.0 + effDao * 0.035 * statScale);
        if (data.pillToxicity() >= 50.0f) {
            speed *= 0.75;
        }
        double sense = (realm.baseSenseRange() + (data.foundationStability() >= 80.0f && rLevel >= 2 ? 4.0 : 0.0))
                * (1.0 + effSense * 0.04 * statScale);
        double spellPow = getRealmBasePowerMultiplier(rLevel) * getSubStagePowerFactor(rLevel, data.subStage())
                * rules.powerScale()
                * (1.0 + (data.aptitude() - 100) * 0.002)
                * (calmMind ? 1.08 : (chaoticMind ? 0.90 : 1.0))
                * (dao.hongmengPhysique() ? 1.20 : 1.0)
                * (daoResonance ? 1.25 : 1.0)
                * (1.0 + effSense * 0.04 * statScale);
        double toxResBonus = (1.0 + rLevel * 0.08 + (dao.hongmengPhysique() ? 0.35 : 0.0))
                * (1.0 + effDao * 0.03 * statScale) - 1.0;
        double tribMit = Math.min(0.85, (rLevel >= 5 ? (rLevel - 4) * 0.05 : 0.0)
                + (dao.hongmengPhysique() ? 0.10 : 0.0)
                + (daoResonance ? 0.12 : 0.0)
                + dao.effectiveTribulationWard(now)
                + effDao * 0.008 * statScale);

        setAttrModifier(player, AewcysImmortalityRegistries.MAX_SPIRIT_ENERGY, MOD_MAX_SPIRIT, maxSpirit);
        setAttrModifier(player, AewcysImmortalityRegistries.SPIRIT_REGEN, MOD_SPIRIT_REGEN, regen);
        setAttrModifier(player, AewcysImmortalityRegistries.CULTIVATION_SPEED, MOD_CULTIVATION_SPEED, speed - 1.0);
        setAttrModifier(player, AewcysImmortalityRegistries.SPIRITUAL_SENSE_RANGE, MOD_SENSE_RANGE, sense);
        setAttrModifier(player, AewcysImmortalityRegistries.TOXICITY_RESISTANCE, MOD_TOXICITY_RES, Math.max(0.0, toxResBonus));
        setAttrModifier(player, AewcysImmortalityRegistries.TRIBULATION_MITIGATION, MOD_TRIBULATION_MIT, tribMit);
        setAttrModifier(player, AewcysImmortalityRegistries.SPELL_POWER, MOD_SPELL_POWER, Math.max(0.1, spellPow) - 1.0);
        setAttrModifier(player, AewcysImmortalityRegistries.INSIGHT, MOD_INSIGHT, Math.max(1.0, insightVal) - 10.0);

        double baseHealth = getRealmBaseHealth(rLevel) * getSubStageHealthFactor(rLevel, data.subStage());
        double scaledTotalHealth = rLevel <= 0
                ? 20.0
                : Math.min(999_999.0, baseHealth * rules.healthScale() * (1.0 + effPhys * 0.04 * statScale)
                    + data.bodyTemper() * 0.5);
        double bonusHealth = Math.max(0.0, scaledTotalHealth - 20.0);
        double bonusArmor = Math.min(20.0, rLevel * 1.6 + Math.floor(data.bodyTemper() / 20.0) + effPhys * 0.25 * statScale);
        setAttrModifier(player, Attributes.MAX_HEALTH, MOD_BODY_HEALTH, bonusHealth);
        setAttrModifier(player, Attributes.ARMOR, MOD_BODY_ARMOR, bonusArmor);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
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
        grantStarterGongfaIfMissing(player, next);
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
        return performSpiritRootTest(player, random, true);
    }

    public static PlayerCultivationData performSpiritRootTest(ServerPlayer player, RandomSource random, boolean grantStarterBookNow) {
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
        if (grantStarterBookNow) {
            giveItemOrDrop(player, GongfaDefinition.createBookStack(GongfaDefinition.YINQI_JUE));
        }
        NeoForge.EVENT_BUS.post(new CultivationEvents.SpiritRootTestedEvent(player, list, aptitude));
        return next;
    }

    /**
     * Triggers the hands-free Spirit Testing Orb ritual:
     * Immediately rolls & locks roots server-side (zero reroll exploit), starts the client's 15s (new)
     * or 5s (inspect) ceremony, and defers the result chat message + 《引气诀》 grant to Act 3.
     */
    public static void startSpiritOrbRitual(ServerPlayer player, net.minecraft.world.level.Level level) {
        if (player == null || level == null) {
            return;
        }
        if (PENDING_ORB_ANNOUNCEMENTS.containsKey(player.getUUID())) {
            return;
        }
        PlayerCultivationData current = getData(player);
        boolean newlyTested = !current.rootTested();
        PlayerCultivationData updated = newlyTested
                ? performSpiritRootTest(player, player.getRandom(), false)
                : current;

        int durationMs = newlyTested ? 15_000 : 5_000;
        long revealDelayTicks = newlyTested ? 200L : 70L; // 10.0s (Act 3 of 15s) / 3.5s (Act 3 of 5s)

        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(),
                    16, 0.45, 0.45, 0.45, 0.08);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS, 0.7f, 0.92f);

        AewcysImmortalityNetwork.sendSpiritOrbRitual(player,
                new com.aewcys.immortality.network.StartSpiritOrbRitualPayload(
                        newlyTested, durationMs, updated.spiritRoots(), updated.rootClassification().primordial()));

        long announceAt = level.getGameTime() + revealDelayTicks;
        PENDING_ORB_ANNOUNCEMENTS.put(player.getUUID(), new PendingOrbAnnouncement(announceAt, newlyTested));
    }

    public static void flushPendingOrbAnnouncement(ServerPlayer player) {
        PendingOrbAnnouncement pending = PENDING_ORB_ANNOUNCEMENTS.remove(player.getUUID());
        if (pending == null) {
            return;
        }
        PlayerCultivationData data = getData(player);
        BodyElement.RootClassification rc = data.rootClassification();
        if (player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(),
                    28, 0.45, 0.55, 0.45, 0.12);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.9f, 1.15f);
        player.sendSystemMessage(Component.translatable(
                pending.newlyTested() ? "message.aewcys_immortality.orb_tested" : "message.aewcys_immortality.orb_inspected",
                rc.grade().displayName(), data.aptitude()
        ).withStyle(ChatFormatting.AQUA));
        List<Integer> roots = data.spiritRoots();
        player.sendSystemMessage(Component.translatable("message.aewcys_immortality.orb_weights",
                roots.get(0), roots.get(1), roots.get(2), roots.get(3), roots.get(4)
        ).withStyle(ChatFormatting.GRAY));
        if (pending.newlyTested()) {
            grantStarterGongfaIfMissing(player, data);
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.orb_starter_gongfa")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    public static void cancelPendingOrbAnnouncement(ServerPlayer player) {
        PENDING_ORB_ANNOUNCEMENTS.remove(player.getUUID());
    }

    public static void grantStarterGongfaIfMissing(ServerPlayer player, PlayerCultivationData data) {
        if (data.hasLearnedGongfa(GongfaDefinition.YINQI_JUE_ID)) {
            return;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            GongfaDefinition def = GongfaDefinition.fromStack(inv.getItem(i));
            if (def != null && GongfaDefinition.YINQI_JUE_ID.equals(def.id())) {
                return;
            }
        }
        giveItemOrDrop(player, GongfaDefinition.createBookStack(GongfaDefinition.YINQI_JUE));
    }

    public static boolean learnGongfa(ServerPlayer player, GongfaDefinition def) {
        if (player == null || def == null) {
            return false;
        }
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_need_test_root")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (data.hasLearnedGongfa(def.id())) {
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_already_learned",
                    def.displayName()).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        PlayerCultivationData next = data.withGongfa(data.gongfa().withLearned(def.id()));
        saveAndSync(player, next);
        if (player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.1, player.getZ(),
                    24, 0.4, 0.45, 0.4, 0.08);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE,
                SoundSource.PLAYERS, 0.8f, 1.15f);
        player.sendSystemMessage(Component.translatable("message.aewcys_immortality.gongfa_learned",
                def.displayName()).withStyle(ChatFormatting.GOLD));
        return true;
    }

    public static boolean equipMainGongfa(ServerPlayer player, String gongfaId) {
        if (player == null) {
            return false;
        }
        PlayerCultivationData data = getData(player);
        String trimmed = gongfaId == null ? "" : gongfaId.trim();
        if (trimmed.isEmpty()) {
            if (data.gongfa().equippedMainId().isEmpty()) {
                return false;
            }
            saveAndSync(player, data.withGongfa(data.gongfa().withEquipped("")));
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_unequipped")
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        GongfaDefinition def = GongfaDefinition.get(trimmed);
        if (def == null || !data.hasLearnedGongfa(trimmed)) {
            return false;
        }
        saveAndSync(player, data.withGongfa(data.gongfa().withEquipped(trimmed)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.6f, 1.2f);
        player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_equipped",
                def.displayName()).withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    /**
     * Base meditation XP/second per realm before spirit-root, aptitude, Gongfa, and mindset multipliers.
     * Research-backed Xianxia curve (4x Heavenly vs Five-Muddled root gap; 6.25x incl. aptitude):
     * Qi Refining (1,160 XP) -> Heavenly+125 ~15 min | Triple+100 ~36 min | Five-Muddled+80 ~93 min
     * (1 Tier-1 Qi Gathering Pill saves ~5+ min for a Five-Muddled cultivator, making alchemy meaningful).
     */
    public static double getBaseMeditationXpPerSecond(CultivationRealm realm) {
        return switch (realm) {
            case MORTAL -> 0.50;
            case QI_REFINING -> 0.65;
            case FOUNDATION -> 1.15;
            case GOLDEN_CORE -> 1.90;
            case NASCENT_SOUL -> 3.00;
            case DEITY_TRANSFORM -> 4.50;
            case DAO_HARMONY -> 6.40;
            case IMMORTAL -> 9.00;
        };
    }

    public static void tickPlayer(ServerPlayer player) {
        PendingOrbAnnouncement pendingOrb = PENDING_ORB_ANNOUNCEMENTS.get(player.getUUID());
        if (pendingOrb != null && player.level().getGameTime() >= pendingOrb.announceAtGameTime()) {
            flushPendingOrbAnnouncement(player);
        }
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

        // Bigu (辟谷): Foundation+ (realm >= 2) no longer needs mortal food; Mortal & Qi Refining still eat normally.
        if (data.realm().level() >= 2 && !player.isCreative() && !player.isSpectator()) {
            var fd = player.getFoodData();
            if (fd.getFoodLevel() < 20) {
                fd.setFoodLevel(20);
            }
            if (fd.getSaturationLevel() > 0.0f) {
                fd.setSaturation(0.0f);
            }
            if (fd.getExhaustionLevel() > 0.0f) {
                fd.setExhaustion(0.0f);
            }
            if (player.hasEffect(MobEffects.HUNGER)) {
                player.removeEffect(MobEffects.HUNGER);
            }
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
            if (!data.hasEquippedMainGongfa()) {
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_required_to_meditate")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            needsSync = true;
        }

        // Post-awakening Spirit Energy regen & Putuan Meditation loop (runs every 20 ticks = 1 second)
        if (data.canCultivate() && player.tickCount % 20 == 0) {
            double maxSpirit = getMaxSpiritEnergy(player);
            double regen = player.getAttributeValue(AewcysImmortalityRegistries.SPIRIT_REGEN);
            if (data.meditating() && onPutuan) {
                regen *= 2.5;
                if (data.hasEquippedMainGongfa()) {
                    double xpGain = getBaseMeditationXpPerSecond(data.realm()) * getCultivationSpeed(player);
                    data = addXpInternal(data, xpGain);
                    if (player.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.ENCHANT,
                                player.getX(), player.getY() + 0.85, player.getZ(),
                                3, 0.35, 0.25, 0.35, 0.02);
                    }
                } else if (player.tickCount % 100 == 0) {
                    player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_required_to_meditate")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            double nextSpirit = data.realm().level() >= 1 ? Math.min(maxSpirit, data.spiritEnergy() + regen) : 0.0;
            // Slow cultivation % HP regeneration (clearly slower than alchemy healing pills)
            if (data.realm().level() >= 1 && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
                boolean outOfCombat = (player.tickCount - player.getLastHurtByMobTimestamp()) > 100;
                double pct = (data.meditating() && onPutuan) ? 0.016 : (outOfCombat ? 0.004 : 0.0);
                if (pct > 0.0) {
                    player.heal((float) Math.max(0.25, player.getMaxHealth() * pct));
                }
            }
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
        if (!data.canGainCultivationXp() || !Double.isFinite(amount) || amount <= 0.0) {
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
        if (!Double.isFinite(rawXp) || rawXp <= 0.0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            return;
        }
        if (!data.hasEquippedMainGongfa()) {
            if (fromPill) {
                player.displayClientMessage(Component.translatable("message.aewcys_immortality.gongfa_required_for_pill")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        double effective = rawXp * (fromPill ? (data.pillToxicity() >= 60.0f ? 0.65 : 1.0) : getCultivationSpeed(player));
        int oldSub = data.subStage();
        PlayerCultivationData updated = addXpInternal(data, effective);
        int subGained = Math.max(0, updated.subStage() - oldSub);
        if (subGained > 0 && updated.realm().level() >= 1) {
            int bonusPts = subGained * WorldRulesSavedData.getCurrent(player.serverLevel()).pointsPerSubStage();
            if (bonusPts > 0) {
                updated = updated.withStats(updated.stats().addPoints(bonusPts));
            }
        }
        saveAndSync(player, updated);
        if (updated.subStage() > oldSub) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.substage_up",
                    updated.realm().displayName(),
                    CultivationRealm.subStageName(updated.realm(), updated.subStage())).withStyle(ChatFormatting.GREEN));
        }
    }

    public record BreakthroughPreview(
            boolean ready,
            boolean isApex,
            CultivationRealm currentRealm,
            CultivationRealm targetRealm,
            float baseChance,
            float pillBonus,
            float stabilityBonus,
            float pityBonus,
            float mindsetAdj,
            float toxPenalty,
            float rootPenalty,
            float finalChance,
            boolean hasMatchingPill,
            float matchingBoostStrength,
            FoundationGrade projectedFoundation,
            int projectedCoreGrade
    ) {
    }

    /**
     * Pure shared breakthrough chance & quality calculation used identically by BOTH server roll
     * and client hover breakdown tooltip so displayed percentages never drift from real mechanics.
     */
    public static BreakthroughPreview computeBreakthroughPreview(PlayerCultivationData data, long nowGameTime) {
        CultivationRealm realm = data.realm();
        if (realm.isHighest() && data.subStage() >= 3) {
            return new BreakthroughPreview(false, true, realm, realm, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f,
                    false, 0f, data.foundationGrade(), data.goldenCoreGrade());
        }
        boolean ready = realm == CultivationRealm.MORTAL
                ? data.cultivationXp() >= 100.0 || data.lifecycle().breakthroughBoostTier() >= 1
                : data.subStage() >= 3 && data.cultivationXp() >= realm.xpRequiredForSubStage(3);
        CultivationRealm target = realm.next();
        float baseChance = Math.max(0.30f, 0.85f - realm.level() * 0.08f);
        boolean hasMatchingBoost = data.lifecycle().breakthroughBoostTier() >= target.level();
        float matchingBoostStrength = hasMatchingBoost ? data.lifecycle().breakthroughBoostStrength() : 0.0f;
        float pillBonus = hasMatchingBoost
                ? Math.min(0.45f, 0.18f * matchingBoostStrength)
                : 0.0f;
        float stabilityBonus = (data.foundationStability() - 50.0f) * 0.003f;
        float pityBonus = data.breakthroughPity() * 0.01f;
        float toxPenalty = data.pillToxicity() * 0.0025f;
        float rootPenalty = data.rootClassification().grade().breakthroughPenalty();
        boolean lockedMind = data.dao().isMindsetLocked(nowGameTime) || data.dao().hongmengPhysique();
        float mindsetAdj = lockedMind || data.dao().isOptimalMindset()
                ? 0.04f
                : ((data.mindset() < 20.0f || data.mindset() > 85.0f) ? -0.06f : 0.0f);
        float finalChance = Mth.clamp(baseChance + pillBonus + stabilityBonus + pityBonus + mindsetAdj - toxPenalty - rootPenalty, 0.10f, 1.0f);

        FoundationGrade projFGrade = data.foundationGrade();
        if (target == CultivationRealm.FOUNDATION) {
            float score = data.foundationStability() + (matchingBoostStrength * 18.0f) - data.pillToxicity() * 0.4f;
            if (score >= 100.0f && matchingBoostStrength >= 1.55f) {
                projFGrade = FoundationGrade.HEAVEN_DAO;
            } else if (score >= 70.0f) {
                projFGrade = FoundationGrade.EARTH_DAO;
            } else {
                projFGrade = FoundationGrade.MORTAL_DAO;
            }
        }
        int projCoreGrade = data.goldenCoreGrade();
        if (target == CultivationRealm.GOLDEN_CORE) {
            float score = data.foundationStability() + matchingBoostStrength * 15.0f - data.pillToxicity() * 0.3f;
            projCoreGrade = Mth.clamp(10 - Math.round(score / 13.0f), 1, 9);
        }
        return new BreakthroughPreview(ready, false, realm, target, baseChance, pillBonus, stabilityBonus,
                pityBonus, mindsetAdj, toxPenalty, rootPenalty, finalChance, hasMatchingBoost,
                matchingBoostStrength, projFGrade, projCoreGrade);
    }

    public static BreakthroughOutcome attemptBreakthrough(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate()) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.cannot_cultivate_yet").withStyle(ChatFormatting.RED));
            return new BreakthroughOutcome(false, false, false, data.realm(), data.subStage(), data.realm(), data.subStage(), 0f, data.foundationGrade(), data.goldenCoreGrade());
        }
        BreakthroughPreview preview = computeBreakthroughPreview(data, player.level().getGameTime());
        CultivationRealm realm = preview.currentRealm();
        if (preview.isApex()) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.already_apex").withStyle(ChatFormatting.GOLD));
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), 1f, data.foundationGrade(), data.goldenCoreGrade());
        }
        if (!preview.ready()) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.xp_not_full").withStyle(ChatFormatting.YELLOW));
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), 0f, data.foundationGrade(), data.goldenCoreGrade());
        }

        CultivationRealm target = preview.targetRealm();
        float chance = preview.finalChance();
        var preEvent = new CultivationEvents.BreakthroughPreEvent(player, realm, target, chance);
        if (NeoForge.EVENT_BUS.post(preEvent).isCanceled()) {
            return new BreakthroughOutcome(false, false, false, realm, data.subStage(), realm, data.subStage(), chance, data.foundationGrade(), data.goldenCoreGrade());
        }
        chance = preEvent.getSuccessChance();

        boolean success = player.getRandom().nextFloat() <= chance;
        if (success) {
            FoundationGrade nextFGrade = preview.projectedFoundation();
            int nextCoreGrade = preview.projectedCoreGrade();

            int nextLifespan = data.maxLifespanYears() + target.lifespanBonusYears();
            var rules = WorldRulesSavedData.getCurrent(player.serverLevel());
            int awardedPts = rules.majorBreakthroughPoints(target);
            if (target == CultivationRealm.FOUNDATION) {
                awardedPts += (int) computeQualityBonusPoints(nextFGrade, 0, rules);
            } else if (target == CultivationRealm.GOLDEN_CORE) {
                awardedPts += (int) computeQualityBonusPoints(FoundationGrade.NONE, nextCoreGrade, rules);
            }
            PlayerCultivationData.StatsState nextStats = data.stats().addPoints(awardedPts);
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
                    ))
                    .withStats(nextStats);
            saveAndSync(player, next);
            // Refill spirit energy & health to new realm cap
            saveAndSync(player, next.withProgression(new PlayerCultivationData.ProgressionState(
                    target, 0, 0.0, getMaxSpiritEnergy(player),
                    next.foundationStability(), nextFGrade, nextCoreGrade, 0.0f,
                    next.bodyTemper(), 0.0f, false, next.qiShieldEnabled(), next.lightBodyEnabled()
            )));
            player.setHealth(player.getMaxHealth());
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
            float nextStability = data.foundationStability() <= 20.0f
                    ? data.foundationStability()
                    : Math.max(20.0f, data.foundationStability() - 4.0f);
            PlayerCultivationData next = data
                    .withProgression(new PlayerCultivationData.ProgressionState(
                            realm, data.subStage(), nextXp, data.spiritEnergy() * 0.3,
                            nextStability,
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

    public static void ejectAndClearLoadout(ServerPlayer player) {
        CultivationLoadoutData loadout = player.getData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
        boolean any = false;
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            if (!loadout.get(i).isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), CultivationLoadoutData.EMPTY);
        AewcysImmortalityNetwork.syncLoadout(player);
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            ItemStack oldStack = loadout.get(i);
            if (!oldStack.isEmpty()) {
                giveItemOrDrop(player, oldStack);
                NeoForge.EVENT_BUS.post(new CultivationEvents.LoadoutChangedEvent(player, i, oldStack, ItemStack.EMPTY));
            }
        }
    }

    public static void applyDeathPenalty(ServerPlayer player) {
        int mode = WorldRulesSavedData.getCurrent(player.serverLevel()).deathPenaltyMode();
        if (mode == com.aewcys.immortality.api.WorldCultivationRules.DEATH_KEEP_ALL) {
            recalculateAttributes(player, getData(player));
            AewcysImmortalityNetwork.syncCultivationData(player);
            AewcysImmortalityNetwork.syncLoadout(player);
            return;
        }
        if (mode == com.aewcys.immortality.api.WorldCultivationRules.DEATH_DROP_REALM) {
            PlayerCultivationData data = getData(player);
            var p = data.progression();
            CultivationRealm nextRealm = CultivationRealm.fromLevel(Math.max(0, p.realm().level() - 1));
            PlayerCultivationData updated = data.withProgression(new PlayerCultivationData.ProgressionState(
                    nextRealm, 0, 0.0, 0.0,
                    p.foundationStability(),
                    nextRealm.level() < 2 ? FoundationGrade.NONE : p.foundationGrade(),
                    nextRealm.level() < 3 ? 0 : p.goldenCoreGrade(),
                    p.pillToxicity(), p.bodyTemper(), 0.0f,
                    false, p.qiShieldEnabled(), p.lightBodyEnabled()
            ));
            saveAndSync(player, updated);
            player.setHealth(player.getMaxHealth());
            AewcysImmortalityNetwork.syncLoadout(player);
            if (p.realm() == CultivationRealm.MORTAL) {
                player.sendSystemMessage(Component.translatable("message.aewcys_immortality.death_drop_mortal")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                player.sendSystemMessage(Component.translatable("message.aewcys_immortality.death_drop_realm",
                        nextRealm.displayName()).withStyle(ChatFormatting.YELLOW));
            }
            return;
        }
        // Default: DEATH_REINCARNATE (一死重修)
        triggerReincarnation(player, false);
    }

    public static void triggerReincarnation(ServerPlayer player, boolean naturalOldAge) {
        cancelPendingOrbAnnouncement(player);
        SpiritStoneItem.abortOrFinalizeSession(player);
        FlightHandler.onPlayerDimensionOrRespawn(player);
        ejectAndClearLoadout(player);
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
        var rules = WorldRulesSavedData.getCurrent(player.serverLevel());
        int expectedTotal = 0;
        for (int r = 1; r <= realm.level(); r++) {
            expectedTotal += rules.majorBreakthroughPoints(CultivationRealm.fromLevel(r));
            if (r < realm.level()) {
                expectedTotal += 3 * rules.pointsPerSubStage();
            } else {
                expectedTotal += clampedSub * rules.pointsPerSubStage();
            }
        }
        expectedTotal += (int) computeQualityBonusPoints(fGrade, coreGrade, rules);
        int curTotal = next.stats().totalAllocated() + next.stats().unspentPoints();
        if (realm == CultivationRealm.MORTAL) {
            next = next.withStats(PlayerCultivationData.StatsState.DEFAULT);
        } else if (expectedTotal > curTotal) {
            next = next.withStats(next.stats().addPoints(expectedTotal - curTotal));
        }
        saveAndSync(player, next);
        player.setHealth(player.getMaxHealth());
    }

    private static void giveItemOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
