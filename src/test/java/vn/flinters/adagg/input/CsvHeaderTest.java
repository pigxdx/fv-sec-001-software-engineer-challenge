package vn.flinters.adagg.input;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvHeaderTest {

    @Test
    void canonicalCrlfHeader(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("data.csv");
        Files.writeString(file,
                "campaign_id,date,impressions,clicks,spend,conversions\r\nCMP1,2025-01-01,1,1,1,1\r\n",
                StandardCharsets.UTF_8);

        CsvHeader header = CsvHeader.read(file);

        assertTrue(header.canonical());
        assertEquals(55L, header.dataOffset());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5}, header.columnIndex());
    }

    @Test
    void stripsUtf8Bom(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("bom.csv");
        byte[] bom = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = "campaign_id,date,impressions,clicks,spend,conversions\r\nCMP1,2025-01-01,1,1,1,1\r\n"
                .getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, all, 0, bom.length);
        System.arraycopy(body, 0, all, bom.length, body.length);
        Files.write(file, all);

        CsvHeader header = CsvHeader.read(file);

        assertTrue(header.canonical());
        assertEquals(58L, header.dataOffset());
    }

    @Test
    void trimsSpacesAroundNames(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("spaces.csv");
        Files.writeString(file,
                " campaign_id , date , impressions , clicks , spend , conversions \n",
                StandardCharsets.UTF_8);

        CsvHeader header = CsvHeader.read(file);

        assertTrue(header.canonical());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5}, header.columnIndex());
    }

    @Test
    void reorderedHeaderIsNotCanonical(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("reordered.csv");
        Files.writeString(file,
                "date,campaign_id,clicks,impressions,conversions,spend\n",
                StandardCharsets.UTF_8);

        CsvHeader header = CsvHeader.read(file);

        assertFalse(header.canonical());
        assertEquals(1, header.columnIndex()[Column.CAMPAIGN_ID.ordinal()]);
        assertEquals(0, header.columnIndex()[Column.DATE.ordinal()]);
        assertEquals(3, header.columnIndex()[Column.IMPRESSIONS.ordinal()]);
        assertEquals(2, header.columnIndex()[Column.CLICKS.ordinal()]);
        assertEquals(5, header.columnIndex()[Column.SPEND.ordinal()]);
        assertEquals(4, header.columnIndex()[Column.CONVERSIONS.ordinal()]);
    }

    @Test
    void headerOnlyWithoutNewline(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("header_only.csv");
        Files.writeString(file,
                "campaign_id,date,impressions,clicks,spend,conversions",
                StandardCharsets.UTF_8);

        CsvHeader header = CsvHeader.read(file);

        assertTrue(header.canonical());
        assertEquals(Files.size(file), header.dataOffset());
    }

    @Test
    void missingColumnThrows(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("missing.csv");
        Files.writeString(file, "campaign_id,date,impressions,clicks,spend\n", StandardCharsets.UTF_8);

        assertThrows(InvalidHeaderException.class, () -> CsvHeader.read(file));
    }

    @Test
    void duplicateColumnThrows(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("dup.csv");
        Files.writeString(file,
                "campaign_id,date,impressions,clicks,spend,spend\n",
                StandardCharsets.UTF_8);

        assertThrows(InvalidHeaderException.class, () -> CsvHeader.read(file));
    }

    @Test
    void emptyFileThrows(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("empty.csv");
        Files.write(file, new byte[0]);

        assertThrows(InvalidHeaderException.class, () -> CsvHeader.read(file));
    }

    @Test
    void headerExceeding4096BytesThrows(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("long.csv");
        Files.writeString(file, "a".repeat(4100) + "\n", StandardCharsets.UTF_8);

        assertThrows(InvalidHeaderException.class, () -> CsvHeader.read(file));
    }
}
