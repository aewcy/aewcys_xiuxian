package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.AlchemyEvents;
import com.aewcys.alchemy.api.FiveElement;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.api.PillUsageData;
import com.aewcys.alchemy.client.ClientPillUsageCache;
import com.aewcys.alchemy.compat.ImmortalitySoftBridge;
import com.aewcys.alchemy.event.PillAttributeHandler;
import com.aewcys.alchemy.network.AewcysAlchemyNetwork;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Consumable pill item mapped to the 7-tier Xianxia rank hierarchy
 * (1 凡 / 2 黄 / 3 玄 / 4 极 / 5 灵 / 6 天 / 7 仙, Immortal supreme)
 * with discrete stackable finish quality tiers ({@link PillQualityData.QualityTier}).
 */
public class PillItem extends Item {
    public enum PillKind {
        // Tier 1 凡品 (8 常规 + 5 五行灵根丹)
        VITALITY(1, FiveElement.WOOD),                 // 回元丹
        QI_GATHERING(1, FiveElement.WOOD),             // 聚气丹
        MERIDIAN_OPENING(1, FiveElement.EARTH),        // 开脉固本丹
        GALE_STRIDE(1, FiveElement.WOOD),              // 疾行风灵丹
        MORTAL_BONE_TEMPER(1, FiveElement.METAL),      // 凡品淬骨丹
        NECTAR_DETOX(1, FiveElement.WATER),            // 甘露清毒丹
        CRIMSON_VIGOR(1, FiveElement.FIRE),            // 赤阳壮气丸
        CONDENSED_WATER(1, FiveElement.WATER),         // 凝水养灵丹
        METAL_ROOT_T1(1, FiveElement.METAL, 20),       // 锐金培根丹
        WOOD_ROOT_T1(1, FiveElement.WOOD, 20),         // 青木培根丹
        WATER_ROOT_T1(1, FiveElement.WATER, 20),       // 坎水培根丹
        FIRE_ROOT_T1(1, FiveElement.FIRE, 20),         // 离火培根丹
        EARTH_ROOT_T1(1, FiveElement.EARTH, 20),       // 厚土培根丹

        // Tier 2 黄品 (8 常规 + 5 五行灵根丹)
        QINGLING(2, FiveElement.WOOD),                 // 清灵丹
        FROSTJADE_SPIRIT(2, FiveElement.WATER),        // 寒玉回灵丹
        YELLOWBUD(2, FiveElement.EARTH),               // 黄芽丹
        FOUNDATION(2, FiveElement.EARTH),              // 筑基丹
        LIHUO_SURGE(2, FiveElement.FIRE),              // 离火燃灵丹
        YELLOW_FORTIFY(2, FiveElement.EARTH),          // 黄品强身丹
        ENLIGHTENMENT(2, FiveElement.METAL),           // 启灵开窍丹
        ICEHEART_WIND(2, FiveElement.WATER),           // 冰心御风丹
        METAL_ROOT_T2(2, FiveElement.METAL, 35),       // 庚金淬根丹
        WOOD_ROOT_T2(2, FiveElement.WOOD, 35),         // 乙木淬根丹
        WATER_ROOT_T2(2, FiveElement.WATER, 35),       // 壬水淬根丹
        FIRE_ROOT_T2(2, FiveElement.FIRE, 35),         // 丙火淬根丹
        EARTH_ROOT_T2(2, FiveElement.EARTH, 35),       // 戊土淬根丹

        // Tier 3 玄品 (8 常规 + 5 五行灵根丹)
        BIXIE(3, FiveElement.WATER),                   // 辟邪丹
        DRAGONBLOOD_RESTORE(3, FiveElement.FIRE),      // 龙血大还丹
        PURPLE_SUN_CONDENSE(3, FiveElement.EARTH),     // 紫阳凝元丹
        GOLDEN_CORE(3, FiveElement.METAL),             // 结金丹
        AZURE_PLUME_WIND(3, FiveElement.WOOD),         // 青鸾御风丹
        DARKSCALE_TEMPER(3, FiveElement.METAL),        // 玄甲锻体丹
        PURPLE_SUN_LONGEVITY(3, FiveElement.EARTH),    // 紫阳驻颜丹
        XUANCHAO_ICE(3, FiveElement.WATER),            // 玄潮冰魄丹
        METAL_ROOT_T3(3, FiveElement.METAL, 65),       // 白虎锐金凝根丹
        WOOD_ROOT_T3(3, FiveElement.WOOD, 65),         // 青龙生木凝根丹
        WATER_ROOT_T3(3, FiveElement.WATER, 65),       // 玄武坎水凝根丹
        FIRE_ROOT_T3(3, FiveElement.FIRE, 65),         // 朱雀离火凝根丹
        EARTH_ROOT_T3(3, FiveElement.EARTH, 65),       // 麒麟厚土凝根丹

