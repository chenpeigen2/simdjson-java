package org.simdjson.ffm;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Simple throughput baseline: parses a JSON file repeatedly and walks a
 * twitter.json-style structure. Not a substitute for JMH, but enough to
 * compare against pure-Java parsers on the same machine.
 *
 * Usage: java ... Benchmark <file> [iterations]
 */
public final class Benchmark {

    private Benchmark() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: Benchmark <file.json> [iterations]");
            System.exit(1);
        }
        Path file = Path.of(args[0]);
        int iterations = args.length > 1 ? Integer.parseInt(args[1]) : 2000;
        byte[] json = Files.readAllBytes(file);

        System.out.println("simdjson version: " + SimdJson.version());
        System.out.println("file: " + file + " (" + json.length + " bytes)");

        int warmup = Math.max(10, iterations / 10);
        for (int i = 0; i < warmup; i++) {
            parseAndWalk(json);
        }

        long start = System.nanoTime();
        long sink = 0;
        for (int i = 0; i < iterations; i++) {
            sink += parseAndWalk(json);
        }
        long elapsed = System.nanoTime() - start;

        double seconds = elapsed / 1e9;
        double opsPerSecond = iterations / seconds;
        double mbPerSecond = (json.length * (double) iterations) / seconds / (1024 * 1024);
        System.out.printf("iterations: %d (sink=%d)%n", iterations, sink);
        System.out.printf("throughput: %.1f ops/s, %.1f MB/s%n", opsPerSecond, mbPerSecond);
    }

    private static long parseAndWalk(byte[] json) {
        try (JsonDocument doc = SimdJson.parse(json)) {
            JsonValue root = doc.root();
            // twitter.json shape: {"statuses": [{"user": {"screen_name": ...}}]}
            JsonValue statuses = root.get("statuses");
            int count = statuses.size();
            long matched = 0;
            for (int i = 0; i < count; i++) {
                JsonValue user = statuses.get(i).get("user");
                if (user.get("default_profile").asBoolean()) {
                    matched += user.get("screen_name").asString().length();
                }
            }
            return matched + count;
        }
    }
}
