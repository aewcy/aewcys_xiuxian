#!/usr/bin/env python3
"""
Builds `wiki/data.js` directly from the live mod data files, Java specs,
localization JSON, Patchouli entries, and item pixel-art textures so the
offline Mi Chang Sheng style Alchemy Wiki is always 100% in sync with the mod.

Usage:
    python tools/build_wiki_data.py
"""

from __future__ import annotations

import base64
import glob
import io
import json
import os
import re
from datetime import date
from pathlib import Path
from typing import Any

from PIL import Image

MOD_ROOT = Path(__file__).resolve().parent.parent
RES_ROOT = MOD_ROOT / "src" / "main" / "resources"
JAVA_ROOT = MOD_ROOT / "src" / "main" / "java" / "com" / "aewcys" / "alchemy"
WIKI_DIR = MOD_ROOT / "wiki"

VANILLA_NAMES_ZH: dict[str, str] = {
    "minecraft:echo_shard": "回响碎片",
    "minecraft:honeycomb": "蜜脾",
    "minecraft:honey_bottle": "蜂蜜瓶",
    "minecraft:amethyst_shard": "紫水晶碎片",
    "minecraft:prismarine_crystals": "海晶砂粒",
    "minecraft:ghast_tear": "恶魂之泪",
    "minecraft:golden_apple": "金苹果",
    "minecraft:golden_carrot": "金胡萝卜",
    "minecraft:glowstone_dust": "荧石粉",
    "minecraft:lapis_lazuli": "青金石",
    "minecraft:redstone": "红石粉",
    "minecraft:sugar": "糖",
    "minecraft:blaze_powder": "烈焰粉",
    "minecraft:packed_ice": "浮冰",
    "minecraft:blue_ice": "蓝冰",
    "minecraft:ice": "冰",
    "minecraft:snowball": "雪球",
    "minecraft:soul_sand": "灵魂沙",
    "minecraft:soul_soil": "灵魂土",
    "minecraft:nether_wart": "下界疣",
    "minecraft:copper_ingot": "铜锭",
    "minecraft:gold_ingot": "金锭",
    "minecraft:gold_nugget": "金粒",
    "minecraft:apple": "苹果",
    "minecraft:rotten_flesh": "腐肉",
    "minecraft:poisonous_potato": "毒马铃薯",
    "minecraft:spider_eye": "蜘蛛眼",
    "minecraft:dirt": "泥土",
    "minecraft:cobblestone": "圆石",
}

VANILLA_EMOJI: dict[str, str] = {
    "minecraft:echo_shard": "🔮",
    "minecraft:honeycomb": "🍯",
    "minecraft:honey_bottle": "🍶",
    "minecraft:amethyst_shard": "💎",
    "minecraft:prismarine_crystals": "💠",
    "minecraft:ghast_tear": "💧",
    "minecraft:golden_apple": "🍎",
    "minecraft:golden_carrot": "🥕",
    "minecraft:glowstone_dust": "✨",
    "minecraft:lapis_lazuli": "🔷",
    "minecraft:redstone": "🔴",
    "minecraft:sugar": "🧂",
    "minecraft:blaze_powder": "🔥",
    "minecraft:packed_ice": "🧊",
    "minecraft:blue_ice": "❄️",
    "minecraft:ice": "🧊",
    "minecraft:snowball": "⚪",
    "minecraft:soul_sand": "🪦",
    "minecraft:soul_soil": "🪨",
    "minecraft:nether_wart": "🍄",
    "minecraft:copper_ingot": "🟧",
    "minecraft:gold_ingot": "🟨",
    "minecraft:gold_nugget": "✨",
    "minecraft:apple": "🍎",
    "minecraft:rotten_flesh": "☠️",
    "minecraft:poisonous_potato": "☠️",
    "minecraft:spider_eye": "🕷️",
    "minecraft:dirt": "🟫",
    "minecraft:cobblestone": "🪨",
}

MOB_EFFECT_ZH: dict[str, str] = {
    "REGENERATION": "生命恢复",
    "DIG_SPEED": "急迫",
    "SATURATION": "饱和",
    "ABSORPTION": "伤害吸收",
    "DAMAGE_RESISTANCE": "抗性提升",
    "MOVEMENT_SPEED": "迅捷",
    "JUMP": "跳跃提升",
    "HEALTH_BOOST": "生命提升",
    "DAMAGE_BOOST": "力量",
    "WATER_BREATHING": "水下呼吸",
    "SLOW_FALLING": "缓降",
    "NIGHT_VISION": "夜视",
    "LUCK": "幸运",
    "FIRE_RESISTANCE": "防火",
    "CONFUSION": "反胃",
    "WEAKNESS": "虚弱",
}

