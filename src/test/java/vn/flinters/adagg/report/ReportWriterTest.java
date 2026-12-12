package vn.flinters.adagg.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.flinters.adagg.model.CampaignTotals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportWriterTest {

    @Test
    void formatsReadmeExampleRow() {
        CampaignTotals t = new CampaignTotals("CMP001", 26000, 640, 93_700_000L, 27);
        assertEquals("CMP001,26000,640,93.70,27,0.0246,3.47", ReportWriter.formatRow(t));
    }

    @Test
    void roundsHalfUp() {
        CampaignTotals spendAndCpa = new CampaignTotals("C1", 100_000, 5, 1_005_000L, 1);
        assertEquals("C1,100000,5,1.01,1,0.0001,1.01", ReportWriter.formatRow(spendAndCpa));

        CampaignTotals ctr = new CampaignTotals("C2", 8, 1, 0L, 0);
        assertEquals("C2,8,1,0.00,0,0.1250,", ReportWriter.formatRow(ctr));
    }

    @Test
    void emptyCpaWhenNoConversions() {
        CampaignTotals t = new CampaignTotals("C1", 100, 3, 5_000_000L, 0);
        String row = ReportWriter.formatRow(t);
        assertTrue(row.endsWith(",0.0300,"), "Expected row to end with ,0.0300, but was: " + row);
    }

    @Test
    void emptyCtrWhenNoImpressions() {
        CampaignTotals t = new CampaignTotals("C1", 0, 0, 10_000_000L, 2);
        assertEquals("C1,0,0,10.00,2,,5.00", ReportWriter.formatRow(t));
    }

    @Test
    void quotesCampaignIdContainingQuote() {
        CampaignTotals t = new CampaignTotals("ab\"c", 100, 1, 1_000_000L, 1);
        assertEquals("\"ab\"\"c\",100,1,1.00,1,0.0100,1.00", ReportWriter.formatRow(t));
    }

    @Test
    void writesHeaderOnlyForEmptyList(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("out.csv");
        ReportWriter.write(file, List.of());
        assertEquals(ReportWriter.HEADER + "\n", Files.readString(file, StandardCharsets.UTF_8));
    }
}
