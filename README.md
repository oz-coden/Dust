# Dust

[日本語](README.ja.md)

Dust is a server-side optimization project for small Minecraft: Java Edition servers. Its first test case is a group of five players on a Raspberry Pi 4 with 8 GiB of RAM. Can one player explore new terrain without interrupting the other four at their base?

**Design phase.** There is no installable release or performance result yet. The first target is Fabric. The plan is to ship one free Dust mod JAR with no client installation. Geyser and Floodgate are separate integrations to test for Bedrock players.

## What counts as faster?

A steady tick rate means little if terrain never arrives. We measure tick delays alongside time to usable terrain, completed work, fairness and pending saves. Saving fewer bytes only counts if the same data survives a restart.

- [Design and configuration](docs/design.md) covers the module boundaries, scheduling rules and operator controls.
- [Benchmark protocol](docs/benchmarks.md) defines comparisons, failure conditions and provisional targets.

## Development order

1. Build a deterministic Java scheduler simulation with a fake clock. Check fairness, queue limits and cancellation.
2. Connect Fabric in observation mode. Measure overhead and identify which chunk requests can safely wait.
3. Control optional chunk work behind a switch. Compare with the same workload on unmodified Fabric.
4. Evaluate further optimizations independently. Publish regressions as well as wins.

## Distribution

The proposed license for original code is MIT, pending dependency review. No license has been granted yet. Planned releases on GitHub and Modrinth will contain the mod only. No telemetry is planned.

**Dust is an unofficial Minecraft project. It is not approved by or associated with Mojang or Microsoft.**
