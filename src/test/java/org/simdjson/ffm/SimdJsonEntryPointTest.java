package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Verifies that SimdJson exposes both DOM (Gson-style) and On-Demand entry points. */
class SimdJsonEntryPointTest {

    private static final String JSON = "{\"a\":1,\"b\":[true,\"x\"]}";

    @Test
    void domEntriesOnSimdJson() {
        JsonObject root = SimdJson.parseString(JSON).getAsJsonObject();
        assertEquals(1, root.get("a").getAsInt());
        assertEquals(1, SimdJson.parse(JSON.getBytes(StandardCharsets.UTF_8)).getAsJsonObject().get("a").getAsInt());
        assertEquals(1, SimdJson.parse("xx{\"a\":1}yy".getBytes(StandardCharsets.UTF_8), 2, 7)
                .getAsJsonObject().get("a").getAsInt());
        assertEquals(1, SimdJson.parseReader(new StringReader(JSON)).getAsJsonObject().get("a").getAsInt());
        assertEquals(JsonValueType.BIGINT, SimdJson.parseStringStrictNumbers(
                "{\"big\":123456789012345678901234567890}").getAsJsonObject().get("big").type());

        List<JsonElement> many = SimdJson.parseMany("[1]\n[2]");
        assertEquals(2, many.size());
        assertEquals(1, many.get(0).getAsJsonArray().get(0).getAsInt());
        List<JsonElement> manyBytes = SimdJson.parseMany("[3]\n[4]".getBytes(StandardCharsets.UTF_8));
        assertEquals(4, manyBytes.get(1).getAsJsonArray().get(0).getAsInt());
        List<JsonElement> manySlice = SimdJson.parseMany("xx[5]yy".getBytes(StandardCharsets.UTF_8), 2, 3);
        assertEquals(5, manySlice.get(0).getAsJsonArray().get(0).getAsInt());
    }

    @Test
    void parseFileAliasAndLoadAgree() throws Exception {
        Path file = Files.createTempFile("simdjson-entry", ".json");
        try {
            Files.writeString(file, JSON);
            assertEquals(1, SimdJson.parseFile(file).getAsJsonObject().get("a").getAsInt());
            assertEquals(1, SimdJson.load(file).getAsJsonObject().get("a").getAsInt());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void onDemandEntriesOnSimdJson() {
        try (OnDemandDocument doc = SimdJson.parseOnDemand(JSON)) {
            assertEquals(1L, doc.root().getAsObject().get("a").getAsLong());
        }
        try (OnDemandDocument doc = SimdJson.parseOnDemand(JSON.getBytes(StandardCharsets.UTF_8))) {
            assertEquals(1L, doc.root().getAsObject().get("a").getAsLong());
        }
        try (OnDemandDocument doc = SimdJson.parseOnDemand("xx[7]yy".getBytes(StandardCharsets.UTF_8), 2, 3)) {
            assertEquals(7L, doc.root().getAsArray().get(0).getAsLong());
        }
        byte[] source = "{\"k\":true}".getBytes(StandardCharsets.UTF_8);
        try (OnDemandDocument doc = SimdJson.parseOnDemandCopy(source)) {
            java.util.Arrays.fill(source, (byte) 0);
            assertTrue(doc.root().getAsObject().get("k").getAsBoolean());
        }
    }
}
