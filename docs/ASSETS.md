# Item artwork

## Newly revised generic items

The module, augment, and upgrade backplates are 32×32 nearest-neighbour 2× versions of Modular Routers 13.2.7 shared item layers. This preserves the original plate appearance at inventory scale while allowing higher-resolution foregrounds. The backplates are bundled under `assets/mr_more_modules/textures/item/base/` and attributed in `META-INF/THIRD-PARTY-LICENSES/Modular-Routers.txt`.

The timing items retain the vanilla clock's `clock_00` frame.

`chemical_transfer_augment` and `chemical_transfer_upgrade` share `advanced_chemical_tank_icon.png`, the exact 32×32 isometric Advanced Chemical Tank from the chemical Mk2 foreground without its tier rails. The augment has a pale blue-gray (`#c7d1e1`) plate; the upgrade uses a deeper slate blue-gray (`#94a9c4`) plate and retains its diagonal cut. Gold contacts and the two plate outlines are unchanged. The editable Texel sources are `art/advanced_chemical_tank_icon.skin.json` and `art/chemical_transfer_*_plate.skin.json`. Mekanism attribution remains in `META-INF/THIRD-PARTY-LICENSES/Mekanism.txt`.

The high-pressure fluid upgrade and its augment were cancelled by the owner and removed from registration, recipes, models, textures, and implementation. They are not supported items.

## Source Module and Component Filter

`source_module` reuses the handoff's 32×32 half-full Source Jar icon, with left and right tier rails in the same positions as Item Sender Mk2. The separate `source_plate` is the approved mulberry (`#ce8cbb`) tint of the shared plate. Their editable sources are `art/source_module.skin.json` and `art/source_plate.skin.json`. This is a visual convention only: the module has a single tier, and has no arrow or top rail.

`component_filter` reuses the handoff's 16×16 C draft at its original resolution. It is based on the Modular Routers 13.2.7 Inspection Filter sprite by Des Herriott, with only the central letter changed; see `META-INF/THIRD-PARTY-LICENSES/Modular-Routers.txt`.

## Existing module artwork

| Item ID | Icon design |
| --- | --- |
| `chemical_module_mk1` | Isometric Mekanism Basic Chemical Tank with a green valve, teal plate, and a left tier rail |
| `chemical_module_mk2` | Isometric Mekanism Advanced Chemical Tank with a red valve, terracotta plate, and left/right tier rails |
| `chemical_module_mk3` | Isometric Mekanism Ultimate Chemical Tank with a purple valve, smoky violet plate, and left/right/top tier rails |
| `chemical_distribution_module` | Small isometric Elite Chemical Tank on a pale moss-green plate, with teal corners that face outward in output mode and inward in input mode |
| `fluid_module_mk3` | Modular Routers Fluid Mk2 bucket and side tier rails, with one additional top tier rail and a bright cyan plate (`#35f4e8` tint) |
| `player_power_module_mk1` | Player head and lightning on the existing warm plate, with side rails matching Item Sender Mk2 |
| `player_power_module_mk2` | Player head and lightning on the existing warm plate, with side and top rails matching Item Sender Mk3; no violet badge |
| `fluid_distribution_module` | Simple 16-grid blue water-drop glyph on a mist-blue plate, with blue corners that face outward in output mode and inward in input mode |

The approved chemical plate tints (`#88d8c6`, `#e3a28e`, `#b39ae4`) are baked into the 16×16 `chemical_plate_mk1`–`mk3` textures from the matching Texel specs in `art/`. Only model `layer1` changes; the original contacts (`layer0`) and the tank / tier-rail sprites (`layer2`) retain their colors. The active fluid overlay and player-power sprites also have matching `.skin.json` sources in `art/`.

The active source for every item is the matching `.skin.json` file in `art/` (Texel). The two distributors use the base model for output and the `_pull` override for input, based on the same direction (including legacy settings) as routing. Their corner motifs are adapted from the two supplied Modular Routers distributor references. Runtime model JSON is in `assets/mr_more_modules/models/item/`. Icons drawn from vanilla sprites keep no local copy of the sprite — their models reference `minecraft:item/...` directly, so `art/` intentionally has no source for them. The custom element models have not been game-verified; static resource checks and in-game rendering must be reported separately.
