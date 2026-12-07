# Vault colour reference

`vault_colors_1x1.png` is the requested vertical strip: **1 px wide, 9 px tall**, one colour per pixel,
frame tiers first (rows 0-3), then body functions (rows 4-8).

| row | role | id | colour | hex | rgb |
| --- | --- | --- | --- | --- | --- |
| 0 | frame | iron | 铁框 Iron frame | `#D7DADE` | `(215, 218, 222)` |
| 1 | frame | gold | 金框 Gold frame | `#FFCD5A` | `(255, 205, 90)` |
| 2 | frame | diamond | 钻石框 Diamond frame | `#96EBEB` | `(150, 235, 235)` |
| 3 | frame | netherite | 下界合金框 Netherite frame | `#6E5C74` | `(110, 92, 116)` |
| 4 | body | item | 物品 Item body | `#62709E` | `(98, 112, 158)` |
| 5 | body | andesite | 安山合金 Andesite body | `#969E94` | `(150, 158, 148)` |
| 6 | body | copper | 铜 Copper body | `#C87855` | `(200, 120, 85)` |
| 7 | body | brass | 黄铜 Brass body | `#EBC35F` | `(235, 195, 95)` |
| 8 | body | sturdy | 坚固板 Sturdy body | `#695278` | `(105, 82, 120)` |

## Files

- `vault_colors_1x1.png` — 1×9 vertical strip, one pixel per unique colour.
- `vault_variants_1x1.png` — 2×19: one row per variant, left pixel = frame, right pixel = body.
- `vault_colors_preview.png` / `vault_variants_preview.png` — enlarged, labelled versions.
- `vault_colors.csv` / `vault_colors.json` — same data in text form.

## Variant pairs (frame + body)

| variant | frame | body |
| --- | --- | --- |
| `create:item_vault (vanilla)` | `iron` | `item` |
| `create_vault_logistics:iron_andesite_vault` | `iron` | `andesite` |
| `create_vault_logistics:iron_copper_vault` | `iron` | `copper` |
| `create_vault_logistics:iron_brass_vault` | `iron` | `brass` |
| `create_vault_logistics:iron_sturdy_vault` | `iron` | `sturdy` |
| `create_vault_logistics:gold_item_vault` | `gold` | `item` |
| `create_vault_logistics:gold_andesite_vault` | `gold` | `andesite` |
| `create_vault_logistics:gold_copper_vault` | `gold` | `copper` |
| `create_vault_logistics:gold_brass_vault` | `gold` | `brass` |
| `create_vault_logistics:gold_sturdy_vault` | `gold` | `sturdy` |
| `create_vault_logistics:diamond_item_vault` | `diamond` | `item` |
| `create_vault_logistics:diamond_andesite_vault` | `diamond` | `andesite` |
| `create_vault_logistics:diamond_copper_vault` | `diamond` | `copper` |
| `create_vault_logistics:diamond_brass_vault` | `diamond` | `brass` |
| `create_vault_logistics:diamond_sturdy_vault` | `diamond` | `sturdy` |
| `create_vault_logistics:netherite_item_vault` | `netherite` | `item` |
| `create_vault_logistics:netherite_andesite_vault` | `netherite` | `andesite` |
| `create_vault_logistics:netherite_copper_vault` | `netherite` | `copper` |
| `create_vault_logistics:netherite_brass_vault` | `netherite` | `brass` |
| `create_vault_logistics:netherite_sturdy_vault` | `netherite` | `sturdy` |

## About the generated textures

These are the **target** colours used by `tools/gen_vault_assets.py`. The generator does not do a flat palette swap:
it splits the base art by HSV (low-saturation bright pixels = frame, everything else = body), then scales each RGB
channel so the masked region's mean matches the target colour. Individual texture pixels are therefore
darker/lighter shades around these values, not exactly the swatch colour.

`vault_variants_1x1.png` is the per-variant view of the same two target colours.
