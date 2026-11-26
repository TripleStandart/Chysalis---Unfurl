# Chysalis - Unfurl

*Chiseled pieces that work.* An add-on for [Chysalis](https://github.com/TripleStandart/Chysalis) (Minecraft 26.3, Fabric Loader 0.20.1): build a door, trapdoor or bed out of chiseled blocks and use it like the real thing.

## Download

Jars are on the [Releases page](https://github.com/TripleStandart/Chysalis---Unfurl/releases). Put the jar in `mods` together with **Chysalis 0.3.1 or newer** (0.3.3 recommended) and Fabric API.

**Making a release:** raise `mod_version` in `gradle.properties` and push to `main`. GitHub Actions builds, runs the tests and the server smoke test, and publishes `v<mod_version>`.

## How to use it

1. **Craft a Joinery Bench:** a Chysalis chisel above a crafting table, with planks on both sides (`. C . / P T P`).
2. **Place it and right-click it.** Choose what to build: door, trapdoor, bed, fence gate, button, lever, pressure plate, ladder, window (2 wide) or sliding door (2 x 2). The build frame sits on top of the bench and is outlined in the world (white = empty, green = usable, red = can't be used).
3. **Build the piece life-size inside the frame** with the normal Chysalis tools. Every cell needs some bits.
4. **Press Craft.** The frame's blocks become one item, e.g. *Chiseled Door (Oak Planks)*. Placed, it behaves like the vanilla piece (redstone, villagers, sleeping...); mined, it gives the item back.

### Animations

The bench's physical controls draw an animation: the front sliders set the number of **states** (closed, open, and up to six in between) and the **frames between** two states; the side slider scrubs, PREV / NEXT step between states, and **TWEEN** fills the in-between frames automatically. Each state is a full set of bits, but an animation only costs the most bits any frame uses.

### Motion (0.6)

The bench screen's **Motion** row decides how crafted pieces move:

* **Smooth** (default): every cluster of bits that keeps its shape between two states (a leaf, a sash, a handle, a lever arm) moves continuously: it turns about its pivot and slides, instead of hopping voxel by voxel. Details attached to a moving part follow it. Bits that change shape morph in a few steps. You only need to build the states; frames between are not used.
* **Frames**: plays the drawn / tweened frames one after another (how 0.5 animations moved, and still the way for hand-drawn effects).
* **Easing**: linear, sine, quad, cubic, quart, expo, circ, back, elastic, bounce, with **In** and **Out** switches (both = in-out, one = only that end, neither = linear). The small plot shows the curve; back, elastic and bounce overshoot (a door can swing a little past open and settle).
* **Time**: auto, or 0.15 s to 3 s.

Still doors and trapdoors use the easing and time for their swing too. The creative tab has an animated door and a sliding hatch to try.

### Windows and sliding doors (0.7)

Two blocks wide (window) or two by two (sliding door), facing you. Right-click or redstone opens all parts; breaking one part breaks the piece. Built as one look, the open look is made for you: the left half slides one block over, set back by its own thickness so it passes behind the right half. For anything else (sliding up, folding, both halves apart), build the open look as a second state. The halves are separate bodies even when they touch and share a material, so they glide instead of morphing.

## Why "build in the world" instead of an editor inside the bench

Chiseling needs a 3D camera, so the options were a voxel editor screen, a free camera around the bench, shrinking the player into the bench, or building life-size next to it. Building life-size in a frame won for now:

* every Chysalis tool works unchanged, with the real camera, reach checks and multiplayer protection (a free camera would break the server's reach checks; a separate editor would duplicate Chysalis);
* it scales to big pieces (a 2 x 3 door frame is just a bigger frame);
* multi-state pieces fit naturally: build state 1, capture it, rebuild, capture state 2 (see roadmap).

The bench screen can still grow a small 3D preview (turntable of the captured states) later; an in-bench editor stays possible if building life-size turns out to be awkward for large pieces.

## Roadmap

Done: bench and frame (0.1), door, trapdoor, bed, Chysalis API, 3D item icons (0.2), handles and hinges (0.3), animation bench, bit economy (0.4), fence gate, button, lever, pressure plate, ladder, tweening (0.5), smooth motion with easing (0.6), window and sliding door (0.7).

Next, in order:
1. A **motion preview** on the bench (play the motion above the frame before crafting, to try easings).
2. **Big doors and gates** (frame size chosen on the bench, up to about 4 x 4; the swing is checked for room). The multi-block panel block and the smooth motion already handle pieces of several blocks.
3. **Seats** (sitting spots on any piece), **double beds** (one sleeping spot per head cell).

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
