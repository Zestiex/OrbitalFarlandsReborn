package dev.greatsea;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.Test;

class UnderworldGameModeTest {
    @Test
    void survivalEntersAdventureAndAutomaticAdventureReturnsToSurvival() {
        var enter = UnderworldGameMode.transition(true, GameType.SURVIVAL, false);
        assertEquals(GameType.ADVENTURE, enter.target());
        assertTrue(enter.automatic());
        var stay = UnderworldGameMode.transition(true, GameType.ADVENTURE, true);
        assertNull(stay.target());
        assertTrue(stay.automatic());
        var leave = UnderworldGameMode.transition(false, GameType.ADVENTURE, true);
        assertEquals(GameType.SURVIVAL, leave.target());
        assertFalse(leave.automatic());
    }

    @Test
    void preexistingAdventureAndExplicitOtherModesArePreserved() {
        for (boolean inside : new boolean[]{false, true})
            for (var mode : new GameType[]{GameType.ADVENTURE, GameType.CREATIVE, GameType.SPECTATOR}) {
                var untouched = UnderworldGameMode.transition(inside, mode, false);
                assertNull(untouched.target());
                assertFalse(untouched.automatic());
            }
        for (var mode : new GameType[]{GameType.CREATIVE, GameType.SPECTATOR}) {
            var changed = UnderworldGameMode.transition(true, mode, true);
            assertNull(changed.target());
            assertFalse(changed.automatic());
            assertNull(UnderworldGameMode.transition(false, mode, changed.automatic()).target());
        }
    }

    @Test
    void survivalOutsideTheRegionNeverChangesMode() {
        var untouched = UnderworldGameMode.transition(false, GameType.SURVIVAL, false);
        assertNull(untouched.target());
        assertFalse(untouched.automatic());
    }
}
