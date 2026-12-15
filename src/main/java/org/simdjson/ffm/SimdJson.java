package org.simdjson.ffm;

import java.io.Reader;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Utility entry points for the native simdjson binding: versions, UTF-8
 * validation, minification, implementation selection, file loading and direct
 * error lookup.
 */
public final class SimdJson {

    private SimdJson() {
    }

    /* ------------------------------------------------------------ DOM --- */

    /**
     * Parses a complete JSON string into a Gson-style DOM tree
     * ({@link JsonElement}). Static alias of {@link JsonParser#parseString(String)}.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseString(String json) {
        return JsonParser.parseString(json);
    }

    /**
     * Parses a JSON string keeping integers larger than 64 bits as
     * {@link JsonValueType#BIGINT} strings.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseStringStrictNumbers(String json) {
        return JsonParser.parseStringStrictNumbers(json);
    }

    /**
     * Parses all characters from a {@link Reader} into a DOM tree.
     *
     * @throws JsonParseException if reading fails
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parseReader(Reader reader) {
        return JsonParser.parseReader(reader);
    }

    /**
     * Parses a complete UTF-8 JSON document into a DOM tree.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parse(byte[] json) {
        return JsonParser.parse(json);
    }

    /**
     * Parses a contiguous slice of a UTF-8 JSON document into a DOM tree.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static JsonElement parse(byte[] json, int offset, int length) {
        return JsonParser.parse(json, offset, length);
    }

    /**
     * Loads and parses a JSON file into a DOM tree.
     *
     * @throws JsonSyntaxException if the file cannot be read or is invalid JSON
     */
    public static JsonElement parseFile(Path path) {
        return load(path);
    }

    /**
     * Parses a stream of concatenated JSON documents into a list of DOM roots.
     *
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(byte[] json) {
        return JsonParser.parseMany(json);
    }

    /**
     * Parses a stream of JSON documents from the given slice.
     *
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(byte[] json, int offset, int length) {
        return JsonParser.parseMany(json, offset, length);
    }

    /**
     * Parses a stream of concatenated JSON documents given as a string.
     *
     * @throws JsonSyntaxException on parse errors or a truncated trailing document
     */
    public static List<JsonElement> parseMany(String json) {
        return JsonParser.parseMany(json);
    }

    /* ------------------------------------------------------- On-Demand --- */

    /**
     * Parses a JSON string with the lazy single-pass On-Demand API.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static OnDemandDocument parseOnDemand(String json) {
        return OnDemandParser.parse(json);
    }

    /**
     * Parses a UTF-8 JSON document with the lazy single-pass On-Demand API.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static OnDemandDocument parseOnDemand(byte[] json) {
        return OnDemandParser.parse(json);
    }

    /**
     * Parses a contiguous slice of a UTF-8 JSON document with the On-Demand API.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static OnDemandDocument parseOnDemand(byte[] json, int offset, int length) {
        return OnDemandParser.parse(json, offset, length);
    }

    /**
     * Parses a JSON document with the On-Demand API after copying it into
     * native padded memory.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public static OnDemandDocument parseOnDemandCopy(byte[] json) {
        return OnDemandParser.parseCopy(json);
    }

    /* -------------------------------------------------------- utilities --- */

    /**
     * Version of the bundled upstream simdjson library (e.g. {@code "5.4.1"}).
     */
    public static String version() {
        return NativeBridge.version();
    }

    /**
     * Version of this FFM binding ({@code SJ_FFI_VERSION} in
     * {@code native/simdjson_ffi.h}).
     */
    public static String ffiVersion() {
        return NativeBridge.ffiVersion();
    }

    /**
     * Number of zeroed padding bytes simdjson requires after a JSON buffer.
     */
    public static long padding() {
        return NativeBridge.padding();
    }

    /**
     * Message for a numeric native error code (see {@link JsonError#code()}).
     */
    public static String errorMessage(int errorCode) {
        return NativeBridge.errorMessage(errorCode);
    }

    /**
     * A SIMD implementation compiled into the native library.
     *
     * @param name unique implementation name (e.g. {@code "haswell"}, {@code "arm64"})
     * @param description human-readable description
     * @param supportedByRuntime whether the current CPU supports this implementation
     */
    public record Implementation(String name, String description, boolean supportedByRuntime) {
    }

    /**
     * Lists all SIMD implementations compiled into the native library.
     */
    public static List<Implementation> availableImplementations() {
        int count = NativeBridge.implementationCount();
        List<Implementation> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String name = NativeBridge.implementationName(i);
            if (name == null) {
                continue;
            }
            String description = NativeBridge.implementationDescription(i);
            result.add(new Implementation(name, description == null ? "" : description,
                    NativeBridge.implementationSupported(i)));
        }
        return List.copyOf(result);
    }

    /**
     * Name of the currently active simdjson implementation.
     */
    public static String activeImplementation() {
        return NativeBridge.activeImplementationName();
    }

    /**
     * Selects the active simdjson implementation by name. Use {@code "detect"}
     * for the best implementation supported by the current CPU.
     *
     * @throws JsonSyntaxException if the name is unknown or unsupported by the CPU
     */
    public static void useImplementation(String name) {
        NativeBridge.setImplementation(name);
    }

    /**
     * Validates UTF-8 bytes with simdjson's SIMD validator.
     */
    public static boolean validateUtf8(byte[] bytes) {
        return NativeBridge.validateUtf8(bytes, 0, bytes.length);
    }

    /**
     * Validates a Java string's UTF-8 encoding.
     */
    public static boolean validateUtf8(String text) {
        return validateUtf8(text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Minifies JSON bytes using simdjson's fast minifier (no validation beyond
     * unclosed strings / invalid tokens).
     *
     * @return minified UTF-8 JSON bytes
     * @throws JsonSyntaxException if minification fails
     */
    public static byte[] minifyBytes(byte[] json) {
        return NativeBridge.minify(json, 0, json.length);
    }

    /**
     * Minifies a JSON string.
     *
     * @throws JsonSyntaxException if minification fails
     */
    public static String minify(String json) {
        return new String(minifyBytes(json.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }

    /**
     * Loads and parses a JSON file.
     *
     * @throws JsonSyntaxException if the file cannot be read or is invalid JSON
     */
    public static JsonElement load(Path path) {
        NativeDocument document = NativeDocument.load(path.toString(), 0);
        try {
            MemorySegment root = NativeBridge.root(document.arena(), document.pointer());
            return JsonElements.wrap(document, root);
        } catch (RuntimeException e) {
            document.close();
            throw e;
        }
    }
}
