# Biome generation / バイオーム生成

[Fabric setup / 導入](fabric.md) · [Timing stages / 詳細計測](timings.md) · [Gameplay tests / 実プレイ試験](benchmarks.md)

**Experimental, off at startup.** Minecraft 26.4.1 expands coarse biome samples into a biome for each block. Near a boundary, several blocks can reuse the same squared distances along each axis. Dust does this inside a single interpolation cell. It leaves the noise samples, uniform fills and terrain rules to Minecraft.

**試験機能。起動時は無効。** Minecraft 26.4.1 は粗い格子上のデータから各ブロックのバイオームを決める。境界付近では複数のブロックで各軸の距離の二乗が共通になる。Dust は同じ区画内でこの計算結果を使い回す。元のデータ生成、単一バイオームの一括処理、地形生成のルールは Minecraft に任せる。

## Controls / 操作

Use a disposable world. Leave the other experiments off. The console and players with administrator command permission can change the mode across all dimensions.

検証用ワールドで他の試験機能をオフにして使う。コンソールまたは管理コマンド権限のあるプレイヤーが操作できる。全ディメンションに適用される。

| Command / コマンド | Effect / 動作 |
| --- | --- |
| `/dust biomes verify` | Compare every eligible choice with Minecraft and keep the original fill. A mismatch disables verification. / 各判定を照合し、書き込みは Minecraft に任せる。不一致が出ると自動でオフになる。 |
| `/dust biomes` | Report the mode, completed mixed cells, affected blocks and mismatches. / モード、処理した混在区画数、対象ブロック数、不一致数を表示する。 |
| `/dust biomes on` | Use Dust's choices without double computation. / 照合を省き、Dust の計算結果を使う。 |
| `/dust biomes off` | Restore the original fill and stop counting. / 元の処理に戻して集計を止める。 |

Start in `verify` and generate new terrain. Check the report before changing mode. Zero blocks means no comparison took place. Leave it off after any mismatch. Each mode command clears the report. `/dust reset` clears counters and keeps the effective mode. A cell in progress keeps its original session. Recheck after changes to mods that affect biome resolution.

まず `verify` で未探索の地形を生成し、切り替える前に集計を読む。`blocks=0` なら照合実績はない。不一致が出たらオフのままにする。モード指定のたびに集計はリセットされる。`/dust reset` は現在のモードを維持して統計を消す。処理中の区画は開始時の設定と集計先を使う。バイオーム判定に関わる Mod を変更した場合は再検証する。

## Calculation / 計算範囲

A full cell has 4 × 4 × 4 blocks and eight candidate corners. Computing three squared components per candidate per block takes 1,536 squares. Dust precomputes four values per axis per corner, or 96 squares, including for cells clipped by section edges. It still compares all eight candidates in order, adds X then Y then Z, keeps the first winner on ties and inserts palette entries in the original order. Each worker reuses 96 doubles and eight integer keys. No chunk, biome or world references are retained in that storage.

1 区画は最大 4 × 4 × 4 ブロックで、各ブロックに 8 候補がある。全体では通常 64 × 8 × 3 = 1,536 回の二乗を行う。Dust は各候補の各軸について 4 通りを先に求めるため、セクション端で区画が欠ける場合も含めて 96 回になる。8 候補の比較順、X・Y・Z の加算順、同距離なら先の候補を選ぶ規則、パレットへの登録順を維持する。ワーカーごとに double 型 96 個と int 型 8 個を再利用し、ここにワールドやチャンク、バイオームへの参照は保存しない。

## Verification / 検証

The Java 21 checks compare 262,144 choices with direct evaluation, including exact and near ties. The [Fabric GameTest](fabric.md) checks all 4,096 block positions per section and compares the encoded biome palettes for the paired fills. It also checks uniform sections, re-entry, command permissions, reset and an injected mismatch.

