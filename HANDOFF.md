# Handoff: Brickcraft Companion

Android app that identifies LEGO parts/sets/minifigs from a photo, keeps a collection, builds palettes,
and swaps palettes and custom parts with the PC BrickCraft (Rust CAD) through a file.

- Repo: `ikaros-ch/brickcraft-companion` (private). Active branch: `main` (v0.2.2 is merged; `features-v0-2` is the same up to v0.2.2). v0.3.0 (offline database, Settings tab) is on `main`.
- Latest release: see GitHub Releases (debug-signed APK).
- Package `app.brickcraft.companion`, minSdk 26, Kotlin + Jetpack Compose + Room, JDK 17.

## What it does
| Tab | Behaviour |
|---|---|
| Scan | Camera -> **crop box** -> Brickognize identifies (Part / Set / Minifig) -> pick match -> choose destinations (collection and/or palettes), colour (guessed from the crop, editable), quantity |
| Search | Rebrickable lookup by part or set number. Set: **Add all to collection** (one click) or **Choose parts...** (tick parts, pick destinations) |
| Collection | Grid of tiles: picture, code, `Nx` count. Tap a tile to change quantity or remove. **Send to PC** exports the palette `"<name>'s collection"` |
| Palettes | Named groups of parts (no quantities). Fill from collection, photos or search. Send one / all to PC. **Import from PC** brings palettes and custom parts. "Custom parts from the PC" list lets you add them to collection/palettes |
| Settings | **Parts database**: download Rebrickable's CSVs, build a local SQLite file, update, delete, choose/move its folder (private storage, shared storage, SD card). **Rebrickable API key** (optional with the database). First launch shows a setup screen asking for one of the two (or skip). |

Look: dark, IBM Plex Sans, BrickCraft blue accent (`Bc` object in `ui/Theme.kt`), wordmark header, pill tabs.

## Needs setup
- **Parts lookup**: first launch asks: download the database (Settings tab, ~16 MB download, ~64 MB database) or paste a Rebrickable key (or `REBRICKABLE_KEY=` in `local.properties` as a build-time fallback). Lookups use the database first and fall back to the API (if a key is set) for numbers the database lacks. Without either, Search and imported-part pictures do not work; Scan does.
- Internet for Brickognize and Rebrickable.

## PC <-> phone exchange
One file, `*.bcpack.json`, both ways. Spec: [docs/exchange-format.md](docs/exchange-format.md).
- Phone -> PC: Send to PC saves the file (system file picker); copy it to the PC, then BrickCraft **File > Import > Palettes and custom parts**.
- PC -> phone: BrickCraft **File > Export As > Palettes and custom parts**, copy to phone, **Import from PC**.
- PC side lives in the BrickCraft repo on branch `worktree-agent-af3368595f5635414` (commit `7203b36`; also merged to the local `main` there, unpushed). Rebuild the PC app from it for the menu entries. MCP tools: `exchange_import`, `exchange_export`.
- PC palettes keep only part file names: colours and quantities do not survive the trip to the PC. The PC does not export icons for custom parts.

