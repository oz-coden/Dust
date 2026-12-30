# Fabric workload comparison / Fabric サーバーの比較試験

[Server preview / サーバー試作版](fabric.md) · [Gameplay protocol / 実プレイ試験](benchmarks.md)

Use this test to check whether the same work finishes with the same terrain across eleven configurations. No players connect. It measures a scripted burst of new terrain, the work remaining at the end, and an isolated send queue. Player latency, sustained TPS, crash recovery and Raspberry Pi performance require separate tests.

同じ地形を生成して保存するまでの仕事量と結果を 11 構成で比較する。プレイヤー接続なしで、未生成地形の一括要求、残った仕事の完了、独立した送信待ち行列を測る。操作の遅延、継続的な TPS、障害復旧、Raspberry Pi での性能は別途実測する。

## GitHub Actions / CI の範囲

Every pull request to main and every main push keeps the Java checks, simulations, platform builds, Fabric GameTests and JAR checks. Only superseded runs on the same pull request are cancelled. The Fabric job logs its scope in **Select Fabric checks**.

main 宛ての PR と main への push では、Java の検査、シミュレーション、各プラットフォームのビルド、Fabric GameTest と JAR 検査を毎回実行する。同じ PR が更新されると古い実行を中止する。Fabric ジョブの **Select Fabric checks** に実行範囲を表示する。

| Scope / 範囲 | When / 条件 | Additional artifacts / 追加の成果物 |
| --- | --- | --- |
| `build` | Only independent changes such as client rendering, documentation or alpha version bumps. 描画・文書・α版番号などサーバーから独立した変更のみ。 | — |
| `saves` | Server, shared logic, build logic or unclassified paths. サーバー・共通処理・ビルド処理・未分類のパス。 | `dust-saved-terrain` |
| `full` | Manual, weekly, v-prefixed tag, comparison harness changes or unavailable diff. 手動・週次・v で始まるタグ・比較試験本体の変更・差分取得不可。 | `dust-saved-terrain`, `dust-fabric-comparison` |

