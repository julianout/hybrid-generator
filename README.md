# Hybrid Generator

Generate Forge Energy with solar plants, water turbines and waste heat. Minecraft 1.21.1 · NeoForge 21.1 · Java 21.

The public name is **Hybrid Generator**. Its historical **solar_chimney** mod ID is retained for existing worlds, configs and recipe IDs. Install the same build on client and server. The Atelier art is included; no development resource pack is needed. Fusion is optional and enables the connected hydro casing; without it the same palette is used on individual casings.

## Water turbines

1. Place a water turbine facing the outlet. Open the menu and choose **Assemble T1** with the required casings, windows and runner in your inventory. Keep the 3 × 3 base's central shaft and outlet clear, including of vanilla water blocks.
2. Place an intake on the upper opening. Feed it from the top with a pipe or add water by bucket. Connect FE at the back of the controller.
3. Choose the next tier in the same menu. Assembly moves the existing intake with its fluid. Clear any obstruction and reconnect the pipe to the new top. An obstructed or protected move is refused.

| Tier | Intake above controller | Base output | Fluid per tick |
|---|---:|---:|---:|
| T1 | 3 blocks | 96 FE/t | 10 mB |
| T2 | 5 blocks | 320 FE/t | 25 mB |
| T3 | 7 blocks | 864 FE/t | 50 mB |

The turbine stops with an obstructed channel or outlet, insufficient fluid, or redstone power. Its rotors and falling water depict operation. Production cards increase the base output.

## Heat reclaimer

Place the copper rear coupling against a running furnace, blast furnace or smoker. Leave the top unobstructed; connect FE at the front. By default an active source generates up to 16 FE/t. The two side couplings accept brine, adding up to 8 FE/t under demand at up to 1 mB/t. An empty bucket, ice or snow block and dried kelp make brine. A datapack can define alternative heat sources and module tiers; the stock machine has T1. The legacy brine dynamo and evaporator remain registered for existing saves but are not offered as new default machines.

## Solar plants

Place a turbine and choose **Glass canopy** or **Mirrors**. Use **Assemble**, **Guides** and the **?** button to inspect the plan; interact with a multiblock part with an empty hand to reopen its menu. The copper side or the outside of the service hatch outputs FE. Redstone stops production. Production favors sunlight before backup fuel, and no new container fuel is consumed if its empty container cannot be returned.

- **Glass canopy:** Build at least three shafts above the turbine. Place eight exposed glass collectors around the first shaft and keep the outlet open. Add complete rings and shaft sections to expand.
- **Mirror field:** Place a solar receiver directly over the turbine. Aim at least four heliostats toward it from at least three blocks away and three blocks above the path. Mirrors must see the sky and the receiver. In the 3 × 3 concentrator, the turbine is central, a service hatch faces its copper output and casings surround the turbine and receiver. Gantries can keep walkways open. Drag the 3D preview to inspect the structure.
- **Tiers:** Fit copper, reinforced and ceramic shafts in T2→T3→T4 order above the turbine or receiver. Their default bonuses are +96, +192 and +384 FE/t before exposure, weather and the cap. Standard shafts can extend the chimney above the final upgraded section.

| Backup fuel | Minimum tier | Output | Duration |
|---|---:|---:|---:|
| Charcoal | T1 | 90 FE/t | 10 s |
| Coal briquette | T2 | 180 FE/t | 20 s |
| Lava bucket | T2 | 160 FE/t | 40 s |
| Metallurgical coke | T3 | 360 FE/t | 30 s |
| Dense carbon pellet | T4 | 720 FE/t | 40 s |

Feed fuel through the menu or the supported item faces: top and sides on the standalone turbine, or the two side grilles at base level on a concentrator. Return containers can be extracted from below or retrieved in the menu. The legacy inlet above the hatch remains available but a pipe there can obstruct a ray.

## Additional modpack customization

In **solar_chimney-server.toml**, the **[tanks]** defaults are **solarCapacityMb = 8000**, **hydroCapacityMb = 8000**, and **heatCapacityMb = 2000**. Capacities range from 1 to 1,000,000 mB. The hydro intake must fit the greatest **water_mb_per_tick** you enable; otherwise it can never pay for a full tick. Shrinking a tank preserves existing excess and blocks refilling until below the limit. **[structure].solarBaseCorners** and **solarShaftCorners** can each be set to **false** for cross-shaped instead of 3 × 3 rows. Choose plans before building; old blocks are not automatically removed or refunded.

