# Architecture (Phase 3b)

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
| `export` | `BoardDocument`/`BoardInfo`, `BoardJson` (format), `BoardStore` (files), `BoardImageRenderer` (PNG), `BoardPdfRenderer` (vector PDF), `LatexExport` (.tex/TikZ), pure planning/geometry (`PdfExportPlan`, `ExportGeometry`, `StrokeSimplify`, `ExportFormat`), `ImageSaver` (gallery), `ExportFiles` (Downloads/share), `ExportNames` |
| `ui` | `MainActivity`, `AppViewModel`, `BoardSession`, `ExportController`, `AppRoot`, `BoardListScreen`, `BoardScreen`, `BoardToolbar`, `ColorControls`, `ExportDialog`, theme |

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

## Export

Full details in [EXPORT.md](EXPORT.md). In short:

```
BoardScreen ─ Export dialog ─▶ ExportController ─┬─▶ BoardImageRenderer.render()  (PNG)
                                                  ├─▶ BoardPdfRenderer.render()    (vector PDF)
                                                  └─▶ LatexExport.generate()       (.tex/TikZ)
                                      │  bytes / bitmap        (Dispatchers.Default)
                                      ▼
                          ImageSaver.saveToGallery()      (PNG, MediaStore Pictures)
                          ExportFiles.saveToDownloads()   (PDF/LaTeX, MediaStore Downloads)
                          ExportFiles.writeToCache() ─▶ share sheet (FileProvider)
```

- **Full bounds:** every format exports the union of all strokes' bounds (which include half
  the line width and the arrowhead) plus a 24-unit margin. What is on screen is irrelevant.
- **Pure logic first:** page layout/tiling (`PdfExportPlanner`), TikZ generation and LaTeX
  escaping (`LatexExport`), stroke simplification (`StrokeSimplify`, Ramer–Douglas–Peucker)
  and the shared geometry (`ExportGeometry`) have no Android/Compose dependencies and are
  unit-tested on the JVM. `StrokeExportAdapter` converts board strokes to that pure shape;
  only the final drawing/file work touches Android (`BoardPdfRenderer`, `ExportFiles`).
- **PNG:** as before — same stroke geometry as the screen (`addSmoothedStroke` / `addArrow`,
  own paths because a stroke's cached `Path` belongs to the UI thread), white/transparent
  background, size clamped to 1024–8192 px on the long side and 16 MP.
- **PDF:** vector paths via `PdfDocument`, A4 portrait/landscape (fewer pages wins),
  title/date header and page-number footer on every page. A board that fits one page at the
  natural 0.5 pt/world-unit scale is enlarged to fill it (capped at 2 pt/unit, centred);
  a bigger board is tiled over pages at the natural scale (strokes clipped at page edges,
  so pages join up), capped at 64 pages with scale-down beyond that.
- **LaTeX:** a compilable article + geometry + TikZ document; the board is scaled into a
  17 × 21.5 cm picture (y-axis flipped for TikZ), one `\draw` per stroke, colours/widths/
  opacity preserved, arrows with heads, optional world-aligned grid. Freehand points are
  simplified so the file stays small. Title/date are LaTeX-escaped. Handwriting is not
  recognised — there are no text elements in the model, so ink stays ink.
- **Saving:** PNG to the gallery (Pictures/MathBoard), PDF/LaTeX to Downloads/MathBoard,
  both via MediaStore on Android 10+ with `IS_PENDING` and no permission. Android 8-9 needs
  `WRITE_EXTERNAL_STORAGE` (declared with `maxSdkVersion="28"`, requested only when saving)
  and writes a plain file. A failed MediaStore write deletes its row.
- **Share:** the file is written to `cache/exports/` and exposed through a `FileProvider`
  (`res/xml/file_paths.xml` limits it to that folder) with the format's MIME type
  (`image/png`, `application/pdf`, `text/x-tex`). Files older than a day are removed, and
  same-second exports are uniquified rather than overwritten.
- **Snapshot:** the stroke list is immutable, so drawing while an export runs can't change
  the result. `ExportController` lives in `AppViewModel`, so leaving the board doesn't
  cancel an export. A progress spinner shows while it works; one export runs at a time.

## Known limitations

- Hover events are not delivered by `pointerInteropFilter`, so palm rejection is time-based.
- In Draw mode a resting palm that lands first will draw until a real stylus lands, at which
  point the finger stroke is discarded and the stylus takes over. There is no palm heuristic
  for ball-tip pens yet.
- The live stroke path is rebuilt per sample; make it incremental if very long strokes lag.
- Starting a pan at the very screen edge can trigger the system back gesture.
- Undo history and toolbar selection are not saved; strokes, name and view are.
- Exported images/PDFs contain strokes only (no grid; LaTeX has an optional grid). Export sizing is automatic; there is no resolution/page-size picker yet.
- LaTeX export keeps handwriting as TikZ ink; it does not recognise maths or text. Characters pdfLaTeX cannot typeset in a board name become `?` in the .tex title.
- On Android 8-9 the gallery image lands in Pictures rather than a MathBoard subfolder (documents still go to Downloads/MathBoard).
- Saving rewrites the whole board file; very large boards (tens of MB) would want incremental saving.
- The UI follows the gui-design design tokens (dark default, light variant, one accent,
  14/9/7 dp radii, outline icons) mapped onto Material3 in `ui/theme/Theme.kt`. The canvas
  paper stays light in both themes because existing boards are mostly black ink.
