# Brickcraft exchange file (`*.bcpack.json`)

One JSON file moves palettes and custom parts from the PC BrickCraft to the Android companion
(menu + MCP tool on the PC; file picker on Android). Up to 0.6.1 the companion wrote it too; since 0.7.0 it sends `.brick` files.

```json
{
  "format": "brickcraft-exchange",
  "version": 1,
  "palettes": [
    { "name": "Ikaros's collection",
      "parts": [ { "part": "3001.dat", "name": "Brick 2 x 4", "color": "Red", "qty": 3 } ] }
  ],
  "customParts": [
    { "file": "bc-technic-2x2x3-h.dat", "name": "Technic 2x2x3 H", "dat": "<LDraw text>", "icon": "<base64 PNG, optional>" }
  ]
}
```

- `palettes[].parts[].part` is the LDraw part file name (what PC palette folders store). Android
  strips `.dat` to get the Rebrickable part number. `name`, `color`, `qty` are optional extras the
  PC may ignore; the PC only needs `part`.
- Palette name = PC palette folder name. The Android collection is exported as the palette
  `"<user name>'s collection"`; importing it again replaces that folder's contents.
- `customParts` (PC -> Android): custom pieces from the PC brick creator. `dat` is the full file.
  Android keeps them and shows them in palettes next to official parts (icon if given).
- Unknown fields are ignored on both sides.
