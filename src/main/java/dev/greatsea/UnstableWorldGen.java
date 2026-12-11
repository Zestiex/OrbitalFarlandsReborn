package dev.greatsea;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** The saved noise-settings registry key is the durable opt-in for this world type. */
public final class UnstableWorldGen {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("greatsea", "unstable");
    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, ID);
    public static final ResourceKey<NoiseGeneratorSettings> SETTINGS = ResourceKey.create(Registries.NOISE_SETTINGS, ID);

    private static final Set<NoiseGeneratorSettings> OPTED_IN = Collections.synchronizedSet(
            Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final Set<Holder<NoiseGeneratorSettings>> PENDING_HOLDERS = Collections.synchronizedSet(
            Collections.newSetFromMap(new IdentityHashMap<>()));

    private UnstableWorldGen() {}

    public static boolean isUnstable(ChunkGenerator generator) {
        return generator instanceof NoiseBasedChunkGenerator noise && noise.stable(SETTINGS);
    }

    public static boolean isUnstable(NoiseGeneratorSettings settings) {
        drainPending();
        return OPTED_IN.contains(settings);
    }

    public static void register(Holder<NoiseGeneratorSettings> settings) {
        if (!settings.is(SETTINGS)) return;
        if (settings.isBound()) {
            OPTED_IN.add(settings.value());
        } else {
            PENDING_HOLDERS.add(settings);
        }
    }

    public static void clear() {
        OPTED_IN.clear();
        PENDING_HOLDERS.clear();
    }

    private static void drainPending() {
        if (PENDING_HOLDERS.isEmpty()) return;
        synchronized (PENDING_HOLDERS) {
            var it = PENDING_HOLDERS.iterator();
            while (it.hasNext()) {
                var holder = it.next();
                if (holder.isBound()) {
                    OPTED_IN.add(holder.value());
                    it.remove();
                }
            }
        }
    }
}
