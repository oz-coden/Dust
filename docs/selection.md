# Chunk send selection / チャンク送信候補の選択

[Server setup / 導入](fabric.md) · [Gameplay comparisons / 実プレイの検証手順](benchmarks.md)

**Experimental. Off in optimized, on in full.** The filter reduces temporary objects when selecting nearby chunks from a large backlog. It still visits every pending key. A smaller allocation count alone cannot establish faster terrain delivery, lower process memory or better tick times.

**試験機能。optimized では無効、full では有効。** 送信待ちの中から近いチャンクを選ぶときに、一時オブジェクトの生成を減らす。待ち集合は毎回すべて走査する。確保量が減っても、地形が届くまでの時間、常駐メモリ、Tick 時間が改善するとは限らない。

## Operator checks / 管理者向けの確認

Use the console or an administrator on a separate test server. The mode applies to all players until changed or restarted. No configuration files or world data are written by the filter.

検証用サーバーで管理者またはコンソールから実行する。モードは全プレイヤーに適用され、変更するか再起動するまで続く。フィルターは設定やワールドへの書き込みを行わない。

| Command / コマンド | Effect / 動作 |
| --- | --- |
| `/dust selection verify` | Compare the ordered keys with the original result and always use the original. A mismatch or probe error switches verification off. / 元の結果で送信しながら候補と順序を照合する。不一致や照合エラー時は自動でオフになる。 |
| `/dust selection` | Show mode, comparisons (`checked`), disagreements or probe errors (`mismatches`) and filtered batches (`applied`). / モード、照合回数、不一致・照合エラーの件数、最適化の適用回数を表示する。 |
| `/dust selection on` | Apply the filter to eligible batches without double computation. / 条件を満たしたときだけ照合なしで絞り込む。 |
| `/dust selection off` | Use the original selection path. / Minecraft 本来の処理に戻す。 |
| `/dust reset` | Clear statistics, including these counters. Keep the selection mode. / ほかの統計と一緒に集計を初期化する。モードは維持する。 |

Start with `verify`. Join with a remote client, explore and inspect the counters. Zero checks mean there is no comparison evidence. Leave the filter off after any mismatch. For performance comparisons run the same route in `off` and `on`, record `applied`, and measure time to usable terrain. Verification performs both computations and adds overhead.

まず `verify` で別端末から参加し、探索後に集計を確認する。`checked=0` なら照合の実績はない。不一致があればオフのままにする。性能比較では `off` と `on` で同じ経路をたどり、`applied` と地形が使えるまでの時間を記録する。`verify` は両方の計算を行うため、速度比較には適さない。

## How it preserves order / 順序を保つ仕組み

With `selection on`, queues of 1–8 entries that fit the current quota use a separate path. It looks up readiness once per key, keeps unavailable entries pending and sorts ready chunks by distance in the same encounter order for ties. It accepts only the exact vanilla fastutil set. The server GameTest compares this path with vanilla. `verify` and the counters in `/dust selection` cover only the large-queue filter. `smallBatches` in `/dust config` counts small-path invocations, including empty results.

`selection on` では送信枠に収まる 1〜8 件の待ち集合に専用処理を使う。バニラと同じ型の集合に限定し、各キーの準備状態を一度確認する。未準備のものは残し、準備済みのものを距離順に並べる。同距離では元の走査順を保つ。小規模処理は GameTest でバニラと比較する。`verify` と `/dust selection` の集計は大規模処理のみが対象。`/dust config` の `smallBatches` は送信可能なものがなかった場合を含む小規模処理の実行回数。

Minecraft 26.4.1 uses a bounded selector for remote connections when the queue exceeds the integer send quota `k`. Dust targets its sequential fastutil set traversal for `1 ≤ k ≤ 9` and at least `max(128, 32 × k)` pending entries. At `k = 9` this means 288 or more. It keeps Minecraft's distance function and collector. Minecraft still tests readiness **after** selection. A missing chunk leaves its slot unfilled and stays pending. Quotas, acknowledgments, packets, generation and saves stay under game control.

