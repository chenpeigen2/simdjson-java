package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

/**
 * Stable error codes mirroring {@code sj_error} in {@code native/simdjson_ffi.h},
 * which in turn mirror {@code simdjson::error_code}.
 *
 * <p>Every native failure surfaces in Java as a {@link JsonSyntaxException}
 * whose {@link JsonSyntaxException#error()} is one of these values; the raw
 * numeric code is available from {@link #code()}, the simdjson message from
 * {@link #message()}, and whether the error is fatal from {@link #isFatal()}.
 */
public enum JsonError {
    /** No error. */
    OK(0),
    /** Parser capacity exceeded. */
    CAPACITY(1),
    /** Memory allocation failed. */
    MEMALLOC(2),
    /** Generic unrecoverable tape/parse error. */
    TAPE_ERROR(3),
    /** Nesting deeper than the configured maximum. */
    DEPTH_ERROR(4),
    /** Malformed string. */
    STRING_ERROR(5),
    /** Malformed {@code true} atom. */
    T_ATOM_ERROR(6),
    /** Malformed {@code false} atom. */
    F_ATOM_ERROR(7),
    /** Malformed {@code null} atom. */
    N_ATOM_ERROR(8),
    /** Malformed number. */
    NUMBER_ERROR(9),
    /** Integer exceeds 64 bits (unless big-integer-as-string mode is enabled). */
    BIGINT_ERROR(10),
    /** Invalid UTF-8 byte sequence. */
    UTF8_ERROR(11),
    /** Uninitialized document. */
    UNINITIALIZED(12),
    /** No JSON structural element found. */
    EMPTY(13),
    /** Unescaped control characters found in a string. */
    UNESCAPED_CHARS(14),
    /** String is missing its closing quote. */
    UNCLOSED_STRING(15),
    /** No supported SIMD implementation for the CPU. */
    UNSUPPORTED_ARCHITECTURE(16),
    /** Value has a different type than the accessor expected. */
    INCORRECT_TYPE(17),
    /** Number does not fit the requested 64-bit representation. */
    NUMBER_OUT_OF_RANGE(18),
    /** Array index is out of bounds. */
    INDEX_OUT_OF_BOUNDS(19),
    /** Object does not contain the requested field. */
    NO_SUCH_FIELD(20),
    /** File system read error. */
    IO_ERROR(21),
    /** Invalid RFC 6901 JSON Pointer syntax. */
    INVALID_JSON_POINTER(22),
    /** Invalid URI fragment. */
    INVALID_URI_FRAGMENT(23),
    /** Unexpected internal error. */
    UNEXPECTED_ERROR(24),
    /** Parser is already in use. */
    PARSER_IN_USE(25),
    /** Array/object iterated out of order (development checks). */
    OUT_OF_ORDER_ITERATION(26),
    /** Input is missing the padding bytes simdjson requires. */
    INSUFFICIENT_PADDING(27),
    /** Document ends early (fatal). */
    INCOMPLETE_ARRAY_OR_OBJECT(28),
    /** A scalar document cannot be treated as an object/array value. */
    SCALAR_DOCUMENT_AS_VALUE(29),
    /** Access attempted outside the document bounds. */
    OUT_OF_BOUNDS(30),
    /** Unexpected trailing content after the JSON document. */
    TRAILING_CONTENT(31),
    /** Capacity exceeded while allocating. */
    OUT_OF_CAPACITY(32),
    /** Field does not map to a known target member. */
    UNKNOWN_FIELD(33),
    /** Catch-all for unmapped codes. */
    UNKNOWN(99);

    private final int code;

    JsonError(int code) {
        this.code = code;
    }

    /**
     * Numeric code matching {@code sj_error} in the native header.
     */
    public int code() {
        return code;
    }

    /**
     * Human-readable message provided by the native error table.
     */
    public String message() {
        return NativeBridge.errorMessage(code);
    }

    /**
     * Whether this error is fatal and invalidates the parsed document
     * (currently {@link #TAPE_ERROR} and {@link #INCOMPLETE_ARRAY_OR_OBJECT}).
     */
    public boolean isFatal() {
        return NativeBridge.errorIsFatal(code);
    }

    /**
     * Maps a numeric native error code to its enum constant, or
     * {@link #UNKNOWN} for unrecognized codes.
     */
    public static JsonError fromCode(int code) {
        for (JsonError value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return UNKNOWN;
    }
}
