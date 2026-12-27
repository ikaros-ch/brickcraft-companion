# Bundles and recognition implementation plan

> **For agentic workers:** use superpowers:executing-plans, task by task, test first.

**Goal:** Install `.brick` bundles, recognise their parts from a photo on the phone, and release it as 0.6.0.

**Architecture:** The phone draws every part of a bundle from 24 sides (`PartPainter`, plain Kotlin), a small image model
(`Embedder`, ONNX Runtime) turns each drawing into numbers, and those are kept per part, named by a hash of its 3D file.
A scan puts only the photo through the model and compares numbers. The app comes with the numbers of the Robotic bricks
bundle, made by the same Kotlin code on the PC, so nobody waits for that one.

**Spec:** docs/superpowers/specs/2026-12-27-look-export-bundles-design.md, section 3

## Global constraints
- minSdk 26; bundles are untrusted: same limits and name checks as the PC; only `.brick` files of GitHub releases are downloaded.
- Photos and confirmed scans never leave the phone through the recogniser. Bundle matches work offline.
- Model: DINOv2-small trained on the bundle's 3D models, int8, 23 MB. 24 views a part, 4 quarter turns of the photo,
  areas of 64 one-byte numbers, shortlist 25, 4 best views, areas weigh 2.
- New libraries: only `com.microsoft.onnxruntime` 1.32.0 (owner agreed).

## Review focus
- A damaged or hostile `.brick`: endless subfile loops, millions of triangles, numbers that are not numbers.
- The app is closed or the bundle is removed in the middle of learning: no half-learned part, no crash, it goes on later.
- An update of a bundle keeps what is still true: unchanged parts are not learned again.
- No connection while a bundle matches; a connection but nothing installed; both find nothing.
- Memory: a scan while learning, and a phone that cannot load the model, must not break LEGO scanning.

## Tasks
1. **Draw parts on the phone** - `recog/PartMesh.kt` (`readMesh(name, open): Mesh`), `recog/PartPainter.kt`
   (`paint(mesh, view): Picture`), `data/LdrawColors.kt`. Proof: score the photos against these drawings.
2. **Recognise** - `recog/Embedder.kt`, `recog/PartMemory.kt` (`Known`, file format), `recog/Finder.kt`
   (`find(photo): List<Found>`), `recog/PhotoCrop.kt`. Proof: the 53 + 74 test photos through the Kotlin code on the PC.
3. **Bundle store** - `bundle/BundleStore.kt` (install, remove, list), `bundle/BundleDownloads.kt` (list, newest, download).
4. **Learning** - `recog/Learner.kt`: after an install and at start, resumes, shows progress.
5. **Screens** - Bundles under More; bundle parts in Search; bundle palettes in Palettes; two groups in Scan; confirmed scans.
6. **Pipeline** - `training/` with the scripts, a README and one command from a new `.brick` to tested app files.
7. **Release** - all tests, independent review, 0.6.0, GitHub release with the APK.

Not in this release: pictures inside a `.brick` (needs a change to the PC app; recognition does not need them).
