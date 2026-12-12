package vn.flinters.adagg.model;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RejectStatsTest {

    @Test
    void keepsFiveEarliestSamplesAcrossMerge() {
        AtomicInteger supplierCalls = new AtomicInteger();

        RejectStats first = new RejectStats();
        first.record(RejectReason.INVALID_DATE, 30, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-30";
        });
        first.record(RejectReason.INVALID_DATE, 10, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-10";
        });
        first.record(RejectReason.INVALID_SPEND, 50, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-50";
        });
        first.record(RejectReason.INVALID_CLICKS, 40, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-40";
        });
        first.record(RejectReason.INVALID_IMPRESSIONS, 20, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-20";
        });
        first.record(RejectReason.INVALID_CONVERSIONS, 60, "line", () -> {
            supplierCalls.incrementAndGet();
            return "line-60";
        });

        assertEquals(5, supplierCalls.get());

        RejectStats second = new RejectStats();
        second.record(RejectReason.WRONG_FIELD_COUNT, 15, "line", () -> "line-15");
        second.record(RejectReason.WRONG_FIELD_COUNT, 25, "line", () -> "line-25");

        first.mergeFrom(second);

        assertEquals(8, first.total());
        assertEquals(2, first.count(RejectReason.INVALID_DATE));
        assertEquals(2, first.count(RejectReason.WRONG_FIELD_COUNT));
        List<Long> positions = first.samples().stream().map(RejectedRow::position).toList();
        assertEquals(List.of(10L, 15L, 20L, 25L, 30L), positions);
    }
}
