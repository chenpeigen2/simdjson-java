package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class JsonElementTest {

    private static final String JSON = "{\"s\":\"txt\",\"n\":42,\"f\":1.5,\"b\":true,\"z\":null,"
            + "\"a\":[1,2],\"o\":{\"k\":\"v\"}}";

    @Test
    void typeAndTypeChecks() {
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertEquals(JsonValueType.OBJECT, root.type());
        assertTrue(root.isJsonObject());
        assertFalse(root.isJsonArray());
        assertFalse(root.isJsonNull());
        assertFalse(root.isJsonPrimitive());

        JsonArray array = root.get("a").getAsJsonArray();
        assertEquals(JsonValueType.ARRAY, array.type());
        assertTrue(array.isJsonArray());

        JsonElement string = root.get("s");
        assertEquals(JsonValueType.STRING, string.type());
        assertTrue(string.isJsonPrimitive());
        assertTrue(root.get("b").isJsonPrimitive());
        assertTrue(root.get("z").isJsonNull());
        assertFalse(root.get("z").isJsonPrimitive());
    }

    @Test
    void getAsContainerSuccessAndFailures() {
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertSame(root, root.getAsJsonObject());
        JsonArray array = root.get("a").getAsJsonArray();
        assertEquals(2, array.size());
        JsonPrimitive primitive = root.get("s").getAsJsonPrimitive();
        assertEquals("txt", primitive.getAsString());

        assertThrows(IllegalStateException.class, () -> root.get("s").getAsJsonObject());
        assertThrows(IllegalStateException.class, () -> root.get("s").getAsJsonArray());
        assertThrows(IllegalStateException.class, () -> root.get("a").getAsJsonPrimitive());
        assertThrows(IllegalStateException.class, () -> root.get("z").getAsJsonPrimitive());
    }

    @Test
    void defaultCoercionsOnContainerThrowUnsupported() {
        JsonElement array = JsonParser.parseString("[1]");
        List<Function<JsonElement, Object>> calls = List.of(
                e -> e.getAsString(),
                e -> e.getAsBoolean(),
                e -> e.getAsNumber(),
                e -> e.getAsInt(),
                e -> e.getAsLong(),
                e -> e.getAsFloat(),
                e -> e.getAsDouble(),
                e -> e.getAsBigDecimal(),
                e -> e.getAsBigInteger(),
                e -> e.getAsShort(),
                e -> e.getAsByte());
        for (Function<JsonElement, Object> call : calls) {
            assertThrows(UnsupportedOperationException.class, () -> call.apply(array));
        }
    }

    @Test
    void jsonPointerResolution() {
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertEquals("v", root.atPointer("/o/k").getAsString());
        assertEquals(2, root.atPointer("/a/1").getAsInt());
        assertNull(root.atPointer("/missing"));
        assertNull(root.atPointer("/a/9"));
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class, () -> root.atPointer("bad-pointer"));
        assertEquals(JsonError.INVALID_JSON_POINTER, e.error());
    }

    @Test
    void jsonPathResolutionAndWildcard() {
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertEquals("v", root.atPath("$.o.k").getAsString());
        assertEquals(2, root.atPath("$.a[1]").getAsInt());
        assertNull(root.atPath("$.o.missing"));
        List<JsonElement> wildcard = root.atPathWithWildcard("$.a[*]");
        assertEquals(2, wildcard.size());
        assertEquals(1, wildcard.get(0).getAsInt());
        assertEquals(2, wildcard.get(1).getAsInt());
        assertTrue(root.atPathWithWildcard("$.missing[*]").isEmpty());
    }

    @Test
    void serializationMethods() {
        JsonElement root = JsonParser.parseString(" { \"a\" : [ 1, 2 ] } ");
        assertEquals("{\"a\":[1,2]}", root.toString());
        String prettyDefault = root.toPrettyString();
        assertTrue(prettyDefault.contains("\n  \"a\""), prettyDefault);
        String pretty4 = root.toPrettyString(4);
        assertTrue(pretty4.contains("\n    \"a\""), pretty4);
        assertEquals("42", JsonParser.parseString(" 42 ").toString());
    }
}
