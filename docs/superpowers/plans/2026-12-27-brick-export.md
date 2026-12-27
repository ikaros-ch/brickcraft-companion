# .brick export

**Goal:** *Send to PC* gives a `.brick` that BrickCraft 5.4.0 or later installs, with the palettes in it.
**Spec:** ../specs/2026-12-27-look-export-bundles-design.md, section 2. Format: `docs/bundles.md` of BrickCraft.

## Decisions
- **Ids:** `companion-<8 hex digits of this phone>-` + `collection`, `p<palette id>` or `all`. Two phones don't replace each other's.
- **Version:** UTC time, `2026.12.27.183005`; rises with every send.
- **No stale copy wins.** Of two palettes with one name BrickCraft lists the one whose bundle id sorts first. `all` sorts before
  `p…`, so *Send all* wins over earlier single ones. A palette that was in the last *Send all* is sent by sending that bundle again, up to date.
- **File names** follow BrickCraft's `safe()`: no `<>:"/\|?*` or control characters, no device names, no dot or space at the ends, 150
  bytes at most, no two alike in any case. The palette is called like its file.
- **Colours:** LDraw code by name; Rebrickable's other names for LDraw colours by a short list; else no colour line.
- **Part numbers:** Rebrickable's, unless `assets/ldraw-names.txt` has another. `tools/ldraw_names.py` makes that list with
  the rules of BrickCraft's set palettes (same number, then a mould letter, then the plain or other-mould part). Lines that become the same part and colour are added up.
- **Counts** for the collection only. Empty palettes are left out.
- **Sheet:** *Save* (file picker) or *Share* (Android's share sheet). The file is made in the cache first, so a restarted app doesn't write an empty one.
- `.bcpack.json` is still read, no longer written.

## Tasks
1. `tools/ldraw_names.py`, the list, `LdrawNames`.
2. `export/BrickFile.kt`: `brickFile(id, version, name, palettes)`; tests read it back with `openBundle`.
3. `Sender` (ids, what was sent together) and the sheet; Collection, Palettes and palette pages use it.
4. BrickCraft itself (a separate worktree of v5.4.0 or later) opens files the app made.
5. Docs, whole test suite, review.
