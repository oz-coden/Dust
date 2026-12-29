# Mob paths / Mob の経路復元

[Fabric setup / 導入](fabric.md) · [Benchmark protocol / 性能検証手順](benchmarks.md)

The `paths` experiment starts **off**. It targets Minecraft 26.4.1 and preserves AI frequency, search limits and save policy.

`paths` は起動時に**無効**。Minecraft 26.4.1 を対象とし、AI の実行頻度、経路の探索上限、保存方針は変えない。

## Controls / 操作

| Command | Count / 集計 |
| --- | --- |
| `/dust paths` | Reconstructed paths and total nodes. / 復元した経路の本数とノードの合計数。 |

Append `verify` to compare each eligible result while using Minecraft's answer. A mismatch stops that experiment and increments `mismatches`. Check for nonzero work, `mismatches=0` and the expected mode. Use `on` for a separate performance trial or `off` to stop. Each mode selection starts fresh counters. `fallback` counts calls delegated while enabled. `/dust reset` clears measurements and keeps the effective modes.

末尾に `verify` を付けると、対象ごとに照合し、Minecraft の結果を使う。不一致を検出した機能は停止し、`mismatches` に記録する。処理件数が増え、`mismatches=0` で、照合モードが継続していることを確認する。性能測定は別に `on` で行い、停止は `off`。モード指定ごとに集計が始まる。`fallback` は有効中に元の処理に任せた回数。`/dust reset` は現在の動作モードを保ち、計測値を消去する。

## Paths / 経路復元

Minecraft selects the last node. Dust counts the predecessor chain and fills a fresh mutable list from the back. This avoids shifting the existing entries on each insertion at the front. Routes over 4,096 nodes use the original routine. Verification compares every node by identity in order, the target, reachability, cursor and raw distance bits.

Minecraft が終点を選んだ後、前のノードをたどって長さを数え、新しい変更可能なリストを末尾から埋める。先頭に挿入するたびに既存の要素を移動する処理を省く。4,096 ノードを超える経路は元の処理で復元する。照合時は全ノードの参照と順番、目標、到達可否、次に進む位置、残り距離のビット列を比べる。

## GameTest only · Spawning / GameTest 限定の湧き判定

**Excluded from the server JAR.** A prototype reuses a single player snapshot per scan. Results vary with JVM optimization. In one 16-candidate test with five players the median allocation rose from 408 to 512 bytes per scan. A local run limited to the C1 compiler also showed additional allocations with the hook installed and the experiment off. The hook lives only in the test mod, with no production command. Reproduce the diagnostic with the Fabric GameTest task and inspect the `Dust spawning` lines alongside `Dust paths`.

**配布 JAR には含まれない。** 1 回の走査でプレイヤー一覧を使い回す試作は、JVM の最適化状況で結果が変わった。5 人・候補 16 件の試験では、1 走査の確保量の中央値が 408 バイトから 512 バイトに増えた回がある。C1 コンパイラに限定した手元の試験では、機能を無効にした状態でも処理を差し込む負荷が観測された。検証用 MOD に隔離し、本番用コマンドは提供しない。Fabric GameTest タスクのログで `Dust spawning` と `Dust paths` を確認できる。

On the server thread, a scan with the standard `ObjectArrayList` output and 1–8 players can copy player references once in iteration order. Each candidate still uses Minecraft's live spectator and distance checks. The array expires when the scan returns. Unexpected output types or player counts use the original predicate. The scan assumes stable membership during this synchronous call. A count check cannot detect replacement at the same size or a custom proximity rule.

サーバースレッドで通常の `ObjectArrayList` に候補を集めるとき、1〜8 人分のプレイヤー参照を走査順に一度だけ取得する。観戦状態と距離は候補ごとに Minecraft がその時点の値で判定する。一覧を次の走査に持ち越さない。対象外の出力先や人数では元の判定を使う。同期処理中に参加者が入れ替わらないことを前提とする。人数が同じままの交代や、他の Mod による判定の変更は人数の確認だけでは検出できない。

## Evidence / 検証方法

The Fabric GameTest checks reachable and partial walking paths, separate mutations, fallback and a deliberate verification mismatch. Spawn tests compare chunk identity and order with one and five test players, spectators and distances just inside and exactly at 128 blocks. With JVM counters available, the log records thread CPU time and allocation for fixed chains and repeated spawn scans. Each series warms up for six pairs and measures eight, alternating the order. Compare within each pair. These measurements cover only the selected operations. The [terrain workload](comparison.md) does not exercise active mobs.

Fabric GameTest で歩行経路の到達と途中終了、リストの独立性、対象外の処理、意図的な不一致を検査する。湧き候補はテスト用プレイヤー 1 人と 5 人、観戦者、128 ブロックの直前と境界上で、チャンク参照と順番を比べる。JVM の計測機能が使える場合、固定経路と反復走査のスレッド CPU 時間とメモリ確保量を出力する。実行順を交互に入れ替えて 6 組予熱し、8 組を対ごとに比較する。測定範囲は各操作に限る。[地形比較](comparison.md)では活動中の Mob を扱わない。
