package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.simdjson.ffm.internal.NativeBridge;

/** JSON object (Gson-style read API). */
public final class JsonObject extends JsonElement {

    JsonObject(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    /** Returns the member with the given name, or {@code null} if absent. */
    public JsonElement get(String memberName) {
        document.ensureOpen();
        try {
            return JsonElements.wrap(document, NativeBridge.valGet(document.arena(), handle, memberName));
        } catch (JsonSyntaxException e) {
            if (e.error() == JsonError.NO_SUCH_FIELD) {
                return null;
            }
            throw e;
        }
    }

    public boolean has(String memberName) {
        return get(memberName) != null;
    }

    public int size() {
        document.ensureOpen();
        return Math.toIntExact(NativeBridge.valSize(document.arena(), handle));
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    /** Member names in document order. */
    public Set<String> keySet() {
        document.ensureOpen();
        int size = size();
        Set<String> keys = new LinkedHashSet<>(size);
        for (int i = 0; i < size; i++) {
            keys.add(NativeBridge.valFieldKey(document.arena(), handle, i));
        }
        return Collections.unmodifiableSet(keys);
    }

    /** Members in document order. */
    public Set<Map.Entry<String, JsonElement>> entrySet() {
        return Collections.unmodifiableSet(asMap().entrySet());
    }

    /** All members in document order as an unmodifiable map. */
    public Map<String, JsonElement> asMap() {
        document.ensureOpen();
        int size = size();
        Map<String, JsonElement> map = new LinkedHashMap<>(size * 2);
        for (int i = 0; i < size; i++) {
            String key = NativeBridge.valFieldKey(document.arena(), handle, i);
            MemorySegment value = NativeBridge.valFieldAt(document.arena(), handle, i);
            map.put(key, JsonElements.wrap(document, value));
        }
        return Collections.unmodifiableMap(map);
    }
}
