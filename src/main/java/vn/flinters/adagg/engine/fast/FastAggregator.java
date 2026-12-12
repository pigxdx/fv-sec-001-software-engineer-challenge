package vn.flinters.adagg.engine.fast;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import vn.flinters.adagg.engine.Aggregator;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.CampaignTotals;
import vn.flinters.adagg.model.RejectStats;

public final class FastAggregator implements Aggregator {

    public static final long DEFAULT_CHUNK_SIZE = 4L << 20;

    private final int threads;
    private final long chunkSize;

    public FastAggregator(int threads) {
        this(threads, DEFAULT_CHUNK_SIZE);
    }

    public FastAggregator(int threads, long chunkSize) {
        if (threads <= 0) {
            throw new IllegalArgumentException("threads must be positive: " + threads);
        }
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive: " + chunkSize);
        }
        this.threads = threads;
        this.chunkSize = chunkSize;
    }

    @Override
    public AggregationResult aggregate(Path input, CsvHeader header) throws IOException {
        if (!header.canonical()) {
            throw new IllegalArgumentException("FastAggregator requires canonical column order");
        }

        try (FileChannel channel = FileChannel.open(input, StandardOpenOption.READ)) {
            long fileSize = channel.size();
            if (fileSize == 0 || header.dataOffset() >= fileSize) {
                return new AggregationResult(List.of(), 0L, new RejectStats());
            }

            try (Arena arena = Arena.ofShared()) {
                MemorySegment seg = channel.map(FileChannel.MapMode.READ_ONLY, 0, fileSize, arena);
                long[] boundaries = ChunkPlanner.plan(seg, header.dataOffset(), chunkSize);
                int chunkCount = boundaries.length - 1;
                int workerCount = Math.min(threads, Math.max(1, chunkCount));

                CampaignTable[] tables = new CampaignTable[workerCount];
                RejectStats[] workerRejects = new RejectStats[workerCount];
                long[] workerAccepted = new long[workerCount];
                AtomicInteger nextChunk = new AtomicInteger(0);
                AtomicReference<Throwable> failure = new AtomicReference<>();

                if (workerCount == 1) {
                    runWorker(seg, boundaries, chunkCount, nextChunk, tables, workerRejects, workerAccepted, 0, failure);
                } else {
                    Thread[] workers = new Thread[workerCount];
                    for (int i = 0; i < workerCount; i++) {
                        final int idx = i;
                        workers[i] = Thread.ofPlatform()
                                .name("adagg-worker-" + idx)
                                .start(() -> runWorker(
                                        seg, boundaries, chunkCount, nextChunk,
                                        tables, workerRejects, workerAccepted, idx, failure));
                    }
                    for (Thread worker : workers) {
                        try {
                            worker.join();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IOException("Interrupted while aggregating", e);
                        }
                    }
                }

                Throwable err = failure.get();
                if (err != null) {
                    if (err instanceof RuntimeException re) {
                        throw re;
                    }
                    if (err instanceof Error e) {
                        throw e;
                    }
                    throw new IOException("Worker failed", err);
                }

                Map<String, CampaignTotals> merged = new HashMap<>();
                RejectStats totalRejects = new RejectStats();
                long totalAccepted = 0;
                for (int i = 0; i < workerCount; i++) {
                    tables[i].mergeInto(merged);
                    totalRejects.mergeFrom(workerRejects[i]);
                    totalAccepted += workerAccepted[i];
                }

                List<CampaignTotals> campaigns = new ArrayList<>(merged.values());
                campaigns.sort(Comparator.comparing(CampaignTotals::campaignId));
                return new AggregationResult(List.copyOf(campaigns), totalAccepted, totalRejects);
            }
        }
    }

    private static void runWorker(
            MemorySegment seg,
            long[] boundaries,
            int chunkCount,
            AtomicInteger nextChunk,
            CampaignTable[] tables,
            RejectStats[] workerRejects,
            long[] workerAccepted,
            int idx,
            AtomicReference<Throwable> failure) {
        try {
            CampaignTable table = new CampaignTable(64);
            RejectStats rejects = new RejectStats();
            RowParser parser = new RowParser(seg, table, rejects);
            long accepted = 0;

            while (failure.get() == null) {
                int chunk = nextChunk.getAndIncrement();
                if (chunk >= chunkCount) {
                    break;
                }
                accepted += parser.parse(boundaries[chunk], boundaries[chunk + 1]);
            }

            tables[idx] = table;
            workerRejects[idx] = rejects;
            workerAccepted[idx] = accepted;
        } catch (Throwable t) {
            failure.compareAndSet(null, t);
        }
    }
}
