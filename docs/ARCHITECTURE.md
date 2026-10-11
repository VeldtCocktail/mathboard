# Architecture (Phase 1)

## Data flow

```
MotionEvent ─▶ CanvasInputHandler ─┬─▶ Viewport.transformBy()   (finger pan / pinch)
                                   └─▶ LiveStroke               (stylus, in progress)
                                           │ pen up
                                           ▼
                                  onStrokeCompleted(Stroke)
                                           ▼
                           BoardViewModel ─▶ StrokeHistory (undo/redo)
                                           ▼
                                  BoardState ─▶ WhiteboardCanvas draws
```

## Coordinate spaces

- **World**: where strokes are stored. Unbounded floats, so the canvas is effectively infinite.
- **Screen**: pixels of the view. `Viewport.matrix` maps world to screen; its inverse maps
  touch positions back to world.

Panning and zooming only replace the matrix; strokes are never modified.

## Key components (`canvas`)

| File | Role |
|---|---|
| `Stroke.kt` | Immutable `Stroke` and `StrokePoint`. Caches smoothed `Path` and bounds. |
| `StrokePath.kt` | Quadratic-midpoint smoothing shared by committed and live strokes. |
| `StrokeHistory.kt` | Pure-Kotlin undo/redo stacks (unit tested). |
| `Viewport.kt` | The camera: matrix, inverse, zoom clamping, one-step pan+zoom. |
| `LiveStroke.kt` | In-progress stroke; triggers redraws only, never recomposition. |
| `CanvasInputHandler.kt` | Tool-type routing, palm rejection, pan/zoom maths. |
| `GridBackground.kt` | World-space grid with zoom-adaptive spacing. |
| `WhiteboardCanvas.kt` | The composable: input hookup and all drawing. |

## Input rules

- Real stylus and mouse always draw. Finger behaviour follows `InteractionMode`
  (`Draw` or `Navigate`), latched at `ACTION_DOWN`. Capacitive ball-tip pens report as
  fingers, so this explicit switch replaces tool-type detection for them.
- Draw mode: the first pointer draws, extra pointers are ignored. Navigate mode: 1 finger pans,
  2+ pan and pinch-zoom. Eraser and unknown tool types are ignored for now.
- Real-stylus palm rejection: a pan in progress is abandoned when the stylus lands, and fingers
  landing within 300 ms after it lifts are ignored for their whole lifetime.
- Unbuffered dispatch is requested on `ACTION_DOWN`, as the API requires, and lasts for the gesture.

## Design decisions

- **Pen width** is constant on screen at draw time and stored in world units, so old strokes
  grow when you zoom in, like marks on paper.
- **Redraw, not recompose:** the viewport matrix and live stroke are snapshot state read only
  in the draw scope, so writing never recomposes the UI.
- **View culling:** strokes whose cached bounds miss the visible world rect are skipped.
- **ViewModel state** is Compose `mutableStateOf` so committing a stroke and clearing the
  live stroke land in the same frame.

## Known limitations

- In Draw mode a resting palm that lands first will draw; there is no palm heuristic for ball-tip pens yet.
- Hover events are not delivered by `pointerInteropFilter`, so palm rejection is time-based.
- The live stroke path is rebuilt per sample; make it incremental if very long strokes lag.
- Starting a pan at the very screen edge can trigger the system back gesture.
- Nothing is persisted; strokes are lost on process death.
- The project has not been compiled or run by the author of this scaffold; see the README
  and report any build errors.
