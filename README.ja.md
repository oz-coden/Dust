# Dust

[English](README.md)

Dust は少人数で遊ぶ Minecraft Java 版サーバー向けの軽量化プロジェクトです。最初の検証環境は Raspberry Pi 4（8 GiB）です。5 人のうち 1 人が未生成の地形を探索しても、拠点にいる 4 人が快適に遊び続けられることを目指します。

**Fabric 上で Tick とチャンク処理を計測できます。** [専用サーバー向けの試作版](docs/fabric.md) は Minecraft 26.4.1、Fabric API、Java 25 で動作します。管理者は `/dust stats` で Tick 処理時間、`/dust chunks` でチャンクの生成・読み込み・保存の状況を確認できます。処理別の所要時間は [詳細計測](docs/timings.md) を `/dust timings start` で開始すると確認できます。`/dust trace start` から `/dust trace stop` までの各 Tick の内訳と待ち件数も確認できます。`/dust entities start` から `/dust entities stop` までの [Mob の経路判定、AI 処理、属性参照](docs/mobs.md)も集計できます。プレイヤー側の導入は不要です。

**[Fabric クライアントと描画計測](docs/client.md)** では、同じ JAR で描画の比較計測と接続ごとの遠距離表示設定を試せます。 [個別設定と競合回避](docs/switches.md) · [性能試験で削除・見送りとなった案と現行機能の範囲](docs/experiments.md)

**[Paper・Forge 試作版](docs/platforms.md)** でも共通の Tick・チャンク集計を使えます。観測用の管理コマンド4種に対応しています。

Fabric 専用サーバーでは設定ファイルがない場合、17機能を有効にします。計測だけ行う場合は `preset: vanilla` を指定してください。[全機能の試験と静止アイテム](docs/item-sleep.md) · [サーバー設定](docs/profiles.md)で起動時の機能や、ホッパー、家畜、装飾、作物、チャンク送信の設定を選べます。

