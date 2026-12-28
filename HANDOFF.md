# Handoff: Brickcraft Companion

Android app that identifies LEGO parts/sets/minifigs from a photo, keeps a collection, builds palettes,
and swaps palettes and custom parts with the PC BrickCraft (Rust CAD) through a file.

- Repo: `ikaros-ch/brickcraft-companion` (**public** since 2026-12-18, so the app's update check can read releases without a login). Work happens on `main`; `features-v0-2` is old (v0.2.2).
- Latest release: see GitHub Releases (debug-signed APK).
- Package `app.brickcraft.companion`, minSdk 26, Kotlin + Jetpack Compose + Room, JDK 17.

## What it does
| Tab | Behaviour |
|---|---|
| Scan | Camera -> **crop box** -> Brickognize identifies (Part / Set / Minifig) -> pick match -> choose destinations (collection and/or palettes), colour (**Likely colours** chips: the part's real colours ranked by the photo, best pre-filled), quantity. After adding it goes back to the camera. Flash, tap to focus, and a Live circle (`ui/Live.kt`: looks only when the view holds still and something is in it) |
| Search | Lookup by part or set number (database first, API fallback). Adding a part suggests its colours, most common first. Set: **Add all to collection** (one click) or **Choose parts...** (tick parts, pick destinations); the collection remembers which set they came from |
| Collection | Grid of tiles: picture, code, `Nx` count. **Group by set** (remembered) shows sections per set added from, loose parts last. **Categories** (remembered) shows BrickCraft's part categories as tiles; open one to see its parts. The sort icon orders parts by number, name, colour, category or count (remembered). Tap a tile to change quantity or remove; **long press** to select several: Delete / Colour / To palette (All, Done, Back clears). **Send to PC** makes a `.brick` with the palette `"<name>'s collection"` |
| Palettes | Named groups of parts (no quantities). Fill from collection, photos or search. Long press palettes to delete several; inside one, long press parts: Remove / Colour / Copy to / Move to. Send one / all to PC. **Import from PC** brings palettes and custom parts. "Custom parts from the PC" list lets you add them to collection/palettes |
| More | Links to the BrickCraft website, its 3D viewer and the Stud.io parts page; **Settings** |
| More > Bundles | Install `.brick` bundles (BrickCraft's `BUNDLES.md`, a file, a GitHub link), update, remove; shows how far learning is |
| More > Settings | **Parts database**: download Rebrickable's CSVs, build a local SQLite file, update, delete, choose/move its folder (private storage, shared storage, SD card). **Rebrickable API key** (optional with the database). **About**: repo link and **Check for updates** (GitHub `releases/latest`, offers the APK). First launch shows a setup screen asking for one of the two (or skip). |

Full screen (immersive): the status and navigation bars are hidden and come back for a moment on a swipe from the edge; the header draws under the camera cutout.

Look (0.5.0): black, dark azure `#1498D7` for what is selected and ordinary actions (black text on it), brick red `#B40000` for the one main action of a screen, IBM Plex Sans with narrow bold titles, 4 dp brick corners. Bottom bar with a small brick under the chosen tab; panels slide up from the bottom; springy movement (`Bc.spring()`). Everything is in `ui/Theme.kt` and `ui/Components.kt`.
- `Button`, `OutlinedButton` and `TextButton` come from `ui/Components.kt`, not from Material (whose ends are always round): don't import Material's.
- `ui/AppShell.kt` holds the tabs and first-launch setup, `ui/BrickNavBar.kt` the bar, `ui/Sheet.kt` the sliding panels (`BcSheet`), `ui/PartGrid.kt` the tiles.
- `data/PartCategory.kt` finds a part's category from its **name** (the PC reads Stud.io's own files, which a phone lacks). Checked against Stud.io's list on 2026-12-27: 97.7% of 12,205 undecorated parts agree. `data/PartSort.kt` holds the orders.
- Robolectric's touches don't reach a sheet's window: tests press buttons there with `tap()` (`ui/ComposeSettle.kt`).

## Needs setup
- **Parts lookup**: first launch asks: download the database (More > Settings, ~16 MB download, ~64 MB database) or paste a Rebrickable key (or `REBRICKABLE_KEY=` in `local.properties` as a build-time fallback). Lookups use the database first and fall back to the API (if a key is set) for numbers the database lacks. Without either, Search and imported-part pictures do not work; Scan does.
- Internet for Brickognize and Rebrickable.

## PC <-> phone exchange
Phone to PC: `.brick` (`export/BrickFile`, `export/Sender`; decisions in [the plan](docs/superpowers/plans/2026-12-27-brick-export.md)). PC to phone: `*.bcpack.json`, spec: [docs/exchange-format.md](docs/exchange-format.md). `export/LdrawNames` turns the numbers of BrickLink (a scan gives those) and Rebrickable into parts BrickCraft can show: `assets/ldraw-names.txt`, else the pieces in the brackets of BrickLink's name, else the part without its print or mould letter. `tools/ldraw_names.py` makes the lists, with BrickCraft's own LDraw folder first. On 2026-12-27, 87% of BrickLink's 17,712 numbers in Stud.io's list gave a part BrickCraft has (32% before).
- Phone -> PC: Send to PC saves or shares the file; open it on the PC with BrickCraft 5.4.0 or later. To test without touching your own setup: set `BRICKCRAFT_DATA_DIR`, `APPDATA` and `LOCALAPPDATA` to empty folders and run `brickcraft --install-brick <file>`.
- PC -> phone: BrickCraft **File > Export As > Palettes and custom parts**, copy to phone, **Import from PC**.
- PC side lives in the BrickCraft repo on branch `worktree-agent-af3368595f5635414` (commit `7203b36`; also merged to the local `main` there, unpushed). Rebuild the PC app from it for the menu entries. MCP tools: `exchange_import`, `exchange_export`.
- PC palettes keep only part file names: colours and quantities do not survive the trip to the PC. The PC does not export icons for custom parts.

## Code map (`app/src/main/java/app/brickcraft/companion`)
- `data/` Room v3: `collection_part` (key part+colour+`setNum`, `""` = loose), `owned_set`, `palette`, `palette_part`, `custom_part`; `MIGRATION_1_2` merges v0.1 "models" into one collection, `MIGRATION_2_3` adds `setNum` (existing parts become loose). `CollectionRepository` (`collection()` adds rows up across sets, `collectionBySet()`, fewer pieces come off loose rows first) + `Dest` (where an added part goes) + `SetRef`.
- `net/` `BrickognizeClient` (photo -> matches), `RebrickableClient` (key via `keyProvider`; 401/403 -> "key rejected"), `LegoSource` + `LookupChain` (database first, API fallback), `ImageResolver` (looks up pictures for imported parts; 1 request/s only when going to the API), `partColors` (`PartColor`: name, RGB, sets; never an error), `UpdateChecker` (GitHub latest release, `isNewer` compares numbers).
- `catalog/` offline database: `Csv` (streaming RFC 4180 reader), `CatalogBuilder` (CSV.gz -> SQLite; SQL kept to Android 8's SQLite 3.18; spares dropped; one picture per part+colour; link prefix stripped), `OfflineCatalog` (queries; set parts = lowest inventory version, summed per part+colour; `partColors` from `part_colors`, placeholder colours -1/9999 left out), `CatalogManager` (download to `<dir>/downloads`, build into `catalog.db.tmp` then rename, move, delete, `StateFlow<CatalogState>`; runs on its own scope with a mutex around the open DB). Folder choices are the app's own dirs (`filesDir`, `getExternalFilesDirs`) because SQLite needs a real path, not a SAF folder.
- `bundle/` `.brick` files: `BundleFile` (opens and checks one, same limits as the PC: it is untrusted), `BundleLinks` (which links are allowed), `BundleDownloads` (list, newest version, download), `BundleStore` (one folder per bundle in `noBackupFilesDir`: a bundle in the phone's 25 MB backup would push the collection out), `BundleManager` (installing in the app's scope).
- `recog/` finds bundle parts in photos on the phone: `PartMesh` (LDraw reader), `PartPainter` (draws without the graphics chip, so tests see what phones see), `Embedder` (ONNX model), `Known` (what is kept of a part, named by a hash of its 3D file), `PhotoCrop`, `Finder` (whole picture for a shortlist of 25, then small areas), `BundleRecogniser` (learning in the background, resumes; finding; confirmed scans). Files the app comes with are in `assets/recog`, made by `training/` ([README](training/README.md)). Change the drawings or the model: add 1 to `LEARNED_WITH` and make `known.bin` again.
- `export/Exchange.kt` file format encode/decode.
- `ui/` screens: `ScanScreen`/`ScanViewModel` (state Idle -> Crop -> Loading -> Results), `CropView`, `ColorGuess` (nearest of ~25 LEGO colours, `colorSample`), `ColorRank` (`rankColors`: pixels vote for the nearest of the part's colours in CIE Lab, commonness adds at most 0.3, white table ignored), `Pickers` (colour chips, colour/palette pick dialogs, confirm), `SearchScreen`, `CollectionScreen`, `PalettesScreen`, `PartGrid` (+ `SectionedPartGrid`, `SelectionBar`), `ResultActions` (AddDialog, SetPicker, SetActions), `SettingsScreen` (tab), `SetupScreen` (first launch), `Theme`, `ImportPack`.

## Build, test, release
```
./gradlew assembleRelease testDebugUnitTest      # JDK 17 (JAVA_HOME); Android Studio's JBR 25 breaks Gradle 8.10
gh release create vX.Y.Z app/build/outputs/apk/release/app-release.apk --target main   # release build since 0.6.1, signed with the debug key
```
Bump `versionCode`/`versionName` in `app/build.gradle.kts` first. Debug-signed only; no release keystore yet. The update check offers the first `.apk` asset of the latest release, so keep attaching it.
Unit tests run one JVM per test class (`forkEvery = 1`, about a minute for the suite): Robolectric + Compose leaked state between classes (after a Collection screen test, the palette list in the next class stopped showing rows that arrived later; not seen on a phone). Compose screen tests wait with `settle {}` (`ui/ComposeSettle.kt`), not `MainDispatcherRule`.
Emulator note: `adb push` from Git Bash needs `MSYS_NO_PATHCONV=1` for `/sdcard` paths.

## Testing status
- Unit tests (Robolectric + MockWebServer) cover repository, migration, exchange format, colour guess, clients, view models.
- Two rounds of exploratory testing on a Pixel 8 emulator by a Haiku agent playing a 20-year-old student with no code knowledge.
  - Round 1 found: Search dead end with no key (fixed: key field in Settings, plain wording), dark-on-dark text (fixed: themed surface), empty sends (fixed: disabled + hint).
  - Round 2 (with an imported sample `.bcpack.json`) confirmed import, custom parts, collection quantities, palette add/remove, relaunch persistence, rotation. Found and fixed in v0.2.2: no confirm on Delete palette, truncated save toast, "1 kinds/1 parts" plurals, white first frame at launch.
  - Reported but not reproduced or not fixable here: Settings key lost when tapping Save with the keyboard open (probably an `adb input text` artefact; Done key and Save both save and show "Key saved"; check on a real phone); the system file picker opened filtered to "Audio" (Android's own remembered filter, the app asks for all files).
- v0.3.1: Scan goes back to the camera after adding a match (was stuck on "Tap the right match"); covered by Compose UI tests under Robolectric (`ScanScreenTest`).
- v0.4.0 (118 tests, 150 in 0.5.0): Compose UI tests for Collection selection/grouping, palette list selection (incl. a check that the selection bar sits above the list: it was drawn over it), the add dialog's colour chips (late suggestions fill the field, typing or a tapped chip is never replaced); pure tests for `rankColors`; catalog schema-2 upgrade; GitHub update check (MockWebServer).
- On the A55 (v0.4.0): upgrade from a 0.3.x database rebuilt itself in under a minute while search kept working; 3001 suggests Black (1121 sets) / White (1099 sets); Falcon grouped under its set; long press, All, Delete (672 parts at once), recolour, palette copy/remove/delete; dialogs keep the bars hidden. Check for updates was tried on the A55 while the build was still numbered 0.3.1 against GitHub's v0.3.1: "You have the latest version (0.3.1)". The "Download x.y.z" path is only tested with MockWebServer.
- **0.5.0, not yet checked on a phone or emulator**: touches inside the sliding panels, the hidden system bars while one is open, the keyboard over them, the new camera view and shutter, updating over 0.4.0 with data. The database did not change. (The Pixel 8 emulator needs AMD SVM switched on in the build PC's BIOS.)
- **0.6.0**: bundles and recognition. With the app's own code on the PC, among 155 parts: 53 real photos of Octopus parts 50% first, 77% in the first five; 74 drawn PlanetX pictures 86% and 100%. A bundle the model never saw in training: about 43% first, 72% in the first five (measured on the full-size model only). `BundlesInAppTest` goes the whole way with the real model. **Not checked on a phone**: speed and memory of the model there, how long learning a bundle takes, and scans of real parts.
- **0.7.1** on the Pixel 8 emulator: the release build installed over 0.7.0 kept the collection, and Send to PC gave BrickCraft's names (2994c01 as wheel and black tyre). Not tried on a phone.
- **Never verified**: colour ranking on real photos (needs a real scan), a real Rebrickable search with a valid key, set add-all against the real API, the phone <-> PC round trip against the PC app.

## Offline database notes (v0.3.0, schema 2 since v0.4.0)
- Measured with the Dec 2026 data: 65k parts, 46k sets+minifigs; 16.6 MB download, 66 MB database (64 MB before the colour table).
- Schema 2 (`CATALOG_SCHEMA_VERSION`, stored as SQLite `user_version`): `colors.rgb` and `part_colors(part_num, color_id, sets)` = distinct sets per part and colour (spares not counted). After updating from 0.3.x the app rebuilds the database from the kept `downloads/` by itself (no network; ~1 min on the A55) and searches use the old copy meanwhile. If the downloads are gone it keeps the old copy and Settings shows a red "tap Update to get colour suggestions"; colour chips then come from the API (key) or the 25 common colours.
- On devices (2026-12-18): OPPO CPH2697 (Android 16) download <4 s, build ~1-2 min, move to Android/data worked; Samsung Galaxy A55 SM-A556B (Android 16) build ~3 min, offline search of 3001 / 75192 with no key set returns the right part and the Falcon's parts.
- ONNX Runtime for Android sends usage data to Microsoft through a provider that starts with the app. The manifest removes it and `NoReportingTest` checks that; look again when updating the library.
- To try the app on an x86 emulator, set `abiFilters` to `x86_64` for that build: ONNX Runtime's ARM library crashed under the emulator's ARM translation.
- Releases v0.3.0+ are signed with the debug key of the build PC. The OPPO had 0.2.0 signed with another key: its data was backed up with `run-as` (`C:\Users\Ikaros\brickcraft-companion-phone-backup-2026-12-18`), the app reinstalled, and the data restored.
- Download/build runs in the app process (no WorkManager): if Android kills the app mid-way the user taps Download again (partial files are cleaned up).
- Set parts exclude minifig parts, like the API default.

## Known gaps / ideas
- Sending `.brick` files to the PC (designed, not built) and pictures of the real parts inside a `.brick` (needs a change to the PC app).
- Learning runs while the app is open (no WorkManager).
- The multi-select *Colour* picker offers the 25 common colours, not the selected parts' own colours.
- Pick a photo from the gallery instead of the camera (also makes testing possible).
- Live sync over the local network instead of copying a file.
- Collection colours are lost on the PC (palette folders hold part names only); consider a PC-side extension.
- Release signing; `main` merge; wire Rebrickable colour ids to BrickLink ids.
- Scan "No match" cannot say why (no network vs not recognised); the message does not change when you switch Part/Minifig.
- Palette tiles show no picture until a Rebrickable key is set (imported parts have names, not pictures).
- Palette tiles only add/remove; quantities live in the collection. Palette-only parts do not appear in the collection.
