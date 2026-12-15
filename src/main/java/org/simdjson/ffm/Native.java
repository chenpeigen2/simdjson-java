package org.simdjson.ffm;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Thin FFM layer over the C API in {@code native/simdjson_ffi.h}.
 *
 * <p>All out-pointers use the caller-supplied arena so no per-call arena is
 * created. Values returned by the native side are owned by the document and
 * freed by {@link #free(MemorySegment)}.
 */
final class Native {

    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup LOOKUP = loadLookup();

    private static final MethodHandle SJ_VERSION = link("sj_version", ADDRESS);
    private static final MethodHandle SJ_PADDING = link("sj_padding", JAVA_LONG);
    private static final MethodHandle SJ_PARSE =
            link("sj_parse", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG, ADDRESS);
    private static final MethodHandle SJ_DOC_FREE =
            link("sj_doc_free", void.class, ADDRESS);
    private static final MethodHandle SJ_DOC_ROOT =
            link("sj_doc_root", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_TYPE =
            link("sj_val_type", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_GET =
            link("sj_val_get", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS);
    private static final MethodHandle SJ_VAL_AT =
            link("sj_val_at", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS);
    private static final MethodHandle SJ_VAL_SIZE =
            link("sj_val_size", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_STRING =
            link("sj_val_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_INT64 =
            link("sj_val_int64", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_DOUBLE =
            link("sj_val_double", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_VAL_BOOL =
            link("sj_val_bool", JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle SJ_ERROR_MESSAGE =
            link("sj_error_message", ADDRESS, JAVA_INT);

    private Native() {
    }

    private static SymbolLookup loadLookup() {
        Path library = findLibrary();
        return SymbolLookup.libraryLookup(library, Arena.ofAuto());
    }

    private static Path findLibrary() {
        String explicit = System.getProperty("simdjson.ffm.library", System.getenv("SIMDJSON_FFM_LIBRARY"));
        if (explicit != null && !explicit.isBlank()) {
            Path path = Path.of(explicit);
            if (!Files.isRegularFile(path)) {
                throw new UnsatisfiedLinkError("simdjson.ffm.library does not exist: " + path);
            }
            return path;
        }
        String fileName = System.mapLibraryName("simdjson_ffi");
        Path local = Path.of("build", "native", fileName);
        if (Files.isRegularFile(local)) {
            return local;
        }
        String libraryPath = System.getProperty("java.library.path", "");
        for (String directory : libraryPath.split(File.pathSeparator)) {
            if (directory.isBlank()) {
                continue;
            }
            Path candidate = Path.of(directory, fileName);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        throw new UnsatisfiedLinkError("Cannot find native library " + fileName
                + " (run 'make native' or set -Dsimdjson.ffm.library=<path>)");
    }

    private static MethodHandle link(String name, Object result, Object... args) {
        java.lang.foreign.MemoryLayout resultLayout = result instanceof java.lang.foreign.MemoryLayout l
                ? l
                : result == void.class ? null : ValueLayouts.of(result);
        java.lang.foreign.MemoryLayout[] argLayouts = new java.lang.foreign.MemoryLayout[args.length];
        for (int i = 0; i < args.length; i++) {
            argLayouts[i] = args[i] instanceof java.lang.foreign.MemoryLayout l
                    ? l
                    : ValueLayouts.of(args[i]);
        }
        FunctionDescriptor descriptor = resultLayout == null
                ? FunctionDescriptor.ofVoid(argLayouts)
                : FunctionDescriptor.of(resultLayout, argLayouts);
        MemorySegment symbol = LOOKUP.find(name)
                .orElseThrow(() -> new UnsatisfiedLinkError("Missing native symbol: " + name));
        return LINKER.downcallHandle(symbol, descriptor);
    }

    private static final class ValueLayouts {
        static java.lang.foreign.MemoryLayout of(Object type) {
            if (type == int.class) {
                return JAVA_INT;
            }
            if (type == long.class) {
                return JAVA_LONG;
            }
            if (type == double.class) {
                return JAVA_DOUBLE;
            }
            if (type == byte.class) {
                return JAVA_BYTE;
            }
            throw new IllegalArgumentException("Unsupported layout type: " + type);
        }
    }

    static String version() {
        try {
            MemorySegment segment = (MemorySegment) SJ_VERSION.invokeExact();
            return segment.reinterpret(Long.MAX_VALUE).getString(0);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    static long padding() {
        try {
            return (long) SJ_PADDING.invokeExact();
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    static MemorySegment parse(Arena arena, byte[] json, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, json.length);
        long padding = padding();
        // Arena memory is zero-filled, so the padding bytes required by
        // simdjson are already in place.
        MemorySegment buffer = arena.allocate(length + padding);
        MemorySegment.copy(json, offset, buffer, JAVA_BYTE, 0, length);
        MemorySegment out = arena.allocate(ADDRESS);
        int code;
        try {
            code = (int) SJ_PARSE.invokeExact(
                    buffer, (long) length, (long) (length + padding), out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(ADDRESS, 0);
    }

    static void free(MemorySegment doc) {
        try {
            SJ_DOC_FREE.invokeExact(doc);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    static MemorySegment root(Arena arena, MemorySegment doc) {
        MemorySegment out = arena.allocate(ADDRESS);
        int code;
        try {
            code = (int) SJ_DOC_ROOT.invokeExact(doc, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(ADDRESS, 0);
    }

    static int type(Arena arena, MemorySegment value) {
        MemorySegment out = arena.allocate(JAVA_INT);
        int code;
        try {
            code = (int) SJ_VAL_TYPE.invokeExact(value, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(JAVA_INT, 0);
    }

    static MemorySegment get(Arena arena, MemorySegment value, String key) {
        MemorySegment keySegment = arena.allocateFrom(key);
        long keyLength = keySegment.byteSize() - 1; // exclude NUL terminator
        MemorySegment out = arena.allocate(ADDRESS);
        int code;
        try {
            code = (int) SJ_VAL_GET.invokeExact(
                    value, keySegment, keyLength, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(ADDRESS, 0);
    }

    static MemorySegment at(Arena arena, MemorySegment value, long index) {
        MemorySegment out = arena.allocate(ADDRESS);
        int code;
        try {
            code = (int) SJ_VAL_AT.invokeExact(value, index, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(ADDRESS, 0);
    }

    static long size(Arena arena, MemorySegment value) {
        MemorySegment out = arena.allocate(JAVA_LONG);
        int code;
        try {
            code = (int) SJ_VAL_SIZE.invokeExact(value, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(JAVA_LONG, 0);
    }

    static String string(Arena arena, MemorySegment value) {
        MemorySegment pointer = arena.allocate(ADDRESS);
        MemorySegment length = arena.allocate(JAVA_LONG);
        int code;
        try {
            code = (int) SJ_VAL_STRING.invokeExact(value, pointer, length);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        long len = length.get(JAVA_LONG, 0);
        if (len == 0) {
            return "";
        }
        MemorySegment data = pointer.get(ADDRESS, 0).reinterpret(len);
        return new String(data.toArray(JAVA_BYTE), UTF_8);
    }

    static long int64(Arena arena, MemorySegment value) {
        MemorySegment out = arena.allocate(JAVA_LONG);
        int code;
        try {
            code = (int) SJ_VAL_INT64.invokeExact(value, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(JAVA_LONG, 0);
    }

    static double doubleValue(Arena arena, MemorySegment value) {
        MemorySegment out = arena.allocate(JAVA_DOUBLE);
        int code;
        try {
            code = (int) SJ_VAL_DOUBLE.invokeExact(value, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(JAVA_DOUBLE, 0);
    }

    static boolean bool(Arena arena, MemorySegment value) {
        MemorySegment out = arena.allocate(JAVA_BYTE);
        int code;
        try {
            code = (int) SJ_VAL_BOOL.invokeExact(value, out);
        } catch (Throwable t) {
            throw propagate(t);
        }
        check(code);
        return out.get(JAVA_BYTE, 0) != 0;
    }

    static String errorMessage(int code) {
        try {
            MemorySegment segment = (MemorySegment) SJ_ERROR_MESSAGE.invokeExact(code);
            if (segment.address() == 0) {
                return "Unknown error";
            }
            return segment.reinterpret(Long.MAX_VALUE).getString(0);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    private static void check(int code) {
        if (code != 0) {
            throw new SimdJsonException(code);
        }
    }

    private static RuntimeException propagate(Throwable t) {
        if (t instanceof RuntimeException runtime) {
            return runtime;
        }
        if (t instanceof Error error) {
            throw error;
        }
        return new IllegalStateException("Native call failed", t);
    }
}
