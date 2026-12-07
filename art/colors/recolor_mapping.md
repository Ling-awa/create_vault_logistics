# Recolored vault textures

Generated from the 12 vanilla vault textures (`art/colors/vanilla/raw`) using `art/colors/color1.png` (body columns: item/andesite/copper/brass/sturdy) and `art/colors/color2.png` (frame columns: iron/gold/diamond/netherite). Mapping is row-for-row: lightest vanilla pixel -> lightest target pixel, etc.; frame and body are mapped independently.

Output: `src/main/resources/assets/create_vault_logistics/textures/block/vault/<variant>/` (19 variants x 12 textures).

Preview: `recolored_variants_preview.png` (front_small, 4x nearest-neighbour).

## Exact vanilla first columns

`color2.png` column 0 and `color1.png` column 0 were replaced with the exact 20 vanilla colours (8 frame + 12 body), so iron-framed variants use the true vanilla frame and *_item variants use the true vanilla body. The other columns are unchanged.
