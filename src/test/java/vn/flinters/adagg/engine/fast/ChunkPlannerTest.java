package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkPlannerTest {

    @Test
    void boundariesFollowNewlines() {
        byte[] data = ("header\n"
                + "row1,data\n"
                + "row2,data\n"
                + "row3,data\n"
                + "row4,data\n").getBytes(StandardCharsets.UTF_8);
        MemorySegment seg = MemorySegment.ofArray(data);
        long dataStart = 7L;

        long[] boundaries = ChunkPlanner.plan(seg, dataStart, 10);

        assertEquals(dataStart, boundaries[0]);
        assertEquals(seg.byteSize(), boundaries[boundaries.length - 1]);
        assertTrue(boundaries.length > 2);
        for (int i = 1; i < boundaries.length - 1; i++) {
            assertTrue(boundaries[i] > boundaries[i - 1]);
            assertEquals((byte) '\n', seg.get(ValueLayout.JAVA_BYTE, boundaries[i] - 1));
        }
    }

    @Test
    void singleChunkWhenSmall() {
        MemorySegment seg = MemorySegment.ofArray("header\na,b\nc,d\n".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[]{7L, seg.byteSize()}, ChunkPlanner.plan(seg, 7L, 1024));
    }

    @Test
    void noNewlineAfterLastBoundaryEndsAtSize() {
        MemorySegment seg = MemorySegment.ofArray("12345\n67890abcde".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[]{0L, 6L, 16L}, ChunkPlanner.plan(seg, 0L, 4));
    }

    @Test
    void emptyDataRegion() {
        MemorySegment seg = MemorySegment.ofArray("header\n".getBytes(StandardCharsets.UTF_8));
        long size = seg.byteSize();
        assertArrayEquals(new long[]{size}, ChunkPlanner.plan(seg, size, 64));
    }
}
