# Solar Chimney · Cheminée solaire

Solar Chimney turns a sunlit canopy and a tall chimney into a power plant. Build both around a turbine and connect a Forge Energy cable or machine to its copper port. A wider canopy or taller shaft gives more power.

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21**

## Construire la centrale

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

Pour agrandir la centrale, ajoute des anneaux de capteurs complets et des conduits au-dessus. La turbine s’arrête la nuit et sous un signal de redstone. Les ombres, la pluie et l’orage réduisent la production.

## Power and compatibility

- The turbine supplies energy directly to the copper output face. Push and pull share the same FE budget for the current tick. The turbine neither accepts energy nor saves unused power.
- In default settings the starter layout gives **416 FE/t** in full daylight, with eight exposed collectors and three shaft sections. Each extra collector and each extra shaft adds 32 FE/t before weather and shade. Only complete concentric rings count.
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

## Build and test

Use Java 21. Run `./gradlew build` on Linux or macOS, or `gradlew.bat build` on Windows. The jar is built in `build/libs/`. Run `./gradlew runGameTestServer` to test formation, FE delivery, scaling and shutdown conditions. The production jar excludes the GameTest source set.
