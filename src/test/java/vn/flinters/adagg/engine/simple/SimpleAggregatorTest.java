package vn.flinters.adagg.engine.simple;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.input.InvalidHeaderException;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.CampaignTotals;
import vn.flinters.adagg.model.RejectReason;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimpleAggregatorTest {

    private static final String HEADER = "campaign_id,date,impressions,clicks,spend,conversions";

    @ParameterizedTest
    @MethodSource("vn.flinters.adagg.testutil.RowRuleCases#cases")
    void appliesRowRules(String line, RejectReason expected, @TempDir Path dir)
            throws IOException, InvalidHeaderException {
        Path file = dir.resolve("case.csv");
        Files.writeString(file, HEADER + "\n" + line + "\n", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        if (expected == null) {
            assertEquals(1, res.acceptedRows());
            assertEquals(0, res.rejects().total());
        } else {
            assertEquals(0, res.acceptedRows());
            assertEquals(1, res.rejects().count(expected));
        }
    }

    @Test
    void goldenTotals(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("golden.csv");
        Files.writeString(file, HEADER + "\n"
                + "CMP001,2025-01-01,12000,300,45.50,12\n"
                + "CMP002,2025-01-01,8000,120,28.00,4\n"
                + "CMP001,2025-01-02,14000,340,48.20,15\n"
                + "CMP003,2025-01-01,5000,60,15.00,3\n"
                + "CMP002,2025-01-02,8500,150,31.00,5\n", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        assertEquals(5, res.acceptedRows());
        assertEquals(0, res.rejects().total());
        assertEquals(List.of(
                new CampaignTotals("CMP001", 26000, 640, 93_700_000L, 27),
                new CampaignTotals("CMP002", 16500, 270, 59_000_000L, 9),
                new CampaignTotals("CMP003", 5000, 60, 15_000_000L, 3)
        ), res.campaigns());
    }

    @Test
    void crlfAndMissingFinalNewline(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("crlf.csv");
        Files.writeString(file, HEADER + "\r\n"
                + "CMP001,2025-01-01,100,10,1.25,1\r\n"
                + "CMP001,2025-01-02,200,20,2.75,2", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        assertEquals(2, res.acceptedRows());
        assertEquals(List.of(new CampaignTotals("CMP001", 300, 30, 4_000_000L, 3)), res.campaigns());
    }

    @Test
    void blankLinesIgnored(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("blanks.csv");
        Files.writeString(file, HEADER + "\r\n"
                + "\r\n"
                + "CMP001,2025-01-01,100,10,1.00,1\n"
                + "\n", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        assertEquals(1, res.acceptedRows());
        assertEquals(0, res.rejects().total());
    }

    @Test
    void reorderedColumns(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("reordered.csv");
        Files.writeString(file, "conversions,spend,clicks,impressions,date,campaign_id\n"
                + "4,28.00,120,8000,2025-01-01,CMP002\n", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        assertEquals(1, res.acceptedRows());
        assertEquals(List.of(new CampaignTotals("CMP002", 8000, 120, 28_000_000L, 4)), res.campaigns());
    }

    @Test
    void headerOnlyFile(@TempDir Path dir) throws IOException, InvalidHeaderException {
        Path file = dir.resolve("header_only.csv");
        Files.writeString(file, HEADER + "\n", StandardCharsets.UTF_8);

        AggregationResult res = new SimpleAggregator().aggregate(file, CsvHeader.read(file));

        assertEquals(0, res.acceptedRows());
        assertEquals(0, res.campaigns().size());
        assertEquals(0, res.rejects().total());
    }
}
