package vn.flinters.adagg.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public record MemoryStats(long peakRssKb, long rssAnonKb, long rssFileKb) {

    private static final Path PROC_STATUS = Path.of("/proc/self/status");

    public static Optional<MemoryStats> readCurrent() {
        if (!Files.isReadable(PROC_STATUS)) {
            return Optional.empty();
        }
        try {
            String content = Files.readString(PROC_STATUS, StandardCharsets.UTF_8);
            long peakRssKb = -1L;
            long rssAnonKb = 0L;
            long rssFileKb = 0L;

            for (String line : content.split("\n")) {
                if (line.startsWith("VmHWM:")) {
                    peakRssKb = parseKb(line);
                } else if (line.startsWith("RssAnon:")) {
                    rssAnonKb = parseKb(line);
                } else if (line.startsWith("RssFile:")) {
                    rssFileKb = parseKb(line);
                }
            }

            if (peakRssKb < 0L) {
                return Optional.empty();
            }
            return Optional.of(new MemoryStats(peakRssKb, rssAnonKb, rssFileKb));
        } catch (IOException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static long parseKb(String line) {
        int colon = line.indexOf(':');
        if (colon < 0) {
            return -1L;
        }
        String rest = line.substring(colon + 1).trim();
        int space = rest.indexOf(' ');
        String digits = space >= 0 ? rest.substring(0, space) : rest;
        return Long.parseLong(digits);
    }
}
