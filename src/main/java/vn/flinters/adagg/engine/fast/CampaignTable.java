package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import vn.flinters.adagg.model.CampaignTotals;

public final class CampaignTable {

    private static final int INITIAL_KEY_BYTES = 1024;
    private static final int MAX_CAPACITY = 1 << 30;

    private int capacity;
    private int mask;
    private int maxSize;
    private int size;

    private int[] hashes;
    private int[] keyOffset;
    private int[] keyLength;
    private long[] shortKeys;

    private byte[] keys;
    private MemorySegment keysSeg;
    private int keyBytesUsed;

    private long[] impressions;
    private long[] clicks;
    private long[] spendMicros;
    private long[] conversions;

    public CampaignTable(int initialCapacity) {
        if (initialCapacity <= 0) {
            throw new IllegalArgumentException("initialCapacity must be positive: " + initialCapacity);
        }
        int cap = nextPowerOfTwo(Math.max(2, initialCapacity));
        initArrays(cap);
        this.keys = new byte[INITIAL_KEY_BYTES];
        this.keysSeg = MemorySegment.ofArray(this.keys);
    }

    private void initArrays(int cap) {
        this.capacity = cap;
        this.mask = cap - 1;
        this.maxSize = cap >>> 1;
        this.hashes = new int[cap];
        this.keyOffset = new int[cap];
        Arrays.fill(this.keyOffset, -1);
        this.keyLength = new int[cap];
        this.shortKeys = new long[cap];
        this.impressions = new long[cap];
        this.clicks = new long[cap];
        this.spendMicros = new long[cap];
        this.conversions = new long[cap];
    }

    public static int hash(MemorySegment seg, long offset, int length) {
        if (length <= 8) {
            return hashShort(packShortKey(seg, offset, length), length);
        }
        int h = 0x811c9dc5;
        for (int i = 0; i < length; i++) {
            h ^= seg.get(ValueLayout.JAVA_BYTE, offset + i) & 0xFF;
            h *= 0x01000193;
        }
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return h;
    }

    static int hashShort(long keyWord, int length) {
        long h = keyWord ^ (length * 0x9E3779B97F4A7C15L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return (int) (h ^ (h >>> 32));
    }

    public int slot(MemorySegment seg, long offset, int length, int hash) {
        int idx = hash & mask;
        while (keyOffset[idx] != -1) {
            if (hashes[idx] == hash
                    && keyLength[idx] == length
                    && MemorySegment.mismatch(
                            keysSeg, keyOffset[idx], (long) keyOffset[idx] + length,
                            seg, offset, offset + length) == -1L) {
                return idx;
            }
            idx = (idx + 1) & mask;
        }

        long shortKey = length <= 8 ? packShortKey(seg, offset, length) : 0L;
        return insertNewKey(seg, offset, shortKey, length, hash, idx);
    }

    /**
     * Fast-path lookup for 1..8 byte keys already loaded into a little-endian {@code long}.
     * Avoids {@code MemorySegment.mismatch} calls on the hot path.
     */
    int slotShort(MemorySegment seg, long offset, long keyWord, int length, int hash) {
        int idx = hash & mask;
        while (keyOffset[idx] != -1) {
            if (shortKeys[idx] == keyWord && keyLength[idx] == length) {
                return idx;
            }
            idx = (idx + 1) & mask;
        }

        return insertNewKey(seg, offset, keyWord, length, hash, idx);
    }

    private int insertNewKey(MemorySegment seg, long offset, long shortKey, int length, int hash, int idx) {
        if (size >= maxSize) {
            rehash();
            idx = hash & mask;
            while (keyOffset[idx] != -1) {
                idx = (idx + 1) & mask;
            }
        }

        ensureKeyCapacity(length);
        int storedOffset = keyBytesUsed;
        MemorySegment.copy(seg, offset, keysSeg, storedOffset, length);
        keyBytesUsed += length;

        hashes[idx] = hash;
        keyOffset[idx] = storedOffset;
        keyLength[idx] = length;
        shortKeys[idx] = shortKey;
        size++;
        return idx;
    }

    private static long packShortKey(MemorySegment seg, long offset, int length) {
        long w = 0L;
        for (int i = 0; i < length; i++) {
            w |= (seg.get(ValueLayout.JAVA_BYTE, offset + i) & 0xFFL) << (i << 3);
        }
        return w;
    }

    public void add(int slot, long impressions, long clicks, long spendMicros, long conversions) {
        this.impressions[slot] = Math.addExact(this.impressions[slot], impressions);
        this.clicks[slot] = Math.addExact(this.clicks[slot], clicks);
        this.spendMicros[slot] = Math.addExact(this.spendMicros[slot], spendMicros);
        this.conversions[slot] = Math.addExact(this.conversions[slot], conversions);
    }

    public int size() {
        return size;
    }

    public void mergeInto(Map<String, CampaignTotals> acc) {
        for (int i = 0; i < capacity; i++) {
            int off = keyOffset[i];
            if (off == -1) {
                continue;
            }
            String key = new String(keys, off, keyLength[i], StandardCharsets.UTF_8);
            CampaignTotals existing = acc.get(key);
            if (existing == null) {
                acc.put(key, new CampaignTotals(
                        key, impressions[i], clicks[i], spendMicros[i], conversions[i]));
            } else {
                acc.put(key, new CampaignTotals(
                        key,
                        Math.addExact(existing.impressions(), impressions[i]),
                        Math.addExact(existing.clicks(), clicks[i]),
                        Math.addExact(existing.spendMicros(), spendMicros[i]),
                        Math.addExact(existing.conversions(), conversions[i])));
            }
        }
    }

    private void ensureKeyCapacity(int extraBytes) {
        int needed = keyBytesUsed + extraBytes;
        if (needed <= keys.length) {
            return;
        }
        int newLen = keys.length;
        while (newLen < needed) {
            newLen <<= 1;
        }
        keys = Arrays.copyOf(keys, newLen);
        keysSeg = MemorySegment.ofArray(keys);
    }

    private void rehash() {
        int oldCap = capacity;
        if (oldCap >= MAX_CAPACITY) {
            throw new IllegalStateException("CampaignTable capacity exceeded: " + oldCap);
        }
        int[] oldHashes = hashes;
        int[] oldKeyOffset = keyOffset;
        int[] oldKeyLength = keyLength;
        long[] oldShortKeys = shortKeys;
        long[] oldImpressions = impressions;
        long[] oldClicks = clicks;
        long[] oldSpendMicros = spendMicros;
        long[] oldConversions = conversions;

        initArrays(oldCap << 1);

        for (int i = 0; i < oldCap; i++) {
            if (oldKeyOffset[i] == -1) {
                continue;
            }
            int h = oldHashes[i];
            int idx = h & mask;
            while (keyOffset[idx] != -1) {
                idx = (idx + 1) & mask;
            }
            hashes[idx] = h;
            keyOffset[idx] = oldKeyOffset[i];
            keyLength[idx] = oldKeyLength[i];
            shortKeys[idx] = oldShortKeys[i];
            impressions[idx] = oldImpressions[i];
            clicks[idx] = oldClicks[i];
            spendMicros[idx] = oldSpendMicros[i];
            conversions[idx] = oldConversions[i];
        }
    }

    private static int nextPowerOfTwo(int n) {
        if (n >= MAX_CAPACITY) {
            return MAX_CAPACITY;
        }
        int highest = Integer.highestOneBit(n);
        return n == highest ? n : highest << 1;
    }
}
