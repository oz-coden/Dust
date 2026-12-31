# Server adapters / サーバー別の導入

[English](../README.md) · [日本語](../README.ja.md) · [Design / 設計](design.md)

[Build targets and game bindings / ビルド対象とゲーム本体への接続](targets.md)

See [client commands and rendering benchmarks / クライアント版と描画計測](client.md) for optional client installation.

Minecraft Java Edition 26.4.1 · Java 25 · Dust 0.1.0-alpha.41

| Server | Artifact | Directory | Scope / 対応範囲 |
| --- | --- | --- | --- |
| [Fabric](fabric.md) + Fabric API | `dust-fabric-observer` | `mods/` | Monitoring, profiles and opt-in experiments / 計測・詳細分析・任意の試験機能 |
| Paper 26.4.1 build 94 beta | `dust-paper-monitor` | `plugins/` | Tick and chunk events / Tick・チャンクの観測 |
| Forge 68.0.4 | `dust-forge-monitor` | `mods/` | Dedicated server tick and chunk events / 専用サーバーのTick・チャンクの観測 |

Choose one artifact from a successful [main build](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain). Extract its JAR into the indicated directory while the server is stopped. Start on a disposable world. The Paper and Forge previews use public events only. They do not install mixins, inspect region files, change saves or run optimizations. They target standard Paper and Minecraft Forge. Folia and NeoForge are outside this test matrix.

[main の CI](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain) で成功した実行から対象の ZIP を1つ選び、サーバー停止中に中の JAR を表の場所に置く。初回は使い捨てのワールドで試す。Paper・Forge 版は公開イベントを使った観測専用。Mixin、リージョンファイルの計測、保存制御、その他の最適化は含まない。Folia と NeoForge は検証対象外。

## Operator checks / 管理者による確認

Paper uses `dust.admin` (default op). Forge uses Minecraft's admin command permission. Test with the console and a player without permission. Confirm that the latter cannot reset samples.

Paper の権限は `dust.admin`（既定は op）、Forge は Minecraft の管理コマンド権限。コンソールと一般プレイヤーの両方で試し、一般プレイヤーがリセットできないことも確認する。

1. `/dust status` — Check the loaded adapter and sample count. / 読み込まれたアダプターと標本数を確認。
2. `/dust stats` — Inspect p50, p95, p99 and max tick duration over the last 1,200 completed samples. / 直近最大1,200件の処理時間と上位分位点を表示。
3. `/dust chunks` — Visit new terrain, leave it and return after unload. Check new and existing loads and unloads since reset. / 未生成地域を訪れ、離れてアンロードされた後に戻り、生成・既存読み込み・アンロードの累計を確認。
4. `/dust reset` — Clear samples and discard the partial tick. / 集計を消去。途中のTickも除外。

Each platform defines its own tick boundaries and new-chunk flag. Compare runs on the same platform and version. Event counts are not disk I/O counts. Missing measurements are omitted. CI builds the two observer JARs against their target APIs and checks their contents. Fabric GameTest and world comparisons cover Fabric only.

Tick の境界と新規チャンクの定義は各サーバーに従う。同じ種類・バージョンのサーバーで比較する。イベント件数とディスク入出力回数は別の指標。取得できない項目は省略する。CI では両観測版の API に対するビルドと JAR の構成を検査する。GameTest と地形比較は Fabric が対象。

## Build / ビルド

Use Java 25, Gradle 9.9.4 and Python 3.11+. Run only the pair for the required adapter. / 必要な環境の2行を実行。

```sh
gradle -Ppaper :dust-paper:build
python3 scripts/check_monitor.py paper

gradle -Pforge :dust-forge:build
python3 scripts/check_monitor.py forge
```
