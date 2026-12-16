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
import org.simdjson.ffm.JsonSyntaxException

/**
 * Thin FFM layer over the C API in `native/simdjson_ffi.h`.
 *
 * Out-pointers and key bytes are carved from a per-thread scratch arena so
 * hot-path calls (field lookup, scalar access) allocate no native memory.
 * Errors are checked centrally and surface as [JsonSyntaxException].
 */
internal object NativeBridge {

    class OIterEntry(@JvmField val key: String?, @JvmField val value: MemorySegment?)

    private class Scratch {
        val arena: Arena = Arena.ofConfined()
        val base: MemorySegment = arena.allocate(SIZE)
        val ptr0: MemorySegment = base.asSlice(PTR0, ADDRESS.byteSize())
        val ptr1: MemorySegment = base.asSlice(PTR1, ADDRESS.byteSize())
        val ptr2: MemorySegment = base.asSlice(PTR2, ADDRESS.byteSize())
        val long0: MemorySegment = base.asSlice(LONG0, JAVA_LONG.byteSize())
        val long1: MemorySegment = base.asSlice(LONG1, JAVA_LONG.byteSize())
        val int0: MemorySegment = base.asSlice(INT0, JAVA_INT.byteSize())
        val byte0: MemorySegment = base.asSlice(BYTE0, JAVA_BYTE.byteSize())
        val double0: MemorySegment = base.asSlice(DOUBLE0, JAVA_DOUBLE.byteSize())
    }

    private class KeyRef(val segment: MemorySegment, val length: Long)

    private val LINKER: Linker = Linker.nativeLinker()
    private val LOOKUP: SymbolLookup = loadLookup()
    private val SCRATCH: ThreadLocal<Scratch> = ThreadLocal.withInitial { Scratch() }

    private val SJ_FFI_VERSION = link("sj_ffi_version", ADDRESS)
    private val SJ_VERSION = link("sj_version", ADDRESS)
    private val SJ_PADDING = link("sj_padding", JAVA_LONG)
    private val SJ_ERROR_MESSAGE = link("sj_error_message", ADDRESS, JAVA_INT)
    private val SJ_ERROR_IS_FATAL = link("sj_error_is_fatal", JAVA_BYTE, JAVA_INT)

    private val SJ_IMPLEMENTATION_COUNT = link("sj_implementation_count", JAVA_LONG)
    private val SJ_IMPLEMENTATION_NAME = link("sj_implementation_name", ADDRESS, JAVA_LONG)
    private val SJ_IMPLEMENTATION_DESCRIPTION = link("sj_implementation_description", ADDRESS, JAVA_LONG)
    private val SJ_IMPLEMENTATION_SUPPORTED = link("sj_implementation_supported", JAVA_BYTE, JAVA_LONG)
    private val SJ_ACTIVE_IMPLEMENTATION_NAME = link("sj_active_implementation_name", ADDRESS)
    private val SJ_SET_IMPLEMENTATION = link("sj_set_implementation", JAVA_INT, ADDRESS, JAVA_LONG)

    private val SJ_VALIDATE_UTF8 = link("sj_validate_utf8", JAVA_BYTE, ADDRESS, JAVA_LONG)
    private val SJ_MINIFY = link("sj_minify", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, JAVA_LONG, ADDRESS)

