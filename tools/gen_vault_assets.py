#!/usr/bin/env python3
"""Generate every per-variant resource for Create: Varied Vaults.

Input: the 12 **vanilla** Create item-vault textures in `art/colors/vanilla/raw`
(4 faces x small/medium/large), plus two palette grids the user painted:

    art/colors/color2.png -- frame colours, columns = iron / gold / diamond / netherite
    art/colors/color1.png -- body  colours, columns = item / andesite / copper / brass / sturdy

The first column of each grid is the vanilla colour, so the mapping is row-for-row:
the darkest vanilla frame pixel maps to the darkest pixel of the target frame column,
and likewise for the body. This keeps the original shading instead of white-balancing
two masks (the old placeholder approach, which misclassified some anti-aliased pixels).

Re-running this script is idempotent. It also **merges** into the existing lang files
instead of replacing them, so kit names/messages survive.

Usage: <python> tools/gen_vault_assets.py
"""

from __future__ import annotations

import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "src" / "main" / "resources"
ASSETS = RESOURCES / "assets" / "create_vault_logistics"
DATA = RESOURCES / "data"
VANILLA_TEXTURES = ROOT / "art" / "colors" / "vanilla" / "raw"
COLOR1 = ROOT / "art" / "colors" / "color1.png"
COLOR2 = ROOT / "art" / "colors" / "color2.png"
AIR_COLOR_STRIP = ROOT / "art" / "colors" / "air vault.png"

MODID = "create_vault_logistics"

FACES = ("front", "side", "top", "bottom")
SIZES = ("small", "medium", "large")

# The exact 20 opaque colours of the vanilla item vault, in light-to-dark order.
# 8 frame colours (colour2.png column 0) + 12 body colours (colour1.png column 0).
FRAME_SRC = (
    (188, 182, 174), (159, 155, 147), (132, 130, 119), (105, 105, 98),
    (83, 87, 81), (65, 72, 68), (48, 58, 56), (37, 47, 45),
)
BODY_SRC = (
    (86, 107, 129), (75, 94, 113), (73, 86, 105), (70, 78, 97),
    (68, 72, 90), (65, 65, 80), (61, 60, 72), (57, 56, 66),
    (53, 52, 61), (49, 48, 55), (43, 43, 49), (37, 37, 43),
)

# tier id -> (english frame adjective, chinese frame prefix, frame colour)
TIERS = {
    "iron": ("Iron-Framed", "铁框", (215, 218, 222)),
    "gold": ("Gold-Framed", "金框", (255, 205, 90)),
    "diamond": ("Diamond-Framed", "钻石框", (150, 235, 235)),
    "netherite": ("Netherite-Framed", "下界合金框", (110, 92, 116)),
}

# function id -> (english body noun, chinese body noun, body colour)
FUNCTIONS = {
    "item": ("Item", "物品", (98, 112, 158)),
    "andesite": ("Andesite", "安山合金", (150, 158, 148)),
    "copper": ("Copper", "铜", (200, 120, 85)),
    "brass": ("Brass", "黄铜", (235, 195, 95)),
    "sturdy": ("Sturdy", "坚固板", (105, 82, 120)),
    "air": ("Airtight", "气密", (77, 83, 88)),
}

TIER_ORDER = ("iron", "gold", "diamond", "netherite")
FUNCTION_ORDER = ("item", "andesite", "copper", "brass", "sturdy", "air")


def base_variants() -> list[tuple[str, str, str]]:
    """All 4x6 function/tier combinations, including iron_item.

    iron_item's horizontal block is Create's ``create:item_vault`` and is not
    registered by us, but its textures are still needed for the vertical form.
    """
    out: list[tuple[str, str, str]] = []
    for tier in TIER_ORDER:
        for function in FUNCTION_ORDER:
            out.append((tier, function, f"{tier}_{function}_vault"))
    return out


def horizontal_variants() -> list[tuple[str, str, str]]:
    """Base variants whose horizontal block/item we register."""
    return [v for v in base_variants() if not (v[0] == "iron" and v[1] == "item")]


def vertical_variants() -> list[tuple[str, str, str]]:
    """Vertical forms exist for every base variant, including iron_item."""
    return base_variants()


def vertical_id(base: str) -> str:
    return base + "_vertical"


def tint(image: Image.Image, frame_rgb: tuple[int, int, int],
         body_rgb: tuple[int, int, int]) -> Image.Image:
    """Deprecated placeholder (HSV mask + channel scaling); kept only for reference."""
    raise RuntimeError("tint() is deprecated; the assets are generated from vanilla textures + colour palettes")


