package vn.flinters.adagg.engine.fast;

import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.flinters.adagg.model.CampaignTotals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CampaignTableTest {

    @Test
    void accumulatesSameKey() {
        CampaignTable table = new CampaignTable(8);
        MemorySegment seg = MemorySegment.ofArray("CMP001,CMP001".getBytes(StandardCharsets.UTF_8));
        int h = CampaignTable.hash(seg, 0, 6);

        int s1 = table.slot(seg, 0, 6, h);
        table.add(s1, 100, 10, 1_500_000L, 1);

        int s2 = table.slot(seg, 7, 6, h);
        assertEquals(s1, s2);
        table.add(s2, 200, 20, 2_500_000L, 2);

        assertEquals(1, table.size());
        Map<String, CampaignTotals> merged = new HashMap<>();
        table.mergeInto(merged);
        assertEquals(new CampaignTotals("CMP001", 300, 30, 4_000_000L, 3), merged.get("CMP001"));
    }

    @Test
    void distinguishesKeysWithSamePrefix() {
        CampaignTable table = new CampaignTable(8);
        MemorySegment s1Seg = MemorySegment.ofArray("CMP1".getBytes(StandardCharsets.UTF_8));
        MemorySegment s10Seg = MemorySegment.ofArray("CMP10".getBytes(StandardCharsets.UTF_8));

        int slot1 = table.slot(s1Seg, 0, 4, CampaignTable.hash(s1Seg, 0, 4));
        int slot10 = table.slot(s10Seg, 0, 5, CampaignTable.hash(s10Seg, 0, 5));

        assertNotEquals(slot1, slot10);
        assertEquals(2, table.size());

        table.add(slot1, 10, 1, 100, 1);
        table.add(slot10, 20, 2, 200, 2);

        Map<String, CampaignTotals> merged = new HashMap<>();
        table.mergeInto(merged);
        assertEquals(10, merged.get("CMP1").impressions());
        assertEquals(20, merged.get("CMP10").impressions());
    }

    @Test
    void survivesGrowth() {
        CampaignTable table = new CampaignTable(2);
        for (int i = 0; i < 10_000; i++) {
            byte[] bytes = ("CMP" + i).getBytes(StandardCharsets.UTF_8);
            MemorySegment seg = MemorySegment.ofArray(bytes);
            int slot = table.slot(seg, 0, bytes.length, CampaignTable.hash(seg, 0, bytes.length));
            table.add(slot, i, 1, 10, 0);
        }

        assertEquals(10_000, table.size());
        Map<String, CampaignTotals> merged = new HashMap<>();
        table.mergeInto(merged);
        assertEquals(10_000, merged.size());
        assertEquals(9999, merged.get("CMP9999").impressions());
    }

    @Test
    void forcedCollisions() {
        CampaignTable table = new CampaignTable(4);
        String[] names = {"ALPHA", "BETA", "GAMMA", "DELTA", "EPSILON"};
        for (int i = 0; i < names.length; i++) {
            byte[] bytes = names[i].getBytes(StandardCharsets.UTF_8);
            MemorySegment seg = MemorySegment.ofArray(bytes);
            int slot = table.slot(seg, 0, bytes.length, 42);
            table.add(slot, i + 1L, 1, 100, 1);
        }

        assertEquals(names.length, table.size());
        Map<String, CampaignTotals> merged = new HashMap<>();
        table.mergeInto(merged);
        for (int i = 0; i < names.length; i++) {
            assertEquals(i + 1L, merged.get(names[i]).impressions());
        }
    }

    @Test
    void overflowThrowsArithmeticException() {
        CampaignTable table = new CampaignTable(4);
        MemorySegment seg = MemorySegment.ofArray("CMP1".getBytes(StandardCharsets.UTF_8));
        int slot = table.slot(seg, 0, 4, CampaignTable.hash(seg, 0, 4));
        table.add(slot, Long.MAX_VALUE, 0, 0, 0);

        assertThrows(ArithmeticException.class, () -> table.add(slot, 1, 0, 0, 0));
    }

    @Test
    void mergeIntoSumsAcrossTables() {
        CampaignTable t1 = new CampaignTable(8);
        CampaignTable t2 = new CampaignTable(8);

        MemorySegment a = MemorySegment.ofArray("CMP_A".getBytes(StandardCharsets.UTF_8));
        MemorySegment b = MemorySegment.ofArray("CMP_B".getBytes(StandardCharsets.UTF_8));

        t1.add(t1.slot(a, 0, 5, CampaignTable.hash(a, 0, 5)), 100, 10, 500_000L, 1);
        t2.add(t2.slot(a, 0, 5, CampaignTable.hash(a, 0, 5)), 200, 20, 700_000L, 2);
        t2.add(t2.slot(b, 0, 5, CampaignTable.hash(b, 0, 5)), 50, 5, 100_000L, 1);

        Map<String, CampaignTotals> merged = new HashMap<>();
        t1.mergeInto(merged);
        t2.mergeInto(merged);

        assertEquals(2, merged.size());
        assertEquals(new CampaignTotals("CMP_A", 300, 30, 1_200_000L, 3), merged.get("CMP_A"));
        assertEquals(new CampaignTotals("CMP_B", 50, 5, 100_000L, 1), merged.get("CMP_B"));
    }

    @Test
    void slotAndSlotShortInteroperate() {
        CampaignTable table = new CampaignTable(8);
        MemorySegment seg = MemorySegment.ofArray("CMP001,extra".getBytes(StandardCharsets.UTF_8));
        long keyWord = 0x313030504D43L; // "CMP001" little-endian
        int hShort = CampaignTable.hashShort(keyWord, 6);
        int hFull = CampaignTable.hash(seg, 0, 6);
        assertEquals(hFull, hShort);

        int s1 = table.slotShort(seg, 0, keyWord, 6, hShort);
        int s2 = table.slot(seg, 0, 6, hFull);
        assertEquals(s1, s2);
    }
}
