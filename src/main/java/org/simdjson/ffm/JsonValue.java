package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

import java.lang.foreign.MemorySegment;

/** A JSON value owned by a {@link JsonDocument}. */
public final class JsonValue {

    /** JSON value types; ordinals match {@code sj_type} in native/simdjson_ffi.h. */
    public enum Type {
        NULL, BOOL, INT64, UINT64, DOUBLE, STRING, ARRAY, OBJECT;

        static Type fromCode(int code) {
            Type[] values = values();
            if (code < 0 || code >= values.length) {
                throw new IllegalStateException("Unknown native JSON type: " + code);
            }
            return values[code];
        }
    }

    private final JsonDocument document;
    private final MemorySegment pointer;

    JsonValue(JsonDocument document, MemorySegment pointer) {
        this.document = document;
        this.pointer = pointer;
    }

    public Type type() {
        document.ensureOpen();
        return Type.fromCode(NativeBridge.type(document.arena(), pointer));
    }

    public boolean isNull() {
        return type() == Type.NULL;
    }

    /** Field of a JSON object. Throws {@link SimdJsonException} if not an object or absent. */
    public JsonValue get(String key) {
        document.ensureOpen();
        return new JsonValue(document, NativeBridge.get(document.arena(), pointer, key));
    }

    /** Element of a JSON array. Throws {@link SimdJsonException} if out of bounds or not an array. */
    public JsonValue get(int index) {
        document.ensureOpen();
        return new JsonValue(document, NativeBridge.at(document.arena(), pointer, index));
    }

    /** Number of elements in an array or fields in an object. */
    public int size() {
        document.ensureOpen();
        long size = NativeBridge.size(document.arena(), pointer);
        if (size > Integer.MAX_VALUE) {
            throw new IllegalStateException("JSON size exceeds int range: " + size);
        }
        return (int) size;
    }

    public String asString() {
        document.ensureOpen();
        return NativeBridge.string(document.arena(), pointer);
    }

    public long asLong() {
        document.ensureOpen();
        return NativeBridge.int64(document.arena(), pointer);
    }

    public double asDouble() {
        document.ensureOpen();
        return NativeBridge.doubleValue(document.arena(), pointer);
    }

    public boolean asBoolean() {
        document.ensureOpen();
        return NativeBridge.bool(document.arena(), pointer);
    }
}
