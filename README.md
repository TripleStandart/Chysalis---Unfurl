# Chysalis - Unfurl

*Chiseled pieces that work.* An add-on for [Chysalis](https://github.com/TripleStandart/Chysalis) (Minecraft 26.3, Fabric Loader 0.20.1): build a door, trapdoor or bed out of chiseled blocks and use it like the real thing.

## Download

Jars are on the [Releases page](https://github.com/TripleStandart/Chysalis---Unfurl/releases). Put the jar in `mods` together with **Chysalis 0.3.1 or newer** (0.3.3 recommended) and Fabric API.

**Making a release:** raise `mod_version` in `gradle.properties` and push to `main`. GitHub Actions builds, runs the tests and the server smoke test, and publishes `v<mod_version>`.

## How to use it (0.1.0)

1. **Craft a Joinery Bench:** a Chysalis chisel above a crafting table, with planks on both sides (`. C . / P T P`).
2. **Place it and right-click it.** Choose **Door**, **Trapdoor** or **Bed**. The bench faces you; its build frame sits on top of it and is outlined in the world:
   white = empty cell, green = usable, red = a block that can't go into a design.
3. **Build the piece life-size inside the frame** with the normal Chysalis tools (chisel, bits, bag, stamp, blueprint...). A cell can hold a chiseled block, a plain block (full, slab, stair) or air, but every cell needs some bits.
4. **Press Craft.** The frame's blocks are used up and you get e.g. *Chiseled Door (Oak Planks)*. Place it and it behaves like the vanilla piece; mine it and you get the item back.

| Piece | Frame | How to build it | In the world |
|---|---|---|---|
| Door | 1 wide, 2 high | The front faces you, the hinge is on your left. | Vanilla door behaviour: hinge side from neighbours (right hinge = mirrored design), opens by hand and redstone, villagers use it, zombies can break it. Opening turns the voxels a quarter turn, like vanilla's open shape. |
| Trapdoor | 1 x 1 | Lying closed; the hinge is the far edge. | Vanilla trapdoor placement (top / bottom half, against walls), opens by hand and redstone; open = swung up against the hinge side. Upper-half trapdoors are the design upside down. |
| Bed | 1 wide, 2 deep | Foot nearest you, head behind it. | A real bed: sleeping, respawn point, skipping the night, explodes in the Nether. |

Shapes are exact: collision and outline follow the voxels in every state. Textures are seamless, rendered through Chysalis' own mesher, baked into the chunk mesh (no per-frame cost).
The creative tab has a sample door, trapdoor and bed to try right away.

## Why "build in the world" instead of an editor inside the bench

Chiseling needs a 3D camera, so the options were a voxel editor screen, a free camera around the bench, shrinking the player into the bench, or building life-size next to it. Building life-size in a frame won for now:

* every Chysalis tool works unchanged, with the real camera, reach checks and multiplayer protection (a free camera would break the server's reach checks; a separate editor would duplicate Chysalis);
* it scales to big pieces (a 2 x 3 door frame is just a bigger frame);
* multi-state pieces fit naturally: build state 1, capture it, rebuild, capture state 2 (see roadmap).

The bench screen can still grow a small 3D preview (turntable of the captured states) later; an in-bench editor stays possible if building life-size turns out to be awkward for large pieces.

## Roadmap

Planned order; each step keeps the previous ones working.

1. **Done (0.1):** bench + frame, door, trapdoor, bed.
2. **Multi-state pieces** (the core of everything below): the bench stores a list of captured states; right-click a placed piece to step to the next state (or play the frames in between as an animation). Each state is a complete set of bits, so the frames weigh about the same. Bench screen: state list, "capture as state N", "load state N back into the frame" (to tweak a copy for the next frame; paid in bits).
   Data model: one design = kind + footprint + list of states, each state = cell offset -> voxel grid. Cells may appear and disappear between states (a sliding window occupies other cells than a closed one); toggling checks that the new cells are free and refuses with a message otherwise.
3. **Big doors and gates:** frame size chosen in the bench (e.g. 2 x 3, with a sensible cap such as 4 x 4 to bound the sweep area); the opening state is either derived (swing around the hinge column, checked for room) or built explicitly as state 2.
4. **Sliding trapdoors / windows:** a state that moves sideways instead of swinging; just a multi-state piece whose states occupy different cells.
5. **Seats:** mark a sitting spot (the bench screen picks the voxel surface); right-click to sit (invisible seat entity), several spots per piece for benches and sofas.
6. **Beds with several sleeping slots** (double beds): one sleeping spot per head cell.
7. **Custom ladders:** a climbable piece (each cell climbable like a ladder, optionally one-sided).

More ideas that fit the same machinery: chiseled **fence gates**, **buttons / levers / pressure plates** (a pressed state), **chests and barrels** with a chiseled look (storage block entity under the design), **lamps** that switch between a lit and unlit state with light emission, **item frames / shelves** (display spots), **signs** with a chiseled board, and **drawbridges / hatches** driven by redstone with animation.

Unfurl only talks to Chysalis through its public add-on API (`dev.chysalis.api`, see `docs/CHYSALIS_API.md`), so Chysalis can change its internals without breaking Unfurl.

## How it works

* `design/` — `Design` (kind + one voxel grid per frame cell, canonical orientation), `Orient` (canonical <-> world rotations, unit-tested).
* `block/` — `ChiseledDoorBlock` / `ChiseledTrapdoorBlock` / `ChiseledBedBlock` extend vanilla's `DoorBlock` / `TrapDoorBlock` / `BedBlock`, so vanilla keeps doing everything a door, trapdoor or bed does (vanilla often checks by class). Each part's `PieceBlockEntity` holds the whole design and derives its own voxels from the block state (facing, hinge, half, open), cached per state.
* `JoineryBenchBlock` + `BenchFrame` + `net/BenchOps` — frame layout and capture (reuses Chysalis' `ChiselOps.read`, so every block Chysalis accepts is accepted here).
* Client — `PieceRenderer` (block entity renderer) draws each part from meshes built once per block state with `ChysalisRender.mesh` and animates opening / closing about the hinge; `FrameOverlay` draws the frame outline (`ChysalisRender.outline`, cached per bench); `DesignPreview` gives design items 3D icons (`ChysalisRender.registerItemPreview`); `BenchScreen` (own `UiDraw`).

## Building

Needs **JDK 25**. Chysalis isn't on a Maven repository, so its release jar sits in `libs/` (`chysalis_version` in `gradle.properties`).

```
./gradlew build        # jar in build/libs/, runs the unit tests
./gradlew runClient    # dev client (Chysalis is loaded from libs/)
UNFURL_SMOKETEST=1 ./gradlew runServer   # server smoke test, as in CI
```

## License

MIT.