Minecraft 26.4.1 でリモート接続の送信待ちが整数の送信枠 `k` を超えたとき、既存の集合を同じ順で走査する。`1 ≤ k ≤ 9` かつ待ち件数が `max(128, 32 × k)` 以上の場合だけが対象。枠が 9 なら 288 件以上。距離計算と選択器は元のものを使う。**候補を決めた後**に Minecraft が送信可否を判定する。準備中のチャンクは待ち集合に残り、空いた枠は補充しない。送信枠、受信確認、パケット、生成、保存にも手を加えない。

The filter skips boxing a packed key only when the collector would reject it. Guava 33.8.0-jre trims its sequential least-k buffer from 2k to k and rejects keys at or beyond its current threshold once full. After 2k offers at distance squared ≤ R, its threshold is at most R. Either an offer was rejected with an already tight threshold, or at least k of those offers reached a trim because fewer than k can be waiting since the last trim. Dust keeps ties and only skips distances **greater** than R. A smaller sampling radius can tighten the next bound only after another 2k qualifying offers.

Guava 33.8.0-jre の逐次選択器は、候補が 2k 件に達すると k 件に絞る。距離の二乗が R 以下のキーを 2k 件渡した時点で、採用の上限は R 以下となる。その途中で 1 件でも拒否されたなら上限はすでに R 以下。すべて受け入れた場合、直近の絞り込み後に追加できるのは k 件未満なので、少なくとも k 件は絞り込みを通過している。Dust は **R より大きい**キーだけをオブジェクトに変換する前に除外する。同距離のキーは順序を保って渡す。次の範囲を狭める際も、改めて 2k 件の裏付けを取る。

These assumptions depend on the game and library implementations. Recheck them on upgrades. Other mods that replace the sender or collector require separate compatibility tests.

この前提はゲームとライブラリの実装に依存するため、更新時に再検証する。送信処理や選択器を変更する他の Mod との併用は未検証。

## Reproduce / 再現

With the [Fabric toolchain](fabric.md), run the ordered comparison, optional measurements, server GameTest and archive check from the repository root.

[Fabric のビルド環境](fabric.md)でリポジトリのルートから実行する。順序の比較、時間と確保量の計測、サーバー上のテスト、配布物の検査を行う。

```sh
gradle --no-daemon -Pfabric :dust-fabric:build :dust-fabric:checkSelection --args=measure
python3 scripts/check_fabric.py
```

Omit `--args=measure` for correctness checks alone. The comparison uses five input families, 512 sets each and 12 quotas, including ties, packed zero, signed overflow and boundary sizes. The Fabric GameTest checks ready chunks and remaining keys on isolated senders. It also forces a disagreement to test automatic shutdown. No client traffic is generated.

計測を省くには `--args=measure` を外す。5 種類の入力、各 512 集合、12 通りの枠で計 30,720 回、順序を含めて比較する。同距離、座標をまとめた値がゼロの場合、符号付き整数のオーバーフロー、件数の境界も含む。Fabric GameTest では独立した送信処理を使い、送信可能なチャンクと待ち集合の残りを照合する。意図的な不一致で自動停止も確認する。実際のクライアントとの通信は行わない。

## Measurements / 測定結果

