package com.aewcys.alchemy.item;

import com.aewcys.alchemy.api.PillQualityData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Single source of truth for displaying in-game pill tooltips:
 * - Standalone direct effects (heal, cleanse, permanent armor, timed attack, timed speed boost).
 * - Optional aewcys_immortality linkage effects (strictly matching ImmortalitySoftBridge + Spell Power attribute).
 */
public final class PillEffectDescriptors {
    public static final double MAX_TIMED_SPEED_BONUS = 0.35;

    private PillEffectDescriptors() {
    }

    public record DirectInfo(
            String roleKey,
            float healBase,
            boolean clearHarmful,
            double permanentArmorBase,
            double combatAttackBase,
            double combatSpellPowerBase,
            int combatTicks,
            double speedBase,
            int speedTicks
    ) {
        public DirectInfo(String roleKey, float healBase, boolean clearHarmful) {
            this(roleKey, healBase, clearHarmful, 0.0, 0.0, 0.0, 0, 0.0, 0);
        }

        public static DirectInfo armor(double armorBase) {
            return new DirectInfo("role.body_temper", 0.0f, false, armorBase, 0.0, 0.0, 0, 0.0, 0);
        }

        public static DirectInfo combat(double atkBase, double spellPowerBase, int ticks) {
            return new DirectInfo("role.combat_utility", 0.0f, false, 0.0, atkBase, spellPowerBase, ticks, 0.0, 0);
        }

        public static DirectInfo speed(double speedBase, int ticks) {
            return new DirectInfo("role.speed_boost", 0.0f, false, 0.0, 0.0, 0.0, 0, speedBase, ticks);
        }

        public boolean hasDirectEffect() {
            return healBase > 0.0f
                    || clearHarmful
                    || permanentArmorBase > 0.0
                    || (combatTicks > 0 && combatAttackBase > 0.0)
                    || (speedTicks > 0 && speedBase > 0.0);
        }
    }

