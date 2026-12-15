package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class JsonNullTest {

    @Test
    void nullIdentityAndConversions() {
        JsonElement element = JsonParser.parseString("null");
        assertTrue(element instanceof JsonNull);
        JsonNull jsonNull = (JsonNull) element;
        assertTrue(jsonNull.isJsonNull());
        assertFalse(jsonNull.isJsonPrimitive());
        assertFalse(jsonNull.isJsonObject());
        assertFalse(jsonNull.isJsonArray());
        assertEquals(JsonValueType.NULL, jsonNull.type());
        assertEquals("null", jsonNull.toString());

        List<Function<JsonNull, Object>> calls = List.of(
                n -> n.getAsString(),
                n -> n.getAsBoolean(),
                n -> n.getAsNumber(),
                n -> n.getAsInt(),
                n -> n.getAsLong(),
                n -> n.getAsFloat(),
                n -> n.getAsDouble(),
                n -> n.getAsBigDecimal(),
                n -> n.getAsBigInteger(),
                n -> n.getAsShort(),
                n -> n.getAsByte());
        for (Function<JsonNull, Object> call : calls) {
            assertThrows(UnsupportedOperationException.class, () -> call.apply(jsonNull));
        }
        assertThrows(IllegalStateException.class, jsonNull::getAsJsonObject);
        assertThrows(IllegalStateException.class, jsonNull::getAsJsonArray);
        assertThrows(IllegalStateException.class, jsonNull::getAsJsonPrimitive);
    }
}
