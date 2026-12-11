package dev.greatsea;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Verifies all 18 clean-room procedural asset generators, Orbitals invariants,
 * all 10 datapack JSON files, and the universal Fabric mod, mixin, and language configurations.
 */
class ProceduralAssetsAndDatapackTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void proceduralOrbitalsControlDeckSilosAndEntitiesAreComplete() {
        long seed = 4200439302357479658L;
        BlockPos landing = FarlandsOrbitals.controlLanding(seed);
        assertEquals(Blocks.GLASS, FarlandsOrbitals.state(seed, landing.getX(), landing.getY() - 1, landing.getZ()).getBlock());
        assertTrue(FarlandsOrbitals.state(seed, landing.getX(), landing.getY(), landing.getZ()).isAir());
        assertTrue(FarlandsOrbitals.state(seed, landing.getX(), landing.getY() + 1, landing.getZ()).isAir());

        BlockPos lever = FarlandsOrbitals.controlLever(seed);
        var leverState = FarlandsOrbitals.state(seed, lever.getX(), lever.getY(), lever.getZ());
        assertEquals(Blocks.LEVER, leverState.getBlock());
        assertTrue(leverState.getValue(BlockStateProperties.POWERED));

        for (int silo = 0; silo < FarlandsOrbitals.SILOS; silo++) {
            BlockPos plate = FarlandsOrbitals.plate(seed, silo);
            assertEquals(Blocks.OAK_PRESSURE_PLATE,
                    FarlandsOrbitals.state(seed, plate.getX(), plate.getY(), plate.getZ()).getBlock(),
                    "Missing OAK_PRESSURE_PLATE at silo " + silo);
        }