def read_columns(path: Path) -> list[list[tuple[int, int, int]]]:
    image = Image.open(path).convert("RGB")
    return [[image.getpixel((x, y)) for y in range(image.height)] for x in range(image.width)]


FRAME_COLUMNS = read_columns(COLOR2)
BODY_COLUMNS = read_columns(COLOR1)
AIR_COLUMN = read_columns(AIR_COLOR_STRIP)[0]
if len(AIR_COLUMN) != len(BODY_SRC):
    raise SystemExit(f"air vault.png must be 1 x {len(BODY_SRC)}")
BODY_COLUMNS.append(AIR_COLUMN)
if len(FRAME_COLUMNS) != len(TIER_ORDER) or any(len(c) != len(FRAME_SRC) for c in FRAME_COLUMNS):
    raise SystemExit(f"color2.png must be {len(TIER_ORDER)} columns x {len(FRAME_SRC)} rows")
if len(BODY_COLUMNS) != len(FUNCTION_ORDER) or any(len(c) != len(BODY_SRC) for c in BODY_COLUMNS):
    raise SystemExit(f"color1.png must be {len(FUNCTION_ORDER)} columns x {len(BODY_SRC)} rows")


def recolor(image: Image.Image, frame_column: list[tuple[int, int, int]],
            body_column: list[tuple[int, int, int]]) -> Image.Image:
    frame_map = dict(zip(FRAME_SRC, frame_column))
    body_map = dict(zip(BODY_SRC, body_column))
    rgba = image.convert("RGBA")
    pixels = list(rgba.getdata())
    out: list[tuple[int, int, int, int]] = []
    for r, g, b, a in pixels:
        if a == 0:
            out.append((r, g, b, a))
            continue
        key = (r, g, b)
        if key in frame_map:
            r, g, b = frame_map[key]
        elif key in body_map:
            r, g, b = body_map[key]
        else:
            # Fallback for unexpected anti-aliased colours: nearest source colour, same role.
            best = min(FRAME_SRC + BODY_SRC, key=lambda c: sum((c[i] - key[i]) ** 2 for i in range(3)))
            if best in frame_map:
                r, g, b = frame_map[best]
            else:
                r, g, b = body_map[best]
        out.append((r, g, b, a))
    result = Image.new("RGBA", rgba.size)
    result.putdata(out)
    return result


