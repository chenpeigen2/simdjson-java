package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

/**
 * Entry point for parsing JSON with the upstream C++ simdjson library via the
 * Java Foreign Function &amp; Memory API.
 */
public final class SimdJson {

    private SimdJson() {
    }

    /** Parse a complete UTF-8 JSON document. */
    public static JsonDocument parse(byte[] json) {
        return JsonDocument.parse(json, 0, json.length);
    }

    /** Parse a contiguous slice of {@code json}. */
    public static JsonDocument parse(byte[] json, int offset, int length) {
        return JsonDocument.parse(json, offset, length);
    }

    /** Version of the bundled upstream simdjson library. */
    public static String version() {
        return NativeBridge.version();
    }

    /** Version of this FFM binding (see {@code SJ_FFI_VERSION} in native/simdjson_ffi.h). */
    public static String ffiVersion() {
        return NativeBridge.ffiVersion();
    }
}
