package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.util.Arrays;

public final class ChunkPlanner {

    private ChunkPlanner() {
    }

    public static long[] plan(MemorySegment seg, long dataStart, long chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive: " + chunkSize);
        }
        long size = seg.byteSize();
        if (dataStart >= size) {
            return new long[]{dataStart};
        }

        long[] boundaries = new long[16];
        int count = 0;
        long pos = dataStart;
        boundaries[count++] = pos;

        while (pos < size) {
            if (chunkSize >= size - pos) {
                boundaries = append(boundaries, count++, size);
                break;
            }
            long searchFrom = pos + chunkSize;
            long nl = Swar.indexOf(seg, searchFrom, size, (byte) '\n');
            if (nl < 0) {
                boundaries = append(boundaries, count++, size);
                break;
            }
            pos = nl + 1;
            boundaries = append(boundaries, count++, pos);
        }

        return Arrays.copyOf(boundaries, count);
    }

    private static long[] append(long[] arr, int index, long value) {
        if (index == arr.length) {
            arr = Arrays.copyOf(arr, arr.length * 2);
        }
        arr[index] = value;
        return arr;
    }
}
