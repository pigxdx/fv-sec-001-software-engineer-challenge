package vn.flinters.adagg.engine.fast;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.input.InvalidHeaderException;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.CampaignTotals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FastAggregatorTest {

    private static final String HEADER = "campaign_id,date,impressions,clicks,spend,conversions";

    @Test
    void goldenTotals(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("golden.csv");
        Files.writeString(file, HEADER + "\n"
                + "CMP001,2025-01-01,12000,300,45.50,12\n"
                + "CMP002,2025-01-01,8000,120,28.00,4\n"
                + "CMP001,2025-01-02,14000,340,48.20,15\n"
                + "CMP003,2025-01-01,5000,60,15.00,3\n"
                + "CMP002,2025-01-02,8500,150,31.00,5\n", StandardCharsets.UTF_8);

        AggregationResult res = new FastAggregator(2, 64).aggregate(file, CsvHeader.read(file));

        assertEquals(5, res.acceptedRows());
        assertEquals(0, res.rejects().total());
        assertEquals(List.of(
                new CampaignTotals("CMP001", 26000, 640, 93_700_000L, 27),
                new CampaignTotals("CMP002", 16500, 270, 59_000_000L, 9),
                new CampaignTotals("CMP003", 5000, 60, 15_000_000L, 3)
        ), res.campaigns());
    }

    @Test
    void emptyAndHeaderOnlyFiles(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path empty = dir.resolve("empty.csv");
        Files.write(empty, new byte[0]);
        CsvHeader synthetic = new CsvHeader(0L, true, new int[]{0, 1, 2, 3, 4, 5});
        AggregationResult emptyRes = new FastAggregator(2).aggregate(empty, synthetic);
        assertEquals(0, emptyRes.acceptedRows());
        assertEquals(0, emptyRes.campaigns().size());

        Path headerOnly = dir.resolve("header_only.csv");
        Files.writeString(headerOnly, HEADER + "\r\n", StandardCharsets.UTF_8);
        AggregationResult headerRes = new FastAggregator(2).aggregate(headerOnly, CsvHeader.read(headerOnly));
        assertEquals(0, headerRes.acceptedRows());
        assertEquals(0, headerRes.campaigns().size());

        Path headerNoNl = dir.resolve("header_no_nl.csv");
        Files.writeString(headerNoNl, HEADER, StandardCharsets.UTF_8);
        AggregationResult noNlRes = new FastAggregator(2).aggregate(headerNoNl, CsvHeader.read(headerNoNl));
        assertEquals(0, noNlRes.acceptedRows());
        assertEquals(0, noNlRes.campaigns().size());
    }

    @Test
    void rejectsNonCanonicalHeader(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("reordered.csv");
        Files.writeString(file, "date,campaign_id,impressions,clicks,spend,conversions\n", StandardCharsets.UTF_8);
        CsvHeader header = CsvHeader.read(file);

        assertThrows(IllegalArgumentException.class,
                () -> new FastAggregator(2).aggregate(file, header));
    }
}
