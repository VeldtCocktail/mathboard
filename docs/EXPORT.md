# Export

**More (⋮) → Export…** exports the whole board (every stroke, not just what is
on screen) in one of five formats, then either saves it or shares it through
the Android share sheet. File names are `<board name>-<yyyyMMdd-HHmmss>.<ext>`
(board name sanitised by `ExportNames`).

| Format | MIME type | Save destination | Share |
|---|---|---|---|
| PDF — recognised text | `application/pdf` | Downloads/MathBoard | cache file + FileProvider |
| LaTeX — recognised text | `text/x-tex` | Downloads/MathBoard | cache file + FileProvider |
| PNG image | `image/png` | Gallery: Pictures/MathBoard (Android 10+) | cache file + FileProvider |
| PDF — drawing (strokes) | `application/pdf` | Downloads/MathBoard | cache file + FileProvider |
| LaTeX — drawing | `text/x-tex` | Downloads/MathBoard | cache file + FileProvider |

On Android 10+ saving needs no permission (MediaStore, `IS_PENDING` until the
file is fully written). On Android 8–9 the app asks for
`WRITE_EXTERNAL_STORAGE` first; a PNG then lands in the root of Pictures, a
document in Downloads/MathBoard. Sharing never needs a permission. One export
runs at a time; the stroke list is an immutable snapshot, so drawing during an
export does not affect it.

The board file format is unchanged by export — see
[FILE_FORMAT.md](FILE_FORMAT.md). The board model has no text elements
(strokes only); the two *recognised text* formats run handwriting recognition
over the strokes at export time, the drawing formats keep the ink as drawn.

## Recognised text (PDF / LaTeX)

On-device ML Kit Digital Ink Recognition (`recognition/InkRecognizer.kt`,
French `fr-FR` by default, English `en-US` optional). Freehand strokes are
grouped into lines by vertical overlap (`recognition/LineGrouping.kt`,
unit-tested; arrow strokes are skipped), each line is recognised with a
writing area and the previous line as pre-context, and paragraph breaks come
from large vertical gaps. The recognised text opens in an **editable preview**
so mistakes can be corrected before anything is written.

The language model (~20 MB per language) is downloaded once via
`RemoteModelManager` — that first download needs network (hence the
`INTERNET` permission); afterwards recognition is fully offline. If the
model cannot be downloaded, the export fails with a clear message and the
drawing formats remain available.

- **Text PDF** (`export/TextPdfRenderer.kt`): typeset A4 with real,
  selectable text (`Canvas.drawText`, wrapped/paginated by the pure
  `export/TextLayout.kt`), title/date header, page footer.
- **Text LaTeX** (`export/TextLatexExport.kt`): article + babel + amsmath;
  prose is escaped, equation-looking lines become `\[ … \]` with
  conversions (`x^2`→`x^{2}`, `sqrt(2)`→`\sqrt{2}`, `1/2`→`\frac{1}{2}`,
  `<=`/`>=`/`!=`, Greek words, `*`→`\cdot`). It is a heuristic, not a maths
  parser: complex notation (fractions drawn with a bar, matrices, integrals
  with limits) will need manual fixing in the preview or the .tex.

## PNG

Unchanged from Phase 3: full-bounds raster, white or transparent background,
1 world unit = 1 px, scaled up to a 1024 px long side for small boards and
down to at most 8192 px / 16 MP for huge ones. The dialog shows the final size.

## PDF

Vector export via Android's `PdfDocument` (`BoardPdfRenderer`): strokes are
drawn as paths with the same smoothed/arrow geometry as the screen and the
PNG, never rasterised, so the PDF stays sharp at any zoom. Colours (including
alpha) and relative line widths are preserved, with a 0.25 pt minimum line
width so hairlines survive when a huge board is scaled down.

Page layout is decided by the pure-Kotlin `PdfExportPlanner` (unit-tested
without Android):

- A4, portrait or landscape, whichever needs fewer pages.
- Every page has a 36 pt margin, a title/date header and, when there is more
  than one page, a "Page i of n" footer.
- Natural scale is 0.5 pt per world unit (world units are screen pixels at
  100% zoom), which prints handwriting at a readable size. A board that fits
  on one page at that scale is enlarged to fill the page (up to 2 pt/unit)
  and centred.
