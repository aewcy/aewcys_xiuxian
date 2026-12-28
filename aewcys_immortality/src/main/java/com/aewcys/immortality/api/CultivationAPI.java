package com.aewcys.immortality.api;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.network.AewcysImmortalityNetwork;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

/**
 * Public cross-mod API exposed by aewcys_immortality for modular Xianxia integrations
 * (such as aewcys_alchemy pills, array formations, artifacts, and future technique/spell mods).
 */
public final class CultivationAPI {
    public record SpellCastResult(boolean allowed, double effectivePower, double spiritCostPaid, String denyReasonKey) {
    }

    private CultivationAPI() {
    }

    public static PlayerCultivationData getData(Player player) {
        return CultivationLogic.getData(player);
    }

    public static double getMaxSpiritEnergy(Player player) {
        return CultivationLogic.getMaxSpiritEnergy(player);
    }

    public static int getRealmLevel(Player player) {
        return getData(player).realm().level();
    }

    public static boolean hasEquippedMainGongfa(Player player) {
        return getData(player).hasEquippedMainGongfa();
    }

    public static String getEquippedGongfaId(Player player) {
        return getData(player).gongfa().equippedMainId();
    }

    public static double getSpellPower(Player player) {
        return getSpellPower(player, -1);
    }

    public static double getSpellPower(Player player, int elementIndex) {
        AttributeInstance inst = player.getAttribute(AewcysImmortalityRegistries.SPELL_POWER);
        double base = inst != null ? inst.getValue() : 1.0;
        PlayerCultivationData data = getData(player);
        double elemFactor = 1.0;
        if (elementIndex >= 0 && elementIndex < 5) {
            int affinityPct = data.dao().affinity(elementIndex);
            int rootWeight = data.spiritRoots().get(elementIndex);
            elemFactor += affinityPct * 0.005 + Math.max(0, rootWeight - 200) * 0.0004;
        }
        return base * elemFactor;
    }

    public static double getInsight(Player player) {
        AttributeInstance inst = player.getAttribute(AewcysImmortalityRegistries.INSIGHT);
        return inst != null ? inst.getValue() : 10.0;
    }

    public static float getMindset(Player player) {
        return getData(player).mindset();
    }

    public static int getElementAffinity(Player player, int elementIndex) {
        return getData(player).dao().affinity(elementIndex);
    }

    public static double getEffectiveAttackMultiplier(Player player) {
        PlayerCultivationData data = getData(player);
        int realm = data.realm().level();
        if (!data.canCultivate() || realm <= 0) {
            return 1.0;
        }
        com.aewcys.immortality.api.WorldCultivationRules rules =
                player instanceof ServerPlayer sp
                        ? com.aewcys.immortality.logic.WorldRulesSavedData.getCurrent(sp.serverLevel())
                        : com.aewcys.immortality.client.ClientCultivationCache.getWorldRules();
        double effSharp = PlayerCultivationData.StatsState.effectivePoints(data.stats().sharpness());
        double realmPow = CultivationLogic.getRealmBasePowerMultiplier(realm)
                * CultivationLogic.getSubStagePowerFactor(realm, data.subStage())
                * rules.powerScale();
        double fullMult = realmPow * (1.0 + effSharp * 0.04 * rules.statPointEffectScale())
                + Math.min(0.40, data.bodyTemper() * 0.0015);
        double bonus = Math.max(0.0, fullMult - 1.0);
        return 1.0 + bonus * data.tuning().attackPowerScale();
    }

    public static float getEffectiveMiningSpeedMultiplier(Player player) {
        PlayerCultivationData data = getData(player);
        int realm = data.realm().level();
        if (!data.canCultivate() || realm <= 0) {
            return 1.0f;
        }
        com.aewcys.immortality.api.WorldCultivationRules rules =
                player instanceof ServerPlayer sp
                        ? com.aewcys.immortality.logic.WorldRulesSavedData.getCurrent(sp.serverLevel())
                        : com.aewcys.immortality.client.ClientCultivationCache.getWorldRules();
        double effSharp = PlayerCultivationData.StatsState.effectivePoints(data.stats().sharpness());
        float rawBonus = (float) Math.min(4.0, realm * 0.16 + effSharp * 0.025 * rules.statPointEffectScale()
                + Math.min(0.60, data.bodyTemper() * 0.002));
        return 1.0f + rawBonus * data.tuning().miningSpeedScale();
    }

