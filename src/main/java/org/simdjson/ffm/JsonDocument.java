package org.simdjson.ffm;

import org.simdjson.ffm.internal.NativeBridge;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * A parsed JSON document owning the native simdjson tape and the padded input
 * buffer. Closing the document frees every {@link JsonValue} derived from it.
 */
public final class JsonDocument implements AutoCloseable {

    private final Arena arena;
    private final JsonValue root;
    private MemorySegment pointer;
    private boolean closed;

    private JsonDocument(Arena arena, MemorySegment pointer) {
        this.arena = arena;
        this.pointer = pointer;
        this.root = new JsonValue(this, NativeBridge.root(arena, pointer));
    }

    static JsonDocument parse(byte[] json, int offset, int length) {
        Arena arena = Arena.ofConfined();
        boolean success = false;
        try {
            MemorySegment pointer = NativeBridge.parse(arena, json, offset, length);
            JsonDocument document = new JsonDocument(arena, pointer);
            success = true;
            return document;
        } finally {
            if (!success) {
                arena.close();
            }
        }
    }

    /** The root JSON value of this document. */
    public JsonValue root() {
        ensureOpen();
        return root;
    }

    Arena arena() {
        return arena;
    }

    void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("JsonDocument is already closed");
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        NativeBridge.free(pointer);
        pointer = null;
        arena.close();
    }
}
