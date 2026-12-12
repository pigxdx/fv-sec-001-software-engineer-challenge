package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;

public final class Swar {

    private static final ValueLayout.OfLong LONG_LE =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final long BROADCAST_ONE = 0x0101010101010101L;
    private static final long BROADCAST_HIGH = 0x8080808080808080L;

    private Swar() {
    }

    public static long indexOf(MemorySegment seg, long from, long limit, byte target) {
        long pos = from;
        long pattern = (target & 0xFFL) * BROADCAST_ONE;

        while (pos + 8 <= limit) {
            long word = seg.get(LONG_LE, pos);
            long found = findZeroByteMask(word ^ pattern);
            if (found != 0L) {
                return pos + (Long.numberOfTrailingZeros(found) >>> 3);
            }
            pos += 8;
        }

        while (pos < limit) {
            if (seg.get(ValueLayout.JAVA_BYTE, pos) == target) {
                return pos;
            }
            pos++;
        }

        return -1L;
    }

    /**
     * Has-zero-byte check: sets bit 7 of the lowest zero byte (and possibly higher bytes via
     * borrow), so {@code Long.numberOfTrailingZeros(mask) >>> 3} always pinpoints the first match.
     */
    static long findZeroByteMask(long x) {
        return (x - BROADCAST_ONE) & ~x & BROADCAST_HIGH;
    }
}
