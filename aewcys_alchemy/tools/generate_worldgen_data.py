#!/usr/bin/env python3
"""
Generates NeoForge 1.21.1 worldgen JSONs for Tier 1-5 wild spirit herbs:
  - data/aewcys_alchemy/tags/worldgen/biome/herb_habitat/*.json
  - data/aewcys_alchemy/worldgen/configured_feature/*.json
  - data/aewcys_alchemy/worldgen/placed_feature/*.json
  - data/aewcys_alchemy/neoforge/biome_modifier/*.json

Tier 6-7 herbs are deliberately excluded (chest loot only).
Run from repo root:
    python tools/generate_worldgen_data.py
"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

MOD_ID = "aewcys_alchemy"
DATA_ROOT = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "data" / MOD_ID


# Tuple fields:
# feature_name, herb_id, cluster_chance, min_count, max_count, min_y, max_y,
# placement_mode, companion_filter, tall_clearance, allow_wild_century,
# section_filter_before_roll, biome_values, step
HERB_FEATURES: list[dict[str, Any]] = [
    # ==================== Tier 1 (max <= 10) ====================
    {
        "name": "dewdrop_herb",
        "herb": "dewdrop_herb",
        "chance": 0.045,
        "min_count": 3,
        "max_count": 10,
        "min_y": 56,
        "max_y": 140,
        "mode": "surface",
        "filter": "near_water",
        "biomes": ["#c:is_river", "#c:is_beach", "#c:is_swamp"],
    },
    {
        "name": "qingling_sprout",
        "herb": "qingling_sprout",
        "chance": 0.040,
        "min_count": 3,
        "max_count": 10,
        "min_y": 60,
        "max_y": 160,
        "mode": "surface",
        "filter": "none",
        "biomes": ["#c:is_forest", "#c:is_birch_forest", "#c:is_flower_forest"],
    },
    {
        "name": "nectar_moss",
        "herb": "nectar_moss",
        "chance": 0.040,
        "min_count": 3,
        "max_count": 10,
        "min_y": 56,
        "max_y": 120,
        "mode": "surface",
        "filter": "near_water_shade",
        "biomes": ["#c:is_swamp", "minecraft:dark_forest"],
    },
    {
        "name": "crimson_beard_herb",
        "herb": "crimson_beard_herb",
        "chance": 0.038,
        "min_count": 3,
        "max_count": 10,
        "min_y": 58,
        "max_y": 180,
        "mode": "surface",
        "filter": "near_sand",
        "biomes": ["#c:is_desert", "#c:is_badlands", "#c:is_savanna"],
    },
    {
        "name": "ironbone_vine",
        "herb": "ironbone_vine",
        "chance": 0.035,
        "min_count": 2,
        "max_count": 8,
        "min_y": 24,
        "max_y": 220,
        "mode": "surface_or_shallow_cave",
        "filter": "near_iron_or_stone",
        "biomes": ["#c:is_mountain", "#c:is_hill", "#c:is_stony_shores"],
    },
    {
        "name": "gale_grass",
        "herb": "gale_grass",
        "chance": 0.038,
        "min_count": 3,
        "max_count": 10,
        "min_y": 90,
        "max_y": 320,
        "mode": "surface",
        "filter": "high_light_open_sky",
        "biomes": ["#c:is_hill", "#c:is_windswept", "#c:is_mountain", "minecraft:meadow"],
    },
    # ==================== Tier 2 (max <= 10, 2..7) ====================
    {
        "name": "yellowbud_ginseng",
        "herb": "yellowbud_ginseng",
        "chance": 0.025,
        "min_count": 2,
        "max_count": 7,
        "min_y": 60,
        "max_y": 160,
        "mode": "surface",
        "filter": "none",
        "biomes": ["#c:is_old_growth", "minecraft:dark_forest", "#c:is_taiga"],
    },
    {
        "name": "sunburst_flower",
        "herb": "sunburst_flower",
        "chance": 0.025,
        "min_count": 2,
        "max_count": 7,
        "min_y": 62,
        "max_y": 200,
        "mode": "surface",
        "filter": "high_light_open_sky",
        "biomes": ["minecraft:sunflower_plains", "#c:is_flower_forest", "#c:is_savanna", "minecraft:meadow"],
    },
    {
        "name": "clearheart_bamboo_shoot",
        "herb": "clearheart_bamboo_shoot",
        "chance": 0.022,
        "min_count": 2,
        "max_count": 7,
        "min_y": 56,
        "max_y": 150,
        "mode": "surface",
        "filter": "low_light_shade",
        "biomes": ["minecraft:bamboo_jungle", "#c:is_jungle", "minecraft:dark_forest"],
    },
    {
        "name": "stonemarrow_mushroom",
        "herb": "stonemarrow_mushroom",
        "chance": 0.022,
        "min_count": 2,
        "max_count": 6,
        "min_y": -54,
        "max_y": 58,
        "mode": "cave_floor",
        "filter": "near_dripstone_or_redstone",
        "biomes": ["#c:is_overworld"],
        "step": "underground_decoration",
    },
    {
        "name": "frostjade_orchid",
        "herb": "frostjade_orchid",
        "chance": 0.020,
        "min_count": 2,
        "max_count": 7,
        "min_y": 60,
        "max_y": 220,
        "mode": "surface",
        "filter": "none",
        "biomes": ["#c:is_snowy", "#c:is_icy", "#c:is_snowy_plains"],
    },
    {
        "name": "tinder_blossom",
        "herb": "tinder_blossom",
        "chance": 0.045,
        "min_count": 2,
        "max_count": 5,
        "min_y": -58,
        "max_y": 120,
        "mode": "surface_or_cave",
        "filter": "near_lava",
        "biomes": ["#c:is_overworld"],
        "step": "underground_decoration",
    },
    # ==================== Tier 3 (max <= 10, 2..5) ====================
    {
        "name": "purple_sun_ginseng",
        "herb": "purple_sun_ginseng",
        "chance": 0.014,
        "min_count": 2,
        "max_count": 5,
        "min_y": 85,
        "max_y": 320,
        "mode": "surface",
        "filter": "high_light_open_sky",
        "biomes": ["#c:is_plateau", "#c:is_savanna", "minecraft:windswept_savanna"],
    },
    {
        "name": "azure_plume_grass",
        "herb": "azure_plume_grass",
        "chance": 0.012,
        "min_count": 2,
        "max_count": 5,
        "min_y": 135,
        "max_y": 320,
        "mode": "surface",
        "filter": "high_light_open_sky",
        "biomes": ["#c:is_mountain/peak", "#c:is_mountain/slope", "#c:is_windswept"],
    },
    {
        "name": "iceheart_snow_lotus",
        "herb": "iceheart_snow_lotus",
        "chance": 0.012,
        "min_count": 2,
        "max_count": 5,
        "min_y": 75,
        "max_y": 320,
        "mode": "surface",
        "filter": "near_ice",
        "biomes": ["#c:is_icy", "#c:is_mountain/peak", "minecraft:snowy_slopes", "minecraft:frozen_peaks"],
    },
    {
        "name": "xuan_tide_lotus",
        "herb": "xuan_tide_lotus",
        "chance": 0.012,
        "min_count": 2,
        "max_count": 5,
        "min_y": 60,
        "max_y": 80,
        "mode": "aquatic_surface",
        "filter": "near_ice",
        "biomes": ["#c:is_aquatic_icy", "minecraft:snowy_plains"],
    },
    {
        "name": "darkscale_fern",
        "herb": "darkscale_fern",
        "chance": 0.045,
        "min_count": 2,
        "max_count": 4,
        "min_y": -58,
        "max_y": 16,
        "mode": "cave_floor",
        "filter": "near_lapis_or_obsidian",
        "tall_clearance": True,
        "section_filter_before_roll": True,
        "biomes": ["#c:is_overworld"],
        "step": "underground_decoration",
    },
    {
        "name": "dragonbeard_bloodvine",
        "herb": "dragonbeard_bloodvine",
        "chance": 0.014,
        "min_count": 2,
        "max_count": 5,
        "min_y": 30,
        "max_y": 115,
        "mode": "nether_floor",
        "filter": "none",
        "biomes": ["minecraft:crimson_forest"],
    },
    # ==================== Tier 4 (strictly 1..5 max <= 5) ====================
    {
        "name": "azure_lotus_fruit",
        "herb": "azure_lotus_fruit",
        "chance": 0.012,
        "min_count": 2,
        "max_count": 5,
        "min_y": -56,
        "max_y": 96,
        "mode": "cave_floor",
        "filter": "near_moss_or_glow",
        "biomes": ["minecraft:lush_caves"],
        "step": "underground_decoration",
    },
    {
        "name": "bloodjade_coral_zhi",
        "herb": "bloodjade_coral_zhi",
        "chance": 0.008,
        "min_count": 2,
        "max_count": 5,
        "min_y": 62,
        "max_y": 76,
        "mode": "surface",
        "filter": "near_water",
        "biomes": ["minecraft:warm_ocean", "minecraft:lukewarm_ocean", "#c:is_beach"],
    },
    {
        "name": "xuanyin_icemarrow_grass",
        "herb": "xuanyin_icemarrow_grass",
        "chance": 0.010,
        "min_count": 2,
        "max_count": 4,
        "min_y": -56,
        "max_y": 68,
        "mode": "cave_floor",
        "filter": "deep_ice_cave",
        "biomes": ["#c:is_snowy", "#c:is_icy", "#c:is_aquatic_icy"],
        "step": "underground_decoration",
    },
    {
        "name": "vajra_bodhi_leaf",
        "herb": "vajra_bodhi_leaf",
        "chance": 0.002,
        "min_count": 1,
        "max_count": 2,
        "min_y": 60,
        "max_y": 160,
        "mode": "surface",
        "filter": "none",
        "biomes": ["#c:is_old_growth", "#c:is_jungle"],
    },
    {
        "name": "nether_moss",
        "herb": "nether_moss",
        "chance": 0.004,
        "min_count": 1,
        "max_count": 2,
        "min_y": 30,
        "max_y": 115,
        "mode": "nether_floor",
        "filter": "on_soul",
        "biomes": ["minecraft:soul_sand_valley"],
    },
    {
        "name": "thundervein_vine",
        "herb": "thundervein_vine",
        "chance": 0.003,
        "min_count": 1,
        "max_count": 2,
        "min_y": -32,
        "max_y": 240,
        "mode": "surface_or_cave",
        "filter": "near_copper_or_stone",
        "tall_clearance": True,
        "biomes": ["minecraft:jagged_peaks", "minecraft:stony_peaks", "minecraft:dripstone_caves"],
    },
    # ==================== Tier 5 (strictly 1..3 max <= 3) ====================
    {
        "name": "zixiao_orchid",
        "herb": "zixiao_orchid",
        "chance": 0.060,
        "min_count": 1,
        "max_count": 3,
        "min_y": -58,
        "max_y": 48,
        "mode": "cave_floor",
        "filter": "near_amethyst",
        "section_filter_before_roll": True,
        "biomes": ["#c:is_overworld"],
        "step": "underground_decoration",
    },
    {
        "name": "zhenyue_darkroot",
        "herb": "zhenyue_darkroot",
        "chance": 0.008,
        "min_count": 1,
        "max_count": 3,
        "min_y": -58,
        "max_y": 16,
        "mode": "cave_floor",
        "filter": "near_sculk",
        "biomes": ["minecraft:deep_dark"],
        "step": "underground_decoration",
    },
    {
        "name": "taiyin_purifying_lotus",
        "herb": "taiyin_purifying_lotus",
        "chance": 0.005,
        "min_count": 1,
        "max_count": 3,
        "min_y": 60,
        "max_y": 76,
        "mode": "aquatic_surface",
        "filter": "near_ice",
        "biomes": ["minecraft:frozen_ocean", "minecraft:deep_frozen_ocean"],
    },
    {
        "name": "chixiao_phoenix_grass",
        "herb": "chixiao_phoenix_grass",
        "chance": 0.006,
        "min_count": 1,
        "max_count": 3,
        "min_y": 30,
        "max_y": 110,
        "mode": "nether_floor",
        "filter": "near_lava",
        "biomes": ["minecraft:basalt_deltas"],
    },
    {
        "name": "starfall_flower_end",
        "herb": "starfall_flower",
        "chance": 0.006,
        "min_count": 1,
        "max_count": 3,
        "min_y": 40,
        "max_y": 135,
        "mode": "end_surface",
        "filter": "none",
        "biomes": ["#c:is_outer_end_island"],
    },
    {
        "name": "starfall_flower_overworld_peak",
        "herb": "starfall_flower",
        "chance": 0.002,
        "min_count": 1,
        "max_count": 2,
        "min_y": 150,
        "max_y": 320,
        "mode": "surface",
        "filter": "high_light_open_sky",
        "biomes": ["#c:is_mountain/peak"],
    },
    {
        "name": "nine_leaf_lingzhi",
        "herb": "nine_leaf_lingzhi",
        "chance": 0.022,
        "min_count": 1,
        "max_count": 2,
        "min_y": 60,
        "max_y": 120,
        "mode": "surface",
        "filter": "near_mycelium",
        "biomes": ["#c:is_mushroom"],
    },
]


def _write_json(path: Path, payload: dict[str, Any]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def _placement_modifiers(spec: dict[str, Any]) -> list[dict[str, Any]]:
    mode = spec["mode"]
    if mode in ("surface", "end_surface"):
        return [
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
            {"type": "minecraft:biome"},
        ]
    if mode == "aquatic_surface":
        return [
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
            {"type": "minecraft:biome"},
        ]
    if mode == "surface_or_shallow_cave":
        return [
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
            {"type": "minecraft:biome"},
        ]
    # cave_floor, nether_floor, surface_or_cave
    return [
        {"type": "minecraft:in_square"},
        {
            "type": "minecraft:height_range",
            "height": {
                "type": "minecraft:uniform",
                "min_inclusive": {"absolute": spec["min_y"]},
                "max_inclusive": {"absolute": spec["max_y"]},
            },
        },
        {"type": "minecraft:biome"},
    ]


def main() -> None:
    # Clear previously generated directories to avoid stale leftovers
    for sub in (
        DATA_ROOT / "tags" / "worldgen" / "biome" / "herb_habitat",
        DATA_ROOT / "worldgen" / "configured_feature",
        DATA_ROOT / "worldgen" / "placed_feature",
        DATA_ROOT / "neoforge" / "biome_modifier",
    ):
        if sub.exists():
            for f in sub.glob("*.json"):
                f.unlink()

    allow_century_herbs = {
        spec["herb"]
        for spec in HERB_FEATURES[:18]  # Tiers 1-3 = first 18 entries
    }

    for spec in HERB_FEATURES:
        name = spec["name"]
        herb_id = spec["herb"]
        tag_id = f"#{MOD_ID}:herb_habitat/{name}"
        feature_id = f"{MOD_ID}:herb_{name}"

        # 1) Biome tag
        _write_json(
            DATA_ROOT / "tags" / "worldgen" / "biome" / "herb_habitat" / f"{name}.json",
            {"replace": False, "values": spec["biomes"]},
        )

        # 2) Configured feature
        config: dict[str, Any] = {
            "herb": f"{MOD_ID}:{herb_id}",
            "cluster_chance": spec["chance"],
            "min_count": spec["min_count"],
            "max_count": spec["max_count"],
            "min_y": spec["min_y"],
            "max_y": spec["max_y"],
            "placement_mode": spec["mode"],
            "companion_filter": spec["filter"],
            "tall_clearance": bool(spec.get("tall_clearance", False)),
            "allow_wild_century": herb_id in allow_century_herbs,
            "section_filter_before_roll": bool(spec.get("section_filter_before_roll", False)),
        }
        _write_json(
            DATA_ROOT / "worldgen" / "configured_feature" / f"herb_{name}.json",
            {"type": f"{MOD_ID}:spirit_herb_cluster", "config": config},
        )

        # 3) Placed feature
        _write_json(
            DATA_ROOT / "worldgen" / "placed_feature" / f"herb_{name}.json",
            {"feature": feature_id, "placement": _placement_modifiers(spec)},
        )

        # 4) Biome modifier
        _write_json(
            DATA_ROOT / "neoforge" / "biome_modifier" / f"add_herb_{name}.json",
            {
                "type": "neoforge:add_features",
                "biomes": tag_id,
                "features": feature_id,
                "step": spec.get("step", "vegetal_decoration"),
            },
        )

    print(f"Generated {len(HERB_FEATURES)} herb worldgen feature sets cleanly.")


if __name__ == "__main__":
    main()
