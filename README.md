# Orbital Farlands Reborn

A **Fabric 26.3** port of the MIT-licensed **Unstable Terrain / Great Sea** world-generation and gameplay mod (`orbitalfarlandsreborn`, providing `unstableterrain` and `greatsea`) supporting **both singleplayer and dedicated servers**.

When hosted on a dedicated server (or Open to LAN), vanilla Minecraft **26.3** clients can still connect directly with **no client mods required**.

## Credits & License

- **Original Project & Authors**: **BxltRust / Wulfees ([Wlfiess](https://github.com/Wlfiess/unstable-terrain))** and the **Great Sea contributors**
- **Upstream Repository**: https://github.com/Wlfiess/unstable-terrain
- **Minecraft 26.3 Port**: **Zestiex**
- **License**: **MIT License** — see [`LICENSE`](LICENSE). All code and clean-room procedural generators in this repository are original MIT-licensed Java sources; no proprietary upstream binaries or third-party assets are included.

## Singleplayer Setup

1. Install **Fabric Loader** `0.20.1+` and **Fabric API** for **Minecraft 26.3** on Java **25**.
2. Build or download the mod JAR (`build/libs/orbitalfarlandsreborn-1.0.0.jar`) and place it in your client's `mods/` directory.
3. In **Create New World → World**, set **World Type** to **Unstable** (`greatsea:unstable`).

## Dedicated Server Setup

1. Install **Fabric Loader** `0.20.1+` and **Fabric API** for **Minecraft 26.3** on Java **25**.
2. Build or download the mod JAR (`build/libs/orbitalfarlandsreborn-1.0.0.jar`) and place it in the server's `mods/` directory.
3. In `server.properties`, set the level preset before generating a fresh world:

```properties
level-type=greatsea\:unstable
```

4. Join with any unmodified vanilla Minecraft 26.3 client (or a client with the mod installed).

## World Regions & Server Features

### Overworld (`greatsea:unstable`)
- **The Mist** — Frozen northern mainland region centered near `(739, -105599)` with snowfall, surface frost, interior shelter detection, and per-player server view-distance clamping for unmodified vanilla clients.
- **Great Sea** — Rounded square ocean ring spanning `250,000` to `3,000,000` from spawn with `Y=200` sea level, smooth beaches, palm trees, underwater kelp, and adjusted ocean structure distribution.
- **Amplified Belt** — High-relief amplified terrain region integrated into the mainland.
- **Farlands (`+X` / `+Z` faces starting at `|X|` or `|Z| >= 12,550,821`)** — 17 sequential worldgen stages:
  `plains`, `repeating`, `floating`, `gravel`, `spikes`, `gravel_after_spikes`, `split` (with Lakerek Temple landmark), `cherry`, `plains_hills`, `sand_dunes`, `sand_farlands`, `corrupted`, `orbitals`, `chunks`, `decay`, `water`, and `skygrid`.
- **Spokelands (`-X` / `-Z` faces)** — 9 sequential regions:
  `plains`, `flower_hills`, `red_plains`, `winding`, `dark_forest` (with server-managed blindness atmosphere), `bridges` (with bridge villages), `rainbow_forest`, `sand_lands`, and `sculk_forest`.

### Nether / Underworld (`greatsea:unstable_nether`)
- Expanded Nether vertical range (`Y = -320` to `255`), placing the **Underworld** below `Y = -128` (`greatsea:underworld` biome) with custom crystal formations, entry-drop fall protection, and optional automatic Adventure mode (`underworldAdventure`).

### Orbitals & Farlands Gameplay
- **Orbital Array** — Control platform with arming lever, Breeze & Iron Golem guardians, accelerated day/sky cycle while armed, and **100** launch silos (`Stab Shot` / `Nuke Shot`) supporting fishing-rod pearl-stasis charging.
- **Farlands Region Isolation** — Server-tracked per-region Ender Chest inventories, separate Farlands coordinates/respawns, and configurable firework/portal restrictions (`gameplay.properties`).

## Operator Commands

All commands require operator / gamemaster permission:

- `/unstableterrain` — Show active world type, current Farlands/Spokelands stage, depth, and rules.
- `/unstableterrain settings` — Inspect or toggle persistent rules: `mobSpawning`, `farlandsFireworks`, `underworldAdventure`, `farlandsPortals`.
- `/unstableterrain orbitalpull` — Operator simulation for testing Orbital rod pearl-stasis charging.
- `/farlands list` | `/farlands <name>` — List or teleport to any of the 17 Farlands stages (`plains` through `skygrid`).
- `/spokelands list` | `/spokelands <name> [north|west]` — List or teleport to any of the 9 Spokelands regions.
- `/greatsea list` | `/greatsea [beach|ocean|outer_beach]` — List or teleport to Great Sea zones.
- `/amplified` | `/underworld` | `/mist` — Teleport to Amplified terrain, the Underworld, or the Mist.

## Clean-Room Procedural Assets

Upstream non-MIT binary datasets and schematics are excluded from this repository. Clean-room Java generators synthesize all 18 terrain heightfields, Farlands profiles/templates (`classic-volume`, `repeat-oxums`, `floating-volume`, `cherry-volume`, `split-reference`, `lakerek-temple`, `orbitals`, mosaic/chunk tiles, Prince Zam Empire), palm/Spokelands trees, Underworld height grid and crystals, and Stab Shot explosion profiles at startup while still supporting optional local resource-pack overrides.

## Building & Testing

Requires **Java 25**:

```bash
./gradlew clean test build
```

Built artifacts are placed in `build/libs/`.

## Releasing

Automated builds and GitHub Releases are handled by [`.github/workflows/release.yml`](.github/workflows/release.yml):

### Option 1: Push a Version Tag
1. Ensure `version` in `gradle.properties` matches the release artifact version.
2. Create and push a `v*` tag (must match `v[0-9]*`, for example `v1.0.0`):
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

### Option 2: Manual Dispatch from GitHub Actions
1. Open **Actions → Release → Run workflow** in GitHub.
2. Optional inputs:
   - **`tag`**: Override the release tag (defaults to `v<version>` read from `gradle.properties`, e.g., `v1.0.0`). Must begin with `v[0-9]`.
   - **`prerelease`**: Mark the GitHub Release as a prerelease (`false` by default).

The workflow runs `./gradlew clean test build`, verifies `build/libs/<mod_id>-<version>.jar` and `-sources.jar`, and publishes the GitHub Release with attached JARs, compatibility/installation notes, and auto-generated changelog notes.

