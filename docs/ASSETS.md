# Item artwork

## Newly revised generic items

The module, augment, and upgrade backplates are 32×32 nearest-neighbour 2× versions of Modular Routers 13.2.7 shared item layers. This preserves the original plate appearance at inventory scale while allowing higher-resolution foregrounds. The backplates are bundled under `assets/routerlogistics/textures/item/base/` and attributed in `META-INF/THIRD-PARTY-LICENSES/Modular-Routers.txt`.

Both `remote_condition_module` and `remote_inventory_augment` reference the same vanilla spyglass, centered at the same size. `dual_threshold_augment` places two vanilla redstone comparators side by side, with the right sprite mirrored so the two output ends point inward. The two timing items retain the vanilla clock's `clock_00` frame.

`chemical_transfer_augment` and `chemical_transfer_upgrade` share `chemical_tank_icon.png`, taken from the owner's supplied 16×16 reference. Only the near-black JPEG background is removed. The intact 8×13 tank, including its green cap and hazard stripe, is doubled with nearest-neighbour sampling and centered on a transparent 32×32 canvas. There is no tap or arrow. These shared upgrade and augment textures are unchanged by the Mk1–Mk3 redraw. Mekanism attribution remains in `META-INF/THIRD-PARTY-LICENSES/Mekanism.txt`.

The high-pressure fluid upgrade and its augment were cancelled by the owner and removed from registration, recipes, models, textures, and implementation. They are not supported items.

## Source Module and Component Filter

`source_module` reuses the handoff's 32×32 half-full Source Jar icon and its editable Texel spec (`art/source_module.skin.json`) over the standard module plate. No arrows or tier badge are added.

`component_filter` reuses the handoff's 16×16 C draft at its original resolution. It is based on the Modular Routers 13.2.7 Inspection Filter sprite by Des Herriott, with only the central letter changed; see `META-INF/THIRD-PARTY-LICENSES/Modular-Routers.txt`.

## Existing module artwork

| Item ID | Icon design |
| --- | --- |
| `chemical_module_mk1` | Isometric Mekanism Basic Chemical Tank with a green valve |
| `chemical_module_mk2` | Isometric Mekanism Advanced Chemical Tank with a red valve |
| `chemical_module_mk3` | Isometric Mekanism Ultimate Chemical Tank with a purple valve |
| `chemical_distribution_module` | Small isometric Elite Chemical Tank with teal corners that face outward in output mode and inward in input mode |
| `fluid_module_mk3` | Modular Routers Fluid Mk2 bucket and tier rails, plus a violet badge in the upper right |
| `fluid_distribution_module` | Blue water drop with blue corners that face outward in output mode and inward in input mode |
| `energy_dispatch_module` | Gold lightning bolt feeding two green terminals |

The active Mk1–Mk3 and distributor sources are the matching `.skin.json` files in `art/` (Texel); their older `.grid` and `.mcpx` files are retained for reference. The two distributors use the base model for output and the `_pull` override for input, based on the same direction (including legacy settings) as routing. Their corner motifs are adapted from the two supplied Modular Routers distributor references. Other editable grid and canvas sources remain in `art/`, including `chemical_tank_icon.grid` for the shared tank foreground. Runtime model JSON is in `assets/routerlogistics/models/item/`. The five vanilla-based icons keep no local copy of the sprite — their models reference `minecraft:item/...` directly, so `art/` intentionally has no source for them. The custom element models have not been game-verified; static resource checks and in-game rendering must be reported separately.
