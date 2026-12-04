# Vanilla item vault colours

Source: Create 6.0.10 `assets/create/textures/block/vault/*.png` (front/side/top/bottom × small/medium/large).
20 unique opaque colours across all 12 textures, sorted **light to dark**.

`vanilla_vault_colors_1x1.png` — 1×20 vertical strip, one pixel per colour.

| row | hex | rgb | lum | role guess | faces | count |
| --- | --- | --- | --- | --- | --- | --- |
| 0 | `#BCB6AE` | `(188, 182, 174)` | 182.7 | frame | front, side, top | 506 |
| 1 | `#9F9B93` | `(159, 155, 147)` | 155.3 | frame | front, side, top | 697 |
| 2 | `#848277` | `(132, 130, 119)` | 129.6 | frame | front, side, top | 856 |
| 3 | `#696962` | `(105, 105, 98)` | 104.5 | frame | front, side, top | 402 |
| 4 | `#566B81` | `(86, 107, 129)` | 104.1 | body | front, top | 308 |
| 5 | `#4B5E71` | `(75, 94, 113)` | 91.3 | body | front, side, top | 1705 |
| 6 | `#535751` | `(83, 87, 81)` | 85.7 | frame | front, side, top | 315 |
| 7 | `#495669` | `(73, 86, 105)` | 84.6 | body | front, side, top | 2458 |
| 8 | `#464E61` | `(70, 78, 97)` | 77.7 | body | front, side, top | 2151 |
| 9 | `#44485A` | `(68, 72, 90)` | 72.4 | body | front, side, top | 2260 |
| 10 | `#414844` | `(65, 72, 68)` | 70.2 | dark | front, side, top, bottom | 1590 |
| 11 | `#414150` | `(65, 65, 80)` | 66.1 | body | front, side, top | 1585 |
| 12 | `#3D3C48` | `(61, 60, 72)` | 61.1 | body | front, side, top | 821 |
| 13 | `#393842` | `(57, 56, 66)` | 56.9 | body | front, side, top | 781 |
| 14 | `#303A38` | `(48, 58, 56)` | 55.7 | body | front, side, top, bottom | 1086 |
| 15 | `#35343D` | `(53, 52, 61)` | 52.9 | body | front, side | 529 |
| 16 | `#313037` | `(49, 48, 55)` | 48.7 | dark | front, side, bottom | 756 |
| 17 | `#252F2D` | `(37, 47, 45)` | 44.7 | body | bottom | 520 |
| 18 | `#2B2B31` | `(43, 43, 49)` | 43.4 | dark | front, side, bottom | 2018 |
| 19 | `#25252B` | `(37, 37, 43)` | 37.4 | shadow | front, side, bottom | 1696 |

## Per-face strips

- `vanilla_vault_front_1x1.png`, `vanilla_vault_side_1x1.png`, `vanilla_vault_top_1x1.png`, `vanilla_vault_bottom_1x1.png`
  — unique colours of that face, light to dark.
- `vanilla_vault_colors_preview.png` — enlarged, labelled combined palette.
- `raw/` — the 12 original textures, for reference.

`role_guess` (frame/body/dark/shadow) is only a hint; pick the material mapping yourself and send back the rules.
