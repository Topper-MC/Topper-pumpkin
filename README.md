# Topper Pumpkin

Topper leaderboards for [Pumpkin](https://pumpkinmc.org/), written in Java and compiled to a WebAssembly component.

## About

This is a proof of concept showing that Pumpkin plugins do not have to be written in Rust. It ports Topper's leaderboard template to Pumpkin's Java SDK and packages it as a WASM component.

This is not a maintained leaderboard plugin. Value providers are currently limited to vanilla custom statistics, and offline players fall back to their UUID as a display name. The SQLite WASI experiment is documented in [`docs/sqlite-wasi.md`](docs/sqlite-wasi.md).

## Build

Prerequisites: JDK 17+, Gradle, and a Rust toolchain (`cargo`). The build downloads and compiles the pinned [`wit-bindgen-java` fork](https://github.com/HSGamer/wit-bindgen-java) from source.

```sh
gradle build
# -> build/topper-pumpkin.wasm
```

## Install

Copy `build/topper-pumpkin.wasm` into the Pumpkin server's `plugins/` directory.

Use the latest Pumpkin stable release.

Approve the `fs.read.data` and `fs.write.data` permissions in `pumpkin.toml` (`allowed_permissions`) or in the plugin override.

## Configuration

On first load the plugin writes `plugins/data/topper/config.json`. Edit it and run `/topper reload`.

```json
{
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

- Data is stored per holder in `plugins/data/topper/top/<holder>.json`.
- Player names are stored in `plugins/data/topper/names.json`.
- Messages are stored in `plugins/data/topper/messages.json` (`prefix`, `success`, `number-required`, `illegal-from-to-index`, `top-empty`, `top-holder-not-found`).
- `task` timings are in ticks (20 ticks = 1 second).
- `holders.<name>.<option>` configures a holder. `type` can be `statistic` (default) or `placeholder`.
- `statistic`: any Pumpkin custom statistic (e.g. `deaths`, `mob_kills`, `player_kills`, `play_time`, `walk_one_cm`).
- `placeholder`: a [PumpkinPIE](https://github.com/Rennex07/PumpkinPIE) placeholder (e.g. `%player_ping%`, with or without `%`), resolved for the holder's player.
- Other holder options: `default-value`, `default-value-display`, `null-name`, `null-uuid`, `null-value`, `show-errors`, `reset-on-error`, `reverse`.
- `line`: display line template with `{index}`, `{key}`, `{name}`, `{value}` and `{value_<formatQuery>}`. Supports `&` legacy color codes. Default: `&7[&b{index}&7] &b{name} &7- &b{value}`.

## Placeholders

With [PumpkinPIE](https://github.com/Rennex07/PumpkinPIE) installed, Topper registers the `topper` namespace and answers queries as `%topper_<holder>:<query>%`, with `:` replacing `;` from the normal query format:

- `%topper_<holder>:value%`, `%topper_<holder>:value_raw%`, `%topper_<holder>:name%`, `%topper_<holder>:key%` — the player in the placeholder viewer
- `%topper_<holder>:top_value:<position>%`, `%topper_<holder>:top_value_raw:<position>%`, `%topper_<holder>:top_name:<position>%`, `%topper_<holder>:top_key:<position>%` — the entry at the position
- `%topper_<holder>:top_value:<position>:<format>%` — formatted top value
- `%topper_<holder>:top_rank%`, `%topper_<holder>:top_size%`

## Commands

- `/gettop <holder>` — show the top 10 entries.
- `/gettop <holder> <to_index>` — show entries from 1 to `<to_index>`.
- `/gettop <holder> <from_index> <to_index>` — show entries in the index range.
- `/reloadtop` — reload `config.json` and rebuild holders.

Permissions: `topper:top` and `topper:reload` (default op).
