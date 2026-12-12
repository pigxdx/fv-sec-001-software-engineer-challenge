package vn.flinters.adagg.report;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import vn.flinters.adagg.model.CampaignTotals;

public final class Ranking {

    private static final Comparator<CampaignTotals> BY_CTR_DESC =
            ((Comparator<CampaignTotals>) (a, b) ->
                    Fractions.compare(b.clicks(), b.impressions(), a.clicks(), a.impressions()))
                    .thenComparing(CampaignTotals::campaignId);

    private static final Comparator<CampaignTotals> BY_CPA_ASC =
            ((Comparator<CampaignTotals>) (a, b) ->
                    Fractions.compare(a.spendMicros(), a.conversions(), b.spendMicros(), b.conversions()))
                    .thenComparing(CampaignTotals::campaignId);

    private Ranking() {
    }

    public static List<CampaignTotals> topByCtr(Collection<CampaignTotals> all, int limit) {
        return all.stream()
                .filter(c -> c.impressions() > 0)
                .sorted(BY_CTR_DESC)
                .limit(limit)
                .toList();
    }

    public static List<CampaignTotals> topByCpa(Collection<CampaignTotals> all, int limit) {
        return all.stream()
                .filter(c -> c.conversions() > 0)
                .sorted(BY_CPA_ASC)
                .limit(limit)
                .toList();
    }
}
