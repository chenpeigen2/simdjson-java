package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Utility entry points for the native simdjson binding: versions, UTF-8
 * validation, minification, implementation selection and direct error access.
 */
public final class SimdJson {

    private SimdJson() {
    }

    /** Version of the bundled upstream simdjson library. */
    public static String version() {
        return NativeBridge.version();
    }

    /** Version of this FFM binding ({@code SJ_FFI_VERSION} in simdjson_ffi.h). */
    public static String ffiVersion() {
        return NativeBridge.ffiVersion();
    }

    /** Native padding requirement in bytes. */
    public static long padding() {
        return NativeBridge.padding();
    }

    /** Message for a native {@link JsonError} code. */
    public static String errorMessage(int errorCode) {
        return NativeBridge.errorMessage(errorCode);
    }

    /** Human-readable name and description of a compiled simdjson implementation. */
    public record Implementation(String name, String description, boolean supportedByRuntime) {
    }

    /** All simdjson implementations compiled into the native library. */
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

    /** Name of the currently active simdjson implementation. */
    public static String activeImplementation() {
        return NativeBridge.activeImplementationName();
    }

    /**
     * Select an implementation by name (use {@code "detect"} for the best
     * implementation supported by the current CPU).
     */
    public static void useImplementation(String name) {
        NativeBridge.setImplementation(name);
    }

    /** Validate UTF-8 bytes with simdjson's SIMD validator. */
    public static boolean validateUtf8(byte[] bytes) {
        return NativeBridge.validateUtf8(bytes, 0, bytes.length);
    }

    /** Validate a UTF-8 Java string. */
    public static boolean validateUtf8(String text) {
        return validateUtf8(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Minify a JSON byte array using simdjson's fast minifier. */
    public static byte[] minifyBytes(byte[] json) {
        return NativeBridge.minify(json, 0, json.length);
    }

    /** Minify a JSON string. */
    public static String minify(String json) {
        return new String(minifyBytes(json.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }

    /** Load and parse a JSON file. */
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
