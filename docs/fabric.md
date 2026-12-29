# Fabric tick observer / Fabric での Tick 計測

[English overview](../README.md) · [日本語概要](../README.ja.md) · [Benchmark protocol / 性能検証](benchmarks.md)

This preview measures dedicated server ticks. Minecraft retains control of chunk generation, loading, sending and saving. Dust keeps measurements in memory and does no periodic statistics writes. Normal server logs and world saves continue.

専用サーバーの Tick を計測する試作版。チャンクの生成・読み込み・送信・保存はすべて Minecraft に任せる。統計はメモリに保持し、定期書き込みは行わない。サーバー本来のログ出力とワールド保存は継続する。

## Try it / 導入と確認

Tested with Minecraft Java Edition **26.4.1**, **Java 25**, **Fabric Loader 0.20.1** and **Fabric API 0.170.1+26.4.1**. Use a separate test server with a disposable world.

上記の組み合わせで動作を確認。検証用ワールドを用意した別の Fabric 専用サーバーを使う。

1. Download the `dust-fabric-observer` ZIP from a successful [main workflow run](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain) while available, or build below.

   [main の CI](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain) で成功した実行の Artifacts から `dust-fabric-observer` を取得して展開する。保管期限後は下記の手順でビルドできる。
2. With the server stopped, place `dust-0.1.0-alpha.1.jar` alongside Fabric API in the server's `mods/` directory. Start the server. No client installation or Dust configuration is required.

   サーバーを停止し、Fabric API が入っているサーバーの `mods/` に `dust-0.1.0-alpha.1.jar` を追加して起動する。クライアントへの導入や Dust の設定は不要。
3. Use the console (omit the slash) or a player with admin command permission. Run `/dust status`, then `/dust reset`. Play for a few seconds and run `/dust stats`. A paused server may have no new samples.

   コンソール（先頭の `/` は省略）か管理コマンド権限のあるプレイヤーで `/dust status`、`/dust reset` の順に実行する。数秒遊んでから `/dust stats` を確認する。サーバーの一時停止中はサンプルが増えない場合がある。

To remove Dust, stop the server, remove its JAR and restart.

取り外すときはサーバーを停止して Dust の JAR を外し、再起動する。

## Read the results / 結果の読み方

| Field | Meaning / 意味 |
| --- | --- |
| `samples` | Last 1,200 completed ticks at most, about 60 seconds at 20 TPS. Reset discards the current partial tick. Restart clears the window. / 直近最大 1,200 Tick。20 TPS なら約 60 秒分。リセット中の Tick は除外し、再起動時も統計を消去する。 |
| `p50`, `p95`, `p99`, `max` | Nearest-rank percentiles and maximum elapsed milliseconds between Dust's Fabric tick callbacks. / Fabric の開始・終了コールバック間の経過時間（ミリ秒）。昇順で「件数 × 割合」を切り上げた順位の値と最大値。 |
| `over-period` | Count strictly above the target period sampled at each tick's end. / 各 Tick 終了時点の目標周期を超えた回数。 |
| `last period`, `estimated slack` | Latest target period and the time left after subtracting 10% reserve and the latest duration, floored at zero. / 直近の目標周期と、そこから約 10% の余裕と実測時間を引いた残り時間の推計。下限はゼロ。 |

Work outside the callbacks is excluded. These figures alone cannot establish overall TPS, spare CPU capacity, player latency or a performance improvement.

コールバックの外で行う処理は計測に含まれない。この値だけでは TPS、実際の CPU の余力、プレイヤーの体感遅延、性能向上は判断できない。

## Build and test / ビルドとテスト

From the repository root with JDK 25, Gradle 9.9.4 and Python 3. Loom downloads game dependencies for the server GameTest.

JDK 25、Gradle 9.9.4、Python 3 を用意し、リポジトリのルートで実行する。Loom がサーバーの GameTest 用にゲームの依存ファイルを取得する。

```sh
gradle --no-daemon -Pfabric :dust-fabric:build
python3 scripts/check_fabric.py
```

The check requires the Dust GameTest to run and pass, then inspects the mod in `dust-fabric/build/libs/`. Minecraft and Fabric API are separate dependencies.

Dust の GameTest が実行されて合格したことと、`dust-fabric/build/libs/` に出力された JAR の内容を検査する。Minecraft と Fabric API は別途必要。
