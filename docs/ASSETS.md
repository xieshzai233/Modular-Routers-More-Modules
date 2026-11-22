# Item artwork

Original 16×16 sprites for Router Logistics. The project did not copy any third-party texture, model, or icon. These assets use the project MIT license.

| Item ID | Icon design |
| --- | --- |
| `chemical_mode_upgrade` | upright canister with a turquoise inspection window |
| `energy_dispatch_module` | electrical trace branching to a secondary terminal |
| `fluid_distribution_module` | three-port blue manifold |
| `remote_condition_module` | sensor head with a branching contact |
| `timing_module` | round clock face and pointer |

The editable `.grid` and `.mcpx` are stored in `art/`. The PNGs are in `src/main/resources/assets/routerlogistics/textures/item/`. Regenerate with `mc-asset` MCP `render_pixel_asset` (0.6.0), providing `gridPath`, `outputMcpxPath`, `outputPngPath`, and `profile: minecraft:item`; omit `gridText`. All five were analyzed and passed `validate_asset` with Minecraft 1.21.1 and `minecraft:item`. `art/item-contact-sheet.png` is an enlarged visual review sheet, not a runtime asset. Static asset checks do not verify creative-tab, handheld, or recipe behavior in game.
