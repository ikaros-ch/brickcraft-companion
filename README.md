# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection of models.

## Setup

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleDebug` with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.

## Export format

Collection screen: **Export all (JSON)**; inside a model: **CSV** and **Wanted list (XML)**. You pick where to save the file.

`brickcraft-companion.json` (version 1):

```json
{ "version": 1,
  "models": [ { "name": "Falcon", "setNum": "75192-1" /* or null */,
                "parts": [ { "partNum": "3001", "name": "Brick 2 x 4", "color": "Red", "quantity": 4 } ] } ] }
```

- Minifigs have `color: "Minifig"` and a `partNum` like `fig-000123`.
- Colours are names (Rebrickable/Brickognize), not BrickLink colour ids.
- CSV columns: `Part,Name,Color,Quantity`. Wanted list: BrickLink `<INVENTORY>` XML; the colour name goes in `<REMARKS>`.