def write_json(path: Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def blockstate(variant: str, vertical: bool = False) -> dict:
    model = f"{MODID}:block/{variant}"
    if vertical:
        return {
            "variants": {
                "large=false": {"model": model},
                "large=true": {"model": model},
            }
        }
    return {
        "variants": {
            "axis=x,large=false": {"model": model, "y": 90},
            "axis=x,large=true": {"model": model, "y": 90},
            "axis=z,large=false": {"model": model},
            "axis=z,large=true": {"model": model},
        }
    }


def block_model(variant: str, texture_base: str, vertical: bool = False) -> dict:
    tex = f"{MODID}:block/vault/{texture_base}/"
    faces = {
        "north": {"uv": [0, 0, 16, 16], "texture": "#1"},
        "east": {"uv": [0, 0, 16, 16], "rotation": 90, "texture": "#2"},
        "south": {"uv": [0, 0, 16, 16], "texture": "#1"},
        "west": {"uv": [0, 16, 16, 0], "rotation": 90, "texture": "#2"},
        "up": {"uv": [0, 0, 16, 16], "texture": "#3"},
        "down": {"uv": [0, 0, 16, 16], "texture": "#0"},
    }
    if vertical:
        # Same layout as Create: Connected's Item Silo: capped ends (front/bottom)
        # and the "top" texture on all four long sides.
        faces = {
            "north": {"uv": [0, 0, 16, 16], "texture": "#3"},
            "east": {"uv": [0, 0, 16, 16], "texture": "#3"},
            "south": {"uv": [0, 0, 16, 16], "texture": "#3"},
            "west": {"uv": [0, 0, 16, 16], "texture": "#3"},
            "up": {"uv": [0, 0, 16, 16], "texture": "#1"},
            "down": {"uv": [0, 0, 16, 16], "texture": "#0"},
        }
    return {
        "parent": "block/block",
        "textures": {
            "0": tex + "bottom_small",
            "1": tex + "front_small",
            "2": tex + "side_small",
            "3": tex + "top_small",
            "particle": tex + "top_small",
        },
        "elements": [
            {
                "from": [0, 0, 0],
                "to": [16, 16, 16],
                "faces": faces,
            }
        ],
        "display": {
            "gui": {
                "rotation": [30, 135, 0],
                "translation": [0, 0, 0],
                "scale": [0.625, 0.625, 0.625],
            }
        },
    }


def item_model(variant: str) -> dict:
    return {"parent": f"{MODID}:block/{variant}"}


def loot_table() -> dict:
    # Drops are produced in code (VaultBlock#onRemove): contents first, then a plain vault
    # item. A loot table pool would double-drop, so both tables stay empty (PLAN 4.8.3).
    return {"type": "minecraft:block", "pools": []}


def main() -> None:
    if not VANILLA_TEXTURES.is_dir():
        raise SystemExit(f"missing vanilla textures: {VANILLA_TEXTURES}")

    ids: list[str] = []
    textures = 0

    # Textures are shared by both orientations, so generate one set per base variant.
    for tier, function, base in base_variants():
        frame_column = FRAME_COLUMNS[TIER_ORDER.index(tier)]
        body_column = BODY_COLUMNS[FUNCTION_ORDER.index(function)]
        out_dir = ASSETS / "textures" / "block" / "vault" / base
        out_dir.mkdir(parents=True, exist_ok=True)
        for face in FACES:
            for size in SIZES:
                source = VANILLA_TEXTURES / f"vault_{face}_{size}.png"
                if not source.is_file():
                    raise SystemExit(f"missing vanilla texture: {source}")
                with Image.open(source) as image:
                    recolor(image, frame_column, body_column).save(out_dir / f"{face}_{size}.png")
                textures += 1

    for tier, function, base in horizontal_variants():
        ids.append(base)
        write_json(ASSETS / "blockstates" / f"{base}.json", blockstate(base))
        write_json(ASSETS / "models" / "block" / f"{base}.json", block_model(base, base))
        write_json(ASSETS / "models" / "item" / f"{base}.json", item_model(base))
        write_json(DATA / MODID / "loot_table" / "blocks" / f"{base}.json", loot_table())

    for tier, function, base in vertical_variants():
        variant = vertical_id(base)
        ids.append(variant)
        write_json(ASSETS / "blockstates" / f"{variant}.json", blockstate(variant, vertical=True))
        write_json(ASSETS / "models" / "block" / f"{variant}.json",
                   block_model(variant, base, vertical=True))
        write_json(ASSETS / "models" / "item" / f"{variant}.json", item_model(variant))
        write_json(DATA / MODID / "loot_table" / "blocks" / f"{variant}.json", loot_table())

    tag_values = [f"{MODID}:{variant}" for variant in ids]
    # These two blocks are not generated here, but the pickaxe tag is owned by this script.
    tag_values.extend([f"{MODID}:inbound_checkpoint", f"{MODID}:warehouse_station"])
    write_json(
        DATA / "minecraft" / "tags" / "block" / "mineable" / "pickaxe.json",
        {"replace": False, "values": tag_values},
    )

    def load_lang(name: str) -> dict[str, str]:
        path = ASSETS / "lang" / name
        if path.is_file():
            return json.loads(path.read_text(encoding="utf-8"))
        return {}

    en = load_lang("en_us.json")
    zh = load_lang("zh_cn.json")
    en["itemGroup.create_vault_logistics.vault_logistics"] = "Create: Vault Logistics"
    zh["itemGroup.create_vault_logistics.vault_logistics"] = "机械动力：库储物流"
    en_blocks: dict[str, str] = {}
    zh_blocks: dict[str, str] = {}
    for tier, function, base in horizontal_variants():
        key = f"block.{MODID}.{base}"
        en_blocks[key] = f"{TIERS[tier][0]} {FUNCTIONS[function][0]} Vault"
        zh_blocks[key] = f"{TIERS[tier][1]}{FUNCTIONS[function][1]}保险库"
    for tier, function, base in vertical_variants():
        key = f"block.{MODID}.{vertical_id(base)}"
        en_blocks[key] = f"Vertical {TIERS[tier][0]} {FUNCTIONS[function][0]} Vault"
        zh_blocks[key] = f"竖直{TIERS[tier][1]}{FUNCTIONS[function][1]}保险库"

    def save_lang(name: str, existing: dict[str, str], blocks: dict[str, str]) -> None:
        # Keep the hand-maintained order of non-block keys; only block keys are sorted.
        merged = {k: v for k, v in existing.items() if k.startswith("block.")}
        merged.update(blocks)
        ordered = dict(sorted(merged.items()))
        ordered.update({k: v for k, v in existing.items() if not k.startswith("block.")})
        write_json(ASSETS / "lang" / name, ordered)

    save_lang("en_us.json", en, en_blocks)
    save_lang("zh_cn.json", zh, zh_blocks)

    print(f"generated {len(ids)} variants: {textures} textures, "
          f"{len(ids)} blockstates/models/item models/loot tables, 1 tag, 2 lang files")
    print("variants: " + ", ".join(ids))


if __name__ == "__main__":
    main()
