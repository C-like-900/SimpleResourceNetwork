# Endgame exhibition

The exhibition reuses the old 45×45 showcase: X/Z 16…60, floor Y−56. It has open walkways,
color-coded work zones and large `text_display` billboards. Blue resource cables run on exposed
Y−51 gantries and visible drops. Orange and green lines remain visible beside their machines.
No cable is beneath the solid floor. The existing player entrance at 47,−55,21 remains clear.

From the central cross aisle, the northern court contains the fully developed controller,
storage grid, pattern editor and job terminal. The northwest zone demonstrates storage,
and the northeast zone demonstrates item transfer and the wireless kit. The southern zones
contain autocrafting, matter production and green distributed processing. Recovery barrels
are along the southern edge.

The four monitor panels use all four shipped presets: status, inventory, jobs and energy.
Their settings are applied to complete merged panel anchors.

## Try the circuits

- Open the grid and its three prepared categories: materials, construction and SRN.
- Compare the drawers with storage buses against the drawer containing 777 emeralds and
  the bulk storage containing 333 lapis. All receive capacity development through their blue
  connection. Only the banks with a storage bus expose their contents to the grid.
- The import barrel starts with iron and dirt. Its whitelist and powered lever permit iron
  to enter the network while dirt stays in the barrel. The export barrel receives planks
  when its nearby lever is enabled.
- Open the interface to see maintained buffers of 32 iron, 16 redstone and 16 oak logs.
  Taking items from these buffers allows the working interface to replenish them.
- Open the orange pattern library. It has real patterns on all four pages. Its upgraded relay
  shares patterns with two receivers. Elevated furnaces and their bottom import buses expose
  every part of the processing route.
- The local crafting provider faces a real vanilla crafter with an output barrel. Orange
  furnace providers collect their own results to credit their jobs; bottom import buses are
  filtered backup collectors gated off during automatic crafting.
- The green library has six ordinary crafter providers attached to three real vanilla furnaces.
  Each machine receives input from above and returns output through a second provider below.
  Recipes address the actual provider rows and produce gold, glass and stone. Ars Nouveau is unnecessary.
- The diamond synthesizer has completed research and draws real FE. The condenser begins
  32 credits short of its actual configured threshold; netherrack feeds its input and an import
  bus collects antimatter. Creative sources power adjacent real receivers without an NBT refill loop.
  A dedicated locked diamond drawer provides enough developed capacity to keep synthesis running
  through the offline validation window.
- The separate elevated condenser at 40,−53,52 starts with seven finished antimatter items and
  a credit remainder of 19. Its bottom bus takes only output. Validation requires all seven
  items to pass through while the saved credit stays exactly 19.
- The blue relay has three peers: two isolated local stocks and one Nether stock. Orange,
  green and resource channels have independent relay circuits. Every relay has eight-link capacity.
- Take the fully upgraded, already bound wireless controller and guide book from the kit barrel at 51,−55,30.
  Its three prepared quantum rules maintain iron in the first hotbar slot, keep cobblestone
  in the second, and deposit dirt from the third. Quantum starts disabled; enable it in the
  item when ready. Its controller tab accesses the network controller. Relay and matter
  development is bought in that controller. The builder does not change your inventory.

## Build and validation contract

`src/demo/java/io/github/c_like_900/srndemo/EndgameShowcaseBuilder.java` is development-only code.
Run it on the server thread of a separate world copy, with the old `srn_showcase` datapack disabled.
Never use it against an open Prism world. The owning deployment procedure must first make a
complete backup and retire the legacy scheduled functions and its old forced-chunk tickets.

1. `build(server)` archives every old block entity before removing any block. The packed items
   retain inventories and persistent progress; modern state components are included explicitly.
   They go into disconnected recovery barrels at X20…54 step 2, Y−55, Z59. Removal skips block entity
   side effects, avoiding a second set of inventory drops. The original raw block entity tags are
   also persisted in `srn-endgame-original-blocks.snbt` inside the copy.
2. Allow at least 120 ordinary server ticks with the exhibition chunks ticking, then call
   `startDemonstrations(server)` once. It submits real finite crafting and processing jobs.
3. After at least 900 ordinary machine ticks, call `verify(server)`. Its readable report checks controller
   development, physical cable placement, network/relay topology, native storage exposure,
   actual import results, maintained buffers, the researched powered synthesizer, saved billboard
   transformation scales and real crafting, furnace, green-processing and antimatter output counts.
4. Save, restart the copy and call `verify(server)` again to check persisted topology.

The builder itself adds no permanent chunk tickets. The deployment retains exactly one
demonstration ticket: Nether chunk (1,1), covering the remote stock at 20,201,20. This keeps
the cross-dimensional circuit live while the player visits the base. The nine old overworld
tickets are retired after offline validation; normal player chunk loading powers that part
of the exhibit.

The builder refuses a second build when `srn-endgame-built.txt` already exists. Rebuild from
the original world copy instead of archiving newly generated fixtures again. The standalone
manifest records all intended bounds and circuits. Runtime evidence is the generated report,
not a statement in this README. First-person rendering, billboard legibility and player-driven
terminal/quantum interactions still need an actual client check.
