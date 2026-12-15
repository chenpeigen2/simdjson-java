# simdjson-ffm

Java Foreign Function &amp; Memory (FFM) binding to the upstream C++
[simdjson](https://github.com/simdjson/simdjson) library, used as a native
baseline. No JNI, no code generation: Java calls a small `extern "C"` wrapper
around simdjson's DOM API directly through `java.lang.foreign`.

Requires JDK 22+ (tested on JDK 25) and a C++17 compiler (`clang++`).

## Layout

- `native/simdjson_ffi.h` — stable C ABI (values, types, error codes)
- `native/simdjson_ffi.cpp` — wrapper over `simdjson::dom` (amalgamated singleheader)
- `vendor/simdjson/` — pinned upstream checkout (not committed; fetched by script)
- `src/main/java/org/simdjson/ffm/` — FFM binding
- `src/test/java/` — JUnit 5 tests
- `src/bench/java/` — throughput baseline

## Build & test

```bash
make fetch   # clone pinned upstream simdjson + download JUnit console jar
make test    # build native lib, compile, run tests
```

The native library is written to `build/native/libsimdjson_ffi.{dylib,so}`.
Override its location with `-Dsimdjson.ffm.library=/path/to/lib` or the
`SIMDJSON_FFM_LIBRARY` environment variable. On JDK 24+ pass
`--enable-native-access=ALL-UNNAMED` (or the module name) at runtime.

## Usage

```java
byte[] json = Files.readAllBytes(Path.of("twitter.json"));

try (JsonDocument doc = SimdJson.parse(json)) {
    JsonValue statuses = doc.root().get("statuses");
    for (int i = 0; i < statuses.size(); i++) {
        JsonValue user = statuses.get(i).get("user");
        if (user.get("default_profile").asBoolean()) {
            System.out.println(user.get("screen_name").asString());
        }
    }
}
```

`JsonDocument` owns the native tape and the padded input buffer; closing it
frees every `JsonValue` obtained from it. Values are therefore only valid while
their document is open, and a document is confined to the thread that created
it. Error conditions (invalid JSON, wrong type, missing field, out-of-bounds
index) raise `SimdJsonException` carrying an `Error` code.

## Baseline benchmark

```bash
make bench FILE=vendor/simdjson/jsonexamples/twitter.json
```

## Design notes

- Input is copied once into an arena buffer with `sj_padding()` zeroed bytes of
  padding, then parsed in place with `padded_string_view` (no second copy).
- Values are opaque native handles owned by the document; no per-value
  `free` and no JNI reference bookkeeping.
- Error codes are normalized to a small stable enum in `simdjson_ffi.h` so
  Java does not depend on upstream enum ordering.
