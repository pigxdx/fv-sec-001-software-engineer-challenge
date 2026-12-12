package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SwarTest {

    @Test
    void findsTargetAtEveryOffset() {
        for (int len = 1; len <= 40; len++) {
            for (int targetPos = 0; targetPos < len; targetPos++) {
                byte[] bytes = new byte[len];
                Arrays.fill(bytes, (byte) 'a');
                bytes[targetPos] = ',';
                MemorySegment seg = MemorySegment.ofArray(bytes);

                for (int from = 0; from <= len; from++) {
                    long expected = from <= targetPos ? targetPos : -1L;
                    assertEquals(expected, Swar.indexOf(seg, from, len, (byte) ','),
                            "len=" + len + " targetPos=" + targetPos + " from=" + from);
                }
            }
        }
    }

    @Test
    void returnsMinusOneWhenAbsent() {
        MemorySegment seg = MemorySegment.ofArray("abcdefghij".getBytes(StandardCharsets.UTF_8));
        assertEquals(-1L, Swar.indexOf(seg, 0, seg.byteSize(), (byte) ','));
    }

    @Test
    void respectsLimit() {
        MemorySegment seg = MemorySegment.ofArray("abcd,efgh".getBytes(StandardCharsets.UTF_8));
        assertEquals(-1L, Swar.indexOf(seg, 0, 4, (byte) ','));
        assertEquals(4L, Swar.indexOf(seg, 0, 5, (byte) ','));
    }

    @Test
    void handlesHighBitBytes() {
        byte[] bytes = new byte[32];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (i % 2 == 0) ? (byte) 0x80 : (byte) 0xFF;
        }
        MemorySegment seg = MemorySegment.ofArray(bytes);
        assertEquals(-1L, Swar.indexOf(seg, 0, bytes.length, (byte) ','));

        bytes[19] = ',';
        assertEquals(19L, Swar.indexOf(seg, 0, bytes.length, (byte) ','));
    }
}
