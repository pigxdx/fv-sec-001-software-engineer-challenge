package vn.flinters.adagg.report;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.flinters.adagg.model.CampaignTotals;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RankingTest {

    @Test
    void ctrDescendingThenIdAscending() {
        CampaignTotals b = new CampaignTotals("B", 100, 10, 0, 0);
        CampaignTotals a = new CampaignTotals("A", 100, 10, 0, 0);
        CampaignTotals c = new CampaignTotals("C", 100, 20, 0, 0);

        List<CampaignTotals> ranked = Ranking.topByCtr(List.of(b, a, c), 10);

        assertEquals(List.of("C", "A", "B"), ranked.stream().map(CampaignTotals::campaignId).toList());
    }

    @Test
    void ctrExcludesZeroImpressions() {
        CampaignTotals zero = new CampaignTotals("ZERO", 0, 0, 100, 1);
        CampaignTotals valid = new CampaignTotals("VALID", 100, 5, 100, 1);

        List<CampaignTotals> ranked = Ranking.topByCtr(List.of(zero, valid), 10);

        assertEquals(List.of("VALID"), ranked.stream().map(CampaignTotals::campaignId).toList());
    }

    @Test
    void ctrUsesExactValueNotRounded() {
        CampaignTotals x = new CampaignTotals("X", 1_000_000, 49_999, 0, 0);
        CampaignTotals y = new CampaignTotals("Y", 1_000_000, 50_001, 0, 0);

        List<CampaignTotals> ranked = Ranking.topByCtr(List.of(x, y), 10);

        assertEquals(List.of("Y", "X"), ranked.stream().map(CampaignTotals::campaignId).toList());
    }

    @Test
    void cpaAscendingExcludesZeroConversions() {
        CampaignTotals higher = new CampaignTotals("HIGH", 100, 10, 20_000_000, 2);
        CampaignTotals lower = new CampaignTotals("LOW", 100, 10, 10_000_000, 2);
        CampaignTotals zeroConv = new CampaignTotals("ZERO", 100, 10, 5_000_000, 0);

        List<CampaignTotals> ranked = Ranking.topByCpa(List.of(higher, lower, zeroConv), 10);

        assertEquals(List.of("LOW", "HIGH"), ranked.stream().map(CampaignTotals::campaignId).toList());
    }

    @Test
    void limitsToTen() {
        List<CampaignTotals> fifteen = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            fifteen.add(new CampaignTotals("C" + i, 1000, i, i * 1_000_000L, 1));
        }

        assertEquals(10, Ranking.topByCtr(fifteen, 10).size());
        assertEquals(3, Ranking.topByCtr(fifteen.subList(0, 3), 10).size());
        assertEquals(10, Ranking.topByCpa(fifteen, 10).size());
        assertEquals(3, Ranking.topByCpa(fifteen.subList(0, 3), 10).size());
    }
}
