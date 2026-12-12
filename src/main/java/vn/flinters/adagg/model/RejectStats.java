package vn.flinters.adagg.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

public final class RejectStats {

    public static final int MAX_SAMPLES = 5;

    private final long[] counts = new long[RejectReason.values().length];
    private final List<RejectedRow> samples = new ArrayList<>(MAX_SAMPLES);
    private long total;

    public void record(RejectReason reason, long position, String positionKind, Supplier<String> content) {
        counts[reason.ordinal()]++;
        total++;

        if (samples.size() < MAX_SAMPLES || position < samples.get(samples.size() - 1).position()) {
            RejectedRow row = new RejectedRow(position, positionKind, reason, content.get());
            insertSample(row);
        }
    }

    public long count(RejectReason reason) {
        return counts[reason.ordinal()];
    }

    public long total() {
        return total;
    }

    public List<RejectedRow> samples() {
        return List.copyOf(samples);
    }

    public void mergeFrom(RejectStats other) {
        for (int i = 0; i < counts.length; i++) {
            counts[i] += other.counts[i];
        }
        total += other.total;
        for (RejectedRow row : other.samples) {
            if (samples.size() < MAX_SAMPLES || row.position() < samples.get(samples.size() - 1).position()) {
                insertSample(row);
            }
        }
    }

    private void insertSample(RejectedRow row) {
        samples.add(row);
        samples.sort(Comparator.comparingLong(RejectedRow::position));
        if (samples.size() > MAX_SAMPLES) {
            samples.remove(samples.size() - 1);
        }
    }
}
