package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A JSON element (Gson-compatible tree API) backed by a value in a native
 * simdjson document.
 *
 * <p>Type checks ({@code isJsonObject}, ...), typed coercions
 * ({@code getAsString}, ...) and {@link #toString()} returning compact JSON
 * follow Gson's {@code JsonElement} contract. simdjson-specific extensions:
 * {@link #atPointer(String)}, {@link #atPath(String)},
 * {@link #atPathWithWildcard(String)} and {@link #toPrettyString(int)}.
 *
 * <p>Instances are immutable views; they remain valid as long as they are
 * reachable (their owning native document is released by a Cleaner).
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

    /**
     * Native value type of this element.
     */
    public JsonValueType type() {
        return type;
    }

    /**
     * Returns {@code true} if this element is a JSON object.
     */
    public boolean isJsonObject() {
        return type == JsonValueType.OBJECT;
    }

    /**
     * Returns {@code true} if this element is a JSON array.
     */
    public boolean isJsonArray() {
        return type == JsonValueType.ARRAY;
    }

    /**
     * Returns {@code true} if this element is JSON {@code null}.
     */
    public boolean isJsonNull() {
        return type == JsonValueType.NULL;
    }

    /**
     * Returns {@code true} if this element is a primitive: string, number or
     * boolean. JSON {@code null} is not a primitive.
     */
    public boolean isJsonPrimitive() {
        return type != JsonValueType.ARRAY && type != JsonValueType.OBJECT && type != JsonValueType.NULL;
    }

    /**
     * Returns this element as a {@link JsonObject}.
     *
     * @throws IllegalStateException if this element is not an object
     */
    public JsonObject getAsJsonObject() {
        if (!isJsonObject()) {
            throw new IllegalStateException("Not a JSON Object: " + type);
        }
        return (JsonObject) this;
    }

    /**
     * Returns this element as a {@link JsonArray}.
     *
     * @throws IllegalStateException if this element is not an array
     */
    public JsonArray getAsJsonArray() {
        if (!isJsonArray()) {
            throw new IllegalStateException("Not a JSON Array: " + type);
        }
        return (JsonArray) this;
    }

    /**
     * Returns this element as a {@link JsonPrimitive}.
     *
     * @throws IllegalStateException if this element is not a primitive
     */
    public JsonPrimitive getAsJsonPrimitive() {
        if (!isJsonPrimitive()) {
            throw new IllegalStateException("Not a JSON Primitive: " + type);
        }
        return (JsonPrimitive) this;
    }

    /**
     * Coerces this element to a string. Only implemented by
     * {@link JsonPrimitive}; containers and null throw.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public String getAsString() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a boolean.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public boolean getAsBoolean() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@link Number}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public Number getAsNumber() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to an {@code int}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public int getAsInt() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@code long}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public long getAsLong() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@code float}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public float getAsFloat() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@code double}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public double getAsDouble() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@link BigDecimal}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public BigDecimal getAsBigDecimal() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@link BigInteger}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public BigInteger getAsBigInteger() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@code short}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public short getAsShort() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Coerces this element to a {@code byte}.
     *
     * @throws UnsupportedOperationException if this element is not a primitive
     */
    public byte getAsByte() {
        throw new UnsupportedOperationException("JsonElement must be a JsonPrimitive: " + type);
    }

    /**
     * Resolves an RFC 6901 JSON Pointer against this element.
     *
     * @param pointer JSON Pointer such as {@code "/user/name"}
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
     * Resolves an RFC 9535 JSONPath that is trivially convertible to a JSON
     * Pointer (e.g. {@code "$.user.name"}, {@code "$.tags[2]"}).
     *
     * @return the referenced element, or {@code null} if not present
     * @throws JsonSyntaxException if the path is invalid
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

    /**
     * Resolves a JSONPath that may contain wildcards (e.g. {@code "$.tags[*]"})
     * and returns all matches in document order.
     *
     * @throws JsonSyntaxException if the path is invalid
     */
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

    /**
     * Compact JSON serialization (simdjson minified output).
     */
    @Override
    public String toString() {
        document.ensureOpen();
        return NativeBridge.valToJson(document.arena(), handle, false, 0);
    }

    /**
     * Pretty-printed JSON with the given indentation step.
     *
     * @param indentStep spaces per nesting level
     */
    public String toPrettyString(int indentStep) {
        document.ensureOpen();
        return NativeBridge.valToJson(document.arena(), handle, true, indentStep);
    }

    /**
     * Pretty-printed JSON with 2-space indentation.
     */
    public String toPrettyString() {
        return toPrettyString(2);
    }
}
