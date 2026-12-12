package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import vn.flinters.adagg.model.RejectReason;
import vn.flinters.adagg.model.RejectStats;

public final class RowParser {

    private static final ValueLayout.OfLong LONG_LE =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt INT_LE =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final long COMMA_PATTERN = 0x2C2C2C2C2C2C2C2CL;
    private static final long NL_PATTERN = 0x0A0A0A0A0A0A0A0AL;
    private static final int MIN_VALID_ROW_BYTES = 20; // C,YYYY-MM-DD,0,0,0,0
    private static final long[] POW10 = {1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L};
    private static final int MAX_SAMPLE_BYTES = 4096;

    private final MemorySegment seg;
    private final CampaignTable table;
    private final RejectStats rejects;
    private long cursor;
    private long acceptedInChunk;

    public RowParser(MemorySegment seg, CampaignTable table, RejectStats rejects) {
        this.seg = seg;
        this.table = table;
        this.rejects = rejects;
    }

    public long parse(long start, long end) {
        acceptedInChunk = 0;
        long pos = start;

        while (pos < end) {
            long lineStart = pos;
            byte first = seg.get(ValueLayout.JAVA_BYTE, lineStart);
            if (first == '\n') {
                pos = lineStart + 1;
                continue;
            }
            if (first == '\r' && lineStart + 1 < end && seg.get(ValueLayout.JAVA_BYTE, lineStart + 1) == '\n') {
                pos = lineStart + 2;
                continue;
            }
            if (lineStart + MIN_VALID_ROW_BYTES > end) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            // Fast path: single forward pass over the row. Any format anomaly or EOF edge case
            // delegates to parseLineSlow so WRONG_FIELD_COUNT precedence stays exact.
            long w = seg.get(LONG_LE, lineStart);
            long commaFound = Swar.findZeroByteMask(w ^ COMMA_PATTERN);
            long nlFound = Swar.findZeroByteMask(w ^ NL_PATTERN);
            int idLen;
            long keyWord = 0L;
            boolean shortKey;
            long p;

            if (commaFound != 0L
                    && Long.numberOfTrailingZeros(commaFound) < Long.numberOfTrailingZeros(nlFound)) {
                idLen = Long.numberOfTrailingZeros(commaFound) >>> 3;
                if (idLen == 0) {
                    pos = parseLineSlow(lineStart, end);
                    continue;
                }
                keyWord = w & ((1L << (idLen << 3)) - 1);
                shortKey = true;
                p = lineStart + idLen + 1;
            } else if (nlFound != 0L) {
                pos = parseLineSlow(lineStart, end);
                continue;
            } else {
                long searchLimit = Math.min(end, lineStart + 65);
                long c1 = Swar.indexOf(seg, lineStart + 8, searchLimit, (byte) ',');
                if (c1 < 0 || Swar.indexOf(seg, lineStart + 8, c1, (byte) '\n') >= 0) {
                    pos = parseLineSlow(lineStart, end);
                    continue;
                }
                idLen = (int) (c1 - lineStart);
                if (idLen > 64) {
                    pos = parseLineSlow(lineStart, end);
                    continue;
                }
                shortKey = false;
                p = c1 + 1;
            }

            if (p + 11 > end) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }
            long d0 = seg.get(LONG_LE, p);
            int d1 = seg.get(INT_LE, p + 7);
            if (!isValidDateAndComma(d0, d1)) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            cursor = p + 11;
            long impressions = parseUint15UntilComma(end);
            if (impressions < 0) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            long clicks = parseUint15UntilComma(end);
            if (clicks < 0) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            long spendMicros = parseSpendMicrosUntilComma(end);
            if (spendMicros < 0) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            p = cursor;
            long conversions = 0;
            long convStart = p;
            long nextPos = end;
            boolean badConv = false;
            while (p < end) {
                int b = seg.get(ValueLayout.JAVA_BYTE, p++);
                int d = b - '0';
                if (Integer.compareUnsigned(d, 9) <= 0) {
                    conversions = conversions * 10 + d;
                } else if (b == '\n') {
                    nextPos = p;
                    p--;
                    break;
                } else if (b == '\r' && p < end && seg.get(ValueLayout.JAVA_BYTE, p) == '\n') {
                    nextPos = p + 1;
                    p--;
                    break;
                } else {
                    badConv = true;
                    break;
                }
            }
            long convLen = p - convStart;
            if (badConv || convLen < 1 || convLen > 15) {
                pos = parseLineSlow(lineStart, end);
                continue;
            }

            int slot;
            if (shortKey) {
                int hash = CampaignTable.hashShort(keyWord, idLen);
                slot = table.slotShort(seg, lineStart, keyWord, idLen, hash);
            } else {
                int hash = CampaignTable.hash(seg, lineStart, idLen);
                slot = table.slot(seg, lineStart, idLen, hash);
            }
            table.add(slot, impressions, clicks, spendMicros, conversions);
            acceptedInChunk++;
            pos = nextPos;
        }

