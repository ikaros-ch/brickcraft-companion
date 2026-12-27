# Teaching the app a bundle

The app learns bundles by itself: after installing one, the phone draws each part from its 3D model and remembers what the
image model says about the drawings. **Nothing here is needed for that.** These scripts are for the files the app comes with
(`app/src/main/assets/recog`):

| File | What it is |
|---|---|
| `model.onnx` | the image model (DINOv2-small, Apache 2.0, trained further on drawings of the Robotic bricks parts) |
| `areas.bin` | the 64 numbers kept of each area of a picture |
| `known.bin` | the Robotic bricks parts, already learned, so nobody waits for them |

## A new version of the bundle

```powershell
python training/train.py robotic-bricks.brick --install
```

Takes about 2 minutes and needs only what builds the app. Without this step the app still works: phones then learn the
changed parts themselves.

## Training the model again

Worth it when a bundle has many parts that look new. Needs an NVIDIA card, Blender, and a Python with
`torch timm onnx onnxruntime pillow`; takes about 40 minutes.

```powershell
python training/train.py robotic-bricks.brick --train --photos photos
```

This draws the parts, trains, makes the model small, learns the parts with the app's own code, and compares the new model
with the one in the app on your photos. Add `--install` when it is better, then add 1 to `LEARNED_WITH` in `Known.kt` and
run the first command, so that phones learn their other bundles again.

Photos go in `photos/<part number>/`, for example `photos/octopus-relay-5v/1.jpg`: 3 or 4 of a part, from different sides, on a
plain table. They are for measuring only and are not put on GitHub.

`goodmem.py` tests the graphics card's memory first and leaves out blocks that give wrong values; a faulty card otherwise
ruins the training without a message.

## How good it is (December 2026)

Right part among 155, with the app's own code:

| Test pictures | First | In the first five |
|---|---|---|
| 53 photos of Octopus parts | 50% | 77% |
| 74 drawn pictures of PlanetX parts | 86% | 100% |

These pictures are ELECFREAKS' and were used for testing only, never for training. With so few, differences of a few points
mean nothing.
