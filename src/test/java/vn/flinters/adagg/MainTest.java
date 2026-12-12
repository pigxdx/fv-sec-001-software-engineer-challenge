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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    @Test
    void noArgumentsPrintsUsageAndReturns2() {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(errBytes, true, StandardCharsets.UTF_8);

        int exitCode = Main.run(new String[0], out, err);

        assertEquals(2, exitCode);
        assertTrue(errBytes.toString(StandardCharsets.UTF_8).contains("Usage:"));
    }

    @Test
    void missingInputReturns2(@TempDir Path dir) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int exitCode = Main.run(
                new String[]{"--input", dir.resolve("missing.csv").toString(), "--output", dir.resolve("out").toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(2, exitCode);
    }

    @Test
    void inputIsDirectoryReturns2(@TempDir Path dir) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int exitCode = Main.run(
                new String[]{"--input", dir.toString(), "--output", dir.resolve("out").toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(2, exitCode);
    }

    @Test
    void invalidHeaderReturns2(@TempDir Path dir) throws IOException {
        Path bad = dir.resolve("bad.csv");
        Files.writeString(bad, "wrong,header\n1,2\n", StandardCharsets.UTF_8);
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int exitCode = Main.run(
                new String[]{"--input", bad.toString(), "--output", dir.resolve("out").toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(2, exitCode);
    }

    @Test
    void outputIsExistingFileReturns1(@TempDir Path dir) throws IOException {
        Path input = dir.resolve("input.csv");
        Files.writeString(input,
                "campaign_id,date,impressions,clicks,spend,conversions\nCMP1,2025-01-01,10,1,1.00,1\n",
                StandardCharsets.UTF_8);
        Path existingFile = dir.resolve("not-a-dir");
        Files.writeString(existingFile, "occupied", StandardCharsets.UTF_8);

        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int exitCode = Main.run(
                new String[]{"--input", input.toString(), "--output", existingFile.toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(1, exitCode);
    }

    @Test
    void summaryPrintedToStderr(@TempDir Path dir) throws IOException {
        Path input = dir.resolve("input.csv");
        try (InputStream in = Objects.requireNonNull(
                MainTest.class.getResourceAsStream("/golden/input.csv"),
                "Missing golden input")) {
            Files.write(input, in.readAllBytes());
        }
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        int exitCode = Main.run(
                new String[]{"--input", input.toString(), "--output", dir.resolve("out").toString()},
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));

        assertEquals(0, exitCode);
        String err = errBytes.toString(StandardCharsets.UTF_8);
        assertTrue(err.contains("rows=5"), "Actual err: " + err);
    }
}
