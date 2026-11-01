# SRN showcase for Minecraft 26.2

Permanent artifact: `srn_showcase/`. Copy the directory to the chosen world's `datapacks/` while Minecraft is closed, then open that world with Simple Resource Network installed. Requires Minecraft 26.2, NeoForge 26.2 and the mod on both sides; no extra content mod is required.

The `load` hook force-loads nine overworld chunks and one Nether chunk, waits for chunk generation, checks every cell of the build volumes for air, and builds once. Non-air cells abort the build; all placements additionally use `keep`. The world storage marker `srn_showcase:state built` prevents rebuilding after `/reload` and subsequent world loads. A separate `delivered` marker teleports one player to the entrance once, without changing inventory. This pack does not clear terrain, replace blocks, or change game mode, weather, difficulty or world spawn.

The overworld platform is X16..60, floor Y-56, machines Y-55. The Nether station is X16..24, floor Y200, above the bedrock roof. The entrance has a lectern guide and a chest with a pre-bound wireless terminal, network linker, blank patterns, all five upgrade tiers and spare instances of every mod block. Signs on both sides describe each station. The dimensional sign and Nether return sign provide teleport actions.

The wired network is below the platform. Buses attach at their rear side. The wireless remote branch has no physical connection to the main network; its two transceivers are eight blocks apart. The dimensional pair connects the main network and the Nether barrel. The latter exposes quartz, blaze rods and ender pearls to both stationary and wireless terminals.

Included demonstrations: storage bus priorities and overflow, two locked resource drawers, exact whitelist import, exact blacklist import, tag export with a redstone lever, fuzzy export of a damaged pickaxe, an interface maintaining stock with a real hopper output, coding patterns, 108-slot pattern storage with content on both pages, crafting pipes, two vanilla crafters, two real furnaces, parallel crafting and a queued full 3x3 iron-block recipe. Eight real encoded patterns include recursive crafting ingredients. New orders can be submitted from the grid and inspected/cancelled in the autocraft monitor.

Ten seconds after first construction, `start_jobs` seeds one set of real jobs: 256 oak planks split between two providers, 36 iron ingots and 16 glass processed in furnaces, then four iron blocks queued over both crafting providers. Furnace jobs take several minutes. Jobs use real ingredients and fuel, and return real outputs to the storage network. The initial queue is a demonstration fixture loaded through the mod's documented-on-disk NBT fields; later orders use the normal grid UI. Job initialization has its own persistent marker and is not repeated.

`tick` replenishes FE only at overworld controller (22,-55,22). The controller has a 1,050,000 FE capacity with its installed End upgrade. This is an explicit showcase power source, not a change to mod energy balance or other controllers. Keep the datapack enabled while using this self-powered demonstration.

Useful commands, if command access is available:

- `/function srn_showcase:verify` captures current NBT into storage `srn_showcase:verification` and prints basic energy/drawer counters. It also runs once 30 seconds after construction.
- `/data get storage srn_showcase:verification` inspects that snapshot, including import/export inventories, interface buffer/output, controller jobs, provider queues, encoded patterns, furnace state and both dimensional endpoints.
- `/function srn_showcase:visit` teleports the executing player to the entrance.
- `/function srn_showcase:visit_nether` teleports the executing player to the Nether station.

Validation: generation checks overlapping placements, exact registry/component identifiers against the checked-out mod, item counts and function references. Minecraft 26.2 format 107.1, modern sign/book codecs and inventory `Slot` fields were read from local game/API artifacts. Functional validation in the installed world is still required. The pack intentionally includes no command to clear its marker or rebuild automatically: do not delete `built` in a used world.