        // Tier 4 极品 (8 常规 + 5 五行灵根丹)
        SPIRIT(4, FiveElement.METAL),                  // 聚灵丹
        AZURE_LOTUS_NASCENT(4, FiveElement.WOOD),      // 青莲养婴丹
        NASCENT_SOUL(4, FiveElement.WOOD),             // 凝婴丹
        THUNDERVEIN_BREAKER(4, FiveElement.METAL),     // 雷纹破军丹
        BLOODJADE_BONE(4, FiveElement.FIRE),           // 血玉炼骨丹
        NETHER_DEMON_QUELL(4, FiveElement.EARTH),      // 幽冥镇魔丹
        BODHI_ENLIGHTENMENT(4, FiveElement.METAL),     // 菩提悟道丹
        XUANYIN_COLD_MARROW(4, FiveElement.WATER),     // 玄阴寒髓丹
        METAL_ROOT_T4(4, FiveElement.METAL, 110),      // 太白庚金炼根丹
        WOOD_ROOT_T4(4, FiveElement.WOOD, 110),        // 建木青灵炼根丹
        WATER_ROOT_T4(4, FiveElement.WATER, 110),      // 弱水玄阴炼根丹
        FIRE_ROOT_T4(4, FiveElement.FIRE, 110),        // 赤阳真火炼根丹
        EARTH_ROOT_T4(4, FiveElement.EARTH, 110),      // 玄黄厚土炼根丹

        // Tier 5 灵品 (8 常规 + 5 五行灵根丹)
        NINE_TURN(5, FiveElement.METAL),               // 九转金丹
        TAIXUAN_REVIVE(5, FiveElement.WOOD),           // 太玄回天丹
        DEITY_TRANSFORM(5, FiveElement.PRIMORDIAL),    // 化神丹
        CHIXIAO_SKYBURN(5, FiveElement.FIRE),          // 赤霄焚天丹
        ZHENYUE_IMMORTAL_BODY(5, FiveElement.EARTH),   // 镇岳不灭丹
        TAIYIN_DUST_CLEANSE(5, FiveElement.WATER),     // 太阴降尘丹
        NINE_LEAF_LONGEVITY(5, FiveElement.WOOD),      // 九叶延寿丹
        STARFALL_PURIFY(5, FiveElement.METAL),         // 星陨净脉丹
        METAL_ROOT_T5(5, FiveElement.METAL, 180),      // 星陨庚金衍根丹
        WOOD_ROOT_T5(5, FiveElement.WOOD, 180),        // 九叶青木衍根丹
        WATER_ROOT_T5(5, FiveElement.WATER, 180),      // 太阴葵水衍根丹
        FIRE_ROOT_T5(5, FiveElement.FIRE, 180),        // 赤霄离火衍根丹
        EARTH_ROOT_T5(5, FiveElement.EARTH, 180),      // 镇岳坤土衍根丹

        // Tier 6 天品 (8 + 异变紫霄神丹)
        TAIXU_STAR(6, FiveElement.METAL),              // 太虚星髓丹
        VIOLET_HEAVEN(6, FiveElement.PRIMORDIAL),      // 紫霄神丹（异变）
        JIUYOU_MERIDIAN(6, FiveElement.WATER),         // 九幽续脉丹
        TIANYUAN_HARMONY_QI(6, FiveElement.WOOD),      // 天元合气丹
        DAO_HARMONY(6, FiveElement.PRIMORDIAL),        // 合道丹
        SOLAR_TRUEFLAME(6, FiveElement.FIRE),          // 太阳真炎丹
        GREAT_DAO_MIND(6, FiveElement.WOOD),           // 大道明心丹
        DRAGONBLOOD_LONGEVITY(6, FiveElement.EARTH),   // 龙血长生丹
        TAIXU_SPIRIT_WASH(6, FiveElement.METAL),       // 太虚洗灵丹

        // Tier 7 仙品 (8 + 终极九霄太乙仙丹)
        TAIYI_IMMORTAL(7, FiveElement.PRIMORDIAL),     // 九霄太乙仙丹
        NIRVANA_UNDYING(7, FiveElement.FIRE),          // 涅槃不死丹
        ZIWEI_CREATION(7, FiveElement.EARTH),          // 紫微造化丹
        ASCENSION_TRIBULATION(7, FiveElement.PRIMORDIAL), // 渡劫飞升丹
        ZIWEI_STAR_DOME(7, FiveElement.EARTH),         // 紫微星穹丹
        CHAOS_SAINT_BODY(7, FiveElement.METAL),        // 混沌圣体丹
        TAICHU_IMMACULATE(7, FiveElement.WATER),       // 太初无垢仙丹
        TAIYI_LONGEVITY(7, FiveElement.WOOD),          // 太乙续命仙丹
        HONGMENG_PHYSIQUE(7, FiveElement.PRIMORDIAL),  // 鸿蒙易体仙丹

