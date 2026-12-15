package org.simdjson.ffm;

/**
 * Thrown when a JSON document is syntactically invalid or when a native
 * simdjson operation reports an error. Carries the stable {@link JsonError}
 * and the numeric native error code.
 */
public final class JsonSyntaxException extends JsonParseException {

    private final JsonError error;
    private final int errorCode;

    /**
     * Creates an exception from a numeric native {@code sj_error} code.
     *
     * @param errorCode native error code (see {@link JsonError#code()})
     */
    public JsonSyntaxException(int errorCode) {
        super(JsonError.fromCode(errorCode).message() + " (" + JsonError.fromCode(errorCode) + ")");
        this.errorCode = errorCode;
        this.error = JsonError.fromCode(errorCode);
    }

    /**
     * The stable error category for this failure.
     */
    public JsonError error() {
        return error;
    }

    /**
     * The numeric native error code for this failure.
     */
    public int errorCode() {
        return errorCode;
    }
}
