#!/usr/bin/env python3
"""Generate crafting recipes + recipe-unlock advancements for every vault variant.

Recipe scheme (user 2026-12-04, corrected: the five functions are **independent branches**):

* **Function conversion** -- 2 sheets above/below an **ordinary** vault (`create:item_vault`):

      M          M = andesite alloy / copper sheet / brass sheet / sturdy sheet
      V          V = create:item_vault
      M          result = iron_<target function>_vault

  Functions never convert into each other; every branch starts from the ordinary vault and then only
  grows by capacity upgrades.

* **Capacity upgrade** -- ring of 8 around the vault (function preserved):

      M M M      M = gold ingot (iron -> gold)  / diamond (gold -> diamond)
      M V M      V = any vault of the previous tier
      M M M      result = <next tier>_<same function>_vault

* **Netherite** -- shapeless, 1 diamond-tier vault + 1 netherite ingot.

19 recipes in total (4 + 5 + 5 + 5), each with a recipe-unlock advancement. Everything is plain JSON
(no custom recipe code), so JEI/recipe book show exact inputs and outputs.

* **Orientation conversion** -- shapeless 1:1 between the horizontal and vertical form of every
  function/tier (including ``create:item_vault`` <-> ``iron_item_vault_vertical``), mirroring
  Create: Connected's item vault/item silo conversion. The existing function/upgrade recipes only
  target horizontal forms; convert before or after upgrading as needed.

Usage: <python> tools/gen_vault_recipes.py
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src" / "main" / "resources" / "data"
MODID = "create_vault_logistics"

TIERS = ("iron", "gold", "diamond", "netherite")
FUNCTIONS = ("item", "andesite", "copper", "brass", "sturdy", "air")

# target function -> the two sheets
FUNCTION_MATERIALS = {
    "andesite": "create:andesite_alloy",
    "copper": "create:copper_sheet",
    "brass": "create:brass_sheet",
    "sturdy": "create:sturdy_sheet",
    "air": "createcraftedbeginning:airtight_sheet",
}

# target tier -> ring material
UPGRADE_MATERIALS = {
    "gold": "minecraft:gold_ingot",
    "diamond": "minecraft:diamond",
}

NETHERITE_INGOT = "minecraft:netherite_ingot"


def vault_item(tier: str, function: str, vertical: bool = False) -> str:
    if tier == "iron" and function == "item" and not vertical:
        return "create:item_vault"
    suffix = "_vertical" if vertical else ""
    return f"{MODID}:{tier}_{function}_vault{suffix}"


def air_condition(function: str) -> dict:
    if function != "air":
        return {}
    return {"neoforge:conditions": [
        {"type": "neoforge:mod_loaded", "modid": "createcraftedbeginning"}
    ]}


def write_json(path: Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def stack(item: str, count: int = 1) -> dict:
    return {"id": item, "count": count}


def shaped(name: str, pattern: list[str], key: dict, result: str) -> dict:
    return {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": pattern,
        "key": key,
        "result": stack(result),
    }


def shapeless(ingredients: list[dict], result: str) -> dict:
    return {
        "type": "minecraft:crafting_shapeless",
        "category": "misc",
        "ingredients": ingredients,
        "result": stack(result),
    }


def advancement(recipe_id: str, input_item: str) -> dict:
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_the_recipe": {
                "conditions": {"recipe": recipe_id},
                "trigger": "minecraft:recipe_unlocked",
            },
            "has_input": {
                "conditions": {"items": [{"items": input_item}]},
                "trigger": "minecraft:inventory_changed",
            },
        },
        "requirements": [["has_the_recipe", "has_input"]],
        "rewards": {"recipes": [recipe_id]},
    }


def main() -> None:
    recipes: list[tuple[str, dict, str]] = []

    # 1) function branch: ordinary vault + 2 sheets (one above, one below)
    for target, material in FUNCTION_MATERIALS.items():
        source = vault_item("iron", "item")  # create:item_vault
        name = f"convert_iron_item_to_{target}"
        recipe = shaped(
            name,
            [" M ", " V ", " M "],
            {"M": {"item": material}, "V": {"item": source}},
            vault_item("iron", target),
        )
        recipe.update(air_condition(target))
        recipes.append((name, recipe, source))

    # 1b) orientation conversion (shapeless 1:1, like Create: Connected's vault <-> silo)
    for tier in TIERS:
        for function in FUNCTIONS:
            horizontal = vault_item(tier, function)
            vertical = vault_item(tier, function, vertical=True)
            to_vertical = f"convert_{tier}_{function}_to_vertical"
            recipe = shapeless([{"item": horizontal}], vertical)
            recipe.update(air_condition(function))
            recipes.append((to_vertical, recipe, horizontal))
            to_horizontal = f"convert_{tier}_{function}_vertical_to_horizontal"
            recipe = shapeless([{"item": vertical}], horizontal)
            recipe.update(air_condition(function))
            recipes.append((to_horizontal, recipe, vertical))

    # 2) capacity upgrades (ring of 8), function preserved
    for target_tier, previous_tier in (("gold", "iron"), ("diamond", "gold")):
        for function in FUNCTIONS:
            source = vault_item(previous_tier, function)
            name = f"upgrade_{previous_tier}_{function}_to_{target_tier}"
            recipe = shaped(
                name,
                ["MMM", "MVM", "MMM"],
                {"M": {"item": UPGRADE_MATERIALS[target_tier]}, "V": {"item": source}},
                vault_item(target_tier, function),
            )
            recipe.update(air_condition(function))
            recipes.append((name, recipe, source))

    # 3) netherite: shapeless diamond-tier vault + 1 ingot
    for function in FUNCTIONS:
        source = vault_item("diamond", function)
        name = f"upgrade_diamond_{function}_to_netherite"
        recipe = shapeless([{"item": source}, {"item": NETHERITE_INGOT}],
                           vault_item("netherite", function))
        recipe.update(air_condition(function))
        recipes.append((name, recipe, source))

    # 4) upgrade kits (PLAN §7.6 / §10.20): template-style recipes
    recipes.append((
        "upgrade_kit_gold",
        shaped(
            "upgrade_kit_gold",
            ["GGG", "GIG", "GGG"],
            {"G": {"item": "minecraft:gold_ingot"}, "I": {"item": "minecraft:iron_ingot"}},
            f"{MODID}:gold_vault_upgrade_kit",
        ),
        "minecraft:iron_ingot",
    ))
    recipes.append((
        "upgrade_kit_diamond",
        shaped(
            "upgrade_kit_diamond",
            ["DDD", "DGD", "DDD"],
            {"D": {"item": "minecraft:diamond"}, "G": {"item": "minecraft:gold_ingot"}},
            f"{MODID}:diamond_vault_upgrade_kit",
        ),
        "minecraft:gold_ingot",
    ))
    recipes.append((
        "upgrade_kit_netherite",
        shapeless(
            [{"item": "minecraft:netherite_ingot"}, {"item": "minecraft:diamond"}],
            f"{MODID}:netherite_vault_upgrade_kit",
        ),
        "minecraft:diamond",
    ))

    known_items = {vault_item(tier, function) for tier in TIERS for function in FUNCTIONS}
    known_items.update({vault_item(tier, function, vertical=True)
                        for tier in TIERS for function in FUNCTIONS})
    known_items.add("create:item_vault")
    known_items.update({"minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:diamond"})
    known_items.update({
        f"{MODID}:gold_vault_upgrade_kit",
        f"{MODID}:diamond_vault_upgrade_kit",
        f"{MODID}:netherite_vault_upgrade_kit",
    })
    for name, payload, source in recipes:
        assert source in known_items, f"{name}: unknown source {source}"
        result = payload["result"]["id"]
        assert result in known_items, f"{name}: unknown result {result}"

    # this script owns these two directories; drop stale files from older schemes
    recipe_dir = DATA / MODID / "recipe"
    advancement_dir = DATA / MODID / "advancement" / "recipes" / "misc"
    manual_recipes = {"inbound_checkpoint", "warehouse_station"}
    for directory in (recipe_dir, advancement_dir):
        if directory.is_dir():
            for stale in directory.glob("*.json"):
                if stale.stem in manual_recipes:
                    continue
                stale.unlink()

    for name, payload, source in recipes:
        recipe_id = f"{MODID}:{name}"
        write_json(recipe_dir / f"{name}.json", payload)
        write_json(advancement_dir / f"{name}.json", advancement(recipe_id, source))

    print(f"generated {len(recipes)} recipes + {len(recipes)} advancements")


if __name__ == "__main__":
    main()
