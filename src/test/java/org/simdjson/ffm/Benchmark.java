package org.simdjson.ffm;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Parse and traversal throughput comparison against common Java JSON
 * libraries.
 *
 * <p>Two workloads are measured on the same input:
 * <ol>
 *   <li><b>Parse only</b>: build each library's tree representation
 *       (simdjson DOM, Gson JsonElement, fastjson2 JSONObject/JSONArray,
 *       Jackson JsonNode).</li>
 *   <li><b>Parse + full traversal</b>: parse the tree, then visit every
 *       record and aggregate active count, balance, tag count and profile
 *       visits. This also includes simdjson-ffm's On-Demand single-pass scan,
 *       which reads the same fields in document order without building a
 *       tree.</li>
 * </ol>
 *
 * <p>Input decoding to a Java String happens once outside the timed loop;
 * simdjson-ffm is given the original UTF-8 bytes.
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

    @FunctionalInterface
    private interface Traverser {
        long run(byte[] bytes, String text) throws Exception;
    }

    private record ParseCandidate(String name, String version, TreeParser parser) {
    }

    private record TraverseCandidate(String name, String version, Traverser traverser) {
    }

    private record Result(String name, String version, double opsPerSecond, double mbPerSecond,
            long checksum) {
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
        String simdjsonVersion = "ffi " + SimdJson.ffiVersion();
        String gsonVersion = versionOf(JsonParser.class, "2.13.2");
        String fastjson2Version = versionOf(JSON.class, "2.0.66");
        String jacksonVersion = versionOf(ObjectMapper.class, "2.22.4");

        List<ParseCandidate> parseCandidates = List.of(
                new ParseCandidate("simdjson-ffm (DOM)", simdjsonVersion, (raw, s) -> SimdJson.parse(raw)),
                new ParseCandidate("Gson", gsonVersion, (raw, s) -> JsonParser.parseString(s)),
                new ParseCandidate("fastjson2", fastjson2Version, (raw, s) -> JSON.parse(s)),
                new ParseCandidate("Jackson", jacksonVersion, (raw, s) -> mapper.readTree(s)));

        int warmup = Math.max(5, iterations / 5);
        List<Result> parseResults = measureParse(parseCandidates, bytes, text, warmup, iterations);
        System.out.println();
        System.out.println("### Parse only");
        printTable(parseResults);

        List<TraverseCandidate> traverseCandidates = List.of(
                new TraverseCandidate("simdjson-ffm (DOM)", simdjsonVersion, Benchmark::traverseSimdjsonDom),
                new TraverseCandidate("simdjson-ffm (On-Demand)", simdjsonVersion,
                        Benchmark::traverseSimdjsonOnDemand),
                new TraverseCandidate("Gson", gsonVersion, Benchmark::traverseGson),
                new TraverseCandidate("fastjson2", fastjson2Version, Benchmark::traverseFastjson2),
                new TraverseCandidate("Jackson", jacksonVersion, (raw, s) -> traverseJackson(mapper, s)));

        List<Result> traverseResults = measureTraverse(traverseCandidates, bytes, text, warmup, iterations);
        verifyChecksums(traverseResults);
        System.out.println();
        System.out.println("### Parse + full traversal");
        printTable(traverseResults);
    }

    private static List<Result> measureParse(List<ParseCandidate> candidates, byte[] bytes, String text,
            int warmup, int iterations) throws Exception {
        List<Result> results = new ArrayList<>();
        for (ParseCandidate candidate : candidates) {
            long sink = 0;
            for (int i = 0; i < warmup; i++) {
                sink += candidate.parser().parse(bytes, text) == null ? 0 : 1;
            }
            long start = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                sink += candidate.parser().parse(bytes, text) == null ? 0 : 1;
            }
            long elapsed = System.nanoTime() - start;
            double seconds = elapsed / 1e9;
            double opsPerSecond = iterations / seconds;
            double mbPerSecond = (bytes.length * (double) iterations) / seconds / (1024 * 1024);
            results.add(new Result(candidate.name(), candidate.version(), opsPerSecond, mbPerSecond, sink));
            System.out.printf("  parse     %-26s %10.1f ops/s %10.1f MB/s%n",
                    candidate.name(), opsPerSecond, mbPerSecond);
        }
        return results;
    }

    private static List<Result> measureTraverse(List<TraverseCandidate> candidates, byte[] bytes, String text,
            int warmup, int iterations) throws Exception {
        List<Result> results = new ArrayList<>();
        for (TraverseCandidate candidate : candidates) {
            long checksum = 0;
            for (int i = 0; i < warmup; i++) {
                checksum = candidate.traverser().run(bytes, text);
            }
            long start = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                checksum = candidate.traverser().run(bytes, text);
            }
            long elapsed = System.nanoTime() - start;
            double seconds = elapsed / 1e9;
            double opsPerSecond = iterations / seconds;
            double mbPerSecond = (bytes.length * (double) iterations) / seconds / (1024 * 1024);
            results.add(new Result(candidate.name(), candidate.version(), opsPerSecond, mbPerSecond, checksum));
            System.out.printf("  traverse  %-26s %10.1f ops/s %10.1f MB/s (checksum=%d)%n",
                    candidate.name(), opsPerSecond, mbPerSecond, checksum);
        }
        return results;
    }

    private static void verifyChecksums(List<Result> results) {
        long expected = results.get(0).checksum();
        for (Result result : results) {
            if (result.checksum() != expected) {
                throw new IllegalStateException("Checksum mismatch for " + result.name()
                        + ": expected " + expected + " but was " + result.checksum());
            }
        }
    }

    private static void printTable(List<Result> results) {
        List<Result> sorted = new ArrayList<>(results);
        sorted.sort(Comparator.comparingDouble(Result::opsPerSecond).reversed());
        System.out.println("| Library | Version | Throughput (ops/s) | Throughput (MB/s) |");
        System.out.println("|---|---|---:|---:|");
        for (Result result : sorted) {
            System.out.printf("| %s | %s | %.1f | %.1f |%n",
                    result.name(), result.version(), result.opsPerSecond(), result.mbPerSecond());
        }
    }

    /** Aggregate used by every traversal implementation: balance + active + visits + tags. */
    private static long checksum(long balance, long active, long visits, long tags) {
        return balance + active + visits + tags;
    }

    private static long traverseSimdjsonDom(byte[] bytes, String text) {
        JsonArray array = SimdJson.parse(bytes).getAsJsonArray();
        int size = array.size();
        long balance = 0;
        long active = 0;
        long visits = 0;
        long tags = 0;
        for (int i = 0; i < size; i++) {
            JsonObject record = array.get(i).getAsJsonObject();
            if (record.get("active").getAsBoolean()) {
                active++;
            }
            balance += record.get("balance").getAsLong();
            tags += record.get("tags").getAsJsonArray().size();
            visits += record.get("profile").getAsJsonObject().get("visits").getAsLong();
        }
        return checksum(balance, active, visits, tags);
    }

    /** Reads only active, balance, tags and profile.visits in document order. */
    private static long traverseSimdjsonOnDemand(byte[] bytes, String text) {
        try (OnDemandDocument document = SimdJson.parseOnDemand(bytes)) {
            OnDemandArray array = document.root().getAsArray();
            long balance = 0;
            long active = 0;
            long visits = 0;
            long tags = 0;
            for (OnDemandValue element : array) {
                OnDemandObject record = element.getAsObject();
                if (record.get("active").getAsBoolean()) {
                    active++;
                }
                balance += record.get("balance").getAsLong();
                tags += record.get("tags").getAsArray().size();
                visits += record.get("profile").getAsObject().get("visits").getAsLong();
            }
            return checksum(balance, active, visits, tags);
        }
    }

    private static long traverseGson(byte[] bytes, String text) {
        com.google.gson.JsonArray array = JsonParser.parseString(text).getAsJsonArray();
        long balance = 0;
        long active = 0;
        long visits = 0;
        long tags = 0;
        for (com.google.gson.JsonElement element : array) {
            com.google.gson.JsonObject record = element.getAsJsonObject();
            if (record.get("active").getAsBoolean()) {
                active++;
            }
            balance += record.get("balance").getAsLong();
            tags += record.get("tags").getAsJsonArray().size();
            visits += record.get("profile").getAsJsonObject().get("visits").getAsLong();
        }
        return checksum(balance, active, visits, tags);
    }

    private static long traverseFastjson2(byte[] bytes, String text) {
        JSONArray array = JSON.parseArray(text);
        long balance = 0;
        long active = 0;
        long visits = 0;
        long tags = 0;
        for (int i = 0; i < array.size(); i++) {
            JSONObject record = array.getJSONObject(i);
            if (record.getBooleanValue("active")) {
                active++;
            }
            balance += record.getLongValue("balance");
            tags += record.getJSONArray("tags").size();
            visits += record.getJSONObject("profile").getLongValue("visits");
        }
        return checksum(balance, active, visits, tags);
    }

    private static long traverseJackson(ObjectMapper mapper, String text) throws Exception {
        JsonNode array = mapper.readTree(text);
        long balance = 0;
        long active = 0;
        long visits = 0;
        long tags = 0;
        for (JsonNode record : array) {
            if (record.get("active").asBoolean()) {
                active++;
            }
            balance += record.get("balance").asLong();
            tags += record.get("tags").size();
            visits += record.get("profile").get("visits").asLong();
        }
        return checksum(balance, active, visits, tags);
    }

    private static String versionOf(Class<?> type, String fallback) {
        Package pkg = type.getPackage();
        String version = pkg == null ? null : pkg.getImplementationVersion();
        return version == null || version.isBlank() ? fallback : version;
    }
}
