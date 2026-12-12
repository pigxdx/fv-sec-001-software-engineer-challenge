package vn.flinters.adagg.testutil;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import vn.flinters.adagg.model.RejectReason;

public final class CsvGenerator {

    private static final String HEADER = "campaign_id,date,impressions,clicks,spend,conversions";

    private CsvGenerator() {
    }

    public static Path write(
            Path dir,
            long seed,
            int rows,
            int campaigns,
            double malformedRatio,
            boolean crlf,
            boolean finalNewline) throws IOException {
        Path file = dir.resolve("gen-" + seed + ".csv");
        String eol = crlf ? "\r\n" : "\n";
        Random rng = new Random(seed);
        RejectReason[] reasons = RejectReason.values();
        int badIdx = 0;

        try (BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            out.write(HEADER);
            if (rows == 0) {
                if (finalNewline) {
                    out.write(eol);
                }
                return file;
            }
            out.write(eol);

            for (int i = 0; i < rows; i++) {
                if (i > 0) {
                    out.write(eol);
                }
                if (rng.nextDouble() < 0.01) {
                    // Occasional blank line; ignored by both engines
                    continue;
                }
                if (rng.nextDouble() < malformedRatio) {
                    RejectReason reason = reasons[badIdx++ % reasons.length];
                    out.write(malformedRow(reason, rng));
                } else {
                    String id = "CMP" + String.format("%03d", rng.nextInt(campaigns) + 1);
                    String date = String.format("2025-%02d-%02d", rng.nextInt(12) + 1, rng.nextInt(28) + 1);
                    long imp = rng.nextInt(50_000);
                    long clicks = rng.nextInt(2_500);
                    long spendCents = rng.nextInt(500_000);
                    long conv = rng.nextInt(250);
                    out.write(id);
                    out.write(',');
                    out.write(date);
                    out.write(',');
                    out.write(Long.toString(imp));
                    out.write(',');
                    out.write(Long.toString(clicks));
                    out.write(',');
                    if (rng.nextInt(10) == 0) {
                        out.write(Long.toString(spendCents / 100));
                    } else {
                        out.write(String.format("%d.%06d", spendCents / 100, (spendCents % 100) * 10_000L + rng.nextInt(10_000)));
                    }
                    out.write(',');
                    out.write(Long.toString(conv));
                }
            }

            if (finalNewline) {
                out.write(eol);
            }
        }

        return file;
    }

    private static String malformedRow(RejectReason reason, Random rng) {
        return switch (reason) {
            case WRONG_FIELD_COUNT -> rng.nextBoolean()
                    ? "CMP001,2025-01-01,1,1,1"
                    : "CMP001,bad,1,1,1,1,1";
            case INVALID_CAMPAIGN_ID -> rng.nextBoolean()
                    ? ",2025-01-01,1,1,1,1"
                    : "X".repeat(65) + ",2025-01-01,1,1,1,1";
            case INVALID_DATE -> switch (rng.nextInt(3)) {
                case 0 -> "CMP001,2025-13-01,1,1,1,1";
                case 1 -> "CMP001,2025-01-32,1,1,1,1";
                default -> "CMP001,2025/01/01,1,1,1,1";
            };
            case INVALID_IMPRESSIONS -> rng.nextBoolean()
                    ? "CMP001,2025-01-01,-5,1,1,1"
                    : "CMP001,2025-01-01,1234567890123456,1,1,1";
            case INVALID_CLICKS -> "CMP001,2025-01-01,1,abc,1,1";
            case INVALID_SPEND -> switch (rng.nextInt(3)) {
                case 0 -> "CMP001,2025-01-01,1,1,1.,1";
                case 1 -> "CMP001,2025-01-01,1,1,.50,1";
                default -> "CMP001,2025-01-01,1,1,1.1234567,1";
            };
            case INVALID_CONVERSIONS -> "CMP001,2025-01-01,1,1,1,nope";
        };
    }
}
