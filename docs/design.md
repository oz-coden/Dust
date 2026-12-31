# Design / 設計・設定方針

[Build targets / ビルド対象](targets.md)

[English overview](../README.md) · [日本語概要](../README.ja.md) · [Benchmarks / 性能検証](benchmarks.md)

**Design goals / 設計目標**

Dust targets Minecraft first. Keep decisions testable without starting the game. Add abstractions only when a second use needs them.  
Minecraft を最初の対象とし、ゲームを起動せずに制御判断を検証できる構成にする。別用途に向けた抽象化は実際に必要になってから追加する。

## Module boundaries / モジュールの責務

Current Gradle projects and their direct dependencies. The [Fabric preview](fabric.md) packages core, server, client, network, monitor and four optimization classes for [chunk ranges](ranges.md), [biomes](biomes.md), [empty loads](loads.md) and [send selection](selection.md) with the adapter. [Terrain noise](noise.md) stays in the Fabric adapter because it uses the game’s gradient table, coordinate wrapping and interpolation. [Palette encoding](palettes.md) also uses Minecraft-specific container and codec types. [Structure blending](blend.md) delegates density calculations to the game. [Walking path search](mobs.md) reuses the foot cell within a single path type calculation. [Route reconstruction](mobs.md) keeps the original node references in a new mutable list. The policies, configuration and scheduling described below are design targets.

現在の Gradle プロジェクトと直接依存先を示す。[Fabric 試作版](fabric.md) は接続部分に Core、Server、Client、Network、Monitor、最適化モジュールのうち[周辺チャンクの集約](ranges.md)・[バイオーム生成](biomes.md)・[空の読み込み](loads.md)・[送信候補の絞り込み](selection.md)の 4 クラスを同梱する。[地形ノイズ](noise.md)は Minecraft の勾配表・座標の折り返し・補間に依存するため Fabric 側に置く。[パレット変換](palettes.md)も Minecraft 固有の型に依存するため Fabric 側に置く。[構造物と地形の接合](blend.md)では密度の計算を Minecraft に任せる。[歩行経路探索](mobs.md)では 1 回の通行判定で足元の分類結果を再利用する。[経路復元](mobs.md)では Minecraft のノードへの参照を新しい変更可能なリストに格納する。後述の最適化方針、設定、スケジューリングは設計目標。

| Module | Responsibility / 責務 | Depends on |
| --- | --- | --- |
| dust-core | State, contracts and decisions / 状態・共通型・制御判断 | — |
| dust-server | Presets and cadence / 設定検証・処理間隔 | — |
| dust-client | Render detail, scene plan, frame samples / 表示の省略判定・計測計画・集計 | dust-core |
| dust-network | Encoding reuse and backoff / 再符号化の抑制と再試行 | — |
| dust-monitor | Tick, chunk and stage statistics / Tick、チャンク、処理段階別の統計 | dust-core |
| dust-optimization | Independent policies / 機能別の最適化方針 | dust-core |
| dust-fabric | Dedicated hooks, client rendering and peer discovery / 専用サーバー・描画・接続先の判別 | dust-server, dust-network, dust-client (client source set), dust-monitor, dust-optimization, dust-core (packaging) |
| dust-paper, dust-forge | [Server events and operator commands / イベントの取得・管理コマンド](platforms.md) | dust-monitor, dust-core (packaging) |
| dust-benchmark | Replays and regression tests / 負荷の再現・回帰試験 | dust-server, dust-client, dust-network, dust-optimization, dust-monitor |

Each adapter owns its platform types, permissions and lifecycle. Core decides the eager-save limit from timing and queue inputs. Fabric owns the hook, the queue and the successful-save signal. Monitor owns tick and chunk reports. The Paper and Forge distributions include only the counters, tick budget, percentile calculation and reports they use. No adapter depends on another. The replay harness and server test mod stay out of all distributions. [Rendering benchmarks](client.md) are part of the Fabric client. Internal interfaces may change.

各環境の型・権限・起動と停止は接続先ごとに実装する。先行保存の上限は Core が時間と待ち件数から決める。Fabric 側は Minecraft のキューを参照し、保存の成功を伝える。Tick・チャンクの集計と表示は Monitor が担当する。Paper・Forge 版には使用するカウンターと Tick 予算・分位点計算・表示処理だけを同梱する。接続先同士は依存せず、リプレイとサーバー試験用 Mod は配布物に含めない。[描画計測機能](client.md) は Fabric クライアントに同梱する。内部インターフェースは変更可能とする。

## Policy / 最適化の範囲

| Class | Example / 例 | Default after validation / 検証後の既定値 |
| --- | --- | --- |
| A | Eliminate duplicate work / 重複処理を削減 | On / 有効 |
| B | Reorder independent work / 独立した処理の順序を調整 | On / 有効 |
| C | Delay distant visual updates / 遠方の表示を短時間延期 | On / 有効 |
| D | Change AI frequency or spawn rules / AI 頻度・スポーン仕様の変更 | Per-feature opt-in / 個別に明示許可 |

