# JSON libraries for TeaVM (Wasm GC) — evaluation report

This report checks which Java JSON libraries can be used in this plugin, which is
compiled with TeaVM `0.17.0` (`wasm-gc`) and packaged as a Pumpkin WASM component.
All candidates were tested both at TeaVM compile/dependency-analysis time and, for
the ones that compiled, in a real Pumpkin server.

Environment:

- TeaVM `0.17.0`, Wasm GC backend
- Pumpkin `0.3.0+26.4.1-26.70` on Linux x64
- Project built from a scratch copy with `gradle compileTeaVmWasm` and
  `gradle assemblePluginWasi`; the repository itself was not modified
- Each library was driven from `TopperPlugin.onLoad` through a probe that parsed a
  small JSON object (`string`, `int`, array), verified values, serialized it back,
  and logged `JSONPROBE OK` through the plugin logging WIT import

## Result summary

| Library (Maven coordinate) | TeaVM compile | Real Pumpkin server | Verdict |
|---|---|---|---|
| `org.json:json:20240303` | PASS | PASS | Works |
| `com.eclipsesource.minimal-json:minimal-json:0.9.5` | PASS | PASS | Works |
| `com.grack:nanojson:1.9` | PASS | PASS | Works |
| `com.googlecode.json-simple:json-simple:1.1.1` | PASS | PASS | Works |
| `org.sharegov:mjson:1.4.2` | PASS | PASS | Works |
| `org.codehaus.jettison:jettison:1.5.4` | PASS | PASS | Works |
| `com.squareup.moshi:moshi:1.15.2` (streaming / manual `JsonAdapter`) | PASS | **FAIL** | Runtime trap in okio |
| `com.squareup.moshi:moshi:1.15.2` (`Moshi` / `Moshi.Builder`) | FAIL (8 severe) | — | Compile fails |
| `com.squareup.moshi:moshi:1.12.0` (`Moshi` / `Moshi.Builder`) | FAIL (5 severe) | — | Compile fails |
| `com.google.code.gson:gson:2.11.0` | FAIL (49 severe) | — | Compile fails |
| `com.fasterxml.jackson.core:jackson-databind:2.18.2` | FAIL (78 severe) | — | Compile fails |
| `com.alibaba.fastjson2:fastjson2:2.0.57` | FAIL (222 severe) | — | Compile fails |
| `net.minidev:json-smart:2.5.2` | FAIL (2 severe) | — | Compile fails |
| `jakarta.json:jakarta.json-api:2.1.3` + `org.eclipse.parsson:parsson:1.1.7` | FAIL (8 severe) | — | Compile fails |
| `io.avaje:avaje-jsonb:3.17` | FAIL (57 severe) | — | Compile fails |
| `io.avaje:avaje-json-core:3.17` | FAIL (7 severe) | — | Compile fails |
| `com.dslplatform:dsl-json:1.10.0` | FAIL (95 severe) | — | Compile fails |
| `com.bigcloud.djomo:djomo:0.9.2` | FAIL (52 severe) | — | Compile fails |

“Severe” counts are TeaVM `ProblemProvider` errors reported by the TeaVM tooling
after dependency analysis (the Pumpkin Gradle plugin only prints a generic
“failed with severe problems” message, so the count was collected separately).

## Working libraries

These passed both TeaVM compilation (zero severe problems) and execution inside the
real Pumpkin server:

- **`minimal-json` (`0.9.5`)** — tiny, no dependencies, clean tree API
  (`Json.parse(...)`, `JsonObject`, `JsonArray`). Recommended for parsing and
  writing map/tree-shaped config or data.
- **`org.json` (`20240303`)** — familiar `JSONObject` / `JSONArray` API. Use the
  map/tree parsing and serialization methods only; avoid reflective bean
  constructors such as `new JSONObject(bean)`.
- **`nanojson` (`1.9`)** — tiny parser/writer, tree API.
- **`json-simple` (`1.1.1`)** — old but works with map/list APIs.
- **`mjson` (`1.4.2`)** — fluent tree API.
- **`jettison` (`1.5.4`)** — map-based `JSONObject` / `JSONArray` API.

The probe used for these libraries required no annotation processor, no reflection,
no `java.time`, no `ServiceLoader`, and no file I/O. They are suitable for the
configuration/leaderboard storage use cases this plugin needs when Pumpkin exposes
file-format WIT interfaces.

## Failing libraries and why

### Gson, Jackson, fastjson2

These are reflection-first libraries and fail TeaVM dependency analysis on missing
JDK reflection/runtime methods, for example:

- `Gson 2.11.0`: `Class.getGenericSuperclass`, `Class.getGenericInterfaces`,
  `Class.isAnonymousClass`, `Class.getEnclosingMethod`, plus `VarHandle`,
  `Thread.isVirtual`, `ServiceLoader.findFirst`, etc.
- `Jackson 2.18.2`: reflection, `MethodHandles`, `VarHandle`, `UUID` and other
  JDK methods not emulated by TeaVM.
- `fastjson2 2.0.57`: massive reflection / `MethodType` / `ClassLoader` usage
  (222 severe problems).

### json-smart

Fails on `net.minidev.asm.DynamicClassLoader.loadClass` and `defineClass` — it
generates classes at runtime with ASM and requires a real class loader.

### Jakarta JSON-P / Parsson

