package vn.flinters.adagg.engine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import vn.flinters.adagg.engine.fast.FastAggregator;
import vn.flinters.adagg.engine.simple.SimpleAggregator;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.input.InvalidHeaderException;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.RejectReason;
import vn.flinters.adagg.testutil.CsvGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DifferentialTest {

    static List<Arguments> configs() {
        List<Arguments> list = new ArrayList<>();
        long[] seeds = {1L, 2L, 3L};
        int[] threads = {1, 2, 4};
        long[] chunkSizes = {64L, 4096L, FastAggregator.DEFAULT_CHUNK_SIZE};
        boolean[] crlfs = {true, false};
        for (long seed : seeds) {
            for (int t : threads) {
                for (long chunk : chunkSizes) {
                    for (boolean crlf : crlfs) {
                        list.add(Arguments.of(seed, t, chunk, crlf));
                    }
                }
            }
        }
        return list;
    }

    @ParameterizedTest
    @MethodSource("configs")
    void matchesSimpleEngine(long seed, int threads, long chunkSize, boolean crlf, @TempDir Path dir)
            throws IOException, InvalidHeaderException {
        boolean finalNewline = (seed % 2) == 0;
        Path file = CsvGenerator.write(dir, seed, 20_000, 50, 0.02, crlf, finalNewline);
        CsvHeader header = CsvHeader.read(file);

        AggregationResult expected = new SimpleAggregator().aggregate(file, header);
        AggregationResult actual = new FastAggregator(threads, chunkSize).aggregate(file, header);

        assertEquals(expected.campaigns(), actual.campaigns());
        assertEquals(expected.acceptedRows(), actual.acceptedRows());
        for (RejectReason reason : RejectReason.values()) {
            assertEquals(expected.rejects().count(reason), actual.rejects().count(reason),
                    "Mismatch for " + reason);
        }
    }
}
