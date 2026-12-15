package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * JSON array (Gson-style read API) supporting indexed access and iteration.
 */
public final class JsonArray extends JsonElement implements Iterable<JsonElement> {

    JsonArray(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    /**
     * Returns the element at the given index.
     *
     * @param index zero-based index
     * @throws IndexOutOfBoundsException if {@code index} is negative or out of range
     */
    public JsonElement get(int index) {
        document.ensureOpen();
        if (index < 0) {
            throw new IndexOutOfBoundsException("Index must be non-negative: " + index);
        }
        try {
            return JsonElements.wrap(document, NativeBridge.valAt(document.arena(), handle, index));
        } catch (JsonSyntaxException e) {
            if (e.error() == JsonError.INDEX_OUT_OF_BOUNDS) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for size " + size());
            }
            throw e;
        }
    }

    /**
     * Number of elements in this array.
     */
    public int size() {
        document.ensureOpen();
        return Math.toIntExact(NativeBridge.valSize(document.arena(), handle));
    }

    /**
     * Returns {@code true} if this array has no elements.
     */
    public boolean isEmpty() {
        return size() == 0;
    }

    /**
     * Iterates elements in array order.
     */
    @Override
    public Iterator<JsonElement> iterator() {
        int size = size();
        return new Iterator<>() {
            private int index;

            @Override
            public boolean hasNext() {
                return index < size;
            }

            @Override
            public JsonElement next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return get(index++);
            }
        };
    }

    /**
     * All elements as an unmodifiable list.
     */
    public List<JsonElement> asList() {
        int size = size();
        List<JsonElement> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(get(i));
        }
        return List.copyOf(list);
    }
}
