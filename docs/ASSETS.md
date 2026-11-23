# Item artwork

## Newly revised generic items

The module, augment, and upgrade backplates are 32×32 nearest-neighbour 2× versions of Modular Routers 13.2.7 shared item layers. This preserves the original plate appearance at inventory scale while allowing higher-resolution foregrounds. The backplates are bundled under `assets/routerlogistics/textures/item/base/` and attributed in `META-INF/THIRD-PARTY-LICENSES/Modular-Routers.txt`.

Both `remote_condition_module` and `remote_inventory_augment` reference the same vanilla spyglass, centered at the same size. `dual_threshold_augment` places two vanilla redstone comparators side by side, with the right sprite mirrored so the two output ends point inward. The two timing items retain the vanilla clock's `clock_00` frame.

`chemical_transfer_augment` and `chemical_transfer_upgrade` share `chemical_tank_icon.png`, taken from the owner's supplied 16×16 reference. Only the near-black JPEG background is removed. The intact 8×13 tank, including its green cap and hazard stripe, is doubled with nearest-neighbour sampling and centered on a transparent 32×32 canvas. There is no tap or arrow. The original chemical module artwork is unchanged. Mekanism attribution remains in `META-INF/THIRD-PARTY-LICENSES/Mekanism.txt`.

The high-pressure fluid upgrade and its augment were cancelled by the owner and removed from registration, recipes, models, textures, and implementation. They are not supported items.

## Existing module artwork

| Item ID | Icon design |
| --- | --- |
| `chemical_module_mk1` | Mekanism Basic Chemical Tank front and metal quick coupling for adjacent transfer |
| `chemical_module_mk2` | Mekanism Advanced Chemical Tank (red valve) with an amber reach arrow |
| `chemical_module_mk3` | Mekanism Ultimate Chemical Tank (purple valve) with a violet portal for cross-dimension transfer |
| `chemical_distribution_module` | Mekanism Elite Chemical Tank (cyan valve) surrounded by four outward-facing teal corners |
| `fluid_module_mk3` | Modular Routers Fluid Mk2 bucket and tier rails, plus a violet badge in the upper right |
| `fluid_distribution_module` | Blue water drop surrounded by four outward-facing blue corners |
| `energy_dispatch_module` | Gold lightning bolt feeding two green terminals |

Editable pixel sources live in `art/` (`chemical_*.grid`/`.mcpx`, plus `chemical_tank_icon.grid` for the shared tank foreground); runtime model JSON is in `assets/routerlogistics/models/item/`. The five vanilla-based icons keep no local copy of the sprite — their models reference `minecraft:item/...` directly, so `art/` intentionally has no source for them. The custom element models have not been game-verified; static resource checks and in-game rendering must be reported separately.
