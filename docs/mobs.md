# Mob goals and paths / Mob の行動選択と経路探索

[Fabric setup / 導入](fabric.md) · [Benchmark protocol / 性能検証手順](benchmarks.md)

The `goals`, `walk` and `paths` experiments start **off** and operate independently. They target Minecraft 26.4.1 and preserve AI frequency, search limits and save policy.

`goals`、`walk`、`paths` は個別に切り替えられ、起動時はすべて**無効**。Minecraft 26.4.1 を対象とし、AI の実行頻度、経路の探索上限、保存方針は変えない。

## Entity activity / エンティティ処理

`/dust entities start` starts an independent, server-thread capture. A second start during capture keeps the counts. Use `/dust entities` to read them. `/dust entities stop` or 1,200 tick ends freeze the report until a new capture. `/dust reset` and server restarts stop and erase it. A capture can include partial ticks. No samples are written to disk by Dust.

`/dust entities start` でサーバースレッドの計測を開始。計測中の再実行では集計を維持する。`/dust entities` で表示し、`/dust entities stop` または 1,200 回目の Tick 終了で集計を確定。次の計測まで結果を保持する。`/dust reset` とサーバー再起動で計測を停止して結果を消去する。開始・終了時の Tick は一部だけを含む場合がある。Dust は計測データをディスクに書き込まない。

| Field | What is counted | 集計対象 |
| --- | --- | --- |
| `ticks` | Server tick ends observed | 計測中に終了した Tick |
| `scans` | Block updates that reached the navigation set after the collision shape check | 衝突形状の変化により Mob の走査に進んだブロック更新 |
| `checks` / `matches` | Calls to `shouldRecomputePath` in those scans and true results, including requests that may be deferred | 走査中の経路再計算判定と、そのうち条件を満たした回数。再計算は延期される場合がある |
| `aiSteps` | Entries into `Mob.serverAiStep` | Mob の AI 処理に入った回数 |
| `mobReads` / `repeats` | Mob calls through `LivingEntity.getAttributeValue` and consecutive reads of the same Mob and attribute holder within one tick | Mob の属性参照と、同一 Tick の直前の Mob 参照と個体・属性の両方が一致した回数 |
| `values` / `clean` | All `AttributeInstance.getValue` calls and those already clean, including non-Mob callers | Mob 以外も含む属性値取得と、Minecraft が計算済みの値を使えた回数 |

A repeated lookup can cross an attribute mutation. Reusing a previous number would then be incorrect. These counters observe Minecraft’s own reads and decisions, including its dirty flag. They do not measure elapsed time or change AI frequency. The previous Mob and key are held for at most the current tick.

同じ属性を続けて読んでも、途中で値が変わることがある。前回の数値をそのまま使うと誤るため、Minecraft の判定と属性の更新フラグを観測する。各値は回数であり、処理時間は示さない。AI の実行頻度は変えない。直前の Mob と属性への参照は最長でもその Tick の終了まで保持する。

## Controls / 操作

| Command | Count / 集計 |
| --- | --- |
| `/dust goals` | Nonempty cleanup passes and occupied flags inspected. / 空でない表の処理回数と確認した使用中のフラグ数。 |
| `/dust walk` | Classified columns and cells on cache misses. / キャッシュにない位置で判定した列数とマス数。 |
| `/dust paths` | Reconstructed paths and total nodes. / 復元した経路の本数とノードの合計数。 |

Append `verify` to compare each eligible result while using Minecraft's answer. A mismatch stops that experiment and increments `mismatches`. Check for nonzero work, `mismatches=0` and the expected mode. Use `on` for a separate performance trial or `off` to stop. Each mode selection starts fresh counters. `fallback` counts calls delegated while enabled. `/dust reset` clears measurements and keeps the effective modes.

末尾に `verify` を付けると、対象ごとに照合し、Minecraft の結果を使う。不一致を検出した機能は停止し、`mismatches` に記録する。処理件数が増え、`mismatches=0` で、照合モードが継続していることを確認する。性能測定は別に `on` で行い、停止は `off`。モード指定ごとに集計が始まる。`fallback` は有効中に元の処理に任せた回数。`/dust reset` は現在の動作モードを保ち、計測値を消去する。

## Goal selection / 行動選択

