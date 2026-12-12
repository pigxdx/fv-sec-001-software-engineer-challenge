package vn.flinters.adagg.cli;

import java.nio.file.Path;
import java.util.Locale;

public record CliOptions(Path input, Path output, int threads, Engine engine) {

    public static CliOptions parse(String[] args) throws UsageException {
        if (args == null || args.length == 0) {
            throw new UsageException("No arguments provided");
        }

        Path input = null;
        Path output = null;
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors());
        Engine engine = Engine.FAST;

        for (int i = 0; i < args.length; i++) {
            String flag = args[i];
            switch (flag) {
                case "--input" -> input = Path.of(requireValue(args, ++i, flag));
                case "--output" -> output = Path.of(requireValue(args, ++i, flag));
                case "--threads" -> {
                    String raw = requireValue(args, ++i, flag);
                    try {
                        threads = Integer.parseInt(raw);
                    } catch (NumberFormatException e) {
                        throw new UsageException("Invalid --threads value: " + raw);
                    }
                    if (threads <= 0) {
                        throw new UsageException("--threads must be positive: " + threads);
                    }
                }
                case "--engine" -> {
                    String raw = requireValue(args, ++i, flag).toLowerCase(Locale.ROOT);
                    engine = switch (raw) {
                        case "fast" -> Engine.FAST;
                        case "simple" -> Engine.SIMPLE;
                        default -> throw new UsageException("Unknown --engine value: " + raw);
                    };
                }
                default -> throw new UsageException("Unknown argument: " + flag);
            }
        }

        if (input == null) {
            throw new UsageException("Missing required --input");
        }
        if (output == null) {
            throw new UsageException("Missing required --output");
        }

        return new CliOptions(input, output, threads, engine);
    }

    private static String requireValue(String[] args, int index, String flag) throws UsageException {
        if (index >= args.length || args[index].isEmpty()) {
            throw new UsageException("Missing value for " + flag);
        }
        return args[index];
    }
}