Class C must stay within measured experience limits. A change to simulation outcomes belongs in D even if it starts as a view-distance adjustment. Overload never enables D.  
C は体験への影響を測定し、許容範囲内に限る。表示距離の変更でもシミュレーション結果に影響する場合は D とする。過負荷時も D を自動で有効にしない。

Investigate generation, loading, saving, sending, caches, entities, redstone and mob AI separately. Start with measurement. The first experiment removes redundant comparisons and boxing during send selection. Scheduling changes require a separate validation of optional, unstarted work.  
チャンク生成・読み込み・保存・送信、キャッシュ、エンティティ、レッドストーン、Mob AI を個別に調査する。最初の試験では送信候補の選択に伴う重複した比較とオブジェクト生成を減らす。実行順を変える場合は、未着手の任意処理と確認できることを別途検証する。

## Scheduling / スケジューリング

1. **Observe / 観測** — Separate queue delay from service time. Estimate cost per work type with a moving average. Track tail latency separately.  
   待ち時間と実行時間を分け、種類別に移動平均でコストを予測する。長い遅延は分位点でも追跡する。
2. **Budget / 予算** — For a 50 ms tick, a trial budget is `max(0, 50 ms − mandatory estimate − 5 ms)`. Check the remaining time before dispatch. Bound async concurrency and I/O separately. Reduce work quickly and restore it gradually.  
   20 TPS 時は必須処理の予測時間と暫定の余裕 5 ms を差し引く。開始前に残り時間を確認する。非同期処理の並列度と I/O は別枠で制御し、負荷急増時は即座に絞り、回復時は徐々に戻す。
3. **Select / 選択** — Keep mandatory work on its original path. Prioritize interactive, normal and background requests in that order. Maintenance follows its own deadlines. Track dependencies, age, deadline, cost and cancellation eligibility. Test deficit round robin across players using estimated cost and reconcile it with actual cost.  
   必須処理は既存経路に残す。操作に直結する処理、通常処理、先行処理の順に優先し、保守処理は期限も考慮する。依存関係・待機時間・期限・コスト・取消可否を管理する。プレイヤー間は推定コストを使う DRR を試し、実測との差を精算する。
4. **Bound / 上限制御** — Coalesce equivalent requests. Cancel queued speculative work only after its last consumer leaves. At capacity reject new speculation. Never discard required work or saves.  
   同じ要求は統合し、最後の利用者が不要とした未着手の先行処理だけを取り消す。上限時は新たな先行処理を受け付けない。必須処理や保存は破棄しない。

**Persistence / 永続化** — Preserve the world format, save deadlines, explicit flushes and shutdown ordering. Bound pending bytes. Leave writes under game control until recovery tests pass. Removal must require no conversion.  
ワールド形式、保存期限、明示的な書き出し、終了時の処理順を維持し、保存待ちの総量を制限する。復旧試験に合格するまでは既存の保存処理に任せる。取り外し時のデータ変換は不要とする。

## Operator controls / 管理機能

Proposed TOML. An empty configuration selects automatic defaults. Explicit limits constrain adaptation. Missing sensors disable only the affected signal.  
TOML 案。空の設定では自動調整し、指定された制約を優先する。取得不能な指標だけを判断から外す。

```toml
[general]
mode = "adaptive"

[resources]
max_workers = 3
target_temperature = 70
```

The numbers above illustrate overrides. Each optimization has its own switch.  
数値は上書き例。最適化は機能ごとに切り替える。

- `adaptive` — Apply validated policies / 検証済みの制御を適用
- `observe` — Measure and simulate decisions without intervention / 計測と判断のみ
- `disabled` — Stop Dust measurement and control / Dust の計測と制御を停止

Keep bounded statistics in memory and reset on restart. No periodic statistics writes. Detailed logs require opt-in. The preview provides `/dust status`, `stats`, `chunks`, `timings`, `paths`, `ranges`, `blend`, `noise`, `biomes`, `loads`, `palettes`, `selection` and `reset` (statistics only) for administrators and the console. Proposed additions include `resources`, `modules`, `diagnose` and `reload` (retain previous settings on error).

統計は上限付きでメモリに保持し、再起動時に初期化する。定期書き込みは行わず、詳細ログは明示指定時のみ出力する。試作版ではコンソールと管理者向けに `/dust` の `status`、`stats`、`chunks`、`timings`、`paths`、`ranges`、`blend`、`noise`、`biomes`、`loads`、`palettes`、`selection`、`reset`（統計のみ初期化）を提供する。`resources`、`modules`、`diagnose`、`reload`（失敗時は設定を維持）は検討中。