## Code map (`app/src/main/java/app/brickcraft/companion`)
- `data/` Room: `collection_part`, `palette`, `palette_part`, `custom_part`; `MIGRATION_1_2` merges v0.1 "models" into one collection. `CollectionRepository` + `Dest` (where an added part goes).
- `net/` `BrickognizeClient` (photo -> matches), `RebrickableClient` (key via `keyProvider`; 401/403 -> "key rejected"), `LegoSource` + `LookupChain` (database first, API fallback), `ImageResolver` (looks up pictures for imported parts; 1 request/s only when going to the API).
- `catalog/` offline database: `Csv` (streaming RFC 4180 reader), `CatalogBuilder` (CSV.gz -> SQLite; SQL kept to Android 8's SQLite 3.18; spares dropped; one picture per part+colour; link prefix stripped), `OfflineCatalog` (queries; set parts = lowest inventory version, summed per part+colour), `CatalogManager` (download to `<dir>/downloads`, build into `catalog.db.tmp` then rename, move, delete, `StateFlow<CatalogState>`; runs on its own scope with a mutex around the open DB). Folder choices are the app's own dirs (`filesDir`, `getExternalFilesDirs`) because SQLite needs a real path, not a SAF folder.
- `export/Exchange.kt` file format encode/decode.
- `ui/` screens: `ScanScreen`/`ScanViewModel` (state Idle -> Crop -> Loading -> Results), `CropView`, `ColorGuess` (nearest of ~25 LEGO colours), `SearchScreen`, `CollectionScreen`, `PalettesScreen`, `PartGrid`, `ResultActions` (AddDialog, SetPicker, SetActions), `SettingsScreen` (tab), `SetupScreen` (first launch), `Theme`, `ImportPack`.

## Build, test, release
```
./gradlew assembleDebug testDebugUnitTest      # JDK 17 (JAVA_HOME); Android Studio's JBR 25 breaks Gradle 8.10
gh release create vX.Y.Z app/build/outputs/apk/debug/app-debug.apk --target features-v0-2
```
Bump `versionCode`/`versionName` in `app/build.gradle.kts` first. Debug-signed only; no release keystore yet.
Emulator note: `adb push` from Git Bash needs `MSYS_NO_PATHCONV=1` for `/sdcard` paths.

## Testing status
- Unit tests (Robolectric + MockWebServer) cover repository, migration, exchange format, colour guess, clients, view models.
- Two rounds of exploratory testing on a Pixel 8 emulator by a Haiku agent playing a 20-year-old student with no code knowledge.
  - Round 1 found: Search dead end with no key (fixed: key field in Settings, plain wording), dark-on-dark text (fixed: themed surface), empty sends (fixed: disabled + hint).
  - Round 2 (with an imported sample `.bcpack.json`) confirmed import, custom parts, collection quantities, palette add/remove, relaunch persistence, rotation. Found and fixed in v0.2.2: no confirm on Delete palette, truncated save toast, "1 kinds/1 parts" plurals, white first frame at launch.
  - Reported but not reproduced or not fixable here: Settings key lost when tapping Save with the keyboard open (probably an `adb input text` artefact; Done key and Save both save and show "Key saved"; check on a real phone); the system file picker opened filtered to "Audio" (Android's own remembered filter, the app asks for all files).
- v0.3.1: Scan goes back to the camera after adding a match (was stuck on "Tap the right match"); covered by Compose UI tests under Robolectric (`ScanScreenTest`).
- **Never verified**: colour guess on real photos, a real Rebrickable search with a valid key, set add-all against the real API, the phone <-> PC round trip against the PC app.

## Offline database notes (v0.3.0)
- Measured with the Dec 2026 data: 65k parts, 46k sets+minifigs; 16.6 MB download, 64 MB database.
- On devices (2026-12-18): OPPO CPH2697 (Android 16) download <4 s, build ~1-2 min, move to Android/data worked; Samsung Galaxy A55 SM-A556B (Android 16) build ~3 min, offline search of 3001 / 75192 with no key set returns the right part and the Falcon's parts.
- Releases v0.3.0+ are signed with the debug key of the build PC. The OPPO had 0.2.0 signed with another key: its data was backed up with `run-as` (`C:\Users\Ikaros\brickcraft-companion-phone-backup-2026-12-18`), the app reinstalled, and the data restored.
- Download/build runs in the app process (no WorkManager): if Android kills the app mid-way the user taps Download again (partial files are cleaned up).
- Set parts exclude minifig parts, like the API default.

## Known gaps / ideas
- Pick a photo from the gallery instead of the camera (also makes testing possible).
- Live sync over the local network instead of copying a file.
- Collection colours are lost on the PC (palette folders hold part names only); consider a PC-side extension.
- Release signing; `main` merge; wire Rebrickable colour ids to BrickLink ids.
- Scan "No match" cannot say why (no network vs not recognised); the message does not change when you switch Part/Minifig.
- Palette tiles show no picture until a Rebrickable key is set (imported parts have names, not pictures).
- Palette tiles only add/remove; quantities live in the collection. Palette-only parts do not appear in the collection.
