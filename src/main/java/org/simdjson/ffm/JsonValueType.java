package org.simdjson.ffm;

/**
 * JSON value type, matching {@code sj_type} in {@code native/simdjson_ffi.h}.
 *
 * <p>Numbers are split into the same categories simdjson uses:
 * {@link #INT64}, {@link #UINT64} (values above {@code Long.MAX_VALUE}),
 * {@link #DOUBLE} and {@link #BIGINT} (integers exceeding 64 bits, only
 * produced when parsing with big-integer-as-string mode).
 */
public enum JsonValueType {
    /** JSON {@code null}. */
    NULL,
    /** JSON {@code true} or {@code false}. */
    BOOLEAN,
    /** Signed 64-bit integer. */
    INT64,
    /** Unsigned 64-bit integer that does not fit in a signed long. */
    UINT64,
    /** Floating-point number. */
    DOUBLE,
    /** JSON string. */
    STRING,
    /** JSON array. */
    ARRAY,
    /** JSON object. */
    OBJECT,
    /** Integer exceeding 64 bits, kept as its decimal digit string. */
    BIGINT;

    static JsonValueType fromCode(int code) {
        JsonValueType[] values = values();
        if (code < 0 || code >= values.length) {
            throw new IllegalStateException("Unknown native JSON type: " + code);
        }
        return values[code];
    }
}
