package org.simdjson.ffm;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Owns the native simdjson document (or document stream) plus the arena that
 * holds the padded input buffer. Freed explicitly via {@link #close()} or
 * eventually by the {@link Cleaner} when the last referencing element is
 * collected.
 */
final class NativeDocument {

    private static final Cleaner CLEANER = Cleaner.create();

    private final Arena arena;
    private final MemorySegment pointer;
    private final Cleaner.Cleanable cleanable;
    private volatile boolean closed;

    private static final class Cleanup implements Runnable {
        private final MemorySegment pointer;
        private final boolean stream;

        Cleanup(MemorySegment pointer, boolean stream) {
            this.pointer = pointer;
            this.stream = stream;
        }

        @Override
        public void run() {
            if (stream) {
                NativeBridge.streamFree(pointer);
            } else {
                NativeBridge.docFree(pointer);
            }
        }
    }

    private NativeDocument(Arena arena, MemorySegment pointer, boolean stream) {
        this.arena = arena;
        this.pointer = pointer;
        this.cleanable = CLEANER.register(this, new Cleanup(pointer, stream));
    }

    static NativeDocument parse(byte[] json, int offset, int length, int flags) {
        Arena arena = Arena.ofAuto();
        try {
            MemorySegment pointer = NativeBridge.parse(arena, json, offset, length, flags);
            return new NativeDocument(arena, pointer, false);
        } catch (RuntimeException e) {
            throw e;
        }
    }

    static NativeDocument parseCopy(byte[] json, int offset, int length, int flags) {
        Arena arena = Arena.ofAuto();
        try {
            MemorySegment pointer = NativeBridge.parseCopy(arena, json, offset, length, flags);
            return new NativeDocument(arena, pointer, false);
        } catch (RuntimeException e) {
            throw e;
        }
    }

    static NativeDocument load(String path, int flags) {
        Arena arena = Arena.ofAuto();
        try {
            MemorySegment pointer = NativeBridge.load(arena, path, flags);
            return new NativeDocument(arena, pointer, false);
        } catch (RuntimeException e) {
            throw e;
        }
    }

    static NativeDocument parseMany(byte[] json, int offset, int length, long batchSize) {
        Arena arena = Arena.ofAuto();
        try {
            MemorySegment pointer = NativeBridge.parseMany(arena, json, offset, length, batchSize);
            return new NativeDocument(arena, pointer, true);
        } catch (RuntimeException e) {
            throw e;
        }
    }

    Arena arena() {
        return arena;
    }

    MemorySegment pointer() {
        return pointer;
    }

    MemorySegment nextStreamValue() {
        ensureOpen();
        return NativeBridge.streamNext(arena, pointer);
    }

    long streamTruncatedBytes() {
        ensureOpen();
        return NativeBridge.streamTruncatedBytes(pointer);
    }

    void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("JSON document is already closed");
        }
    }

    void close() {
        if (!closed) {
            closed = true;
            cleanable.clean();
        }
    }
}
