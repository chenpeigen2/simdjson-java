package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.util.Iterator;
import java.util.NoSuchElementException;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A simdjson On-Demand object. Field lookups advance the underlying iterator:
 * look fields up in document order with {@link #get(String)}, or use
 * {@link #getUnordered(String)} when order is not guaranteed.
 */
public final class OnDemandObject implements Iterable<OnDemandField> {

    private final OnDemandDocument document;
    private final MemorySegment handle;

    OnDemandObject(OnDemandDocument document, MemorySegment handle) {
        this.document = document;
        this.handle = handle;
    }

    /** Ordered field lookup (document order). Returns null when absent. */
    public OnDemandValue get(String name) {
        document.ensureOpen();
        try {
            MemorySegment value = NativeBridge.oobjFindField(document.arena(), handle, name, false);
            return new OnDemandValue(document, value);
        } catch (JsonSyntaxException e) {
            if (e.error() == JsonError.NO_SUCH_FIELD) {
                return null;
            }
            throw e;
        }
    }

    /** Order-insensitive field lookup. Returns null when absent. */
    public OnDemandValue getUnordered(String name) {
        document.ensureOpen();
        try {
            MemorySegment value = NativeBridge.oobjFindField(document.arena(), handle, name, true);
            return new OnDemandValue(document, value);
        } catch (JsonSyntaxException e) {
            if (e.error() == JsonError.NO_SUCH_FIELD) {
                return null;
            }
            throw e;
        }
    }

    /** Number of fields (call before iterating). */
    public int size() {
        document.ensureOpen();
        return Math.toIntExact(NativeBridge.oobjSize(document.arena(), handle));
    }

    /** Iterate fields in document order (single pass). */
    @Override
    public Iterator<OnDemandField> iterator() {
        document.ensureOpen();
        MemorySegment iterator = NativeBridge.oobjBegin(document.arena(), handle);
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
            public OnDemandField next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                NativeBridge.OIterEntry current = pending;
                pending = null;
                fetched = false;
                return new OnDemandField(current.key, new OnDemandValue(document, current.value));
            }
        };
    }
}
