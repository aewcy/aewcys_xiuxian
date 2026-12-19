#!/usr/bin/env python3
"""
Idempotently syncs all 42 seven-tier spirit herbs into Patchouli's official book
(`alchemy_compendium`) for both `zh_cn` and `en_us`:
  - Removes any orphaned `alchemy_manual` folder
  - Enforces Tier 1..7 `sortnum` (1..42)
  - Produces strictly 3 clean pages per herb:
      [0] patchouli:spotlight (traits, thermal, potency, aux role)
      [1] patchouli:text      (concise Where/Grow/Century without overflow or boilerplate)
      [2] patchouli:multiblock (single 3D Century Environment diorama + brief caption)

Safe to run repeatedly (100% idempotent).

Run from repo root:
    python tools/sync_patchouli_compendium.py
"""

from __future__ import annotations

import json
import re
import shutil
from pathlib import Path
from typing import Any

MOD_ID = "aewcys_alchemy"
REPO_ROOT = Path(__file__).resolve().parent.parent
JAVA_ROOT = REPO_ROOT / "src" / "main" / "java" / "com" / "aewcys" / "alchemy"
RES_ROOT = REPO_ROOT / "src" / "main" / "resources"
COMPENDIUM_ROOT = RES_ROOT / "assets" / MOD_ID / "patchouli_books" / "alchemy_compendium"
LEGACY_MANUAL_ROOT = RES_ROOT / "assets" / MOD_ID / "patchouli_books" / "alchemy_manual"
LANG_ZH = json.loads((RES_ROOT / "assets" / MOD_ID / "lang" / "zh_cn.json").read_text(encoding="utf-8"))
LANG_EN = json.loads((RES_ROOT / "assets" / MOD_ID / "lang" / "en_us.json").read_text(encoding="utf-8"))

# Ordered 1..42 matching SpiritHerbSpec & creative tab tier progression
HERB_ORDER: list[str] = [
    # Tier 1
    "dewdrop_herb", "crimson_beard_herb", "qingling_sprout", "ironbone_vine", "gale_grass", "nectar_moss",
    # Tier 2
    "clearheart_bamboo_shoot", "tinder_blossom", "yellowbud_ginseng", "frostjade_orchid", "stonemarrow_mushroom", "sunburst_flower",
    # Tier 3
    "xuan_tide_lotus", "purple_sun_ginseng", "darkscale_fern", "dragonbeard_bloodvine", "azure_plume_grass", "iceheart_snow_lotus",
    # Tier 4
    "nether_moss", "thundervein_vine", "bloodjade_coral_zhi", "azure_lotus_fruit", "xuanyin_icemarrow_grass", "vajra_bodhi_leaf",
    # Tier 5
    "nine_leaf_lingzhi", "starfall_flower", "chixiao_phoenix_grass", "taiyin_purifying_lotus", "zixiao_orchid", "zhenyue_darkroot",
    # Tier 6
    "taixu_starmarrow_vine", "jiuyou_profound_ice_lotus", "solar_truefire_zhi", "great_dao_bodhi_heart", "tianyuan_daoharmony_flower", "dragonblood_ageless_ginseng",
    # Tier 7
    "primordial_creation_lotus", "taiyi_immortal_flower", "undying_phoenix_plume", "xuanming_primordial_ice_soul", "ziwei_heaven_fruit", "chaos_vajra_marrow",
]

