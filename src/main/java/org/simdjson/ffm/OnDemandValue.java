package org.simdjson.ffm;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A simdjson On-Demand value.
 *
 * <p>Values are lazy and single-pass: each accessor consumes the value, so
 * read a scalar once, and walk containers in document order. Accessing a value
 * after its owning {@link OnDemandDocument} is closed throws
 * {@link IllegalStateException}.
 */
public final class OnDemandValue {

    private final OnDemandDocument document;
    private final MemorySegment handle;

    OnDemandValue(OnDemandDocument document, MemorySegment handle) {
        this.document = document;
        this.handle = handle;
    }

    private Arena nativeArena() {
        document.ensureOpen();
        return document.arena();
    }

    /**
     * Detects the value type without consuming it (including the numeric
     * subtype such as {@link JsonValueType#INT64} or {@link JsonValueType#BIGINT}).
     */
    public JsonValueType type() {
        return JsonValueType.fromCode(NativeBridge.ovalType(nativeArena(), handle));
    }

    /**
     * Returns {@code true} if the value is JSON {@code null} (consumes it).
     */
    public boolean isNull() {
        return NativeBridge.ovalIsNull(nativeArena(), handle);
    }

    /**
     * Reads this value as a JSON string.
     *
     * @throws JsonSyntaxException if the value is not a string
     */
    public String getAsString() {
        return NativeBridge.ovalString(nativeArena(), handle);
    }

    /**
     * Reads this value as a signed 64-bit integer.
     *
     * @throws JsonSyntaxException if the value is not an int64 number
     */
    public long getAsLong() {
        return NativeBridge.ovalInt64(nativeArena(), handle);
    }

    /**
     * Reads this value as an unsigned 64-bit integer, returned as a Java long
     * bit pattern (use {@link Long#toUnsignedString(long)} for display).
     *
     * @throws JsonSyntaxException if the value is not a uint64 number
     */
    public long getAsUnsignedLong() {
        return NativeBridge.ovalUint64(nativeArena(), handle);
    }

    /**
     * Reads this value as a double.
     *
     * @throws JsonSyntaxException if the value is not a number
     */
    public double getAsDouble() {
        return NativeBridge.ovalDouble(nativeArena(), handle);
    }

    /**
     * Reads this value as a boolean.
     *
     * @throws JsonSyntaxException if the value is not a boolean
     */
    public boolean getAsBoolean() {
        return NativeBridge.ovalBool(nativeArena(), handle);
    }

    /**
     * Reads an integer that may exceed 64 bits as its decimal digit string.
     *
     * @throws JsonSyntaxException if the value is not an integer
     */
    public String getAsBigInteger() {
        return NativeBridge.ovalBigint(nativeArena(), handle);
    }

    /**
     * Returns the raw JSON text of this value. Must be called before the value
     * has been visited.
     */
    public String rawJson() {
        return NativeBridge.ovalRawJson(nativeArena(), handle);
    }

    /**
     * Returns the raw first token of this value (e.g. a number or string
     * literal exactly as it appears in the input).
     */
    public String rawJsonToken() {
        return NativeBridge.ovalRawJsonToken(nativeArena(), handle);
    }

    /**
     * Consumes this value as an object.
     *
     * @throws JsonSyntaxException if the value is not an object
     */
    public OnDemandObject getAsObject() {
        return new OnDemandObject(document, NativeBridge.ovalObject(nativeArena(), handle));
    }

    /**
     * Consumes this value as an array.
     *
     * @throws JsonSyntaxException if the value is not an array
     */
    public OnDemandArray getAsArray() {
        return new OnDemandArray(document, NativeBridge.ovalArray(nativeArena(), handle));
    }

    /**
     * Resolves an RFC 6901 JSON Pointer against this value.
     *
     * @throws JsonSyntaxException if the pointer is invalid or does not match
     */
    public OnDemandValue atPointer(String pointer) {
        return new OnDemandValue(document, NativeBridge.ovalAtPointer(nativeArena(), handle, pointer));
    }
}
