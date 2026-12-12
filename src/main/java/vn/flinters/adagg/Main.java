package vn.flinters.adagg;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import vn.flinters.adagg.cli.CliOptions;
import vn.flinters.adagg.cli.Engine;
import vn.flinters.adagg.cli.UsageException;
import vn.flinters.adagg.engine.Aggregator;
import vn.flinters.adagg.engine.fast.FastAggregator;
import vn.flinters.adagg.engine.simple.SimpleAggregator;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.input.InvalidHeaderException;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.CampaignTotals;
import vn.flinters.adagg.report.MemoryStats;
import vn.flinters.adagg.report.Ranking;
import vn.flinters.adagg.report.ReportWriter;
import vn.flinters.adagg.report.RunSummary;

public final class Main {

    private static final int TOP_LIMIT = 10;
    private static final String USAGE =
            "Usage: java -jar ad-aggregator.jar --input <csv> --output <dir> [--threads N] [--engine fast|simple]";

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        CliOptions opts;
        try {
            opts = CliOptions.parse(args);
        } catch (UsageException e) {
            err.println("Error: " + e.getMessage());
            err.println(USAGE);
            return 2;
        }

        Path input = opts.input();
        if (!Files.exists(input)) {
            err.println("Error: input file not found: " + input);
            return 2;
        }
        if (Files.isDirectory(input)) {
            err.println("Error: input path is a directory: " + input);
            return 2;
        }
        if (!Files.isReadable(input)) {
            err.println("Error: input file is not readable: " + input);
            return 2;
        }

        try {
            CsvHeader header = CsvHeader.read(input);
            Engine engine = opts.engine();
            if (engine == Engine.FAST && !header.canonical()) {
                err.println("Warning: non-canonical CSV header; falling back to simple engine");
                engine = Engine.SIMPLE;
            }

            long startNanos = System.nanoTime();
            Aggregator aggregator = (engine == Engine.FAST)
                    ? new FastAggregator(opts.threads())
                    : new SimpleAggregator();
            AggregationResult result = aggregator.aggregate(input, header);

            List<CampaignTotals> topCtr = Ranking.topByCtr(result.campaigns(), TOP_LIMIT);
            List<CampaignTotals> topCpa = Ranking.topByCpa(result.campaigns(), TOP_LIMIT);

            Files.createDirectories(opts.output());
            ReportWriter.write(opts.output().resolve("top10_ctr.csv"), topCtr);
            ReportWriter.write(opts.output().resolve("top10_cpa.csv"), topCpa);

            long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;
            int effectiveThreads = (engine == Engine.FAST) ? opts.threads() : 1;
            RunSummary.print(err, engine, effectiveThreads, result, elapsedMillis, MemoryStats.readCurrent());
            return 0;
        } catch (InvalidHeaderException | NoSuchFileException e) {
            err.println("Error: " + e.getMessage());
            return 2;
        } catch (IOException | ArithmeticException e) {
            err.println("Error: " + e.getMessage());
            return 1;
        }
    }
}
