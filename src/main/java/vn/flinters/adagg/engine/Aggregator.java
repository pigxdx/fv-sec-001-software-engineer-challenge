package vn.flinters.adagg.engine;

import java.io.IOException;
import java.nio.file.Path;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.model.AggregationResult;

public interface Aggregator {

    AggregationResult aggregate(Path input, CsvHeader header) throws IOException;
}
