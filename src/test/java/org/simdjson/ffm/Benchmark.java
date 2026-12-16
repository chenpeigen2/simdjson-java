package org.simdjson.ffm;

import com.alibaba.fastjson2.JSON;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Parse-throughput comparison against common Java JSON libraries.
 *
 * <p>Each library parses the same JSON input into its tree representation
 * (simdjson DOM, Gson JsonElement, fastjson2 JSONObject/JSONArray, Jackson
 * JsonNode). Input decoding to a Java String happens once outside the timed
 * loop; simdjson-ffm is given the original UTF-8 bytes.
 *
 * <p>Usage: {@code Benchmark <dataset.json> [iterations]}
 */
public final class Benchmark {

    private Benchmark() {
    }

    @FunctionalInterface
    private interface TreeParser {
        Object parse(byte[] bytes, String text) throws Exception;
    }

    private record Candidate(String name, String version, TreeParser parser) {
    }

    private record Result(String name, String version, double opsPerSecond, double mbPerSecond) {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: Benchmark <dataset.json> [iterations]");
            System.exit(1);
        }
        Path file = Path.of(args[0]);
        int iterations = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        byte[] bytes = Files.readAllBytes(file);
        String text = new String(bytes, StandardCharsets.UTF_8);

        System.out.println("simdjson: " + SimdJson.version() + " (ffi " + SimdJson.ffiVersion() + ")");
        System.out.println("dataset: " + file + " (" + bytes.length + " bytes)");
        System.out.println("iterations: " + iterations);

        ObjectMapper mapper = new ObjectMapper();
        List<Candidate> candidates = List.of(
                new Candidate("simdjson-ffm (DOM)", "ffi " + SimdJson.ffiVersion(),
                        (raw, s) -> SimdJson.parse(raw)),
                new Candidate("Gson", versionOf(JsonParser.class, "2.13.2"),
                        (raw, s) -> JsonParser.parseString(s)),
                new Candidate("fastjson2", versionOf(JSON.class, "2.0.66"),
                        (raw, s) -> JSON.parse(s)),
                new Candidate("Jackson", versionOf(ObjectMapper.class, "2.22.4"),
                        (raw, s) -> mapper.readTree(s)));

        int warmup = Math.max(5, iterations / 5);
        List<Result> results = new ArrayList<>();
        for (Candidate candidate : candidates) {
            long sink = run(candidate.parser(), bytes, text, warmup);
            long start = System.nanoTime();
            sink += run(candidate.parser(), bytes, text, iterations);
            long elapsed = System.nanoTime() - start;
            double seconds = elapsed / 1e9;
            double opsPerSecond = iterations / seconds;
            double mbPerSecond = (bytes.length * (double) iterations) / seconds / (1024 * 1024);
            results.add(new Result(candidate.name(), candidate.version(), opsPerSecond, mbPerSecond));
            System.out.printf("  %-22s %10.1f ops/s %10.1f MB/s (sink=%d)%n",
                    candidate.name(), opsPerSecond, mbPerSecond, sink);
        }

        results.sort(Comparator.comparingDouble(Result::opsPerSecond).reversed());
        System.out.println();
        System.out.println("| Library | Version | Throughput (ops/s) | Throughput (MB/s) |");
        System.out.println("|---|---|---:|---:|");
        for (Result result : results) {
            System.out.printf("| %s | %s | %.1f | %.1f |%n",
                    result.name(), result.version(), result.opsPerSecond(), result.mbPerSecond());
        }
    }

    private static long run(TreeParser parser, byte[] bytes, String text, int iterations) throws Exception {
        long sink = 0;
        for (int i = 0; i < iterations; i++) {
            Object parsed = parser.parse(bytes, text);
            sink += parsed == null ? 0 : 1;
        }
        return sink;
    }

    private static String versionOf(Class<?> type, String fallback) {
        Package pkg = type.getPackage();
        String version = pkg == null ? null : pkg.getImplementationVersion();
        return version == null || version.isBlank() ? fallback : version;
    }
}
