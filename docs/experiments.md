# Performance decisions / 性能試験に基づく判断

[English](../README.md) · [日本語](../README.ja.md) · [Current switches / 現行の設定](switches.md)

## Retired or withheld experiments / 削除・見送り

Each decision applies to one implementation and workload. Compare CPU time and allocation at equal output before extending a result to another workload.

各判断の対象は特定の実装と負荷条件に限る。別の環境で再評価するときは、処理結果や搬送量をそろえて CPU 時間とメモリ確保量の両方を比較する。

### Direct barrel fullness scan / 樽の満杯判定の直接走査

The [α24 server profile](https://github.com/oz-coden/Dust/pull/27) excluded this trial and its setting. Both ARM64 runs took more CPU time and allocated the same amount. [Bulk transfers and inventory watches](profiles.md) remain available. A watch can skip a later check when the inventory has not changed.

α24 の Batch 2 で、樽のスロットを直接走査する試作と設定項目を取り除いた。ARM64 の 2 起動で CPU 時間がどちらも増え、確保量は変わらなかった。複数個の搬送と、変更通知が来るまで次の検査を省く在庫監視は引き続き利用できる。

### Player snapshots during spawn scans / 出現候補の走査時にプレイヤー一覧を保持

The [α11 trial](https://github.com/oz-coden/Dust/pull/14) remains in GameTest only. With five players and 16 candidates, median allocation rose from 408 to 512 bytes per scan. A disabled hook also cost time under C1. See [Mob measurements](mobs.md) for the scope of the test.

α11 の試作は GameTest 専用。5 人・候補 16 件で 1 走査あたりの確保量の中央値が 408 B から 512 B に増えた。C1 コンパイル時には無効時にも負荷があったため、配布 JAR にはフックも設定も含めていない。

### Reusing path midpoints / 経路の中点の再利用

The α13 prototype kept the midpoint between a mob and its path target. The original code already measured zero allocated bytes after tiered compilation. Moving targets introduced allocations in the prototype. Fixed targets produced inconsistent CPU results.

α13 では、Mob と経路の終点の中点を保持する案を見送った。段階コンパイル後の元の処理で確保量が 0 B となり、終点が動くと試作側の確保量が増えた。終点を固定したときも CPU 時間の優劣が入れ替わった。[歩行経路探索と経路復元](mobs.md)は別々に利用できる。

### Wider palette reuse / パレットの再利用範囲の拡大

Extending [early chunk palette reuse](palettes.md) to three additional generation stages in α14 increased the number of eligible conversions without a consistent allocation benefit. The original early-stage optimization remains available.

α14 では、さらに 3 つの生成段階でパレットを使い回す案を見送った。再利用の対象は増えたが、確保量に一貫した改善が見られなかった。初期チャンクでの再利用は引き続き利用できる。

## Available with limits / 現行機能の範囲

| Area / 領域 | Available / 対応範囲 | Limit / 制約 |
| --- | --- | --- |
| [Fabric rendering](client.md) | Frame and item models, sign outlines, equipment and occlusion / 額縁・アイテムのモデル、看板の縁取り、装備、遮蔽 | Whole-scene snapshots are a benchmark only. 描画状態全体の再利用は計測専用。 |
| [Chunk data](profiles.md) | Server resend cache and peer discovery / サーバー側の再送キャッシュと接続先の判別 | No distant client terrain storage or delta protocol. クライアントでの遠景保存や差分同期は未対応。 |
| [Hopper routes](profiles.md) | Direct insertion and optional relay reuse / 直送と中継機の再利用 | Bound routes validate every relay within one chunk. 同一チャンク内で経路を記憶しても毎回全中継機を検査する。 |
| [Load control](saves.md) | Adaptive eager saves / 負荷に応じた先行保存 | The general scheduler runs in the simulator. 汎用スケジューラーはシミュレーター内で動作する。 |
| [Server adapters](platforms.md) | Fabric optimizations, Paper and Forge monitors / Fabric の最適化と Paper・Forge の計測 | NeoForge is outside the test matrix. NeoForge は検証対象外。 |

## Batch 16 · Isolation plan / 負荷の切り分け

Use matched game versions, seeds, view distances and heap settings. Start each row in a fresh JVM and world. Reverse the order for a second series. Within a run, separate exploration, waiting for the final chunks, and stationary windows. Compare both the server thread and elapsed tick time. Two launches per configuration cannot establish statistical significance.

ゲーム、シード、視距離、ヒープをそろえ、構成ごとに新規のJVMとワールドを使用する。再試行時は起動順を逆にする。探索・終点のチャンク受信待ち・停止後を分け、サーバースレッドのCPU時間とTick処理の経過時間を併記する。各構成2回の起動だけでは統計的な確証は得られない。

| Pair / 比較 | What the difference includes / 差に含まれるもの |
| --- | --- |
| Fabric → Dust, `server.mixins: false` | Loader, command registration, Fabric listeners and monitoring / 導入、コマンド、イベントと基本計測 |
| No server mixins → defaults | Inactive injections, additional fields, trace instrumentation and compilation effects / 無効時の差し込み、追加フィールド、計測、コンパイルの影響 |
| Defaults → individual switches | Isolated feature cost with identical positions and lookup results / 同じ位置と検索結果での機能別の差 |
| α38 → α39 with the same settings | Candidate query context storage plus any release-level differences / 衝突候補の検索範囲を保持する方式とバージョン間の差 |

### Scope of the experiments / 試験の範囲

- **Entities.** Scope the exact inflated box to a single synchronous call on the server thread. Restore the previous reference on nested returns and exceptions. Compare the candidate filter, resting-item clearance, block contacts and shape collisions separately. An inactive feature can still change JIT decisions.
- **Rendering.** Compare frames and map borders by distance. Keep whole-scene sign snapshots experimental. In Batch 15 the preparation cost fell without a consistent reduction in total frame time.
- **Terrain.** The benchmark-only `TerrainReplay` keeps bounded copies per endpoint and session. It decodes each full, identical or prefix/suffix update and checks every byte. A missing receiver baseline costs a retry. Results exclude lighting, block entities, routing, acknowledgements and compression. The prototype never changes live traffic.
- **Storage and simulation.** Compare hopper routes only at equal throughput. Separate mixed cargo from homogeneous stacks, leaf removal from subsequent drops, and single-recipe reuse from rotating inputs. Map cadence changes latency and can coalesce intermediate states.

衝突候補は専用サーバーの同一スレッド・同一検索中だけに限定し、入れ子や例外でも元の状態に戻す。接地、接触、衝突、候補絞り込みを別々に測る。看板全体の再利用は準備時間の短縮がフレーム全体の改善につながらず試験専用とした。地形の試作は接続単位の容量制限付きで、全送信・一致・前後の共通部分の再利用を復号し、欠落時の再送と全バイト一致を検査する。照明、ブロックエンティティ、宛先、応答、圧縮は含まない。実通信は変更しない。ホッパーは搬送量をそろえ、混載を分ける。葉の消滅時点とドロップ発生後、同一レシピと交互入力も区別する。地図更新を間引くと遅延や中間状態の省略が起こり得る。
