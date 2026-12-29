# Terrain noise / 地形ノイズ

[Fabric server preview / 導入手順](fabric.md) · [Gameplay benchmarks / 実プレイ試験](benchmarks.md)

**Experimental and off at startup.** Minecraft adds several layers of noise to a grid when generating new terrain. For some layers the 25 columns share the same 49 heights. Dust calculates the vertical coordinates, interpolation weights and displacements 49 times per layer instead of 1,225. All 1,225 contributions still reach the grid in the original order.

**試験機能。起動時は無効。** Minecraft は新しい地形を作るとき、格子上に複数のノイズを重ねる。一部の層では 25 列が同じ 49 段の高さを使う。Dust は各層で高さ方向の座標、補間係数、変位の計算を 1,225 回から 49 回にまとめる。格子への加算は元の順序で全 1,225 点に行う。

## Controls / 操作

Try this on a disposable test world. Start verification, generate new Overworld terrain, then read the report. Changing mode starts a new report. A call already in progress finishes in its original session. `/dust reset` clears counters and keeps the effective mode.

検証用ワールドで照合を開始し、オーバーワールドの未探索地点へ進んでから集計を見る。モードを指定するたびに新しい集計が始まる。実行中の処理は切り替え前の集計に属する。`/dust reset` は現在有効なモードを保って集計を初期化する。

| Command / コマンド | Effect / 動作 |
| --- | --- |
| `/dust noise verify` | Compute a separate candidate starting from the same accumulator. Keep Minecraft's result. / 加算前の値を複製して別に計算し、ワールドには Minecraft の結果を使う。 |
| `/dust noise` | Show mode, ordinary and smeared Perlin volume counts (`plain`, `smeared`) and mismatched volumes (`mismatches`). / モード、通常・高さ補正付きの処理回数と不一致のあった層の数を表示する。 |
| `/dust noise on` | Use Dust on eligible calls without a second calculation. / 対象の計算を Dust で実行する。二重計算と照合は行わない。 |
| `/dust noise off` | Delegate all calls to Minecraft. / 全処理を Minecraft に任せる。 |

In `verify`, any difference in the raw float bits disables the session. Keep it off if a mismatch occurs. A zero counter means that path remains untested. Recheck after changes to mods that affect noise generation. Another mod can change the same methods even when class names match. Turning the switch off affects future calculations only.

`verify` では浮動小数点のビット列が 1 点でも異なると自動で停止する。不一致が出たら無効のままにする。件数が 0 の処理は未検証。同じクラスでも他の Mod が処理を変更できるため、地形生成に関わる Mod を変更したら再照合する。無効化しても、すでに生成した地形は元に戻らない。

## Scope / 対象範囲

The hook covers `PerlinNoise.addToVolume` and `SmearedPerlinNoise.addToVolume` on Minecraft 26.4.1. It requires the exact game classes, a standard or scoped density buffer of 1,225 elements, a 5 × 49 × 5 grid with block steps 4 × 8 × 4, horizontal scale in (0, 64], vertical scale in (0, 1/16] and finite amplitude. Other calls, including re-entry, follow the original path.

対象は Minecraft 26.4.1 の上記 2 クラスそのもの。長さ 1,225 の標準またはスコープ付きバッファ、5 × 49 × 5 の格子、4 × 8 × 4 ブロック間隔、水平倍率 (0, 64]、垂直倍率 (0, 1/16]、有限の振幅に限定する。再入時や対象外の呼び出しは元の処理を使う。

At this vertical scale the lattice coordinate advances by at most half a cell per sample. Dust reuses the eight corner gradients within runs in the same cell. It calls Minecraft's coordinate wrapping, smoothing, height adjustment and interpolation functions. The worker keeps four 49-element numeric arrays and allocates a 1,225-float comparison buffer only on first verification. No terrain data is written to disk by the experiment.

この垂直倍率なら、隣の高さまでの移動量は格子間隔の半分以下。同じ区間にある間は 8 頂点の勾配計算を再利用する。座標の折り返し、平滑化、高さ補正、補間には Minecraft の関数を使う。ワーカーごとに 49 要素の数値配列を 4 本持ち、初回の照合時だけ比較用の float 配列 1,225 要素を追加する。この機能による地形データの追加書き込みはない。

## Checks / 検証

The Fabric GameTest compares all block states and biomes at 98,304 positions, heightmaps and chunk status at (51, 147) with noise off, verifying and on. Other switches stay off for this comparison. The test requests neighboring features in a fixed order, uses seed 0 with the normal Overworld generator and disables structures. It also exercises wrapped coordinates, the scale boundary, delegation and a forced sign-bit mismatch at the last sample.

Fabric GameTest はチャンク (51, 147) を 3 モードで生成し、98,304 地点のブロック状態・バイオームと高さマップ・生成状態を照合する。他の試験機能は無効にし、近隣の装飾の要求順を固定する。シード 0、通常のオーバーワールド生成器で構造物は無効。遠方での座標の折り返し、倍率の境界、対象外の処理、最後の 1 点で符号ビットだけが異なる場合も調べる。

## Layer CPU time / 各層の処理にかかった CPU 時間

The test mod records the noise object, coordinates, scales, amplitude and starting accumulator for **every** 5 × 49 × 5 layer in chunks (-63, 349), (-6, 248), (51, 147) and (108, 46). The [first CI run](https://github.com/oz-coden/Dust/actions/runs/52509866051) captured 386 calls. With Dust on, 210 ordinary and 56 smeared layers took the new path. All 120 other calls stayed in the timing.

テスト専用 Mod が 4 地点の 5 × 49 × 5 の全層について、ノイズのインスタンス、座標、倍率、振幅、加算前の値を記録する。[初回の CI](https://github.com/oz-coden/Dust/actions/runs/52509866051) では合計 386 回のうち通常の 210 回と高さ補正付きの 56 回で新しい処理を使った。元の処理を使った残り 120 回も計測に含めた。

| Workload / 対象 | Off (ms) | On (ms) | Reduction / 短縮率 | On faster / 短縮した組 |
| --- | ---: | ---: | ---: | ---: |
| 386 layer calls / 386 回分の合計 | 7.518 | 5.434 | 27.7% | 8 / 8 |

These are median thread CPU times with Dust installed, six warm-up pairs and eight measured pairs in alternating order. Each pair starts with identical input copies and checks all 472,850 output values bit for bit. The timer excludes copying and comparison. The checks fail on output or counter differences. Timing has no pass threshold.

どちらも Dust を導入し、実行順を交互に入れ替えて 6 組の予熱後に 8 組を計測した。表は各モードのスレッド CPU 時間の中央値。毎回同じ入力を複製し、全 472,850 点の出力をビット単位で照合する。複製と照合は計測外。出力や処理件数が異なれば試験は失敗する。速度は合否の条件に含めない。

This measures one part of terrain generation. The run does not establish an improvement in total chunk latency, tick time or Raspberry Pi performance. Use the [gameplay protocol](benchmarks.md) to compare against Fabric without Dust.

測定対象は地形生成の一部。チャンク生成全体の待ち時間、Tick 時間、Raspberry Pi での改善幅は未測定。Dust を入れていない Fabric との比較には[実プレイ試験](benchmarks.md)を使う。
