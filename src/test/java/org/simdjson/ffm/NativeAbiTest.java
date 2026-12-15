package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * Covers the remaining C ABI entry points that are not reachable through a
 * dedicated public Java method (parse_copy, doc capacity/max_depth,
 * val_is_number, stream_truncated_bytes).
 */
class NativeAbiTest {

    @Test
    void parseCopyCapacityMaxDepthAndIsNumber() {
        byte[] json = "{\"n\":42,\"s\":\"x\"}".getBytes(StandardCharsets.UTF_8);
        Arena arena = Arena.ofAuto();
        MemorySegment doc = NativeBridge.parseCopy(arena, json, 0, json.length, 0);
        try {
            MemorySegment root = NativeBridge.root(arena, doc);
            assertTrue(NativeBridge.docCapacity(arena, doc) >= json.length);
            assertTrue(NativeBridge.docMaxDepth(arena, doc) > 0);

            MemorySegment number = NativeBridge.valGet(arena, root, "n");
            MemorySegment string = NativeBridge.valGet(arena, root, "s");
            assertTrue(NativeBridge.valIsNumber(arena, number));
            assertFalse(NativeBridge.valIsNumber(arena, string));
        } finally {
            NativeBridge.docFree(doc);
        }
    }

    @Test
    void streamTruncatedBytesAndFree() {
        byte[] input = "[1,2] ".getBytes(StandardCharsets.UTF_8);
        Arena arena = Arena.ofAuto();
        MemorySegment stream = NativeBridge.parseMany(arena, input, 0, input.length, 0);
        try {
            assertNotNull(NativeBridge.streamNext(arena, stream));
            assertNull(NativeBridge.streamNext(arena, stream));
            assertEquals(0L, NativeBridge.streamTruncatedBytes(stream));
        } finally {
            NativeBridge.streamFree(stream);
        }
    }
}
