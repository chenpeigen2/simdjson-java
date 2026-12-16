# simdjson-ffm

Java Foreign Function &amp; Memory (FFM) binding to the upstream C++
[simdjson](https://github.com/simdjson/simdjson) library, used as a native
baseline. No JNI, no code generation: Java calls a small `extern "C"` wrapper
around simdjson's DOM, On-Demand and utility APIs directly through
`java.lang.foreign`.

- **Public API: Java** (`src/main/java/org/simdjson/ffm/`), Gson-style tree API
- **Internal implementation: Kotlin** (`src/main/kotlin/org/simdjson/ffm/internal/NativeBridge.kt`)
- **Native layer: C++17** (`native/simdjson_ffi.h`, `native/simdjson_ffi.cpp`)

Requires JDK 22+ (tested on JDK 25) and a C++17 compiler (`clang++`).

## Public API (Gson-style)

```java
import org.simdjson.ffm.*;

// Unified static entry point (DOM, Gson-style)
JsonElement element = SimdJson.parseString(json);
// or Gson-style parser class (identical, all static)
JsonElement same = JsonParser.parseString(json);
JsonObject root = element.getAsJsonObject();

long id = root.get("id").getAsLong();
String name = root.get("user").getAsJsonObject().get("name").getAsString();
JsonArray tags = root.get("tags").getAsJsonArray();
for (JsonElement tag : tags) {
    System.out.println(tag.getAsString());
}
String compact = root.toString();          // minified JSON
String pretty = root.toPrettyString(2);    // pretty JSON
```

- All entry points are **static**:
  - `SimdJson`: dual-mode facade - DOM (`parseString`, `parseStringStrictNumbers`,
    `parseReader`, `parse(byte[])`, `parse(byte[], offset, length)`,
    `parseFile`, `parseMany(...)`) and On-Demand (`parseOnDemand(String)`,
    `parseOnDemand(byte[])`, `parseOnDemand(byte[], offset, length)`,
    `parseOnDemandCopy(byte[])`), plus utilities below.
  - `JsonParser` (static): `parseString`, `parseStringStrictNumbers`,
    `parseReader`, `parse(byte[])`, `parse(byte[], offset, length)`,
    `parseFile(Path)`, `parseMany(...)` (simdjson DOM stream).
  - `OnDemandParser` (static): `parse(String)`, `parse(byte[])`,
    `parse(byte[], offset, length)`, `parseCopy(byte[])`.
- `JsonElement`: `isJsonObject/Array/Primitive/Null`, `getAsJsonObject/Array/Primitive`,
  `getAsString/Boolean/Number/Int/Long/Float/Double/Short/Byte/BigDecimal/BigInteger`,
  `atPointer(String)`, `atPath(String)`, `atPathWithWildcard(String)`,
  `toString()`, `toPrettyString(int)`.
- `JsonObject`: `get`, `has`, `size`, `keySet`, `entrySet`, `asMap`.
- `JsonArray`: `get(int)`, `size`, `iterator()`, `asList()`.
- `JsonPrimitive`: `isString/isBoolean/isNumber`, numeric/boolean/string coercions.
- `JsonNull`: Gson-style unsupported conversions.
- `JsonValueType` (`NULL`, `BOOLEAN`, `INT64`, `UINT64`, `DOUBLE`, `STRING`,
  `ARRAY`, `OBJECT`, `BIGINT`) and `JsonError` (all simdjson error codes with
  `message()` / `isFatal()`); errors surface as `JsonSyntaxException` (extends
  `JsonParseException`).
- `SimdJson`: `version()`, `ffiVersion()`, `padding()`, `validateUtf8(...)`,
  `minify(...)`, `load(Path)`, `availableImplementations()`,
  `activeImplementation()`, `useImplementation(name)`, `errorMessage(code)`.

### On-Demand API (single-pass, lazy)

```java
try (OnDemandDocument document = SimdJson.parseOnDemand(json)) {
    OnDemandObject object = document.root().getAsObject();
    long id = object.get("id").getAsLong();
    OnDemandArray tags = object.get("tags").getAsArray();
    for (OnDemandValue tag : tags) {
        System.out.println(tag.getAsString());
    }
    System.out.println(object.get("user").getAsObject().get("name").rawJson());
}
```

- `OnDemandParser` (all static): `parse(byte[])`, `parse(byte[], offset, length)`,
  `parse(String)`, `parseCopy(byte[])`. `SimdJson.parseOnDemand*` delegates here.
- `OnDemandDocument`: `root()`, `documentValue()`, `close()`.
- `OnDemandValue`: `type`, `isNull`, `getAsString/Long/UnsignedLong/Double/Boolean`,
  `getAsBigInteger`, `rawJson`, `rawJsonToken`, `getAsObject`, `getAsArray`,
  `atPointer`.
- `OnDemandObject`: `get` (ordered), `getUnordered`, `size`, `iterator()` over
  `OnDemandField` (`getKey`, `getValue`).
- `OnDemandArray`: `size`, `get(index)`, `iterator()`.

On-Demand values are consumed once and containers are forward-only: do not mix
random access with iteration on the same container.

## Native C ABI

`native/simdjson_ffi.h` exposes versioned (`SJ_FFI_VERSION`), stable error
codes and functions for:

- meta/version/errors/implementations, `sj_validate_utf8`, `sj_minify`
- DOM: `sj_parse`, `sj_parse_copy`, `sj_load`, `sj_parse_many` stream,
  `sj_doc_*`, `sj_val_*` (type, size, field iteration, get/at, string, int64,
  uint64, double, bool, bigint, pointer/path/wildcard, JSON serialization)
- On-Demand: `sj_ondemand_*`, `sj_oval_*`, `sj_oobj_*`, `sj_oarr_*`,
  `sj_oiter_*` (parse, type, scalar getters, raw JSON, object/array
  navigation, field lookup ordered/unordered, iteration)

## Build & test

```bash
./gradlew test                 # builds native lib, runs JUnit 5 tests (63 tests)
./gradlew javadoc              # generates HTML API docs in build/docs/javadoc
./gradlew javadocJar           # packages the API docs as a jar
./gradlew generateDataset      # writes build/dataset/bench.json (10,000 records)
./gradlew bench                # dataset + parse comparison (Gson/fastjson2/Jackson)
./gradlew bench -Pn=300        # iterations per library
./gradlew bench -Pfile=vendor/simdjson/jsonexamples/twitter.json
./scripts/update-native.sh     # bump to the latest simdjson tag, rebuild, test
./scripts/update-native.sh v5.4.1   # or pin a specific tag / branch / commit
```

Every public class and method is documented with Javadoc (class overview,
`@param`, `@return`, `@throws`), and `./gradlew javadoc` writes the HTML usage
reference to `build/docs/javadoc/index.html` (a committed copy lives in
`doc/index.html`).

Gradle wrapper and Maven repositories point at Tencent mirrors
(`mirrors.cloud.tencent.com`). The native library is written to
`build/native/libsimdjson_ffi.{dylib,so}` and can be overridden with
`-Dsimdjson.ffm.library=/path/to/lib` or `SIMDJSON_FFM_LIBRARY`. On JDK 24+
pass `--enable-native-access=ALL-UNNAMED` (or the module name).

`update-native.sh` checks out the requested upstream ref, rewrites the
`simdjsonRev` / `simdjsonVersion` pins in `build.gradle.kts`, rebuilds the
native library and runs the tests. The build fails fast if `vendor/simdjson`'s
`SIMDJSON_VERSION` does not match the pinned `simdjsonVersion`.

## Benchmark

`scripts/generate_dataset.py` deterministically generates a synthetic JSON array
(default: 10,000 records, 2,929,086 bytes, seed 42; `-Precords=N` scales it).
Each record contains strings (including escaped `\n`, `\"` and `\uXXXX`
sequences), booleans, integers, doubles, arrays and a nested `profile` object:

```json
{"id":0,"name":"user_0","email":"user_0@example.com","active":true,"verified":true,
 "score":42.1234,"balance":123456789,"tags":["java","json","api"],
 "scores":[1,2,3,4,5],
 "profile":{"city":"Berlin","country":"DE","visits":123,"bio":"quick engineer ..."}}
```

`./gradlew bench` generates the dataset (`generateDataset`, output
`build/dataset/bench.json`) and runs `Benchmark`
(`src/test/java/org/simdjson/ffm/Benchmark.java`) with two workloads over the
same input:

1. **Parse only**: build each library's tree representation (`SimdJson.parse`,
   Gson `JsonParser.parseString`, fastjson2 `JSON.parse`, Jackson
   `ObjectMapper.readTree`).
