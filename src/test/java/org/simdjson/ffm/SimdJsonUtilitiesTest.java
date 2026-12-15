package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimdJsonUtilitiesTest {

    @Test
    void versionsPaddingAndErrorMessage() {
        assertTrue(SimdJson.version().startsWith("5."));
        assertEquals("0.2.0", SimdJson.ffiVersion());
        assertTrue(SimdJson.padding() >= 64);
        assertTrue(SimdJson.errorMessage(JsonError.NO_SUCH_FIELD.code()).contains("field"));
        assertEquals("Success", SimdJson.errorMessage(JsonError.OK.code()));
    }

    @Test
    void implementationsListingSelection() {
        String active = SimdJson.activeImplementation();
        assertFalse(active.isBlank());

        List<SimdJson.Implementation> implementations = SimdJson.availableImplementations();
        assertFalse(implementations.isEmpty());
        assertTrue(implementations.stream().anyMatch(i -> i.name().equals(active)));
        SimdJson.Implementation first = implementations.get(0);
        assertNotNull(first.name());
        assertFalse(first.name().isBlank());
        assertNotNull(first.description());
        // record accessors
        assertEquals(first.name(), first.name());
        assertEquals(first.description(), first.description());
        assertEquals(first.supportedByRuntime(), first.supportedByRuntime());

        SimdJson.useImplementation(active);
        assertEquals(active, SimdJson.activeImplementation());
        SimdJson.useImplementation("detect");
        assertFalse(SimdJson.activeImplementation().isBlank());

        JsonSyntaxException unknown = assertThrows(JsonSyntaxException.class,
                () -> SimdJson.useImplementation("not-an-implementation"));
        assertEquals(JsonError.UNKNOWN, unknown.error());
    }

    @Test
    void validateUtf8ByteArraysAndStrings() {
        assertTrue(SimdJson.validateUtf8("hello \u4e16\u754c"));
        assertTrue(SimdJson.validateUtf8("hello \u4e16\u754c".getBytes(StandardCharsets.UTF_8)));
        assertFalse(SimdJson.validateUtf8(new byte[] {(byte) 0xC3, (byte) 0x28}));
        assertTrue(SimdJson.validateUtf8(new byte[0]));
    }

    @Test
    void minifyWays() {
        assertEquals("{\"a\":1,\"b\":[1,2]}", SimdJson.minify(" \n { \"a\" : 1 , \"b\" : [ 1 , 2 ] } \t"));
        byte[] minified = SimdJson.minifyBytes("[ 1, 2, 3 ]".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals("[1,2,3]".getBytes(StandardCharsets.UTF_8), minified);
        assertEquals("", SimdJson.minify("   "));
        assertThrows(JsonSyntaxException.class, () -> SimdJson.minify("\"unclosed"));
    }

    @Test
    void loadFromFileAndMissingFile() throws Exception {
        Path file = Files.createTempFile("simdjson-util-test", ".json");
        try {
            Files.writeString(file, "{\"hello\":\"world\"}");
            JsonObject object = SimdJson.load(file).getAsJsonObject();
            assertEquals("world", object.get("hello").getAsString());
        } finally {
            Files.deleteIfExists(file);
        }
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class,
                () -> SimdJson.load(Path.of("/definitely/not/here.json")));
        assertEquals(JsonError.IO_ERROR, e.error());
    }
}