        return acceptedInChunk;
    }

    private long parseUint15UntilComma(long end) {
        long p = cursor;
        long start = p;
        long val = 0;
        int b = 0;
        while (p < end) {
            b = seg.get(ValueLayout.JAVA_BYTE, p++);
            int d = b - '0';
            if (Integer.compareUnsigned(d, 9) <= 0) {
                val = val * 10 + d;
            } else {
                break;
            }
        }
        long len = (p - 1) - start;
        if (b != ',' || len < 1 || len > 15) {
            return -1L;
        }
        cursor = p;
        return val;
    }

    private long parseSpendMicrosUntilComma(long end) {
        long p = cursor;
        long start = p;
        long whole = 0;
        int b = 0;
        while (p < end) {
            b = seg.get(ValueLayout.JAVA_BYTE, p++);
            int d = b - '0';
            if (Integer.compareUnsigned(d, 9) <= 0) {
                whole = whole * 10 + d;
            } else {
                break;
            }
        }
        long intDigits = (p - 1) - start;
        if (intDigits < 1 || intDigits > 12) {
            return -1L;
        }
        if (b == ',') {
            cursor = p;
            return whole * 1_000_000L;
        }
        if (b != '.') {
            return -1L;
        }
        long frac = 0;
        long fracStart = p;
        b = 0;
        while (p < end) {
            b = seg.get(ValueLayout.JAVA_BYTE, p++);
            int d = b - '0';
            if (Integer.compareUnsigned(d, 9) <= 0) {
                frac = frac * 10 + d;
            } else {
                break;
            }
        }
        long fracDigits = (p - 1) - fracStart;
        if (b != ',' || fracDigits < 1 || fracDigits > 6) {
            return -1L;
        }
        cursor = p;
        return whole * 1_000_000L + frac * POW10[6 - (int) fracDigits];
    }

    private long parseLineSlow(long lineStart, long end) {
        long nl = Swar.indexOf(seg, lineStart, end, (byte) '\n');
        long nextPos = nl >= 0 ? nl + 1 : end;
        long lineEnd = nl >= 0 ? nl : end;

        if (lineEnd > lineStart && seg.get(ValueLayout.JAVA_BYTE, lineEnd - 1) == '\r') {
            lineEnd--;
        }
        if (lineEnd == lineStart) {
            return nextPos;
        }

        long c1 = Swar.indexOf(seg, lineStart, lineEnd, (byte) ',');
        if (c1 < 0) {
            reject(RejectReason.WRONG_FIELD_COUNT, lineStart, lineEnd);
            return nextPos;
        }
        long c2 = Swar.indexOf(seg, c1 + 1, lineEnd, (byte) ',');
        if (c2 < 0) {
            reject(RejectReason.WRONG_FIELD_COUNT, lineStart, lineEnd);
            return nextPos;
        }
        long c3 = Swar.indexOf(seg, c2 + 1, lineEnd, (byte) ',');
        if (c3 < 0) {
            reject(RejectReason.WRONG_FIELD_COUNT, lineStart, lineEnd);
            return nextPos;
        }
        long c4 = Swar.indexOf(seg, c3 + 1, lineEnd, (byte) ',');
        if (c4 < 0) {
            reject(RejectReason.WRONG_FIELD_COUNT, lineStart, lineEnd);
            return nextPos;
        }
        long c5 = Swar.indexOf(seg, c4 + 1, lineEnd, (byte) ',');
        if (c5 < 0 || Swar.indexOf(seg, c5 + 1, lineEnd, (byte) ',') >= 0) {
            reject(RejectReason.WRONG_FIELD_COUNT, lineStart, lineEnd);
            return nextPos;
        }

        long idLenL = c1 - lineStart;
        if (idLenL < 1 || idLenL > 64) {
            reject(RejectReason.INVALID_CAMPAIGN_ID, lineStart, lineEnd);
            return nextPos;
        }
        int idLen = (int) idLenL;

        if (!isValidDate(seg, c1 + 1, c2)) {
            reject(RejectReason.INVALID_DATE, lineStart, lineEnd);
            return nextPos;
        }

        long impressions = parseUint15(seg, c2 + 1, c3);
        if (impressions < 0) {
            reject(RejectReason.INVALID_IMPRESSIONS, lineStart, lineEnd);
            return nextPos;
        }

        long clicks = parseUint15(seg, c3 + 1, c4);
        if (clicks < 0) {
            reject(RejectReason.INVALID_CLICKS, lineStart, lineEnd);
            return nextPos;
        }

        long spendMicros = parseSpendMicros(seg, c4 + 1, c5);
        if (spendMicros < 0) {
            reject(RejectReason.INVALID_SPEND, lineStart, lineEnd);
            return nextPos;
        }

        long conversions = parseUint15(seg, c5 + 1, lineEnd);
        if (conversions < 0) {
            reject(RejectReason.INVALID_CONVERSIONS, lineStart, lineEnd);
            return nextPos;
        }

        int hash = CampaignTable.hash(seg, lineStart, idLen);
        int slot = table.slot(seg, lineStart, idLen, hash);
        table.add(slot, impressions, clicks, spendMicros, conversions);
        acceptedInChunk++;
        return nextPos;
    }

    private static boolean isValidDateAndComma(long d0, int d1) {
        if (((int) (d0 >>> 32) & 0xFF) != '-'
                || ((int) (d0 >>> 56) & 0xFF) != '-'
                || ((d1 >>> 24) & 0xFF) != ',') {
            return false;
        }
        int y = (int) d0;
        // Borrow-free SWAR ASCII digit check ('0'..'9') on the 4 year bytes.
        int yearCheck = (y & 0x80808080)
                | (((y | 0x80808080) - 0x30303030) ^ 0x80808080)
                | (y + 0x46464646);
        if ((yearCheck & 0x80808080) != 0) {
            return false;
        }
        int m0 = ((int) (d0 >>> 40) & 0xFF) - '0';
        int m1 = ((int) (d0 >>> 48) & 0xFF) - '0';
        int day0 = ((d1 >>> 8) & 0xFF) - '0';
        int day1 = ((d1 >>> 16) & 0xFF) - '0';
        if (Integer.compareUnsigned(m0, 9) > 0
                || Integer.compareUnsigned(m1, 9) > 0
                || Integer.compareUnsigned(day0, 9) > 0
                || Integer.compareUnsigned(day1, 9) > 0) {
            return false;
        }
        int month = m0 * 10 + m1;
        int day = day0 * 10 + day1;
        return month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    private void reject(RejectReason reason, long lineStart, long lineEnd) {
        rejects.record(reason, lineStart, "byte", () -> readSlice(seg, lineStart, lineEnd));
    }

    private static String readSlice(MemorySegment seg, long from, long to) {
        int len = (int) Math.min(to - from, MAX_SAMPLE_BYTES);
        byte[] bytes = new byte[len];
        MemorySegment.copy(seg, ValueLayout.JAVA_BYTE, from, bytes, 0, len);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static boolean isValidDate(MemorySegment seg, long from, long to) {
        if (to - from != 10) {
            return false;
        }
        if (seg.get(ValueLayout.JAVA_BYTE, from + 4) != '-'
                || seg.get(ValueLayout.JAVA_BYTE, from + 7) != '-') {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (i == 4 || i == 7) {
                continue;
            }
            byte b = seg.get(ValueLayout.JAVA_BYTE, from + i);
            if (b < '0' || b > '9') {
                return false;
            }
        }
        int month = (seg.get(ValueLayout.JAVA_BYTE, from + 5) - '0') * 10
                + (seg.get(ValueLayout.JAVA_BYTE, from + 6) - '0');
        int day = (seg.get(ValueLayout.JAVA_BYTE, from + 8) - '0') * 10
                + (seg.get(ValueLayout.JAVA_BYTE, from + 9) - '0');
        return month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    private static long parseUint15(MemorySegment seg, long from, long to) {
        long len = to - from;
        if (len < 1 || len > 15) {
            return -1L;
        }
        long val = 0;
        for (long p = from; p < to; p++) {
            byte b = seg.get(ValueLayout.JAVA_BYTE, p);
            if (b < '0' || b > '9') {
                return -1L;
            }
            val = val * 10 + (b - '0');
        }
        return val;
    }

    private static long parseSpendMicros(MemorySegment seg, long from, long to) {
        if (from >= to) {
            return -1L;
        }
        int intDigits = 0;
        long whole = 0;
        long p = from;

        while (p < to) {
            byte b = seg.get(ValueLayout.JAVA_BYTE, p);
            if (b == '.') {
                break;
            }
            if (b < '0' || b > '9') {
                return -1L;
            }
            intDigits++;
            if (intDigits > 12) {
                return -1L;
            }
            whole = whole * 10 + (b - '0');
            p++;
        }

        if (intDigits == 0) {
            return -1L;
        }
        if (p == to) {
            return whole * 1_000_000L;
        }

        p++; // skip '.'
        long fracDigits = to - p;
        if (fracDigits < 1 || fracDigits > 6) {
            return -1L;
        }
        long frac = 0;
        while (p < to) {
            byte b = seg.get(ValueLayout.JAVA_BYTE, p++);
            if (b < '0' || b > '9') {
                return -1L;
            }
            frac = frac * 10 + (b - '0');
        }
        return whole * 1_000_000L + frac * POW10[6 - (int) fracDigits];
    }
}