Java 21 の試験では、同距離やわずかな差を含む 262,144 地点で直接計算と照合する。[Fabric GameTest](fabric.md) ではセクションごとに全 4,096 地点と、比較対象のバイオームパレットを符号化したバイト列を照合する。単一バイオーム、再入、権限、リセット、意図的に不一致を起こしたときの動作も検証する。

With [feature requests in a fixed order](loads.md), the test generates chunk (-63, 349) separately in `off`, `verify` and `on` with load dispatch off. It compares the center chunk's block states, biomes, heightmaps and status. The two active modes each covered 6,843 mixed cells and 217,040 block decisions across the neighborhood. These counts include neighboring chunks.

[装飾の要求順を揃え](loads.md)、読み込みの最適化をオフにして、チャンク (-63, 349) を `off`・`verify`・`on` で個別に生成する。中心のブロック状態、バイオーム、高さマップ、生成段階を照合する。周辺を含めると、照合と最適化の各モードで 6,843 区画、217,040 ブロックが対象になった。

## Section CPU time / セクション生成の CPU 時間

[Fabric GameTest on GitHub Actions](https://github.com/oz-coden/Dust/actions/runs/52503761268/job/162431993312) · Minecraft 26.4.1 · Temurin 25 · Ubuntu x64

Each value is the median server-thread CPU time for 96 calls to `fillSection`, including palette creation and filling. The same JVM alternates which mode runs first. Six warm-up pairs precede eight measured pairs for each workload. The reduction compares the two medians before rounding. The harness compares every output outside the timed loop.

表はセクション 96 個分の `fillSection`（パレット作成・設定を含む）にかかったサーバースレッドの CPU 時間の中央値。同じ JVM で先に実行するモードを交互に変え、各条件で準備 6 組の後に 8 組を測定した。短縮率は丸める前の中央値同士の比較。出力の照合は毎回、測定の外で行う。

| Input / 入力 | Affected blocks / 対象ブロック | Off (ms) | On (ms) | Reduction / 短縮率 |
| --- | ---: | ---: | ---: | ---: |
| Four generated chunks / 生成した 4 チャンク | 40,160 | 2.570 | 1.663 | 35.3% |
| One plane / 平面の境界 1 枚 | 98,304 | 6.014 | 3.758 | 37.5% |
| Eight distinct corners / 各頂点が別のバイオーム | 393,216 | 22.568 | 12.678 | 43.8% |

The first row replays the cached biome inputs from chunks (-63, 349), (-6, 248), (51, 147) and (108, 46), seed 0, normal Overworld noise and structures disabled. The test checks the replay against the generated sections first. Only the test mod captures these inputs. The other rows use deliberately constructed boundaries.

1 行目は通常のオーバーワールド生成器でシード 0、構造物なしの 4 地点から取得した判定用データを再利用した。座標は (-63, 349)、(-6, 248)、(51, 147)、(108, 46)。再計算が元のセクションと一致することを先に確認する。入力を取り出す処理はテスト専用。残り 2 行は境界の形を人工的に決めた比較。

In this run, `on` took less CPU time in all eight terrain pairs. A separate local run with the JVM limited to first-tier compilation was noisier, with five wins in eight pairs. These comparisons use Dust in both modes. They exclude sampling the noise grid, constructing the resolver, other generation stages, scheduling, saving and sending. They cannot predict total generation time, server tick latency or Raspberry Pi performance. Use the [gameplay protocol](benchmarks.md) for those comparisons.

上記の CI では通常地形を使った 8 組すべてで `on` が短かった。JVM のコンパイルを第 1 段階に制限した別のローカル試験では、ばらつきが大きく 8 組中 5 組で短かった。どちらのモードでも Dust を読み込んでいる。格子データの生成、判定器の構築、他の生成段階、スケジューリング、保存、送信は計測範囲外。チャンク全体の所要時間、Tick の遅延、Raspberry Pi の性能を評価するには[実プレイ試験](benchmarks.md)が必要。
