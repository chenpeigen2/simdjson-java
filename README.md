# simdjson-ffm

Java Foreign Function &amp; Memory (FFM) binding to the upstream C++
[simdjson](https://github.com/simdjson/simdjson) library, used as a native
baseline. No JNI, no code generation: Java calls a small `extern "C"` wrapper
around simdjson's DOM API directly through `java.lang.foreign`.

- **Public API: Java** (`src/main/java/org/simdjson/ffm/`)
- **Internal implementation: Kotlin** (`src/main/kotlin/org/simdjson/ffm/internal/NativeBridge.kt`)
- **Native layer: C++17** (`native/simdjson_ffi.h`, `native/simdjson_ffi.cpp`)

Requires JDK 22+ (tested on JDK 25) and a C++17 compiler (`clang++`).

## Layout

- `native/simdjson_ffi.h` — stable C ABI (values, types, error codes)
- `native/simdjson_ffi.cpp` — wrapper over `simdjson::dom` (amalgamated singleheader)
- `vendor/simdjson/` — pinned upstream checkout (fetched on demand, not committed)
- `src/main/java/org/simdjson/ffm/` — public Java API
- `src/main/kotlin/org/simdjson/ffm/internal/` — FFM downcalls in Kotlin
- `src/test/java/` — JUnit 5 tests against the public Java API
- `src/bench/java/` — throughput baseline

## Build & test

```bash
./gradlew test                 # fetches upstream simdjson if needed, builds native lib, runs tests
./gradlew bench                # ./gradlew bench -Pfile=... -Pn=2000
./scripts/update-native.sh     # bump to the latest simdjson tag, rebuild, run tests
./scripts/update-native.sh v5.4.1   # or pin a specific tag / branch / commit
```

`update-native.sh` checks out the requested upstream ref, rewrites the
`simdjsonRev` / `simdjsonVersion` pins in `build.gradle.kts`, rebuilds the
native library and runs the tests. The build fails fast if `vendor/simdjson`'s
`SIMDJSON_VERSION` does not match the pinned `simdjsonVersion`.

Gradle wrapper and Maven repositories are pointed at Tencent mirrors
(`mirrors.cloud.tencent.com`). The native library is written to
`build/native/libsimdjson_ffi.{dylib,so}`; override at runtime with
`-Dsimdjson.ffm.library=/path/to/lib` or `SIMDJSON_FFM_LIBRARY`. On JDK 24+ pass
`--enable-native-access=ALL-UNNAMED` (or the module name).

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

## Versions

- `SimdJson.version()` — upstream simdjson version (`SIMDJSON_VERSION`)
- `SimdJson.ffiVersion()` — this binding's version (`SJ_FFI_VERSION` in `native/simdjson_ffi.h`)
- `build.gradle.kts` pins the upstream commit (`simdjsonRev`) and version
  (`simdjsonVersion`) used to build `build/native/libsimdjson_ffi.*`

## Design notes

- Input is copied once into an arena buffer with `simdjson::SIMDJSON_PADDING`
  zeroed bytes, then parsed in place with `padded_string_view` (no second copy).
- Values are opaque native handles owned by the document; no per-value `free`
  and no JNI reference bookkeeping.
- Error codes are normalized to a small stable enum in `simdjson_ffi.h` so
  Java does not depend on upstream enum ordering.
- The Kotlin internal bridge emits typed `MethodHandle.invokeExact` calls (no
  boxing via `invokeWithArguments`), keeping the FFM call sites on the fast
  path.