# Concise biome / chest distribution notes (full drop % and cluster limits live in Wiki & cultivation_guide)
DIST_NOTES: dict[str, tuple[str, str]] = {
    # Tier 1
    "dewdrop_herb": (
        "$(l)分布$()：河 / 滩 / 沼泽水岸；村庄·沉船·废墟箱",
        "$(l)Where$(): Rivers, Beaches & Swamps; Village/Shipwreck/Ruin chests",
    ),
    "crimson_beard_herb": (
        "$(l)分布$()：沙漠 / 恶地 / 草原沙边；废门·神殿箱",
        "$(l)Where$(): Deserts, Badlands & Savannas; Portal/Pyramid chests",
    ),
    "qingling_sprout": (
        "$(l)分布$()：森林 / 桦木 / 繁花林；村庄箱",
        "$(l)Where$(): Forests, Birch & Flower Forests; Village chests",
    ),
    "ironbone_vine": (
        "$(l)分布$()：山地 / 丘陵 / 石岸岩坡；废门·矿井箱",
        "$(l)Where$(): Mountains, Hills & Stony Shores; Portal/Mineshaft chests",
    ),
    "gale_grass": (
        "$(l)分布$()：草甸 / 风袭丘陵 Y≥90；村庄箱",
        "$(l)Where$(): Meadows & Windswept Hills Y>=90; Village chests",
    ),
    "nectar_moss": (
        "$(l)分布$()：沼泽 / 红树林 / 黑森林水洼；村庄·沉船箱",
        "$(l)Where$(): Swamps & Dark Forest shade; Village/Shipwreck chests",
    ),
    # Tier 2
    "clearheart_bamboo_shoot": (
        "$(l)分布$()：竹林 / 丛林 / 黑森林暗处；村庄·沉船·神庙箱",
        "$(l)Where$(): Bamboo, Jungles & Dark Forest; Village/Temple chests",
    ),
    "tinder_blossom": (
        "$(l)分布$()：主世界近熔岩/岩浆块处；废门·矿井·神殿箱",
        "$(l)Where$(): Near Overworld Lava/Magma; Portal/Mineshaft/Pyramid chests",
    ),
    "yellowbud_ginseng": (
        "$(l)分布$()：原始针叶 / 针叶 / 黑森林；村庄·前哨·宝藏箱",
        "$(l)Where$(): Old Growth Taiga, Taiga & Dark Forest; Village/Outpost chests",
    ),
    "frostjade_orchid": (
        "$(l)分布$()：雪原 / 冰原 / 冻峰；沉船·海底废墟箱",
        "$(l)Where$(): Snowy Plains, Ice Spikes & Snowy Taiga; Shipwreck/Ruin chests",
    ),
    "stonemarrow_mushroom": (
        "$(l)分布$()：溶洞 / 地下矿洞；废弃矿井箱",
        "$(l)Where$(): Dripstone & Overworld caves; Mineshaft chests",
    ),
    "sunburst_flower": (
        "$(l)分布$()：向日葵/繁花林/草原/草甸；村庄·前哨·神殿箱",
        "$(l)Where$(): Sunflower, Flower Forest, Savanna & Meadow; Village/Temple chests",
    ),
    # Tier 3
    "xuan_tide_lotus": (
        "$(l)分布$()：冰河 / 冻洋 / 雪原水面；沉船·废墟箱",
        "$(l)Where$(): Frozen Rivers/Oceans & Snowy water; Shipwreck/Ruin chests",
    ),
    "purple_sun_ginseng": (
        "$(l)分布$()：热带/风袭高原 Y≥85；前哨·神殿·府邸箱",
        "$(l)Where$(): Savanna Plateaus Y>=85; Outpost/Temple/Mansion chests",
    ),
    "darkscale_fern": (
        "$(l)分布$()：深暗洞 Y≤16 近青金石/黑曜石；矿井·神殿·要塞箱",
        "$(l)Where$(): Deep caves Y<=16 near Lapis/Obsidian; Mineshaft/Stronghold chests",
    ),
    "dragonbeard_bloodvine": (
        "$(l)分布$()：下界绯红森林；废门·要塞·堡垒箱",
        "$(l)Where$(): Nether Crimson Forest; Portal/Fortress/Bastion chests",
    ),
    "azure_plume_grass": (
        "$(l)分布$()：高山峰巅/风袭坡 Y≥135；矿井·前哨·宝藏·府邸箱",
        "$(l)Where$(): High Peaks Y>=135; Mineshaft/Outpost/Treasure/Mansion chests",
    ),
    "iceheart_snow_lotus": (
        "$(l)分布$()：冰峰 / 雪坡 / 冰原高处；沉船·废墟·府邸箱",
        "$(l)Where$(): Frozen Peaks, Snowy Slopes & Ice Spikes; Shipwreck/Mansion chests",
    ),
    # Tier 4
    "nether_moss": (
        "$(l)获取$()：废丹点灵魂土 2~3 品寒草；灵魂沙峡谷/堡垒箱偶见",
        "$(l)Obtain$(): Charred Pill on Soul Soil T2-3 cold herb; Soul Sand Valley/Fortress",
    ),
    "thundervein_vine": (
        "$(l)获取$()：天劫淬 3 品陆草；尖峭峰·铜矿洞·试炼箱极罕",
        "$(l)Obtain$(): Tribulation on T3 land herb; Jagged Peaks, Copper caves & Vaults",
    ),
    "bloodjade_coral_zhi": (
        "$(l)分布$()：暖/温水海洋岛礁与沙滩；海底废墟·宝藏箱",
        "$(l)Where$(): Warm/Lukewarm Ocean shores; Ocean Ruin & Treasure chests",
    ),
    "azure_lotus_fruit": (
        "$(l)分布$()：繁茂洞穴近苔藓/发光浆果；矿井·神殿·府邸箱",
        "$(l)Where$(): Lush Caves near Moss & Glow Berries; Mineshaft/Mansion chests",
    ),
    "xuanyin_icemarrow_grass": (
        "$(l)分布$()：雪域/冰原/冻洋深寒暗洞 Y≤68；远古城市",
        "$(l)Where$(): Cold deep caves Y<=68 under Ice/Snow; Ancient City chests",
    ),
    "vajra_bodhi_leaf": (
        "$(l)分布$()：神殿·府邸·要塞·试炼箱；原始林/丛林极罕",
        "$(l)Where$(): Temple/Mansion/Stronghold/Trial chests; Old Growth/Jungle rare",
    ),
    # Tier 5
    "nine_leaf_lingzhi": (
        "$(l)获取$()：双火 4~5 阶炉旁百年 4 阶草衍生；蘑菇岛/府邸·图书馆·不祥箱",
        "$(l)Obtain$(): Dual-Flame T4-5 brew near Century T4 herb; Mushroom/Mansion/Vault",
    ),
    "starfall_flower": (
        "$(l)分布$()：末地外岛 / 主世界峰巅 Y≥150；末地城箱",
        "$(l)Where$(): End outer islands / High Peaks Y>=150; End City chests",
    ),
    "chixiao_phoenix_grass": (
        "$(l)分布$()：下界玄武岩三角洲近熔岩；要塞·堡垒箱",
        "$(l)Where$(): Nether Basalt Deltas near Lava; Fortress & Bastion chests",
    ),
    "taiyin_purifying_lotus": (
        "$(l)分布$()：冻洋 / 深冻洋浮冰水面；远古城市",
        "$(l)Where$(): Frozen/Deep Frozen Ocean water; Ancient City chests",
    ),
    "zixiao_orchid": (
        "$(l)分布$()：地下紫晶洞旁；神殿·府邸·要塞·试炼·远古箱",
        "$(l)Where$(): Amethyst Geodes; Temple/Mansion/Stronghold/Trial/Ancient chests",
    ),
    "zhenyue_darkroot": (
        "$(l)分布$()：深暗之域幽匿边沿；远古城市箱",
        "$(l)Where$(): Deep Dark sculk edges; Ancient City chests",
    ),
    # Tier 6 (Chests ONLY)
    "taixu_starmarrow_vine": (
        "$(l)获取$()：$(c)仅宝箱$()（末地城 / 要塞图书馆 / 不祥宝库）",
        "$(l)Obtain$(): $(c)Chests only$() (End City, Stronghold Library, Ominous Vault)",
    ),
    "jiuyou_profound_ice_lotus": (
        "$(l)获取$()：$(c)仅宝箱$()（远古城市 / 远古冰窖箱）",
        "$(l)Obtain$(): $(c)Chests only$() (Ancient City & Ice Box)",
    ),
    "solar_truefire_zhi": (
        "$(l)获取$()：$(c)仅宝箱$()（猪灵堡垒宝藏 / 堡垒普通箱）",
        "$(l)Obtain$(): $(c)Chests only$() (Bastion Treasure & Bastion chests)",
    ),
    "great_dao_bodhi_heart": (
        "$(l)获取$()：$(c)仅宝箱$()（要塞 / 远古城市 / 试炼宝库）",
        "$(l)Obtain$(): $(c)Chests only$() (Stronghold, Ancient City, Trial Vaults)",
    ),
    "tianyuan_daoharmony_flower": (
        "$(l)获取$()：$(c)仅宝箱$()（试炼·不祥宝库 / 末地城宝藏）",
        "$(l)Obtain$(): $(c)Chests only$() (Trial/Ominous Vaults, End City Treasure)",
    ),
    "dragonblood_ageless_ginseng": (
        "$(l)获取$()：$(c)仅宝箱$()（末地城宝藏 / 要塞走廊祭坛）",
        "$(l)Obtain$(): $(c)Chests only$() (End City Treasure, Stronghold)",
    ),
    # Tier 7 (Chests ONLY)
    "primordial_creation_lotus": (
        "$(l)获取$()：$(c)仅终局宝箱$()（末地城宝藏 / 不祥宝库）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (End City Treasure, Ominous Vault)",
    ),
    "taiyi_immortal_flower": (
        "$(l)获取$()：$(c)仅终局宝箱$()（末地城 / 要塞走廊 / 不祥宝库）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (End City, Stronghold, Ominous Vault)",
    ),
    "undying_phoenix_plume": (
        "$(l)获取$()：$(c)仅终局宝箱$()（猪灵堡垒宝藏 / 堡垒普通箱）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (Bastion Treasure & Bastion chests)",
    ),
    "xuanming_primordial_ice_soul": (
        "$(l)获取$()：$(c)仅终局宝箱$()（远古城市 / 远古冰窖箱）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (Ancient City & Ice Box)",
    ),
    "ziwei_heaven_fruit": (
        "$(l)获取$()：$(c)仅终局宝箱$()（末地城宝藏 / 远古城市 / 试炼宝库）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (End City, Ancient City, Trial Vault)",
    ),
    "chaos_vajra_marrow": (
        "$(l)获取$()：$(c)仅终局宝箱$()（远古城市 / 不祥宝库）",
        "$(l)Obtain$(): $(c)Endgame chests only$() (Ancient City, Ominous Vault)",
    ),
}