    public static CultivationLoadoutData getLoadout(Player player) {
        return player.getData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
    }

    public static ItemStack getLoadoutSlot(Player player, int slot) {
        return getLoadout(player).get(slot);
    }

    public static boolean setLoadoutSlot(ServerPlayer player, int slot, ItemStack stack) {
        if (slot < 0 || slot >= CultivationLoadoutData.SLOT_COUNT) {
            return false;
        }
        ItemStack nextStack = stack == null ? ItemStack.EMPTY : stack.copy();
        if (slot == CultivationLoadoutData.SLOT_SWORD && !nextStack.isEmpty() && !nextStack.is(ItemTags.SWORDS)) {
            return false;
        }
        CultivationLoadoutData current = getLoadout(player);
        ItemStack oldStack = current.get(slot);
        CultivationLoadoutData updated = current.withSlot(slot, nextStack);
        player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), updated);
        AewcysImmortalityNetwork.syncLoadout(player);
        NeoForge.EVENT_BUS.post(new CultivationEvents.LoadoutChangedEvent(player, slot, oldStack, nextStack));
        return true;
    }

    public static void addCultivationXp(ServerPlayer player, double amount, boolean fromPill) {
        CultivationLogic.addCultivationXp(player, amount, fromPill);
    }

    public static void boostSpiritRoot(ServerPlayer player, int elementIndex, int delta) {
        if (elementIndex < 0 || elementIndex >= 5 || delta <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        int[] updatedRoots = BodyElement.applySpiritRootBoost1000(BodyElement.toArray(data.spiritRoots()), elementIndex, delta);
        PlayerCultivationData next = data.withIdentity(new PlayerCultivationData.IdentityState(
                data.startMode() == StartMode.UNDECIDED ? StartMode.NORMAL : data.startMode(),
                true,
                BodyElement.normalizeToList(updatedRoots),
                data.aptitude(),
                data.reincarnationCount(),
                data.starterItemsGranted()
        ));
        CultivationLogic.saveAndSync(player, next);
    }

    public static void purifySpiritRoots(ServerPlayer player, int reduction) {
        PlayerCultivationData data = getData(player);
        int[] purified = BodyElement.purifyWeakestRoot1000(BodyElement.toArray(data.spiritRoots()), reduction);
        PlayerCultivationData next = data.withIdentity(new PlayerCultivationData.IdentityState(
                data.startMode(),
                data.rootTested(),
                BodyElement.normalizeToList(purified),
                data.aptitude(),
                data.reincarnationCount(),
                data.starterItemsGranted()
        ));
        CultivationLogic.saveAndSync(player, next);
    }

    public static void addLifespanYears(ServerPlayer player, int years) {
        if (years <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var lc = data.lifecycle();
        int nextLifespan = (int) Math.min(10_000_000L, (long) lc.maxLifespanYears() + years);
        PlayerCultivationData next = data.withLifecycle(new PlayerCultivationData.LifecycleState(
                lc.ageTicks(), lc.lastWorldTime(), nextLifespan,
                lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                lc.hasNirvanaShield(), lc.immortalTraitExpireTick(), lc.lastNirvanaTriggerTick()
        ));
        CultivationLogic.saveAndSync(player, next);
    }

    public static void addToxicity(ServerPlayer player, float amount) {
        if (!Float.isFinite(amount) || amount <= 0.0f) {
            return;
        }
        PlayerCultivationData data = getData(player);
        double res = Math.max(0.25, player.getAttributeValue(AewcysImmortalityRegistries.TOXICITY_RESISTANCE));
        float actual = (float) (amount / res);
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                Math.min(150.0f, p.pillToxicity() + actual), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void cleanseToxicity(ServerPlayer player, float amount) {
        if (!Float.isFinite(amount) || amount <= 0.0f) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                Math.max(0.0f, p.pillToxicity() - amount), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void addFoundationStability(ServerPlayer player, float amount) {
        if (!Float.isFinite(amount) || amount == 0.0f) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                Mth.clamp(p.foundationStability() + amount, 0.0f, 150.0f),
                p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void addBodyTemper(ServerPlayer player, float amount) {
        if (!Float.isFinite(amount) || amount <= 0.0f) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), Math.min(100_000.0f, p.bodyTemper() + amount), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void applyBreakthroughPillBoost(ServerPlayer player, int targetRealmLevel, float efficacyScale) {
        if (!Float.isFinite(efficacyScale)) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var lc = data.lifecycle();
        int nextTier = Math.max(lc.breakthroughBoostTier(), Mth.clamp(targetRealmLevel, 1, 7));
        float clampedScale = Mth.clamp(efficacyScale, 0.5f, 10.0f);
        float nextStr = nextTier > lc.breakthroughBoostTier()
                ? clampedScale
                : Math.max(lc.breakthroughBoostStrength(), clampedScale);
        CultivationLogic.saveAndSync(player, data.withLifecycle(new PlayerCultivationData.LifecycleState(
                lc.ageTicks(), lc.lastWorldTime(), lc.maxLifespanYears(),
                nextTier, nextStr, lc.hasNirvanaShield(), lc.immortalTraitExpireTick(), lc.lastNirvanaTriggerTick()
        )));
    }

    public static void grantHeavenImmortalTrait(ServerPlayer player, int pillTier, float efficacyScale) {
        float safeScale = Float.isFinite(efficacyScale) ? Mth.clamp(efficacyScale, 0.25f, 10.0f) : 1.0f;
        PlayerCultivationData data = getData(player);
        var lc = data.lifecycle();
        boolean nirvana = lc.hasNirvanaShield() || pillTier >= 7;
        long duration = Math.round(2400L * Math.max(1.0f, safeScale));
        long expireTick = Math.max(lc.immortalTraitExpireTick(), player.level().getGameTime() + duration);
        CultivationLogic.saveAndSync(player, data.withLifecycle(new PlayerCultivationData.LifecycleState(
                lc.ageTicks(), lc.lastWorldTime(), lc.maxLifespanYears(),
                lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                nirvana, expireTick, lc.lastNirvanaTriggerTick()
        )));
        NeoForge.EVENT_BUS.post(new CultivationEvents.PillTraitTriggeredEvent(player, pillTier, efficacyScale, nirvana && !lc.hasNirvanaShield()));
        if (nirvana && !lc.hasNirvanaShield()) {
            player.sendSystemMessage(Component.translatable("message.aewcys_immortality.nirvana_shield_granted")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    public static void clearAllToxicity(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        if (data.pillToxicity() <= 0.0f) {
            return;
        }
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy(),
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                0.0f, p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static void addPermanentMaxSpirit(ServerPlayer player, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                d.mindset(), d.mindsetLockExpireTick(), d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), Math.min(200_000.0, d.bonusMaxSpirit() + amount),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
    }

    public static void addInsight(ServerPlayer player, int amount) {
        if (amount == 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                d.mindset(), d.mindsetLockExpireTick(), Math.max(0, d.bonusInsight() + amount),
                d.timedInsightBonus(), d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
    }

    public static void applyTimedInsightBuff(ServerPlayer player, int amount, int durationTicks) {
        if (amount <= 0 || durationTicks <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        long now = player.level().getGameTime();
        int nextBonus = d.timedInsightExpireTick() > now ? Math.max(d.timedInsightBonus(), amount) : amount;
        long nextExpire = Math.max(d.timedInsightExpireTick(), now + durationTicks);
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                d.mindset(), d.mindsetLockExpireTick(), d.bonusInsight(),
                nextBonus, nextExpire, d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
    }

    public static void adjustMindset(ServerPlayer player, float delta) {
        if (!Float.isFinite(delta) || Math.abs(delta) < 1.0e-4f) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        long now = player.level().getGameTime();
        float old = d.mindset();
        float target = Mth.clamp(old + delta, 0.0f, 100.0f);
        if (d.isMindsetLocked(now)) {
            target = Mth.clamp(target, PlayerCultivationData.DaoState.MINDSET_OPTIMAL_MIN,
                    PlayerCultivationData.DaoState.MINDSET_OPTIMAL_MAX);
        }
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                target, d.mindsetLockExpireTick(), d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
        if (Math.abs(target - old) >= 0.5f) {
            NeoForge.EVENT_BUS.post(new CultivationEvents.MindsetChangedEvent(player, old, target));
        }
    }

    public static void convergeMindsetTowardNeutral(ServerPlayer player, float stepStrength, float suppressAmount) {
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        float old = d.mindset();
        float neutralCenter = 52.5f;
        float diff = neutralCenter - old;
        float totalPull = Math.max(0.0f, stepStrength) + Math.max(0.0f, suppressAmount);
        float next = Math.abs(diff) <= totalPull ? neutralCenter : old + Math.signum(diff) * totalPull;
        if (Math.abs(next - old) < 1.0e-4f) {
            return;
        }
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                next, d.mindsetLockExpireTick(), d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
        if (Math.abs(next - old) >= 0.5f) {
            NeoForge.EVENT_BUS.post(new CultivationEvents.MindsetChangedEvent(player, old, next));
        }
    }

    public static void lockMindsetOptimal(ServerPlayer player, int durationTicks) {
        if (durationTicks <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        long now = player.level().getGameTime();
        float old = d.mindset();
        float lockedVal = Mth.clamp(old, PlayerCultivationData.DaoState.MINDSET_OPTIMAL_MIN,
                PlayerCultivationData.DaoState.MINDSET_OPTIMAL_MAX);
        long nextExpire = Math.max(d.mindsetLockExpireTick(), now + durationTicks);
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                lockedVal, nextExpire, d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), d.elementAffinities()
        )));
        if (Math.abs(lockedVal - old) >= 0.5f) {
            NeoForge.EVENT_BUS.post(new CultivationEvents.MindsetChangedEvent(player, old, lockedVal));
        }
    }

    public static void applyTribulationWardBuff(ServerPlayer player, float mitigationBonus, int durationTicks) {
        if (!Float.isFinite(mitigationBonus) || mitigationBonus <= 0.0f || durationTicks <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        long now = player.level().getGameTime();
        float nextWard = d.tribulationWardExpireTick() > now
                ? Math.max(d.tribulationWardBonus(), mitigationBonus)
                : mitigationBonus;
        long nextExpire = Math.max(d.tribulationWardExpireTick(), now + durationTicks);
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                d.mindset(), d.mindsetLockExpireTick(), d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                Math.min(0.60f, nextWard), nextExpire,
                d.hongmengPhysique(), d.elementAffinities()
        )));
    }

    public static void grantAbsorptionShield(ServerPlayer player, float amount, int durationTicks) {
        if (!Float.isFinite(amount) || amount <= 0.0f) {
            return;
        }
        float cur = player.getAbsorptionAmount();
        float target = Math.min(40.0f, Math.max(cur, cur * 0.35f + amount));
        AttributeInstance maxAbs = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (maxAbs != null) {
            ResourceLocation modId = ResourceLocation.fromNamespaceAndPath("aewcys_immortality", "absorption_shield_cap");
            double existingBonus = maxAbs.getModifier(modId) != null ? maxAbs.getModifier(modId).amount() : 0.0;
            double newBonus = Math.max(existingBonus, target);
            maxAbs.removeModifier(modId);
            maxAbs.addTransientModifier(new AttributeModifier(modId, newBonus, AttributeModifier.Operation.ADD_VALUE));
        }
        player.setAbsorptionAmount(target);
    }

    public static void boostElementAffinity(ServerPlayer player, int elementIndex, int delta) {
        if (elementIndex < 0 || elementIndex >= 5 || delta <= 0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        List<Integer> next = new ArrayList<>(d.elementAffinities());
        next.set(elementIndex, Mth.clamp(next.get(elementIndex) + delta, 0, 200));
        CultivationLogic.saveAndSync(player, data.withDao(new PlayerCultivationData.DaoState(
                d.mindset(), d.mindsetLockExpireTick(), d.bonusInsight(), d.timedInsightBonus(),
                d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                d.hongmengPhysique(), next
        )));
    }

    public static void unlockHongmengPhysique(ServerPlayer player) {
        PlayerCultivationData data = getData(player);
        var d = data.dao();
        int[] harmonized = BodyElement.toArray(data.spiritRoots());
        for (int i = 0; i < 5; i++) {
            harmonized[i] = Math.round(harmonized[i] * 0.65f + 200 * 0.35f);
        }
        PlayerCultivationData next = data
                .withIdentity(new PlayerCultivationData.IdentityState(
                        data.startMode() == StartMode.UNDECIDED ? StartMode.NORMAL : data.startMode(),
                        true,
                        BodyElement.normalizeToList(harmonized),
                        Math.max(data.aptitude(), 135),
                        data.reincarnationCount(),
                        data.starterItemsGranted()
                ))
                .withDao(new PlayerCultivationData.DaoState(
                        d.mindset(), d.mindsetLockExpireTick(), Math.max(d.bonusInsight(), 12), d.timedInsightBonus(),
                        d.timedInsightExpireTick(), d.bonusMaxSpirit(),
                        d.tribulationWardBonus(), d.tribulationWardExpireTick(),
                        true, d.elementAffinities()
                ));
        CultivationLogic.saveAndSync(player, next);
    }

    public static SpellCastResult tryCastSpell(ServerPlayer player, ResourceLocation spellId, int elementIndex,
                                               double baseSpiritCost, float basePower) {
        PlayerCultivationData data = getData(player);
        if (!data.canCultivate() || data.realm().level() < 1) {
            return new SpellCastResult(false, 0.0, 0.0, "message.aewcys_immortality.cannot_cultivate_yet");
        }
        CultivationEvents.SpellCastPreEvent pre = new CultivationEvents.SpellCastPreEvent(
                player, spellId, elementIndex, Math.max(0.0, baseSpiritCost), Math.max(0.0f, basePower)
        );
        if (NeoForge.EVENT_BUS.post(pre).isCanceled()) {
            return new SpellCastResult(false, 0.0, 0.0, "message.aewcys_immortality.spell_canceled");
        }
        double cost = pre.getSpiritCost();
        if (cost > 0.0 && !consumeSpiritEnergy(player, cost)) {
            return new SpellCastResult(false, 0.0, 0.0, "message.aewcys_immortality.spell_no_spirit");
        }
        double effectivePower = pre.getPowerMultiplier() * getSpellPower(player, elementIndex) * data.tuning().attackPowerScale();
        NeoForge.EVENT_BUS.post(new CultivationEvents.SpellCastPostEvent(player, spellId, elementIndex, cost, effectivePower));
        return new SpellCastResult(true, effectivePower, cost, "");
    }

    /**
     * Reflection-friendly overload returning positive effectivePower on success, or -1.0 if blocked/insufficient Qi.
     */
    public static double tryCastSpellSimple(ServerPlayer player, String spellId, int elementIndex,
                                            double baseSpiritCost, float basePower) {
        ResourceLocation rl = ResourceLocation.tryParse(spellId);
        if (rl == null) {
            rl = ResourceLocation.fromNamespaceAndPath("external", "spell");
        }
        SpellCastResult res = tryCastSpell(player, rl, elementIndex, baseSpiritCost, basePower);
        return res.allowed() ? res.effectivePower() : -1.0;
    }

    public static void restoreSpiritEnergy(ServerPlayer player, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) {
            return;
        }
        PlayerCultivationData data = getData(player);
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy() + amount,
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
    }

    public static boolean consumeSpiritEnergy(ServerPlayer player, double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            return false;
        }
        if (amount == 0.0) {
            return true;
        }
        PlayerCultivationData data = getData(player);
        if (data.spiritEnergy() < amount) {
            return false;
        }
        var p = data.progression();
        CultivationLogic.saveAndSync(player, data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), p.spiritEnergy() - amount,
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        )));
        return true;
    }

    public static CultivationLogic.BreakthroughOutcome attemptBreakthrough(ServerPlayer player) {
        return CultivationLogic.attemptBreakthrough(player);
    }

    public static void debugSetRealm(ServerPlayer player, CultivationRealm realm, int subStage) {
        CultivationLogic.debugSetRealm(player, realm, subStage);
    }

    public static void debugSetAgeYears(ServerPlayer player, int years) {
        PlayerCultivationData data = getData(player);
        var lc = data.lifecycle();
        long tpy = Math.max(200L, AewcysImmortalityConfig.ticksPerYear());
        long safeYears = Math.max(0L, Math.min(years, Long.MAX_VALUE / tpy));
        long ticks = safeYears * tpy;
        CultivationLogic.saveAndSync(player, data.withLifecycle(new PlayerCultivationData.LifecycleState(
                ticks, player.level().getDayTime(), lc.maxLifespanYears(),
                lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                lc.hasNirvanaShield(), lc.immortalTraitExpireTick(), lc.lastNirvanaTriggerTick()
        )));
    }

    public static void triggerReincarnation(ServerPlayer player) {
        CultivationLogic.triggerReincarnation(player, false);
    }
}
