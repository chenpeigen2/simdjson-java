package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SimdJsonTest {

    private static final String JSON = """
            {
              "id": 1234567890123,
              "text": "hello \\u4e16\\u754c",
              "ratio": 0.75,
              "active": true,
              "missing": null,
              "tags": ["a", "b", "c"],
              "user": {"name": "alice", "verified": false}
            }
            """;

    @Test
    void parsesObjectLikeGson() {
        JsonElement element = JsonParser.parseString(JSON);
        assertTrue(element.isJsonObject());
        JsonObject object = element.getAsJsonObject();

        assertEquals(7, object.size());
        assertTrue(object.has("user"));
        assertFalse(object.has("nope"));
        assertNull(object.get("nope"));

        assertEquals(1234567890123L, object.get("id").getAsLong());
        assertEquals(JsonValueType.INT64, object.get("id").type());
        assertEquals("hello \u4e16\u754c", object.get("text").getAsString());
        assertEquals(0.75, object.get("ratio").getAsDouble());
        assertTrue(object.get("active").getAsBoolean());
        assertTrue(object.get("missing").isJsonNull());
        assertFalse(object.get("missing").isJsonPrimitive());

        assertEquals(List.of("id", "text", "ratio", "active", "missing", "tags", "user"),
                new ArrayList<>(object.keySet()));
        Map<String, JsonElement> map = object.asMap();
        assertEquals("alice", map.get("user").getAsJsonObject().get("name").getAsString());
    }

    @Test
    void walksArraysAndIterators() {
        JsonObject object = JsonParser.parseString(JSON).getAsJsonObject();
        JsonArray tags = object.get("tags").getAsJsonArray();
        assertTrue(object.get("tags").isJsonArray());
        assertEquals(3, tags.size());
        assertEquals("a", tags.get(0).getAsString());
        assertEquals("c", tags.get(2).getAsString());
        List<String> values = new ArrayList<>();
        for (JsonElement tag : tags) {
            values.add(tag.getAsString());
        }
        assertEquals(List.of("a", "b", "c"), values);
        assertThrows(IndexOutOfBoundsException.class, () -> tags.get(3));
        assertThrows(IndexOutOfBoundsException.class, () -> tags.get(-1));
    }

    @Test
    void primitiveConversionsMatchGson() {
        JsonObject object = JsonParser.parseString(JSON).getAsJsonObject();
        JsonPrimitive id = object.get("id").getAsJsonPrimitive();
        assertTrue(id.isNumber());
        assertEquals("1234567890123", id.getAsString());
        assertEquals(1234567890123L, id.getAsNumber().longValue());

        JsonPrimitive ratio = object.get("ratio").getAsJsonPrimitive();
        assertEquals(0.75, ratio.getAsDouble());
        assertEquals(0.75f, ratio.getAsFloat());

        JsonPrimitive name = object.get("user").getAsJsonObject().get("name").getAsJsonPrimitive();
        assertTrue(name.isString());
        assertEquals("alice", name.getAsString());

        JsonPrimitive numberString = JsonParser.parseString("\"42\"").getAsJsonPrimitive();
        assertEquals(42, numberString.getAsInt());
        assertEquals(42L, numberString.getAsLong());
        assertEquals(42.0, numberString.getAsDouble());

        JsonPrimitive bool = JsonParser.parseString("true").getAsJsonPrimitive();
        assertTrue(bool.isBoolean());
        assertTrue(bool.getAsBoolean());
        assertEquals("true", bool.getAsString());

        assertThrows(UnsupportedOperationException.class, () -> JsonParser.parseString("null").getAsString());
        assertThrows(NumberFormatException.class,
                () -> JsonParser.parseString("\"abc\"").getAsJsonPrimitive().getAsInt());
        assertThrows(IllegalStateException.class, () -> JsonParser.parseString("{}").getAsJsonPrimitive());
    }

    @Test
    void serializationRoundTripsCompactJson() {
        JsonObject object = JsonParser.parseString(JSON).getAsJsonObject();
        String compact = object.toString();
        assertEquals("{\"id\":1234567890123,\"text\":\"hello \u4e16\u754c\",\"ratio\":0.75,"
                + "\"active\":true,\"missing\":null,\"tags\":[\"a\",\"b\",\"c\"],"
                + "\"user\":{\"name\":\"alice\",\"verified\":false}}", compact);
        assertTrue(object.toPrettyString(2).contains("\n  \"id\": 1234567890123"));
    }

    @Test
    void parsesSliceAndReader() {
        byte[] padded = ("xxx" + "[1,2,3]" + "yyy").getBytes(StandardCharsets.UTF_8);
        JsonArray array = JsonParser.parse(padded, 3, 7).getAsJsonArray();
        assertEquals(3, array.size());
        assertEquals(2L, array.get(1).getAsLong());

        JsonObject fromReader = JsonParser.parseReader(new java.io.StringReader(JSON)).getAsJsonObject();
        assertEquals("alice", fromReader.get("user").getAsJsonObject().get("name").getAsString());
    }

    @Test
    void invalidJsonThrowsJsonSyntaxExceptionWithCode() {
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class, () -> JsonParser.parseString("{\"a\":"));
        assertTrue(e.error() != JsonError.OK);
        assertFalse(e.getMessage().isBlank());
        assertThrows(JsonParseException.class, () -> JsonParser.parseString(""));
        assertThrows(JsonSyntaxException.class, () -> JsonParser.parseString("not json"));
    }

    @Test
    void jsonPointerAndJsonPathResolveValues() {
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertEquals("b", root.atPointer("/tags/1").getAsString());
        assertEquals("alice", root.atPointer("/user/name").getAsString());
        assertNull(root.atPointer("/user/unknown"));
        assertNull(root.atPointer("/tags/99"));
        assertThrows(JsonSyntaxException.class, () -> root.atPointer("no-leading-slash"));

        assertEquals("c", root.atPath("$.tags[2]").getAsString());
        assertEquals("alice", root.atPath("$.user.name").getAsString());
        assertNull(root.atPath("$.user.unknown"));

        List<JsonElement> wildcard = root.atPathWithWildcard("$.tags[*]");
        assertEquals(3, wildcard.size());
        assertEquals("a", wildcard.get(0).getAsString());
    }

    @Test
    void uint64AndBigIntegersAreExposed() {
        JsonObject unsigned = JsonParser.parseString("{\"u\":18446744073709551615}").getAsJsonObject();
        assertEquals(JsonValueType.UINT64, unsigned.get("u").type());
        assertEquals("18446744073709551615", unsigned.get("u").getAsString());
        assertEquals(new BigInteger("18446744073709551615"),
                unsigned.get("u").getAsJsonPrimitive().getAsBigInteger());

        JsonObject big = JsonParser.parseStringStrictNumbers(
                "{\"big\":123456789012345678901234567890}").getAsJsonObject();
        assertEquals(JsonValueType.BIGINT, big.get("big").type());
        assertEquals("123456789012345678901234567890", big.get("big").getAsString());
    }

    @Test
    void parsesMultipleDocuments() {
        List<JsonElement> docs = JsonParser.parseMany("[1,2]\n{\"a\":1}\n3");
        assertEquals(3, docs.size());
        assertEquals(2, docs.get(0).getAsJsonArray().size());
        assertEquals(1, docs.get(1).getAsJsonObject().get("a").getAsInt());
        assertEquals(3, docs.get(2).getAsInt());
        assertTrue(JsonParser.parseMany("  \n ").isEmpty());
    }

    @Test
    void minifyAndValidateUtf8() {
        assertEquals("{\"a\":1}", SimdJson.minify(" { \"a\" : 1 } "));
        assertTrue(SimdJson.validateUtf8("hello \u4e16\u754c"));
        assertFalse(SimdJson.validateUtf8(new byte[] {(byte) 0xC3, (byte) 0x28}));
    }

    @Test
    void exposesImplementationsAndVersions() {
        assertTrue(SimdJson.version().startsWith("5."), SimdJson.version());
        assertEquals("0.2.0", SimdJson.ffiVersion());
        assertTrue(SimdJson.padding() > 0);

        String active = SimdJson.activeImplementation();
        assertFalse(active.isBlank());
        List<SimdJson.Implementation> implementations = SimdJson.availableImplementations();
        assertTrue(implementations.stream().anyMatch(i -> i.name().equals(active) && i.supportedByRuntime()));
        SimdJson.useImplementation(active);
        SimdJson.useImplementation("detect");
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class,
                () -> SimdJson.useImplementation("no-such-implementation"));
        assertEquals(JsonError.UNKNOWN, e.error());
        assertEquals(JsonError.NO_SUCH_FIELD.message(), SimdJson.errorMessage(JsonError.NO_SUCH_FIELD.code()));
        assertTrue(JsonError.TAPE_ERROR.isFatal());
    }

    @Test
    void loadsJsonFromFile() throws Exception {
        Path file = Files.createTempFile("simdjson-test", ".json");
        try {
            Files.writeString(file, JSON);
            JsonObject object = SimdJson.load(file).getAsJsonObject();
            assertEquals("alice", object.get("user").getAsJsonObject().get("name").getAsString());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void onDemandParsesObjectArrayAndFields() {
        try (OnDemandDocument document = new OnDemandParser().parse(JSON.getBytes(StandardCharsets.UTF_8))) {
            OnDemandValue root = document.root();
            assertEquals(JsonValueType.OBJECT, root.type());
            OnDemandObject object = root.getAsObject();
            assertEquals(7, object.size());
            assertEquals(1234567890123L, object.get("id").getAsLong());
            assertEquals("hello \u4e16\u754c", object.get("text").getAsString());
            assertEquals(0.75, object.get("ratio").getAsDouble());
            assertTrue(object.get("active").getAsBoolean());
            assertEquals(JsonValueType.NULL, object.get("missing").type());
        }

        try (OnDemandDocument document = new OnDemandParser().parse("{\"tags\":[\"a\",\"b\",\"c\"]}")) {
            OnDemandArray tags = document.root().getAsObject().get("tags").getAsArray();
            assertEquals(3, tags.size());
            assertEquals("b", tags.get(1).getAsString());
        }

        try (OnDemandDocument document = new OnDemandParser().parse("{\"tags\":[\"a\",\"b\",\"c\"]}")) {
            OnDemandArray tags = document.root().getAsObject().get("tags").getAsArray();
            List<String> seen = new ArrayList<>();
            for (OnDemandValue value : tags) {
                seen.add(value.getAsString());
            }
            assertEquals(List.of("a", "b", "c"), seen);
        }
    }

    @Test
    void onDemandIteratesFieldsAndSupportsRawJsonAndPointers() {
        try (OnDemandDocument document = new OnDemandParser().parse(
                "{\"a\":1,\"b\":{\"c\":[10,20]},\"d\":123456789012345678901234567890}")) {
            OnDemandObject object = document.root().getAsObject();
            List<String> keys = new ArrayList<>();
            List<String> values = new ArrayList<>();
            for (OnDemandField field : object) {
                keys.add(field.getKey());
                if (field.getKey().equals("a")) {
                    values.add(Long.toString(field.getValue().getAsLong()));
                } else if (field.getKey().equals("d")) {
                    values.add(field.getValue().getAsBigInteger());
                } else {
                    values.add(field.getValue().rawJson());
                }
            }
            assertEquals(List.of("a", "b", "d"), keys);
            assertEquals(List.of("1", "{\"c\":[10,20]}", "123456789012345678901234567890"), values);
        }

        try (OnDemandDocument document = new OnDemandParser().parse("{\"a\":{\"b\":42}}")) {
            OnDemandValue value = document.root().atPointer("/a/b");
            assertEquals(42L, value.getAsLong());
        }

        try (OnDemandDocument document = new OnDemandParser().parse("\"scalar\"")) {
            OnDemandValue root = document.root();
            assertEquals(JsonValueType.STRING, root.type());
            assertEquals("\"scalar\"", root.rawJsonToken());
            assertEquals("\"scalar\"", root.rawJson());
            assertEquals("scalar", root.getAsString());
        }
    }

    @Test
    void onDemandDocumentRejectsUseAfterClose() {
        OnDemandDocument document = new OnDemandParser().parse("{\"a\":1}");
        OnDemandValue root = document.root();
        document.close();
        assertThrows(IllegalStateException.class, root::type);
        document.close();
    }
}