GROW_SPECIAL: dict[str, tuple[str, str]] = {
    "clearheart_bamboo_shoot": ("（废丹→幽冥苔）", " (Charred->Nether Moss)"),
    "frostjade_orchid": ("（废丹→幽冥苔）", " (Charred -> Nether Moss)"),
    "purple_sun_ginseng": ("（天劫→雷纹藤）", " (Tribulation -> Thundervein)"),
    "starfall_flower": ("（主世界白日合拢）", " (Closes by day in Overworld)"),
    "dragonblood_ageless_ginseng": ("（土下生根）", " (Root crop)"),
}

# Verified 1-to-1 against SpiritHerbBlock.computeCenturySpeedMultiplier (7 shared 3x3 gardens)
CENTURY_TEXT_BY_COND: dict[str, tuple[str, str]] = {
    "COLD_JADE_ARRAY": (
        "$(l)共阵·玄冰寒玉$()：3×3 冰/浮冰/蓝冰（$(2)×1.4~2.8$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：暗室≤7/冷域/玄冰鼎 → $(6)×5.0$()",
        "$(l)3x3 Cold Jade$(): Ice/Blue Ice ($(2)x1.4-2.8$())$(li)Bare x0.5 · Wonder (Dark/Cold) -> $(6)x5.0$()",
    ),
    "SPRING_MIST_ARRAY": (
        "$(l)共阵·灵泉青泽$()：3×3 水源 + 苔藓/海晶（$(2)×2.5$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：潮涌核心/海晶灯/暗处 → $(6)×5.0$()",
        "$(l)3x3 Spring Mist$(): Water+Moss/Prismarine ($(2)x2.5$())$(li)Bare x0.5 · Wonder (Conduit/Shade) -> $(6)x5.0$()",
    ),
    "FLAME_SUN_ARRAY": (
        "$(l)共阵·阳炎离火$()：3×3 营火/岩浆块+沙/下界砖（$(2)×2.5$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：白昼繁花/熔岩/残骸 → $(6)×5.0$()",
        "$(l)3x3 Flame Sun$(): Campfire/Magma+Sand/Brick ($(2)x2.5$())$(li)Bare x0.5 · Wonder (Day/Lava) -> $(6)x5.0$()",
    ),
    "EARTH_MYCELIUM_ARRAY": (
        "$(l)共阵·地脉菌石$()：3×3 菌丝/苔藓/灰化+矿石（$(2)×2.5$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：低光≤4/菌丝+矿石 → $(6)×5.0$()",
        "$(l)3x3 Earth Vein$(): Mycelium/Moss+Ore ($(2)x2.5$())$(li)Bare x0.5 · Wonder (Light<=4) -> $(6)x5.0$()",
    ),
    "NETHER_SCULK_ARRAY": (
        "$(l)共阵·幽冥玄坛$()：3×3 灵魂土/幽匿/哭曜+魂灯（$(2)×2.6$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：幽匿催发体/龙卵·首 → $(6)×5.0$()",
        "$(l)3x3 Nether Sculk$(): Soul/Sculk+Lantern ($(2)x2.6$())$(li)Bare x0.5 · Wonder (Catalyst/Egg) -> $(6)x5.0$()",
    ),
    "AMETHYST_THUNDER_ARRAY": (
        "$(l)共阵·紫晶风雷$()：3×3 紫晶块/铜块+避雷针（$(2)×2.6~2.9$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：Y≥120/雷暴/母岩 → $(6)×5.0$()",
        "$(l)3x3 Amethyst Storm$(): Amethyst/Copper+Rod ($(2)x2.6-2.9$())$(li)Bare x0.5 · Wonder (Storm/Sky) -> $(6)x5.0$()",
    ),
    "STAR_BODHI_ARRAY": (
        "$(l)共阵·星辰问道$()：3×3 书架/紫珀+附魔台/末地烛（$(2)×2.5$()）$(li)保底 ×0.5 · 燃炉 +0.5~1.0×$(li)奇观：末地/夜高空/信标 → $(6)×5.0$()",
        "$(l)3x3 Star Bodhi$(): Bookshelf/Purpur+Rod ($(2)x2.5$())$(li)Bare x0.5 · Wonder (End/Night/Beacon) -> $(6)x5.0$()",
    ),
}


