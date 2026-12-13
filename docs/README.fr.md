# Hybrid Generator

Hybrid Generator generates Forge Energy from sunlight, fuel, flowing water and recovered heat. Build a solar plant, assemble a water turbine or recover heat from a furnace.

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21**

## Récupérer la chaleur d’un four

Pose le **récupérateur de chaleur** avec son raccord cuivré arrière contre un four, un haut fourneau ou un fumoir. Laisse la grille du haut dégagée et branche un câble FE sur la façade. Un four en train de cuire donne jusqu’à **16 FE/t**. Les deux raccords latéraux acceptent la saumure. Lorsqu’un réseau demande plus de 16 FE/t, la saumure permet de monter à **24 FE/t** et coûte jusqu’à **1 mB/t**. Un seau vide, de la glace ou un bloc de neige, et une algue séchée donnent un seau de saumure. Les cartes de production fonctionnent dans le panneau habituel.

Le mod livre le T1. Pour modifier ce palier, remplace `data/solar_chimney/heat_recovery_tiers/1.json`. Les champs principaux sont `fe_per_tick`, `heat_sources` (tag de blocs), `active_property` (propriété booléenne, `lit` par défaut et chaîne vide pour une source toujours chaude), `color` et `enabled`. La section facultative `coolant` contient `fluid`, `bonus_fe_per_tick` et `mb_per_tick`. Le T1 utilise le bloc seul. Pour ajouter les T2 à T12, crée les fichiers JSON consécutifs, renseigne `module` avec un identifiant d’objet unique et ajoute l’objet à `solar_chimney:heat_recovery_modules`. Le logement du module apparaît automatiquement.

La recette du bloc `solar_chimney:heat_recovery` et celle de chaque module peuvent être remplacées ou ajoutées avec KubeJS. [Exemple de datapack T2](examples/heat-recovery).

## Construire une turbine à eau

1. Pose une **turbine à eau**, la façade tournée vers l’endroit où l’eau doit ressortir.
2. Ouvre le menu et clique sur **Assembler le T1** avec les parois, les hublots et le rotor demandés dans ton inventaire. Le socle mesure 3 × 3 et le canal avance d’un bloc. Le menu indique les pièces manquantes.
3. Fabrique une **entrée d’eau de turbine** avec un carénage de turbine à eau et un seau vide. Place-la au centre de l’ouverture haute. Alimente-la avec un tuyau par le dessus, ou verse un seau d’eau directement dans l’entrée.
4. Branche un câble FE à l’arrière. Pour agrandir la turbine, assemble l’étage suivant et déplace l’entrée d’eau à la nouvelle hauteur. Si une ancienne source occupe le sommet, retire-la et laisse la colonne se vider avant de poser l’entrée.

| Palier | Hauteur de l’entrée au-dessus du contrôleur | Production | Eau consommée |
|---|---:|---:|---:|
| T1 | 3 blocs | 96 FE/t | 10 mB/t |
| T2 | 5 blocs | 320 FE/t | 25 mB/t |
| T3 | 7 blocs | 864 FE/t | 50 mB/t |

La turbine consomme de l’eau tant qu’elle tourne. Une colonne ou une sortie bouchée, une entrée vide ou un signal redstone l’arrête. L’eau traverse visiblement la colonne et entraîne les rotors. Le jet au bout du canal retombe si l’espace est dégagé. Jade affiche la production depuis les éléments de la turbine.

## Réservoirs et formes personnalisées

Dans `solar_chimney-server.toml`, modifier ces clés dans les sections existantes. Les valeurs suivantes sont celles du mod par défaut.

```toml
[tanks]
solarCapacityMb = 8000
hydroCapacityMb = 8000
heatCapacityMb = 2000

[structure]
solarBaseCorners = true
solarShaftCorners = true
```

Chaque capacité accepte de 1 à 1 000 000 mB. Choisir au moins la consommation d’un tick. Après une réduction, le surplus existant reste utilisable et le remplissage attend que le niveau repasse sous la limite.

Pour la centrale à miroirs, régler les angles de la base et des étages indépendamment. La valeur `false` donne une couche en croix au lieu d’un carré de 3 × 3. Les quatre faces, la trappe et l’axe central restent en place. Changer les plans avant de construire. Les anciens blocs ne sont ni retirés ni remboursés automatiquement.

### Fluides de la turbine hydraulique

Le tag de fluides `data/solar_chimney/tags/fluid/hydro_fluids.json` contient l’eau par défaut. Pour accepter uniquement la saumure, utiliser ce fichier dans un datapack de priorité supérieure.

```json
{"replace": true, "values": ["solar_chimney:brine"]}
```

Avec `replace` à `false`, la saumure s’ajoute à l’eau. Les fluides ne se mélangent pas. Un liquide retiré du tag ne produit plus d’énergie et peut être vidé par un tuyau. Le tag s’applique à tous les paliers. Le débit reste réglable par palier via `water_mb_per_tick` de 1 à 32 767 mB/t.

### Plan hydraulique par palier

Exemple de `data/solar_chimney/hydro_tiers/1.json` pour une turbine ouverte sur les angles.

```json
{
  "runner": "solar_chimney:hydro_runner_t1",
  "layers": [".C./C.C/...", "CCC/G.G/CGC", ".R./C.C/.G."],
  "fe_per_tick": 123,
  "water_mb_per_tick": 17,
  "color": "#55FF99"
}
```

