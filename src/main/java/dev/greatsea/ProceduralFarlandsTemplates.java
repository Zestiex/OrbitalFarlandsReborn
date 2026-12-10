package dev.greatsea;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Original procedural builders replacing omitted third-party Farlands reference volumes
 * (`classic-volume`, `repeat-oxums`, `floating-volume`, `cherry-volume`, `split-reference`,
 * `mosaic-0..63`, `chunk-0..7`, `lakerek-temple`, and `orbitals`).
 */
final class ProceduralFarlandsTemplates {
    private ProceduralFarlandsTemplates() {}

    static final int[] ORBITAL_PLATE_COLUMNS = {131, 231, 331, 431, 531, 631, 731, 831, 931, 1741};

    private static final class Palette {
        final List<Byte> cats = new ArrayList<>();
        final List<String> descs = new ArrayList<>();
        final Map<String, Character> index = new LinkedHashMap<>();

        Palette() {
            add(0, "{\"Name\":\"minecraft:air\"}");
        }

        char add(int category, String json) {
            String key = category + "|" + json;
            Character existing = index.get(key);
            if (existing != null) return existing;
            char idx = (char) descs.size();
            cats.add((byte) category);
            descs.add(json);
            index.put(key, idx);
            return idx;
        }

        char block(int category, String name) {
            return add(category, "{\"Name\":\"" + name + "\"}");
        }

        byte[] categories() {
            byte[] arr = new byte[cats.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = cats.get(i);
            return arr;
        }

        String[] descriptions() {
            return descs.toArray(String[]::new);
        }
    }

    static FarlandsChunkTemplate create(String name) {
        return switch (name) {
            case "classic-volume" -> classicVolume();
            case "repeat-oxums" -> repeatOxums();
            case "floating-volume" -> floatingVolume();
            case "cherry-volume" -> cherryVolume();
            case "split-reference" -> splitReference();
            case "lakerek-temple" -> lakerekTemple();
            case "orbitals" -> orbitals();
            default -> {
                if (name.startsWith("mosaic-")) {
                    int id = Integer.parseInt(name.substring("mosaic-".length()));
                    yield mosaicTile(id, id & 7);
                }
                if (name.startsWith("chunk-")) {
                    int biomeId = Integer.parseInt(name.substring("chunk-".length()));
                    yield mosaicTile(100 + biomeId, biomeId & 7);
                }
                throw new IllegalArgumentException("Unknown Farlands template: " + name);
            }
        };
    }

    private static int cellIdx(int width, int depth, int x, int y, int z) {
        return (y * depth + z) * width + x;
    }