        CHARRED(0, FiveElement.NONE);                  // 废丹

        private final int rankLevel;
        private final FiveElement element;
        private final int rootWeightBonus;

        PillKind(int rankLevel, FiveElement element) {
            this(rankLevel, element, 0);
        }

        PillKind(int rankLevel, FiveElement element, int rootWeightBonus) {
            this.rankLevel = rankLevel;
            this.element = element;
            this.rootWeightBonus = rootWeightBonus;
        }

        public int rankLevel() {
            return rankLevel;
        }

        public FiveElement element() {
            return element;
        }

        public int rootWeightBonus() {
            return rootWeightBonus;
        }

        public boolean isSpiritRootPill() {
            return rootWeightBonus > 0;
        }

        public int affinityBonus() {
            if (!isSpiritRootPill()) {
                return 0;
            }
            return switch (rankLevel) {
                case 1 -> 6;
                case 2 -> 10;
                case 3 -> 15;
                case 4 -> 22;
                case 5 -> 30;
                default -> 0;
            };
        }

        /**
         * High-tier spirit replenishment pills cap permanent max-spirit gains at 1-2 doses
         * (with quality top-up), while remaining freely consumable afterward for daily mana restore.
         */
        public boolean isSoftBonusCap() {
            return this == XUANCHAO_ICE || this == SPIRIT || this == XUANYIN_COLD_MARROW;
        }

        public PillQualityData.PillTier pillTier() {
            return PillQualityData.PillTier.fromLevel(rankLevel);
        }

        /**
         * Per-pill maximum effective doses (0 = unlimited daily combat/recovery consumable).
         * Permanent stat, longevity, cultivation, breakthrough, and spirit-root pills enforce
         * tiered dose caps with high-quality top-up replacement (洗髓补差).
         */
        public int maxDoses() {
            if (isSpiritRootPill()) {
                return 3;
            }
            return switch (this) {
                // Unlimited daily recovery / buff / lower-tier cleanse & mana / speed / combat consumables
                case VITALITY, GALE_STRIDE, NECTAR_DETOX, CRIMSON_VIGOR, CONDENSED_WATER,
                     QINGLING, FROSTJADE_SPIRIT, LIHUO_SURGE, ICEHEART_WIND,
                     BIXIE, DRAGONBLOOD_RESTORE, AZURE_PLUME_WIND,
                     THUNDERVEIN_BREAKER, NETHER_DEMON_QUELL,
                     TAIXUAN_REVIVE, CHIXIAO_SKYBURN, TAIYIN_DUST_CLEANSE,
                     TAIXU_STAR, JIUYOU_MERIDIAN, SOLAR_TRUEFLAME, GREAT_DAO_MIND,
                     NIRVANA_UNDYING, ZIWEI_STAR_DOME, TAICHU_IMMACULATE,
                     CHARRED -> 0;

                // Soft-capped permanent max-spirit pills (grants permanent cap 1-2 times, still restores mana afterward)
                case XUANCHAO_ICE -> 1;
                case SPIRIT, XUANYIN_COLD_MARROW -> 2;

                // Cultivation progress pills (capped at 8 per tier to prevent AFK T1 farming)
                case QI_GATHERING, YELLOWBUD, PURPLE_SUN_CONDENSE, AZURE_LOTUS_NASCENT,
                     NINE_TURN, TIANYUAN_HARMONY_QI, ZIWEI_CREATION -> 8;

                // Breakthrough core pills (2 per realm gate)
                case MERIDIAN_OPENING, FOUNDATION, GOLDEN_CORE, NASCENT_SOUL,
                     DEITY_TRANSFORM, DAO_HARMONY, ASCENSION_TRIBULATION -> 2;

                // Permanent defense & insight pills (5 -> 4 -> 3 -> 2 by tier)
                case MORTAL_BONE_TEMPER, YELLOW_FORTIFY, ENLIGHTENMENT -> 5;
                case DARKSCALE_TEMPER, BLOODJADE_BONE, BODHI_ENLIGHTENMENT -> 4;
                case ZHENYUE_IMMORTAL_BODY, STARFALL_PURIFY -> 3;
                case CHAOS_SAINT_BODY, TAIXU_SPIRIT_WASH -> 2;

                // Longevity & supreme immortal pills
                case PURPLE_SUN_LONGEVITY -> 3;
                case NINE_LEAF_LONGEVITY, VIOLET_HEAVEN, DRAGONBLOOD_LONGEVITY -> 2;
                case TAIYI_IMMORTAL, TAIYI_LONGEVITY, HONGMENG_PHYSIQUE -> 1;
                default -> 0;
            };
        }
    }

    public static final FoodProperties PILL_FOOD = new FoodProperties.Builder()
            .alwaysEdible()
            .nutrition(1)
            .saturationModifier(0.2f)
            .build();

