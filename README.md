# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection, build palettes, and swap palettes and custom parts with the PC BrickCraft.

## Setup

Just installing the APK is enough. On first launch the app asks how to look up parts: download Rebrickable's database (offline, about 80 MB on the phone) or paste a Rebrickable API key. Both can be changed later under More > Settings. (Developers can also bake a key in below.)

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleRelease` (or `assembleDebug`, which is much slower on a phone) with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.

## Using it

The app runs full screen: swipe from the top or bottom edge to see the status and navigation bars for a moment.

- **More**: links to the BrickCraft website, its 3D viewer and the Stud.io parts page, Bundles, and Settings.
- **Bundles** (under More): parts made by others, such as robot modules, in a `.brick` file. Install them from BrickCraft's list, a file on the phone or a GitHub link; update and remove them there too. Their parts then turn up in Search, in Scan and, with their palettes, under Palettes. The phone draws every part from its 3D model and learns by itself what it looks like, which takes some minutes for a big bundle; the Robotic bricks bundle comes ready-made.
- **Settings** (under More): *Parts database* downloads the CSV files from rebrickable.com/downloads (16 MB) and builds a local database from them (66 MB), so Search works offline; *Update* refreshes it, *Delete* removes it, and *Where to keep it* moves it between the phone's private storage, shared storage and an SD card. *Rebrickable API key*: optional with the database (used for numbers newer than your copy), needed without it. Scanning needs neither. *About* links to this repo and *Check for updates* looks for a newer release on GitHub and downloads its APK.
- **Scan**: choose Part, Set or Minifig, take a photo, drag the box round the piece (better accuracy), tap the right match. *Flash* lights the part, and tapping a point on the camera picture focuses there. *Live* (off until you tap it) shows a circle: hold one piece still in it and its likely name and colour appear, to tap and add. Live sends a picture of the circle to the online service each time the view changes and holds still. *Likely colours* lists the colours that part is really made in, the one the photo looks most like first (pre-filled; ties go to the more common colour). Choose where it goes: your collection and/or palettes. With bundles installed, their five most similar parts are shown too. That happens on the phone, also without internet; when you add one, the app remembers how the photo looked (not the photo) to find that part more easily. A bundle part's colour is filled in from the bundle's palettes, and goes into the `.brick` file you send to the PC.
- **Search**: part or set number. Adding a part suggests its colours, most common first. For a set, *Add all to collection* is one click; *Choose parts...* lets you tick parts and pick destinations.
- **Collection**: grid of pieces (picture, code, count). *Categories* shows BrickCraft's part categories; tap one to see its parts. The sort icon orders parts by number, name, colour, category or count. *Group by set* shows the pieces under the set you added them from (loose ones last). Long press a tile to select several: *Delete*, *Colour*, *To palette*. *Send to PC* makes a `.brick` with the palette "<your name>'s collection", with colours and counts.
- **Palettes**: named groups of parts, filled from the collection or from photos. Long press palettes to delete several; inside a palette, long press parts to *Remove*, recolour, *Copy to* or *Move to* another palette. *Send to PC* / *Send all to PC* make a `.brick`; *Import from PC* brings palettes and custom parts made in BrickCraft.

## Parts of others in the app

The model that recognises bundle parts is [DINOv2](https://github.com/facebookresearch/dinov2) (Meta, Apache 2.0), trained further on drawings of the Robotic bricks bundle, and runs with [ONNX Runtime](https://github.com/microsoft/onnxruntime) (Microsoft, MIT). Colours are those of the [LDraw](https://www.ldraw.org) library (CC BY 4.0). How to teach it more: [training/README.md](training/README.md).

## Exchange with the PC

To the PC: a `.brick` file, saved or shared. Open it with BrickCraft 5.4.0 or later; what you sent is then in the list above the parts, and sending it again brings it up to date. From the PC: a `*.bcpack.json` file; see [docs/exchange-format.md](docs/exchange-format.md). Colours are names (Rebrickable), not BrickLink ids.
