# Moving Unfurl onto the Chysalis add-on API

**Done in Unfurl 0.2.0** (needs Chysalis >= 0.3.1). This file stays as the map of which API call replaced which internal one.

Chysalis 0.3.0 has a public, versioned API (`ChysalisApi.VERSION == 1`; full reference: `docs/API.md` in the
Chysalis repo). It replaces `UnfurlBridge` and every other call into Chysalis internals. Chysalis 0.3.0 still
contains the old internals, so Unfurl 0.1.0 keeps working until this migration is done; after it, renames
inside Chysalis can no longer break Unfurl.

## 1. Build setup

- Put `chysalis-0.3.0.jar` (release asset) into `libs/`, set `chysalis_version=0.3.0` in `gradle.properties`.
  `fabric.mod.json` already reads `"chysalis": ">=${chysalis}"`.
- Optional guard in `Unfurl#onInitialize`: `if (ChysalisApi.VERSION < 1) throw ...` (only matters once a later
  API level is required).

## 2. Delete `src/client/java/dev/chysalis/client/render/UnfurlBridge.java`

It is a class in Chysalis' package shipped in Unfurl's jar. Remove it, together with the
`dev/chysalis/client/render` folder.

| Old (internal) | New (API) |
|---|---|
| `UnfurlBridge.emitGrid(grid, emitter, view, pos, cull)` (PieceModel) | `ChysalisRender.emitBlock(grid, emitter, view, pos, cull)` |
| `UnfurlBridge.Box` | `ChysalisRender.Box` (same fields) |
| `UnfurlBridge.outline(tl, boxes, t)` | `ChysalisRender.outline(view, boxes, t)` -> `ChysalisRender.Mesh` |
| `UnfurlBridge.draw(collector, ps, cam, x, y, z, groups, light)` | `ChysalisRender.submitAt(mesh, collector, ps, cam, x, y, z, light)` |
| `ClientCompat.tintGetter(level)` | `ChysalisRender.view(level)` |
| `ClientCompat.openScreen(s)` | `Minecraft.getInstance().gui.setScreen(s)` (what ClientCompat does on 26.3) |
| `UiDraw.*` (BenchScreen) | copy Chysalis' `UiDraw` (45 lines of 26.3 GUI glue) into `dev.chysalis.unfurl.client`; it is not API |
| `ChiselRules.isChiseled(st)` (FrameStatus) | `ChysalisApi.isChiseled(st)` |
| `ChiselRules.whyNot(level, pos, st, true)` (FrameStatus, BenchOps) | `ChysalisApi.whyNotChiselable(level, pos, st, true)` |
| `ChiselRules.runAs(player, pos, r)` (UnfurlNetworking) | `ChysalisApi.runGuarded(player, pos, r)` |
| `ChiselOps.read(level, pos, true)` (BenchOps) | `ChysalisApi.readBits(level, pos, true)` |
| `ChiselOps.write(level, pos, grid)` (SmokeTest, game test) | `ChysalisApi.writeBits(level, pos, grid)` (copies the grid) |
| `instanceof ChiseledBlockEntity be` -> `be.gridView().dominantMaterial()` (BenchScreen) | `ChysalisApi.mainMaterial(level, p)` |
| `ChiselCodecs.GRID` (Design codec) | `ChysalisApi.GRID_CODEC` (same format, saved designs keep loading) |
| `ServerCompat.actionBar / dropAt` (BenchOps) | small private helpers in BenchOps (plain vanilla code) |

`VoxelGrid` / `Voxels` stay as they are (they are part of the API).

PieceModel after the change:

```java
Object data = blockView.getBlockEntityRenderData(pos);
if (data instanceof VoxelGrid<?> g) {
    ChysalisRender.emitBlock((VoxelGrid<BlockState>) g, emitter, blockView, pos, cullTest::test);
}
```

FrameOverlay: build the outline mesh only when the frame's colours change (keep the last `List<Box>` and its
`Mesh` per bench) instead of every frame, then `ChysalisRender.submitAt(...)`.

Check afterwards: `grep -rn "dev\.chysalis\.\(client\|logic\|block\|item\|registry\)" src` must find nothing.

## 3. 3D item icons for design items (was on the wish list)

Client init:

```java
ChysalisRender.registerItemPreview(Unfurl.id("design"), new ChysalisRender.ItemPreview() {
    @Override public Object key(ItemStack stack) {
        return stack.get(UnfurlComponents.DESIGN);          // Design is a record with value equals
    }
    @Override public List<ChysalisRender.Cell> cells(Object key) {
        Design d = (Design) key;
        List<ChysalisRender.Cell> out = new ArrayList<>();
        for (int i = 0; i < d.kind().width; i++)
            for (int j = 0; j < d.kind().height; j++)
                for (int k = 0; k < d.kind().depth; k++) {
                    VoxelGrid<BlockState> g = d.cell(i, j, k);
                    // design space -> world, viewed as if built facing north (right = east, away = north)
                    VoxelGrid<BlockState> w = VoxelGrid.of(g.palette(), Orient.toWorld(g.raw(), Orient.NORTH));
                    out.add(new ChysalisRender.Cell(w, i, j, -k));
                }
        return out;
    }
});
```

`assets/unfurl/items/chiseled_door.json` (same for trapdoor and bed; `on_false` keeps today's flat icon for
stacks without a design):

```json
{
  "model": {
    "type": "minecraft:condition",
    "property": "minecraft:has_component",
    "component": "unfurl:design",
    "on_false": { "type": "minecraft:model", "model": "unfurl:item/chiseled_door" },
    "on_true": {
      "type": "minecraft:select",
      "property": "minecraft:display_context",
      "cases": [{
        "when": "gui",
        "model": { "type": "chysalis:preview", "model": {
          "type": "minecraft:special", "base": "chysalis:item/preview_gui",
          "model": { "type": "chysalis:addon", "source": "unfurl:design", "gui": true } } }
      }],
      "fallback": { "type": "minecraft:special", "base": "chysalis:item/preview_block",
                    "model": { "type": "chysalis:addon", "source": "unfurl:design" } }
    }
  }
}
```

The icons follow Chysalis' Mod Menu setting (rotating / still / flat) and are scaled to fit (a door is two
blocks tall).
