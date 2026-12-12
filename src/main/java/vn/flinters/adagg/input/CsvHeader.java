package vn.flinters.adagg.input;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public record CsvHeader(long dataOffset, boolean canonical, int[] columnIndex) {

    private static final int MAX_HEADER_BYTES = 4096;

    public static CsvHeader read(Path input) throws IOException, InvalidHeaderException {
        byte[] buf = new byte[MAX_HEADER_BYTES];
        int bytesRead = 0;
        boolean eof = false;

        try (InputStream in = Files.newInputStream(input)) {
            while (bytesRead < MAX_HEADER_BYTES) {
                int n = in.read(buf, bytesRead, MAX_HEADER_BYTES - bytesRead);
                if (n == -1) {
                    eof = true;
                    break;
                }
                bytesRead += n;
            }
            if (!eof && bytesRead == MAX_HEADER_BYTES) {
                int nl = indexOfNewline(buf, bytesRead);
                if (nl == -1) {
                    if (in.read() != -1) {
                        throw new InvalidHeaderException("Header exceeds " + MAX_HEADER_BYTES + " bytes");
                    }
                }
            }
        }

        if (bytesRead == 0) {
            throw new InvalidHeaderException("Empty CSV file");
        }

        int nl = indexOfNewline(buf, bytesRead);
        long dataOffset = nl >= 0 ? nl + 1L : bytesRead;
        int headerEnd = nl >= 0 ? nl : bytesRead;

        int start = 0;
        if (headerEnd >= 3
                && (buf[0] & 0xFF) == 0xEF
                && (buf[1] & 0xFF) == 0xBB
                && (buf[2] & 0xFF) == 0xBF) {
            start = 3;
        }

        if (headerEnd > start && buf[headerEnd - 1] == '\r') {
            headerEnd--;
        }

        String headerLine = new String(buf, start, headerEnd - start, StandardCharsets.UTF_8);
        String[] parts = headerLine.split(",", -1);
        Column[] columns = Column.values();

        if (parts.length != columns.length) {
            throw new InvalidHeaderException(
                    "Expected " + columns.length + " columns in header, found " + parts.length);
        }

        int[] columnIndex = new int[columns.length];
        Arrays.fill(columnIndex, -1);

        for (int i = 0; i < parts.length; i++) {
            String name = parts[i].trim();
            Column col = Column.fromHeaderName(name);
            if (col == null) {
                throw new InvalidHeaderException("Unknown column in header: " + name);
            }
            if (columnIndex[col.ordinal()] != -1) {
                throw new InvalidHeaderException("Duplicate column in header: " + name);
            }
            columnIndex[col.ordinal()] = i;
        }

        boolean canonical = true;
        for (int i = 0; i < columns.length; i++) {
            if (columnIndex[i] == -1) {
                throw new InvalidHeaderException("Missing column in header: " + columns[i].headerName());
            }
            if (columnIndex[i] != i) {
                canonical = false;
            }
        }

        return new CsvHeader(dataOffset, canonical, columnIndex);
    }

    private static int indexOfNewline(byte[] buf, int len) {
        for (int i = 0; i < len; i++) {
            if (buf[i] == '\n') {
                return i;
            }
        }
        return -1;
    }
}
