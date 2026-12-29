# Empty chunk loads / チャンクの読み込み結果が空の場合

[Server setup / 導入](fabric.md) · [Timing stages / 詳細計測](timings.md) · [Benchmark protocol / 性能検証](benchmarks.md)

**Experimental, disabled at startup.** A request for new terrain can also request many neighboring chunks. For each successful read that returns no data, Minecraft 26.4.1 normally submits two background tasks. They map an empty result through the data upgrade and parsing stages. Dust can run these two continuations on the submitting thread. The original mappings still run.

**試験機能。起動時は無効。** 未探索のチャンクを要求すると、周囲の多数のチャンクも読み込むことがある。Minecraft 26.4.1 は読み込みが正常に完了してデータがなかった場合も、形式変換と解析の 2 段階でそれぞれバックグラウンド処理を依頼する。Dust を有効にすると、この場合に限り、各段階の処理を依頼元のスレッドでそのまま実行する。

## Controls / 操作

Use the console or an administrator on a disposable test server. These controls apply to all dimensions. Leave biome generation and send selection optimizations off to isolate the effect.

検証用ワールドでコンソールまたは管理コマンド権限のあるプレイヤーが実行する。全ディメンションに適用される。単独で比較する場合はバイオーム生成と送信候補の最適化をオフにしておく。

| Command / コマンド | Effect / 動作 |
| --- | --- |
| `/dust loads` | Show mode and counters for `upgrade` and `parse`. / モードと 2 段階の集計を表示する。 |
| `/dust loads observe` | Count submissions and keep the original executors. / 通常の処理経路を使いながら対象件数を調べる。 |
| `/dust loads on` | Inline eligible continuations. Continue counting. / 対象の処理をその場で実行し、集計も行う。 |
| `/dust loads off` | Use the original executors without counting. / 通常の処理経路に戻して集計を止める。 |

Read the report **before** changing mode. Every mode command and `/dust reset` starts new counters. Reset keeps the mode. A request already being scheduled keeps its original mode and counters. Reports can change while work is in flight.

**モードを指定する前**に結果を確認する。モードを指定するたびに集計がリセットされる。`/dust reset` はモードを維持して統計を消去する。すでに開始した読み込みは開始時の設定と集計先を使う。処理中の表示は変動することがある。

- `empty` counts submissions whose input was an empty Optional. / 入力が空だった処理の件数。
- `inline` counts submissions handled without a worker handoff. / 別の実行先に渡さず処理した件数。
- `forwarded` counts submissions passed to the original executor, including empty inputs in observation mode. / 通常の実行先へ渡した件数。観測時は空の入力も含む。

These are submissions per stage. The same read can contribute to both stages. Do not add `empty` to the routing counts or interpret `inline` as disk reads saved.

各段階への処理依頼を数える。1 回の読み込みが両段階に現れる。`empty` は処理経路の件数と重複する。`inline` はディスク読み込みの削減件数を表さない。

## Boundaries / 処理範囲

- Only the two Optional mappings inside `ChunkMap.scheduleChunkLoad` are eligible. The save check that also uses `readChunk` stays outside that scope. / チャンク読み込みの組み立て中に登録する 2 つの処理だけを対象とする。同じ関数を利用する保存前の確認は除外する。
- Routing happens when the future submits its task. Only a successful standard `CompletableFuture` with an empty Optional qualifies. Nonempty data uses the original executor. Custom futures bypass the experiment. Failed or cancelled reads keep their normal completion behavior. / 処理依頼時に標準の Future が正常完了して空の結果を返したことを確認する。データがあれば従来の実行先を使い、独自の Future は対象外。失敗やキャンセルは通常の完了経路に任せる。
- Reads, generation dependencies, point-of-interest loading, main-thread chunk construction and saves remain under game control. The optimization changes which thread executes two continuations and can affect completion order. Retest on Minecraft upgrades and with other mods that modify these stages. / 読み込み、生成に必要な周辺処理、POI の読み込み、メインスレッドでのチャンク構築、保存は Minecraft に任せる。2 段階の実行スレッドが変わるため完了順は変わり得る。Minecraft 更新時や同じ箇所を変更する他の Mod との併用時は再検証が必要。

## Verification / 検証

