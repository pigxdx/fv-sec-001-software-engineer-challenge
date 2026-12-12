package vn.flinters.adagg.cli;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CliOptionsTest {

    @Test
    void parsesAllFlags() throws UsageException {
        CliOptions opts = CliOptions.parse(new String[]{
                "--input", "a.csv",
                "--output", "out",
                "--threads", "3",
                "--engine", "simple"
        });

        assertEquals(Path.of("a.csv"), opts.input());
        assertEquals(Path.of("out"), opts.output());
        assertEquals(3, opts.threads());
        assertEquals(Engine.SIMPLE, opts.engine());
    }

    @Test
    void defaults() throws UsageException {
        CliOptions opts = CliOptions.parse(new String[]{"--input", "a.csv", "--output", "out"});

        assertEquals(Path.of("a.csv"), opts.input());
        assertEquals(Path.of("out"), opts.output());
        assertEquals(Math.max(1, Runtime.getRuntime().availableProcessors()), opts.threads());
        assertEquals(Engine.FAST, opts.engine());
    }

    @Test
    void rejectsMissingInput() {
        assertThrows(UsageException.class, () -> CliOptions.parse(new String[]{"--output", "out"}));
    }

    @Test
    void rejectsMissingOutput() {
        assertThrows(UsageException.class, () -> CliOptions.parse(new String[]{"--input", "a.csv"}));
    }

    @Test
    void rejectsUnknownFlag() {
        assertThrows(UsageException.class, () -> CliOptions.parse(
                new String[]{"--input", "a.csv", "--output", "out", "--bogus", "1"}));
    }

    @Test
    void rejectsNonPositiveThreads() {
        assertThrows(UsageException.class, () -> CliOptions.parse(
                new String[]{"--input", "a.csv", "--output", "out", "--threads", "0"}));
        assertThrows(UsageException.class, () -> CliOptions.parse(
                new String[]{"--input", "a.csv", "--output", "out", "--threads", "-2"}));
        assertThrows(UsageException.class, () -> CliOptions.parse(
                new String[]{"--input", "a.csv", "--output", "out", "--threads", "abc"}));
    }

    @Test
    void rejectsUnknownEngine() {
        assertThrows(UsageException.class, () -> CliOptions.parse(
                new String[]{"--input", "a.csv", "--output", "out", "--engine", "turbo"}));
    }
}
