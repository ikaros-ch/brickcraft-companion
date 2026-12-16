# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection, build palettes, and swap palettes and custom parts with the PC BrickCraft.

## Setup

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleDebug` with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.

## Using it

- **Scan**: take a photo, drag the box round the piece (better accuracy), tap the right match. The colour is guessed from the crop and pre-filled. Choose where it goes: your collection and/or palettes.
- **Search**: part or set number. For a set, *Add all to collection* is one click; *Choose parts...* lets you tick parts and pick destinations.
- **Collection**: grid of pieces (picture, code, count). *Send to PC* saves a file BrickCraft reads as the palette "<your name>'s collection".
- **Palettes**: named groups of parts, filled from the collection or from photos. *Send to PC* / *Send all*; *Import from PC* brings palettes and custom parts made in BrickCraft.

## Exchange with the PC

A single `*.bcpack.json` file in both directions; see [docs/exchange-format.md](docs/exchange-format.md). Colours are names (Rebrickable), not BrickLink ids.