# Locked 12 Cultivation Dimensions per-pill Xianxia bonuses (Medium/Standard 1.0x baseline).
# Each entry: (roleTag, danduBase, [(label, baseVal, unit, scales, kind), ...])
# kind: 'buff' | 'cult' | 'break' | 'cleanse' | 'longevity' | 'special'
XIANXIA_BONUSES: dict[str, tuple[str, float, list[tuple[str, float, str, bool, str]]]] = {
    # ==================== Tier 1 凡品 (炼气 / 开脉) ====================
    "vitality_pill": ("疗伤回血", 0, [("回血", 6, "", True, "buff")]),
    "qi_gathering_pill": ("修为积累", 3.3, [("修为", 65, "", True, "cult")]),
    "meridian_opening_pill": ("破境核心", 4.5, [("开脉破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff")]),
    "gale_stride_pill": ("御风遁速", 0, [("限时移速(35s)", 0.025, "", True, "buff")]),
    "mortal_bone_temper_pill": ("锻体护道", 0, [("永久防御", 0.5, "", True, "buff")]),
    "nectar_detox_pill": ("清毒净煞", 0, [("消解丹毒", 25, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),
    "crimson_vigor_pill": ("攻伐爆发", 0, [("限时物攻(35s)", 3, "", True, "buff"), ("限时法攻(35s)", 15, "%", True, "buff"), ("心境躁动", 2, "", False, "special")]),
    "condensed_water_pill": ("灵力滋养", 0, [("灵力恢复", 60, "", True, "buff")]),

    # ==================== Tier 2 黄品 (筑基) ====================
    "qingling_pill": ("清毒净煞", 0, [("消解丹毒", 36, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),
    "frostjade_spirit_pill": ("灵力滋养", 0, [("灵力恢复", 120, "", True, "buff")]),
    "yellowbud_pill": ("修为积累", 4.1, [("修为", 143, "", True, "cult")]),
    "foundation_pill": ("破境核心", 5.5, [("筑基破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff")]),
    "lihuo_surge_pill": ("攻伐爆发", 0, [("限时物攻(45s)", 5, "", True, "buff"), ("限时法攻(45s)", 25, "%", True, "buff"), ("心境躁动", 4, "", False, "special")]),
    "yellow_fortify_pill": ("锻体护道", 0, [("永久防御", 0.8, "", True, "buff")]),
    "enlightenment_pill": ("悟道开窍", 2, [("永久悟性", 3, "", True, "buff")]),
    "iceheart_wind_pill": ("御风遁速", 0, [("限时移速(50s)", 0.04, "", True, "buff")]),

    # ==================== Tier 3 玄品 (金丹) ====================
    "bixie_pill": ("清毒净煞", 0, [("消解丹毒", 50, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),
    "dragonblood_restore_pill": ("疗伤回血", 0, [("回血", 18, "", True, "buff")]),
    "purple_sun_condense_pill": ("修为积累", 4.9, [("修为", 315, "", True, "cult")]),
    "golden_core_pill": ("破境核心", 6.5, [("结金破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff")]),
    "azure_plume_wind_pill": ("御风遁速", 0, [("限时移速(70s)", 0.06, "", True, "buff")]),
    "darkscale_temper_pill": ("锻体护道", 0, [("永久防御", 1.2, "", True, "buff")]),
    "purple_sun_longevity_pill": ("延年益寿", 0, [("寿元", 20, "年", True, "longevity")]),
    "xuanchao_ice_pill": ("灵力滋养", 0, [("灵力恢复", 220, "", True, "buff"), ("永久灵力上限(限1颗)", 45, "", True, "buff")]),

    # ==================== Tier 4 极品 (元婴) ====================
    "spirit_pill": ("灵力滋养", 0, [("灵力恢复", 380, "", True, "buff"), ("永久灵力上限(限2颗)", 90, "", True, "buff")]),
    "azure_lotus_nascent_pill": ("修为积累", 5.7, [("修为", 692, "", True, "cult")]),
    "nascent_soul_pill": ("破境核心", 7.5, [("凝婴破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff")]),
    "thundervein_breaker_pill": ("攻伐爆发", 0, [("限时物攻(60s)", 9, "", True, "buff"), ("限时法攻(60s)", 40, "%", True, "buff"), ("心境躁动", 5, "", False, "special")]),
    "bloodjade_bone_pill": ("锻体护道", 0, [("永久防御", 1.8, "", True, "buff")]),
    "nether_demon_quell_pill": ("清毒净煞", 0, [("消解丹毒", 70, "", True, "cleanse"), ("心境归稳", 18, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),
    "bodhi_enlightenment_pill": ("悟道开窍", 3, [("永久悟性", 7, "", True, "buff")]),
    "xuanyin_cold_marrow_pill": ("灵力滋养", 0, [("灵力恢复", 600, "", True, "buff"), ("永久灵力上限(限2颗)", 160, "", True, "buff")]),

    # ==================== Tier 5 灵品 (化神) ====================
    "nine_turn_pill": ("全能奇丹", 6.5, [("修为", 1054, "", True, "cult"), ("瞬回气血", 10, "", True, "buff")]),
    "taixuan_revive_pill": ("疗伤回血", 0, [("回血", 32, "", True, "buff")]),
    "deity_transform_pill": ("破境核心", 8.5, [("化神破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff")]),
    "chixiao_skyburn_pill": ("攻伐爆发", 0, [("限时物攻(75s)", 14, "", True, "buff"), ("限时法攻(75s)", 60, "%", True, "buff"), ("心境躁动", 6, "", False, "special")]),
    "zhenyue_immortal_body_pill": ("锻体护道", 0, [("永久防御", 2.8, "", True, "buff")]),
    "taiyin_dust_cleanse_pill": ("清毒净煞", 0, [("消解丹毒", 100, "", True, "cleanse"), ("心境归稳", 30, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),
    "nine_leaf_longevity_pill": ("延年益寿", 0, [("寿元", 65, "年", True, "longevity")]),
    "starfall_purify_pill": ("洗髓净脉", 0, [("削减杂根权重", 80, "", True, "special"), ("消解丹毒", 15, "", True, "cleanse"), ("清除负面状态", 0, "", False, "cleanse")]),

    # ==================== Tier 6 天品 (合道) ====================
    "taixu_star_pill": ("御风遁速", 0, [("限时移速(90s)", 0.10, "", True, "buff"), ("天品特质", 0, "", False, "special")]),
    "violet_heaven_pill": ("天品异变", 0, [("灵力恢复", 210, "", True, "buff"), ("人物护劫减伤(90s)", 15, "%", True, "special"), ("天品特质", 0, "", False, "special")]),
    "jiuyou_meridian_pill": ("疗伤回血", 0, [("回血", 48, "", True, "buff"), ("天品特质", 0, "", False, "special")]),
    "tianyuan_harmony_qi_pill": ("修为积累", 7.3, [("修为", 3350, "", True, "cult"), ("天品特质", 0, "", False, "special")]),
    "dao_harmony_pill": ("破境核心", 9.5, [("合道破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff"), ("天品特质", 0, "", False, "special")]),
    "solar_trueflame_pill": ("攻伐爆发", 0, [("限时物攻(90s)", 20, "", True, "buff"), ("限时法攻(90s)", 85, "%", True, "buff"), ("心境躁动", 7, "", False, "special"), ("天品特质", 0, "", False, "special")]),
    "great_dao_mind_pill": ("清毒净煞", 0, [("消解丹毒", 135, "", True, "cleanse"), ("锁稳心境 90秒", 0, "", False, "cleanse"), ("清除负面状态", 0, "", False, "cleanse"), ("天品特质", 0, "", False, "special")]),
    "dragonblood_longevity_pill": ("延年益寿", 0, [("寿元", 150, "年", True, "longevity"), ("天品特质", 0, "", False, "special")]),
    "taixu_spirit_wash_pill": ("太虚洗灵", 0, [("削减杂根权重", 160, "", True, "special"), ("消解丹毒", 30, "", True, "cleanse"), ("回血", 20, "", True, "buff"), ("清除负面状态", 0, "", False, "cleanse"), ("天品特质", 0, "", False, "special")]),

    # ==================== Tier 7 仙品 (渡劫飞升) ====================
    "taiyi_immortal_pill": ("终极仙丹", 0, [("灵力恢复", 245, "", True, "buff"), ("仙品特质", 0, "", False, "special")]),
    "nirvana_undying_pill": ("疗伤回血", 0, [("回血", 80, "", True, "buff"), ("仙品特质", 0, "", False, "special")]),
    "ziwei_creation_pill": ("修为积累", 8.1, [("修为", 7370, "", True, "cult"), ("仙品特质", 0, "", False, "special")]),
    "ascension_tribulation_pill": ("飞升破境", 10.5, [("飞升破境率", 18, "%", True, "break"), ("道基稳固", 5, "", True, "buff"), ("人物护劫减伤(120s)", 25, "%", True, "special"), ("仙品特质", 0, "", False, "special")]),
    "ziwei_star_dome_pill": ("攻伐爆发", 0, [("限时物攻(120s)", 30, "", True, "buff"), ("限时法攻(120s)", 120, "%", True, "buff"), ("心境躁动", 8, "", False, "special"), ("仙品特质", 0, "", False, "special")]),
    "chaos_saint_body_pill": ("锻体护道", 0, [("永久防御", 4.5, "", True, "buff"), ("仙品特质", 0, "", False, "special")]),
    "taichu_immaculate_pill": ("清毒净煞", 0, [("彻底清零丹毒", 0, "", False, "cleanse"), ("锁稳心境 180秒", 0, "", False, "cleanse"), ("清除负面状态", 0, "", False, "cleanse"), ("仙品特质", 0, "", False, "special")]),
    "taiyi_longevity_pill": ("延年益寿", 0, [("寿元", 400, "年", True, "longevity"), ("仙品特质", 0, "", False, "special")]),
    "hongmeng_physique_pill": ("逆天易体", 0, [("觉醒鸿蒙先天道体", 0, "", False, "special"), ("回血", 36, "", True, "buff"), ("清除负面状态", 0, "", False, "cleanse"), ("仙品特质", 0, "", False, "special")]),
}

# Register all 25 Five-Element Spirit-Root Pills (T1..T5) into XIANXIA_BONUSES (1000-pt scale)
ROOT_WEIGHT_BY_TIER = {1: 20, 2: 35, 3: 65, 4: 110, 5: 180}
ROOT_DANDU_BY_TIER = {1: 2.0, 2: 2.5, 3: 3.0, 4: 3.5, 5: 4.0}
ROOT_AFFINITY_BY_TIER = {1: 6, 2: 10, 3: 15, 4: 22, 5: 30}
ELEM_ZH_LABEL = {"metal": "金", "wood": "木", "water": "水", "fire": "火", "earth": "土"}

for _t in range(1, 6):
    for _el, _el_zh in ELEM_ZH_LABEL.items():
        _stats = [
            (f"{_el_zh}灵根权重（千分制归一化）", ROOT_WEIGHT_BY_TIER[_t], "分", True, "special"),
            (f"{_el_zh}系功法亲和", ROOT_AFFINITY_BY_TIER[_t], "%", True, "buff"),
        ]
        if _t >= 5:
            _stats.append(("压低杂根比重 · 冲刺单/双灵根", 0, "", False, "special"))
        XIANXIA_BONUSES[f"{_el}_root_pill_t{_t}"] = (f"{_el_zh}行灵根丹", ROOT_DANDU_BY_TIER[_t], _stats)

PILL_CATEGORIES = [
    {"id": "heal", "name": "疗伤回血", "order": 1},
    {"id": "cleanse", "name": "清毒净煞", "order": 2},
    {"id": "breakthrough", "name": "破境核心", "order": 3},
    {"id": "cultivation", "name": "修为积累", "order": 4},
    {"id": "mana", "name": "灵力滋养", "order": 5},
    {"id": "defense", "name": "锻体护道", "order": 6},
    {"id": "attack", "name": "攻伐爆发", "order": 7},
    {"id": "speed", "name": "御风遁速", "order": 8},
    {"id": "enlightenment", "name": "悟道开窍", "order": 9},
    {"id": "longevity", "name": "延年益寿", "order": 10},
    {"id": "purify", "name": "洗髓易体", "order": 11},
    {"id": "supreme", "name": "全能奇丹", "order": 12},
    {"id": "spirit_root", "name": "五行灵根", "order": 13},
]

PILL_CATEGORY_META = {c["id"]: c for c in PILL_CATEGORIES}
ELEMENT_SORT_ORDER = {"metal": 0, "wood": 1, "water": 2, "fire": 3, "earth": 4, "primordial": 5, "none": 6}

PILL_CATEGORY_MAP = {
    "vitality_pill": "heal",
    "dragonblood_restore_pill": "heal",
    "taixuan_revive_pill": "heal",
    "jiuyou_meridian_pill": "heal",
    "nirvana_undying_pill": "heal",

    "nectar_detox_pill": "cleanse",
    "qingling_pill": "cleanse",
    "bixie_pill": "cleanse",
    "nether_demon_quell_pill": "cleanse",
    "taiyin_dust_cleanse_pill": "cleanse",
    "great_dao_mind_pill": "cleanse",
    "taichu_immaculate_pill": "cleanse",

    "meridian_opening_pill": "breakthrough",
    "foundation_pill": "breakthrough",
    "golden_core_pill": "breakthrough",
    "nascent_soul_pill": "breakthrough",
    "deity_transform_pill": "breakthrough",
    "dao_harmony_pill": "breakthrough",
    "ascension_tribulation_pill": "breakthrough",

    "qi_gathering_pill": "cultivation",
    "yellowbud_pill": "cultivation",
    "purple_sun_condense_pill": "cultivation",
    "azure_lotus_nascent_pill": "cultivation",
    "tianyuan_harmony_qi_pill": "cultivation",
    "ziwei_creation_pill": "cultivation",

    "condensed_water_pill": "mana",
    "frostjade_spirit_pill": "mana",
    "xuanchao_ice_pill": "mana",
    "spirit_pill": "mana",
    "xuanyin_cold_marrow_pill": "mana",

    "mortal_bone_temper_pill": "defense",
    "yellow_fortify_pill": "defense",
    "darkscale_temper_pill": "defense",
    "bloodjade_bone_pill": "defense",
    "zhenyue_immortal_body_pill": "defense",
    "chaos_saint_body_pill": "defense",

    "crimson_vigor_pill": "attack",
    "lihuo_surge_pill": "attack",
    "thundervein_breaker_pill": "attack",
    "chixiao_skyburn_pill": "attack",
    "solar_trueflame_pill": "attack",
    "ziwei_star_dome_pill": "attack",

    "gale_stride_pill": "speed",
    "iceheart_wind_pill": "speed",
    "azure_plume_wind_pill": "speed",
    "taixu_star_pill": "speed",

    "enlightenment_pill": "enlightenment",
    "bodhi_enlightenment_pill": "enlightenment",

    "purple_sun_longevity_pill": "longevity",
    "nine_leaf_longevity_pill": "longevity",
    "dragonblood_longevity_pill": "longevity",
    "taiyi_longevity_pill": "longevity",

    "starfall_purify_pill": "purify",
    "taixu_spirit_wash_pill": "purify",
    "hongmeng_physique_pill": "purify",

    "nine_turn_pill": "supreme",
    "violet_heaven_pill": "supreme",
    "taiyi_immortal_pill": "supreme",
}


def resolve_pill_category(short_id: str, is_root: bool) -> dict[str, Any]:
    cat_id = "spirit_root" if is_root else PILL_CATEGORY_MAP.get(short_id, "supreme")
    return PILL_CATEGORY_META[cat_id]

FIVE_ELEMENTS = [
    {"id": "metal", "name": "金", "icon": "⚔️", "color": "#b88214", "bg": "#fdf6df", "generates": "water", "desc": "锐金肃杀 · 金生水"},
    {"id": "wood", "name": "木", "icon": "🌿", "color": "#1f8f5a", "bg": "#e7f7ee", "generates": "fire", "desc": "青木生机 · 木生火"},
    {"id": "water", "name": "水", "icon": "💧", "color": "#1a78b8", "bg": "#e6f4fc", "generates": "wood", "desc": "玄水润脉 · 水生木"},
    {"id": "fire", "name": "火", "icon": "🔥", "color": "#c93b22", "bg": "#fdece8", "generates": "earth", "desc": "离火淬炼 · 火生土"},
    {"id": "earth", "name": "土", "icon": "⛰️", "color": "#9a6b28", "bg": "#f7efe0", "generates": "metal", "desc": "厚土载物 · 土生金"},
    {"id": "primordial", "name": "混元", "icon": "☯", "color": "#8740c2", "bg": "#f4ebfc", "generates": "all", "desc": "五行调和 · 与任意五行皆可共鸣"},
]

BILLBOARD_HERBS = {
    "sunburst_flower",
    "tinder_blossom",
    "frostjade_orchid",
    "iceheart_snow_lotus",
    "azure_lotus_fruit",
    "starfall_flower",
    "zixiao_orchid",
    "great_dao_bodhi_heart",
    "tianyuan_daoharmony_flower",
    "taiyi_immortal_flower",
}
LOTUS_HERBS = {
    "xuan_tide_lotus",
    "taiyin_purifying_lotus",
    "jiuyou_profound_ice_lotus",
    "primordial_creation_lotus",
}
CRYSTAL_HERBS = {
    "xuanyin_icemarrow_grass",
    "zhenyue_darkroot",
    "xuanming_primordial_ice_soul",
    "chaos_vajra_marrow",
}
GINSENG_HERBS = {
    "yellowbud_ginseng",
    "purple_sun_ginseng",
    "dragonblood_ageless_ginseng",
}
TALL_2B_HERBS = {"thundervein_vine", "darkscale_fern"}
TALL_15B_HERBS = {"clearheart_bamboo_shoot", "crimson_beard_herb"}

TRAIT_META = [
    {"id": "vitality", "name": "活血", "color": "#d94646", "group": "战斗气血", "desc": "气血恢复、生机续命、疗伤"},
    {"id": "spirit", "name": "聚元", "color": "#1c9ea8", "group": "战斗灵力", "desc": "灵力回复、聚气凝液、水灵滋养"},
    {"id": "fortify", "name": "强筋", "color": "#c98520", "group": "体魄防御", "desc": "锻骨淬体、抗性防御、圣体护盾"},
    {"id": "sharp", "name": "锋锐", "color": "#a82424", "group": "物理攻伐", "desc": "狂暴物攻、破军爆发、刚猛丹气"},
    {"id": "arcane", "name": "通玄", "color": "#9146c9", "group": "法术灵焰", "desc": "炽焰法攻、星穹真炎、玄法增幅"},
    {"id": "swift", "name": "轻灵", "color": "#2f9e5b", "group": "身法遁速", "desc": "御风轻身、移速遁法、凌空缓降"},
    {"id": "cultivation", "name": "培元", "color": "#c29200", "group": "修为积累", "desc": "修为增进、凝元养婴、天元合气"},
    {"id": "breakthrough", "name": "破障", "color": "#6c3bc9", "group": "境界突破", "desc": "筑基、结金、凝婴、化神、合道、飞升"},
    {"id": "insight", "name": "开窍", "color": "#2e6ec9", "group": "悟性神通", "desc": "启灵开窍、菩提悟道、灵机洞察"},
    {"id": "serenity", "name": "明心", "color": "#1c7c8c", "group": "心境镇魔", "desc": "稳固心境、镇压心魔、抵御反噬"},
    {"id": "purify", "name": "涤秽", "color": "#4f6b7a", "group": "清毒除秽", "desc": "清除负面、驱邪涤尘、消解丹毒"},
    {"id": "longevity", "name": "延年", "color": "#267a48", "group": "寿元长生", "desc": "驻颜延寿、九叶长生、太乙续命"},
    {"id": "marrow", "name": "洗髓", "color": "#a64298", "group": "灵根洗练", "desc": "星陨净脉、太虚洗灵、纯化灵根"},
    {"id": "heaven_seize", "name": "夺天", "color": "#b87900", "group": "逆天易体", "desc": "七阶仙丹、夺天造化、鸿蒙易体"},
]

THERMAL_BANDS = [
    {"id": "overcooled", "name": "寒", "desc": "极寒 · 深内", "min": -25, "max": -16, "color": "#1a6fc9", "bg": "#e6f2ff"},
    {"id": "cool", "name": "冷", "desc": "清冷 · 主内", "min": -15, "max": -6, "color": "#1d93a8", "bg": "#e4f8fa"},
    {"id": "balanced", "name": "温", "desc": "温润 · 调和", "min": -5, "max": 5, "color": "#2f8f54", "bg": "#e8f7ee"},
    {"id": "warm", "name": "热", "desc": "炙热 · 主外", "min": 6, "max": 15, "color": "#cc6e14", "bg": "#fff3e3"},
    {"id": "overheated", "name": "炎", "desc": "炽炎 · 极外", "min": 16, "max": 25, "color": "#c92a2a", "bg": "#ffe8e8"},
]

TIERS = [
    {"level": 1, "name": "凡品", "label": "一阶 · 凡品", "potency": 10, "color": "#5e6a73", "plaque": "竹简丹方牌", "plaqueBonus": 3, "tierPenalty": 0, "realm": "炼气 / 开脉"},
    {"level": 2, "name": "黄品", "label": "二阶 · 黄品", "potency": 30, "color": "#b88214", "plaque": "灵卷丹方牌", "plaqueBonus": 4, "tierPenalty": -3, "realm": "筑基"},
    {"level": 3, "name": "玄品", "label": "三阶 · 玄品", "potency": 90, "color": "#1f8f5a", "plaque": "青铜丹方牌", "plaqueBonus": 5, "tierPenalty": -6, "realm": "金丹"},
    {"level": 4, "name": "极品", "label": "四阶 · 极品", "potency": 360, "color": "#8740c2", "plaque": "玄玉丹方牌", "plaqueBonus": 6, "tierPenalty": -10, "realm": "元婴"},
    {"level": 5, "name": "灵品", "label": "五阶 · 灵品", "potency": 1440, "color": "#1487a6", "plaque": "紫金道牌", "plaqueBonus": 8, "tierPenalty": -14, "realm": "化神"},
    {"level": 6, "name": "天品", "label": "六阶 · 天品", "potency": 5760, "color": "#c97a00", "plaque": "天品星渊太极牌", "plaqueBonus": 10, "tierPenalty": -18, "realm": "合道"},
    {"level": 7, "name": "仙品", "label": "七阶 · 仙品", "potency": 23040, "color": "#a8248e", "plaque": "仙品紫金仙韵牌", "plaqueBonus": 12, "tierPenalty": -22, "realm": "渡劫飞升"},
]

QUALITY_TIERS = [
    {"id": "FLAWED", "name": "废丹", "min": 0, "max": 25, "canonical": 0, "mult": 0.50, "amp": 0, "trib": "无天劫", "color": "#8a2c2c"},
    {"id": "COARSE", "name": "粗成", "min": 26, "max": 49, "canonical": 40, "mult": 0.75, "amp": 0, "trib": "无天劫", "color": "#6b7280"},
    {"id": "STANDARD", "name": "中成", "min": 50, "max": 69, "canonical": 60, "mult": 1.00, "amp": 0, "trib": "无天劫", "color": "#374151"},
    {"id": "FINE", "name": "上成", "min": 70, "max": 82, "canonical": 76, "mult": 1.25, "amp": 0, "trib": "无天劫", "color": "#1f8f5a"},
    {"id": "REFINED", "name": "精成", "min": 83, "max": 90, "canonical": 86, "mult": 1.55, "amp": 0, "trib": "无天劫", "color": "#1387a6"},
    {"id": "TRIB_ONE", "name": "一纹劫丹", "min": 91, "max": 94, "canonical": 92, "mult": 1.90, "amp": 0, "trib": "普通雷劫（15秒 / 3道）", "color": "#b88214"},
    {"id": "TRIB_TWO", "name": "二纹劫丹", "min": 95, "max": 97, "canonical": 95, "mult": 2.40, "amp": 1, "trib": "中雷劫（40秒 / 8道）", "color": "#d47500"},
    {"id": "DAO_INITIAL", "name": "三纹道丹 · 初", "min": 98, "max": 105, "canonical": 100, "mult": 3.20, "amp": 2, "trib": "九霄大雷劫（70秒 / 18道）", "color": "#9b2fae"},
    {"id": "DAO_FULL", "name": "三纹道丹 · 圆", "min": 106, "max": 113, "canonical": 110, "mult": 3.70, "amp": 2, "trib": "九霄大雷劫（70秒 / 18道）", "color": "#b026a8"},
    {"id": "DAO_APEX", "name": "三纹道丹 · 极", "min": 114, "max": 120, "canonical": 120, "mult": 4.20, "amp": 2, "trib": "九霄大雷劫（70秒 / 18道）", "color": "#c71585"},
]

CAULDRONS = [
    {
        "id": "BAGUA",
        "itemId": "aewcys_alchemy:alchemy_furnace",
        "name": "玄青八卦炉",
        "role": "均衡全能",
        "integrity": 100,
        "maxPurity": 97,
        "maxBatch": 64,
        "meltTicks": 50,
        "brewMult": 1.0,
        "batchDiscount": 0.25,
        "thermalOffset": 0,
        "overheatWear": 18,
        "batchBonusDivisor": 0,
        "yangPurityBonus": 0,
        "ceilingLabel": "二纹劫丹（上限 97）",
        "ignition": "凡火 / 魂火 / 双火",
        "features": [
            "基准炉（铁镐拆移），适配 1~7 阶全系丹方，最高炼二纹劫丹（40s 中雷劫）",
            "满 64 组合炼减时 25%",
        ],
    },
    {
        "id": "LIHUO_CRIMSON",
        "itemId": "aewcys_alchemy:lihuo_crimson_furnace",
        "name": "离火赤金炉",
        "role": "极速量产",
        "integrity": 120,
        "maxPurity": 94,
        "maxBatch": 64,
        "meltTicks": 25,
        "brewMult": 0.55,
        "batchDiscount": 0.45,
        "thermalOffset": 6,
        "overheatWear": 32,
        "batchBonusDivisor": 4,
        "yangPurityBonus": 4,
        "ceilingLabel": "一纹劫丹（上限 94）",
        "ignition": "烈焰弹 / 炉底熔岩或岩浆块",
        "features": [
            "底温 +6，融化减半、凝丹提速 45%、满编合炼再减时 45%",
            "每满 4 颗额外增产 1 颗；非寒主料呈温/热稳态时 +4 成色",
            "寒料/残株入炉即炭化；雪球/冰可泄热浪过压，蒲扇 2~4 秒节奏鼓风提速",
        ],
    },
    {
        "id": "XUANBING_JADE",
        "itemId": "aewcys_alchemy:xuanbing_jade_furnace",
        "name": "玄冰寒玉鼎",
        "role": "寒境稳丹",
        "integrity": 160,
        "maxPurity": 95,
        "maxBatch": 64,
        "meltTicks": 90,
        "brewMult": 1.65,
        "batchDiscount": 0.15,
        "thermalOffset": 0,
        "overheatWear": 9,
        "batchBonusDivisor": 0,
        "yangPurityBonus": 0,
        "ceilingLabel": "中成保底 → 二纹劫丹（50~95）",
        "ignition": "魂火 + 炉周蓝冰/浮冰/冰/细雪或寒冷群系（极寒阵 1.45× 耗时）",
        "features": [
            "中成以上 100% 零损耗、粗成成率 78%；残株惩罚减半，耐久 160",
            "过寒 ≥2 档时 0 损炉降变为相近寒/冷丹（药效 ×0.80）",
            "真寒/冷丹按成色享 1.10×~1.80× 增幅；天劫损炉减免（常规 -65% / 极寒 -75%）",
        ],
    },
    {
        "id": "JIUXIAO_THUNDER",
        "itemId": "aewcys_alchemy:jiuxiao_thunder_furnace",
        "name": "九霄引雷鼎",
        "role": "终极渡劫",
        "integrity": 100,
        "maxPurity": 120,
        "maxBatch": 3,
        "meltTicks": 55,
        "brewMult": 1.15,
        "batchDiscount": 0.0,
        "thermalOffset": 0,
        "overheatWear": 22,
        "batchBonusDivisor": 0,
        "yangPurityBonus": 0,
        "ceilingLabel": "三纹道丹 · 极（上限 120）",
        "ignition": "凡/魂/双火 + 5 格内「紫水晶块插避雷针」引雷阵（≤4 根）",
        "features": [
            "单锅限 3 颗，唯一可破 97 上限、引 70s 18 雷炼三纹道丹（3.2×~4.2× +2级）",
            "1~4 根有效针加 +6/+12/+18/+24 纯度（≥3 阶或纯度 ≥85 生效）；≥3 针异变冷却减半",
            "普通避雷针与引雷针 1:1 抵消且减伤封顶 25%；大雷劫需金锭抢修",
        ],
    },
]


def load_icon_data_uri(item_short_id: str) -> str:
    tex = RES_ROOT / "assets" / "aewcys_alchemy" / "textures" / "item" / f"{item_short_id}.png"
    if not tex.exists():
        return ""
    with Image.open(tex) as im:
        im = im.convert("RGBA")
        # Minecraft .mcmeta animated item textures are vertical sprite strips (height > width):
        # crop strictly to the first square frame (0, 0, width, width).
        if im.height > im.width and im.height % im.width == 0:
            im = im.crop((0, 0, im.width, im.width))
        buf = io.BytesIO()
        im.save(buf, format="PNG", optimize=True)
        b64 = base64.b64encode(buf.getvalue()).decode("ascii")
    return f"data:image/png;base64,{b64}"


def thermal_band_id(val: int) -> str:
    if val <= -16:
        return "overcooled"
    if val <= -6:
        return "cool"
    if val <= 5:
        return "balanced"
    if val <= 15:
        return "warm"
    return "overheated"


def parse_spirit_herb_specs(lang: dict[str, str]) -> dict[str, dict[str, Any]]:
    java_path = JAVA_ROOT / "block" / "SpiritHerbSpec.java"
    src = java_path.read_text(encoding="utf-8")
    pattern = re.compile(
        r"public static final SpiritHerbSpec\s+([A-Z0-9_]+)\s*=\s*new SpiritHerbSpec\(\s*"
        r"(\d+)\s*,\s*(-?\d+)\s*,\s*(true|false)\s*,\s*(true|false)\s*,\s*(true|false)\s*,\s*"
        r"CenturyCondition\.([A-Z0-9_]+)\s*,\s*ParticleStyle\.([A-Z0-9_]+)\s*,\s*\"([^\"]+)\"\s*\);",
        re.MULTILINE,
    )
    specs: dict[str, dict[str, Any]] = {}
    for m in pattern.finditer(src):
        const_name = m.group(1).lower()
        tier_val = int(m.group(2))
        cond_key = m.group(8)
        dur_zh = "50分" if tier_val <= 2 else ("1.5小时" if tier_val <= 4 else ("2.2小时" if tier_val == 5 else "3.2小时"))
        cond_text = lang.get(cond_key, cond_key)
        specs[const_name] = {
            "tier": tier_val,
            "thermal": int(m.group(3)),
            "aquatic": m.group(4) == "true",
            "allowSoulSoil": m.group(5) == "true",
            "nightBloom": m.group(6) == "true",
            "centuryConditionEnum": m.group(7),
            "centuryConditionText": f"{cond_text}｜百年基准 {dur_zh}（裸种保底×0.5 / 奇观上限×5.0）",
        }
    return specs


def parse_patchouli_herbs() -> dict[str, str]:
    herb_dir = RES_ROOT / "assets" / "aewcys_alchemy" / "patchouli_books" / "alchemy_compendium" / "zh_cn" / "entries" / "herbs"
    lore_map: dict[str, str] = {}
    if not herb_dir.exists():
        return lore_map
    for p in sorted(herb_dir.glob("*.json")):
        try:
            d = json.loads(p.read_text(encoding="utf-8"))
        except Exception:
            continue
        texts = []
        for page in d.get("pages", []):
            if page.get("type") == "patchouli:multiblock":
                continue
            txt = page.get("text", "")
            if txt:
                clean = re.sub(r"\$\([^)]*\)", " ", txt)
                clean = re.sub(r"\s+", " ", clean).strip()
                texts.append(clean)
        if texts:
            traits_txt = next((t for t in texts if "药性" in t), texts[0])
            lore_map[p.stem] = traits_txt
    return lore_map


def read_vanilla_effects_flag() -> bool:
    java_path = JAVA_ROOT / "item" / "PillItem.java"
    src = java_path.read_text(encoding="utf-8")
    m = re.search(r"ENABLE_VANILLA_POTION_EFFECTS\s*=\s*(true|false)\s*;", src)
    return (m.group(1) == "true") if m else True


BIOME_LABEL_ZH: dict[str, str] = {
    "#c:is_river": "河流",
    "#c:is_beach": "沙滩/岸滩",
    "#c:is_swamp": "沼泽",
    "minecraft:dark_forest": "黑森林",
    "#c:is_forest": "森林",
    "#c:is_birch_forest": "桦木林",
    "#c:is_flower_forest": "繁花森林",
    "#c:is_desert": "沙漠",
    "#c:is_badlands": "恶地",
    "#c:is_savanna": "热带草原",
    "#c:is_mountain": "山地",
    "#c:is_mountain/peak": "高山峰巅",
    "#c:is_mountain/slope": "高山斜坡",
    "#c:is_hill": "丘陵",
    "#c:is_windswept": "风袭高坡",
    "#c:is_stony_shores": "石岸",
    "minecraft:meadow": "草甸",
    "#c:is_old_growth": "原始针叶林",
    "#c:is_taiga": "针叶林",
    "minecraft:sunflower_plains": "向日葵平原",
    "minecraft:bamboo_jungle": "竹林",
    "#c:is_jungle": "丛林",
    "#c:is_overworld": "主世界洞穴/地下",
    "#c:is_snowy": "雪域",
    "#c:is_snowy_plains": "积雪平原",
    "#c:is_icy": "冰原/冻峰",
    "#c:is_plateau": "高原",
    "minecraft:windswept_savanna": "风袭稀树高原",
    "minecraft:snowy_slopes": "积雪山坡",
    "minecraft:frozen_peaks": "冰封山峰",
    "#c:is_aquatic_icy": "冰河/冻洋",
    "minecraft:snowy_plains": "积雪平原",
    "minecraft:crimson_forest": "下界绯红森林",
    "minecraft:lush_caves": "繁茂洞穴",
    "minecraft:warm_ocean": "暖水海洋",
    "minecraft:lukewarm_ocean": "温水海洋",
    "minecraft:soul_sand_valley": "下界灵魂沙峡谷",
    "minecraft:jagged_peaks": "尖峭山峰",
    "minecraft:stony_peaks": "裸岩山峰",
    "minecraft:dripstone_caves": "溶洞",
    "minecraft:deep_dark": "深暗之域",
    "minecraft:frozen_ocean": "冻洋",
    "minecraft:deep_frozen_ocean": "深冻洋",
    "minecraft:basalt_deltas": "下界玄武岩三角洲",
    "#c:is_outer_end_island": "末地外岛",
    "#c:is_mushroom": "蘑菇岛",
}

CHEST_SOURCES_ZH: dict[str, str] = {
    "dewdrop_herb": "村庄 / 沉船 / 海底废墟箱",
    "qingling_sprout": "村庄箱",
    "nectar_moss": "村庄 / 沉船箱",
    "crimson_beard_herb": "废门 / 沙漠神殿箱",
    "ironbone_vine": "废门 / 矿井箱",
    "gale_grass": "村庄箱",
    "yellowbud_ginseng": "村庄 / 前哨 / 宝藏箱",
    "sunburst_flower": "村庄 / 前哨 / 神殿箱",
    "clearheart_bamboo_shoot": "村庄 / 沉船 / 丛林神庙箱",
    "stonemarrow_mushroom": "废弃矿井箱",
    "frostjade_orchid": "沉船 / 海底废墟箱",
    "tinder_blossom": "废门 / 矿井 / 沙漠神殿箱",
    "purple_sun_ginseng": "神殿 / 前哨 / 林地府邸箱",
    "azure_plume_grass": "前哨 / 宝藏 / 矿井 / 府邸箱",
    "iceheart_snow_lotus": "沉船 / 海底废墟 / 府邸箱",
    "xuan_tide_lotus": "沉船 / 海底废墟箱",
    "darkscale_fern": "矿井 / 神殿 / 要塞走廊箱",
    "dragonbeard_bloodvine": "废门 / 神殿 / 下界要塞 / 猪灵堡垒箱",
    "azure_lotus_fruit": "矿井 / 神殿 / 林地府邸箱",
    "bloodjade_coral_zhi": "海底废墟 / 宝藏 / 前哨箱",
    "xuanyin_icemarrow_grass": "远古城市箱（含冰窖箱）",
    "vajra_bodhi_leaf": "神殿 / 府邸 / 要塞 / 试炼宝库箱",
    "nether_moss": "下界要塞 / 猪灵堡垒箱（主线：寒草+废丹催变）",
    "thundervein_vine": "矿井 / 试炼宝库箱（主线：天劫劈3品草）",
    "zixiao_orchid": "神殿 / 府邸 / 要塞 / 试炼 / 远古城市箱",
    "zhenyue_darkroot": "远古城市箱",
    "taiyin_purifying_lotus": "远古城市箱（含冰窖箱）",
    "chixiao_phoenix_grass": "下界要塞 / 猪灵堡垒箱",
    "starfall_flower": "末地城宝藏箱",
    "nine_leaf_lingzhi": "林地府邸 / 要塞图书馆 / 不祥宝库（主线：双火炉衍生）",
    "taixu_starmarrow_vine": "末地城 / 要塞图书馆 / 不祥宝库（~1/50箱，最多1棵）",
    "jiuyou_profound_ice_lotus": "远古城市 / 远古冰窖箱（~1/42~56箱，最多1棵）",
    "solar_truefire_zhi": "猪灵堡垒宝藏 / 普通箱（~1/48~71箱，最多1棵）",
    "great_dao_bodhi_heart": "要塞图书馆 / 远古城市 / 试炼宝库（~1/45~71箱，最多1棵）",
    "tianyuan_daoharmony_flower": "试炼不祥·普通宝库 / 末地城箱（~1/45~71箱，最多1棵）",
    "dragonblood_ageless_ginseng": "末地城 / 要塞走廊祭坛箱（~1/50~71箱，最多1棵）",
    "primordial_creation_lotus": "末地城 / 试炼不祥宝库（~1/45~50箱，最多1棵）",
    "taiyi_immortal_flower": "末地城 / 要塞走廊 / 不祥宝库（~1/45~71箱，最多1棵）",
    "undying_phoenix_plume": "猪灵堡垒宝藏 / 普通箱（~1/48~71箱，最多1棵）",
    "xuanming_primordial_ice_soul": "远古城市冰窖 / 远古城市箱（~1/42~56箱，最多1棵）",
    "ziwei_heaven_fruit": "末地城 / 远古城市 / 试炼普通宝库（~1/50~71箱，最多1棵）",
    "chaos_vajra_marrow": "远古城市 / 试炼不祥宝库（~1/45~56箱，最多1棵）",
}


def load_wild_worldgen_summary() -> dict[str, list[str]]:
    wg_dir = RES_ROOT / "data" / "aewcys_alchemy" / "worldgen" / "configured_feature"
    tag_dir = RES_ROOT / "data" / "aewcys_alchemy" / "tags" / "worldgen" / "biome" / "herb_habitat"
    by_herb: dict[str, list[str]] = {}
    if not wg_dir.exists():
        return by_herb
    for cfg_path in sorted(wg_dir.glob("herb_*.json")):
        d = json.loads(cfg_path.read_text(encoding="utf-8"))
        cfg = d.get("config", {})
        herb_id = cfg.get("herb", "").split(":", 1)[-1]
        if not herb_id:
            continue
        habitat_name = cfg_path.stem.removeprefix("herb_")
        tag_path = tag_dir / f"{habitat_name}.json"
        biome_names: list[str] = []
        if tag_path.exists():
            tag_json = json.loads(tag_path.read_text(encoding="utf-8"))
            biome_names = [BIOME_LABEL_ZH.get(b, b.split(":", 1)[-1]) for b in tag_json.get("values", [])]
        chance_pct = cfg.get("cluster_chance", 0.0) * 100.0
        min_c = int(cfg.get("min_count", 1))
        max_c = int(cfg.get("max_count", 1))
        cnt_str = f"{min_c}~{max_c}株" if min_c != max_c else f"{min_c}株"
        rate_note = "每紫晶洞" if cfg.get("companion_filter") == "near_amethyst" else "每区块"
        label = " / ".join(dict.fromkeys(biome_names))
        if habitat_name == "starfall_flower_end":
            label = f"末地：{label}"
        elif habitat_name == "starfall_flower_overworld_peak":
            label = f"主世界夜山：{label}"
        by_herb.setdefault(herb_id, []).append(f"{label}（{chance_pct:.2g}%/{rate_note} · {cnt_str}）")
    return by_herb


def resolve_herb_distribution(short: str, tier: int, wild_map: dict[str, list[str]]) -> str:
    wild_entries = wild_map.get(short, [])
    chest_note = CHEST_SOURCES_ZH.get(short, "")
    parts: list[str] = []
    if tier >= 6:
        parts.append("野外不生成（仅限终局宝箱，单箱最多 1 棵）")
        if chest_note:
            parts.append(f"宝箱：{chest_note}")
    else:
        if wild_entries:
            parts.append("野外：" + "；".join(wild_entries))
        if chest_note:
            parts.append(f"宝箱/特殊：{chest_note}")
        if 1 <= tier <= 3:
            parts.append("兜底：流浪商人 18% 几率售 1 棵")
    return " ｜ ".join(parts)


def parse_pill_effects() -> dict[str, dict[str, Any]]:
    java_path = JAVA_ROOT / "item" / "PillItem.java"
    src = java_path.read_text(encoding="utf-8")

    # Map enum constant -> short item id (from AewcysAlchemyRegistries.java)
    reg_src = (JAVA_ROOT / "registry" / "AewcysAlchemyRegistries.java").read_text(encoding="utf-8")
    enum_to_item: dict[str, str] = {}
    for m in re.finditer(r'ITEMS\.registerItem\(\s*"([^"]+)"\s*,\s*props\s*->\s*new PillItem\([^,]+,\s*PillItem\.PillKind\.([A-Z0-9_]+)\)', reg_src):
        enum_to_item[m.group(2)] = f"aewcys_alchemy:{m.group(1)}"

    # Extract maxDoses() per PillKind
    max_doses_by_item: dict[str, int] = {}
    for enum_name, item_id in enum_to_item.items():
        if re.match(r"^(METAL|WOOD|WATER|FIRE|EARTH)_ROOT_T[1-5]$", enum_name):
            max_doses_by_item[item_id] = 3
        else:
            max_doses_by_item[item_id] = 0
    md_block_match = re.search(r"public int maxDoses\(\)\s*\{(.*?)\n\s{8}\}", src, re.DOTALL)
    if md_block_match:
        md_body = md_block_match.group(1)
        for cm in re.finditer(r"case\s+([A-Z0-9_,\s]+?)\s*->\s*(\d+)\s*;", md_body):
            dose_val = int(cm.group(2))
            for raw_tok in cm.group(1).split(","):
                tok = raw_tok.strip()
                if tok in enum_to_item:
                    max_doses_by_item[enum_to_item[tok]] = dose_val

    # Extract each `case KIND -> { ... }` block
    case_re = re.compile(r"case\s+([A-Z0-9_]+)\s*->\s*\{(.*?)\n\s{16}\}", re.DOTALL)
    effects_by_item: dict[str, dict[str, Any]] = {}
    for m in case_re.finditer(src):
        kind = m.group(1)
        body = m.group(2)
        item_id = enum_to_item.get(kind)
        if not item_id:
            continue

        clear_harmful = "clearHarmfulEffects" in body
        heal_match = re.search(r"livingEntity\.heal\(([0-9.]+)f\s*\*\s*scale\)", body)
        heal_base = float(heal_match.group(1)) if heal_match else 0.0
        perm_armor_match = re.search(r"addPermanentArmor\(livingEntity,\s*([0-9.]+)\s*\*\s*scale\)", body)
        perm_armor_base = float(perm_armor_match.group(1)) if perm_armor_match else 0.0
        combat_match = re.search(
            r"applyCombatBuff\(livingEntity,\s*([0-9.]+)\s*\*\s*scale,\s*([0-9.]+)\s*\*\s*scale,\s*(\d+)\)", body
        )
        combat_atk_base = float(combat_match.group(1)) if combat_match else 0.0
        combat_spell_base = float(combat_match.group(2)) if combat_match else 0.0
        combat_sec = int(combat_match.group(3)) // 20 if combat_match else 0
        speed_match = re.search(
            r"applySpeedBuff\(livingEntity,\s*Math\.min\([^,]+,\s*([0-9.]+)\s*\*\s*scale\),\s*(\d+)\)", body
        )
        speed_base = float(speed_match.group(1)) if speed_match else 0.0
        speed_sec = int(speed_match.group(2)) // 20 if speed_match else 0

        eff_list = []
        eff_re = re.compile(
            r"new MobEffectInstance\(MobEffects\.([A-Z_]+),\s*(?:Math\.round\((\d+)\s*\*\s*scale\)|(\d+)),\s*([^)]+)\)"
        )
        for em in eff_re.finditer(body):
            eff_key = em.group(1)
            ticks = int(em.group(2) or em.group(3))
            scales_dur = em.group(2) is not None
            amp_expr = em.group(4).strip()
            scales_amp = "ampBoost" in amp_expr
            base_amp = 0
            amp_num = re.search(r"^(\d+)", amp_expr)
            if amp_num:
                base_amp = int(amp_num.group(1))
            extra_note = ""
            if "quality.purity() >= 83" in amp_expr:
                extra_note = "精成及以上等级+1"
            elif eff_key == "SLOW_FALLING" and "if (quality.purity() >= 83)" in body:
                extra_note = "仅精成及以上触发"

            eff_list.append({
                "key": eff_key,
                "name": MOB_EFFECT_ZH.get(eff_key, eff_key),
                "baseTicks": ticks,
                "scalesDuration": scales_dur,
                "baseAmp": base_amp,
                "scalesAmp": scales_amp,
                "note": extra_note,
            })

        effects_by_item[item_id] = {
            "clearHarmful": clear_harmful,
            "healBase": heal_base,
            "permArmorBase": perm_armor_base,
            "combatAtkBase": combat_atk_base,
            "combatSpellBase": combat_spell_base,
            "combatSec": combat_sec,
            "speedBase": speed_base,
            "speedSec": speed_sec,
            "effects": eff_list,
            "maxDoses": max_doses_by_item.get(item_id, 0),
        }
    return effects_by_item


def plant_style_label(short_id: str) -> str:
    if short_id in BILLBOARD_HERBS:
        return "向日葵式转向花朵"
    if short_id in LOTUS_HERBS:
        return "浮水叠叶立体莲花"
    if short_id in CRYSTAL_HERBS:
        return "晶簇像素灵矿"
    if short_id in GINSENG_HERBS:
        return "埋土顶花参类"
    if short_id in TALL_2B_HERBS:
        return "两格高灵植"
    if short_id in TALL_15B_HERBS:
        return "一格半高灵植"
    return "像素草本灵植"


def build_xianxia_obj(short_id: str) -> dict[str, Any]:
    role, dandu, stats = XIANXIA_BONUSES.get(short_id, ("修仙灵丹", 5, []))
    return {
        "role": role,
        "danduBase": dandu,
        "stats": [
            {"label": lbl, "base": val, "unit": unit, "scales": sc, "kind": kind}
            for (lbl, val, unit, sc, kind) in stats
        ],
    }


def main() -> None:
    lang = json.loads((RES_ROOT / "assets" / "aewcys_alchemy" / "lang" / "zh_cn.json").read_text(encoding="utf-8"))
    hp_raw = json.loads((RES_ROOT / "data" / "aewcys_alchemy" / "data_maps" / "item" / "herb_properties.json").read_text(encoding="utf-8"))["values"]
    herb_specs = parse_spirit_herb_specs(lang)
    patchouli_lore = parse_patchouli_herbs()
    wild_worldgen_map = load_wild_worldgen_summary()
    vanilla_effects_enabled = read_vanilla_effects_flag()
    pill_effects = parse_pill_effects()

    def resolve_item_name(item_id: str) -> str:
        if item_id.startswith("aewcys_alchemy:"):
            short = item_id.split(":", 1)[1]
            return lang.get(f"item.aewcys_alchemy.{short}") or lang.get(f"block.aewcys_alchemy.{short}") or short
        return VANILLA_NAMES_ZH.get(item_id, item_id.split(":", 1)[-1])

    # 1. Build herbs & catalysts catalog
    herbs: list[dict[str, Any]] = []
    for item_id, props in hp_raw.items():
        is_mod = item_id.startswith("aewcys_alchemy:")
        short = item_id.split(":", 1)[1]
        is_spirit_herb = is_mod and short in herb_specs
        spec = herb_specs.get(short, {})
        toxic = bool(props.get("toxic", False))
        category = "toxic" if toxic else ("herb" if is_spirit_herb else "aux")
        thermal = int(props.get("thermal", 0))
        hint_key = props.get("hint_key", "")
        herbs.append({
            "id": item_id,
            "shortId": short,
            "name": resolve_item_name(item_id),
            "isSpiritHerb": is_spirit_herb,
            "category": category,
            "tier": int(props.get("tier", 1)),
            "potency": int(props.get("potency", 10)),
            "thermal": thermal,
            "thermalBand": thermal_band_id(thermal),
            "primaryTrait": props.get("primary_trait"),
            "secondaryTrait": props.get("secondary_trait"),
            "element": props.get("element", "none"),
            "canBeAux": bool(props.get("can_be_aux", False)),
            "purityDelta": int(props.get("purity_delta", 0)),
            "speedDelta": float(props.get("speed_delta", 0.0)),
            "tribulationGuard": float(props.get("tribulation_guard", 0.0)),
            "bonusYield": int(props.get("bonus_yield", 0)),
            "toxic": toxic,
            "hint": lang.get(hint_key, ""),
            "icon": load_icon_data_uri(short) if is_mod else "",
            "centuryIcon": load_icon_data_uri(f"{short}_century") if is_spirit_herb else "",
            "emoji": "" if is_mod else VANILLA_EMOJI.get(item_id, "🧪"),
            "aquatic": bool(spec.get("aquatic", False)),
            "allowSoulSoil": bool(spec.get("allowSoulSoil", False)),
            "nightBloom": bool(spec.get("nightBloom", False)),
            "centuryCondition": spec.get("centuryConditionText", ""),
            "distribution": resolve_herb_distribution(short, int(props.get("tier", 1)), wild_worldgen_map) if is_spirit_herb else "",
            "plantStyle": plant_style_label(short) if is_spirit_herb else "",
            "lore": patchouli_lore.get(short, ""),
        })

    herbs.sort(key=lambda h: (0 if h["isSpiritHerb"] else (2 if h["toxic"] else 1), h["tier"], -h["potency"], h["name"]))

    # 2. Build alchemy recipes list
    recipes: list[dict[str, Any]] = []
    mutation_entries: list[dict[str, Any]] = []

    for fpath in sorted(glob.glob(str(RES_ROOT / "data" / "aewcys_alchemy" / "recipe" / "*.json"))):
        d = json.loads(Path(fpath).read_text(encoding="utf-8"))
        if d.get("type") != "aewcys_alchemy:alchemy":
            continue
        pill_id = d["result"]["id"]
        short = pill_id.split(":", 1)[1]
        ing_ids = [ing["item"] for ing in d.get("ingredients", []) if "item" in ing]
        trait_reqs = [
            {"trait": tr["trait"], "minPotency": float(tr["min_potency"])}
            for tr in d.get("trait_requirements", [])
        ]
        mut_cat = d.get("mutation_catalyst", {}).get("item") if isinstance(d.get("mutation_catalyst"), dict) else None
        mut_req_century = bool(d.get("mutation_requires_century", False))
        mut_res = d.get("mutation_result", {}).get("id") if isinstance(d.get("mutation_result"), dict) else None

        aura_int = int(d.get("aura_color", 0xFFFFFF))
        tier_int = int(d.get("tier", 1))
        is_root_pill = bool(re.match(r"^(metal|wood|water|fire|earth)_root_pill_t[1-5]$", short))
        cat_meta = resolve_pill_category(short, is_root_pill)
        elem_id = d.get("element", "none")
        eff_data = pill_effects.get(pill_id, {"clearHarmful": False, "healBase": 0.0, "effects": [], "maxDoses": 3 if is_root_pill else 0})
        rec_obj = {
            "id": Path(fpath).stem,
            "pillId": pill_id,
            "shortId": short,
            "name": resolve_item_name(pill_id),
            "tier": tier_int,
            "category": cat_meta["id"],
            "categoryName": cat_meta["name"],
            "categoryOrder": cat_meta["order"],
            "element": elem_id,
            "elementOrder": ELEMENT_SORT_ORDER.get(elem_id, 6),
            "requiredElement": d.get("required_element"),
            "rootWeightBonus": ROOT_WEIGHT_BY_TIER.get(tier_int, 0) if is_root_pill else 0,
            "maxDoses": int(eff_data.get("maxDoses", 3 if is_root_pill else 0)),
            "ingredients": ing_ids,
            "traitRequirements": trait_reqs,
            "preferredThermal": d.get("preferred_thermal", "balanced"),
            "flame": d.get("flame", "any"),
            "brewTicks": int(d.get("brew_ticks", 200)),
            "auraColor": f"#{aura_int:06x}",
            "tribulationStrikes": int(d.get("tribulation_strikes", 0)),
            "tribulationDamage": float(d.get("tribulation_damage", 0.0)),
            "tribulationArmorWear": int(d.get("tribulation_armor_wear", 0)),
            "mutationCatalyst": mut_cat,
            "mutationRequiresCentury": mut_req_century,
            "mutationResult": mut_res,
            "mutationResultName": resolve_item_name(mut_res) if mut_res else None,
            "isMutation": False,
            "mutationSourcePill": None,
            "mutationSourceName": None,
            "effects": eff_data,
            "xianxia": build_xianxia_obj(short),
            "icon": load_icon_data_uri(short),
        }
        recipes.append(rec_obj)

        if mut_res and mut_cat:
            mshort = mut_res.split(":", 1)[1]
            m_cat = resolve_pill_category(mshort, False)
            mut_eff_data = pill_effects.get(mut_res, {"clearHarmful": False, "healBase": 0.0, "effects": [], "maxDoses": 2})
            mutation_entries.append({
                "id": mshort,
                "pillId": mut_res,
                "shortId": mshort,
                "name": resolve_item_name(mut_res),
                "tier": min(7, int(d.get("tier", 5)) + 1),
                "category": m_cat["id"],
                "categoryName": m_cat["name"],
                "categoryOrder": m_cat["order"],
                "element": "primordial",
                "elementOrder": ELEMENT_SORT_ORDER["primordial"],
                "requiredElement": None,
                "rootWeightBonus": 0,
                "maxDoses": int(mut_eff_data.get("maxDoses", 2)),
                "ingredients": ing_ids,
                "traitRequirements": trait_reqs,
                "preferredThermal": d.get("preferred_thermal", "balanced"),
                "flame": d.get("flame", "dual"),
                "brewTicks": int(d.get("brew_ticks", 240)),
                "auraColor": "#a855f7",
                "tribulationStrikes": int(d.get("tribulation_strikes", 5)) + 2,
                "tribulationDamage": float(d.get("tribulation_damage", 16.0)) + 2.0,
                "tribulationArmorWear": int(d.get("tribulation_armor_wear", 24)) + 4,
                "mutationCatalyst": mut_cat,
                "mutationRequiresCentury": mut_req_century,
                "mutationResult": None,
                "mutationResultName": None,
                "isMutation": True,
                "mutationSourcePill": pill_id,
                "mutationSourceName": resolve_item_name(pill_id),
                "effects": mut_eff_data,
                "xianxia": build_xianxia_obj(mshort),
                "icon": load_icon_data_uri(mshort),
            })

    recipes.extend(mutation_entries)
    recipes.sort(key=lambda r: (r["tier"], 1 if r["isMutation"] else 0, r["name"]))

    # Attach cauldron icons if available
    cauldrons_out = []
    for c in CAULDRONS:
        c_copy = dict(c)
        short = c["itemId"].split(":", 1)[1]
        c_copy["icon"] = load_icon_data_uri(short)
        cauldrons_out.append(c_copy)

    # Extra icons (charred pill, plaques, bottle, fan, spade)
    extra_icons = {}
    for key in [
        "charred_pill",
        "pill_bottle",
        "palm_fan",
        "jade_herb_spade",
        "soul_flint_and_steel",
        "recipe_plaque_tier1",
        "recipe_plaque_tier2",
        "recipe_plaque_tier3",
        "recipe_plaque_tier4",
        "recipe_plaque_tier5",
        "recipe_plaque_tier6",
        "recipe_plaque_tier7",
    ]:
        extra_icons[key] = load_icon_data_uri(key)

    payload = {
        "meta": {
            "modName": "太上丹经 · 修仙炼丹模组",
            "modId": "aewcys_alchemy",
            "mcVersion": "1.21.1",
            "generatedDate": str(date.today()),
            "recipeCount": len(recipes),
            "spiritHerbCount": sum(1 for h in herbs if h["isSpiritHerb"]),
            "totalMaterialCount": len(herbs),
            "vanillaEffectsEnabled": vanilla_effects_enabled,
        },
        "traits": TRAIT_META,
        "categories": PILL_CATEGORIES,
        "elements": FIVE_ELEMENTS,
        "thermalBands": THERMAL_BANDS,
        "tiers": TIERS,
        "qualityTiers": QUALITY_TIERS,
        "cauldrons": cauldrons_out,
        "herbs": herbs,
        "recipes": recipes,
        "extraIcons": extra_icons,
    }

    WIKI_DIR.mkdir(parents=True, exist_ok=True)
    out_file = WIKI_DIR / "data.js"
    js_content = (
        "// Auto-generated by tools/build_wiki_data.py — DO NOT EDIT BY HAND\n"
        "window.ALCHEMY_WIKI_DATA = "
        + json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
        + ";\n"
    )
    out_file.write_text(js_content, encoding="utf-8")
    print(
        f"[OK] Generated {out_file} ({out_file.stat().st_size / 1024:.1f} KB): "
        f"{len(recipes)} pills ({len(mutation_entries)} mutation), "
        f"{payload['meta']['spiritHerbCount']} spirit herbs + "
        f"{len(herbs) - payload['meta']['spiritHerbCount']} vanilla catalysts."
    )


if __name__ == "__main__":
    main()
