package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A JSON element backed by a value in a native simdjson document.
 *
 * <p>Gson-compatible surface: type checks ({@code isJsonObject}, ...), typed
 * accessors ({@code getAsString}, ...) and {@link #toString()} returning
 * compact JSON. Additional simdjson features: {@link #atPointer(String)},
 * {@link #atPath(String)}, {@link #atPathWithWildcard(String)} and
 * {@link #toPrettyString(int)}.
 */
public abstract class JsonElement {

    final NativeDocument document;
    final MemorySegment handle;
    private final JsonValueType type;

    JsonElement(NativeDocument document, MemorySegment handle, JsonValueType type) {
        this.document = document;
        this.handle = handle;
        this.type = type;
    }

    /** Native value type of this element. */
    public JsonValueType type() {
        return type;
    }

    public boolean isJsonObject() {
        return type() == JsonValueType.OBJECT;
    }

    public boolean isJsonArray() {
        return type() == JsonValueType.ARRAY;
    }

    public boolean isJsonNull() {
        return type() == JsonValueType.NULL;
    }

    public boolean isJsonPrimitive() {
        JsonValueType type = type();
        return type != JsonValueType.ARRAY && type != JsonValueType.OBJECT && type != JsonValueType.NULL;
    }

    public JsonObject getAsJsonObject() {
        if (!isJsonObject()) {
            throw new IllegalStateException("Not a JSON Object: " + type());
        }
        return (JsonObject) this;
    }

    public JsonArray getAsJsonArray() {
        if (!isJsonArray()) {
            throw new IllegalStateException("Not a JSON Array: " + type());
        }
        return (JsonArray) this;
    }

    public JsonPrimitive getAsJsonPrimitive() {
        if (!isJsonPrimitive()) {
            throw new IllegalStateException("Not a JSON Primitive: " + type());
        }
        return (JsonPrimitive) this;
    }

    public String getAsString() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public boolean getAsBoolean() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public Number getAsNumber() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public int getAsInt() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public long getAsLong() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public float getAsFloat() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public double getAsDouble() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public BigDecimal getAsBigDecimal() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public BigInteger getAsBigInteger() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public short getAsShort() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    public byte getAsByte() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type());
    }

    /**
     * Resolve an RFC 6901 JSON Pointer against this element.
     *
     * @return the referenced element, or {@code null} if the pointer does not
     *     match any value
     * @throws JsonSyntaxException if the pointer syntax is invalid
     */
    public JsonElement atPointer(String pointer) {
        document.ensureOpen();
        try {
            return JsonElements.wrap(document, NativeBridge.valAtPointer(document.arena(), handle, pointer));
        } catch (JsonSyntaxException e) {
            if (isMissingPathError(e)) {
                return null;
            }
            throw e;
        }
    }

    /**
     * Resolve a simdjson JSONPath against this element.
     *
     * @return the referenced element, or {@code null} if not present
     */
    public JsonElement atPath(String path) {
        document.ensureOpen();
        try {
            return JsonElements.wrap(document, NativeBridge.valAtPath(document.arena(), handle, path));
        } catch (JsonSyntaxException e) {
            if (isMissingPathError(e)) {
                return null;
            }
            throw e;
        }
    }

    /** Resolve a JSONPath that may contain wildcards; returns all matches. */
    public List<JsonElement> atPathWithWildcard(String path) {
        document.ensureOpen();
        MemorySegment[] values = NativeBridge.valAtPathWildcard(document.arena(), handle, path);
        List<JsonElement> result = new ArrayList<>(values.length);
        for (MemorySegment value : values) {
            result.add(JsonElements.wrap(document, value));
        }
        return List.copyOf(result);
    }

    private static boolean isMissingPathError(JsonSyntaxException e) {
        JsonError error = e.error();
        return error == JsonError.NO_SUCH_FIELD
                || error == JsonError.INDEX_OUT_OF_BOUNDS
                || error == JsonError.OUT_OF_BOUNDS;
    }

    /** Compact JSON serialization (simdjson minified output). */
    @Override
    public String toString() {
        document.ensureOpen();
        return NativeBridge.valToJson(document.arena(), handle, false, 0);
    }

    /** Pretty-printed JSON with the given indentation step. */
    public String toPrettyString(int indentStep) {
        document.ensureOpen();
        return NativeBridge.valToJson(document.arena(), handle, true, indentStep);
    }

    /** Pretty-printed JSON with 2-space indentation. */
    public String toPrettyString() {
        return toPrettyString(2);
    }
}