    private final PillKind kind;

    public PillItem(Properties properties, PillKind kind) {
        super(properties.food(PILL_FOOD));
        this.kind = kind;
    }

    public PillKind getPillKind() {
        return kind;
    }

    public int getPillRankLevel() {
        return kind.rankLevel();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        if (kind == PillKind.CHARRED) {
            return false;
        }
        if (kind.rankLevel() >= 7 || kind == PillKind.VIOLET_HEAVEN) {
            return true;
        }
        PillQualityData quality = stack.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        return quality != null && quality.qualityTier().isDaoTier();
    }

    private static void clearHarmfulEffects(LivingEntity entity) {
        List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> toRemove = new ArrayList<>();
        for (MobEffectInstance inst : entity.getActiveEffects()) {
            if (!inst.getEffect().value().isBeneficial()) {
                toRemove.add(inst.getEffect());
            }
        }
        for (var eff : toRemove) {
            entity.removeEffect(eff);
        }
    }

    /**
     * Clamps vanilla Resistance (<= IV, 80% max DR so 100% invulnerability never occurs)
     * and Health Boost / Absorption (<= V, +10 hearts max so multi-row HUD clutter never obscures chat),
     * converting excess amplifier levels cleanly into extended duration and bonus healing.
     */
    /**
     * Vanilla potion buffs (MobEffects) are disabled so pills operate purely through instant
     * recovery/cleanse and Xianxia cultivation mechanics without cluttering HUD or potion particles.
     */
    public static final boolean ENABLE_VANILLA_POTION_EFFECTS = false;

