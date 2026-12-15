package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import org.simdjson.ffm.internal.NativeBridge;

/** Wraps a native value handle into the matching Gson-like element subclass. */
final class JsonElements {

    private JsonElements() {
    }

    static JsonElement wrap(NativeDocument document, MemorySegment handle) {
        JsonValueType type = JsonValueType.fromCode(NativeBridge.valType(document.arena(), handle));
        return switch (type) {
            case OBJECT -> new JsonObject(document, handle, type);
            case ARRAY -> new JsonArray(document, handle, type);
            case NULL -> new JsonNull(document, handle, type);
            default -> new JsonPrimitive(document, handle, type);
        };
    }
}
