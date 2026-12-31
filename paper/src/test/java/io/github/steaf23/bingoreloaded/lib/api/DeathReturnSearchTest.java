package io.github.steaf23.bingoreloaded.lib.api;

import org.junit.jupiter.api.Test;

import static io.github.steaf23.bingoreloaded.lib.api.DeathReturnSearch.*;
import static io.github.steaf23.bingoreloaded.lib.api.DeathReturnSearch.Cell.*;
import static org.junit.jupiter.api.Assertions.*;

class DeathReturnSearchTest {
    @Test
    void deepOceanReturnsAboveWaterEvenWhenFarBelowTheSurface() {
        assertEquals(new Surface(63, WATER), surface(-12, -64, 320, y -> y < 63 ? WATER : AIR));
        assertEquals(new Surface(63, WATER), surface(63, -64, 320, y -> y < 63 ? WATER : AIR));
    }

    @Test
    void noWaterLandingUnderIceWithLowHeadroomOrOnABubbleColumn() {
        assertNull(surface(20, -64, 320, y -> y < 63 ? WATER : OTHER));
        assertNull(surface(20, -64, 320, y -> y < 63 ? WATER : y == 63 ? AIR : OTHER));
        assertNull(surface(20, -64, 320, y -> y < 63 ? UNSAFE_WATER : AIR));
        assertNull(surface(20, -64, 320, y -> AIR));
    }

    @Test
    void searchesFromTheLavaLevelAndPrefersTheCloserSafeShore() {
        Surface lake = surface(10, 0, 256, y -> y < 32 ? LAVA : AIR);
        assertEquals(new Surface(32, LAVA), lake);
        Spot found = shore(-17, lake.y(), -3, 128, (x, y, z) ->
                x == -17 && z == -3 && y == 29
                        || x == -30 && z == -7 && y == 35
                        || x == -2 && z == -3 && y == 32);
        assertEquals(new Spot(-30, 35, -7), found);
    }

    @Test
    void includesTheRadiusAndRiseLimitButRejectsDistantLandAndTheRoof() {
        assertEquals(new Spot(32, 40, 0), shore(0, 32, 0, 128, (x, y, z) -> x == 32 && y == 40));
        assertNull(shore(0, 32, 0, 128, (x, y, z) -> x * x + z * z > 32 * 32 || y > 40 || y < 32));
        assertNull(shore(0, 125, 0, 128, (x, y, z) -> y >= 127));
    }

    @Test
    void noReadsOutsideWorldAndNoLandingWithoutEnoughSpace() {
        assertNull(surface(130, 0, 128, y -> fail("Outside world")));
        assertNull(surface(126, 0, 128, y -> {
            assertTrue(y < 128);
            return y <= 126 ? WATER : AIR;
        }));
        assertNull(shore(0, 32, 0, 128, (x, y, z) -> false));
    }
}