def parse_herb_specs() -> dict[str, dict[str, Any]]:
    src = (JAVA_ROOT / "block" / "SpiritHerbSpec.java").read_text(encoding="utf-8")
    pattern = re.compile(
        r"public static final SpiritHerbSpec\s+([A-Z0-9_]+)\s*=\s*new SpiritHerbSpec\(\s*"
        r"(\d+)\s*,\s*(-?\d+)\s*,\s*(true|false)\s*,\s*(true|false)\s*,\s*(true|false)\s*,\s*"
        r"CenturyCondition\.([A-Z0-9_]+)\s*,\s*ParticleStyle\.([A-Z0-9_]+)\s*,\s*\"([^\"]+)\"\s*\);",
        re.MULTILINE,
    )
    out: dict[str, dict[str, Any]] = {}
    for m in pattern.finditer(src):
        out[m.group(1).lower()] = {
            "tier": int(m.group(2)),
            "thermal": int(m.group(3)),
            "aquatic": m.group(4) == "true",
            "allowSoulSoil": m.group(5) == "true",
            "nightBloom": m.group(6) == "true",
            "cond": m.group(7),
            "condKey": m.group(9),
        }
    return out


def build_multiblock_spec(herb_id: str, spec: dict[str, Any]) -> tuple[str, str, str, str, dict[str, Any]]:
    """
    Returns (zh_title, zh_caption, en_title, en_caption, multiblock_dict).
    Unified into 7 compact 3x3 shared garden layouts (top-down layers, center (1,1) = '0').
    """
    cond = spec["cond"]
    herb_state = f"{MOD_ID}:{herb_id}[age=4,blooming=true]" if herb_id == "starfall_flower" else f"{MOD_ID}:{herb_id}[age=4]"
    aquatic = spec["aquatic"]

    def mb(mapping: dict[str, str], pattern: list[list[str]], symmetrical: bool = True) -> dict[str, Any]:
        full_map = dict(mapping)
        full_map["0"] = herb_state
        return {"symmetrical": symmetrical, "mapping": full_map, "pattern": pattern}

    if cond == "COLD_JADE_ARRAY":
        if aquatic:
            return (
                "玄冰寒玉阵（水生）· ×2.8+",
                "3×3 静水围浮冰/蓝冰（7 株寒草共用）",
                "Cold-Jade Pond (x2.8+)",
                "3x3 Water + Packed/Blue Ice (7 cold herbs)",
                mb(
                    {"W": "minecraft:water[level=0]", "B": "minecraft:blue_ice", "P": "minecraft:packed_ice"},
                    [
                        ["   ", " 0 ", "   "],
                        ["PBP", "BWB", "PBP"],
                    ],
                ),
            )
        center_soil = "minecraft:soul_soil" if spec["allowSoulSoil"] else "minecraft:farmland[moisture=7]"
        return (
            "玄冰寒玉阵 · ×2.8+",
            "3×3 蓝冰/浮冰框（玄冰鼎 · 7 株寒草共用）",
            "Cold-Jade Array (x2.8+)",
            "3x3 Blue & Packed Ice (shared by 7 cold herbs)",
            mb(
                {"S": center_soil, "B": "minecraft:blue_ice", "P": "minecraft:packed_ice"},
                [
                    ["   ", " 0 ", "   "],
                    ["PBP", "BSB", "PBP"],
                ],
            ),
        )
    if cond == "SPRING_MIST_ARRAY":
        return (
            "灵泉青泽阵 · ×2.5+",
            "3×3 静水 + 苔藓/海晶石（5 株共用）",
            "Spring-Mist Oasis (x2.5+)",
            "3x3 Water + Moss & Prismarine (5 herbs)",
            mb(
                {"F": "minecraft:farmland[moisture=7]", "W": "minecraft:water[level=0]", "M": "minecraft:moss_block", "P": "minecraft:prismarine"},
                [
                    ["   ", " 0 ", "   "],
                    ["MWM", "PFP", "MWM"],
                ],
            ),
        )
    if cond == "FLAME_SUN_ARRAY":
        return (
            "阳炎离火阵 · ×2.5+",
            "3×3 沙/下界砖 + 营火/岩浆块/荧石（8 株共用）",
            "Flame-Sun Hearth (x2.5+)",
            "3x3 Sand/Nether Brick + Campfire/Magma (8 herbs)",
            mb(
                {"F": "minecraft:farmland[moisture=7]", "S": "minecraft:sand", "N": "minecraft:nether_bricks", "C": "minecraft:campfire[lit=true]", "M": "minecraft:magma_block", "G": "minecraft:glowstone"},
                [
                    ["C G", " 0 ", "M C"],
                    ["NSN", "SFS", "NSN"],
                ],
                False,
            ),
        )
    if cond == "EARTH_MYCELIUM_ARRAY":
        return (
            "地脉菌石阵 · ×2.5+",
            "3×3 菌丝/灰化土 + 铁/红石/滴水石（6 株共用）",
            "Earth-Mycelium Vein (x2.5+)",
            "3x3 Mycelium/Podzol + Ore/Dripstone (6 herbs)",
            mb(
                {"F": "minecraft:farmland[moisture=7]", "M": "minecraft:mycelium", "P": "minecraft:podzol", "I": "minecraft:iron_block", "R": "minecraft:redstone_ore", "D": "minecraft:dripstone_block"},
                [
                    ["   ", "R0D", "   "],
                    ["MPM", "IFI", "MPM"],
                ],
                False,
            ),
        )
    if cond == "NETHER_SCULK_ARRAY":
        center_soil = "minecraft:soul_soil" if spec["allowSoulSoil"] else "minecraft:farmland[moisture=7]"
        return (
            "幽冥玄坛阵 · ×2.6+",
            "3×3 灵魂土/幽匿/哭曜 + 魂灯（4 株共用）",
            "Nether-Sculk Sanctum (x2.6+)",
            "3x3 Soul Soil/Sculk/Crying Obs + Lantern (4 herbs)",
            mb(
                {"S": center_soil, "K": "minecraft:sculk", "O": "minecraft:crying_obsidian", "L": "minecraft:soul_lantern"},
                [
                    ["L  ", " 0 ", "  L"],
                    ["OKO", "KSK", "OKO"],
                ],
                True,
            ),
        )
    if cond == "AMETHYST_THUNDER_ARRAY":
        center_base = "minecraft:water[level=0]" if aquatic else "minecraft:farmland[moisture=7]"
        return (
            "紫晶风雷阵 · ×2.9+",
            "3×3 四角紫晶引雷柱（九霄鼎 · 6 株共用）",
            "Amethyst-Thunder Spires (x2.9+)",
            "3x3 4x Amethyst-Rod Spires (6 herbs + Jiuxiao)",
            mb(
                {"B": center_base, "D": "minecraft:polished_deepslate", "A": "minecraft:amethyst_block", "R": "minecraft:lightning_rod"},
                [
                    ["R R", "   ", "R R"],
                    ["A A", " 0 ", "A A"],
                    ["DDD", "DBD", "DDD"],
                ],
            ),
        )
    if cond == "STAR_BODHI_ARRAY":
        return (
            "星辰问道坛 · ×2.5+",
            "3×3 书架/紫珀 + 附魔台/末地烛（6 株共用）",
            "Star-Bodhi Altar (x2.5+)",
            "3x3 Bookshelf/Purpur + Enchanting/End Rod (6 herbs)",
            mb(
                {"F": "minecraft:farmland[moisture=7]", "B": "minecraft:bookshelf", "P": "minecraft:purpur_block", "E": "minecraft:enchanting_table", "R": "minecraft:end_rod"},
                [
                    ["B E", " 0 ", "R B"],
                    ["BPB", "PFP", "BPB"],
                ],
                False,
            ),
        )
    raise ValueError(f"Unhandled CenturyCondition: {cond}")


