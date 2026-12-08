# Brickcraft Companion App design

## Intent
Standalone Android app: photograph a LEGO part, set or minifig, identify it online, keep a collection of models, search parts/sets by number. Separate from Brickcraft (which is not modified; another agent owns it). Export to Brickcraft comes last and is low priority.

## Goals
- Correct identification from a photo (top matches, user confirms; manual number search as fallback).
- Works as a complete app on its own: scan, search, collection of many models with part lists.
- Later: export selected models as one JSON (+ CSV, BrickLink wanted-list XML per model), format documented in README.

## Non-goals / anti-goals
- No offline recognition, cloud sync, accounts, or backend.
- No changes to Brickcraft. No 3D model reconstruction from a photo.
- Anti-goal: confident wrong IDs; the user always confirms a match.

## Constraints
- Android, Kotlin, local Room database.
- Brickognize (free, no key) for photo recognition of parts/sets/minifigs; photos leave the phone.
- Rebrickable (free API key, kept in an uncommitted local config) for number search and set contents.

## Approaches considered
1. Cloud recognition (Brickognize) - chosen: accurate, small app, needs internet.
2. On-device model - rejected: research project, worse accuracy.
3. Manual entry only - kept as fallback.

## Phases
1. Scan + recognition with confirm flow, plus part/set number search.
2. Collection of models with part lists (standalone app complete).
3. Export (JSON/CSV/XML) - last.

## Left to the builder
UI layout, database schema, JSON field names, Rebrickable-to-BrickLink colour mapping.
