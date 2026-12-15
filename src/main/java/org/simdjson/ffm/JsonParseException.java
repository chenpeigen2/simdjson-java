package org.simdjson.ffm;

/** Thrown when JSON is malformed or otherwise cannot be parsed (Gson-compatible name). */
public class JsonParseException extends RuntimeException {

    public JsonParseException(String message) {
        super(message);
    }

    public JsonParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