- [最適化一覧](docs/optimization-status.ja.md)で設定と試験範囲を確認できます。
- [水中判定と流体探索](docs/water.md)では、水中の落下アイテムの衝突判定や、水と溶岩が広がる方向を調べる際の座標を再利用できます。
- [単一値のセクションの変換](docs/uniform.md)で一時配列を省きます。`/dust uniform verify` で元の処理と照合できます。
- [メモリ割り当ての試験](docs/batch25.md)では、保存用配列の再利用、空の経路通知の省略、設備ごとの休眠管理を選べます。
- [チャンクの先行保存](docs/saves.md)は Tick の負荷に合わせて分散できます。`/dust pacing observe` で判断を確認し、複製したワールドで `/dust pacing adaptive` を試せます。独立して `/dust timings autosave` で次の自動保存の内訳も確認できます。
- [ブロックとの接触判定](docs/fabric.md#contacts)で静止中や短距離移動時の一時オブジェクトを減らします。`/dust contacts verify` で座標の順序を照合できます。
- [衝突判定](docs/fabric.md#collisions)で、変位ゼロの箱を再利用し、接触先が1個の場合の計算を軽量化します。`/dust collisions verify` で照合できます。
- [接地アイテム](docs/fabric.md#items)で、空間が空いているときのブロック形状の列挙を省きます。`/dust items verify` で確認できます。
- [アイテムの衝突候補](docs/fabric.md#candidates)で、ドロップアイテムだけのセクションを読み飛ばせる。`/dust candidates verify` で照合する。
- [メニュー同期](docs/fabric.md#slots)で空のスタックを返す処理を共有し、中身がある枠では必要になった時点でコピーを1つ作って共有します。`/dust slots verify` で空スタックの同一性を確認できます。
- [Mob の行動選択](docs/mobs.md)では、4 種類のフラグを直接調べ、終了した行動が使っていたフラグを解放します。`/dust goals verify` で解放後の状態を Minecraft と照合できます。
- [Mob の歩行経路探索](docs/mobs.md)では、足元とその上のマスを集合を作らずに判定します。`/dust walk verify` で対象の列ごとに Minecraft の判定と照合できます。
- [Mob の経路復元](docs/mobs.md)では、確定した経路を長さに比例する時間で組み立てます。`/dust paths verify` で全ノードを元の結果と照合できます。
- [周辺チャンクの集約](docs/ranges.md)では、3×3・5×5 の結果を要求順にまとめます。`/dust ranges` で処理件数を確認できます。
- [構造物と地形の接合](docs/blend.md)では、近くの地形に影響しうる部品を絞り込みます。`/dust blend verify` で元の計算結果と全点を照合できます。
- [地形ノイズ](docs/noise.md)では、同じ高さの計算を複数の列で使い回します。`/dust noise verify` で探索中に計算結果を 1 ビット単位で照合できます。
- [バイオーム生成](docs/biomes.md)では、境界付近の距離計算を減らします。`/dust biomes verify` で元の結果を使いながら、ブロックごとの選択を照合できます。
- [未保存のチャンクの読み込み](docs/loads.md)では、空のデータを別スレッドに渡す回数を減らします。`/dust loads observe` で通常の処理を保ったまま対象件数を調べられます。
- [チャンク保存](docs/palettes.md)では、生成初期のチャンク内で空気と平原のパレットの変換結果を再利用します。`/dust palettes verify` で元のデータを保存しながら照合できます。
- [チャンク送信候補の選択](docs/selection.md)では、待ち件数が多いときのメモリ確保量を減らします。`/dust selection verify` で元の結果を使いながら、候補と順番を照合できます。

スケジューラーはシミュレーター内でのみ動作します。Raspberry Pi での性能と Geyser・Floodgate との併用は未検証です。

## 何をもって軽くなったと判断するか

地形がいつまでも届かないなら、TPS が安定しても探索は快適になりません。Tick の遅延と合わせて、地形が利用可能になるまでの時間、完了した仕事量、プレイヤー間の公平性、保存待ちの量を測ります。書き込み削減も、再起動後に同じデータが残ることが前提です。

- [設計・設定方針](docs/design.md) にモジュールの境界、処理の優先順位、管理機能をまとめています。
- [Fabric サーバーの比較試験](docs/comparison.md)では、11 構成で地形の一致と保存結果を検証し、生成・送信候補の選択・保存にかかった時間を比較します。
- [性能検証手順](docs/benchmarks.md) に比較条件、不合格条件、暫定目標をまとめています。

## シミュレーターの実行

JDK 21 と Gradle 8.14.3 を PATH に追加し、リポジトリのルートで実行します。

```sh
gradle clean build :dust-benchmark:simulate
```

ビルド時に `:dust-benchmark:verifyScheduler` が自動検証を行います。ゲーム本体や外部 Java ライブラリは不要です。[負荷の条件と結果の読み方](docs/replay.md) を参照してください。

## 開発の順序

1. Java で時刻を制御できるシミュレーターを作り、公平性、待ち行列の上限、キャンセルを検証する（試作済み）。
2. Tick、チャンク、リージョンファイルの処理に観測専用で接続した。[処理ごとの制約と調整候補](docs/timings.md) を整理し、制御の導入前に計測負荷を検証する。
3. 行動終了時のフラグ解放、歩行経路の探索、経路復元、周辺チャンクの集約、構造物と地形の接合、地形ノイズ、バイオーム生成、読み込み結果が空の場合の処理、保存時のパレット変換、送信待ちが多いときの候補選択を個別に切り替え可能にした。同じ経路で Dust 未導入の Fabric と体感・負荷を比較する。
4. 以降の最適化は個別に検証し、悪化した結果も公開する。

## 配布方針

自作部分のライセンスは MIT を候補とし、依存関係の確認後に確定します。現時点では利用許諾を付与していません。GitHub Releases と Modrinth で Mod 単体を無料配布する予定です。テレメトリは導入しません。

**Dust は Minecraft の非公式プロジェクトです。Mojang および Microsoft の承認を受けておらず、両社との提携関係もありません。**
