# Dust

[日本語](README.ja.md)

Dust is a server-side optimization project for small Minecraft: Java Edition servers. Its first test case is a group of five players on a Raspberry Pi 4 with 8 GiB of RAM. Can one player explore new terrain without interrupting the other four at their base?

**Fabric server preview.** Try the [dedicated server preview for Minecraft 26.4.1](docs/fabric.md) with Fabric API and Java 25. Operators can inspect tick timings with `/dust stats` and chunk activity with `/dust chunks`. Use `/dust timings start` for a short [stage profile](docs/timings.md). Use `/dust trace start` and `/dust trace stop` to inspect individual ticks and queue sizes. Use `/dust entities start` and `/dust entities stop` to [count navigation checks, AI steps and attribute reads](docs/mobs.md). Players need no Dust installation.

**[Fabric client and rendering benchmarks](docs/client.md)** use the same optional JAR for render experiments and persistent and per-connection detail controls. [Individual settings and compatibility](docs/switches.md) · [Performance decisions and current limits](docs/experiments.md)

**[Paper and Forge previews](docs/platforms.md)** share the same tick and chunk monitor. These builds provide four operator commands for observation only.

A dedicated Fabric server with no Dust settings file starts with 17 optimizations enabled. Set `preset: vanilla` for a measurement-only baseline. [Full server trial and resting drops](docs/item-sleep.md) · [Server profiles](docs/profiles.md) select startup switches and optional hopper, livestock, decoration, crop and chunk packet settings.

- [Water and fluid searches](docs/water.md) covers dropped items, section boundaries and the optional water and lava coordinate cache.
- [Uniform section packing](docs/uniform.md) avoids a temporary index array for a zero-bit section. Use `/dust uniform verify` to check the original output.
- [Memory experiments](docs/batch25.md) cover mixed section saves, empty navigation sets and local machine state.
- [Save pacing](docs/saves.md) can spread small bursts of eager chunk saves across passes. Preview tick-based limits with `/dust pacing observe` before trying `/dust pacing adaptive` on a copy. Use `/dust timings autosave` to profile the next automatic save independently.
- [Entity block contacts](docs/fabric.md#contacts) visit nearby blocks without a duplicate set for eligible short movements. Use `/dust contacts verify` to compare traversal order.
- [Collision boxes](docs/fabric.md#collisions) reuse unshifted boxes and check single targets during movement. Compare with Minecraft using `/dust collisions verify`.
- [Grounded items](docs/fabric.md#items) can skip block shape enumeration in a clear air cell. Check with `/dust items verify`.
- [Item collision candidates](docs/fabric.md#candidates) can skip sections containing only dropped items. Check with `/dust candidates verify`.
- [Menu synchronization](docs/fabric.md#slots) reuses an empty stack supplier and shares a lazy snapshot per occupied slot. Test empty stack identity with `/dust slots verify`.
- [Mob goal selection](docs/mobs.md) checks the four control flags directly to release stopped goals. Use `/dust goals verify` to compare the remaining owners with Minecraft.
- [Walking path search](docs/mobs.md) classifies one or two cells without building a set. Use `/dust walk verify` to check each eligible column against Minecraft.
- [Mob paths](docs/mobs.md) rebuild the chosen route in linear time. Use `/dust paths verify` to compare every node with Minecraft.
- [Chunk ranges](docs/ranges.md) collect results from 3×3 and 5×5 neighborhoods in request order. Use `/dust ranges` to check coverage.
- [Structure blending](docs/blend.md) narrows the pieces that can affect each region of a new chunk. Use `/dust blend verify` to compare every sampled value with the original.
- [Terrain noise](docs/noise.md) reuses height calculations across columns. Use `/dust noise verify` to compare each accumulated value bit for bit during exploration.
- [Biome generation](docs/biomes.md) reuses distance calculations at biome boundaries. Use `/dust biomes verify` to check each choice against Minecraft while keeping the original result.
- [Empty chunk loads](docs/loads.md) can avoid sending empty data to a worker. Use `/dust loads observe` to count opportunities with the original dispatch.
- [Chunk saves](docs/palettes.md) can reuse uniform air and plains palettes within one early chunk. Use `/dust palettes verify` to check the encoded data while saving the original result.
- [Send selection](docs/selection.md) can reduce temporary allocations in large queues. Use `/dust selection verify` to compare candidate order while keeping the original result.

The scheduler still runs only in simulation. Performance on Raspberry Pi and compatibility with Geyser and Floodgate remain untested.

## What counts as faster?

A steady tick rate means little if terrain never arrives. We measure tick delays alongside time to usable terrain, completed work, fairness and pending saves. Saving fewer bytes only counts if the same data survives a restart.

- [Design and configuration](docs/design.md) covers the module boundaries, scheduling rules and operator controls.
- [Fabric workload comparison](docs/comparison.md) runs eleven isolated configurations, checks saved terrain and reports generation, queue and flush times.
- [Benchmark protocol](docs/benchmarks.md) defines comparisons, failure conditions and provisional targets.

## Run the simulation

With JDK 21 and Gradle 8.14.3 on your PATH, run from the repository root.

```sh
gradle clean build :dust-benchmark:simulate
```

The build runs deterministic checks via `:dust-benchmark:verifyScheduler`. No game files, server, or external Java libraries are needed. See [the replay](docs/replay.md) for inputs, expected output and limits.

## Development order

1. Implemented a deterministic Java scheduler simulation with a fake clock. Checks cover fairness, queue limits and cancellation.
2. Connected tick, chunk and region storage observers. [Review of scheduling options](docs/timings.md) covers current limits and candidate tests. Measure overhead before enabling control.
3. Added independent switches for goal cleanup, walking path search, route reconstruction, chunk ranges, structure blending, terrain noise, biome generation, empty load continuations, palette encoding and large send queues. Compare player experience and resource use against unmodified Fabric on the same route.
4. Evaluate further optimizations independently. Publish regressions as well as wins.

## Distribution

The proposed license for original code is MIT, pending dependency review. No license has been granted yet. Planned releases on GitHub and Modrinth will contain the mod only. No telemetry is planned.

**Dust is an unofficial Minecraft project. It is not approved by or associated with Mojang or Microsoft.**
