package dev.greatsea;

/** A Nether-floor drop is protected; falls starting inside the Underworld retain normal damage. */
public final class UnderworldEntry {
    private UnderworldEntry() {}

    public static boolean protectsLanding(double landingY, double fallDistance) {
        return landingY < UnstableNether.UNDERWORLD_TOP && fallDistance > 100 &&
                landingY + fallDistance >= -8;
    }
}
