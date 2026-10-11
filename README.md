# MathBoard

An Android whiteboard for handwriting and drawing with a stylus, with a focus on mathematics.
Built with Kotlin and Jetpack Compose.

> **Status:** Phase 1 (project setup and canvas). Later phases add tools, export,
> handwriting recognition and LaTeX. See [docs/ROADMAP.md](docs/ROADMAP.md).

## Features (Phase 1)

- Infinite canvas with a world-space grid
- **Draw checkbox** in the toolbar switches what finger and capacitive ball-tip pen touches do:
  checked = they draw; unchecked = one finger pans, two fingers pan and pinch-zoom (0.05x to 20x)
- A real active stylus (and mouse) always draws, in either mode
- Palm rejection for real styluses: fingers are ignored while the stylus is down and for 300 ms after it lifts
- Low-latency input via `requestUnbufferedDispatch`, plus batched (historical) samples
- Strokes stored as immutable data: points, colour, width, timestamps and pressure
- Undo / redo

## Requirements

- Android Studio (a recent stable release) with JDK 17
- Android SDK platform 35
- A device or emulator running Android 8.0 (API 26) or newer. A stylus tablet is best.

## Build and run

1. Open this folder in Android Studio and let Gradle sync.
2. Run the `app` configuration, or from a terminal: `./gradlew installDebug`
3. Run the unit tests with `./gradlew test`.

`minSdk` is 26 and `targetSdk` is 35. Dependency and plugin versions are in
`gradle/libs.versions.toml`; they are only starting points, so change them as you like.

### Using a ball-tip (capacitive) pen

Android reports these as fingers, so they can't be told apart from a hand. Leave **Draw**
checked to write with the pen; uncheck it to move and zoom the canvas. In Draw mode only
the first touch draws, so resting your palm may still leave marks if it touches first;
lift it, or tell me if you want a palm heuristic.

## Project layout

```
app/src/main/java/com/example/mathboard/
├── canvas/   Stroke model, viewport (pan/zoom), input handling, undo history, canvas composable
├── ui/       Activity, ViewModel, screen, theme
├── tools/        (planned)
├── export/       (planned)
├── recognition/  (planned)
└── latex/        (planned)
```

The planned packages are created when their phases land. See
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the pieces fit together.

## Contributing / licence

No licence file is included yet. Add one before publishing if you want others to reuse the code.
