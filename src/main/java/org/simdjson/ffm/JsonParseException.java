package org.simdjson.ffm;

/**
 * Thrown when JSON input cannot be parsed (Gson-compatible name).
 *
 * @see JsonSyntaxException
 */
public class JsonParseException extends RuntimeException {

    /**
     * Creates an exception with the given message.
     */
    public JsonParseException(String message) {
        super(message);
    }

    /**
     * Creates an exception with the given message and cause.
     */
    public JsonParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
