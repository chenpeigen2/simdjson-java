package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.util.Iterator;
import java.util.NoSuchElementException;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A simdjson On-Demand array (single-pass). Do not mix {@link #get(int)} with
 * iteration on the same array.
 */
public final class OnDemandArray implements Iterable<OnDemandValue> {

    private final OnDemandDocument document;
    private final MemorySegment handle;

    OnDemandArray(OnDemandDocument document, MemorySegment handle) {
        this.document = document;
        this.handle = handle;
    }

    /**
     * Number of elements (call before iterating).
     */
    public int size() {
        document.ensureOpen();
        return Math.toIntExact(NativeBridge.oarrSize(document.arena(), handle));
    }

    /**
     * Returns the element at {@code index}. Random access consumes elements
     * before {@code index}; it cannot be combined with later iteration.
     */
    public OnDemandValue get(int index) {
        document.ensureOpen();
        return new OnDemandValue(document, NativeBridge.oarrAt(document.arena(), handle, index));
    }

    /**
     * Iterates elements in document order (single pass).
     */
    @Override
    public Iterator<OnDemandValue> iterator() {
        document.ensureOpen();
        MemorySegment iterator = NativeBridge.oarrBegin(document.arena(), handle);
        return new Iterator<>() {
            private NativeBridge.OIterEntry pending;
            private boolean fetched;
            private boolean finished;

            private void fetch() {
                if (!fetched && !finished) {
                    pending = NativeBridge.oiterNext(document.arena(), iterator);
                    if (pending == null) {
                        finished = true;
                    }
                    fetched = true;
                }
            }

            @Override
            public boolean hasNext() {
                fetch();
                return pending != null;
            }

            @Override
            public OnDemandValue next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                NativeBridge.OIterEntry current = pending;
                pending = null;
                fetched = false;
                return new OnDemandValue(document, current.value);
            }
        };
    }
}
