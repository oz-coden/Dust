# Dust

[日本語](README.ja.md)

Dust is a server-side optimization project for small Minecraft: Java Edition servers. Its first test case is a group of five players on a Raspberry Pi 4 with 8 GiB of RAM. Can one player explore new terrain without interrupting the other four at their base?

**Phase 1 · Scheduler prototype.** There is no installable mod or Minecraft performance result yet. The first target is Fabric. The plan is to ship one free Dust mod JAR with no client installation. Geyser and Floodgate are separate integrations to test for Bedrock players.

## What counts as faster?

A steady tick rate means little if terrain never arrives. We measure tick delays alongside time to usable terrain, completed work, fairness and pending saves. Saving fewer bytes only counts if the same data survives a restart.

- [Design and configuration](docs/design.md) covers the module boundaries, scheduling rules and operator controls.
- [Benchmark protocol](docs/benchmarks.md) defines comparisons, failure conditions and provisional targets.

## Run the simulation

With JDK 21 and Gradle 8.14.3 on your PATH, run from the repository root.

```sh
gradle clean build :dust-benchmark:simulate
```

The build runs deterministic checks via `:dust-benchmark:verifyScheduler`. No game files, server, or external Java libraries are needed. See [the replay](docs/replay.md) for inputs, expected output and limits.

## Development order

1. Implemented a deterministic Java scheduler simulation with a fake clock. Checks cover fairness, queue limits and cancellation.
2. Connect Fabric in observation mode. Measure overhead and identify which chunk requests can safely wait.
3. Control optional chunk work behind a switch. Compare with the same workload on unmodified Fabric.
4. Evaluate further optimizations independently. Publish regressions as well as wins.

## Distribution

The proposed license for original code is MIT, pending dependency review. No license has been granted yet. Planned releases on GitHub and Modrinth will contain the mod only. No telemetry is planned.

**Dust is an unofficial Minecraft project. It is not approved by or associated with Mojang or Microsoft.**