Chaque chaîne décrit une couche de 3 × 3, du bas vers le haut. Les trois rangées séparées par `/` vont de l’arrière vers la sortie. `C` place un carénage, `G` une vitre, `R` le rotor et `.` ignore une case. Garder la colonne centrale et la sortie dégagées.

Le T1 exige trois couches au-dessus du socle et les autres paliers deux. Réserver le rotor au milieu de la rangée arrière de la dernière couche. Le milieu de la rangée avant de la première couche du T1 doit rester libre. Le socle, le canal de sortie et la hauteur des rotors sont fixes. Omettre `layers` pour retrouver le plan d’origine. Un plan invalide interrompt la progression à ce palier.

L’assemblage déplace l’entrée existante avec son contenu. Dégager puis rebrancher le tuyau. Une protection ou un obstacle annule l’opération. Le récupérateur reste un bloc unique.

Pour un modpack, `data/solar_chimney/hydro_tiers/<palier>.json` définit `runner` (bloc du rotor arrière), `fe_per_tick`, `water_mb_per_tick`, `color` et `enabled` (facultatif). Les paliers se suivent à partir de `1`, jusqu’à `12`. Le premier palier absent ou désactivé arrête la progression. Les recettes dans `data/solar_chimney/recipe/` peuvent être remplacées par un datapack ou KubeJS.

## Construire une centrale solaire

Pour commencer en jeu, pose la turbine et ouvre son menu. Choisis **Serre** ou **Miroirs**. Le menu montre les pièces à poser et l’estimation de production en plein soleil. **Assembler** place le plan choisi avec les pièces de ton inventaire. **Repères** montre en bleu les blocs à poser et en rouge les endroits bloqués. Pour un concentrateur formé, **Préparer l’étage suivant** pose ses carénages avant l’ajout du conduit. Le bouton **?** ouvre le guide.

Clique à main vide sur une pièce de la centrale pour ouvrir le menu de sa turbine, même depuis un miroir ou un étage en hauteur.

## Construire la centrale à miroirs

1. Pose la turbine au niveau du passage, puis un **récepteur solaire** directement dessus.
2. Monte au moins quatre **miroirs orientables** trois blocs au-dessus du niveau du passage. Place-les à au moins trois blocs du centre et dirige leur bord bas vers le récepteur.
3. Pour une aile praticable, monte deux **montants de portique** aux extrémités, puis relie-les avec les traverses intégrées aux miroirs. Le milieu reste libre sur trois blocs de haut. Une aile de 5 × 2 à quatre et cinq blocs du centre laisse aussi ouvertes les allées entre les ailes.
4. Branche la sortie FE en cuivre sur ton réseau. Ajoute les étages T2, T3 et T4 au-dessus du récepteur si tu veux augmenter la production.

Les miroirs doivent voir le ciel et le récepteur. Chaque miroir est attribué au récepteur chargé le plus proche dans sa direction. Les rayons visibles indiquent le trajet d’un miroir dégagé par côté. Le menu indique combien de miroirs sont orientés et combien ont une trajectoire dégagée.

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

4. Branche un câble ou une machine compatible FE au port. Fais un clic droit sur la turbine pour voir les **FE/t livrés**. Survole la production pour voir le maximum actuel.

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
| Charbon de bois | T1 | 90 FE/t | 10 s |
| Briquette de charbon | T2 | 180 FE/t | 20 s |
| Seau de lave | T2 | 160 FE/t | 40 s |
| Coke métallurgique | T3 | 360 FE/t | 30 s |
| Pastille de carbone densifié | T4 | 720 FE/t | 40 s |

Place le combustible dans la case d’entrée ou automatise l’insertion. Sur la turbine seule, un tuyau peut entrer par le dessus ou un côté. Sur un concentrateur, branche le tuyau sur l’une des deux grilles latérales du socle, à hauteur de la turbine. L’ancienne entrée au-dessus de la trappe reste compatible mais un tuyau peut couper le rayon. Le port automatique refuse les combustibles de palier trop élevé. Le courant sort devant la trappe, et les contenants vides sortent par-dessous dans un entonnoir ou un tuyau en extraction. Ils sont aussi récupérables dans la deuxième case du menu.

La turbine donne la priorité au soleil et consomme du temps de chauffe quand elle utilise le combustible pour produire des FE. La sortie doit avoir de la place avant de brûler un nouveau contenant. La jauge se fige au retour du soleil, sous redstone ou si la structure ne permet plus de produire.

## Power and compatibility

- The turbine supplies energy directly to the copper output face or the outside of its service hatch when housed. Push and pull share the same FE budget for the current tick. The turbine neither accepts energy nor saves unused power.
- Both output faces were tested in Spatial Ascension with Mekanism Universal Cables in Normal and Pull modes, Pipez Energy Pipes, Powah Energy Cables, and Ender IO Energy Conduits. With Pipez, use its wrench to set the connection next to the turbine or hatch to Extract.
- With default settings and full daylight, the four-mirror starter produces **224 FE/t**. A glass canopy with eight exposed collectors and three shaft sections produces **416 FE/t**. Each extra collector and shaft adds 32 FE/t before weather and shade. Glass collectors count in complete rings.
- A roof ring only counts when its chunks are loaded. The turbine does not force chunk loading. The chimney outlet requires an open sky in dimensions that have daylight.
- The front panel reports the current production rate in FE/t, like the Jade tooltip.
- With Jade installed, pointing at a part of the solar plant shows its tier, state, generation, and active card bonuses. If the plant stops, the tooltip shows the reason. Stored FE appears when the turbine has a buffer.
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