After stopping goals and before starting new ones, Minecraft releases control flags held by stopped goals. Dust scans MOVE, LOOK, JUMP and TARGET in enum order, tests each occupied flag with the selector's predicate and records removals in a bit mask. It reuses one view per eligible selector. It never reuses a decision or changes priorities, callback order or tick frequency.

Minecraft は行動の終了後、次の行動を開始する前に、終了した行動が使っていたフラグを解放する。Dust は MOVE、LOOK、JUMP、TARGET を列挙順に調べ、使用中の各フラグを元の判定式に渡して解放対象をビットで記録する。行動選択器ごとに表へのアクセス用オブジェクトを 1 個使い回す。判定結果は持ち越さず、優先度、呼び出し順、実行頻度を維持する。

Empty maps bypass the experiment. Unexpected map implementations, custom wrapped goals and unrecognized predicates fall back to the original removal operation. In `verify`, Dust applies its mask to a copy, runs Minecraft on the real map and compares both the change indicator and the identity of each remaining owner. Verification repeats the running-state check. Leave this off with mods that add side effects to that check.

空の表は集計対象外。表の実装が異なる場合、独自の WrappedGoal や認識できない判定式を使う場合は元の処理に戻す。`verify` では表のコピーに解放処理を適用し、実際の表には Minecraft の処理を使う。変更の有無と残った各行動の参照先を照合する。実行中かどうかの判定は照合時に複数回行うため、ここに副作用を追加する Mod と併用する場合は無効のままにする。

GameTest covers all 81 absent, running and stopped flag combinations, a 32-step priority and control trace, and 32 pig selectors with a scripted goal. Allocation and CPU samples cover 0–4 goals including one that repeatedly stops and restarts. JVM compilation can change both metrics. Compare separate processes and measure server ticks before drawing gameplay conclusions.

GameTest では 4 フラグがそれぞれ未使用・実行中・終了済みになる全 81 通り、優先度や制御条件が変わる 32 ステップ、試験用の行動を加えたブタ 32 体の行動選択器を検査する。行動数 0〜4 の計測には停止と再開を繰り返すケースも含む。JVM のコンパイル状況で確保量と CPU 時間が変わるため、別プロセスでの比較とサーバー全体の Tick 計測を併用する。

## Walking path search / 歩行経路の探索

On a cache miss, Minecraft normally collects cell types into a set. When the standard `WalkNodeEvaluator` checks a 1×1 footprint one or two cells high, Dust can compare the types directly and reuse the foot cell. It preserves enum order, fence and rail precedence, negative costs, ties and the open-foot exception. Minecraft owns the cache and its lifetime. Dust retains no cell results between calls.

Minecraft は未判定の位置で、Mob が占めるマスの種類を集合に集める。標準の `WalkNodeEvaluator` が底面 1×1、高さ 1〜2 マスを調べる場合、Dust は種類を直接比較して足元の判定を再利用する。列挙順、柵と通れないレールの優先順位、負のコスト、同点、足元が空いているときの例外を維持する。キャッシュとその破棄は Minecraft が管理し、Dust は次の呼び出しに判定結果を持ち越さない。

Open doors, closed wooden doors and rails require extra checks. Dust delegates these columns and counts them in `fallback`. Other sizes and subclasses bypass the experiment. The adapter redirects one call in the 26.4.1 cache miss handler. A conflicting redirect from another mod can prevent startup even with this switch off. Mods changing path costs, terrain queries or Minecraft's reducer may invalidate the shortcut. Leave it off with such mods. The checks cover Minecraft's standard behavior.

開いたドア、閉じた木のドア、レールがあれば列全体を元の処理に任せ、`fallback` に数える。対象外の大きさと派生クラスは集計対象外。26.4.1 のキャッシュにない位置を処理するメソッドで、1 か所の呼び出しを差し替える。他の Mod が同じ呼び出しを差し替えると、無効時でも起動時に競合し得る。通行コストや地形の取得、列の判定を書き換える Mod との併用では無効のまま使う。検証対象は Minecraft 標準の挙動。

The GameTest checks every ordered pair of cell types for a cow with four door settings. It also compares pig and cow searches with one and two targets on open, obstructed and blocked routes, including combined use with `paths`. When switching layouts within one tick, the test invalidates the changed cells in the level cache and checks every required opening. A forced discrepancy checks automatic shutdown. `Dust walk mob=` lines measure 16 whole 40-block searches per sample with `paths` off. Each layout uses six warm-up pairs followed by eight measured pairs in alternating order. Route comparisons run outside the timer.