[One GitHub Actions run](https://github.com/oz-coden/Dust/actions/runs/52489555313/job/162383971060) on Ubuntu 26.04 x64, Temurin 25, 384 MiB maximum heap. The harness warms up for 10,000 selections, then rotates eight deterministic inputs and alternates execution order for nine rounds. Each column gives the median per-call mean for that path. Thread CPU time excludes network, readiness checks and the mixin wrapper. Bytes are allocations on the calling thread. The harness measures both paths even outside the eligibility limits.

[GitHub Actions での 1 試行](https://github.com/oz-coden/Dust/actions/runs/52489555313/job/162383971060)。Ubuntu 26.04 x64、Temurin 25、最大ヒープ 384 MiB。1 万回のウォームアップ後、固定した 8 入力を順に使い、先に実行する側を交互に替えて 9 回測定する。各列の値は、各回の呼び出し当たりの平均値の中央値。CPU 時間は選択部分のみで、通信・送信可否の判定・Mixin の呼び出しを含まない。バイト数は呼び出しスレッドでのメモリ確保量。対象外の条件でも両方式を測る。

| Shape / 配置 | Keys / 待ち | Quota / 枠 | Eligible / 対象 | CPU ns, original → filter | Bytes, original → filter |
| --- | ---: | ---: | --- | ---: | ---: |
| 1 · Scatter / 分散 | 128 | 1 | Yes | 1,184 → 721 | 3,472 → 806 |
| 1 · Scatter / 分散 | 1,024 | 9 | Yes | 19,402 → 17,058 | 25,072 → 5,015 |
| 2 · Line / 直線 | 1,024 | 9 | Yes | 19,995 → 19,147 | 25,072 → 5,390 |
| 4 · Ring / 環状 | 1,024 | 9 | Yes | 18,259 → 17,343 | 25,072 → 4,793 |
| 1 · Scatter / 分散 | 1,024 | 32 | No | 25,945 → 29,281 | 25,616 → 12,030 |
| 2 · Line / 直線 | 1,024 | 32 | No | 27,761 → 30,139 | 25,616 → 12,753 |
| 4 · Ring / 環状 | 1,024 | 32 | No | 23,983 → 27,450 | 25,616 → 12,021 |

The 32-slot case used more CPU in all three layouts. Even inside the trial range, timings varied. For 288 keys in a line and nine slots, three separate Linux x64 JVMs (Temurin 25.0.5.1, `-XX:ActiveProcessorCount=2 -Xmx384m`) measured 16,999 → 15,083, 4,671 → 13,029 and 5,971 → 11,207 ns. The CI run measured 3,440 → 3,083 ns. Treat the cutoffs as experimental. The frequency of qualifying batches and the benefit in real play on Raspberry Pi remain unknown.

枠 32 の場合は 3 配置とも CPU 時間が増えた。試験対象内でも結果はばらつく。直線配置の 288 件・枠 9 では、Linux x64 で JVM を 3 回起動して測ると、16,999 → 15,083、4,671 → 13,029、5,971 → 11,207 ns だった。上記 CI では 3,440 → 3,083 ns。境界値は暫定で、Raspberry Pi での実プレイ中に対象条件を満たす頻度と効果は未確認。

## Remote batch limit / リモート接続の送信上限

Alpha 54 adds an opt-in limit for each remote player's chunk selection call. For a test world, start with this `config/dust.yml` and compare against the same file with a zero limit.

```yaml
preset: optimized
feature.selection: true
network.sendLimit: 2
```

The range is 0–64. Zero is the default for every preset, including full. The cap only applies in selection ON mode. It can lower the number of keys considered for a batch but cannot increase the vanilla quota. Minecraft still handles distance ordering, unavailable keys, acknowledgements and remaining credit. A nearby unavailable chunk may delay other chunks. This does not throttle generation or impose a server-wide bandwidth budget. In-memory connections, OFF and VERIFY keep their original quota.

`/dust config` shows `limitedBatches`, the number of times a pending queue and its available quota both exceeded the limit. The counter includes selections that produced no ready chunks. Use `/dust reset` to clear the selection counters. Check delivery times alongside tick times before enabling the limit. Disabling the selection hook in `dust-hooks.yml` prevents the limit from taking effect.

α54 では、リモート接続のプレイヤーごとに1回の送信候補数を制限できる。上記の例を検証用ワールドで試し、上限を0にした場合と比較する。範囲は0〜64。full を含む全プリセットで既定値は0（無制限）。selection が on のときだけ、ゲーム側の送信枠を超えない範囲で候補を減らす。距離順の選択、未準備の候補、受信確認、残りの送信枠は引き続きゲーム側が扱う。近くに未準備のチャンクがあると周辺の配信が遅れることがある。生成速度やサーバー全体の帯域は制限しない。ゲーム内のメモリ接続と off・verify は対象外。

`/dust config` の `limitedBatches` は、送信待ち件数と送信枠がともに上限を超えて選択数を制限した回数。送信可能な候補が0件でも数える。`/dust reset` で選択統計を初期化する。導入の判断には処理時間と地形の受信時間を併用する。起動時に selection フックを外すと制限も無効になる。
