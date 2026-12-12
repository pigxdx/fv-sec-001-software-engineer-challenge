package vn.flinters.adagg.model;

import java.util.List;

public record AggregationResult(List<CampaignTotals> campaigns, long acceptedRows, RejectStats rejects) {
}