def normalize_spotlight_zh(text: str) -> str:
    replacements = [
        ("极寒深冻", "极寒"),
        ("强寒", "寒"),
        ("微寒", "冷"),
        ("微热", "热"),
        ("强热", "炎"),
        ("中和", "温"),
        ("$(l)品阶：$()", "$(l)品阶$()："),
        ("$(l)药性：$()", "$(l)药性$()："),
        ("$(l)寒热：$()", "$(l)寒热$()："),
        ("$(l)药力：$()", "$(l)药力$()："),
        ("$(l)辅料倾向：$()", "$(l)辅料倾向$()："),
    ]
    for old, new in replacements:
        text = text.replace(old, new)
    return text


def normalize_spotlight_en(text: str) -> str:
    replacements = [
        ("Strong Cold", "Frigid"),
        ("Mild Cold", "Cool"),
        ("Mild Warm", "Hot"),
        ("Strong Warm", "Blazing"),
        ("$(a)Neutral$()", "$(a)Warm$()"),
        ("$(2)Neutral$()", "$(2)Warm$()"),
        ("(Neutral)", "(Warm)"),
        ("$(l)Tier:$()", "$(l)Tier$():"),
        ("$(l)Traits:$()", "$(l)Traits$():"),
        ("$(l)Thermal:$()", "$(l)Thermal$():"),
        ("$(l)Potency:$()", "$(l)Potency$():"),
        ("$(l)Aux Tendency:$()", "$(l)Aux Role$():"),
        ("Secondary ", "Aux "),
    ]
    for old, new in replacements:
        text = text.replace(old, new)
    return text


