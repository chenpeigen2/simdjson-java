package org.simdjson.ffm.internal

import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.util.Objects

/**
 * Thin FFM layer over the C API in `native/simdjson_ffi.h`.
 *
 * All out-pointers use the caller-supplied arena, so no per-call arena is
 * created. Native values are owned by their document and freed by [free].
 */
internal object NativeBridge {

    private val LINKER: Linker = Linker.nativeLinker()
    private val LOOKUP: SymbolLookup = loadLookup()

    private val SJ_FFI_VERSION = link("sj_ffi_version", ADDRESS)
    private val SJ_VERSION = link("sj_version", ADDRESS)
    private val SJ_PADDING = link("sj_padding", JAVA_LONG)
    private val SJ_PARSE = link("sj_parse", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG, ADDRESS)
    private val SJ_DOC_FREE = link("sj_doc_free", null, ADDRESS)
    private val SJ_DOC_ROOT = link("sj_doc_root", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_TYPE = link("sj_val_type", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_GET = link("sj_val_get", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_AT = link("sj_val_at", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_SIZE = link("sj_val_size", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_STRING = link("sj_val_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_VAL_INT64 = link("sj_val_int64", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_DOUBLE = link("sj_val_double", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_BOOL = link("sj_val_bool", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_ERROR_MESSAGE = link("sj_error_message", ADDRESS, JAVA_INT)

    private fun loadLookup(): SymbolLookup {
        val library = findLibrary()
        return SymbolLookup.libraryLookup(library, Arena.ofAuto())
    }

    private fun findLibrary(): Path {
        val explicit = System.getProperty("simdjson.ffm.library") ?: System.getenv("SIMDJSON_FFM_LIBRARY")
        if (!explicit.isNullOrBlank()) {
            val path = Path.of(explicit)
            if (!Files.isRegularFile(path)) {
                throw UnsatisfiedLinkError("simdjson.ffm.library does not exist: $path")
            }
            return path
        }
        val fileName = System.mapLibraryName("simdjson_ffi")
        val local = Path.of("build", "native", fileName)
        if (Files.isRegularFile(local)) {
            return local
        }
        val libraryPath = System.getProperty("java.library.path", "")
        for (directory in libraryPath.split(File.pathSeparator)) {
            if (directory.isBlank()) continue
            val candidate = Path.of(directory, fileName)
            if (Files.isRegularFile(candidate)) {
                return candidate
            }
        }
        throw UnsatisfiedLinkError(
            "Cannot find native library $fileName (run './gradlew buildNative' or set -Dsimdjson.ffm.library=<path>)"
        )
    }

    private fun link(name: String, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle {
        val descriptor = if (result == null) {
            FunctionDescriptor.ofVoid(*args)
        } else {
            FunctionDescriptor.of(result, *args)
        }
        val symbol = LOOKUP.find(name)
            .orElseThrow { UnsatisfiedLinkError("Missing native symbol: $name") }
        return LINKER.downcallHandle(symbol, descriptor)
    }

    @JvmStatic
    fun ffiVersion(): String {
        val segment = SJ_FFI_VERSION.invokeExact() as MemorySegment
        return segment.reinterpret(Long.MAX_VALUE).getString(0)
    }

    @JvmStatic
    fun version(): String {
        val segment = SJ_VERSION.invokeExact() as MemorySegment
        return segment.reinterpret(Long.MAX_VALUE).getString(0)
    }

    @JvmStatic
    fun padding(): Long = SJ_PADDING.invokeExact() as Long

    @JvmStatic
    fun parse(arena: Arena, json: ByteArray, offset: Int, length: Int): MemorySegment {
        Objects.checkFromIndexSize(offset, length, json.size)
        val padding = padding()
        // Arena memory is zero-filled, so the padding required by simdjson is
        // already in place.
        val buffer = arena.allocate(length + padding)
        MemorySegment.copy(json, offset, buffer, JAVA_BYTE, 0, length)
        val out = arena.allocate(ADDRESS)
        val code = SJ_PARSE.invokeExact(buffer, length.toLong(), length + padding, out) as Int
        check(code)
        return out.get(ADDRESS, 0)
    }

    @JvmStatic
    fun free(doc: MemorySegment) {
        SJ_DOC_FREE.invokeExact(doc)
    }

    @JvmStatic
    fun root(arena: Arena, doc: MemorySegment): MemorySegment {
        val out = arena.allocate(ADDRESS)
        val code = SJ_DOC_ROOT.invokeExact(doc, out) as Int
        check(code)
        return out.get(ADDRESS, 0)
    }

    @JvmStatic
    fun type(arena: Arena, value: MemorySegment): Int {
        val out = arena.allocate(JAVA_INT)
        val code = SJ_VAL_TYPE.invokeExact(value, out) as Int
        check(code)
        return out.get(JAVA_INT, 0)
    }

    @JvmStatic
    fun get(arena: Arena, value: MemorySegment, key: String): MemorySegment {
        val keySegment = arena.allocateFrom(key)
        val keyLength = keySegment.byteSize() - 1 // exclude NUL terminator
        val out = arena.allocate(ADDRESS)
        val code = SJ_VAL_GET.invokeExact(value, keySegment, keyLength, out) as Int
        check(code)
        return out.get(ADDRESS, 0)
    }

    @JvmStatic
    fun at(arena: Arena, value: MemorySegment, index: Long): MemorySegment {
        val out = arena.allocate(ADDRESS)
        val code = SJ_VAL_AT.invokeExact(value, index, out) as Int
        check(code)
        return out.get(ADDRESS, 0)
    }

    @JvmStatic
    fun size(arena: Arena, value: MemorySegment): Long {
        val out = arena.allocate(JAVA_LONG)
        val code = SJ_VAL_SIZE.invokeExact(value, out) as Int
        check(code)
        return out.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun string(arena: Arena, value: MemorySegment): String {
        val pointer = arena.allocate(ADDRESS)
        val length = arena.allocate(JAVA_LONG)
        val code = SJ_VAL_STRING.invokeExact(value, pointer, length) as Int
        check(code)
        val len = length.get(JAVA_LONG, 0)
        if (len == 0L) {
            return ""
        }
        val data = pointer.get(ADDRESS, 0).reinterpret(len)
        return String(data.toArray(JAVA_BYTE), UTF_8)
    }

    @JvmStatic
    fun int64(arena: Arena, value: MemorySegment): Long {
        val out = arena.allocate(JAVA_LONG)
        val code = SJ_VAL_INT64.invokeExact(value, out) as Int
        check(code)
        return out.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun doubleValue(arena: Arena, value: MemorySegment): Double {
        val out = arena.allocate(JAVA_DOUBLE)
        val code = SJ_VAL_DOUBLE.invokeExact(value, out) as Int
        check(code)
        return out.get(JAVA_DOUBLE, 0)
    }

    @JvmStatic
    fun bool(arena: Arena, value: MemorySegment): Boolean {
        val out = arena.allocate(JAVA_BYTE)
        val code = SJ_VAL_BOOL.invokeExact(value, out) as Int
        check(code)
        return out.get(JAVA_BYTE, 0) != 0.toByte()
    }

    @JvmStatic
    fun errorMessage(code: Int): String {
        val segment = SJ_ERROR_MESSAGE.invokeExact(code) as MemorySegment
        if (segment.address() == 0L) {
            return "Unknown error"
        }
        return segment.reinterpret(Long.MAX_VALUE).getString(0)
    }

    private fun check(code: Int) {
        if (code != 0) {
            throw org.simdjson.ffm.SimdJsonException(code)
        }
    }
}