    public static DirectInfo directInfo(PillItem.PillKind kind) {
        if (kind == null || kind == PillItem.PillKind.CHARRED) {
            return new DirectInfo("role.charred", 0.0f, false);
        }
        if (kind.isSpiritRootPill()) {
            float heal = switch (kind) {
                case WOOD_ROOT_T1 -> 3.0f;
                case WOOD_ROOT_T2 -> 5.0f;
                case WOOD_ROOT_T3 -> 8.0f;
                case WOOD_ROOT_T4 -> 12.0f;
                case WOOD_ROOT_T5 -> 16.0f;
                default -> 0.0f;
            };
            boolean cleanse = kind == PillItem.PillKind.WATER_ROOT_T5;
            return new DirectInfo("role.spirit_root", heal, cleanse);
        }
        return switch (kind) {
            // 1) 疗伤回血
            case VITALITY -> new DirectInfo("role.heal_restore", 6.0f, false);
            case DRAGONBLOOD_RESTORE -> new DirectInfo("role.heal_restore", 18.0f, false);
            case TAIXUAN_REVIVE -> new DirectInfo("role.heal_restore", 32.0f, false);
            case JIUYOU_MERIDIAN -> new DirectInfo("role.heal_restore", 48.0f, false);
            case NIRVANA_UNDYING -> new DirectInfo("role.heal_restore", 80.0f, false);

            // 2) 清毒净煞
            case NECTAR_DETOX, QINGLING, BIXIE, NETHER_DEMON_QUELL,
                 TAIYIN_DUST_CLEANSE, GREAT_DAO_MIND, TAICHU_IMMACULATE ->
                    new DirectInfo("role.detox_cleanse", 0.0f, true);

            // 3) 破境核心
            case MERIDIAN_OPENING -> new DirectInfo("role.breakthrough", 3.0f, false);
            case FOUNDATION -> new DirectInfo("role.breakthrough", 8.0f, false);
            case GOLDEN_CORE -> new DirectInfo("role.breakthrough", 12.0f, false);
            case NASCENT_SOUL -> new DirectInfo("role.breakthrough", 16.0f, false);
            case DEITY_TRANSFORM -> new DirectInfo("role.breakthrough", 20.0f, false);
            case DAO_HARMONY -> new DirectInfo("role.breakthrough", 24.0f, false);
            case ASCENSION_TRIBULATION -> new DirectInfo("role.breakthrough", 32.0f, true);

            // 4) 修为积累
            case QI_GATHERING, YELLOWBUD, PURPLE_SUN_CONDENSE, AZURE_LOTUS_NASCENT,
                 TIANYUAN_HARMONY_QI, ZIWEI_CREATION ->
                    new DirectInfo("role.cultivation", 0.0f, false);

            // 5) 灵力滋养
            case CONDENSED_WATER, FROSTJADE_SPIRIT, XUANCHAO_ICE, SPIRIT, XUANYIN_COLD_MARROW ->
                    new DirectInfo("role.spirit_energy", 0.0f, false);

            // 6) 锻体护道（仅永久护甲防御点数）
            case MORTAL_BONE_TEMPER -> DirectInfo.armor(0.5);
            case YELLOW_FORTIFY -> DirectInfo.armor(0.8);
            case DARKSCALE_TEMPER -> DirectInfo.armor(1.2);
            case BLOODJADE_BONE -> DirectInfo.armor(1.8);
            case ZHENYUE_IMMORTAL_BODY -> DirectInfo.armor(2.8);
            case CHAOS_SAINT_BODY -> DirectInfo.armor(4.5);

            // 7) 攻伐爆发（限时物攻 + 修仙法攻倍率）
            case CRIMSON_VIGOR -> DirectInfo.combat(3.0, 0.15, 700);
            case LIHUO_SURGE -> DirectInfo.combat(5.0, 0.25, 900);
            case THUNDERVEIN_BREAKER -> DirectInfo.combat(9.0, 0.40, 1200);
            case CHIXIAO_SKYBURN -> DirectInfo.combat(14.0, 0.60, 1500);
            case SOLAR_TRUEFLAME -> DirectInfo.combat(20.0, 0.85, 1800);
            case ZIWEI_STAR_DOME -> DirectInfo.combat(30.0, 1.20, 2400);

            // 8) 御风遁速
            case GALE_STRIDE -> DirectInfo.speed(0.025, 700);
            case ICEHEART_WIND -> DirectInfo.speed(0.04, 1000);
            case AZURE_PLUME_WIND -> DirectInfo.speed(0.06, 1400);
            case TAIXU_STAR -> DirectInfo.speed(0.10, 1800);

            // 9) 悟道开窍
            case ENLIGHTENMENT, BODHI_ENLIGHTENMENT -> new DirectInfo("role.insight_spirit", 0.0f, false);

            // 10) 延年益寿
            case PURPLE_SUN_LONGEVITY, NINE_LEAF_LONGEVITY, DRAGONBLOOD_LONGEVITY, TAIYI_LONGEVITY ->
                    new DirectInfo("role.longevity", 0.0f, false);

            // 11) 洗髓易体
            case STARFALL_PURIFY -> new DirectInfo("role.purify_root", 0.0f, true);
            case TAIXU_SPIRIT_WASH -> new DirectInfo("role.purify_root", 20.0f, true);
            case HONGMENG_PHYSIQUE -> new DirectInfo("role.body_temper", 36.0f, true);

            // 12) 全能奇丹
            case NINE_TURN -> new DirectInfo("role.cultivation", 10.0f, false);
            case VIOLET_HEAVEN -> new DirectInfo("role.supreme_immortal", 20.0f, false);
            case TAIYI_IMMORTAL -> new DirectInfo("role.supreme_immortal", 28.0f, false);

            default -> new DirectInfo("role.combat_utility", 0.0f, false);
        };
    }

