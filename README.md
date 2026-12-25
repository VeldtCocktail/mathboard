# MathBoard

An Android whiteboard for handwriting and drawing with a stylus, with a focus on mathematics.
Built with Kotlin and Jetpack Compose. The chrome (board list, toolbars, dialogs) uses a
dark-first design-token theme with a light variant following the system setting; the board
itself stays light paper in both themes so black ink stays visible.

> **Status:** Phase 4 (handwriting recognition to text PDF/LaTeX, plus PNG and
> stroke PDF/LaTeX export). See [docs/ROADMAP.md](docs/ROADMAP.md).

## Features

**Canvas (Phase 1)**
- Infinite canvas with a world-space grid; pan and pinch-zoom (0.05x to 20x)
- Low-latency input via `requestUnbufferedDispatch`, plus batched (historical) samples
- Undo / redo of every change (drawing, erasing, clearing)

**Tools and colors (Phase 2)**
- **Pen**, **stroke eraser** (drag over a stroke to remove it whole), and **arrow** tool
- Arrow: drag from start to end for a line with an arrowhead; switch on **Curved arrow** and
  draw a bowed drag to get a clean curved arrow
- Colors: black, blue, red, green, plus a **custom color** (hue/saturation/brightness sliders)
- **Stroke width** slider (1 to 24 dp) with a live preview
- **Clear canvas** with a confirmation dialog (and it can still be undone)

**Export (Phase 3 + 3b)**
- **More (⋮) → Export…** exports the *whole* board (every stroke, not just the visible part)
  in one of five formats:
  - **PDF — recognised text** (default): handwriting is recognised on-device
    (ML Kit Digital Ink, French or English), you correct it in a preview, and it is
    typeset as real selectable text on A4. First use downloads a ~20 MB language
    model (network needed once); recognition itself is offline
  - **LaTeX — recognised text (.tex)**: same recognition, as a compilable document;
    equation-looking lines become display maths (`x^2`, `sqrt(2)`, `1/2`, `<=`, …)
  - **PNG image** with a **white** or **transparent** background
  - **PDF — drawing (strokes)**: vector strokes (not a raster image) on A4, portrait or landscape,
    with a title/date header; a large board is tiled over several pages at a readable
    scale instead of being shrunk
  - **LaTeX — drawing (.tex)**: a compilable document (article + geometry + TikZ) with the
    board redrawn as TikZ paths — colours, line widths and arrows preserved, optional
    grid. Compile it with pdfLaTeX (needs the `geometry`, `xcolor` and `tikz` packages).
- **Save** (PNG to the gallery, Pictures/MathBoard on Android 10+; PDF/LaTeX to
  Downloads/MathBoard) or **Share** through the share sheet
- Details: [docs/EXPORT.md](docs/EXPORT.md)

**Boards and saving (Phase 2)**
- Boards are saved automatically as JSON files; reopen, rename or delete them from the home screen
- The view (pan/zoom) is restored when you reopen a board

## Controls

**Draw checkbox** (top bar) decides what finger and capacitive ball-tip pen touches do:
checked = they use the selected tool; unchecked = one finger pans, two fingers pan and pinch-zoom.
A real active stylus (and mouse) always uses the selected tool; a stylus with an eraser end always erases.

- Top bar: back to boards, Draw checkbox, undo, redo, and a ⋮ menu with Export and Clear canvas
- Bottom toolbar: pen, eraser, arrow (and the curved toggle when Arrow is selected), color, width

## Requirements

- Android Studio (a recent stable release) with JDK 17
- Android SDK platform 35
- A device or emulator running Android 8.0 (API 26) or newer. A phone/tablet with a pen is best.

## Build and run

1. Open this folder in Android Studio and let Gradle sync.
2. Run the `app` configuration, or from a terminal: `./gradlew installDebug`
3. Run the unit tests with `./gradlew testDebugUnitTest`, and lint with `./gradlew lintDebug`.

CI (`.github/workflows/android.yml`) runs the unit tests, `assembleDebug` and `lintDebug`
on every push to `main` and on pull requests, and uploads the debug APK as an artifact.

`minSdk` is 26 and `targetSdk` is 35. Dependency and plugin versions are in
`gradle/libs.versions.toml`; they are only starting points, so change them as you like.

## Where boards are stored

Each board is one file, `files/boards/<id>.json`, in the app's private storage
(not visible in the file manager; use Android Studio's Device Explorer to inspect them).
The format is documented in [docs/FILE_FORMAT.md](docs/FILE_FORMAT.md).

## Project layout

```
app/src/main/java/com/example/mathboard/
├── canvas/   Stroke model, arrow geometry, viewport, input handling, undo history, canvas composable
├── tools/    Tool types and settings, stroke eraser, geometry helpers
├── export/   Board JSON + file store, PNG/PDF/LaTeX export, saving (gallery/Downloads) and sharing
├── ui/       Activity, app state, board list, board screen, toolbar, theme
└── recognition/  (planned)
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the pieces fit together.

## Licence

No licence file is included yet. Add one before publishing if you want others to reuse the code.
