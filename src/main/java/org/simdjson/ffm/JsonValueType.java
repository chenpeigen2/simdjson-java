package org.simdjson.ffm;

/** JSON value type, matching {@code sj_type} in native/simdjson_ffi.h. */
public enum JsonValueType {
    NULL, BOOLEAN, INT64, UINT64, DOUBLE, STRING, ARRAY, OBJECT, BIGINT;

    static JsonValueType fromCode(int code) {
        JsonValueType[] values = values();
        if (code < 0 || code >= values.length) {
            throw new IllegalStateException("Unknown native JSON type: " + code);
        }
        return values[code];
    }
}