    public static Optional<Component> buildDirectEffectLine(PillItem.PillKind kind, float scale, boolean linkedLoaded) {
        DirectInfo info = directInfo(kind);
        if (info.hasDirectEffect()) {
            List<Component> parts = new ArrayList<>();
            if (info.clearHarmful()) {
                parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.clear_harmful"));
            }
            if (info.healBase() > 0.0f) {
                parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.heal",
                        formatNumber(info.healBase() * scale)));
            }
            if (info.permanentArmorBase() > 0.0) {
                parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.perm_armor",
                        formatNumber(info.permanentArmorBase() * scale)));
            }
            if (info.combatTicks() > 0 && info.combatAttackBase() > 0.0) {
                parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.timed_attack",
                        formatNumber(info.combatAttackBase() * scale),
                        info.combatTicks() / 20));
            }
            if (info.speedTicks() > 0 && info.speedBase() > 0.0) {
                double actualSpeed = Math.min(MAX_TIMED_SPEED_BONUS, info.speedBase() * scale);
                parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.timed_speed",
                        formatSpeed(actualSpeed),
                        info.speedTicks() / 20));
            }
            return Optional.of(Component.translatable("tooltip.aewcys_alchemy.pill_direct_line", joinComponents(parts))
                    .withStyle(ChatFormatting.GREEN));
        }
        if (kind.isSpiritRootPill() || linkedLoaded) {
            return Optional.empty();
        }
        Component roleComp = Component.translatable("tooltip.aewcys_alchemy." + info.roleKey());
        return Optional.of(Component.translatable("tooltip.aewcys_alchemy.pill_role_line", roleComp)
                .withStyle(ChatFormatting.DARK_AQUA));
    }

    public static List<Component> buildImmortalityLines(PillItem.PillKind kind, float scale) {
        List<Component> out = new ArrayList<>();
        if (kind == null) {
            return out;
        }
        if (kind == PillItem.PillKind.CHARRED) {
            Component tox = Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity", formatNumber(8.0f));
            out.add(Component.translatable("tooltip.aewcys_alchemy.pill_immortality_side_active", tox)
                    .withStyle(ChatFormatting.RED));
            return out;
        }

        int tier = kind.rankLevel();
        List<Component> parts = new ArrayList<>();
        if (kind.isSpiritRootPill()) {
            parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                    formatNumber(1.5f + tier * 0.5f)));
        } else {
            switch (kind) {
                // 洗髓易体
                case STARFALL_PURIFY -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.purify_roots",
                            Math.max(20, Math.round(80 * scale))));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                            formatNumber(15.0f * scale)));
                }
                case TAIXU_SPIRIT_WASH -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.purify_roots",
                            Math.max(40, Math.round(160 * scale))));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                            formatNumber(30.0f * scale)));
                }
                case HONGMENG_PHYSIQUE ->
                        parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.hongmeng_physique"));

                // 修为积累
                case QI_GATHERING, YELLOWBUD, PURPLE_SUN_CONDENSE, AZURE_LOTUS_NASCENT,
                     TIANYUAN_HARMONY_QI, ZIWEI_CREATION -> {
                    double baseXp = 65.0 * Math.pow(2.2, Math.max(0, tier - 1));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cultivation_xp",
                            Math.round(baseXp * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(2.5f + tier * 0.8f)));
                }
                case NINE_TURN -> {
                    double baseXp = 45.0 * Math.pow(2.2, Math.max(0, tier - 1));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cultivation_xp",
                            Math.round(baseXp * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(2.5f + tier * 0.8f)));
                }

                // 破境核心
                case MERIDIAN_OPENING, FOUNDATION, GOLDEN_CORE, NASCENT_SOUL,
                     DEITY_TRANSFORM, DAO_HARMONY -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.breakthrough_boost",
                            tier, formatNumber(scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.foundation",
                            formatNumber(5.0f * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(3.5f + tier)));
                }
                case ASCENSION_TRIBULATION -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.breakthrough_boost",
                            tier, formatNumber(scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.foundation",
                            formatNumber(5.0f * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.tribulation_ward",
                            Math.round(Math.min(0.45f, 0.25f * scale) * 100), 120));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(3.5f + tier)));
                }

                // 延年益寿
                case PURPLE_SUN_LONGEVITY -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.lifespan",
                        Math.max(3, Math.round(20 * scale))));
                case NINE_LEAF_LONGEVITY -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.lifespan",
                        Math.max(8, Math.round(65 * scale))));
                case DRAGONBLOOD_LONGEVITY -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.lifespan",
                        Math.max(15, Math.round(150 * scale))));
                case TAIYI_LONGEVITY -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.lifespan",
                        Math.max(35, Math.round(400 * scale))));

                // 清毒净煞
                case NECTAR_DETOX -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                        formatNumber(25.0f * scale)));
                case QINGLING -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                        formatNumber(36.0f * scale)));
                case BIXIE -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                        formatNumber(50.0f * scale)));
                case NETHER_DEMON_QUELL -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                            formatNumber(70.0f * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.mindset_calm",
                            formatNumber(18.0f * scale)));
                }
                case TAIYIN_DUST_CLEANSE -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                            formatNumber(100.0f * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.mindset_calm",
                            formatNumber(30.0f * scale)));
                }
                case GREAT_DAO_MIND -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.cleanse_toxicity",
                            formatNumber(135.0f * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.mindset_lock", 90));
                }
                case TAICHU_IMMACULATE -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.clear_all_toxicity"));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.mindset_lock", 180));
                }

                // 灵力滋养
                case CONDENSED_WATER -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                        Math.round(60.0 * scale)));
                case FROSTJADE_SPIRIT -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                        Math.round(120.0 * scale)));
                case XUANCHAO_ICE -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                            Math.round(220.0 * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.max_spirit",
                            Math.round(45.0 * scale)));
                }
                case SPIRIT -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                            Math.round(380.0 * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.max_spirit",
                            Math.round(90.0 * scale)));
                }
                case XUANYIN_COLD_MARROW -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                            Math.round(600.0 * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.max_spirit",
                            Math.round(160.0 * scale)));
                }

                // 悟道开窍（真正永久悟性）
                case ENLIGHTENMENT -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.insight",
                            Math.max(1, Math.round(3 * scale))));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(2.0f)));
                }
                case BODHI_ENLIGHTENMENT -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.insight",
                            Math.max(2, Math.round(7 * scale))));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.add_toxicity",
                            formatNumber(3.0f)));
                }

                // 全能奇丹
                case VIOLET_HEAVEN -> {
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                            Math.round(35.0 * Math.max(1, tier) * scale)));
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.tribulation_ward",
                            Math.round(Math.min(0.30f, 0.15f * scale) * 100), 90));
                }
                case TAIYI_IMMORTAL -> parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.spirit_energy",
                        Math.round(35.0 * Math.max(1, tier) * scale)));

                // 攻伐爆发：法攻倍率 + 心境躁动
                case CRIMSON_VIGOR, LIHUO_SURGE, THUNDERVEIN_BREAKER, CHIXIAO_SKYBURN,
                     SOLAR_TRUEFLAME, ZIWEI_STAR_DOME -> {
                    DirectInfo info = directInfo(kind);
                    parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.timed_spell_power",
                            Math.round(info.combatSpellPowerBase() * scale * 100),
                            info.combatTicks() / 20));
                    int agitation = switch (kind) {
                        case CRIMSON_VIGOR -> 2;
                        case LIHUO_SURGE -> 4;
                        case THUNDERVEIN_BREAKER -> 5;
                        case CHIXIAO_SKYBURN -> 6;
                        case SOLAR_TRUEFLAME -> 7;
                        case ZIWEI_STAR_DOME -> 8;
                        default -> 0;
                    };
                    if (agitation > 0) {
                        parts.add(Component.translatable("tooltip.aewcys_alchemy.effect.mindset_agitate", agitation));
                    }
                }

                // 纯直接效果类（疗伤回血、锻体护道、御风遁速）仅在6/7阶保留天/仙品特质
                default -> {
                }
            }
            if (tier >= PillQualityData.PillTier.HEAVEN.level()) {
                String traitKey = tier >= PillQualityData.PillTier.IMMORTAL.level()
                        ? "tooltip.aewcys_alchemy.effect.immortal_trait"
                        : "tooltip.aewcys_alchemy.effect.heaven_trait";
                parts.add(Component.translatable(traitKey));
            }
        }

        if (parts.isEmpty()) {
            return out;
        }
        out.add(Component.translatable("tooltip.aewcys_alchemy.pill_immortality_active", joinComponents(parts))
                .withStyle(ChatFormatting.YELLOW));
        return out;
    }

    private static MutableComponent joinComponents(List<Component> parts) {
        if (parts.size() == 1) {
            return parts.get(0).copy();
        }
        MutableComponent combined = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                combined.append(Component.literal(" · "));
            }
            combined.append(parts.get(i));
        }
        return combined;
    }

    public static String formatNumber(double value) {
        double rounded = Math.round(value * 10.0) / 10.0;
        if (Math.abs(rounded - Math.rint(rounded)) < 1e-6) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    public static String formatSpeed(double value) {
        double rounded = Math.round(value * 1000.0) / 1000.0;
        String text = String.format(Locale.ROOT, "%.3f", rounded);
        while (text.contains(".") && (text.endsWith("0") || text.endsWith("."))) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
