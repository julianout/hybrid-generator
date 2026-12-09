# Solar Chimney · Cheminée solaire

Solar Chimney generates Forge Energy from sunlight. Build a compact receiver with elevated mirror banks, or fit a turbine under a glass canopy. Both layouts support chimney upgrades and backup fuel.

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21**

Pour commencer en jeu, pose la turbine et ouvre son menu. **Assembler** place le récepteur, le carénage, les miroirs et leurs montants avec les pièces de ton inventaire. **Repères** montre en bleu les blocs à poser et en rouge les endroits bloqués. Le bouton **?** ouvre le guide.

## Construire la centrale à miroirs

1. Pose la turbine au niveau du passage, puis un **récepteur solaire** directement dessus.
2. Monte au moins quatre **miroirs orientables** trois blocs au-dessus du niveau du passage. Place-les à au moins trois blocs du centre et dirige leur bord bas vers le récepteur.
3. Pour une aile praticable, monte deux **montants de portique** aux extrémités, puis relie-les avec les traverses intégrées aux miroirs. Le milieu reste libre sur trois blocs de haut. Une aile de 5 × 2 à quatre et cinq blocs du centre laisse aussi ouvertes les allées entre les ailes.
4. Branche la sortie FE en cuivre sur ton réseau. Ajoute les étages T2, T3 et T4 au-dessus du récepteur si tu veux augmenter la production.

Les miroirs doivent voir le ciel et le récepteur. Les rayons visibles indiquent le trajet d’un miroir dégagé par côté. Le menu indique combien de miroirs sont orientés et combien ont une trajectoire dégagée.

### Former le concentrateur 3 × 3

Au T1, la machine forme deux couches de 3 × 3. Pose la trappe sur le côté où se trouve la sortie cuivrée de la turbine, avec les deux blocs orientés dans le même sens. Termine chaque couche avec des blocs de carénage.

```text
Socle, vu de dessus     Étage du récepteur
C P C                   C C C
C T C                   C R C
C C C                   C C C
```

**T** est la turbine, **P** la trappe, **R** le récepteur et **C** le carénage. Le port FE et l’accès au combustible et au menu se trouvent à l’extérieur de la trappe. Les rotors et les ouvertures s’animent quand la machine produit. Le sommet émet un panache clair au soleil et une fumée plus sombre avec le chauffage d’appoint. Glisse dans la vue 3D du menu pour inspecter les côtés du concentrateur. Pour monter plus haut, pose le conduit suivant au centre et entoure-le de huit blocs de carénage. La hauteur suit la limite serveur `maximumHeight`. Les montages compacts restent disponibles lorsque le socle est libre de carénage.

## Construire une cheminée à serre

1. Pose une **turbine solaire**. Son port en cuivre est la face à raccorder.
2. Monte au moins **trois conduits** juste au-dessus de la turbine. Laisse la sortie de la cheminée à l’air libre.
3. Pose **huit capteurs vitrés** autour du premier conduit, un bloc au-dessus de la turbine. Vue de dessus, ça donne ce carré de 3 × 3.

   ```text
   C C C
   C T C
   C C C
   C = capteur. T = premier conduit, juste au-dessus de la turbine.
   ```

4. Branche un câble ou une machine compatible FE au port. Fais un clic droit sur la turbine pour voir les **FE/t disponibles**, les **FE/t envoyés** et l’état de la structure.

Pour agrandir la centrale, ajoute des anneaux de capteurs complets et des conduits au-dessus. La production solaire s’arrête la nuit. Les ombres, la pluie et l’orage la réduisent. Un signal de redstone coupe la turbine.

## Améliorer la cheminée

La turbine et les conduits standard forment le **T1**. Remplace les premiers conduits, de bas en haut, par les étages améliorés pour augmenter la production à hauteur égale.

| Étage | Bloc | Bonus ajouté |
|---|---|---:|
| T2 | Conduit en cuivre | +96 FE/t |
| T3 | Conduit renforcé | +192 FE/t |
| T4 | Conduit en céramique | +384 FE/t |

Les étages améliorés se posent dans l’ordre T2, T3, T4. Le premier va directement sur le récepteur dans la centrale à miroirs, ou sur la turbine dans la centrale à serre. Tu peux prolonger la cheminée avec des conduits standard après le dernier étage amélioré. Le menu indique le palier atteint et son bonus cumulé avant l’ombre, la météo et le plafond de production.

### Chauffage d’appoint

| Combustible | Palier minimum | Production | Durée par objet |
|---|---:|---:|---:|
| Briquette de charbon | T2 | 180 FE/t | 20 s |
| Coke métallurgique | T3 | 360 FE/t | 30 s |
| Pastille de carbone densifié | T4 | 720 FE/t | 40 s |

Place le combustible dans l’emplacement dédié de la turbine ou automatise l’insertion avec une connexion Item Handler. La turbine donne la priorité au soleil et consume une unité de temps de chauffe uniquement lors d’un tick où elle envoie des FE. La jauge se fige au retour du soleil, sous redstone, quand la structure devient invalide ou si le réseau ne reçoit rien. Le combustible ne compense pas une structure manquante ou obstruée.

## Power and compatibility

- The turbine supplies energy directly to the copper output face or the outside of its service hatch when housed. Push and pull share the same FE budget for the current tick. The turbine neither accepts energy nor saves unused power.
- Both output faces were tested in Spatial Ascension with Mekanism Universal Cables in Normal and Pull modes, Pipez Energy Pipes, Powah Energy Cables, and Ender IO Energy Conduits. With Pipez, use its wrench to set the connection next to the turbine or hatch to Extract.
- With default settings and full daylight, the four-mirror starter produces **224 FE/t**. A glass canopy with eight exposed collectors and three shaft sections produces **416 FE/t**. Each extra collector and shaft adds 32 FE/t before weather and shade. Glass collectors count in complete rings.
- A roof ring only counts when its chunks are loaded. The turbine does not force chunk loading. The chimney outlet requires an open sky in dimensions that have daylight.
- The front panel reports the last completed tick's delivery. A running turbine with a full or disconnected receiver can show available output and zero delivered.
- Default recipes use normal Minecraft materials. Install the same jar on the client and the server. Other mods are optional.

## Customize a modpack

The server creates `solar_chimney-server.toml`. Use the NeoForge server config folder used by your setup. The file groups the settings under `[generation]` and `[structure]`.

| Key | Default |
|---|---:|
| `generation.baseFePerTick` | 64 |
| `generation.fePerCollector` | 32 |
| `generation.fePerShaft` | 32 |
| `generation.maximumFePerTick` | 16384 |
| `generation.rainOutputPercent` | 50 |
| `generation.thunderOutputPercent` | 25 |
| `structure.minimumHeight` / `maximumHeight` | 3 / 24 |
| `structure.minimumRadius` / `maximumRadius` | 1 / 8 |
| `structure.rescanTicks` | 10 |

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

## Build and test

Use Java 21. Run `./gradlew build` on Linux or macOS, or `gradlew.bat build` on Windows. The jar is built in `build/libs/`. Run `./gradlew runGameTestServer` to test formation, FE delivery, scaling and shutdown conditions. The production jar excludes the GameTest source set.
