# Topper Pumpkin

Topper leaderboards for [Pumpkin](https://pumpkinmc.org/), compiled with TeaVM to a WebAssembly component.

## Why this exists

This repo is an experiment: can a PumpkinMC plugin be written in Java and compiled all the way to a WASM component? TeaVM and the Wasm GC proposal make this possible — GC-based languages like Java can now be compiled to WebAssembly and run both in the browser and as plugins inside native projects. I wanted to see how far that approach can go with Pumpkin's Java SDK, where it breaks, and what workarounds it needs.

It also exists because I dislike the trend of "rustifying" plugins. By that I mean treating Rust as the assumed language for plugins: documenting and supporting only Rust, providing only Rust tooling/macros, or expecting existing Java/other-language code to be rewritten in Rust just because the server itself is written in Rust. Lately projects also get "rustified" with AI assistance purely for high performance and low memory usage; the drawback is that we alienate ourselves from a language we don't truly understand yet and end up unable to change our own code without leaning on AI. In the end, a plugin is just a WASM component running inside an engine, and the component model is language-agnostic. Plugin authors should not be forced into Rust just to target Pumpkin; Java (and existing code like Topper core) should remain usable.

This is a proof of concept, not a maintained leaderboard plugin, and it records the rough edges I hit. TeaVM lacks `java.time`, has limited reflection and an in-memory-only `java.io`; its `wasm-gc` regex path traps (Topper's `SnapshotDisplayLine` was changed to avoid regex), and some concurrency primitives had to be replaced with single-threaded equivalents in Topper core. `wit-bindgen-java` also does not drop borrowed export resources, so the plugin releases the borrowed event handle manually. Pumpkin has no WIT interfaces for files or file formats yet — hence the custom WASI WIT/bindings/componentize steps in the build, and in-plugin JSON (`config.json`) via `minimal-json` (a reflection-free JSON library that works under TeaVM; see `docs/json-libraries-teavm.md`), with storage selectable between properties and JSON, value providers limited to vanilla custom statistics and offline names falling back to UUIDs. I'll revisit this once PumpkinMC is stable and exposes proper WIT interfaces for files and file formats to build data and config files, at which point those workarounds should disappear.

## Layout

- `src/main/java/me/hsgamer/topper/pumpkin/TopperPlugin.java` — plugin entrypoint: Topper template wiring, `/topper` command, player join event, task scheduling, pumpkin-statistic value providers.
- `src/main/java/me/hsgamer/topper/pumpkin/config/PumpkinConfig.java` — `config.json` loading, holders, task settings and `storage-type`.
- `src/main/java/me/hsgamer/topper/pumpkin/storage/PumpkinFlatDataStorage.java` — properties-format `DataStorage` backed by the host's WASI `data` preopen.
- `src/main/java/me/hsgamer/topper/pumpkin/storage/PumpkinJsonFlatDataStorage.java` — JSON-format `DataStorage` backed by the host's WASI `data` preopen.
- `src/main/java/me/hsgamer/topper/pumpkin/template/PumpkinTopDisplayLine.java` — `SnapshotDisplayLine` implementation for the configurable display-line template.
- `src/main/java/me/hsgamer/topper/pumpkin/wasi/HostFiles.java` — WASI file read/write.
- `src/main/java/me/hsgamer/topper/pumpkin/util/FlatProperties.java` — UTF-8 `key=value` codec.

No WIT files are checked in. `build.gradle.kts` extracts the SDK WIT snapshot from `pumpkin-api-java` into `build/generated/pumpkin-wit`, downloads the pinned WASI WIT deps (`filesystem.wit`, `clocks.wit` from wasmtime `v51.0.2`) into `build/wasi-wit/deps`, adds the `wasi:filesystem` imports, generates Java bindings, and componentizes the result.

## Build

Prerequisites: JDK 17+, Gradle, and network access for Maven Central/GitHub (Topper `4.24.1` is resolved from Maven Central; once published):

```sh
gradle build
# -> build/topper-pumpkin.wasm
```

No external tools need to be installed manually: the Pumpkin Gradle plugin downloads `wit-bindgen-java`, TeaVM comes from Maven Central, and the WASI WIT deps are fetched by `prepareWasiWit`.

Copy `build/topper-pumpkin.wasm` into the Pumpkin server's `plugins/` directory. Use Pumpkin **canary** (API 0.2.0 components need component-model async-stackful support; stable 0.3.0 fails to parse them).

The plugin requests `fs.read.data` and `fs.write.data`; approve them in `pumpkin.toml` (`allowed_permissions`) or a plugin override.

## Configuration

On first load the plugin writes `plugins/data/topper/config.json`. Edit and run `/topper reload` from console.

```json
{
  "storage-type": "properties",
  "task": {
    "update": {
      "delay": 1,
      "set-delay": 1,
      "entry-per-tick": 10,
      "max-skips": 1
    },
    "save": {
      "delay": 20,
      "entry-per-tick": 10
    }
  },
  "holders": {
    "deaths": {
      "type": "statistic",
      "statistic": "deaths",
      "reverse": false
    },
    "mob_kills": {
      "type": "statistic",
      "statistic": "mob_kills",
      "reverse": false
    },
    "jump": {
      "type": "statistic",
      "statistic": "jump",
      "reverse": false
    }
  }
}
```

- `storage-type`: `properties` (default; `<holder>.properties`) or `json` (`<holder>.json`).
- `task` timings are in ticks (20 ticks = 1 second).
- `holders.<name>.<option>` configures a holder; `type: statistic` is currently the only value provider.
- `statistic`: any Pumpkin custom statistic (e.g. `deaths`, `mob_kills`, `player_kills`, `play_time`, `walk_one_cm`).
- Other holder options supported by `NumberTopHolder.MapSettings`: `default-value`, `default-value-display`, `null-name`, `null-uuid`, `null-value`, `show-errors`, `reset-on-error`, `reverse`.
- `line`: display line template with `{index}`, `{key}`, `{name}`, `{value}` and `{value_<formatQuery>}`. Supports `&` legacy color codes. Default: `&7[&b{index}&7] &b{name} &7- &b{value}`.
- Messages use the `&7[&bTopper&7] &r` prefix and `&` color codes (`&a` success, `&c` errors), matching the Topper style.

## Commands

- `/topper` — list configured holders.
- `/topper <holder> [count]` — show the top entries (count 1..50, default 10).
- `/topper reload` — reload `config.json` and rebuild holders.

Permission node: `topper:command.topper` (default allow).
