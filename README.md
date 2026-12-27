# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection, build palettes, and swap palettes and custom parts with the PC BrickCraft.

## Setup

Just installing the APK is enough. On first launch the app asks how to look up parts: download Rebrickable's database (offline, about 80 MB on the phone) or paste a Rebrickable API key. Both can be changed later under More > Settings. (Developers can also bake a key in below.)

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleDebug` with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.

## Using it

The app runs full screen: swipe from the top or bottom edge to see the status and navigation bars for a moment.

- **More**: links to the BrickCraft website, its 3D viewer and the Stud.io parts page, and Settings.
- **Settings** (under More): *Parts database* downloads the CSV files from rebrickable.com/downloads (16 MB) and builds a local database from them (66 MB), so Search works offline; *Update* refreshes it, *Delete* removes it, and *Where to keep it* moves it between the phone's private storage, shared storage and an SD card. *Rebrickable API key*: optional with the database (used for numbers newer than your copy), needed without it. Scanning needs neither. *About* links to this repo and *Check for updates* looks for a newer release on GitHub and downloads its APK.
- **Scan**: choose Part, Set or Minifig, take a photo, drag the box round the piece (better accuracy), tap the right match. *Likely colours* lists the colours that part is really made in, the one the photo looks most like first (pre-filled; ties go to the more common colour). Choose where it goes: your collection and/or palettes.
- **Search**: part or set number. Adding a part suggests its colours, most common first. For a set, *Add all to collection* is one click; *Choose parts...* lets you tick parts and pick destinations.
- **Collection**: grid of pieces (picture, code, count). *Categories* shows BrickCraft's part categories; tap one to see its parts. The sort icon orders parts by number, name, colour, category or count. *Group by set* shows the pieces under the set you added them from (loose ones last). Long press a tile to select several: *Delete*, *Colour*, *To palette*. *Send to PC* saves a file BrickCraft reads as the palette "<your name>'s collection".
- **Palettes**: named groups of parts, filled from the collection or from photos. Long press palettes to delete several; inside a palette, long press parts to *Remove*, recolour, *Copy to* or *Move to* another palette. *Send to PC* / *Send all*; *Import from PC* brings palettes and custom parts made in BrickCraft.

## Exchange with the PC

A single `*.bcpack.json` file in both directions; see [docs/exchange-format.md](docs/exchange-format.md). Colours are names (Rebrickable), not BrickLink ids.
