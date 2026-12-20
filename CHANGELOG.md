# Changelog

## 1.5.1

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21**

- Set optional solar output limits by tier with `generation.tierCaps`. They apply to sunlight and backup fuel before production cards and cooling.
- Assembly previews use the same limits as running turbines.
- The global `generation.maximumFePerTick` limit still applies and covers missing tiers. Leaving the list empty preserves existing behaviour.

## 1.5.0

**Minecraft 1.21.1 · NeoForge 21.1 · Java 21**

Hybrid Generator 1.5.0 brings new machine models, automatic water intake upgrades and more control over how generators fit into a modpack.

### Upgrading from 1.4.2

- Install the same JAR on the client and server. The new artwork is included. Disable any old Atelier development resource pack so it cannot override the bundled textures.
- The mod keeps its `solar_chimney` identifier, registry names, recipe paths and default tank sizes. Back up your world before changing structure plans.
- Fusion is optional. It connects adjacent water turbine casings. Individual casings use the same palette without Fusion.

### Water turbines

- Upgrading through the assembly menu moves the existing intake to the new roof with its fluid. Clear the space above it first, then reconnect your pipe at the new height.
- Blocked or protected upgrades leave the old intake, fluid and building materials intact. The shaft and outlet must be clear of liquid blocks.
- Breaking and replacing a filled intake in survival preserves its contents. Empty intakes stack normally.
- Production card changes now affect energy simulations within the same tick. Simulating extraction does not consume fluid.
- Tier definitions refresh after a datapack reload without resetting energy or fluid already used during the tick.

### Solar generators

- Fixed next-stage assembly so the shaft follows the configured tier sequence. Starter mirrors now share a ring to reduce blocked reflections.
- Mirrors and supports open the controller they belong to. When a mirror changes owners, its previous controller stops counting it.
- Improved automated item filtering and the in-menu structure preview. The preview accounts for the roof fan and the space above the tower.

### Heat recovery

- The module slot follows the server's allowed modules, including custom tiers. Heat source hints now work with sources other than furnaces.
- Consuming coolant no longer sends a duplicate block update.

### Models, menus and integrations

- Updated casings, mirrors, rotors, flowing water, the solar roof fan and the heat reclaimer. Adjusted fan textures to avoid mipmap warnings.
- Reworked machine layouts, upgrade card controls, help pages and English and French labels.
- Jade shows production or a relevant machine status. Detailed storage information remains available on demand.
- EMI and JEI solar plans show the shaft sequence and materials. Card recipes reflect configured ingredients and recipe availability.
- Water turbine rendering reuses transformed face normals. Performance varies with the scene. In one 75-machine comparison, average FPS fell from 158 to 141 while 95th-percentile frame time improved from 13.38 to 12.76 ms. Further runs are needed to establish a trend.

### Modpack configuration

- Set `solarCapacityMb`, `hydroCapacityMb` and `heatCapacityMb` under `[tanks]` in `solar_chimney-server.toml`. Each accepts 1 to 1,000,000 mB. Lowering a limit preserves existing contents and pauses filling until there is room.
- Extend or replace the `solar_chimney:hydro_fluids` tag. Water is the default. Fluids cannot mix. Set the consumption rate separately for each tier.
- Define water turbine walls and windows with `layers` in each hydro tier file. Keep the central channel, outlet and rotor positions clear for their intended roles.
- Configure solar base and shaft corners independently with `solarBaseCorners` and `solarShaftCorners`.
- Updated the English and French guides and added a custom water turbine datapack under `examples/hydro-custom`. The legacy brine dynamo and evaporation basin remain registered for existing saves and hidden from normal progression.

### Validation

The release build passed 53 GameTests. A separate server-side check loaded the packaged JAR. A stress test verified energy output from 25 solar generators, 25 water turbines and 25 heat reclaimers at once. A standard dedicated multiplayer server was not tested.
