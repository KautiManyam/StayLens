package com.staylens.ingest;

import org.springframework.boot.ApplicationArguments;

import java.util.List;

/** Small helpers for the one-shot CLI commands ({@code ingest}, {@code embed}). */
final class CliArgs {

    private CliArgs() {}

    /** True when the first non-option argument is {@code command}. */
    static boolean isCommand(ApplicationArguments args, String command) {
        List<String> nonOption = args.getNonOptionArgs();
        return !nonOption.isEmpty() && nonOption.getFirst().equals(command);
    }

    static String string(ApplicationArguments args, String name, String fallback) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.isEmpty() || values.getFirst().isBlank()) {
            if (fallback == null) throw new IllegalArgumentException("missing required option --" + name + "=...");
            return fallback;
        }
        return values.getFirst().strip();
    }

    static int integer(ApplicationArguments args, String name, int fallback) {
        String v = string(args, name, Integer.toString(fallback));
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + name + " must be an integer, got " + v);
        }
    }
}
