package dev.greatsea;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Server-authoritative Adventure mode while a Survival player is in the Underworld. */
public final class UnderworldGameMode {
    private UnderworldGameMode() {}

    public record Transition(GameType target, boolean automatic) {}

    static Transition transition(boolean inside, GameType current, boolean automatic) {
        if (inside && current == GameType.SURVIVAL) return new Transition(GameType.ADVENTURE, true);
        if (automatic && current == GameType.ADVENTURE) {
            return inside ? new Transition(null, true) : new Transition(GameType.SURVIVAL, false);
        }
        return new Transition(null, false);
    }

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var player : server.getPlayerList().getPlayers()) update(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> update(handler.player));
    }

    public static void update(ServerPlayer player) {
        var data = (UnderworldGameModeData) player;
        boolean inside = GameplaySettings.Rule.UNDERWORLD_ADVENTURE.enabled()
                && UnstableNether.supported(player.level()) && player.getY() < UnstableNether.UNDERWORLD_TOP;
        var transition = transition(inside, player.gameMode(), data.greatsea$underworldAdventure());
        if (transition.target() != null && !player.setGameMode(transition.target())) return;
        data.greatsea$underworldAdventure(transition.automatic());
    }
}
