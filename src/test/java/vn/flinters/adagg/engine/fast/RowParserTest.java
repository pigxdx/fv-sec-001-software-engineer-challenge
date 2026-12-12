package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import vn.flinters.adagg.model.CampaignTotals;
import vn.flinters.adagg.model.RejectReason;
import vn.flinters.adagg.model.RejectStats;
import vn.flinters.adagg.model.RejectedRow;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RowParserTest {

    @ParameterizedTest
    @MethodSource("vn.flinters.adagg.testutil.RowRuleCases#cases")
    void appliesRowRules(String line, RejectReason expected) {
        for (String eol : new String[]{"\n", "\r\n"}) {
            byte[] bytes = (line + eol).getBytes(StandardCharsets.UTF_8);
            MemorySegment seg = MemorySegment.ofArray(bytes);
            CampaignTable table = new CampaignTable(8);
            RejectStats rejects = new RejectStats();

            long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

            if (expected == null) {
                assertEquals(1, accepted, "eol=" + eol.length());
                assertEquals(0, rejects.total(), "eol=" + eol.length());
            } else {
                assertEquals(0, accepted, "eol=" + eol.length());
                assertEquals(1, rejects.count(expected), "eol=" + eol.length());
            }
        }
    }

    @Test
    void parsesSpendToMicros() {
        String data = "C1,2025-01-01,1,1,45.5,1\n"
                + "C2,2025-01-01,1,1,0.000001,1\n"
                + "C3,2025-01-01,1,1,7,1\n";
        MemorySegment seg = MemorySegment.ofArray(data.getBytes(StandardCharsets.UTF_8));
        CampaignTable table = new CampaignTable(8);
        RejectStats rejects = new RejectStats();

        long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

        assertEquals(3, accepted);
        Map<String, CampaignTotals> map = new HashMap<>();
        table.mergeInto(map);
        assertEquals(45_500_000L, map.get("C1").spendMicros());
        assertEquals(1L, map.get("C2").spendMicros());
        assertEquals(7_000_000L, map.get("C3").spendMicros());
    }

    @Test
    void lastLineWithoutNewline() {
        MemorySegment seg = MemorySegment.ofArray(
                "C1,2025-01-01,10,2,3.25,1".getBytes(StandardCharsets.UTF_8));
        CampaignTable table = new CampaignTable(8);
        RejectStats rejects = new RejectStats();

        long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

        assertEquals(1, accepted);
        assertEquals(0, rejects.total());
    }

    @Test
    void lastLineWithTrailingCrAndNoNewline() {
        MemorySegment seg = MemorySegment.ofArray(
                "C1,2025-01-01,10,2,3.25,1\r".getBytes(StandardCharsets.UTF_8));
        CampaignTable table = new CampaignTable(8);
        RejectStats rejects = new RejectStats();

        long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

        assertEquals(1, accepted);
        assertEquals(0, rejects.total());
    }

    @Test
    void blankAndCrOnlyLinesIgnored() {
        MemorySegment seg = MemorySegment.ofArray(
                "\n\r\nC1,2025-01-01,1,1,1,1\r\n\r".getBytes(StandardCharsets.UTF_8));
        CampaignTable table = new CampaignTable(8);
        RejectStats rejects = new RejectStats();

        long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

        assertEquals(1, accepted);
        assertEquals(0, rejects.total());
    }

    @Test
    void rejectSamplesUseByteOffset() {
        String first = "C1,2025-01-01,1,1,1,1\n";
        String bad = "C1,bad-date,1,1,1,1";
        byte[] bytes = (first + bad + "\r\n").getBytes(StandardCharsets.UTF_8);
        MemorySegment seg = MemorySegment.ofArray(bytes);
        CampaignTable table = new CampaignTable(8);
        RejectStats rejects = new RejectStats();

        long accepted = new RowParser(seg, table, rejects).parse(0, seg.byteSize());

        assertEquals(1, accepted);
        assertEquals(1, rejects.total());
        RejectedRow sample = rejects.samples().get(0);
        assertEquals("byte", sample.positionKind());
        assertEquals(first.getBytes(StandardCharsets.UTF_8).length, sample.position());
        assertEquals(RejectReason.INVALID_DATE, sample.reason());
        assertEquals(bad, sample.content());
    }
}
