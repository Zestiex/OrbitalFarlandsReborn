package com.zestiex.unstableterrainaddon;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AddonMetadataTest {
    @Test
    void fabricModJsonTargetsUniversalAddonWithNoMixins() throws Exception {
        try (InputStream in = AddonMetadataTest.class.getResourceAsStream("/fabric.mod.json")) {
            assertNotNull(in, "Missing fabric.mod.json");
            JsonObject mod = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("unstableterrainaddon", mod.get("id").getAsString());
            assertEquals("*", mod.get("environment").getAsString());
            assertFalse(mod.has("mixins"));
            JsonObject entrypoints = mod.getAsJsonObject("entrypoints");
            assertTrue(entrypoints.has("main"));
            assertFalse(entrypoints.has("server"));
            assertEquals("com.zestiex.unstableterrainaddon.UnstableTerrainAddon",
                    entrypoints.getAsJsonArray("main").get(0).getAsString());
            assertFalse(mod.has("suggests"));
            assertTrue(mod.getAsJsonObject("depends").has("unstableterrain"));
        }
    }

    @Test
    void addonConfigAndRegionBoundsLoadCleanly(@TempDir Path dir) throws Exception {
        AddonConfig created = AddonConfig.load(dir);
        assertTrue(created.enabled);
        assertTrue(created.stalagmitesEnabled);
        assertTrue(created.plainsVillageHousesEnabled);
        assertTrue(Files.exists(dir.resolve("unstableterrainaddon.json")));

        Files.writeString(dir.resolve("unstableterrain-farlands.json"), """
                {
                  "entryBoundary": 500000,
                  "spokelandsWidths": [1000, 1000, 1000, 1000, 1000, 2000, 1000, 1000, 1000]
                }
                """);
        AddonConfig.RegionBounds bounds = AddonConfig.RegionBounds.load(dir);
        assertEquals(500_000, bounds.entryBoundary());
        assertEquals(5_000, bounds.bridgesStart());
        assertEquals(7_000, bounds.bridgesEnd());
    }
}