Run the [Fabric tests](fabric.md) and the [Java 21 checks](../README.md). The latter exercise both completion orders for the data and POI futures, already completed reads, cancellation, read and mapper failures, executor rejection, nonstandard futures and null input.

[Fabric のテスト](fabric.md)と [Java 21 の検証](../README.ja.md)を実行する。Java 側はデータと POI の完了順、すでに完了した読み込み、キャンセル、読み込み・変換の失敗、実行依頼の拒否、独自の Future、null 入力を検証する。

[The flat-world test](https://github.com/oz-coden/Dust/actions/runs/52492359921/job/162393426857) requested one fresh chunk. Both stages handled 529 empty results inline, avoiding 1,058 worker submissions. The test placed a gold block, flushed saves, checked stored coordinates, waited for unload and requested the same chunk again. The marker survived. Each stage forwarded all nine inputs on the return visit. A separate direct read outside load scheduling left the counters unchanged.

[平坦なワールドでの試験](https://github.com/oz-coden/Dust/actions/runs/52492359921/job/162393426857)では、新規チャンク 1 件の要求で変換・解析の各段階に空の入力が 529 件あり、別の実行先への依頼が計 1,058 回減った。金ブロックを置き、保存の完了と記録された座標を確認してから、アンロード後に同じ場所を読み直した。金ブロックは残り、再訪時は両段階とも 9 件すべてが従来の実行先に渡った。通常のチャンク読み込みの外から行った直接の読み込みは集計に入らなかった。

### Controlling generation order / 生成順の影響

An [unrestricted control run](https://github.com/oz-coden/Dust/actions/runs/52493879047/job/162398586599) found 202 different blocks at chunk (-6, 248), including cave vines, even with the switch off in both dimensions. Adjacent feature steps can write into the same chunk. Identical seed and coordinates alone did not produce a deterministic comparison.

[装飾順を指定しない比較](https://github.com/oz-coden/Dust/actions/runs/52493879047/job/162398586599)では、両方ともオフの対照群でも座標 (-6, 248) のチャンクで洞窟のツタを含む 202 ブロックが異なった。周囲のチャンクの装飾処理も同じチャンクに書き込むことがある。シードと座標を揃えるだけでは比較条件を固定できなかった。

The [controlled test](https://github.com/oz-coden/Dust/actions/runs/52494315161/job/162400045277) uses separate dimensions with the normal Overworld generator, seed 0 and structures disabled. It requests the 3×3 neighborhood through `FEATURES` in row order, then requests the center at `FULL`. Only the test specifies this order. The center chunk’s block states, 64 sampled biome positions per section, heightmaps and status matched at all five locations, including the observation warm-up. Two extra off runs at (-6, 248) also matched.

[条件を揃えた試験](https://github.com/oz-coden/Dust/actions/runs/52494315161/job/162400045277)では、通常のオーバーワールドの生成器を使う独立したディメンションを用意した。シードは 0、構造物生成は無効。試験内でのみ、周囲を含む 3×3 チャンクを 1 行ずつ順に装飾段階（`FEATURES`）まで進めてから、中心を最後（`FULL`）まで生成した。観測モードでの準備を含む全 5 地点で、中心チャンクのブロック状態・各セクション 64 地点のバイオーム・高さマップ・生成段階が一致した。(-6, 248) では追加のオフ 2 回も一致した。

| Chunk / チャンク | First / 先に実行 | Off (ms) | On (ms) |
| --- | --- | ---: | ---: |
| (-63, 349) | Off | 1,008.4 | 797.1 |
| (-6, 248) | On | 547.1 | 620.8 |
| (51, 147) | Off | 480.9 | 432.6 |
| (108, 46) | On | 471.8 | 506.9 |

Times include the neighborhood requests through the return of the center chunk. The second run was faster in all four pairs, regardless of mode. The two extra off runs took 582.3 and 663.1 ms. These samples cannot establish a speedup, identical terrain during concurrent exploration or player-visible latency on a Raspberry Pi.

所要時間は周囲への要求開始から中心チャンクの取得まで。4 組ともモードにかかわらず後に実行した方が速かった。追加のオフ 2 回は 582.3 ms と 663.1 ms。これだけでは高速化の有無、並行探索時の地形の一致、Raspberry Pi でプレイヤーが感じる待ち時間は判断できない。