    private static FarlandsChunkTemplate classicVolume() {
        int w = 64, d = 64, bottom = -64, h = 320;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char deep = p.block(2, "minecraft:deepslate");
        char dirt = p.block(3, "minecraft:dirt");
        char grass = p.block(4, "minecraft:grass_block");
        char bedrock = p.block(10, "minecraft:bedrock");
        char[] cells = new char[w * d * h];
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                double n = SeaTerrain.noise(7101L, x, z, 24);
                int topY = 128 + (int) Math.round(48 * n);
                for (int y = bottom; y < bottom + h; y++) {
                    char c = 0;
                    if (y == bottom) c = bedrock;
                    else if (y <= topY) {
                        double cave = FarlandsNatural.gradient2(7102L, z / 5.5, y / 5.5);
                        if (cave > -0.35 || y < -56) {
                            if (y == topY) c = grass;
                            else if (y > topY - 4) c = dirt;
                            else c = y < 0 ? deep : stone;
                        }
                    }
                    cells[cellIdx(w, d, x, y - bottom, z)] = c;
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    private static FarlandsChunkTemplate repeatOxums() {
        int w = 16, d = 256, bottom = -64, h = 320;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char deep = p.block(2, "minecraft:deepslate");
        char dirt = p.block(3, "minecraft:dirt");
        char grass = p.block(4, "minecraft:grass_block");
        char water = p.block(8, "minecraft:water");
        char bedrock = p.block(10, "minecraft:bedrock");
        char[] cells = new char[w * d * h];
        for (int z = 0; z < d; z++) {
            // Smooth roof & gallery ripples repeating smoothly along travel-16 axis x
            double zCoord = Math.cos(Math.PI * z / (d - 1)) * 18.0;
            for (int y = bottom; y < bottom + h; y++) {
                boolean solid;
                if (y <= -60) solid = true;
                else if (y > 224) solid = false;
                else {
                    double ridge = FarlandsNatural.gradient2(8201L, zCoord + z * 0.14, y / 6.2);
                    double fine = 0.35 * FarlandsNatural.gradient2(8202L, z * 0.25, y / 3.1);
                    double roofCut = y > 170 ? -(y - 170) / 14.0 : 0.08;
                    solid = (ridge + fine + roofCut) > 0;
                }
                for (int x = 0; x < w; x++) {
                    char c = 0;
                    if (y <= -60) c = y == -60 ? bedrock : water;
                    else if (solid) c = y < 0 ? deep : stone;
                    cells[cellIdx(w, d, x, y - bottom, z)] = c;
                }
            }
            // Skin exposed shelves
            for (int y = 255; y >= -59; y--) {
                int idx = cellIdx(w, d, 0, y - bottom, z);
                if (cells[idx] != stone && cells[idx] != deep) continue;
                boolean top = y == 255 || cells[cellIdx(w, d, 0, y + 1 - bottom, z)] == 0;
                if (top) {
                    for (int x = 0; x < w; x++) {
                        cells[cellIdx(w, d, x, y - bottom, z)] = grass;
                        for (int k = 1; k <= 3 && y - k >= -59; k++) {
                            int below = cellIdx(w, d, x, y - k - bottom, z);
                            if (cells[below] == stone || cells[below] == deep) cells[below] = dirt;
                        }
                    }
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    private static FarlandsChunkTemplate floatingVolume() {
        int w = 64, d = 64, bottom = -64, h = 320;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char grass = p.block(4, "minecraft:grass_block");
        char[] cells = new char[w * d * h];
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                double n = SeaTerrain.noise(7301L, x, z, 20);
                int topY = 96 + (int) Math.round(18 * n);
                int botY = 64 + (int) Math.round(10 * n);
                for (int y = botY; y <= topY; y++) {
                    cells[cellIdx(w, d, x, y - bottom, z)] = y == topY ? grass : stone;
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    private static FarlandsChunkTemplate cherryVolume() {
        int w = 64, d = 64, bottom = -64, h = 320;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char deep = p.block(2, "minecraft:deepslate");
        char dirt = p.block(3, "minecraft:dirt");
        char grass = p.block(4, "minecraft:grass_block");
        char bedrock = p.block(10, "minecraft:bedrock");
        char[] cells = new char[w * d * h];
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                double h1 = SeaTerrain.noise(7401L, x, z, 28);
                double h2 = SeaTerrain.noise(7402L, x, z, 11);
                int topY = 82 + (int) Math.round(24 * h1 + 8 * h2);
                for (int y = bottom; y <= topY; y++) {
                    char c = y <= -60 ? bedrock : y == topY ? grass : y >= topY - 3 ? dirt : y < 0 ? deep : stone;
                    cells[cellIdx(w, d, x, y - bottom, z)] = c;
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    private static FarlandsChunkTemplate splitReference() {
        int w = 512, d = 512, bottom = -64, h = 272;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char dirt = p.block(3, "minecraft:dirt");
        char grass = p.block(4, "minecraft:grass_block");
        char[] cells = new char[w * d * h];
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                // Lower continuous terrace shelf (y = 160..173)
                for (int y = 160; y <= 173; y++) {
                    char c = y == 173 ? grass : y >= 171 ? dirt : stone;
                    cells[cellIdx(w, d, x, y - bottom, z)] = c;
                }
                // Upper cantilevered radial/sectoral shelf (y = 184..upperTop), leaving 174..183 air
                double dx = x - 256, dz = z - 256;
                double sector = 0.5 + 0.5 * Math.cos(Math.atan2(dz, dx) * 4.0 + 0.25);
                double wave = 0.5 + 0.5 * SeaTerrain.noise(7501L, x, z, 48);
                if (sector > 0.22) {
                    int upperTop = Math.min(203, 186 + (int) Math.round(
                            10.0 * sector + 7.0 * (1.0 - Math.pow(sector, 4)) * wave));
                    for (int y = 184; y <= upperTop; y++) {
                        char c = y == upperTop ? grass : y >= upperTop - 2 ? dirt : stone;
                        cells[cellIdx(w, d, x, y - bottom, z)] = c;
                    }
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    private static FarlandsChunkTemplate mosaicTile(int variant, int biomeId) {
        int w = 16, d = 16, bottom = -64, h = 320;
        Palette p = new Palette();
        char stone = p.block(1, "minecraft:stone");
        char deep = p.block(2, "minecraft:deepslate");
        char dirt = p.block(3, "minecraft:dirt");
        char grass = p.block(4, "minecraft:grass_block");
        char sand = p.block(5, "minecraft:sand");
        char bedrock = p.block(10, "minecraft:bedrock");
        // Marker blocks align FarlandsChunkTemplate's automatic biome index detector with biomeId (0..7)
        String[] markers = {
                "minecraft:grass_block", "minecraft:oak_log", "minecraft:birch_log", "minecraft:jungle_log",
                "minecraft:snow", "minecraft:spruce_log", "minecraft:dark_oak_log", "minecraft:poppy"
        };
        int markerCat = switch (biomeId) {
            case 4 -> 28;
            case 7 -> 30;
            case 0 -> 4;
            default -> 14;
        };
        char marker = p.block(markerCat, markers[biomeId]);
        char[] cells = new char[w * d * h];
        long hSeed = 7600L + variant * 131L;
        int baseHeight = 68 + (variant % 7) * 5;
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                int topY = baseHeight + (int) Math.round(4 * SeaTerrain.noise(hSeed, x, z, 8));
                for (int y = bottom; y <= topY; y++) {
                    char c = y <= -60 ? bedrock : y == topY ? (variant % 9 == 8 ? sand : grass)
                            : y > topY - 4 ? dirt : y < 0 ? deep : stone;
                    cells[cellIdx(w, d, x, y - bottom, z)] = c;
                }
                if (biomeId != 0 && x >= 6 && x <= 9 && z >= 6 && z <= 9) {
                    int countY = biomeId == 4 ? 10 : 4;
                    for (int dy = 1; dy <= countY && topY + dy < bottom + h; dy++) {
                        cells[cellIdx(w, d, x, topY + dy - bottom, z)] = marker;
                    }
                }
            }
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    /** Procedural Grand Farlands Temple (228 x 158 x 96) seated cleanly at BASE_Y = 169 with radius 79 base. */
    private static FarlandsChunkTemplate lakerekTemple() {
        int w = 228, d = 158, bottom = 0, h = 96;
        Palette p = new Palette();
        char stoneBrick = p.block(41, "minecraft:stone_bricks");
        char crackedBrick = p.block(41, "minecraft:cracked_stone_bricks");
        char smoothStone = p.block(41, "minecraft:smooth_stone");
        char sandstone = p.block(41, "minecraft:cut_sandstone");
        char pillar = p.block(41, "minecraft:quartz_pillar");
        char deepslate = p.block(41, "minecraft:polished_deepslate");
        char gold = p.block(41, "minecraft:gold_block");
        char lantern = p.block(41, "minecraft:sea_lantern");
        char glass = p.block(41, "minecraft:cyan_stained_glass");
        char chest = p.add(41, "{\"Name\":\"minecraft:chest\",\"Properties\":{\"facing\":\"west\"}}");
        char[] cells = new char[w * d * h];

        int cx = 114, cz = 79;
        // Circular plinth & stepped ziggurat pyramid inside radius 79
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                double dx = x - cx, dz = z - cz;
                double r = Math.hypot(dx, dz);
                if (r > 79.0) continue;
                // Ground slab y = 0..2
                for (int y = 0; y <= 2; y++) {
                    cells[cellIdx(w, d, x, y, z)] = y == 2 ? smoothStone : deepslate;
                }
                // Perimeter colonnade ring at radius 64..70
                if (r >= 64.0 && r <= 70.0) {
                    int angleBucket = Math.floorMod((int) Math.round(Math.atan2(dz, dx) * 16 / Math.PI), 4);
                    if (angleBucket == 0) {
                        for (int y = 3; y <= 14; y++) {
                            cells[cellIdx(w, d, x, y, z)] = y >= 13 ? gold : pillar;
                        }
                    }
                    if (r >= 65.5 && r <= 68.5) {
                        cells[cellIdx(w, d, x, 15, z)] = sandstone;
                    }
                }
                // Stepped pyramid core within |dx|<=44, |dz|<=44
                int adx = (int) Math.abs(dx), adz = (int) Math.abs(dz);
                int boxDist = Math.max(adx, adz);
                if (boxDist <= 44) {
                    int tierHeight = Math.min(48, 3 + (44 - boxDist) + 2);
                    // Hollow inner sanctum
                    boolean innerSanctum = boxDist <= 20;
                    for (int y = 3; y <= tierHeight; y++) {
                        boolean entranceOpening = (adx <= 4 || adz <= 4) && y >= 3 && y <= 10;
                        if (innerSanctum && y >= 3 && y <= 24) continue;
                        if (entranceOpening && boxDist >= 18) continue;
                        boolean shell = y == tierHeight || boxDist == 44 - (y - 3);
                        cells[cellIdx(w, d, x, y, z)] = shell
                                ? ((x + z) % 5 == 0 ? crackedBrick : stoneBrick)
                                : deepslate;
                    }
                    if (adx <= 3 && adz <= 3) {
                        int spireY = Math.min(84, 52 + (3 - boxDist) * 8);
                        for (int y = 45; y <= spireY; y++) {
                            cells[cellIdx(w, d, x, y, z)] = y > 72 ? gold : (y % 4 == 0 ? lantern : glass);
                        }
                    }
                }
            }
        }
        // Inner sanctuary altar & treasure chest
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                cells[cellIdx(w, d, cx + dx, 3, cz + dz)] = (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) ? gold : lantern;
            }
        }
        cells[cellIdx(w, d, cx + 2, 4, cz)] = chest;
        cells[cellIdx(w, d, cx, 4, cz + 2)] = chest;
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }

    /**
     * Procedural Orbital array (140 x 1750 x 130):
     * - Glass landing pad at (a=15, y=103, b=19) directly under controlLanding (a=15, y=104, b=19)
     * - Powered lever at (a=16, y=104, b=19) resting on iron block at y=103 (flipped off -> powers Orbitals ON)
     * - Unlit control sign & redstone lamp at platform
     * - Oak pressure plates at (a=106, y=81, b) for every template column mapped by sourceColumn (131..931, 1741)
     */
    private static FarlandsChunkTemplate orbitals() {
        int w = 142, d = 1786, bottom = 0, h = 137;
        Palette p = new Palette();
        char iron = p.block(42, "minecraft:iron_block");
        char smoothQuartz = p.block(42, "minecraft:smooth_quartz");
        char deepslate = p.block(42, "minecraft:polished_deepslate");
        char prismarine = p.block(42, "minecraft:dark_prismarine");
        char glass = p.block(42, "minecraft:glass");
        char cyanGlass = p.block(42, "minecraft:cyan_stained_glass");
        char lamp = p.add(42, "{\"Name\":\"minecraft:redstone_lamp\",\"Properties\":{\"lit\":\"false\"}}");
        char lever = p.add(42, "{\"Name\":\"minecraft:lever\",\"Properties\":{\"face\":\"floor\",\"facing\":\"west\",\"powered\":\"true\"}}");
        char plate = p.block(42, "minecraft:oak_pressure_plate");
        char beacon = p.block(42, "minecraft:sea_lantern");
        char[] cells = new char[w * d * h];

        // 1. Longitudinal Spine, Walkways, Upper Trusses, Cross-Girders & 2-Wide Ring Arches
        for (int b = 19; b < d; b++) {
            for (int a = 18; a <= 22; a++) {
                cells[cellIdx(w, d, a, 79, b)] = deepslate;
            }
            for (int a = 104; a <= 108; a++) {
                cells[cellIdx(w, d, a, 79, b)] = deepslate;
            }
            for (int a = 20; a <= 21; a++) {
                cells[cellIdx(w, d, a, 112, b)] = deepslate;
            }
            for (int a = 105; a <= 106; a++) {
                cells[cellIdx(w, d, a, 112, b)] = deepslate;
            }
            cells[cellIdx(w, d, 20, 80, b)] = (b % 10 == 0) ? beacon : iron;
            cells[cellIdx(w, d, 106, 80, b)] = (b % 10 == 0) ? beacon : iron;

            if (b % 10 == 0) {
                for (int a = 20; a <= 106; a++) {
                    cells[cellIdx(w, d, a, 79, b)] = deepslate;
                    cells[cellIdx(w, d, a, 112, b)] = deepslate;
                }
            }

            if (b % 25 == 0 || b % 25 == 1) {
                for (int theta = 0; theta < 180; theta++) {
                    double ang = (theta / 180.0) * Math.PI * 2;
                    int ra = 66 + (int) Math.round(44 * Math.cos(ang));
                    int ry = 65 + (int) Math.round(48 * Math.sin(ang));
                    if (ra >= 4 && ra < w - 4 && ry >= 4 && ry < h - 4) {
                        cells[cellIdx(w, d, ra, ry, b)] = (theta % 12 == 0) ? beacon : deepslate;
                    }
                }
            }
        }

        // Continuous Service Track (a=14, y=80..81, b=37..d-1)
        for (int b = 37; b < d; b++) {
            cells[cellIdx(w, d, 14, 80, b)] = deepslate;
            cells[cellIdx(w, d, 14, 81, b)] = iron;
        }

        // 2. Central Orbital Control Deck around b = 19, a = 11..25, y = 102..108
        for (int b = 14; b <= 24; b++) {
            for (int a = 11; a <= 25; a++) {
                boolean rim = a == 11 || a == 25 || b == 14 || b == 24;
                cells[cellIdx(w, d, a, 102, b)] = iron;
                cells[cellIdx(w, d, a, 103, b)] = rim ? deepslate : ((a == 15 && b == 19) ? glass : smoothQuartz);
                if (rim) {
                    cells[cellIdx(w, d, a, 104, b)] = cyanGlass;
                }
            }
        }
        // Inclined stairway connecting y=103 control deck at b=20..43 down to spine y=80 at a=20..21
        for (int step = 0; step <= 23; step++) {
            int sy = 103 - step;
            int sb = 20 + step;
            cells[cellIdx(w, d, 20, sy, sb)] = smoothQuartz;
            cells[cellIdx(w, d, 21, sy, sb)] = smoothQuartz;
        }
        // Lever rests on (16, 103, 19) with powered=true (inactive until flipped by player)
        cells[cellIdx(w, d, 16, 103, 19)] = iron;
        cells[cellIdx(w, d, 16, 104, 19)] = lever;
        cells[cellIdx(w, d, 17, 104, 19)] = lamp;
        cells[cellIdx(w, d, 18, 103, 19)] = smoothQuartz;
        cells[cellIdx(w, d, 18, 104, 19)] = 0;
        // Ensure exact controlLanding (a=15, y=104, b=19) has GLASS below and AIR at y=104..107
        cells[cellIdx(w, d, 15, 103, 19)] = glass;
        for (int y = 104; y <= 107; y++) cells[cellIdx(w, d, 15, y, 19)] = 0;

        // 3. Silo Stations & Pressure Plates for all sourceColumn indices (131..931 step 100, and 1741)
        for (int plateB : ORBITAL_PLATE_COLUMNS) {
            for (int da = -6; da <= 6; da++) {
                for (int db = -6; db <= 6; db++) {
                    int sa = 106 + da, sb = plateB + db;
                    if (sa < 0 || sa >= w || sb < 0 || sb >= d) continue;
                    boolean border = Math.abs(da) == 6 || Math.abs(db) == 6;
                    cells[cellIdx(w, d, sa, 79, sb)] = deepslate;
                    cells[cellIdx(w, d, sa, 80, sb)] = border ? prismarine : smoothQuartz;
                    if (Math.abs(da) <= 1 && Math.abs(db) <= 1 && (da != 0 || db != 0)) {
                        cells[cellIdx(w, d, sa, 80, sb)] = iron;
                    }
                    // Suspended orbital firing shroud directly above silo plate
                    if (Math.abs(da) <= 3 && Math.abs(db) <= 3 && (Math.abs(da) >= 2 || Math.abs(db) >= 2)) {
                        cells[cellIdx(w, d, sa, 96, sb)] = deepslate;
                        cells[cellIdx(w, d, sa, 97, sb)] = beacon;
                    }
                }
            }
            cells[cellIdx(w, d, 106, 80, plateB)] = iron;
            cells[cellIdx(w, d, 106, 81, plateB)] = plate;
            cells[cellIdx(w, d, 106, 82, plateB)] = 0;
        }
        return new FarlandsChunkTemplate(w, d, bottom, h, p.categories(), p.descriptions(), cells);
    }
}