def tier_duration_label(tier: int, lang: str) -> str:
    if tier <= 2:
        return "50分" if lang == "zh_cn" else "50m"
    if tier <= 4:
        return "1.5h"
    if tier == 5:
        return "2.2h"
    return "3.2h"


def build_grow_line(herb_id: str, spec: dict[str, Any], lang: str) -> str:
    extra_zh, extra_en = GROW_SPECIAL.get(herb_id, ("", ""))
    dur = tier_duration_label(spec["tier"], lang)
    if lang == "zh_cn":
        medium = "静水面" if spec["aquatic"] else ("耕地 / 灵魂土" if spec["allowSoulSoil"] else "耕地")
        harvest = "徒手（铲留根）" if spec["tier"] <= 2 else "玉药铲"
        return f"$(l)栽采$()：{medium}｜{harvest}｜百年基准 $(6){dur}$(){extra_zh}"
    medium = "Water" if spec["aquatic"] else ("Farmland/Soul Soil" if spec["allowSoulSoil"] else "Farmland")
    harvest = "Hand/Spade" if spec["tier"] <= 2 else "Jade Spade"
    return f"$(l)Grow$(): {medium} | {harvest} | Base $(6){dur}$(){extra_en}"


def load_existing_entry(herb_id: str, lang: str) -> dict[str, Any]:
    for root in (COMPENDIUM_ROOT, LEGACY_MANUAL_ROOT):
        p = root / lang / "entries" / "herbs" / f"{herb_id}.json"
        if p.exists():
            return json.loads(p.read_text(encoding="utf-8"))
    raise FileNotFoundError(f"Missing Patchouli herb source for {herb_id} ({lang})")


