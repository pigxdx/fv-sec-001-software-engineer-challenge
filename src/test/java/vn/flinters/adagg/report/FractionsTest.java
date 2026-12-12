package vn.flinters.adagg.report;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FractionsTest {

    @Test
    void comparesWithoutOverflow() {
        assertTrue(Fractions.compare(
                999_999_999_999_999L, 1_000_000_000_000_000L,
                999_999_999_999_998L, 999_999_999_999_999L) > 0);
    }

    @Test
    void equalFractionsCompareZero() {
        assertEquals(0, Fractions.compare(1, 3, 2, 6));
    }

    @Test
    void oneThirdBeatsTruncatedDecimal() {
        assertTrue(Fractions.compare(1, 3, 333_333_333, 1_000_000_000) > 0);
    }
}