    private val SJ_PARSE = link("sj_parse", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG, JAVA_INT, ADDRESS)
    private val SJ_PARSE_COPY = link("sj_parse_copy", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_INT, ADDRESS)
    private val SJ_LOAD = link("sj_load", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_INT, ADDRESS)
    private val SJ_DOC_FREE = link("sj_doc_free", null, ADDRESS)
    private val SJ_DOC_ROOT = link("sj_doc_root", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_DOC_CAPACITY = link("sj_doc_capacity", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_DOC_MAX_DEPTH = link("sj_doc_max_depth", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_PARSE_MANY = link("sj_parse_many", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG, JAVA_LONG, ADDRESS)
    private val SJ_STREAM_NEXT = link("sj_stream_next", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_STREAM_TRUNCATED_BYTES = link("sj_stream_truncated_bytes", JAVA_LONG, ADDRESS)
    private val SJ_STREAM_FREE = link("sj_stream_free", null, ADDRESS)

    private val SJ_VAL_TYPE = link("sj_val_type", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_IS_NUMBER = link("sj_val_is_number", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_GET = link("sj_val_get", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_AT = link("sj_val_at", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_SIZE = link("sj_val_size", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_FIELD_AT = link("sj_val_field_at", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_VAL_STRING = link("sj_val_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_VAL_INT64 = link("sj_val_int64", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_UINT64 = link("sj_val_uint64", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_DOUBLE = link("sj_val_double", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_BOOL = link("sj_val_bool", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_VAL_BIGINT = link("sj_val_bigint", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_VAL_AT_POINTER = link("sj_val_at_pointer", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_AT_PATH = link("sj_val_at_path", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_VAL_AT_PATH_WILDCARD = link("sj_val_at_path_wildcard", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS)
    private val SJ_VAL_TO_JSON = link("sj_val_to_json", JAVA_INT, ADDRESS, JAVA_BYTE, JAVA_INT, ADDRESS, ADDRESS)

    private val SJ_ONDEMAND_PARSE = link("sj_ondemand_parse", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG, JAVA_INT, ADDRESS)
    private val SJ_ONDEMAND_PARSE_COPY = link("sj_ondemand_parse_copy", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_INT, ADDRESS)
    private val SJ_ONDEMAND_FREE = link("sj_ondemand_free", null, ADDRESS)
    private val SJ_ONDEMAND_ROOT = link("sj_ondemand_root", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_ONDEMAND_DOC_VALUE = link("sj_ondemand_doc_value", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_TYPE = link("sj_oval_type", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_IS_NULL = link("sj_oval_is_null", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_STRING = link("sj_oval_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_OVAL_INT64 = link("sj_oval_int64", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_UINT64 = link("sj_oval_uint64", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_DOUBLE = link("sj_oval_double", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_BOOL = link("sj_oval_bool", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_BIGINT = link("sj_oval_bigint", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_OVAL_RAW_JSON = link("sj_oval_raw_json", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_OVAL_RAW_JSON_TOKEN = link("sj_oval_raw_json_token", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val SJ_OVAL_OBJECT = link("sj_oval_object", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_ARRAY = link("sj_oval_array", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OVAL_AT_POINTER = link("sj_oval_at_pointer", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_OOBJ_FIND_FIELD = link("sj_oobj_find_field", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_OOBJ_FIND_FIELD_UNORDERED = link("sj_oobj_find_field_unordered", JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_OOBJ_SIZE = link("sj_oobj_size", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OOBJ_BEGIN = link("sj_oobj_begin", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OARR_SIZE = link("sj_oarr_size", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OARR_AT = link("sj_oarr_at", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS)
    private val SJ_OARR_BEGIN = link("sj_oarr_begin", JAVA_INT, ADDRESS, ADDRESS)
    private val SJ_OITER_NEXT = link("sj_oiter_next", JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)

    private const val KEY_CAPACITY = 2048L
    private const val PTR0 = 2048L
    private const val PTR1 = 2056L
    private const val PTR2 = 2064L
    private const val LONG0 = 2072L
    private const val LONG1 = 2080L
    private const val INT0 = 2088L
    private const val BYTE0 = 2092L
    private const val DOUBLE0 = 2096L
    private const val SIZE = 4096L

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

    private fun cString(segment: MemorySegment): String =
        segment.reinterpret(Long.MAX_VALUE).getString(0)

    private fun viewString(pointer: MemorySegment, length: Long): String {
        if (length == 0L) return ""
        val data = pointer.reinterpret(length)
        return String(data.toArray(JAVA_BYTE), UTF_8)
    }

    private fun check(code: Int) {
        if (code != 0) {
            throw JsonSyntaxException(code)
        }
    }

    /** Encodes a key into the scratch buffer (ASCII fast path) or falls back to the doc arena. */
    private fun keyRef(arena: Arena, key: String, scratch: Scratch): KeyRef {
        val length = key.length
        if (length.toLong() * 3L > KEY_CAPACITY) {
            val seg = arena.allocateFrom(key)
            return KeyRef(seg, seg.byteSize() - 1)
        }
        var offset = 0L
        for (i in 0 until length) {
            val c = key[i]
            if (c.code >= 0x80) {
                val bytes = key.toByteArray(UTF_8)
                if (bytes.size > KEY_CAPACITY) {
                    val seg = arena.allocateFrom(key)
                    return KeyRef(seg, seg.byteSize() - 1)
                }
                MemorySegment.copy(bytes, 0, scratch.base, JAVA_BYTE, 0, bytes.size)
                return KeyRef(scratch.base, bytes.size.toLong())
            }
            scratch.base.set(JAVA_BYTE, offset++, c.code.toByte())
        }
        return KeyRef(scratch.base, offset)
    }

    private fun allocBuffer(arena: Arena, json: ByteArray, offset: Int, length: Int): Pair<MemorySegment, Long> {
        Objects.checkFromIndexSize(offset, length, json.size)
        val padding = padding()
        val buffer = arena.allocate(length + padding)
        if (length > 0) {
            MemorySegment.copy(json, offset, buffer, JAVA_BYTE, 0, length)
        }
        return Pair(buffer, length.toLong())
    }

    /* ------------------------------------------------------------- meta --- */

    @JvmStatic
    fun ffiVersion(): String = cString(SJ_FFI_VERSION.invokeExact() as MemorySegment)

    @JvmStatic
    fun version(): String = cString(SJ_VERSION.invokeExact() as MemorySegment)

    @JvmStatic
    fun padding(): Long = SJ_PADDING.invokeExact() as Long

    @JvmStatic
    fun errorMessage(code: Int): String =
        cString(SJ_ERROR_MESSAGE.invokeExact(code) as MemorySegment)

    @JvmStatic
    fun errorIsFatal(code: Int): Boolean =
        (SJ_ERROR_IS_FATAL.invokeExact(code) as Byte).toInt() != 0

    /* ------------------------------------------------ implementations --- */

    @JvmStatic
    fun implementationCount(): Int = (SJ_IMPLEMENTATION_COUNT.invokeExact() as Long).toInt()

    @JvmStatic
    fun implementationName(index: Int): String? {
        val seg = SJ_IMPLEMENTATION_NAME.invokeExact(index.toLong()) as MemorySegment
        return if (seg.address() == 0L) null else cString(seg)
    }

    @JvmStatic
    fun implementationDescription(index: Int): String? {
        val seg = SJ_IMPLEMENTATION_DESCRIPTION.invokeExact(index.toLong()) as MemorySegment
        return if (seg.address() == 0L) null else cString(seg)
    }

    @JvmStatic
    fun implementationSupported(index: Int): Boolean =
        (SJ_IMPLEMENTATION_SUPPORTED.invokeExact(index.toLong()) as Byte).toInt() != 0

    @JvmStatic
    fun activeImplementationName(): String =
        cString(SJ_ACTIVE_IMPLEMENTATION_NAME.invokeExact() as MemorySegment)

    @JvmStatic
    fun setImplementation(name: String) {
        val scratch = SCRATCH.get()
        val arena = Arena.ofConfined()
        try {
            val key = keyRef(arena, name, scratch)
            val code = SJ_SET_IMPLEMENTATION.invokeExact(key.segment, key.length) as Int
            check(code)
        } finally {
            arena.close()
        }
    }

    /* ------------------------------------------------------- utilities --- */

    @JvmStatic
    fun validateUtf8(json: ByteArray, offset: Int, length: Int): Boolean {
        val arena = Arena.ofConfined()
        try {
            Objects.checkFromIndexSize(offset, length, json.size)
            val buffer = arena.allocate(length.toLong().coerceAtLeast(0))
            if (length > 0) {
                MemorySegment.copy(json, offset, buffer, JAVA_BYTE, 0, length)
            }
            return (SJ_VALIDATE_UTF8.invokeExact(buffer, length.toLong()) as Byte).toInt() != 0
        } finally {
            arena.close()
        }
    }

    @JvmStatic
    fun minify(json: ByteArray, offset: Int, length: Int): ByteArray {
        val arena = Arena.ofConfined()
        try {
            Objects.checkFromIndexSize(offset, length, json.size)
            val src = arena.allocate(length.toLong().coerceAtLeast(0) + padding())
            if (length > 0) {
                MemorySegment.copy(json, offset, src, JAVA_BYTE, 0, length)
            }
            val dst = arena.allocate(length.toLong().coerceAtLeast(0) + padding())
            val scratch = SCRATCH.get()
            val code = SJ_MINIFY.invokeExact(src, length.toLong(), dst, dst.byteSize(), scratch.long0) as Int
            check(code)
            val len = scratch.long0.get(JAVA_LONG, 0)
            if (len == 0L) return ByteArray(0)
            return dst.reinterpret(len).toArray(JAVA_BYTE)
        } finally {
            arena.close()
        }
    }

    /* --------------------------------------------------------- DOM API --- */

    @JvmStatic
    fun parse(arena: Arena, json: ByteArray, offset: Int, length: Int, flags: Int): MemorySegment {
        val (buffer, len) = allocBuffer(arena, json, offset, length)
        val scratch = SCRATCH.get()
        val code = SJ_PARSE.invokeExact(buffer, len, buffer.byteSize(), flags, scratch.ptr0) as Int
        check(code)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun parseCopy(arena: Arena, json: ByteArray, offset: Int, length: Int, flags: Int): MemorySegment {
        Objects.checkFromIndexSize(offset, length, json.size)
        // Transient native buffer, freed immediately after the copy; keeps the
        // caller's long-lived arena small (no GC-heap churn for large inputs).
        val scratchArena = Arena.ofConfined()
        try {
            val temp = scratchArena.allocate(length.toLong().coerceAtLeast(0))
            if (length > 0) {
                MemorySegment.copy(json, offset, temp, JAVA_BYTE, 0, length)
            }
            val scratch = SCRATCH.get()
            val code = SJ_PARSE_COPY.invokeExact(temp, length.toLong(), flags, scratch.ptr0) as Int
            check(code)
            return scratch.ptr0.get(ADDRESS, 0)
        } finally {
            scratchArena.close()
        }
    }

    @JvmStatic
    fun load(arena: Arena, path: String, flags: Int): MemorySegment {
        val scratch = SCRATCH.get()
        val key = keyRef(arena, path, scratch)
        val code = SJ_LOAD.invokeExact(key.segment, key.length, flags, scratch.ptr0) as Int
        check(code)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun docFree(doc: MemorySegment) {
        SJ_DOC_FREE.invokeExact(doc)
    }

    @JvmStatic
    fun root(arena: Arena, doc: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_DOC_ROOT.invokeExact(doc, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun docCapacity(arena: Arena, doc: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_DOC_CAPACITY.invokeExact(doc, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun docMaxDepth(arena: Arena, doc: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_DOC_MAX_DEPTH.invokeExact(doc, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun parseMany(arena: Arena, json: ByteArray, offset: Int, length: Int, batchSize: Long): MemorySegment {
        val (buffer, len) = allocBuffer(arena, json, offset, length)
        val scratch = SCRATCH.get()
        val code = SJ_PARSE_MANY.invokeExact(buffer, len, buffer.byteSize(), batchSize, scratch.ptr0) as Int
        check(code)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun streamNext(arena: Arena, stream: MemorySegment): MemorySegment? {
        val scratch = SCRATCH.get()
        check(SJ_STREAM_NEXT.invokeExact(stream, scratch.ptr0, scratch.byte0) as Int)
        if (scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0) return null
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun streamTruncatedBytes(stream: MemorySegment): Long =
        SJ_STREAM_TRUNCATED_BYTES.invokeExact(stream) as Long

    @JvmStatic
    fun streamFree(stream: MemorySegment) {
        SJ_STREAM_FREE.invokeExact(stream)
    }

    @JvmStatic
    fun valType(arena: Arena, value: MemorySegment): Int {
        val scratch = SCRATCH.get()
        check(SJ_VAL_TYPE.invokeExact(value, scratch.int0) as Int)
        return scratch.int0.get(JAVA_INT, 0)
    }

    @JvmStatic
    fun valIsNumber(arena: Arena, value: MemorySegment): Boolean {
        val scratch = SCRATCH.get()
        check(SJ_VAL_IS_NUMBER.invokeExact(value, scratch.byte0) as Int)
        return scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0
    }

    @JvmStatic
    fun valGet(arena: Arena, value: MemorySegment, key: String): MemorySegment {
        val scratch = SCRATCH.get()
        val keyRef = keyRef(arena, key, scratch)
        check(SJ_VAL_GET.invokeExact(value, keyRef.segment, keyRef.length, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun valAt(arena: Arena, value: MemorySegment, index: Long): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_VAL_AT.invokeExact(value, index, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun valSize(arena: Arena, value: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_VAL_SIZE.invokeExact(value, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun valFieldKey(arena: Arena, value: MemorySegment, index: Long): String {
        val scratch = SCRATCH.get()
        check(SJ_VAL_FIELD_AT.invokeExact(value, index, scratch.ptr0, scratch.long0, scratch.ptr1) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun valFieldAt(arena: Arena, value: MemorySegment, index: Long): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_VAL_FIELD_AT.invokeExact(value, index, scratch.ptr0, scratch.long0, scratch.ptr1) as Int)
        return scratch.ptr1.get(ADDRESS, 0)
    }

    @JvmStatic
    fun valString(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_VAL_STRING.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun valInt64(arena: Arena, value: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_VAL_INT64.invokeExact(value, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun valUint64(arena: Arena, value: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_VAL_UINT64.invokeExact(value, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun valDouble(arena: Arena, value: MemorySegment): Double {
        val scratch = SCRATCH.get()
        check(SJ_VAL_DOUBLE.invokeExact(value, scratch.double0) as Int)
        return scratch.double0.get(JAVA_DOUBLE, 0)
    }

    @JvmStatic
    fun valBool(arena: Arena, value: MemorySegment): Boolean {
        val scratch = SCRATCH.get()
        check(SJ_VAL_BOOL.invokeExact(value, scratch.byte0) as Int)
        return scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0
    }

    @JvmStatic
    fun valBigint(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_VAL_BIGINT.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun valAtPointer(arena: Arena, value: MemorySegment, pointer: String): MemorySegment {
        val scratch = SCRATCH.get()
        val key = keyRef(arena, pointer, scratch)
        check(SJ_VAL_AT_POINTER.invokeExact(value, key.segment, key.length, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun valAtPath(arena: Arena, value: MemorySegment, path: String): MemorySegment {
        val scratch = SCRATCH.get()
        val key = keyRef(arena, path, scratch)
        check(SJ_VAL_AT_PATH.invokeExact(value, key.segment, key.length, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun valAtPathWildcard(arena: Arena, value: MemorySegment, path: String): Array<MemorySegment> {
        val scratch = SCRATCH.get()
        val key = keyRef(arena, path, scratch)
        check(SJ_VAL_AT_PATH_WILDCARD.invokeExact(value, key.segment, key.length, scratch.ptr0, scratch.long0) as Int)
        val total = scratch.long0.get(JAVA_LONG, 0).toInt()
        val base = scratch.ptr0.get(ADDRESS, 0).reinterpret(total.toLong() * ADDRESS.byteSize())
        return Array(total) { index -> base.get(ADDRESS, index.toLong() * ADDRESS.byteSize()) }
    }

    @JvmStatic
    fun valToJson(arena: Arena, value: MemorySegment, pretty: Boolean, indentStep: Int): String {
        val scratch = SCRATCH.get()
        val code = SJ_VAL_TO_JSON.invokeExact(
            value, if (pretty) 1.toByte() else 0.toByte(), indentStep, scratch.ptr0, scratch.long0
        ) as Int
        check(code)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    /* ---------------------------------------------------- On-Demand API --- */

    @JvmStatic
    fun ondemandParse(arena: Arena, json: ByteArray, offset: Int, length: Int, flags: Int): MemorySegment {
        val (buffer, len) = allocBuffer(arena, json, offset, length)
        val scratch = SCRATCH.get()
        val code = SJ_ONDEMAND_PARSE.invokeExact(buffer, len, buffer.byteSize(), flags, scratch.ptr0) as Int
        check(code)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun ondemandParseCopy(arena: Arena, json: ByteArray, offset: Int, length: Int, flags: Int): MemorySegment {
        Objects.checkFromIndexSize(offset, length, json.size)
        val scratchArena = Arena.ofConfined()
        try {
            val temp = scratchArena.allocate(length.toLong().coerceAtLeast(0))
            if (length > 0) {
                MemorySegment.copy(json, offset, temp, JAVA_BYTE, 0, length)
            }
            val scratch = SCRATCH.get()
            val code = SJ_ONDEMAND_PARSE_COPY.invokeExact(temp, length.toLong(), flags, scratch.ptr0) as Int
            check(code)
            return scratch.ptr0.get(ADDRESS, 0)
        } finally {
            scratchArena.close()
        }
    }

    @JvmStatic
    fun ondemandFree(doc: MemorySegment) {
        SJ_ONDEMAND_FREE.invokeExact(doc)
    }

    @JvmStatic
    fun ondemandRoot(arena: Arena, doc: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_ONDEMAND_ROOT.invokeExact(doc, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun ondemandDocValue(arena: Arena, doc: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_ONDEMAND_DOC_VALUE.invokeExact(doc, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun ovalType(arena: Arena, value: MemorySegment): Int {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_TYPE.invokeExact(value, scratch.int0) as Int)
        return scratch.int0.get(JAVA_INT, 0)
    }

    @JvmStatic
    fun ovalIsNull(arena: Arena, value: MemorySegment): Boolean {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_IS_NULL.invokeExact(value, scratch.byte0) as Int)
        return scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0
    }

    @JvmStatic
    fun ovalString(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_STRING.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun ovalInt64(arena: Arena, value: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_INT64.invokeExact(value, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun ovalUint64(arena: Arena, value: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_UINT64.invokeExact(value, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun ovalDouble(arena: Arena, value: MemorySegment): Double {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_DOUBLE.invokeExact(value, scratch.double0) as Int)
        return scratch.double0.get(JAVA_DOUBLE, 0)
    }

    @JvmStatic
    fun ovalBool(arena: Arena, value: MemorySegment): Boolean {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_BOOL.invokeExact(value, scratch.byte0) as Int)
        return scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0
    }

    @JvmStatic
    fun ovalBigint(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_BIGINT.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun ovalRawJson(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_RAW_JSON.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun ovalRawJsonToken(arena: Arena, value: MemorySegment): String {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_RAW_JSON_TOKEN.invokeExact(value, scratch.ptr0, scratch.long0) as Int)
        return viewString(scratch.ptr0.get(ADDRESS, 0), scratch.long0.get(JAVA_LONG, 0))
    }

    @JvmStatic
    fun ovalObject(arena: Arena, value: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_OBJECT.invokeExact(value, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun ovalArray(arena: Arena, value: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_OVAL_ARRAY.invokeExact(value, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun ovalAtPointer(arena: Arena, value: MemorySegment, pointer: String): MemorySegment {
        val scratch = SCRATCH.get()
        val key = keyRef(arena, pointer, scratch)
        check(SJ_OVAL_AT_POINTER.invokeExact(value, key.segment, key.length, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun oobjFindField(arena: Arena, obj: MemorySegment, key: String, unordered: Boolean): MemorySegment {
        val scratch = SCRATCH.get()
        val keyRef = keyRef(arena, key, scratch)
        val handle = if (unordered) SJ_OOBJ_FIND_FIELD_UNORDERED else SJ_OOBJ_FIND_FIELD
        check(handle.invokeExact(obj, keyRef.segment, keyRef.length, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun oobjSize(arena: Arena, obj: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_OOBJ_SIZE.invokeExact(obj, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun oobjBegin(arena: Arena, obj: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_OOBJ_BEGIN.invokeExact(obj, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun oarrSize(arena: Arena, arr: MemorySegment): Long {
        val scratch = SCRATCH.get()
        check(SJ_OARR_SIZE.invokeExact(arr, scratch.long0) as Int)
        return scratch.long0.get(JAVA_LONG, 0)
    }

    @JvmStatic
    fun oarrAt(arena: Arena, arr: MemorySegment, index: Long): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_OARR_AT.invokeExact(arr, index, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun oarrBegin(arena: Arena, arr: MemorySegment): MemorySegment {
        val scratch = SCRATCH.get()
        check(SJ_OARR_BEGIN.invokeExact(arr, scratch.ptr0) as Int)
        return scratch.ptr0.get(ADDRESS, 0)
    }

    @JvmStatic
    fun oiterNext(arena: Arena, iter: MemorySegment): OIterEntry? {
        val scratch = SCRATCH.get()
        check(SJ_OITER_NEXT.invokeExact(iter, scratch.ptr0, scratch.long0, scratch.ptr1, scratch.byte0) as Int)
        if (scratch.byte0.get(JAVA_BYTE, 0).toInt() != 0) return null
        val keyAddress = scratch.ptr0.get(ADDRESS, 0)
        val key = if (keyAddress.address() == 0L) null else {
            viewString(keyAddress, scratch.long0.get(JAVA_LONG, 0))
        }
        return OIterEntry(key, scratch.ptr1.get(ADDRESS, 0))
    }
}
