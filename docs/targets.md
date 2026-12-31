# Build targets and game bindings / ビルド対象とゲーム本体への接続

[Platforms / 対応状況](platforms.md) · [Architecture / 設計](design.md)

## Scope / 方針

Develop and measure performance first on the current Fabric release. Keep the existing Forge and Paper adapters for monitoring. Fabric and NeoForge 1.21.1 and Fabric and Forge 1.20.1 are potential future ports. They have no distributable builds here.

現行Fabricでの軽量化と実測を優先する。既存のForge・Paperは観測用。1.21.1のFabric・NeoForgeと1.20.1のFabric・Forgeは移植候補で、配布版はまだない。

## Selecting an adapter / 対象の選択

Only implemented combinations are registered in [targets.properties](../gradle/targets.properties). Select one with the `dustTarget` property. Older flags still select the current generation. Unknown targets and mixing the two forms fail during settings evaluation. See [platforms](platforms.md) for the required build tools.

[登録表](../gradle/targets.properties)には実装済みの組だけを載せる。`dustTarget` で対象を1つ選ぶ。従来のフラグも現行世代を指定できる。未登録の組や両方式の混在は設定読み込み時に拒否する。必要なツールは[対応状況](platforms.md)を参照。

```sh
gradle -PdustTarget=fabric-26.4.1 :dust-fabric:build
gradle -PdustTarget=forge-26.4.1 :dust-forge:build
gradle -PdustTarget=paper-26.4.1 :dust-paper:build
```

## Boundaries / 責務

| Location | Responsibility / 役割 |
| --- | --- |
| dust-core, dust-server, dust-client, dust-network, dust-monitor, dust-optimization | Java 17 bytecode. No Minecraft or loader types. / ゲームやローダーの型を含まない共通処理。 |
| minecraft/26.4.1/src/main/java | Minecraft recipe structure and packet codecs. No loader or client API. / レシピの構造とパケットの符号化。ローダーやクライアントのAPIに依存しない。 |
| dust-fabric | Loader registration, mod ingredient checks, hooks, lifecycle and client-only sources. / 登録・独自材料の確認・差し込み・起動と停止・クライアント専用処理。 |
| dust-benchmark | Java 21 test and simulation code, excluded from distributions. / 配布物に含めない回帰試験・再生試験。 |

The Fabric build compiles the version directory against the same mapped Minecraft classes as the adapter. The JAR audit checks dependency direction and class versions. Existing Fabric hooks remain in the adapter unless extracted. Choose a separate adapter project and compatible build tooling when mappings, loader plugins or Gradle requirements diverge. Test mixin targets, client separation, configuration and save/reopen behavior per target before adding a distribution. Java 17 shared libraries alone do not establish runtime compatibility.

Fabricのビルドは版別ディレクトリをアダプターと同じMinecraftの型でコンパイルする。JARの検査で依存方向とクラス形式を確認する。既存のFabric用フックは切り出した部分を除きアダプター側に残る。マッピング・プラグイン・Gradleの要件が異なる版は別のビルド単位に分ける。配布前に各対象で差し込み先、クライアントの分離、設定、保存と再読込を検証する。共通処理がJava 17形式でも、旧版での起動には個別の検証が必要になる。
