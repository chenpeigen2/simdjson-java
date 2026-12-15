package org.simdjson.ffm;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A simdjson On-Demand value. Accessors consume the value: read a value once,
 * and iterate containers in document order.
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

    public JsonValueType type() {
        return JsonValueType.fromCode(NativeBridge.ovalType(nativeArena(), handle));
    }

    public boolean isNull() {
        return NativeBridge.ovalIsNull(nativeArena(), handle);
    }

    public String getAsString() {
        return NativeBridge.ovalString(nativeArena(), handle);
    }

    public long getAsLong() {
        return NativeBridge.ovalInt64(nativeArena(), handle);
    }

    public long getAsUnsignedLong() {
        return NativeBridge.ovalUint64(nativeArena(), handle);
    }

    public double getAsDouble() {
        return NativeBridge.ovalDouble(nativeArena(), handle);
    }

    public boolean getAsBoolean() {
        return NativeBridge.ovalBool(nativeArena(), handle);
    }

    /** Big integer digits as a string (supports values exceeding 64 bits). */
    public String getAsBigInteger() {
        return NativeBridge.ovalBigint(nativeArena(), handle);
    }

    /** Raw JSON text of this value (requires the value to be unvisited). */
    public String rawJson() {
        return NativeBridge.ovalRawJson(nativeArena(), handle);
    }

    /** Raw first token of this value (e.g. number literal, string literal). */
    public String rawJsonToken() {
        return NativeBridge.ovalRawJsonToken(nativeArena(), handle);
    }

    public OnDemandObject getAsObject() {
        return new OnDemandObject(document, NativeBridge.ovalObject(nativeArena(), handle));
    }

    public OnDemandArray getAsArray() {
        return new OnDemandArray(document, NativeBridge.ovalArray(nativeArena(), handle));
    }

    /** Resolve a JSON Pointer against this value. */
    public OnDemandValue atPointer(String pointer) {
        return new OnDemandValue(document, NativeBridge.ovalAtPointer(nativeArena(), handle, pointer));
    }
}