GameTest ではウシを使い、上下の全組み合わせをドアの設定 4 通りで検査する。ブタとウシが 1 または 2 地点を目標に直進・迂回・行き止まりの経路を探索し、`paths` との同時使用も照合する。試験中は同じ Tick 内で壁を作り替えるため、変更したマスのキャッシュを試験側で無効にし、迂回経路が各開口部を通ることも確かめる。意図的に不一致を起こして自動停止も確かめる。`Dust walk mob=` のログは `paths` を無効にし、40 ブロック先までの探索全体を 16 回ずつ測る。条件ごとに順番を交互に入れ替え、6 組予熱してから 8 組計測する。経路の照合時間は含まない。

## Paths / 経路復元

Minecraft selects the last node. Dust counts the predecessor chain and fills a fresh mutable list from the back. This avoids shifting the existing entries on each insertion at the front. Routes over 4,096 nodes use the original routine. Verification compares every node by identity in order, the target, reachability, cursor and raw distance bits.

Minecraft が終点を選んだ後、前のノードをたどって長さを数え、新しい変更可能なリストを末尾から埋める。先頭に挿入するたびに既存の要素を移動する処理を省く。4,096 ノードを超える経路は元の処理で復元する。照合時は全ノードの参照と順番、目標、到達可否、次に進む位置、残り距離のビット列を比べる。

## GameTest only · Spawning / GameTest 限定の湧き判定

**Excluded from the server JAR.** A prototype reuses a single player snapshot per scan. Results vary with JVM optimization. In one 16-candidate test with five players the median allocation rose from 408 to 512 bytes per scan. A local run limited to the C1 compiler also showed additional allocations with the hook installed and the experiment off. The hook lives only in the test mod, with no production command. Reproduce the diagnostic with the Fabric GameTest task and inspect the `Dust spawning` lines alongside `Dust paths`.

**配布 JAR には含まれない。** 1 回の走査でプレイヤー一覧を使い回す試作は、JVM の最適化状況で結果が変わった。5 人・候補 16 件の試験では、1 走査の確保量の中央値が 408 バイトから 512 バイトに増えた回がある。C1 コンパイラに限定した手元の試験では、機能を無効にした状態でも処理を差し込む負荷が観測された。検証用 MOD に隔離し、本番用コマンドは提供しない。Fabric GameTest タスクのログで `Dust spawning` と `Dust paths` を確認できる。

On the server thread, a scan with the standard `ObjectArrayList` output and 1–8 players can copy player references once in iteration order. Each candidate still uses Minecraft's live spectator and distance checks. The array expires when the scan returns. Unexpected output types or player counts use the original predicate. The scan assumes stable membership during this synchronous call. A count check cannot detect replacement at the same size or a custom proximity rule.

サーバースレッドで通常の `ObjectArrayList` に候補を集めるとき、1〜8 人分のプレイヤー参照を走査順に一度だけ取得する。観戦状態と距離は候補ごとに Minecraft がその時点の値で判定する。一覧を次の走査に持ち越さない。対象外の出力先や人数では元の判定を使う。同期処理中に参加者が入れ替わらないことを前提とする。人数が同じままの交代や、他の Mod による判定の変更は人数の確認だけでは検出できない。

## Evidence / 検証方法

The Fabric GameTest checks reachable and partial walking paths, separate mutations, fallback and a deliberate verification mismatch. Spawn tests compare chunk identity and order with one and five test players, spectators and distances just inside and exactly at 128 blocks. With JVM counters available, the log records thread CPU time and allocation for fixed chains and repeated spawn scans. Each series warms up for six pairs and measures eight, alternating the order. Compare within each pair. These measurements cover only the selected operations. The [terrain workload](comparison.md) does not exercise active mobs.

Fabric GameTest で歩行経路の到達と途中終了、リストの独立性、対象外の処理、意図的な不一致を検査する。湧き候補はテスト用プレイヤー 1 人と 5 人、観戦者、128 ブロックの直前と境界上で、チャンク参照と順番を比べる。JVM の計測機能が使える場合、固定経路と反復走査のスレッド CPU 時間とメモリ確保量を出力する。実行順を交互に入れ替えて 6 組予熱し、8 組を対ごとに比較する。測定範囲は各操作に限る。[地形比較](comparison.md)では活動中の Mob を扱わない。