def extract_traits_text(pages: list[dict[str, Any]], lang: str) -> str:
    if len(pages) >= 2 and pages[1].get("type") == "patchouli:text":
        candidate = pages[1].get("text", "")
        if ("药性" in candidate) or ("Traits" in candidate):
            return normalize_spotlight_zh(candidate) if lang == "zh_cn" else normalize_spotlight_en(candidate)
    raw = pages[0].get("text", "") if pages else ""
    return normalize_spotlight_zh(raw) if lang == "zh_cn" else normalize_spotlight_en(raw)


def sync_obtain_advancements() -> int:
    adv_dir = RES_ROOT / "data" / MOD_ID / "advancement" / "herbs"
    adv_dir.mkdir(parents=True, exist_ok=True)
    for herb_id in HERB_ORDER:
        payload = {
            "criteria": {
                "obtained": {
                    "trigger": "minecraft:inventory_changed",
                    "conditions": {
                        "items": [
                            {
                                "items": f"{MOD_ID}:{herb_id}"
                            }
                        ]
                    },
                }
            }
        }
        (adv_dir / f"{herb_id}.json").write_text(
            json.dumps(payload, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
    return len(HERB_ORDER)


def rewrite_herb_entry(herb_id: str, sortnum: int, spec: dict[str, Any], lang: str) -> dict[str, Any]:
    src = load_existing_entry(herb_id, lang)
    pages = src.get("pages", [])
    traits_text = extract_traits_text(pages, lang)
    tier_line = traits_text.split("$(br)", 1)[0] if traits_text else ""
    adv_gate = f"{MOD_ID}:herbs/{herb_id}"

    dist_zh, dist_en = DIST_NOTES[herb_id]
    century_zh, century_en = CENTURY_TEXT_BY_COND[spec["cond"]]
    zh_mb_title, zh_mb_cap, en_mb_title, en_mb_cap, mb_obj = build_multiblock_spec(herb_id, spec)

    if lang == "zh_cn":
        spotlight_origin = {
            "type": "patchouli:spotlight",
            "item": f"{MOD_ID}:{herb_id}",
            "text": f"{tier_line}$(br2){dist_zh}$(br2)$(o)获得此灵草后，解锁药性详情与百年共阵。$()",
        }
        traits_page = {
            "type": "patchouli:text",
            "advancement": adv_gate,
            "title": "药性详情",
            "text": traits_text,
        }
        cult_page = {
            "type": "patchouli:text",
            "advancement": adv_gate,
            "title": "百年培育",
            "text": f"{build_grow_line(herb_id, spec, 'zh_cn')}$(br2){century_zh}",
        }
        mb_page = {
            "type": "patchouli:multiblock",
            "advancement": adv_gate,
            "name": zh_mb_title,
            "show_visualize_button": True,
            "multiblock": mb_obj,
            "text": zh_mb_cap,
        }
    else:
        spotlight_origin = {
            "type": "patchouli:spotlight",
            "item": f"{MOD_ID}:{herb_id}",
            "text": f"{tier_line}$(br2){dist_en}$(br2)$(o)Obtain this herb to unlock medicinal traits & 3x3 array.$()",
        }
        traits_page = {
            "type": "patchouli:text",
            "advancement": adv_gate,
            "title": "Medicinal Traits",
            "text": traits_text,
        }
        cult_page = {
            "type": "patchouli:text",
            "advancement": adv_gate,
            "title": "Cultivation",
            "text": f"{build_grow_line(herb_id, spec, 'en_us')}$(br2){century_en}",
        }
        mb_page = {
            "type": "patchouli:multiblock",
            "advancement": adv_gate,
            "name": en_mb_title,
            "show_visualize_button": True,
            "multiblock": mb_obj,
            "text": en_mb_cap,
        }

    return {
        "name": LANG_ZH.get(f"item.{MOD_ID}.{herb_id}", src.get("name")) if lang == "zh_cn" else LANG_EN.get(f"item.{MOD_ID}.{herb_id}", src.get("name")),
        "icon": f"{MOD_ID}:{herb_id}",
        "category": f"{MOD_ID}:herbs",
        "sortnum": sortnum,
        "pages": [spotlight_origin, traits_page, cult_page, mb_page],
    }


def main() -> None:
    specs = parse_herb_specs()
    assert len(HERB_ORDER) == 42, f"Expected 42 herbs, got {len(HERB_ORDER)}"
    assert set(HERB_ORDER) == set(specs.keys()), f"Mismatch between HERB_ORDER and SpiritHerbSpec: {set(HERB_ORDER) ^ set(specs.keys())}"

    adv_count = sync_obtain_advancements()
    for lang in ("zh_cn", "en_us"):
        out_dir = COMPENDIUM_ROOT / lang / "entries" / "herbs"
        out_dir.mkdir(parents=True, exist_ok=True)
        for idx, herb_id in enumerate(HERB_ORDER, start=1):
            entry = rewrite_herb_entry(herb_id, idx, specs[herb_id], lang)
            (out_dir / f"{herb_id}.json").write_text(
                json.dumps(entry, indent=2, ensure_ascii=False) + "\n",
                encoding="utf-8",
            )

    if LEGACY_MANUAL_ROOT.exists():
        shutil.rmtree(LEGACY_MANUAL_ROOT)
        print(f"Removed orphaned book folder: {LEGACY_MANUAL_ROOT}")

    print(f"Synced {adv_count} obtain advancements and 42 herbs (4 pages each: open biome + gated details, zh_cn + en_us, idempotent).")


if __name__ == "__main__":
    main()
