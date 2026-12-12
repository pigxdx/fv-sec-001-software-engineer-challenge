package vn.flinters.adagg.report;

import java.io.PrintStream;
import java.util.Locale;
import java.util.Optional;
import vn.flinters.adagg.cli.Engine;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.RejectReason;
import vn.flinters.adagg.model.RejectedRow;

public final class RunSummary {

    private RunSummary() {
    }

    public static void print(
            PrintStream err,
            Engine engine,
            int threads,
            AggregationResult r,
            long elapsedMillis,
            Optional<MemoryStats> mem) {
        err.printf(
                Locale.ROOT,
                "engine=%s threads=%d rows=%d rejected=%d campaigns=%d elapsed_ms=%d%n",
                engine.name().toLowerCase(Locale.ROOT),
                threads,
                r.acceptedRows(),
                r.rejects().total(),
                r.campaigns().size(),
                elapsedMillis);

        mem.ifPresent(m -> err.printf(
                Locale.ROOT,
                "peak_rss_mb=%.1f rss_anon_mb=%.1f rss_file_mb=%.1f%n",
                m.peakRssKb() / 1024.0,
                m.rssAnonKb() / 1024.0,
                m.rssFileKb() / 1024.0));

        for (RejectReason reason : RejectReason.values()) {
            long count = r.rejects().count(reason);
            if (count > 0) {
                err.printf(Locale.ROOT, "rejected[%s]=%d%n", reason.name(), count);
            }
        }

        for (RejectedRow sample : r.rejects().samples()) {
            err.printf(
                    Locale.ROOT,
                    "sample %s %d %s: %s%n",
                    sample.positionKind(),
                    sample.position(),
                    sample.reason().name(),
                    sample.content());
        }
    }
}