- **Hydro fluids:** Replace or extend the **solar_chimney:hydro_fluids** fluid tag under **data/solar_chimney/tags/fluid/**. Fluid types do not mix. A fluid removed from the tag stops generating power but can still be drained.
- **Hydro plans:** Put consecutive JSON definitions from 1 through at most 12 in **data/solar_chimney/hydro_tiers/**. Fields include **runner**, **fe_per_tick**, **water_mb_per_tick** (1–32,767), **color**, optional **enabled**, and optional **layers**. T1 uses three 3 × 3 layers above the base; higher tiers add two. Each layer has three slash-separated rows from back to outlet: C = casing, G = glass, R = runner, dot = empty. Put the runner in the middle of the back row in the top layer; keep the shaft and front outlet clear. Skip **layers** for the stock plan. The first missing, disabled or invalid tier ends progression. See [the custom hydro example](examples/hydro-custom).
- **Heat tiers:** Use **data/solar_chimney/heat_recovery_tiers/**. Set **fe_per_tick**, a **heat_sources** block tag, **active_property** (defaults to lit; use an empty string for always-active tagged sources), **color**, optional **enabled**, and optional **coolant** with **fluid**, **bonus_fe_per_tick**, and **mb_per_tick**. T2–T12 need consecutive definitions, distinct **module** item IDs, and membership in **solar_chimney:heat_recovery_modules**. Recipes and tags can be overridden with datapacks or KubeJS. See [the T2 example](examples/heat-recovery).

## Power and compatibility

- The turbine supplies energy directly to the copper output face or the outside of its service hatch when housed. Push and pull share the same FE budget for the current tick. The turbine neither accepts energy nor saves unused power.
- Both output faces were tested in Spatial Ascension with Mekanism Universal Cables in Normal and Pull modes, Pipez Energy Pipes, Powah Energy Cables, and Ender IO Energy Conduits. With Pipez, use its wrench to set the connection next to the turbine or hatch to Extract.
- With default settings and full daylight, the four-mirror starter produces **224 FE/t**. A glass canopy with eight exposed collectors and three shaft sections produces **416 FE/t**. Each extra collector and shaft adds 32 FE/t before weather and shade. Glass collectors count in complete rings.
- A roof ring only counts when its chunks are loaded. The turbine does not force chunk loading. The chimney outlet requires an open sky in dimensions that have daylight.
- The front panel reports the current production rate in FE/t, like the Jade tooltip.
- With Jade installed, pointing at a machine or multiblock part shows its tier, generation and state. Hold the Jade details key for supported inventory, fluid and energy details.
- In EMI or JEI, look up the uses of a Turbine for mirror and glass-canopy plans and the **Turbine fuels** tab. Fuel entries list the minimum tier, base output and burn duration. Look up the uses of an Upgrade Card for card requirements. Plans and fuels follow the connected world's datapacks. Run `/reload` to refresh them after editing the definitions.
- Default recipes use normal Minecraft materials. Install the same jar on the client and the server. Other mods are optional.

## Customize a modpack

The server creates `solar_chimney-server.toml`. Use the NeoForge server config folder for your setup.

| Key | Default |
|---|---:|
| `generation.baseFePerTick` | 64 |
| `generation.fePerCollector` | 32 |
| `generation.fePerShaft` | 32 |
| `generation.maximumFePerTick` | 16384 |
| `generation.tierCaps` | `[]` |
| `generation.rainOutputPercent` | 50 |
| `generation.thunderOutputPercent` | 25 |
| `structure.minimumHeight` / `maximumHeight` | 3 / 24 |
| `structure.minimumRadius` / `maximumRadius` | 1 / 8 |
| `structure.rescanTicks` | 10 |
| `upgrades.maxCards` | 10 |
| `upgrades.bonusPercentPerCard` | 10 |
| `cooling.enabled` | true |
| `cooling.fePerMillibucket` | 16000 |
| `cooling.dryOutputPercent` | 35 |

Use `tierCaps = [320, 640, 1536, 4096]` in `[generation]` to limit the four chimney tiers individually. The first entry applies to T1. The global maximum also applies, and tiers missing from the list use the global maximum alone. Both sunlight and backup fuel are capped before production cards and cooling. A zero ceiling disables output at that tier.

A turbine can start dry. Continuous generation heats it up until the output falls to the configured dry percentage. Its tank (8,000 mB by default) accepts buckets or a fluid pipe at the service hatch, the turbine, or the casing beside the turbine at ground level. Coolant is spent on energy actually sent or buffered. An idle turbine cools without using fluid.

### Custom coolants

The stock profiles accept water at T1–T2 and industrial coolant from T3. The industrial coolant bucket is crafted from an empty bucket, packed ice, quartz and redstone. Replace `data/solar_chimney/recipe/coolant_bucket.json` in a datapack or replace the recipe ID `solar_chimney:coolant_bucket` in KubeJS. A tank with old fluid can be drained through a pipe, with an empty bucket, or from the menu when the liquid is incompatible.

To support a vanilla, modded or KubeJS liquid, add `data/<namespace>/solar_coolants/<name>.json` and give its fluid tag the desired fluid IDs under `data/<namespace>/tags/fluid/`.

```json
{
  "fluid_tag": "example:coolants/advanced",
  "minimum_tier": 4,
  "maximum_tier": 8,
  "fe_per_millibucket": 48000,
  "cooling_per_tick": 24,
  "color": "#60D8AD",
  "priority": 10,
  "enabled": true
}
```

Higher priority wins when multiple profiles match. The default consumption rate comes from `cooling.fePerMillibucket` when a profile omits its own rate. The bar uses the fluid's render tint when the profile omits `color`. Override the stock `solar_chimney:water` and `solar_chimney:coolant` profiles to change or disable them. Datapack changes take effect after `/reload`.

Recipes are `solar_chimney:turbine`, `solar_chimney:shaft` and `solar_chimney:collector`. Use the same identifier and file path under `data/solar_chimney/recipe/` to replace a recipe in a datapack. Their input tags are under `data/solar_chimney/tags/item/recipe_ingredients/`. For example, override `turbine_core.json` with the following to make the turbine use a piston in that slot.

```json
{
  "replace": true,
  "values": ["minecraft:piston"]
}
```

The block tags `solar_chimney:collectors` and `solar_chimney:shafts` can accept blocks from other mods. Add entries in `data/solar_chimney/tags/block/collectors.json` or `shafts.json`.

The mirror layout uses the block tags `solar_chimney:receivers` and `solar_chimney:heliostats`. A heliostat with a horizontal facing property must point toward the center of the field. The minimum aimed mirror count is four times `minimumRadius`. The reach is `maximumRadius + 2` blocks, and `fePerCollector` applies to mirrors as well as canopy collectors. The three recipes are `solar_chimney:receiver`, `solar_chimney:heliostat` and `solar_chimney:gantry`. The 3 × 3 shell accepts blocks from the `solar_chimney:concentrator_casings` tag. The casing and hatch recipes are `solar_chimney:concentrator_casing` and `solar_chimney:service_hatch`.

### Custom shaft tiers

Put each tier in its own file under `data/solar_chimney/solar_shaft_tiers/`. Use the tier number as the filename. A higher-priority datapack can replace any existing file.

```json
{
  "block_tag": "example:solar_chimney/shaft_t5",
  "bonus_fe_per_tick": 768,
  "color": "#D69EFF"
}
```

In `5.json`, this adds T5 using a block tag from `data/example/tags/block/solar_chimney/shaft_t5.json`. Tiers must be consecutive from T2. They can extend to T65 if `maximumHeight` allows 64 shaft blocks, or T64 for a mirror layout where the receiver occupies one of those spaces. T1 uses the base configuration. Add `"enabled": false` to a tier to end the progression before it. The optional RGB color is used for the tier indicator and heat particles. Custom blocks keep their own models and textures. The bonus is added before sunlight, weather and the cap.

### Custom fuels and crafts

Add a fuel definition in `data/<namespace>/solar_fuels/<name>.json`. Its item tag can contain vanilla items, items from other mods or new KubeJS items.

```json
{
  "item_tag": "example:solar_chimney/blaze_fuels",
  "minimum_tier": 5,
  "burn_ticks": 900,
  "fe_per_tick": 1000,
  "color": "#EF91FF"
}
```

Higher `priority` values win when an item matches several fuels. Equal priorities resolve by identifier. `"enabled": false` disables the definition. The configured output shares `generation.maximumFePerTick`. A burn already started preserves its original properties. Future fuel uses the definitions loaded by `/reload`.

The tier recipes are `solar_chimney:shaft_t2`, `solar_chimney:shaft_t3` and `solar_chimney:shaft_t4`. The stock fuel recipes are `solar_chimney:coal_briquette`, `solar_chimney:metallurgical_coke` and `solar_chimney:dense_carbon`. For example, in `kubejs/server_scripts/`:

```js
ServerEvents.recipes(event => {
    event.remove({ id: 'solar_chimney:coal_briquette' })
    event.shapeless('2x solar_chimney:coal_briquette', [
        '#minecraft:coals',
        'minecraft:honeycomb'
    ]).id('solar_chimney:coal_briquette')
})
```

Copy [examples/tier-five](examples/tier-five/) to a world's `datapacks` directory and run `/datapack enable "file/tier-five"` to try a T5 section using purple stained glass and a T5 fuel using blaze rods. After enabling a new pack, `/reload` applies subsequent changes to definitions, tags and recipes. Registering a new KubeJS item or block requires a restart.

For recipes and automation, Hybrid Generator provides item tags `#solar_chimney:turbine_parts`, `#solar_chimney:shaft_sections`, `#solar_chimney:fuels`, `#solar_chimney:coolant_buckets` and `#solar_chimney:upgrade_cards`. The structure's block tags, such as `solar_chimney:shafts` and `solar_chimney:shaft_t2`, have matching item tags. Edit the item tags in KubeJS or a datapack to change recipe ingredients. Add custom shaft items to the appropriate item tags and their blocks to the structure's block tags. The coolant recipe uses the `solar_chimney:recipe_ingredients/coolant_base` and `solar_chimney:recipe_ingredients/coolant_container` tags for packed ice and buckets by default.

### Upgrade cards

The same standard production card works in the solar turbine, water turbine and heat reclaimer. Every card adds `upgrades.bonusPercentPerCard` to the machine’s base production. By default, ten cards double it. Each machine adds a slot for each active compatible variant, up to `upgrades.maxCards` (0–64) cards shared across all slots. The solar turbine applies the production bonus after `generation.maximumFePerTick`. Set `upgrades.productionCardEnabled = false` to turn off standard production cards, or `upgrades.productionCardMinimumTier` to set their minimum tier. Installed cards stay removable when disabled or locked by tier.

The solar turbine also supports fuel savings and FE storage. The water turbine and heat reclaimer apply the production bonus of a combined card. A card with only a fuel or storage effect fits the solar turbine.

Add a `[[upgrades.cards]]` entry in `solar_chimney-server.toml` to make another variant, then craft a standard card with the item or `#namespace:tag` in `craftWith`. Use a unique ID and ingredients that do not overlap with other variants. `minimumTier` defaults to 1.

```toml
[upgrades]
maxCards = 8
bonusPercentPerCard = 15

[[upgrades.cards]]
id = "hybrid"
name = "Hybrid Upgrade Card"
enabled = true
color = "#47C9FF"
icon = "storage"
craftWith = "minecraft:amethyst_shard"
productionPercent = 10
fuelSavingPercent = 5
storageFe = 50000
```

Set `color` to an RGB hex code and use `production`, `efficiency`, or `storage` as the optional `icon`. The built-in efficiency and storage entries start disabled. Set their `enabled` flags to true to use the lapis efficiency recipe or the iron-block storage recipe. Efficiency extends a burn at the same FE/t. Storage fills with unused production and can supply power after dark. Removing storage cards leaves existing energy available to drain.

### Team access

Set `access.teamAccessOnly = true` to reserve a player-placed solar turbine's GUI and manual coolant inlet for its owner and current FTB Teams teammates. This option applies only to solar turbines. Sharing follows the team automatically. Existing ownerless turbines stay public. With FTB Teams absent, a reserved turbine accepts its owner. Energy cables, pipes, item automation and external claim protection continue to work independently.

Replace `data/solar_chimney/recipe/upgrade_card.json` in a datapack or reuse the recipe ID in KubeJS.

```js
ServerEvents.recipes(event => {
    event.remove({ id: 'solar_chimney:upgrade_card' })
    event.shapeless('solar_chimney:upgrade_card', [
        '#c:ingots/gold',
        'minecraft:amethyst_shard',
        '#c:dusts/redstone'
    ]).id('solar_chimney:upgrade_card')
})
```

## Build and test

Use Java 21. Run `./gradlew build` on Linux or macOS, or `gradlew.bat build` on Windows. The jar is built in `build/libs/`. Run `./gradlew runGameTestServer` to test formation, FE delivery, scaling and shutdown conditions. The production jar excludes the GameTest source set.
