# New look, .brick export and bundles

Approved 2026-12-27. Mockup: https://claude.ai/artifact/CRLwNomjwkZkT3KJmSfzWz (private to the owner).

## Why

The companion should look and feel like BrickCraft, hand its palettes and collection to the PC without losing
information, and recognise parts that LEGO catalogues don't have, such as the robot parts in
[robotic-bricks-bundle](https://github.com/ikaros-ch/robotic-bricks-bundle).

Three releases, in this order: **look**, **export**, **bundles**. Each has its own plan.

## 1. Look

Decided by the owner: Google's layout and motion, BrickCraft's small corners, black with dark azure and red, fluid,
and links to the website, the 3D viewer and the Stud.io parts page.

- Colours, from BrickCraft's website: background `#000000`, azure `#1498D7`, red `#B40000`, tiles `#17191B`,
  raised `#222629`, lines `#33383C`, text white, dim text `#A9B1B6`. Dark only.
- Azure marks what is selected and ordinary actions, with black text on it (white is too faint). Red, with white text,
  is for the one main action of a screen (shutter, Send to PC). Errors need their own readable light red.
- IBM Plex Sans; large condensed titles. Corners 4 dp; sheets 12 dp at the top.
- Bottom navigation: Scan, Search, Collection, Palettes, More. The marker is an azure brick with two studs that
  springs to the chosen tab.
- Sheets that slide up replace pop-up dialogs, except short confirmations of a deletion.
- Motion: springs on tab change, press, count change and list changes. It respects the system's "remove animations".
- More holds Bundles (from release 3), BrickCraft online and Settings. Links open in the browser:
  - https://ikaros-ch.github.io/brickcraft/
  - https://ikaros-ch.github.io/brickcraft/viewer.html
  - https://ikaros-ch.github.io/brickcraft/studio-parts.html
- Everything the app does today stays: full screen, crop box, long-press selection, grouping by set, first-launch setup.

## 2. Export

- Send to PC saves or shares a `.brick`: a zip with `bundle.json` and `palettes/<name>`, in the format of BrickCraft's
  `docs/bundles.md`. `"brickcraft": "5.4.0"`, the first version that reads palettes.
- Per part: LDraw file, name, LDraw colour, and count. Counts only for the collection; palettes don't store any.
  A part with an unknown colour gets no colour line.
- One bundle id per palette, stable across sends, so sending again updates it. The version must rise each time.
- Empty palettes are not sent: BrickCraft refuses them.
- Parts from a bundle are listed by file name; the PC needs that bundle too. Their files are not packed.
- `.bcpack.json` import stays; its export goes.
- To settle in that plan: names Windows doesn't allow, and part numbers that differ between Rebrickable and LDraw.

## 3. Bundles

- Sources: the table in BrickCraft's `BUNDLES.md`, a `.brick` file, or a GitHub repository link (newest release).
  Install, update, remove. Same limits and name checks as the PC, since a bundle is untrusted input.
- Its parts are found in Search, its palettes listed in Palettes, and its parts in photo search.
- Scanning a **part** asks Brickognize and the phone's own recogniser at once. Results are in two groups, since their
  scores can't be compared. Bundle matches still work without internet.
- The recogniser compares the photo with pictures drawn from the parts' 3D models at several angles, pictures in the
  bundle if it has them, and photos of scans the user confirmed. Confirmed photos stay on the phone.
- The PC app gets a change to put pictures in a `.brick`. Bundles without them keep working.

**Before building it:** a throwaway experiment on the PC with web pictures and the owner's photos (10 or more parts, 3 or
4 angles each), measuring how often the right part is first and in the first five. The owner sees the result and decides.

## Approaches considered

- **Recogniser:** a small general image model on the phone (chosen: offline, no training for new bundles, but unproven and
  a bigger app); a model trained per bundle (maybe more accurate, training for each); an online AI service (needs
  internet, costs money, sends photos away).
- **Shapes:** Google layout with brick corners (chosen); fully round; studs and square corners everywhere.

## Not included

Light theme, tablet layouts, counts in palettes, live sync with the PC.
