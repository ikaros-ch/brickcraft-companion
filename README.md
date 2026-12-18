# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection, build palettes, and swap palettes and custom parts with the PC BrickCraft.

## Setup

Just installing the APK is enough. On first launch the app asks how to look up parts: download Rebrickable's database (offline, about 80 MB on the phone) or paste a Rebrickable API key. Both can be changed later in the Settings tab. (Developers can also bake a key in below.)

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleDebug` with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.

## Using it

- **Settings** (tab): *Parts database* downloads the CSV files from rebrickable.com/downloads (16 MB) and builds a local database from them (64 MB), so Search works offline; *Update* refreshes it, *Delete* removes it, and *Where to keep it* moves it between the phone's private storage, shared storage and an SD card. *Rebrickable API key*: optional with the database (used for numbers newer than your copy), needed without it. Scanning needs neither.
- **Scan**: choose Part, Set or Minifig, take a photo, drag the box round the piece (better accuracy), tap the right match. The colour is guessed from the crop and pre-filled. Choose where it goes: your collection and/or palettes.
- **Search**: part or set number. For a set, *Add all to collection* is one click; *Choose parts...* lets you tick parts and pick destinations.
- **Collection**: grid of pieces (picture, code, count). *Send to PC* saves a file BrickCraft reads as the palette "<your name>'s collection".
- **Palettes**: named groups of parts, filled from the collection or from photos. *Send to PC* / *Send all*; *Import from PC* brings palettes and custom parts made in BrickCraft.

## Exchange with the PC

A single `*.bcpack.json` file in both directions; see [docs/exchange-format.md](docs/exchange-format.md). Colours are names (Rebrickable), not BrickLink ids.
