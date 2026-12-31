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