Before release, select the candidate branch under [Dust → Run workflow](https://github.com/oz-coden/Dust/actions/workflows/ci.yml) and verify the full run for the intended commit. The weekly run targets main on Sundays at 19:17 UTC. See [ci_scope.py](../scripts/ci_scope.py) for exact path rules.

リリース前に [Dust → Run workflow](https://github.com/oz-coden/Dust/actions/workflows/ci.yml) で候補ブランチを選び、対象コミットの全検証の成功を確認する。週次実行は日本時間の月曜 04:17 に main を対象とする。パスの判定条件は [ci_scope.py](../scripts/ci_scope.py) を参照。

## Run / 実行方法

Use a full JDK 25, Gradle 9.9.4 and Python 3.10 or newer. Run from the repository root. Each case uses its own temporary directory and JVM. The runner never opens a configured server world.

JDK 25、Gradle 9.9.4、Python 3.10 以降を用意し、リポジトリのルートから実行する。各構成は新しい一時ディレクトリと JVM を使う。既存のサーバーワールドは開かない。

```sh
gradle --no-daemon -Pfabric :dust-fabric:prepareComparison
python3 scripts/check_saves.py
python3 scripts/compare_fabric.py --rounds 2 --structures --profile
```

The default two rounds reverse the order. Subsequent pairs rotate the first case. Allow 300 seconds per process by default, including startup and shutdown. Use `--timeout` to adjust this limit in seconds. Run on an idle host with enough space for disposable worlds. The JVM sees three processors and uses a 512 MiB initial and 1,536 MiB maximum heap. This is a repeatable test budget. It does not emulate ARM hardware.

既定の 2 周は順序を反転する。さらに繰り返す場合は 2 周ごとに先頭をずらす。起動・終了を含む制限は 1 プロセスあたり既定で 300 秒。`--timeout` で秒数を指定できる。負荷が低く、一時ワールドを置ける空き容量がある環境で実行する。JVM から見えるプロセッサ数は 3、初期ヒープは 512 MiB、最大は 1,536 MiB に固定する。ARM の動作は再現しない。

| Case / 構成 | Enabled / 有効な機能 |
| --- | --- |
| `fabric` | Fabric API and the comparison fixture only. Dust must be absent. / Fabric API と比較用 Mod のみ。Dust の混入は失敗。 |
| `off` | Packaged Dust with all switches off. / 配布用 JAR を読み込み、全機能をオフ。 |
| `noise`, `biomes`, `loads`, `selection`, `palettes`, `uniform`, `blend`, `ranges` | One switch per process. / 各機能を 1 つずつオン。 |
| `all` | All thirteen comparison switches on. Save pacing stays off. / 比較対象の 13 機能を有効にし、先行保存の分散は無効にする。 |

The [range experiment](ranges.md) must handle 3×3 requests. Its 3×3 and 5×5 counts must match those in the combined run, with no fallbacks. A run without a 5×5 request gives no coverage of that path.

[周辺チャンクの集約](ranges.md)では 3×3 の処理実績を必須とする。3×3・5×5 の件数が全オンと一致し、元の処理に戻った件数がゼロであることを確認する。5×5 の要求がない回では、その経路の実行は確認できない。

With structures enabled, the blend-only and combined modes must cover the same eligible volumes and remove the same number of candidates. With structures disabled both counters must stay at zero.

構造物を有効にした比較では、接合のみと全オンで対象領域数・除外した候補数の一致を確認する。構造物を無効にした対照試験では両方のカウンターが 0 のままであることを確認する。

The combined run includes block contact and empty slot trials. The server GameTest checks those paths separately from the terrain workload. The combined run also enables [goal cleanup, walking path search and route reconstruction](mobs.md). The player-free terrain workload and separate save verification expect zero goal cleanup and path activity. The GameTest exercises goal transitions, real walking paths and a separate test-only spawning prototype.

全オンではブロック接触と空きスロットの試験機能も有効にする。これらの動作は地形試験とは別に GameTest で確認する。全オンでは[行動終了時のフラグ解放と歩行経路の探索・復元](mobs.md)も有効にする。地形比較と別枠の保存照合では行動を選択したり経路を探索したりする Mob がいないため、処理件数がゼロであることを確認する。行動の切り替え、実際の歩行経路、検証専用の湧き判定は GameTest で扱う。

The [uniform packing](uniform.md) count in the isolated case must equal the combined count plus the number of palette template hits. Each hit bypasses one pack. A switch cannot claim the same saved allocation twice.

[単一値の変換](uniform.md)の単独実行件数と、併用時の件数にパレット再利用件数を足した値の一致を検査する。再利用 1 件につき変換 1 件を省くため、効果を二重に計上しない。

## What each number covers / 各指標の範囲

1. **Generation.** Use a normal Overworld dimension with seed 0. CI uses `--structures` for natural structures. Omit it to repeat the structure-free control. Warm up at (-120, 450) and finish unloading it. Visit (-63, 349), (-6, 248), (51, 147) and (108, 46). At each center request the nine neighboring feature steps in a fixed order, then the full center chunk. Sum the four wall times.  
   **地形生成。** シード 0 の通常のオーバーワールドを使う。CI は `--structures` で構造物を生成する。省略すると構造物なしの対照試験になる。予熱地点をアンロードし、4 地点を順に要求する。各地点では中心を含む 3 × 3 の装飾処理を固定順で要求してから、中心の完成を待つ。4 地点の経過時間を合計する。
2. **Drain + flush.** Let temporary tickets expire by advancing only the test dimension's chunk manager. Process outstanding tasks, unload neighboring chunks and synchronize storage. This deliberately includes partially generated neighbors that could otherwise wait until shutdown.  
   **残件の処理と保存。** 試験用ディメンションのチャンク管理だけを進めて一時チケットを失効させ、未完了の仕事とアンロードを処理し、保存の同期を待つ。サーバー終了時まで残り得る、生成途中の周辺チャンクもここに含める。
3. **Through flush.** Time the entire interval from the first measured request through the final flush, including marker edits. CPU is process CPU time and GC is the difference in collector-reported elapsed milliseconds. On Linux, `writeBytes` is the change in the process write counter during this interval. It cannot establish SD card wear.  
   **保存完了まで。** 最初の計測地点の要求から目印の設置を含め最後の同期までを連続計測する。CPU はプロセスの CPU 時間、GC はコレクターが報告した処理時間の差分。Linux の `writeBytes` は区間中のプロセス書き込み量の差分であり、SD カードの消耗量とは異なる。
4. **Send.** Separately time 256 calls to Minecraft's candidate selection method after 64 warm-ups. Each input has 512 pending positions and quota one. Verify the returned chunk, remaining set and quota each time. This excludes packet transmission. The selection-only case is a control for terrain timing.  
   **送信候補。** 地形試験の後、送信候補を選ぶメソッドを 64 回予熱して 256 回測る。毎回 512 件待ち、送信枠 1 件で、返却されたチャンクと残りの集合、送信枠を確認する。通信は含まない。送信候補だけをオンにしたときの地形時間の差は、測定のばらつきを見る手掛かりになる。

### Allocations and pauses / 割り当てと GC 停止

The comparison JVM needs HotSpot thread allocation counters. The difference in cumulative allocated bytes covers all JVM threads during the four requests through flush. The server thread is also reported separately in JSON. These figures include short-lived objects and do not measure live heap or RSS. GC totals use the management counters. The maximum pause per run uses JVM GC log pause lines ending in the measured uptime interval (zero if none). The summary reports medians across runs. CI checks measurements for consistency without a speed threshold. The installed mod does not enable GC logging.

比較用 JVM は HotSpot のスレッド割り当てカウンターを使用する。4 地点の要求から保存完了まで、全スレッドで割り当てたバイト数の差分を求める。サーバースレッド分も JSON に記録する。短命のオブジェクトを含み、生存中のヒープ量や RSS は表さない。GC 累計時間は管理 API、最長停止時間は計測区間内に終了した GC ログの Pause 行から取得する（該当なしは 0）。集計値は試行間の中央値。CI は計測値の整合性を検査し、速さに合否の閾値を設定しない。配布 Mod は GC ログを有効にしない。

## Save audit / 保存内容の検査

Only the combined save audit selects [adaptive eager-save pacing](saves.md). A reset inside the test tick clears its start time, so this checks coexistence, not a pressure transition. The timed terrain comparison leaves it off. The server GameTest exercises a controlled burst separately.

保存検査の全機能オン構成で[先行保存の自動制御](saves.md)を選択する。試験中のリセットでその Tick の開始時刻が消えるため、ここでは併用時の整合性を確認する。地形の時間比較では無効のままにし、保存が集中する状況は別途サーバー GameTest で検査する。

`check_saves.py` runs a separate control without structures. With structures enabled it tests Fabric alone, Dust verifying [structure blending](blend.md), palette encodings and uniform indices, palette reuse alone and all switches on. It checks coordinates and groups early records by exact NBT equality after dropping only `xPos` and `zPos` on copies. It compares every saved section and the counts of generation stages, structure starts and structure reference keys across writers. Counts refer to the four measured neighborhoods and exclude warm-up.

`check_saves.py` は構造物なしの対照試験に加え、構造物ありで Fabric 単体・[接合](blend.md)・パレット・単一値の番号の照合・パレット再利用のみ・全機能オンを試す。座標を確認してから、生成初期のレコードの複製から `xPos` と `zPos` だけを外し、NBT の一致で分類する。全セクションの内容、生成段階別の件数、構造物の開始数・参照キー数を構成間で比較する。集計は計測 4 地点の周辺が対象で予熱地点を含まない。

After normal shutdown, the test copies each structure-enabled dimension except the verification pass to a fresh Fabric process without Dust. Before loading the centers, this reader compares all 2,116 records against the original writer's post-flush SHA-256 digest, retaining coordinates and all fields. Compound keys are sorted. List order and tag types matter. The reader then checks the four gold markers and the loaded terrain. See the `dust-saved-terrain` CI artifact. This checks orderly shutdown only.

構造物ありの照合専用試行を除く 3 構成では、正常終了後にディメンションを複製し、Dust 未導入の Fabric で新たに起動する。中心のロード前に全 2,116 件を読み、座標も含む全フィールドの SHA-256 を各保存元の同期直後と照合する。複合タグのキーをソートし、リストの順序とタグ型を保持する。続いて中心 4 地点の金ブロックとロード後の地形を検査する。結果は CI の `dust-saved-terrain` に収録する。電源断からの復旧は対象外。

## Checks and reports / 検証と結果

A successful process must exit cleanly and pass the named GameTest. The test compares decoded saved sections and heightmaps against the in-memory chunks, including a gold block marker at each center. Across cases, the runner compares SHA-256 digests of center block states, biomes and heightmaps, plus the original states under the markers. It checks enabled work counts, four center readbacks and the exact 2,645 region entries after shutdown (529 warm-up and 2,116 measured). Neighbor checks cover record locations and lengths. Only the four centers undergo full content comparison.

プロセスの正常終了と対象の GameTest の合格を確認する。保存データを読み戻し、各中心の金ブロックを含むセクションと高さマップをメモリ上の値と照合する。構成間ではブロック状態・バイオーム・高さマップの SHA-256 と目印を置く前の状態も比べる。機能ごとの処理件数、4 地点の読み戻し、終了後の全 2,645 件（予熱 529 件、計測 2,116 件）の記録位置・長さを検査する。全内容の照合は中心 4 チャンクに限る。

`--profile` adds one unranked run with all switches off. It splits the drain after every two centers to stay within the 2,048-callback limit. [Stage timings](timings.md) can overlap. The Java Flight Recorder samples Java execution every 5 ms during this diagnostic run. Only samples inside generation requests count. The report groups each matching stack by its nearest `net.minecraft.world.level.levelgen` frame. These counts identify candidates for investigation. They are neither exclusive CPU times nor estimates of possible savings.

`--profile` は全オフの診断を 1 回追加する。計測中のコールバック上限 2,048 件を超えないよう、診断だけ 2 地点ごとに残件を処理し、性能比較から除外する。[段階別の計測時間](timings.md)には重複がある。Java Flight Recorder の 5 ms 間隔の実行サンプルから生成要求中のものを選び、各スタックで実行位置に最も近い `net.minecraft.world.level.levelgen` のメソッドを集計する。件数は調査候補を示すもので、メソッド単独の CPU 時間や短縮可能な割合は分からない。

Find `summary.md` and the per-process JSON files in the printed result directory or the `dust-fabric-comparison` CI artifact. The temporary worlds and raw recordings stay out of the artifact. Speed has no pass threshold. Inspect the individual rounds, repeat noisy comparisons and validate on the target hardware before enabling a switch.

出力先に表示されるディレクトリ、または CI の `dust-fabric-comparison` に `summary.md` と各試行の JSON が入る。一時ワールドと記録の生データは含めない。速度で合否を決めず、各周の結果を見て、ばらつきが大きければ再測定し、実機で検証する。
