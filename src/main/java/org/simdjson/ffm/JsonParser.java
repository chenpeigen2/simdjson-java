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
 * <p>Elements returned by this class own a native document (freed by a
 * {@link java.lang.ref.Cleaner} once unreachable). For explicit lifetime
 * control use {@link SimdJson#load(java.nio.file.Path)} or the auto-closeable
 * {@link OnDemandDocument}.
 */
public final class JsonParser {

    public JsonParser() {
    }

    /** Parse a complete JSON string. */
    public static JsonElement parseString(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Parse a complete JSON string with big integers kept as strings. */
    public static JsonElement parseStringStrictNumbers(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8), 0, json.length(), 1);
    }

    /** Parse JSON from a Reader (UTF-8 encoded characters). */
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

    /** Parse a complete UTF-8 JSON document. */
    public static JsonElement parse(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parse(json, 0, json.length);
    }

    /** Parse a contiguous slice of a UTF-8 JSON document. */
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

    /** Parse a JSON file (path is passed to simdjson's loader). */
    public static JsonElement parseFile(java.nio.file.Path path) {
        return SimdJson.load(path);
    }

    /** Parse a stream of concatenated / whitespace-separated JSON documents. */
    public static List<JsonElement> parseMany(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parseMany(json, 0, json.length);
    }

    /** Parse a stream of JSON documents from the given slice. */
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

    /** Parse a stream of concatenated JSON documents given as a string. */
    public static List<JsonElement> parseMany(String json) {
        return parseMany(json.getBytes(StandardCharsets.UTF_8));
    }
}
