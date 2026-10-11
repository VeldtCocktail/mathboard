# Architecture (Phase 2)

## Data flow

```
MotionEvent ─▶ CanvasInputHandler ─┬─▶ Viewport.transformBy()   (finger pan / pinch)
                                   ├─▶ LiveStroke               (pen / arrow in progress)
                                   └─▶ StrokeEraser             (erase drag in progress)
                                           │ pen up
                                           ▼
                       onStrokeCompleted(Stroke) / onStrokesErased(ids)
                                           ▼
                BoardSession ─▶ StrokeHistory (strokes + undo/redo)
                      │  onEdited
                      ▼
                AppViewModel ─(debounced / onStop)─▶ BoardStore ─▶ files/boards/<id>.json
```

## Coordinate spaces

- **World**: where strokes are stored. Unbounded floats, so the canvas is effectively infinite.
- **Screen**: pixels of the view. `Viewport.matrix` maps world to screen; its inverse maps
  touch positions back to world.

Panning and zooming only replace the matrix; strokes are never modified.

## Packages

| Package | Contents |
|---|---|
| `canvas` | `Stroke`/`StrokePoint`/`StrokeKind`, `ArrowShape`, `StrokeHistory`, `Viewport`, `LiveStroke`, `CanvasInputHandler`, `GridBackground`, `WhiteboardCanvas` |
| `tools` | `ToolType`, `ToolSettings`, `PenPalette`, `StrokeEraser`, geometry helpers |
| `export` | `BoardDocument`/`BoardInfo`, `BoardJson` (format), `BoardStore` (files) |
| `ui` | `MainActivity`, `AppViewModel`, `BoardSession`, `AppRoot`, `BoardListScreen`, `BoardScreen`, `BoardToolbar`, `ColorControls`, theme |

`canvas` and `tools` depend on each other (the input handler uses tools; the eraser uses
strokes). They are one module, so this is harmless, but keep new code from growing the cycle.

## Input rules

- Real stylus and mouse always use the selected tool. A stylus eraser end always erases.
- Finger behaviour follows `InteractionMode` (`Draw` or `Navigate`), latched at `ACTION_DOWN`.
  Capacitive ball-tip pens report as fingers, so this explicit switch replaces tool-type detection.
- Draw mode: the first pointer draws, extra pointers are ignored. Navigate mode: 1 finger pans,
  2+ pan and pinch-zoom.
- The selected tool is also latched at the start of each stroke.
- Real-stylus palm rejection: a pan in progress is abandoned when the stylus lands, and fingers
  landing within 300 ms after it lifts are ignored for their whole lifetime.

## Tools

- **Pen**: freehand, smoothed with quadratic midpoints.
- **Arrow**: stored as 2 points (straight) or 3 points (start, control, end). In curved mode the
  drag sample furthest from the start-end chord decides the bow (a quadratic bulges half as far as
  its control point, so the control is placed twice that far out). Nearly straight drags (<8% bow)
  stay straight. Drags shorter than two line-widths are discarded as accidental taps.
- **Eraser (stroke-based)**: each touch sample sweeps a segment (previous to current position,
  with a 14 dp radius) against every stroke whose bounds it overlaps; the exact test is
  segment-to-segment distance against the stroke's polyline (shaft and head for arrows). Touched
  strokes are hidden immediately but only removed when the drag ends, so one drag is one undo step.

## Undo / redo

`StrokeHistory` stores edits: *Add(stroke)* and *Remove(strokes with their z-order indices)*. Erasing
and "clear canvas" are Remove edits, so both are undoable and restore strokes to their exact
original stacking position. History is not saved to disk; it starts empty when a board is opened.

## Persistence

Plain JSON files, one per board (see [FILE_FORMAT.md](FILE_FORMAT.md)).

**Why files and not Room?** A board is always loaded and saved as a whole document; nothing ever
queries across strokes. Room would add a schema, migrations, a code generator (KSP) and a
dependency to turn one object into thousands of rows that are immediately reassembled into one
object. One file per board is simpler, has no dependencies (`org.json` ships with Android),
atomic saves are easy, and the file is the same shape a future export or share feature wants.
Room becomes worthwhile if boards ever need to be searched, synced, or edited incrementally.

**When saves happen:** 800 ms after the last edit (so a burst of strokes is one write), when the
app goes to the background (`MainActivity.onStop`), and when you leave a board. Pan/zoom alone is
saved at the next of those. All disk I/O runs on one background thread, in order. If a save
fails, "Not saved" appears in the top bar and the next trigger retries.

## Known limitations

- Hover events are not delivered by `pointerInteropFilter`, so palm rejection is time-based.
- In Draw mode a resting palm that lands first will draw; there is no palm heuristic for ball-tip pens yet.
- The live stroke path is rebuilt per sample; make it incremental if very long strokes lag.
- Starting a pan at the very screen edge can trigger the system back gesture.
- Undo history and toolbar selection are not saved; strokes, name and view are.
- Saving rewrites the whole board file; very large boards (tens of MB) would want incremental saving.
- The project has not been compiled by its author; report any build errors.
