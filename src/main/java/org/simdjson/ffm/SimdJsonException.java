package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

/** Error raised by the native simdjson binding. */
public final class SimdJsonException extends RuntimeException {

    /** Stable error categories mirrored from {@code sj_error} in native/simdjson_ffi.h. */
    public enum Error {
        INVALID_JSON(1),
        INCORRECT_TYPE(2),
        NO_SUCH_FIELD(3),
        INDEX_OUT_OF_BOUNDS(4),
        OUT_OF_MEMORY(5),
        UNKNOWN(6);

        private final int code;

        Error(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        static Error fromCode(int code) {
            for (Error value : values()) {
                if (value.code == code) {
                    return value;
                }
            }
            return UNKNOWN;
        }
    }

    private final Error error;
    private final int code;

    public SimdJsonException(int code) {
        super(NativeBridge.errorMessage(code));
        this.error = Error.fromCode(code);
        this.code = code;
    }

    public Error error() {
        return error;
    }

    public int code() {
        return code;
    }
}
