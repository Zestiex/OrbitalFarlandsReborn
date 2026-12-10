package dev.greatsea;

public interface SeedAccess {
    long greatsea$seed();
    default boolean greatsea$unstable() { return false; }
    default void greatsea$setUnstable(boolean unstable) {}
}
