package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

/** Stable error codes mirroring {@code sj_error} in native/simdjson_ffi.h. */
public enum JsonError {
    OK(0),
    CAPACITY(1),
    MEMALLOC(2),
    TAPE_ERROR(3),
    DEPTH_ERROR(4),
    STRING_ERROR(5),
    T_ATOM_ERROR(6),
    F_ATOM_ERROR(7),
    N_ATOM_ERROR(8),
    NUMBER_ERROR(9),
    BIGINT_ERROR(10),
    UTF8_ERROR(11),
    UNINITIALIZED(12),
    EMPTY(13),
    UNESCAPED_CHARS(14),
    UNCLOSED_STRING(15),
    UNSUPPORTED_ARCHITECTURE(16),
    INCORRECT_TYPE(17),
    NUMBER_OUT_OF_RANGE(18),
    INDEX_OUT_OF_BOUNDS(19),
    NO_SUCH_FIELD(20),
    IO_ERROR(21),
    INVALID_JSON_POINTER(22),
    INVALID_URI_FRAGMENT(23),
    UNEXPECTED_ERROR(24),
    PARSER_IN_USE(25),
    OUT_OF_ORDER_ITERATION(26),
    INSUFFICIENT_PADDING(27),
    INCOMPLETE_ARRAY_OR_OBJECT(28),
    SCALAR_DOCUMENT_AS_VALUE(29),
    OUT_OF_BOUNDS(30),
    TRAILING_CONTENT(31),
    OUT_OF_CAPACITY(32),
    UNKNOWN_FIELD(33),
    UNKNOWN(99);

    private final int code;

    JsonError(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public String message() {
        return NativeBridge.errorMessage(code);
    }

    public boolean isFatal() {
        return NativeBridge.errorIsFatal(code);
    }

    public static JsonError fromCode(int code) {
        for (JsonError value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return UNKNOWN;
    }
}