- A bigger board is **tiled** over a grid of pages at the natural scale
  (left→right, top→bottom) rather than shrunk to illegibility. A stroke
  crossing a page boundary is drawn clipped on each page it touches, so the
  pages join up exactly.
- Tiling is capped at 64 pages; beyond that the board is scaled down just
  enough to fit the cap. A board whose extent is over 10⁹ world units (or
  non-finite) is refused as corrupt rather than exported blank.

The export dialog shows the resulting page count before you commit.

## LaTeX (.tex)

`LatexExport` (pure Kotlin, unit-tested) generates a self-contained,
compilable document:

```latex
\documentclass[11pt,a4paper]{article}
\usepackage[margin=2cm]{geometry}
\usepackage[T1]{fontenc}
\usepackage[utf8]{inputenc}
\usepackage{lmodern}
\usepackage{xcolor}
\usepackage{tikz}
...
\title{<board name, escaped>}
\author{MathBoard}
\date{<export date>}
\begin{document}
\maketitle
\begin{center}
\begin{tikzpicture}[x=1cm,y=1cm]
  % one \draw per stroke
\end{tikzpicture}
\end{center}
\end{document}
```

Compile with **pdfLaTeX** (XeLaTeX/LuaLaTeX also work); the only packages
needed beyond a base install are `geometry`, `xcolor` and `tikz`.

How the board maps into the picture:

- **Coordinates** are emitted in centimetres. The board (all strokes plus a
  24-unit margin) is scaled to fit a 17 × 21.5 cm box, keeping its aspect
  ratio, so the picture always fits on one A4 page under the title. World y
  grows downwards and TikZ y upwards, so the axis is flipped — the top of
  the board is the top of the picture.
- **Strokes** are TikZ paths with round caps/joins. Freehand points are
  simplified with the Ramer–Douglas–Peucker algorithm (`StrokeSimplify`):
  every dropped sample lies within a tolerance of the simplified line. The
  tolerance scales with the board size (0.2–3 world units) and is raised
  automatically if the picture would still contain over 30,000 points, so
  the file stays a sane size and compiles quickly. A one-point stroke (a
  tap) becomes a filled circle of the stroke's width.
- **Arrows** keep their shaft (straight, or the quadratic Bézier converted
  to the equivalent cubic TikZ understands) and their two head wings.
- **Colours**: one `\definecolor{mbcolorN}{RGB}{…}` per distinct colour;
  alpha below 255 becomes TikZ `opacity`. Line widths scale with the
  picture, with a 0.25 pt minimum.
- **Grid** (optional, off by default): the board's 48-unit grid, aligned to
  world coordinates, spacing doubled until lines are at least ~2.5 mm apart
  on paper, in the theme's light border colour.
- **Escaping**: the title and date are escaped for LaTeX text mode — all ten
  special characters, plus common symbols a board name might contain (Greek
  letters become `$\pi$` etc., dashes/quotes/≤/→/… become their LaTeX
  forms). Latin-1 letters (é, ü, …) pass through for `inputenc`/T1;
  anything pdfLaTeX cannot typeset becomes `?` instead of breaking
  compilation. A newline in a board name cannot break out of the header
  comment into code.

## Code map

| File | Role |
|---|---|
| `export/ExportFormat.kt` | Format → extension/MIME type (pure) |
| `export/ExportGeometry.kt` | `Pt`/`ExportStroke`/bounds/arrow wings (pure) |
| `export/StrokeSimplify.kt` | Ramer–Douglas–Peucker (pure) |
| `export/PdfExportPlan.kt` | A4 layout, tiling, transforms (pure) |
| `export/LatexExport.kt` | .tex generation + escaping (pure) |
| `export/StrokeExportAdapter.kt` | `Stroke` → `ExportStroke`, world bounds |
| `export/BoardPdfRenderer.kt` | `PdfDocument` drawing (Android) |
| `export/BoardImageRenderer.kt` | PNG rendering (Android) |
| `export/ExportFiles.kt` | Downloads save, cache + share (Android) |
| `export/ImageSaver.kt` | Gallery save; cache/share delegate to `ExportFiles` |
| `ui/ExportController.kt` | Background export jobs + result state |
| `ui/ExportDialog.kt` | Format/options dialog |

"Pure" files have no Android/Compose dependencies, so their logic is covered
by JVM unit tests (`StrokeSimplifyTest`, `PdfExportPlanTest`,
`LatexExportTest`).
