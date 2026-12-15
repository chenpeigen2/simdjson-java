package org.simdjson.ffm;

import java.io.IOException;
import java.io.Reader;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Gson-style entry point for parsing JSON with the native simdjson baseline.
 *
 * <p>Elements returned by this class keep their owning native document alive
 * and release it through a {@link java.lang.ref.Cleaner} once unreachable.
 * Use {@link OnDemandParser} for single-pass lazy parsing and
 * {@link SimdJson#load(java.nio.file.Path)} for file input.
 *
 * <p>Example:
 * <pre>{@code
 * JsonObject root = JsonParser.parseString("{\"a\":[1,2]}").getAsJsonObject();
 * int second = root.get("a").getAsJsonArray().get(1).getAsInt();
 * }</pre>
 */
public final class JsonParser {

    /** Creates a parser. All parse methods are static, the instance is stateless. */
    public JsonParser() {
    }

    /**
     * Parses a complete JSON string.
     *
     * @param json UTF-8 JSON text
     * @return the root element
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseString(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Parses a JSON string keeping integers larger than 64 bits as
     * {@link JsonValueType#BIGINT} digit strings instead of failing.
     *
     * @param json UTF-8 JSON text
     * @return the root element
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseStringStrictNumbers(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8), 0, json.length(), 1);
    }

    /**
     * Reads and parses all characters from a {@link Reader} as JSON.
     *
     * @throws JsonParseException if reading fails
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseReader(Reader reader) {
        Objects.requireNonNull(reader, "reader");
        StringBuilder builder = new StringBuilder();
        char[] buffer = new char[8192];
        try {
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
        } catch (IOException e) {
            throw new JsonParseException("Failed to read JSON reader", e);
        }
        return parseString(builder.toString());
    }

    /**
     * Parses a complete UTF-8 JSON document.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parse(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parse(json, 0, json.length);
    }

    /**
     * Parses a contiguous slice of a UTF-8 JSON document.
     *
     * @param json backing bytes
     * @param offset start offset of the JSON text
     * @param length number of JSON bytes
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parse(byte[] json, int offset, int length) {
        return parse(json, offset, length, 0);
    }

    private static JsonElement parse(byte[] json, int offset, int length, int flags) {
        NativeDocument document = NativeDocument.parse(json, offset, length, flags);
        try {
            MemorySegment root = NativeBridge.root(document.arena(), document.pointer());
            return JsonElements.wrap(document, root);
        } catch (RuntimeException e) {
            document.close();
            throw e;
        }
    }

    /**
     * Loads and parses a JSON file through simdjson's file loader.
     *
     * @throws JsonSyntaxException if the file cannot be read or contains invalid JSON
     */
    public static JsonElement parseFile(java.nio.file.Path path) {
        return SimdJson.load(path);
    }

    /**
     * Parses a stream of concatenated or whitespace-separated JSON documents.
     *
     * @return one root element per document, in stream order
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parseMany(json, 0, json.length);
    }

    /**
     * Parses a stream of JSON documents from the given slice of {@code json}.
     *
     * @return one root element per document, in stream order
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(byte[] json, int offset, int length) {
        NativeDocument stream = NativeDocument.parseMany(json, offset, length, 0);
        try {
            List<JsonElement> elements = new ArrayList<>();
            MemorySegment value;
            while ((value = stream.nextStreamValue()) != null) {
                elements.add(JsonElements.wrap(stream, value));
            }
            if (stream.streamTruncatedBytes() != 0) {
                throw new JsonSyntaxException(JsonError.INCOMPLETE_ARRAY_OR_OBJECT.code());
            }
            return List.copyOf(elements);
        } catch (RuntimeException e) {
            stream.close();
            throw e;
        }
    }

    /**
     * Parses a stream of concatenated JSON documents given as a string.
     *
     * @return one root element per document, in stream order
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(String json) {
        return parseMany(json.getBytes(StandardCharsets.UTF_8));
    }
}
