# Fabric 26.3 Server-Side Mod Template

A minimal, ready-to-build **server-side only** Fabric mod template for **Minecraft 26.3** (Java 25, Fabric Loom, Fabric API, JUnit 5, and GitHub Actions CI).

## Stack

- **Minecraft**: `26.3` (unobfuscated server jar via `loom.serverOnlyMinecraftJar()`)
- **Java**: `25` (auto-provisioned via Gradle Foojay toolchain resolver)
- **Fabric Loader**: `0.20.1`
- **Fabric Loom**: `1.19-SNAPSHOT`
- **Fabric API**: `0.169.0+26.3`
- **Gradle**: `9.8.2`
- **Testing**: JUnit 5 (`5.11.4`)

## Quick Start (Using This Template)

1. Click **Use this template** on GitHub to create your new repository, then clone it.
2. Update the mod identifiers and metadata:
   - `gradle.properties`: set `mod_id`, `mod_name`, `group`, and `version`
   - `settings.gradle`: set `rootProject.name` to match `mod_id`
   - `src/main/resources/fabric.mod.json`: update `description`, `authors`, `contact.sources`, and `entrypoints.server`
   - Rename `src/main/resources/template_mod.mixins.json` to `<mod_id>.mixins.json` and update its `package`
   - Rename the Java package `com.zestiex.templatemod` and `TemplateMod` class (and update `TemplateMod.MOD_ID`)
3. Build and test:
   ```bash
   ./gradlew build
   ```
   The compiled jar is output to `build/libs/<mod_id>-<version>.jar`.

## Useful Commands

```bash
# Compile, run JUnit tests, and assemble the mod jar
./gradlew build

# Run unit tests only
./gradlew test

# Launch a local Fabric dedicated server for testing
./gradlew runServer
```

## Server-Only Configuration

This template enforces server-side execution in two places:
- `build.gradle`: `loom { serverOnlyMinecraftJar() }` compiles against the dedicated server jar only (preventing accidental client-only class imports).
- `src/main/resources/fabric.mod.json`: `"environment": "server"` and `"entrypoints": { "server": [...] }` ensure the mod only loads on dedicated servers (using `DedicatedServerModInitializer`).
- `src/main/resources/template_mod.mixins.json`: place server mixins inside the `"server"` array.

## License

MIT — see [LICENSE](LICENSE).
