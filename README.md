# Unstable Terrain Addon

A lightweight **Fabric 26.3** addon (`unstableterrainaddon`) that runs alongside **Unstable Terrain** in **both singleplayer and dedicated servers** (no client mod required when joining a dedicated server) to enhance and fix world generation.

## Features

### Spokelands Bridges Bottom Generation Fix
Runs automatically as new chunks are generated inside the **Spokelands Bridges** region (`greatsea:unstable` Overworld, negative `-X`/`-Z` face, `minecraft:dripstone_caves`):

- **Solid Cavern Bottom Floor** — Replaces the open void beneath the suspended dripstone towers with a continuous, bedrock-backed undulating stone/deepslate/dripstone floor (`Y = -54..-42` by default) without overwriting the towers themselves.
- **Bottom Cavern Stalagmites** — Populates the bottom cavern floor (never high mossy tower ledges) with tall `DRIPSTONE_BLOCK` stalagmite cones, multi-segment `POINTED_DRIPSTONE` spires (`UP`), and scattered floor dripstone spikes while preserving clearance under overhead bridges and ceilings.
- **Plains Village Houses on Solid Stone Bases** — Places varied Plains-style village houses (small cottage, medium house, library, mason house, and smithy workshop with village loot chests, beds, doors, and workstations) seated on full-depth **stone & cobblestone foundations** with descending entry stairs down to the cavern floor.

## Installation

1. Install **Fabric Loader** `0.20.1+` and **Fabric API** for **Minecraft 26.3** on Java **25**.
2. Install **Unstable Terrain** alongside **Unstable Terrain Addon** (`build/libs/unstableterrainaddon-1.0.0.jar`) in your `mods/` folder (client `mods/` for singleplayer, or server `mods/` for dedicated servers).
3. On dedicated servers, vanilla Minecraft 26.3 clients can connect without installing this addon.

## Configuration & Commands

Configuration is stored at `config/unstableterrainaddon.json` and created automatically on first launch. If `config/unstableterrain-farlands.json` is present, its `entryBoundary` and `spokelandsWidths` are read automatically so custom region distances are respected.

Operator commands (`/unstableterrainaddon`, permission level 2):
- `/unstableterrainaddon status` — Show current config, Bridges bounds, and whether the player is in Spokelands Bridges.
- `/unstableterrainaddon fixchunk` — Re-run the Bridges bottom fix on the player's current chunk (only applies in Spokelands Bridges).
- `/unstableterrainaddon fixarea [radius]` — Retrofit a square of already-generated Spokelands Bridges chunks (`radius` 1–4, default 2) around the player.
- `/unstableterrainaddon reload` — Reload `config/unstableterrainaddon.json` and region bounds from disk.

## Building & Testing

Requires **Java 25+**:

```bash
./gradlew clean test build
```

Built JARs are output to `build/libs/`:
- `unstableterrainaddon-1.0.0.jar`
- `unstableterrainaddon-1.0.0-sources.jar`

## Releasing

Automated builds and GitHub Releases are handled by [`.github/workflows/release.yml`](.github/workflows/release.yml) on `v*` tag pushes or manual `workflow_dispatch`.
