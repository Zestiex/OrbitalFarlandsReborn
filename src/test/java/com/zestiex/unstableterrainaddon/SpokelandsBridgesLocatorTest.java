package com.zestiex.unstableterrainaddon;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SpokelandsBridgesLocatorTest {
    @Test
    void detectsOnlyNegativeFaceBridgesRange() {
        AddonConfig.RegionBounds bounds = AddonConfig.RegionBounds.defaults();
        assertEquals(12_550_821, bounds.entryBoundary());
        assertEquals(94_000, bounds.bridgesStart());
        assertEquals(118_000, bounds.bridgesEnd());

        int b = bounds.entryBoundary();
        // Inside Bridges on North (-Z) and West (-X) faces
        assertTrue(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -(b + 94_000)));
        assertTrue(SpokelandsBridgesLocator.isBridgesRegion(bounds, 500, -(b + 105_000)));
        assertTrue(SpokelandsBridgesLocator.isBridgesRegion(bounds, -(b + 94_000), 0));
        assertTrue(SpokelandsBridgesLocator.isBridgesRegion(bounds, -(b + 117_999), -200));

        // Outside Bridges (too shallow, too deep, or positive faces)
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -(b + 93_999)));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -(b + 118_000)));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, b + 105_000, 0));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, b + 105_000));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, 0));
    }

    @Test
    void respectsCustomSpokelandsWidths() {
        int[] widths = {1000, 2000, 3000, 4000, 5000, 6000, 7000, 8000, 9000};
        AddonConfig.RegionBounds bounds = AddonConfig.RegionBounds.fromWidths(100_000, widths);
        assertEquals(15_000, bounds.bridgesStart());
        assertEquals(21_000, bounds.bridgesEnd());
        assertTrue(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -118_000));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -114_999));
        assertFalse(SpokelandsBridgesLocator.isBridgesRegion(bounds, 0, -121_000));
    }
}
