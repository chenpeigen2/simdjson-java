package org.simdjson.ffm;

/**
 * Thrown when a JSON document is syntactically invalid or when a native
 * simdjson operation reports an error. Carries the stable {@link JsonError}.
 */
public final class JsonSyntaxException extends JsonParseException {

    private final JsonError error;
    private final int errorCode;

    public JsonSyntaxException(int errorCode) {
        super(JsonError.fromCode(errorCode).message() + " (" + JsonError.fromCode(errorCode) + ")");
        this.errorCode = errorCode;
        this.error = JsonError.fromCode(errorCode);
    }

    public JsonError error() {
        return error;
    }

    public int errorCode() {
        return errorCode;
    }
}