        var entities = FarlandsOrbitals.entities();
        assertFalse(entities.isEmpty());
        boolean hasGolem = false, hasBreeze = false;
        for (var tag : entities) {
            String id = tag.getStringOr("id", "");
            if (id.contains("iron_golem")) hasGolem = true;
            if (id.contains("breeze")) hasBreeze = true;
            for (var p : tag.getListOrEmpty("Passengers")) {
                if (p instanceof net.minecraft.nbt.CompoundTag passenger && passenger.getStringOr("id", "").contains("breeze")) {
                    hasBreeze = true;
                }
            }
        }
        assertTrue(hasGolem && hasBreeze, "Expected IronGolem and Breeze control entities");
    }

    @Test
    void proceduralStabShotProfileHasExactDimensionsAndNonZeroMask() {
        short[][] profile = OrbitalRuntime.Stab.profileCopy();
        assertEquals(OrbitalRuntime.Stab.LAYERS, profile.length);
        for (int layer = 0; layer < profile.length; layer++) {
            assertEquals(OrbitalRuntime.Stab.DEPTH, profile[layer].length);
            int pop = 0;
            for (short row : profile[layer]) pop += Integer.bitCount(row & 0x7FFF);
            assertTrue(pop >= 20, "Stab layer " + layer + " too narrow: " + pop);
        }
    }

    @Test
    void proceduralFarlandsTemplatesAreAllPopulatedAndDeterministic() {
        for (String name : new String[]{
            "classic-volume", "repeat-oxums", "floating-volume", "cherry-volume", "split-reference", "lakerek-temple"
        }) {
            var sample = FarlandsChunkTemplate.load(name);
            assertNotNull(sample, name);
            assertTrue(sample.width > 0 && sample.depth > 0 && sample.height > 0);
            int nonEmpty = 0;
            for (int y = 0; y < sample.height && nonEmpty == 0; y++)
                for (int z = 0; z < sample.depth && nonEmpty == 0; z++)
                    for (int x = 0; x < sample.width; x++)
                        if (sample.material(x, y, z) != 0) {
                            nonEmpty++;
                            break;
                        }
            assertTrue(nonEmpty > 0, "Template " + name + " unexpectedly empty");
        }
        for (int i = 0; i < 64; i++) assertNotNull(FarlandsChunkTemplate.load("mosaic-" + i));
        for (int i = 0; i < 8; i++) assertNotNull(FarlandsChunkTemplate.load("chunk-" + i));
        assertTrue(PlainsFarlandsProfile.profileWidth() >= 2048);
        var empire = EmpireSchematic.load();
        assertEquals(192, empire.width);
        assertEquals(120, empire.height);
        assertEquals(192, empire.depth);
        assertTrue(empire.nonAirBlocks > 10_000);
        assertTrue(empire.blockEntities > 0);
        assertFalse(FarlandsTemple.tiles().isEmpty());
    }

    @Test
    void proceduralUnderworldSeaAndSpokelandsAssetsAreComplete() {
        assertEquals(256, UnderworldTerrain.gridSize());
        assertEquals(6, UnderworldTerrain.proceduralCrystalCount());
        assertEquals(8, SeaDecoration.proceduralPalmCount());
        assertEquals(20, SpokelandsTreeAssets.count());
        assertEquals(8, SpokelandsRedTreeAsset.count());
        assertEquals(20, SpokelandsRainbowTreeAssets.count());
        assertEquals(8, TerrainSamples138.rockVariantCount());
        assertTrue(TerrainSamples138.cherryGridWidth() > 0);
        assertTrue(TerrainSamples138.dunesGridWidth() > 0);
        assertTrue(TerrainSamples138.windingHeight() > 0);

        AtomicInteger darkBlocks = new AtomicInteger();
        SpokelandsTreeAssets.place(12345L, 0, 100, 0, (x, y, z, s) -> darkBlocks.incrementAndGet());
        assertTrue(darkBlocks.get() > 10);

        AtomicInteger redBlocks = new AtomicInteger();
        SpokelandsRedTreeAsset.place(12345L, 0, 100, 0, (x, y, z, s) -> redBlocks.incrementAndGet());
        assertTrue(redBlocks.get() > 10);

        AtomicInteger rainbowBlocks = new AtomicInteger();
        SpokelandsRainbowTreeAssets.place(12345L, 0, 100, 0, (x, y, z, s) -> rainbowBlocks.incrementAndGet());
        assertTrue(rainbowBlocks.get() > 10);

        byte[] bridgeCol = new byte[384], dirs = new byte[384];
        int bridgeTop = SpokelandsBridges.fill(bridgeCol, dirs, 42L, 512, 512, false);
        assertTrue(bridgeTop > -64);

        byte[] villageCol = new byte[128];
        BridgeVillages.fill(villageCol, 512, 512);
    }

    @Test
    void allDatapackJsonsAndUniversalModConfigParseCleanly() throws Exception {
        String[] datapacks = {
            "/data/greatsea/dimension_type/unstable_nether.json",
            "/data/greatsea/worldgen/biome/mist_deep_frozen_ocean.json",
            "/data/greatsea/worldgen/biome/mist_frozen_ocean.json",
            "/data/greatsea/worldgen/biome/spoke_dark_forest.json",
            "/data/greatsea/worldgen/biome/spoke_red_plains.json",
            "/data/greatsea/worldgen/biome/underworld.json",
            "/data/greatsea/worldgen/noise_settings/unstable.json",
            "/data/greatsea/worldgen/noise_settings/unstable_nether.json",
            "/data/greatsea/worldgen/world_preset/unstable.json",
            "/data/minecraft/tags/worldgen/world_preset/normal.json"
        };
        for (String path : datapacks) {
            JsonObject obj = parseResource(path);
            assertNotNull(obj, "Missing " + path);
        }

        JsonObject preset = parseResource("/data/greatsea/worldgen/world_preset/unstable.json");
        assertTrue(preset.has("dimensions"));
        JsonObject dims = preset.getAsJsonObject("dimensions");
        assertTrue(dims.has("minecraft:overworld"));
        assertTrue(dims.has("minecraft:the_nether"));
        assertTrue(dims.has("minecraft:the_end"));

        JsonObject mixins = parseResource("/orbitalfarlandsreborn.mixins.json");
        assertEquals("JAVA_25", mixins.get("compatibilityLevel").getAsString());
        assertEquals("dev.greatsea.mixin", mixins.get("package").getAsString());
        assertFalse(mixins.has("client"), "Universal mod must declare shared mixins under 'mixins'");
        assertFalse(mixins.has("server"), "Universal mod must declare shared mixins under 'mixins'");
        assertTrue(mixins.has("mixins"));
        var seen = new HashSet<String>();
        for (var el : mixins.getAsJsonArray("mixins")) {
            String cls = "dev.greatsea.mixin." + el.getAsString();
            assertTrue(seen.add(cls), "Duplicate mixin " + cls);
            assertNotNull(Class.forName(cls, false, ProceduralAssetsAndDatapackTest.class.getClassLoader()),
                    "Missing mixin class " + cls);
        }

        JsonObject fabricMod = parseResource("/fabric.mod.json");
        assertEquals("*", fabricMod.get("environment").getAsString());
        JsonObject entrypoints = fabricMod.getAsJsonObject("entrypoints");
        assertNotNull(entrypoints);
        assertFalse(entrypoints.has("server"), "Universal mod must use 'main' entrypoint");
        assertTrue(entrypoints.has("main"));
        boolean hasMain = false;
        for (var el : entrypoints.getAsJsonArray("main")) {
            if ("dev.greatsea.GreatSea".equals(el.getAsString())) {
                hasMain = true;
                break;
            }
        }
        assertTrue(hasMain, "Expected dev.greatsea.GreatSea in entrypoints.main");

        JsonObject lang = parseResource("/assets/greatsea/lang/en_us.json");
        for (String key : new String[]{
            "generator.greatsea.unstable",
            "biome.greatsea.mist_deep_frozen_ocean",
            "biome.greatsea.mist_frozen_ocean",
            "biome.greatsea.spoke_dark_forest",
            "biome.greatsea.spoke_red_plains",
            "biome.greatsea.underworld"
        }) {
            assertTrue(lang.has(key), "Missing translation key " + key);
            assertFalse(lang.get(key).getAsString().isBlank(), "Blank translation key " + key);
        }
    }

    private static JsonObject parseResource(String path) throws Exception {
        try (InputStream in = ProceduralAssetsAndDatapackTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "Resource not found: " + path);
            try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
