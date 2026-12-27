package com.aewcys.alchemy.compat;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.event.PillAttributeHandler;
import com.aewcys.alchemy.item.PillItem;
import com.aewcys.alchemy.network.AewcysAlchemyNetwork;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/**
 * Zero-compile-dependency optional bridge between aewcys_alchemy and aewcys_immortality.
 * Safely no-ops when aewcys_immortality is absent, preserving standalone direct effects.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class ImmortalitySoftBridge {
    private static volatile boolean initialized = false;
    private static volatile boolean available = false;

    private static MethodHandle mhAddCultivationXp;
    private static MethodHandle mhBoostSpiritRoot;
    private static MethodHandle mhPurifySpiritRoots;
    private static MethodHandle mhBoostElementAffinity;
    private static MethodHandle mhAddLifespanYears;
    private static MethodHandle mhAddToxicity;
    private static MethodHandle mhCleanseToxicity;
    private static MethodHandle mhClearAllToxicity;
    private static MethodHandle mhAddFoundationStability;
    private static MethodHandle mhAddBodyTemper;
    private static MethodHandle mhApplyBreakthroughBoost;
    private static MethodHandle mhGrantHeavenImmortalTrait;
    private static MethodHandle mhRestoreSpiritEnergy;
    private static MethodHandle mhAddPermanentMaxSpirit;
    private static MethodHandle mhAddInsight;
    private static MethodHandle mhAdjustMindset;
    private static MethodHandle mhConvergeMindsetTowardNeutral;
    private static MethodHandle mhLockMindsetOptimal;
    private static MethodHandle mhApplyTribulationWardBuff;
    private static MethodHandle mhUnlockHongmengPhysique;

    private ImmortalitySoftBridge() {
    }

    public static boolean isModLoaded() {
        return ModList.get().isLoaded("aewcys_immortality");
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!ModList.get().isLoaded("aewcys_immortality")) {
            available = false;
            return;
        }
        try {
            Class<?> api = Class.forName("com.aewcys.immortality.api.CultivationAPI");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            mhAddCultivationXp = lookup.findStatic(api, "addCultivationXp",
                    MethodType.methodType(void.class, ServerPlayer.class, double.class, boolean.class));
            mhBoostSpiritRoot = lookup.findStatic(api, "boostSpiritRoot",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class, int.class));
            mhPurifySpiritRoots = lookup.findStatic(api, "purifySpiritRoots",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class));
            mhBoostElementAffinity = lookup.findStatic(api, "boostElementAffinity",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class, int.class));
            mhAddLifespanYears = lookup.findStatic(api, "addLifespanYears",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class));
            mhAddToxicity = lookup.findStatic(api, "addToxicity",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class));
            mhCleanseToxicity = lookup.findStatic(api, "cleanseToxicity",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class));
            mhClearAllToxicity = lookup.findStatic(api, "clearAllToxicity",
                    MethodType.methodType(void.class, ServerPlayer.class));
            mhAddFoundationStability = lookup.findStatic(api, "addFoundationStability",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class));
            mhAddBodyTemper = lookup.findStatic(api, "addBodyTemper",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class));
            mhApplyBreakthroughBoost = lookup.findStatic(api, "applyBreakthroughPillBoost",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class, float.class));
            mhGrantHeavenImmortalTrait = lookup.findStatic(api, "grantHeavenImmortalTrait",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class, float.class));
            mhRestoreSpiritEnergy = lookup.findStatic(api, "restoreSpiritEnergy",
                    MethodType.methodType(void.class, ServerPlayer.class, double.class));
            mhAddPermanentMaxSpirit = lookup.findStatic(api, "addPermanentMaxSpirit",
                    MethodType.methodType(void.class, ServerPlayer.class, double.class));
            mhAddInsight = lookup.findStatic(api, "addInsight",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class));
            mhAdjustMindset = lookup.findStatic(api, "adjustMindset",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class));
            mhConvergeMindsetTowardNeutral = lookup.findStatic(api, "convergeMindsetTowardNeutral",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class, float.class));
            mhLockMindsetOptimal = lookup.findStatic(api, "lockMindsetOptimal",
                    MethodType.methodType(void.class, ServerPlayer.class, int.class));
            mhApplyTribulationWardBuff = lookup.findStatic(api, "applyTribulationWardBuff",
                    MethodType.methodType(void.class, ServerPlayer.class, float.class, int.class));
            mhUnlockHongmengPhysique = lookup.findStatic(api, "unlockHongmengPhysique",
                    MethodType.methodType(void.class, ServerPlayer.class));
            available = true;
        } catch (Throwable t) {
            available = false;
            AewcysAlchemyMod.LOGGER.warn("Failed to bind optional aewcys_immortality API", t);
        }
    }

    @SuppressWarnings("unchecked")
    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        if (!ModList.get().isLoaded("aewcys_immortality")) {
            return;
        }
        event.enqueueWork(() -> {
            ensureInit();
            try {
                Class<? extends Event> reincCls = (Class<? extends Event>) Class.forName(
                        "com.aewcys.immortality.api.CultivationEvents$ReincarnationEvent");
                Method getPlayer = reincCls.getMethod("getPlayer");
                NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, reincCls, ev -> {
                    try {
                        if (getPlayer.invoke(ev) instanceof ServerPlayer sp) {
                            sp.setData(AewcysAlchemyRegistries.PILL_USAGE.get(), PillUsageData.EMPTY);
                            PillAttributeHandler.resetAll(sp);
                            AewcysAlchemyNetwork.syncPillUsage(sp);
                        }
                    } catch (Throwable ignored) {
                    }
                });
                AewcysAlchemyMod.LOGGER.info("aewcys_alchemy linked ReincarnationEvent listener from aewcys_immortality.");
            } catch (Throwable t) {
                AewcysAlchemyMod.LOGGER.warn("Failed to hook aewcys_immortality ReincarnationEvent", t);
            }
        });
    }

    public static void applyPillEffects(ServerPlayer player, PillItem.PillKind kind, PillQualityData quality, float scale) {
        applyPillEffects(player, kind, quality, scale, true, scale,
                Math.max(scale, quality != null ? quality.efficacyMultiplier() : scale));
    }

    public static void applyPillEffects(
            ServerPlayer player,
            PillItem.PillKind kind,
            PillQualityData quality,
            float scale,
            boolean grantPermanentBonus,
            float bonusScale
    ) {
        applyPillEffects(player, kind, quality, scale, grantPermanentBonus, bonusScale,
                Math.max(scale, quality != null ? quality.efficacyMultiplier() : scale));
    }

    public static void applyPillEffects(
            ServerPlayer player,
            PillItem.PillKind kind,
            PillQualityData quality,
            float scale,
            boolean grantPermanentBonus,
            float bonusScale,
            float traitScale
    ) {
        ensureInit();
        if (!available || player == null || kind == null) {
            return;
        }
        try {
            int tier = kind.rankLevel();
            if (kind == PillItem.PillKind.CHARRED) {
                mhAddToxicity.invokeExact(player, 8.0f);
                return;
            }
            if (kind.isSpiritRootPill()) {
                int idx = kind.element().ordinal();
                if (idx >= 0 && idx < 5) {
                    int delta = Math.max(1, Math.round(kind.rootWeightBonus() * scale));
                    int affinityDelta = Math.max(1, Math.round(kind.affinityBonus() * scale));
                    mhBoostSpiritRoot.invokeExact(player, idx, delta);
                    mhBoostElementAffinity.invokeExact(player, idx, affinityDelta);
                    mhAddToxicity.invokeExact(player, 1.5f + tier * 0.5f);
                }
                return;
            }
            switch (kind) {
                // 洗髓易体
                case STARFALL_PURIFY -> {
                    mhPurifySpiritRoots.invokeExact(player, Math.max(20, Math.round(80 * scale)));
                    mhCleanseToxicity.invokeExact(player, 15.0f * scale);
                }
                case TAIXU_SPIRIT_WASH -> {
                    mhPurifySpiritRoots.invokeExact(player, Math.max(40, Math.round(160 * scale)));
                    mhCleanseToxicity.invokeExact(player, 30.0f * scale);
                }
                case HONGMENG_PHYSIQUE -> mhUnlockHongmengPhysique.invokeExact(player);

                // 修为积累
                case QI_GATHERING, YELLOWBUD, PURPLE_SUN_CONDENSE, AZURE_LOTUS_NASCENT,
                     TIANYUAN_HARMONY_QI, ZIWEI_CREATION -> {
                    double baseXp = 65.0 * Math.pow(2.2, Math.max(0, tier - 1));
                    mhAddCultivationXp.invokeExact(player, baseXp * scale, true);
                    mhAddToxicity.invokeExact(player, 2.5f + tier * 0.8f);
                }
                // 全能奇丹：九转金丹保持不变
                case NINE_TURN -> {
                    double baseXp = 45.0 * Math.pow(2.2, Math.max(0, tier - 1));
                    mhAddCultivationXp.invokeExact(player, baseXp * scale, true);
                    mhAddToxicity.invokeExact(player, 2.5f + tier * 0.8f);
                }

                // 破境核心（渡劫飞升丹附带人物个人天劫减伤）
                case MERIDIAN_OPENING, FOUNDATION, GOLDEN_CORE, NASCENT_SOUL,
                     DEITY_TRANSFORM, DAO_HARMONY -> {
                    mhApplyBreakthroughBoost.invokeExact(player, tier, scale);
                    mhAddFoundationStability.invokeExact(player, 5.0f * scale);
                    mhAddToxicity.invokeExact(player, 3.5f + tier);
                }
                case ASCENSION_TRIBULATION -> {
                    mhApplyBreakthroughBoost.invokeExact(player, tier, scale);
                    mhAddFoundationStability.invokeExact(player, 5.0f * scale);
                    mhApplyTribulationWardBuff.invokeExact(player, Math.min(0.45f, 0.25f * scale), 2400);
                    mhAddToxicity.invokeExact(player, 3.5f + tier);
                }

                // 延年益寿
                case PURPLE_SUN_LONGEVITY -> mhAddLifespanYears.invokeExact(player, Math.max(3, Math.round(20 * scale)));
                case NINE_LEAF_LONGEVITY -> mhAddLifespanYears.invokeExact(player, Math.max(8, Math.round(65 * scale)));
                case DRAGONBLOOD_LONGEVITY -> mhAddLifespanYears.invokeExact(player, Math.max(15, Math.round(150 * scale)));
                case TAIYI_LONGEVITY -> mhAddLifespanYears.invokeExact(player, Math.max(35, Math.round(400 * scale)));

                // 清毒净煞（低阶纯清毒；T4/T5 附带心境归中；T6/T7 锁稳心境，T7 彻底清零丹毒）
                case NECTAR_DETOX -> mhCleanseToxicity.invokeExact(player, 25.0f * scale);
                case QINGLING -> mhCleanseToxicity.invokeExact(player, 36.0f * scale);
                case BIXIE -> mhCleanseToxicity.invokeExact(player, 50.0f * scale);
                case NETHER_DEMON_QUELL -> {
                    mhCleanseToxicity.invokeExact(player, 70.0f * scale);
                    mhConvergeMindsetTowardNeutral.invokeExact(player, 18.0f * scale, 0.0f);
                }
                case TAIYIN_DUST_CLEANSE -> {
                    mhCleanseToxicity.invokeExact(player, 100.0f * scale);
                    mhConvergeMindsetTowardNeutral.invokeExact(player, 30.0f * scale, 0.0f);
                }
                case GREAT_DAO_MIND -> {
                    mhCleanseToxicity.invokeExact(player, 135.0f * scale);
                    mhLockMindsetOptimal.invokeExact(player, 1800);
                }
                case TAICHU_IMMACULATE -> {
                    mhClearAllToxicity.invokeExact(player);
                    mhLockMindsetOptimal.invokeExact(player, 3600);
                }

                // 灵力滋养（T1/T2 纯回蓝；T3/T4/T5 限次加永久灵力上限，满次后仍可回蓝）
                case CONDENSED_WATER -> mhRestoreSpiritEnergy.invokeExact(player, 60.0 * scale);
                case FROSTJADE_SPIRIT -> mhRestoreSpiritEnergy.invokeExact(player, 120.0 * scale);
                case XUANCHAO_ICE -> {
                    mhRestoreSpiritEnergy.invokeExact(player, 220.0 * scale);
                    if (grantPermanentBonus && bonusScale > 0.0f) {
                        mhAddPermanentMaxSpirit.invokeExact(player, 45.0 * bonusScale);
                    }
                }
                case SPIRIT -> {
                    mhRestoreSpiritEnergy.invokeExact(player, 380.0 * scale);
                    if (grantPermanentBonus && bonusScale > 0.0f) {
                        mhAddPermanentMaxSpirit.invokeExact(player, 90.0 * bonusScale);
                    }
                }
                case XUANYIN_COLD_MARROW -> {
                    mhRestoreSpiritEnergy.invokeExact(player, 600.0 * scale);
                    if (grantPermanentBonus && bonusScale > 0.0f) {
                        mhAddPermanentMaxSpirit.invokeExact(player, 160.0 * bonusScale);
                    }
                }

                // 悟道开窍（真正增加永久悟性）
                case ENLIGHTENMENT -> {
                    mhAddInsight.invokeExact(player, Math.max(1, Math.round(3 * scale)));
                    mhAddToxicity.invokeExact(player, 2.0f);
                }
                case BODHI_ENLIGHTENMENT -> {
                    mhAddInsight.invokeExact(player, Math.max(2, Math.round(7 * scale)));
                    mhAddToxicity.invokeExact(player, 3.0f);
                }

                // 全能奇丹：紫霄神丹（附带个人护劫）/ 九霄太乙仙丹
                case VIOLET_HEAVEN -> {
                    mhRestoreSpiritEnergy.invokeExact(player, 35.0 * Math.max(1, tier) * scale);
                    mhApplyTribulationWardBuff.invokeExact(player, Math.min(0.30f, 0.15f * scale), 1800);
                }
                case TAIYI_IMMORTAL ->
                        mhRestoreSpiritEnergy.invokeExact(player, 35.0 * Math.max(1, tier) * scale);

                // 攻伐爆发：附带心境躁动（物攻 + 法攻由 PillAttributeHandler 施加）
                case CRIMSON_VIGOR -> mhAdjustMindset.invokeExact(player, 2.0f);
                case LIHUO_SURGE -> mhAdjustMindset.invokeExact(player, 4.0f);
                case THUNDERVEIN_BREAKER -> mhAdjustMindset.invokeExact(player, 5.0f);
                case CHIXIAO_SKYBURN -> mhAdjustMindset.invokeExact(player, 6.0f);
                case SOLAR_TRUEFLAME -> mhAdjustMindset.invokeExact(player, 7.0f);
                case ZIWEI_STAR_DOME -> mhAdjustMindset.invokeExact(player, 8.0f);

                // 疗伤回血 / 锻体护道 / 御风遁速：仅保留各自单一核心效果（6/7阶特质下方触发）
                default -> {
                }
            }

            if (tier >= 6) {
                mhGrantHeavenImmortalTrait.invokeExact(player, tier, traitScale);
            }
        } catch (Throwable t) {
            AewcysAlchemyMod.LOGGER.warn("Error applying aewcys_immortality pill effect for {}", kind, t);
        }
    }
}
