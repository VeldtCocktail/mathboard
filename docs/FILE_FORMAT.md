# Board file format (version 1)

One board = one UTF-8 file `<id>.json` containing a single JSON object. It is laid out so the
**first line holds all metadata** (it ends with a comma) and strokes start on the second line.
The board list reads only the first line of each file, so it stays fast with big boards.

```json
{"format":"mathboard","version":1,"id":"6f1c…","name":"Calculus notes","createdAt":1700000000000,"modifiedAt":1700000500000,"view":[1.5,-120.5,64.0],"strokeCount":2,
"strokes":[
{"id":"…","kind":"freehand","color":-2937041,"width":3.0,"t0":123456,"pts":[10.5,20.25,0,0.5, 11.5,21.75,16,0.75]},
{"id":"…","kind":"arrow","color":-16777216,"width":2.5,"t0":124000,"pts":[0,0,0,1, 50,-40,25,1, 100,0,50,1]}
]}
```

| Field | Meaning |
|---|---|
| `format`, `version` | Must be `"mathboard"` and a version the app knows. Newer versions are refused. |
| `id` | UUID; also the file name. |
| `createdAt`, `modifiedAt` | Epoch milliseconds. `modifiedAt` changes on edits, not on panning. |
| `view` | `[scale, translateX, translateY]`: the camera, so a board reopens where you left it. |
| `strokeCount` | Number of strokes (for the list). |

**Strokes** are in *world coordinates* (the infinite canvas space), in z-order (last is on top).

| Field | Meaning |
|---|---|
| `id` | UUID. |
| `kind` | `"freehand"` or `"arrow"`. Unknown kinds are skipped when loading, as is any
  individual stroke that is malformed (missing fields, non-finite numbers, non-positive
  width, blank or duplicate id) — one bad stroke never loses the whole board. |
| `color` | Signed 32-bit ARGB integer. |
| `width` | Line width in world units. |
| `t0` | Timestamp of the first point (device uptime ms). |
| `pts` | Flat array of 4-number groups `x, y, dt, pressure`. `dt` is ms since `t0`. |

For `"arrow"`, there are 2 points (start, end) or 3 points (start, **control**, end). With 3
points the shaft is a quadratic Bézier. The arrowhead is derived from the end and the width.

Numbers are rounded to 0.01 world units (coordinates) and 0.001 (pressure, width).

## Saving

Saves are atomic: the app writes `<id>.json.tmp`, flushes it to disk, then renames it over
`<id>.json`. A crash mid-save leaves the previous file untouched.