`Json.createReader` / provider lookup pulls in unsupported runtime classes:
`VarHandle`, `ConcurrentLinkedQueue` atomic operations, `MethodHandles.lookup`,
and `SecurityManager.checkPackageAccess` (8 severe problems).

### avaje-jsonb / avaje-json-core

Although `avaje-jsonb` generates adapters via annotation processing, its runtime
core still fails on TeaVM:

- `avaje-json-core` streaming (`JsonStream`) fails with 7 severe problems:
  `MethodHandles.byteArrayViewVarHandle` / `VarHandle` access in `JGenerator`'s
  UTF-8/byte handling, plus JDK 21+ multi-release `ThreadFunctions`
  (`Thread.threadId`, `Thread.isVirtual`, etc.).
- Full `avaje-jsonb` adds 57 severe problems (ThreadLocal pool, `ServiceLoader`,
  default `Date`/`UUID`/`Calendar`/`TimeZone` adapters and their JDK calls).

### DSL-JSON

`com.dslplatform:dsl-json:1.10.0` compiles Java objects/annotations, but TeaVM
reported 95 severe problems from the core `DslJson` runtime (`MethodHandles`,
`VarHandle`, `ClassLoader`, `java.awt.Point`, `UUID`, etc.).
The separate annotation processor `dsl-json-processor:1.10.0` also refused to run
with “Mono is required to run DSL compiler” in this environment. Not usable.

### Moshi

Two separate problems:

1. **Full `Moshi` / `Moshi.Builder` fails compile.**
   - `1.15.2`: `Class.isRecord`, `Class.getRecordComponents`,
     `java.lang.invoke.MethodType.methodType` (record/multi-release paths).
   - `1.12.0`: `Class.isAnonymousClass`, `Class.getGenericInterfaces`.
2. **Streaming API / manual `JsonAdapter` compiles but fails at runtime.**
   `JsonReader` / `JsonWriter` with `okio.Buffer` and a hand-written
   `JsonAdapter` passed TeaVM dependency analysis, but the real Pumpkin server
   trapped while executing `okio.Buffer.writeUtf8`. An okio-only probe reproduced
   the same crash, so the failure is in okio/TeaVM Wasm GC runtime behavior, not
   in Moshi itself.

### djomo

`com.bigcloud.djomo:djomo:0.9.2` fails TeaVM dependency analysis with 52 severe
problems (`MethodHandles.lookup`, `Lookup.unreflectConstructor`,
`Class.arrayType`, `Class.isRecord`, `Method.trySetAccessible`, etc.) due to its
model/bean reflection support.

## Candidates not tested or not applicable

- **`teavm-flavour-json:0.2.1`** — TeaVM Flavour is archived (last release 2019);
  this module is built on TeaVM JSO and native JavaScript `JSON`, so it targets
  the JS backend/browser, not a WASI component. Not applicable.
- **`teavm-io` (ihromant)** — Java-to-JS / JS-to-Java converters using JSO; JS
  backend only, not Wasm GC/WASI.
- **`kotlinx.serialization`** — the known reflection-free compile-time binding
  solution that works with TeaVM (TeaVM classlib contains `KotlinHacks`, and the
  related TeaVM issue #996 was resolved in `0.12.0-dev-2`). It requires adding a
  Kotlin toolchain to this Java project, so it was not runtime-tested here.
- **`purejson:1.1`** — requires Java 21 and has a runtime-reflection fallback
  path; not tested (project targets Java 17). Its underlying parser is
  `minimal-json`, which passes.
- **`Nate2018/teavm-gson`** — repository contains only a README/LICENSE; no
  implementation.
- **Other reflection-based libraries not individually compiled**:
  Genson, Flexjson, json-io, Yasson/JSON-B, Johnzon, fastjson 1.x, jsoniter.
  They rely on the same reflection/Unsafe/`MethodHandles` mechanisms that caused
  Gson, Jackson, fastjson2, json-smart and avaje-jsonb to fail.

## Recommendation

For this Java plugin, use one of the tested tree/stream libraries:

- **`nanojson:1.9`/`1.10`** — currently used by this repo (tiny, reflection-free,
  no dependencies, maintained).
- **`org.json:json`** — actively maintained alternative with a different API
  style.
- **`minimal-json:0.9.5`** — works and is tiny, but its last release was 2017;
  avoid for new code unless small size matters more than maintenance.
- Avoid **Gson**, **Jackson**, **Moshi**, **avaje-jsonb**, **DSL-JSON**,
  **fastjson2**, **json-smart**, **Parsson/Jakarta JSON**, and **djomo** in the
  current TeaVM Wasm GC setup.

For typed POJO binding without reflection in Java, none of the tested libraries
worked. Either write a small manual codec on top of the tree API, or move to
Kotlin with `kotlinx.serialization` (not verified in this server setup).

## Test limitations

- The runtime probe exercised string parsing/serialization of a small object with
  a string, number, and array — it did not exercise file I/O, `java.time`, record
  binding, or all library features.
- TeaVM compilation used the plugin's `wasm-gc` target and the project’s real
  source path (probe invoked from `TopperPlugin.onLoad`), so reachable code was
  analyzed by TeaVM.
- Results were obtained on Pumpkin `0.3.0+26.4.1-26.70`; canary builds or newer
  wasm-gc components may change TeaVM/host behavior.
- The test server config and original plugin were restored after testing; probe
  outputs were kept only outside the repository under `/tmp/tp-results` and
  `/tmp/tp-runtime-results`.
