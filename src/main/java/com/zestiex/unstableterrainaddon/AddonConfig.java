package com.zestiex.unstableterrainaddon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Configuration and Unstable Terrain region-boundary reader for the addon. */
public final class AddonConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public boolean bottomFloorEnabled = true;
    public boolean stalagmitesEnabled = true;
    public boolean plainsVillageHousesEnabled = true;
    public int bottomFloorBaseY = -48;
    public int bottomFloorVariation = 6;
    public double stalagmiteColumnChance = 0.075;
    public double largeStalagmiteClusterChance = 0.018;
    public double houseChunkChance = 0.45;
    public int maxBottomFloorY = 48;
    public int minHeadroomForHouse = 12;

    public void validate() {
        stalagmiteColumnChance = clamp01(stalagmiteColumnChance);
        largeStalagmiteClusterChance = clamp01(largeStalagmiteClusterChance);
        houseChunkChance = clamp01(houseChunkChance);
        if (bottomFloorBaseY < -58 || bottomFloorBaseY > 20) {
            bottomFloorBaseY = -48;
        }
        if (bottomFloorVariation < 0 || bottomFloorVariation > 14) {
            bottomFloorVariation = 6;
        }
        if (maxBottomFloorY < -56 || maxBottomFloorY > 64) {
            maxBottomFloorY = 48;
        }
        if (minHeadroomForHouse < 9 || minHeadroomForHouse > 48) {
            minHeadroomForHouse = 12;
        }
    }

    private static double clamp01(double value) {
        if (Double.isNaN(value)) return 0.0;
        return Math.max(0.0, Math.min(1.0, value));
    }

    public static AddonConfig load(Path configDir) {
        Path path = configDir.resolve("unstableterrainaddon.json");
        try {
            AddonConfig config;
            if (Files.exists(path)) {
                config = GSON.fromJson(Files.readString(path), AddonConfig.class);
                if (config == null) config = new AddonConfig();
            } else {
                config = new AddonConfig();
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(config));
            }
            config.validate();
            return config;
        } catch (IOException | RuntimeException e) {
            UnstableTerrainAddon.LOGGER.warn("Could not load {}; using defaults.", path, e);
            AddonConfig defaults = new AddonConfig();
            defaults.validate();
            return defaults;
        }
    }

    /** Mirrors Unstable Terrain's Spokelands Bridges boundary, reading unstableterrain-farlands.json if present. */
    public record RegionBounds(int entryBoundary, int bridgesStart, int bridgesEnd) {
        public static final int DEFAULT_ENTRY_BOUNDARY = 12_550_821;
        public static final int[] DEFAULT_SPOKELANDS_WIDTHS = {
                12000, 18000, 28000, 18000, 18000, 24000, 22000, 18000, 24000
        };
        private static final int BRIDGES_ORDINAL = 5;

        public static RegionBounds defaults() {
            return fromWidths(DEFAULT_ENTRY_BOUNDARY, DEFAULT_SPOKELANDS_WIDTHS);
        }

        public static RegionBounds fromWidths(int entryBoundary, int[] widths) {
            int start = 0;
            for (int i = 0; i < BRIDGES_ORDINAL; i++) {
                start += Math.max(256, widths[i]);
            }
            int end = start + Math.max(256, widths[BRIDGES_ORDINAL]);
            return new RegionBounds(entryBoundary, start, end);
        }

        public static RegionBounds load(Path configDir) {
            Path farlandsCfg = configDir.resolve("unstableterrain-farlands.json");
            if (!Files.exists(farlandsCfg)) return defaults();
            try {
                JsonObject obj = JsonParser.parseString(Files.readString(farlandsCfg)).getAsJsonObject();
                int boundary = obj.has("entryBoundary") ? obj.get("entryBoundary").getAsInt() : DEFAULT_ENTRY_BOUNDARY;
                if (boundary < 1024 || boundary > 29_000_000) boundary = DEFAULT_ENTRY_BOUNDARY;
                int[] widths = DEFAULT_SPOKELANDS_WIDTHS.clone();
                if (obj.has("spokelandsWidths") && obj.get("spokelandsWidths").isJsonArray()) {
                    var arr = obj.getAsJsonArray("spokelandsWidths");
                    if (arr.size() >= 6) {
                        for (int i = 0; i < Math.min(widths.length, arr.size()); i++) {
                            widths[i] = arr.get(i).getAsInt();
                        }
                    }
                }
                return fromWidths(boundary, widths);
            } catch (IOException | RuntimeException e) {
                UnstableTerrainAddon.LOGGER.warn("Could not read {}; using default Spokelands Bridges bounds.", farlandsCfg, e);
                return defaults();
            }
        }
    }
}
