package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SimdJsonTest {

    private static final byte[] TWEET = """
            {
              "id": 1234567890123,
              "text": "hello \\u4e16\\u754c",
              "ratio": 0.75,
              "active": true,
              "missing": null,
              "tags": ["a", "b", "c"],
              "user": {"name": "alice", "verified": false}
            }
            """.getBytes(StandardCharsets.UTF_8);

    @Test
    void readsRootObjectFields() {
        try (JsonDocument doc = SimdJson.parse(TWEET)) {
            JsonValue root = doc.root();
            assertEquals(JsonValue.Type.OBJECT, root.type());
            assertEquals(JsonValue.Type.INT64, root.get("id").type());
            assertEquals(1234567890123L, root.get("id").asLong());
            // \u4e16\u754c escaped -> UTF-8 surrogate pairs/characters
            assertArrayEquals("hello \u4e16\u754c".getBytes(StandardCharsets.UTF_8),
                    root.get("text").asString().getBytes(StandardCharsets.UTF_8));
            assertEquals(0.75, root.get("ratio").asDouble());
            assertTrue(root.get("active").asBoolean());
            assertEquals(JsonValue.Type.NULL, root.get("missing").type());
            assertTrue(root.get("missing").isNull());
        }
    }

    @Test
    void walksNestedArraysAndObjects() {
        try (JsonDocument doc = SimdJson.parse(TWEET)) {
            JsonValue root = doc.root();
            JsonValue tags = root.get("tags");
            assertEquals(JsonValue.Type.ARRAY, tags.type());
            assertEquals(3, tags.size());
            assertEquals("a", tags.get(0).asString());
            assertEquals("c", tags.get(2).asString());

            JsonValue user = root.get("user");
            assertEquals(JsonValue.Type.OBJECT, user.type());
            assertEquals("alice", user.get("name").asString());
            assertFalse(user.get("verified").asBoolean());
        }
    }

    @Test
    void parsesWithOffsetAndLength() {
        byte[] padded = ("xxx" + "[1,2,3]" + "yyy").getBytes(StandardCharsets.UTF_8);
        try (JsonDocument doc = SimdJson.parse(padded, 3, 7)) {
            JsonValue root = doc.root();
            assertEquals(JsonValue.Type.ARRAY, root.type());
            assertEquals(3, root.size());
            assertEquals(2L, root.get(1).asLong());
        }
    }

    @Test
    void invalidJsonThrowsSimdJsonException() {
        SimdJsonException e = assertThrows(SimdJsonException.class,
                () -> SimdJson.parse("{\"a\":".getBytes(StandardCharsets.UTF_8)));
        assertEquals(SimdJsonException.Error.INVALID_JSON, e.error());
        assertFalse(e.getMessage().isBlank());
    }

    @Test
    void missingFieldReportsNoSuchField() {
        try (JsonDocument doc = SimdJson.parse(TWEET)) {
            JsonValue root = doc.root();
            SimdJsonException e = assertThrows(SimdJsonException.class,
                    () -> root.get("nope"));
            assertEquals(SimdJsonException.Error.NO_SUCH_FIELD, e.error());
        }
    }

    @Test
    void wrongTypeAccessReportsIncorrectType() {
        try (JsonDocument doc = SimdJson.parse(TWEET)) {
            JsonValue root = doc.root();
            SimdJsonException e = assertThrows(SimdJsonException.class,
                    () -> root.get("id").asString());
            assertEquals(SimdJsonException.Error.INCORRECT_TYPE, e.error());
            SimdJsonException e2 = assertThrows(SimdJsonException.class,
                    () -> root.get("tags").get(3));
            assertEquals(SimdJsonException.Error.INDEX_OUT_OF_BOUNDS, e2.error());
            SimdJsonException e3 = assertThrows(SimdJsonException.class,
                    () -> root.get("id").get("x"));
            assertEquals(SimdJsonException.Error.INCORRECT_TYPE, e3.error());
        }
    }

    @Test
    void closeReleasesAndRejectsFurtherUse() {
        JsonDocument doc = SimdJson.parse(TWEET);
        JsonValue root = doc.root();
        doc.close();
        assertThrows(IllegalStateException.class, root::type);
        doc.close(); // idempotent
    }

    @Test
    void reportsUpstreamVersion() {
        assertTrue(SimdJson.version().startsWith("5."), SimdJson.version());
    }

    @Test
    void reportsBindingVersion() {
        assertEquals("0.1.0", SimdJson.ffiVersion());
    }
}