2. **Parse + full traversal**: parse the tree, then aggregate `active`,
   `balance`, `tags` size and `profile.visits` across every record. This table
   also includes `simdjson-ffm (On-Demand)`, which performs the same aggregation
   as a single-pass lazy scan using ordered field lookups without building a
   tree. Every traversal implementation must produce the same checksum
   (verified by the benchmark).

Gson, fastjson2 and Jackson are declared as `testImplementation` dependencies;
the benchmark is not part of the published API. Input is pre-decoded to a Java
`String` once for the JVM libraries, while `simdjson-ffm` receives the UTF-8
`byte[]` directly. Each library runs a warmup then the timed loop. Options:
`-Pn=<iterations>` (default 100), `-Precords=<records>` (default 10000),
`-Pfile=<path>` to benchmark another JSON file such as
`vendor/simdjson/jsonexamples/twitter.json`.

Measured on Apple M1, macOS arm64, Temurin JDK 25.0.5.1; simdjson 5.4.1 /
simdjson-ffm 0.1.1; Gson 2.13.2; fastjson2 2.0.66; Jackson 2.22.4.

Synthetic dataset (10,000 records, 2,929,086 bytes, 100 iterations):

**Parse only**

| Library | Version | Throughput (ops/s) | Throughput (MB/s) |
|---|---|---:|---:|
| simdjson-ffm (DOM) | ffi 0.1.1 | 212.0 | 592.1 |
| fastjson2 | 2.0.66 | 111.7 | 312.0 |
| Jackson | 2.22.4 | 59.7 | 166.8 |
| Gson | 2.13.2 | 46.2 | 129.0 |

