package dev.greatsea;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Dense blindness fog belongs only to the negative-face Dark Forest. */
public final class SpokelandsDarkness {
    private static final Map<ServerPlayer, MobEffectInstance> OWNED = new WeakHashMap<>();

    private SpokelandsDarkness() {}

    public static void clear() {
        OWNED.clear();
    }

    public static boolean inside(boolean unstableOverworld, int x, int z) {
        return unstableOverworld && SpokelandsTerrain.contains(x, z) &&
                SpokelandsTerrain.region(x, z) == SpokelandsTerrain.Region.DARK_FOREST;
    }

    private static boolean ourEffect(MobEffectInstance effect) {
        return effect != null && effect.getAmplifier() == 0 && effect.isAmbient() &&
                !effect.isVisible() && !effect.showIcon() && effect.getDuration() <= 80;
    }

    public static void update(ServerPlayer player) {
        boolean inside = inside(FarlandsWorld.enabledOverworld(player.level()), player.getBlockX(), player.getBlockZ());
        var current = player.getEffect(MobEffects.BLINDNESS);
        var owned = OWNED.get(player);
        if (!inside) {
            if (owned != null && current == owned && ourEffect(current)) {
                player.removeEffect(MobEffects.BLINDNESS);
            }
            OWNED.remove(player);
            return;
        }
        if (current != null && current != owned) {
            OWNED.remove(player);
            return;
        }
        if (current == null || (ourEffect(current) && current.getDuration() < 40)) {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, true, false, false));
            OWNED.put(player, player.getEffect(MobEffects.BLINDNESS));
        }
    }
}
