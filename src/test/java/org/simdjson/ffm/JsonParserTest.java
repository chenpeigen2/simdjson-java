package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class JsonParserTest {

    private static final String JSON = "{\"a\":1,\"b\":[true,\"x\"]}";

    @Test
    void constructorAndParseString() {
        JsonParser parser = new JsonParser();
        assertNotNull(parser);
        JsonObject root = JsonParser.parseString(JSON).getAsJsonObject();
        assertEquals(1, root.get("a").getAsInt());
    }

    @Test
    void parseStringStrictNumbersKeepsBigIntegers() {
        JsonObject root = JsonParser.parseStringStrictNumbers(
                "{\"big\":999999999999999999999999999999}").getAsJsonObject();
        assertEquals(JsonValueType.BIGINT, root.get("big").type());
        assertEquals("999999999999999999999999999999", root.get("big").getAsString());
    }

    @Test
    void parseReaderReadsAllCharacters() {
        JsonObject root = JsonParser.parseReader(new StringReader(JSON)).getAsJsonObject();
        assertEquals(1, root.get("a").getAsInt());
    }

    @Test
    void parseReaderWrapsIoException() {
        Reader failing = new Reader() {
            @Override
            public int read(char[] cbuf, int off, int len) throws IOException {
                throw new IOException("boom");
            }

            @Override
            public void close() {
            }
        };
        JsonParseException e = assertThrows(JsonParseException.class, () -> JsonParser.parseReader(failing));
        assertTrue(e.getCause() instanceof IOException);
    }

    @Test
    void parseBytesAndSlice() {
        JsonElement element = JsonParser.parse(JSON.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, element.getAsJsonObject().get("a").getAsInt());

        byte[] padded = ("xx" + "123" + "yy").getBytes(StandardCharsets.UTF_8);
        assertEquals(123, JsonParser.parse(padded, 2, 3).getAsInt());
    }

    @Test
    void parseFileLoadsJsonAndReportsMissingFile() throws Exception {
        Path file = Files.createTempFile("simdjson-parser-test", ".json");
        try {
            Files.writeString(file, JSON);
            assertEquals(1, JsonParser.parseFile(file).getAsJsonObject().get("a").getAsInt());
        } finally {
            Files.deleteIfExists(file);
        }
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class,
                () -> JsonParser.parseFile(Path.of("/no/such/file.json")));
        assertEquals(JsonError.IO_ERROR, e.error());
    }

    @Test
    void parseManyAllOverloads() {
        byte[] stream = "[1]\n[2]\n".getBytes(StandardCharsets.UTF_8);

        List<JsonElement> fromBytes = JsonParser.parseMany(stream);
        assertEquals(2, fromBytes.size());
        assertEquals(1, fromBytes.get(0).getAsJsonArray().get(0).getAsInt());

        byte[] padded = ("zz" + "[3]\n[4]" + "yy").getBytes(StandardCharsets.UTF_8);
        List<JsonElement> fromSlice = JsonParser.parseMany(padded, 2, 7);
        assertEquals(2, fromSlice.size());
        assertEquals(4, fromSlice.get(1).getAsJsonArray().get(0).getAsInt());

        List<JsonElement> fromString = JsonParser.parseMany("[5]\n[6]");
        assertEquals(2, fromString.size());
        assertEquals(5, fromString.get(0).getAsJsonArray().get(0).getAsInt());

        assertTrue(JsonParser.parseMany("  ").isEmpty());
    }

    @Test
    void invalidJsonThrowsJsonSyntaxException() {
        JsonSyntaxException e = assertThrows(JsonSyntaxException.class, () -> JsonParser.parseString("{"));
        assertTrue(e.error() != JsonError.OK);
        assertThrows(JsonSyntaxException.class, () -> JsonParser.parse(new byte[] {(byte) 0xFF}));
    }
}
