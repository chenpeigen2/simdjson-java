package org.simdjson.ffm;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Owns a native On-Demand parser/document and its input buffer. All values
 * derived from this document are single-pass and only valid while the
 * document is open. Call {@link #close()} (or use try-with-resources) when
 * done; an unclosed document is eventually freed by a {@link Cleaner}.
 */
public final class OnDemandDocument implements AutoCloseable {

    private static final Cleaner CLEANER = Cleaner.create();

    private final Arena arena;
    private final MemorySegment pointer;
    private final Cleaner.Cleanable cleanable;
    private volatile boolean closed;

    private static final class Cleanup implements Runnable {
        private final MemorySegment pointer;

        Cleanup(MemorySegment pointer) {
            this.pointer = pointer;
        }

        @Override
        public void run() {
            NativeBridge.ondemandFree(pointer);
        }
    }

    private OnDemandDocument(Arena arena, MemorySegment pointer) {
        this.arena = arena;
        this.pointer = pointer;
        this.cleanable = CLEANER.register(this, new Cleanup(pointer));
    }

    static OnDemandDocument parse(byte[] json, int offset, int length, boolean copy, int flags) {
        Arena arena = Arena.ofAuto();
        MemorySegment pointer = copy
                ? NativeBridge.ondemandParseCopy(arena, json, offset, length, flags)
                : NativeBridge.ondemandParse(arena, json, offset, length, flags);
        return new OnDemandDocument(arena, pointer);
    }

    /**
     * Returns the root value of the document. Works for scalar, array and
     * object roots.
     */
    public OnDemandValue root() {
        ensureOpen();
        MemorySegment value = NativeBridge.ondemandRoot(arena, pointer);
        return new OnDemandValue(this, value);
    }

    /**
     * Returns the root value via {@code document::get_value()} (object/array
     * roots only; scalars produce {@link JsonError#SCALAR_DOCUMENT_AS_VALUE}).
     */
    public OnDemandValue documentValue() {
        ensureOpen();
        MemorySegment value = NativeBridge.ondemandDocValue(arena, pointer);
        return new OnDemandValue(this, value);
    }

    Arena arena() {
        return arena;
    }

    void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("OnDemandDocument is already closed");
        }
    }

    /**
     * Frees the native document. Idempotent; subsequent value access throws
     * {@link IllegalStateException}.
     */
    @Override
    public void close() {
        if (!closed) {
            closed = true;
            cleanable.clean();
        }
    }
}
