package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.util.Iterator;
import java.util.NoSuchElementException;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * A simdjson On-Demand object. Lookups and iteration advance the underlying
 * single-pass cursor.
 *
 * <p>{@link #get(String)} performs an order-sensitive lookup (fields must be
 * requested in document order); use {@link #getUnordered(String)} when that is
 * not guaranteed. Do not mix lookups with iteration on the same object.
 */
public final class OnDemandObject implements Iterable<OnDemandField> {

    private final OnDemandDocument document;
    private final MemorySegment handle;

    OnDemandObject(OnDemandDocument document, MemorySegment handle) {
        this.document = document;
        this.handle = handle;
    }

    /**
     * Ordered field lookup (document order). Returns {@code null} when absent.
     */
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

    /**
     * Order-insensitive field lookup. Returns {@code null} when absent.
     *
     * <p>Less efficient than {@link #get(String)} but tolerates arbitrary field
     * order. The underlying cursor advances past skipped fields.
     */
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

    /**
     * Number of fields in this object (call before iterating).
     */
    public int size() {
        document.ensureOpen();
        return Math.toIntExact(NativeBridge.oobjSize(document.arena(), handle));
    }

    /**
     * Iterates fields in document order (single pass). Each field value must be
     * consumed before requesting the next element.
     */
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
