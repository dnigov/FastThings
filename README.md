# Fast Things

Independent brewing, smelting and hopper speed multipliers for **Paper 1.21.4+**, using Java 21.
`1` means vanilla, `10` means ten times faster; decimals and slower speeds work (`2.5`, `0.5`).

## Install and commands

Build with `./gradlew build` (Java 21), put `build/libs/FastThings-1.0.0.jar` in `plugins/`, then restart.
No database, services or secrets are needed. GitHub Actions runs the **Build** workflow and uploads the jar.

All commands require `fastthings.admin` (default: op). `/ft` is an alias; commands have tab completion.

| Command | What it does |
| --- | --- |
| `/fastthings set <brewing\|smelting\|hopper> <speed>` | Save to config.yml and apply without restarting |
| `/fastthings info` | Show all three speeds and the fuel option |
| `/fastthings reload` | Read config.yml; invalid values leave the current settings unchanged |

Examples: `/ft set brewing 10x`, `/ft set smelting 2.5`, `/ft set hopper 16`.
The allowed range is **0.1–100**; zero, negatives, infinity, NaN and out-of-range inputs are rejected.
An invalid config at startup disables the plugin with an error rather than silently choosing another speed.

## Config

```yaml
speeds:
  brewing: 1.0
  smelting: 1.0
  hopper: 1.0
scale-fuel-with-smelting: true
```

Brewing stands use the brewing multiplier. Furnaces, blast furnaces and smokers use the smelting multiplier.
Each recipe scales from **its own cook time**, including custom/datapack recipes: a 200-tick furnace
recipe becomes 20 ticks at 10x; a 100-tick blast/smoker recipe becomes 10 ticks. Durations round up to
whole ticks, with a one-tick minimum, so very short recipes cannot reach arbitrary speeds.

With `scale-fuel-with-smelting: true`, new fuel durations track the **rounded recipe duration**,
so one coal still cooks eight standard items at a stable speed, including speeds such as 3x or 99x.
Custom recipes keep their vanilla fuel-to-cook-time ratio, subject to one-tick fuel rounding.
Fuel still burns while a result is blocked, as in vanilla. Set the option to `false` to keep vanilla
fuel durations and make faster smelting more fuel-efficient.

**Live changes:** new brew/cook cycles and newly consumed fuel use the new values. An already-running
brew, cook, fuel burn or hopper cooldown finishes with its previous timing; changing speed mid-fuel
can temporarily change fuel efficiency. No progress or inventory is reset.

## Hoppers

Vanilla is one item every eight ticks. At up to 8x, shorter cooldowns do the work; fractional
cooldowns alternate between adjacent tick counts. Above 8x, transfers happen each tick and extra
items move in batches, alternating batch sizes for fractional rates (10x averages 1.25 items/tick).
The setting assumes vanilla hopper amount/transfer values; do not combine it with changed Spigot
hopper rates or another speed plugin.

Bulk transfers use main-thread debit/credit with stack and inventory limits. The native movement
event is left unchanged; additional bulk movements fire cancellable `InventoryMoveItemEvent`s too.
Redstone-disabled hoppers stay disabled. Full targets do not consume items. Nothing force-loads chunks.

Bulk movement supports chests/double chests, barrels, shulker boxes, hoppers, dispensers and droppers.
Furnace/smoker/blast and brewing inventories only bulk-extend matching stacks in permitted slots
already accepted by vanilla; throughput there can be lower when each native item is consumed before
the extra transfer. Unknown special-sided inventories (for example crafters) retain native amounts,
with shortened cooldowns only. Minecart-initiated transfers are unchanged. Dropped-item pickup is not
a supported speed target; shared cooldown changes can also affect pickups while a block hopper
is transferring. A block hopper interacting with a minecart keeps native item amounts.

## Compatibility and testing

**Requires Paper:** the public hopper-cooldown methods used here are absent from Paper 1.20.1;
this plugin intentionally declares 1.21.4 instead of using reflection or server internals.
Later Paper versions are intended to work where these public methods remain available, but are not
claimed as tested. No Spigot, Purpur or Folia support is claimed. Folia's region scheduler is not used.

Tests run on **Paper 1.21.4 build 232 / Temurin Java 21**, with a separate server-side fixture measuring
real block ticks (not simulated Bukkit ticks). Unit tests exercise the pure settings/timing module.
The fixture stays outside this feature PR. Full logs and the built jar accompany the hand-back.
No graphical Minecraft client, large-SMP load benchmark or third-party plugin matrix was run.

The implementation is deliberately small: `SpeedSettings` owns validation and timing math;
`ProcessListener` adapts brew/cook/fuel events; `HopperListener` adapts native movement routes;
`FastThings` loads config and handles commands. No NMS, per-world settings or extra block types.
