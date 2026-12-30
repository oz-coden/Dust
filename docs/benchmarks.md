# Benchmark protocol / 性能検証手順

[English overview](../README.md) · [日本語概要](../README.ja.md) · [Design / 設計](design.md)

**Gameplay targets remain provisional.** [Terrain noise layers](noise.md), [biome section fills](biomes.md) and [candidate selection](selection.md) are measured separately. The [load experiment](loads.md) counts worker submissions and checks terrain under controlled generation order. Full gameplay comparisons are pending.

**実プレイでの目標値は暫定。** [地形ノイズの各層](noise.md)、[バイオームのセクション生成](biomes.md)、[送信候補の選択](selection.md)はそれぞれ単一処理の比較。[読み込みの試験](loads.md)ではワーカーへの依頼回数と生成順を揃えた地形の一致を検証した。実プレイでの比較は未実施。

## Automated comparison / 自動比較

Run the [eleven-case server workload](comparison.md) before a player trial. It checks matching output and completed work on disposable test dimensions. The separate profiling run samples terrain generation and records stage timings.

実プレイの前に[サーバー 11 構成の自動比較](comparison.md)で生成結果と処理の完了を照合する。診断用の別試行で地形生成中の実行サンプルと処理段階別の時間を取得できる。

The [mob tests](mobs.md) check walking path types, complete searches, route reconstruction and the order of spawn candidates in a test-only prototype. Use the separate GameTest logs to assess allocation. The terrain comparison includes no players or moving mobs.

[Mob の試験](mobs.md)で歩行時の通行判定・経路探索・経路復元と、検証専用の湧き判定が返す候補の順序を照合する。メモリ確保量は GameTest のログで確認する。地形比較にはプレイヤーや移動中の Mob は登場しない。

## Paired runs / 比較方法

1. Record server build, Java version and flags, mods, hardware, cooling, storage, seed, distances, player routes and timing. Restore a fresh copy of the same world before each run. Use disposable copies for recovery tests.  
   サーバーと Java の版、起動引数、Mod、機材、冷却、記憶媒体、シード、各距離設定、移動経路と時刻を記録する。試行ごとに同じ初期ワールドを複製し、復旧試験には使い捨てのコピーを使う。
2. Compare Fabric alone, then Dust disabled, observing and adaptive. Repeat with Lithium and FerriteCore where compatible. Include Vanilla and Paper as references. Compare cross-play separately with identical Geyser and Floodgate versions and client mix where supported.  
   Fabric 単体と Dust の各モードを比較し、互換性を確認した上で Lithium・FerriteCore 併用時も比較する。Vanilla と Paper は参考値とする。クロスプレイは対応構成で Geyser・Floodgate の版と参加端末の構成を揃えて別途測る。
3. Alternate baseline and candidate order. Start with three runs each, five minutes of warm-up outside the test route and ten minutes of measured play. Report each run. Repeat noisy comparisons before drawing conclusions.  
   基準と候補の実行順を入れ替える。初回案は各 3 試行、経路外での準備 5 分、計測 10 分。各試行を掲載し、ばらつきが大きければ追加測定する。
4. Stop new requests, record the backlog, drain outstanding work and flush saves. Count drain time in total completion time. Reopen the world and verify expected state. Record timeouts and unfinished work as failures.  
   新規要求を止めて残件を記録し、処理と保存が完了するまでの時間を総所要時間に含める。再起動後に期待した状態を検証する。時間切れや未完了は失敗として残す。

## Workloads / 試験シナリオ

Start with five players at one base, then send one along a fixed route through new terrain. Repeat on generated terrain to separate loading from generation. Measure client-visible delays for the explorer and response times for the four at home. Mark server-only estimates explicitly.  
最初は 5 人を拠点に置き、1 人だけが決めた経路で未生成地形に進む。生成済みの経路でも繰り返す。探索者が地形を利用できるまでの時間と、拠点の 4 人の操作応答を測る。サーバー側のみの推計は区別する。

Additional cases cover idle time, elytra flight, exploration in different directions, farms, villager trading, redstone, bulk edits and sustained play. Include creative mode, operator commands and datapack checks.  
無人、高速飛行、分散探索、農場、村人交易、レッドストーン、大量の設置・破壊、長時間稼働を追加する。クリエイティブ、OP コマンド、データパックも動作確認する。

## Initial targets / 初期目標

Raspberry Pi 4, 8 GiB, five players in ordinary play / Raspberry Pi 4、8 GiB、5 人で通常プレイ。

| Metric / 指標 | Target / 目標 |
| --- | --- |
| Mean TPS / 平均 TPS | ≥ 19.9 |
| Tick duration / Tick 処理時間 p50 ・ p95 ・ p99 | ≤ 30 ・ 45 ・ 60 ms |
| Peak process RSS / プロセスの最大常駐メモリ | ≤ 3 GiB |
| CPU temperature during normal play / 通常時 CPU 温度 | ≤ 65 °C |
| Mean Dust control time / Dust 制御時間の平均 | ≤ 0.5 ms/tick |

Record maximum stalls, GC pauses, CPU time, temperature, throttling, bytes written, completed requests and per-player wait distributions. Set acceptable regressions before each experiment. Reject gains from lost work, unbounded queues, reduced durability or unintended gameplay changes. Never enable class D in baseline comparisons. Publish unfavorable results and verify with real play.  
最大停止時間、GC 停止、CPU 時間、温度、性能制限、書き込み量、完了件数、参加者別の待ち時間分布も記録する。許容する悪化幅は試験前に決める。処理漏れ、待ち行列の無制限な増加、保存保証の低下、意図しない挙動変更があれば不合格とする。基準比較では D を無効にし、不利な結果も公開して実プレイで確認する。