    private static void applySafePillEffect(LivingEntity entity, MobEffectInstance raw) {
        if (!ENABLE_VANILLA_POTION_EFFECTS || raw == null) {
            return;
        }
        var holder = raw.getEffect();
        int amp = raw.getAmplifier();
        int dur = raw.getDuration();
        if (holder.equals(MobEffects.DAMAGE_RESISTANCE) && amp > 3) {
            int excess = amp - 3;
            dur = Math.round(dur * (1.0f + 0.35f * excess));
            amp = 3;
        } else if (holder.equals(MobEffects.HEALTH_BOOST) && amp > 4) {
            int excess = amp - 4;
            entity.heal(4.0f * excess);
            dur = Math.round(dur * (1.0f + 0.25f * excess));
            amp = 4;
        } else if (holder.equals(MobEffects.ABSORPTION) && amp > 4) {
            int excess = amp - 4;
            dur = Math.round(dur * (1.0f + 0.30f * excess));
            amp = 4;
        }
        entity.addEffect(new MobEffectInstance(holder, dur, amp, raw.isAmbient(), raw.isVisible(), raw.showIcon()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack stack = player.getItemInHand(usedHand);
        int cap = kind.maxDoses();
        if (cap > 0 && !kind.isSoftBonusCap()) {
            PillQualityData quality = stack.getOrDefault(AewcysAlchemyRegistries.PILL_QUALITY.get(), PillQualityData.DEFAULT);
            ResourceLocation pillId = BuiltInRegistries.ITEM.getKey(this);
            PillUsageData usage = level.isClientSide()
                    ? ClientPillUsageCache.get()
                    : player.getData(AewcysAlchemyRegistries.PILL_USAGE.get());
            if (!usage.canConsumeOrTopUp(pillId, cap, quality.efficacyMultiplier())) {
                if (!level.isClientSide()) {
                    float minOld = usage.minMultiplierFor(pillId);
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_tolerance_full",
                            stack.getHoverName(), String.format(Locale.ROOT, "%.2f", minOld)), true);
                    level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.7f, 0.7f);
                }
                return InteractionResultHolder.fail(stack);
            }
        }
        return super.use(level, player, usedHand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity) {
        if (!level.isClientSide()) {
            PillQualityData quality = stack.getOrDefault(AewcysAlchemyRegistries.PILL_QUALITY.get(), PillQualityData.DEFAULT);
            float scale = quality.efficacyMultiplier();
            float bonusScale = scale;
            float traitScale = scale;
            boolean grantPermanentBonus = true;
            int ampBoost = quality.amplifierBoost();

            int cap = kind.maxDoses();
            if (cap > 0 && livingEntity instanceof Player player) {
                ResourceLocation pillId = BuiltInRegistries.ITEM.getKey(this);
                PillUsageData usage = player.getData(AewcysAlchemyRegistries.PILL_USAGE.get());
                PillUsageData.ConsumeOutcome outcome = usage.recordConsumption(pillId, cap, scale);
                if (!outcome.allowed()) {
                    if (kind.isSoftBonusCap()) {
                        grantPermanentBonus = false;
                        bonusScale = 0.0f;
                        traitScale = usage.resolveTraitScale(pillId, quality.efficacyMultiplier());
                    } else {
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_tolerance_full",
                                stack.getHoverName(), String.format(Locale.ROOT, "%.2f", outcome.previousMultiplier())), true);
                        return stack;
                    }
                } else {
                    player.setData(AewcysAlchemyRegistries.PILL_USAGE.get(), outcome.updated());
                    traitScale = outcome.updated().resolveTraitScale(pillId, quality.efficacyMultiplier());
                    if (player instanceof ServerPlayer serverPlayer) {
                        AewcysAlchemyNetwork.syncPillUsage(serverPlayer);
                    }
                    if (outcome.toppedUp()) {
                        if (kind.isSoftBonusCap()) {
                            bonusScale = scale * outcome.effectiveScaleRatio();
                        } else {
                            scale *= outcome.effectiveScaleRatio();
                        }
                        if (level instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.END_ROD,
                                    player.getX(), player.getY() + 1.1, player.getZ(),
                                    18, 0.35, 0.45, 0.35, 0.04);
                        }
                        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.75f, 1.35f);
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_top_up_success",
                                String.format(Locale.ROOT, "%.2f", outcome.previousMultiplier()),
                                String.format(Locale.ROOT, "%.2f", quality.efficacyMultiplier())), true);
                    } else {
                        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.pill_dose_recorded",
                                outcome.newCount(), cap), true);
                    }
                }
            }

            switch (kind) {
                // Tier 1 凡品
                case VITALITY -> {
                    livingEntity.heal(6.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(100 * scale), ampBoost));
                }
                case QI_GATHERING -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(240 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SATURATION, Math.round(20 * scale), 0));
                }
                case MERIDIAN_OPENING -> {
                    livingEntity.heal(3.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(260 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(180 * scale), 0));
                }
                case GALE_STRIDE -> {
                    PillAttributeHandler.applySpeedBuff(livingEntity, Math.min(PillEffectDescriptors.MAX_TIMED_SPEED_BONUS, 0.025 * scale), 700);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(300 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.JUMP, Math.round(240 * scale), 0));
                }
                case MORTAL_BONE_TEMPER -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 0.5 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(400 * scale), ampBoost));
                }
                case NECTAR_DETOX -> {
                    clearHarmfulEffects(livingEntity);
                }
                case CRIMSON_VIGOR -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 3.0 * scale, 0.15 * scale, 700);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(260 * scale), ampBoost));
                }
                case CONDENSED_WATER -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(480 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(140 * scale), ampBoost));
                }

                // Tier 2 黄品
                case QINGLING -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(320 * scale), (quality.purity() >= 83 ? 1 : 0) + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.JUMP, Math.round(320 * scale), ampBoost));
                    if (quality.purity() >= 83) {
                        applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(240 * scale), 0));
                    }
                }
                case FROSTJADE_SPIRIT -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(520 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(200 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(320 * scale), ampBoost));
                }
                case YELLOWBUD -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(480 * scale), ampBoost));
                }
                case FOUNDATION -> {
                    livingEntity.heal(8.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(720 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(420 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(420 * scale), 1 + ampBoost));
                }
                case LIHUO_SURGE -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 5.0 * scale, 0.25 * scale, 900);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(360 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(480 * scale), 0));
                }
                case YELLOW_FORTIFY -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 0.8 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(480 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(600 * scale), 1 + ampBoost));
                }
                case ENLIGHTENMENT -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(600 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(420 * scale), 1 + ampBoost));
                }
                case ICEHEART_WIND -> {
                    PillAttributeHandler.applySpeedBuff(livingEntity, Math.min(PillEffectDescriptors.MAX_TIMED_SPEED_BONUS, 0.04 * scale), 1000);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(420 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(360 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(320 * scale), ampBoost));
                }

                // Tier 3 玄品
                case BIXIE -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(480 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(360 * scale), ampBoost));
                }
                case DRAGONBLOOD_RESTORE -> {
                    livingEntity.heal(18.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(260 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(360 * scale), 0));
                }
                case PURPLE_SUN_CONDENSE -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(200 * scale), ampBoost));
                }
                case GOLDEN_CORE -> {
                    livingEntity.heal(12.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(600 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(520 * scale), 1 + ampBoost));
                }
                case AZURE_PLUME_WIND -> {
                    PillAttributeHandler.applySpeedBuff(livingEntity, Math.min(PillEffectDescriptors.MAX_TIMED_SPEED_BONUS, 0.06 * scale), 1400);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(540 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.JUMP, Math.round(540 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(480 * scale), 0));
                }
                case DARKSCALE_TEMPER -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 1.2 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(780 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(480 * scale), 1 + ampBoost));
                }
                case PURPLE_SUN_LONGEVITY -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(320 * scale), 1 + ampBoost));
                }
                case XUANCHAO_ICE -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(720 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(520 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(480 * scale), 1 + ampBoost));
                }

                // Tier 4 极品
                case SPIRIT -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(320 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(360 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(300 * scale), 1 + ampBoost));
                }
                case AZURE_LOTUS_NASCENT -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(280 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(720 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(540 * scale), 1 + ampBoost));
                }
                case NASCENT_SOUL -> {
                    livingEntity.heal(16.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1200 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(640 * scale), 1 + ampBoost));
                }
                case THUNDERVEIN_BREAKER -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 9.0 * scale, 0.40 * scale, 1200);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(600 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.JUMP, Math.round(480 * scale), 1 + ampBoost));
                }
                case BLOODJADE_BONE -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 1.8 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1100 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(900 * scale), 0));
                }
                case NETHER_DEMON_QUELL -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(640 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(900 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(520 * scale), 2 + ampBoost));
                }
                case BODHI_ENLIGHTENMENT -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(960 * scale), 0));
                }
                case XUANYIN_COLD_MARROW -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(640 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(900 * scale), 0));
                }

                // Tier 5 灵品
                case NINE_TURN -> {
                    livingEntity.heal(10.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(240 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(480 * scale), 2 + ampBoost));
                }
                case TAIXUAN_REVIVE -> {
                    livingEntity.heal(32.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(360 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(640 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(360 * scale), 2 + ampBoost));
                }
                case DEITY_TRANSFORM -> {
                    livingEntity.heal(20.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1400 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(720 * scale), 1 + ampBoost));
                }
                case CHIXIAO_SKYBURN -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 14.0 * scale, 0.60 * scale, 1500);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(1200 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(600 * scale), 1 + ampBoost));
                }
                case ZHENYUE_IMMORTAL_BODY -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 2.8 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(900 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1400 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 2 + ampBoost));
                }
                case TAIYIN_DUST_CLEANSE -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(360 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(600 * scale), 1 + ampBoost));
                }
                case NINE_LEAF_LONGEVITY -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1800 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(480 * scale), 1 + ampBoost));
                }
                case STARFALL_PURIFY -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(1200 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(720 * scale), 0));
                }

                // Tier 6 天品
                case TAIXU_STAR -> {
                    PillAttributeHandler.applySpeedBuff(livingEntity, Math.min(PillEffectDescriptors.MAX_TIMED_SPEED_BONUS, 0.10 * scale), 1800);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(600 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(720 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(800 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(600 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(320 * scale), 1 + ampBoost));
                }
                case VIOLET_HEAVEN -> {
                    livingEntity.heal(20.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(400 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(800 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(800 * scale), 0));
                }
                case JIUYOU_MERIDIAN -> {
                    livingEntity.heal(48.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(480 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(1400 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 3 + ampBoost));
                }
                case TIANYUAN_HARMONY_QI -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(900 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(420 * scale), 1 + ampBoost));
                }
                case DAO_HARMONY -> {
                    livingEntity.heal(24.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1800 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(960 * scale), 3 + ampBoost));
                }
                case SOLAR_TRUEFLAME -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 20.0 * scale, 0.85 * scale, 1800);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(1800 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 3 + ampBoost));
                }
                case GREAT_DAO_MIND -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(1600 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(1600 * scale), 0));
                }
                case DRAGONBLOOD_LONGEVITY -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(2400 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(600 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(1400 * scale), 0));
                }
                case TAIXU_SPIRIT_WASH -> {
                    clearHarmfulEffects(livingEntity);
                    livingEntity.heal(20.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(1600 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(960 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.SLOW_FALLING, Math.round(960 * scale), 0));
                }

                // Tier 7 仙品
                case TAIYI_IMMORTAL -> {
                    livingEntity.heal(28.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(520 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(960 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(960 * scale), 0));
                }
                case NIRVANA_UNDYING -> {
                    livingEntity.heal(80.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(640 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(1200 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(2400 * scale), 0));
                }
                case ZIWEI_CREATION -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(1200 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(1800 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(600 * scale), 2 + ampBoost));
                }
                case ASCENSION_TRIBULATION -> {
                    clearHarmfulEffects(livingEntity);
                    livingEntity.heal(32.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(2400 * scale), 5 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(1200 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(1800 * scale), 0));
                }
                case ZIWEI_STAR_DOME -> {
                    PillAttributeHandler.applyCombatBuff(livingEntity, 30.0 * scale, 1.20 * scale, 2400);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(1200 * scale), 3 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(1200 * scale), 4 + ampBoost));
                }
                case CHAOS_SAINT_BODY -> {
                    PillAttributeHandler.addPermanentArmor(livingEntity, 4.5 * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(2400 * scale), 5 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(1400 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(1200 * scale), 3 + ampBoost));
                }
                case TAICHU_IMMACULATE -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(1400 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(640 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(2400 * scale), 0));
                }
                case TAIYI_LONGEVITY -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(3000 * scale), 5 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(800 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(2400 * scale), 3 + ampBoost));
                }
                case HONGMENG_PHYSIQUE -> {
                    clearHarmfulEffects(livingEntity);
                    livingEntity.heal(36.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(2400 * scale), 5 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(1400 * scale), 4 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(1200 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.LUCK, Math.round(2400 * scale), 3 + ampBoost));
                }
                // 五行灵根丹（1~5 阶 × 金/木/水/火/土 = 25 种独立丹药）
                case METAL_ROOT_T1 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(240 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(200 * scale), 0));
                }
                case WOOD_ROOT_T1 -> {
                    livingEntity.heal(3.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(120 * scale), ampBoost));
                }
                case WATER_ROOT_T1 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(360 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(360 * scale), 0));
                }
                case FIRE_ROOT_T1 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(220 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(300 * scale), 0));
                }
                case EARTH_ROOT_T1 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(240 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(240 * scale), 0));
                }

                case METAL_ROOT_T2 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(360 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(320 * scale), ampBoost));
                }
                case WOOD_ROOT_T2 -> {
                    livingEntity.heal(5.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(180 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(420 * scale), ampBoost));
                }
                case WATER_ROOT_T2 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(520 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(520 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(160 * scale), ampBoost));
                }
                case FIRE_ROOT_T2 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(320 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(480 * scale), 0));
                }
                case EARTH_ROOT_T2 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(360 * scale), ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(300 * scale), ampBoost));
                }

                case METAL_ROOT_T3 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(440 * scale), 1 + ampBoost));
                }
                case WOOD_ROOT_T3 -> {
                    livingEntity.heal(8.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(240 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(640 * scale), 1 + ampBoost));
                }
                case WATER_ROOT_T3 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(720 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(720 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(220 * scale), 1 + ampBoost));
                }
                case FIRE_ROOT_T3 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(440 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(720 * scale), 0));
                }
                case EARTH_ROOT_T3 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(480 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(440 * scale), 1 + ampBoost));
                }

                case METAL_ROOT_T4 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(640 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(560 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(480 * scale), 1 + ampBoost));
                }
                case WOOD_ROOT_T4 -> {
                    livingEntity.heal(12.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(320 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(900 * scale), 2 + ampBoost));
                }
                case WATER_ROOT_T4 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(960 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(960 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(300 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(520 * scale), 1 + ampBoost));
                }
                case FIRE_ROOT_T4 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(560 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(960 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(480 * scale), 1 + ampBoost));
                }
                case EARTH_ROOT_T4 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(640 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(600 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(600 * scale), 2 + ampBoost));
                }

                case METAL_ROOT_T5 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(800 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(720 * scale), 1 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(640 * scale), 2 + ampBoost));
                }
                case WOOD_ROOT_T5 -> {
                    livingEntity.heal(16.0f * scale);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(400 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.HEALTH_BOOST, Math.round(1200 * scale), 3 + ampBoost));
                }
                case WATER_ROOT_T5 -> {
                    clearHarmfulEffects(livingEntity);
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WATER_BREATHING, Math.round(1200 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.NIGHT_VISION, Math.round(1200 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.REGENERATION, Math.round(380 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(680 * scale), 2 + ampBoost));
                }
                case FIRE_ROOT_T5 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_BOOST, Math.round(720 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Math.round(1200 * scale), 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Math.round(640 * scale), 1 + ampBoost));
                }
                case EARTH_ROOT_T5 -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Math.round(800 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.DIG_SPEED, Math.round(760 * scale), 2 + ampBoost));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.ABSORPTION, Math.round(760 * scale), 2 + ampBoost));
                }

                case CHARRED -> {
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
                    applySafePillEffect(livingEntity, new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
                }
            }
            if (livingEntity instanceof ServerPlayer serverPlayer) {
                ImmortalitySoftBridge.applyPillEffects(serverPlayer, kind, quality, scale, grantPermanentBonus, bonusScale, traitScale);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                        new AlchemyEvents.PillConsumedEvent(serverPlayer, stack.copy(), quality, scale));
            }
        }
        return super.finishUsingItem(stack, level, livingEntity);
    }

    public static ChatFormatting tierColor(PillQualityData.PillTier tier) {
        return switch (tier) {
            case MORTAL -> ChatFormatting.WHITE;
            case YELLOW -> ChatFormatting.YELLOW;
            case MYSTIC -> ChatFormatting.GREEN;
            case SUPREME -> ChatFormatting.LIGHT_PURPLE;
            case SPIRIT -> ChatFormatting.AQUA;
            case HEAVEN -> ChatFormatting.GOLD;
            case IMMORTAL -> ChatFormatting.LIGHT_PURPLE;
        };
    }

    public static ChatFormatting qualityColor(PillQualityData.QualityTier qt) {
        return switch (qt) {
            case FLAWED -> ChatFormatting.RED;
            case COARSE -> ChatFormatting.GRAY;
            case STANDARD -> ChatFormatting.WHITE;
            case FINE -> ChatFormatting.GREEN;
            case REFINED -> ChatFormatting.AQUA;
            case TRIB_ONE -> ChatFormatting.YELLOW;
            case TRIB_TWO -> ChatFormatting.GOLD;
            case DAO_INITIAL, DAO_FULL, DAO_APEX -> ChatFormatting.LIGHT_PURPLE;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        boolean linkedLoaded = ImmortalitySoftBridge.isModLoaded();

        if (kind == PillKind.CHARRED) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.charred_pill").withStyle(ChatFormatting.DARK_GRAY));
            if (linkedLoaded) {
                tooltip.addAll(PillEffectDescriptors.buildImmortalityLines(kind, 1.0f));
            }
            return;
        }
        PillQualityData.PillTier pillTier = kind.pillTier();
        Component tierComp = Component.translatable(pillTier.translationKey()).withStyle(tierColor(pillTier));
        if (kind.element() != FiveElement.NONE) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_tier_element_line",
                    tierComp, kind.element().displayName())
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_tier_line", tierComp)
                    .withStyle(ChatFormatting.GRAY));
        }

        PillQualityData quality = stack.get(AewcysAlchemyRegistries.PILL_QUALITY.get());
        float scale = quality != null ? quality.efficacyMultiplier() : 1.0f;

        if (kind.isSpiritRootPill()) {
            int scaledWeight = Math.max(1, Math.round(kind.rootWeightBonus() * scale));
            if (linkedLoaded) {
                int scaledAffinity = Math.max(1, Math.round(kind.affinityBonus() * scale));
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_root_boost_affinity_line",
                        kind.element().displayName(), scaledWeight, scaledAffinity)
                        .withStyle(ChatFormatting.GOLD));
            } else {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_root_boost_line",
                        kind.element().displayName(), scaledWeight)
                        .withStyle(ChatFormatting.GOLD));
            }
        }
        if (quality != null) {
            PillQualityData.QualityTier qt = quality.qualityTier();
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_finish_line",
                    Component.translatable(qt.translationKey()).withStyle(qualityColor(qt)),
                    String.format(Locale.ROOT, "%.2f", scale))
                    .withStyle(ChatFormatting.GRAY));

            if (qt.isDaoTier()) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.dao_tribulation_pill")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (qt == PillQualityData.QualityTier.TRIB_TWO) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.medium_tribulation_pill")
                        .withStyle(ChatFormatting.GOLD));
            }
            if (quality.hasColdSpecialization()) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.cold_specialization",
                        String.format(Locale.ROOT, "%.2f", quality.coldBoost()))
                        .withStyle(ChatFormatting.AQUA));
            } else if (quality.hasColdDiscount()) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.cold_discount",
                        String.format(Locale.ROOT, "%.2f", quality.coldBoost()))
                        .withStyle(ChatFormatting.BLUE));
            }
        }

        PillEffectDescriptors.buildDirectEffectLine(kind, scale, linkedLoaded).ifPresent(tooltip::add);
        if (linkedLoaded) {
            tooltip.addAll(PillEffectDescriptors.buildImmortalityLines(kind, scale));
        }

        int cap = kind.maxDoses();
        if (cap <= 0) {
            tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_limit_unlimited")
                    .withStyle(ChatFormatting.DARK_GREEN));
        } else {
            PillUsageData usage = ClientPillUsageCache.get();
            ResourceLocation pillId = BuiltInRegistries.ITEM.getKey(this);
            int used = usage.countFor(pillId);
            float incomingMult = quality != null ? quality.efficacyMultiplier() : 1.0f;
            if (used < cap) {
                tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_limit_progress", used, cap)
                        .withStyle(ChatFormatting.AQUA));
            } else {
                float minOld = usage.minMultiplierFor(pillId);
                if (Math.round(incomingMult * 100.0f) / 100.0f > minOld + 0.005f) {
                    tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_limit_can_topup",
                            used, cap,
                            String.format(Locale.ROOT, "%.2f", minOld),
                            String.format(Locale.ROOT, "%.2f", incomingMult))
                            .withStyle(ChatFormatting.GOLD));
                } else if (kind.isSoftBonusCap()) {
                    tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_limit_soft_saturated",
                            used, cap,
                            String.format(Locale.ROOT, "%.2f", minOld))
                            .withStyle(ChatFormatting.DARK_GREEN));
                } else {
                    tooltip.add(Component.translatable("tooltip.aewcys_alchemy.pill_limit_saturated",
                            used, cap,
                            String.format(Locale.ROOT, "%.2f", minOld))
                            .withStyle(ChatFormatting.RED));
                }
            }
        }
    }
}