**Parse + full traversal**

| Library | Version | Throughput (ops/s) | Throughput (MB/s) |
|---|---|---:|---:|
| fastjson2 | 2.0.66 | 106.0 | 296.1 |
| simdjson-ffm (On-Demand) | ffi 0.1.1 | 101.2 | 282.7 |
| simdjson-ffm (DOM) | ffi 0.1.1 | 86.9 | 242.8 |
| Jackson | 2.22.4 | 58.5 | 163.5 |
| Gson | 2.13.2 | 42.2 | 117.9 |

Scaling check with 50,000 records (14,778,543 bytes, 20 iterations), parse only:

| Library | Version | Throughput (ops/s) | Throughput (MB/s) |
|---|---|---:|---:|
| simdjson-ffm (DOM) | ffi 0.1.1 | 32.8 | 463.0 |
| fastjson2 | 2.0.66 | 20.6 | 290.5 |
| Jackson | 2.22.4 | 12.4 | 175.2 |
| Gson | 2.13.2 | 7.6 | 106.6 |

Throughput numbers are parse/traversal only and vary by machine and run; rerun
`./gradlew bench` on your hardware for comparable figures. The synthetic
dataset exercises simdjson's escaped-string path more than `twitter.json`,
which explains the smaller relative gap there.

## Versions

- `SimdJson.version()` - upstream simdjson version (`SIMDJSON_VERSION`, 5.4.1)
- `SimdJson.ffiVersion()` - binding version (`SJ_FFI_VERSION`, 0.1.1)
- `build.gradle.kts` pins `simdjsonRev` and `simdjsonVersion`

## Layout

- `native/simdjson_ffi.h` - C ABI (types, full error table, functions)
- `native/simdjson_ffi.cpp` - wrapper over simdjson DOM/On-Demand/utilities
- `vendor/simdjson/` - pinned upstream checkout (fetched on demand, not committed)
- `src/main/java/org/simdjson/ffm/` - public Java API (Gson-style + On-Demand)
- `src/main/kotlin/org/simdjson/ffm/internal/` - FFM downcalls
- `src/test/java/` - JUnit 5 tests against the public Java API and
  `org.simdjson.ffm.Benchmark` (comparison against Gson/fastjson2/Jackson,
  dependencies scoped as `testImplementation`)
- `scripts/update-native.sh` - upstream update script
- `scripts/generate_dataset.py` - deterministic synthetic benchmark dataset generator
