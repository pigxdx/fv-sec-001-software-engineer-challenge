package vn.flinters.adagg;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EndToEndTest {

    @Test
    void goldenOutputsBothEngines(@TempDir Path dir) throws IOException {
        Path input = dir.resolve("input.csv");
        Files.write(input, readResource("/golden/input.csv"));
        byte[] expectedCtr = readResource("/golden/top10_ctr.csv");
        byte[] expectedCpa = readResource("/golden/top10_cpa.csv");

        for (String engine : new String[]{"fast", "simple"}) {
            Path outDir = dir.resolve("out-" + engine);
            ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
            ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

            int code = Main.run(
                    new String[]{"--input", input.toString(), "--output", outDir.toString(), "--engine", engine},
                    new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                    new PrintStream(errBytes, true, StandardCharsets.UTF_8));

            assertEquals(0, code, "engine=" + engine + " err=" + errBytes.toString(StandardCharsets.UTF_8));
            assertArrayEquals(expectedCtr, Files.readAllBytes(outDir.resolve("top10_ctr.csv")),
                    "top10_ctr mismatch for " + engine);
            assertArrayEquals(expectedCpa, Files.readAllBytes(outDir.resolve("top10_cpa.csv")),
                    "top10_cpa mismatch for " + engine);
        }
    }

    @Test
    void createsMissingOutputDir(@TempDir Path dir) throws IOException {
        Path input = dir.resolve("input.csv");
        Files.write(input, readResource("/golden/input.csv"));
        Path nestedOut = dir.resolve("a/b/c");

        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int code = Main.run(
                new String[]{"--input", input.toString(), "--output", nestedOut.toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(0, code);
        assertTrue(Files.isRegularFile(nestedOut.resolve("top10_ctr.csv")));
        assertTrue(Files.isRegularFile(nestedOut.resolve("top10_cpa.csv")));
    }

    @Test
    void reorderedHeaderFallsBackToSimpleWithWarning(@TempDir Path dir) throws IOException {
        Path input = dir.resolve("reordered.csv");
        Files.writeString(input,
                "date,campaign_id,impressions,clicks,spend,conversions\n"
                        + "2025-01-01,CMP001,100,10,5.00,1\n",
                StandardCharsets.UTF_8);
        Path outDir = dir.resolve("out");
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int code = Main.run(
                new String[]{"--input", input.toString(), "--output", outDir.toString(), "--engine", "fast"},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(0, code);
        String err = errBytes.toString(StandardCharsets.UTF_8);
        assertTrue(err.contains("falling back to simple engine"), "Actual err: " + err);
        assertTrue(Files.readString(outDir.resolve("top10_ctr.csv"), StandardCharsets.UTF_8).contains("CMP001"));
    }

    private static byte[] readResource(String path) throws IOException {
        try (InputStream in = Objects.requireNonNull(
                EndToEndTest.class.getResourceAsStream(path),
                "Missing resource: " + path)) {
            return in.readAllBytes();
        }
    }
}
