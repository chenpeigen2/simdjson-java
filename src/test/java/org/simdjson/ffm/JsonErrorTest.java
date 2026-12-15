package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonErrorTest {

    private static final Map<String, Integer> EXPECTED_CODES = new LinkedHashMap<>();

    static {
        String[] names = {
            "OK", "CAPACITY", "MEMALLOC", "TAPE_ERROR", "DEPTH_ERROR", "STRING_ERROR",
            "T_ATOM_ERROR", "F_ATOM_ERROR", "N_ATOM_ERROR", "NUMBER_ERROR", "BIGINT_ERROR",
            "UTF8_ERROR", "UNINITIALIZED", "EMPTY", "UNESCAPED_CHARS", "UNCLOSED_STRING",
            "UNSUPPORTED_ARCHITECTURE", "INCORRECT_TYPE", "NUMBER_OUT_OF_RANGE",
            "INDEX_OUT_OF_BOUNDS", "NO_SUCH_FIELD", "IO_ERROR", "INVALID_JSON_POINTER",
            "INVALID_URI_FRAGMENT", "UNEXPECTED_ERROR", "PARSER_IN_USE",
            "OUT_OF_ORDER_ITERATION", "INSUFFICIENT_PADDING", "INCOMPLETE_ARRAY_OR_OBJECT",
            "SCALAR_DOCUMENT_AS_VALUE", "OUT_OF_BOUNDS", "TRAILING_CONTENT",
            "OUT_OF_CAPACITY", "UNKNOWN_FIELD"
        };
        for (int i = 0; i < names.length; i++) {
            EXPECTED_CODES.put(names[i], i);
        }
        EXPECTED_CODES.put("UNKNOWN", 99);
    }

    @Test
    void allCodesMatchNativeHeaderTable() {
        assertEquals(EXPECTED_CODES.size(), JsonError.values().length);
        for (Map.Entry<String, Integer> entry : EXPECTED_CODES.entrySet()) {
            JsonError error = JsonError.valueOf(entry.getKey());
            assertEquals(entry.getValue().intValue(), error.code(), entry.getKey());
            assertEquals(error, JsonError.fromCode(error.code()));
            assertFalse(error.message().isBlank(), entry.getKey());
        }
        assertEquals(JsonError.UNKNOWN, JsonError.fromCode(12345));
    }

    @Test
    void fatalErrors() {
        assertTrue(JsonError.TAPE_ERROR.isFatal());
        assertTrue(JsonError.INCOMPLETE_ARRAY_OR_OBJECT.isFatal());
        assertFalse(JsonError.NO_SUCH_FIELD.isFatal());
        assertFalse(JsonError.OK.isFatal());
    }

    @Test
    void exceptionHierarchyAndAccessors() {
        JsonParseException parseException = new JsonParseException("msg");
        assertEquals("msg", parseException.getMessage());

        RuntimeException cause = new RuntimeException("cause");
        JsonParseException withCause = new JsonParseException("msg", cause);
        assertSame(cause, withCause.getCause());

        JsonSyntaxException syntax = new JsonSyntaxException(JsonError.NO_SUCH_FIELD.code());
        assertEquals(JsonError.NO_SUCH_FIELD, syntax.error());
        assertEquals(JsonError.NO_SUCH_FIELD.code(), syntax.errorCode());
        assertTrue(syntax.getMessage().contains("NO_SUCH_FIELD"));
        assertTrue(syntax instanceof JsonParseException);

        JsonSyntaxException unknown = new JsonSyntaxException(424242);
        assertEquals(JsonError.UNKNOWN, unknown.error());
        assertEquals(424242, unknown.errorCode());
    }

    @Test
    void valueTypeEnumLookup() {
        assertEquals(9, JsonValueType.values().length);
        assertEquals(JsonValueType.BIGINT, JsonValueType.valueOf("BIGINT"));
        assertEquals(JsonValueType.OBJECT, JsonValueType.fromCode(7));
        assertThrows(IllegalStateException.class, () -> JsonValueType.fromCode(99));
        assertThrows(IllegalStateException.class, () -> JsonValueType.fromCode(-1));
    }
}
