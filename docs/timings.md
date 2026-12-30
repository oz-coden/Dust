# Chunk timings / チャンク処理の詳細計測

[Server setup / 導入](fabric.md) · [Benchmark protocol / 性能検証](benchmarks.md)

## Inspect individual ticks / Tick ごとの内訳

On a dedicated Fabric server, run `/dust trace start`, reproduce a delay, then run `/dust trace stop`. The report shows the longest completed tick. `/dust trace` shows the current or frozen report and `/dust trace 12` selects the twelfth valid sample. The trace works independently of `/dust timings` and the optimization switches. Only the console and operators with admin command permission can use it.

Fabric 専用サーバーで `/dust trace start` を実行し、遅延を再現してから `/dust trace stop` で最長 Tick の内訳を確認する。`/dust trace` で計測中または停止後の結果を表示し、`/dust trace 12` で有効なサンプルの12番目を選択できる。`/dust timings` や最適化スイッチとは独立している。コンソールと管理コマンド権限のあるプレイヤーだけが使用できる。

| Field / 項目 | Measurement / 計測対象 |
| --- | --- |
| `#`, `serverTick` | One-based sample number and the server counter at the Fabric start callback / 1から始まるサンプル番号と開始イベント時のサーバーカウンター |
| `ms`, `cpuMs` | Elapsed time and server-thread CPU time in milliseconds. Missing CPU time is `n/a`. / 経過時間とサーバースレッドの CPU 時間。単位は ms、取得不能時は `n/a` |
| `level`, `entities` | World tick remainder and entity list iteration / ワールド更新の残りとエンティティリスト走査 |
| `chunks`, `distance` | Chunk cache tick remainder and distance manager updates / チャンク管理の残りと距離管理の更新 |
| `simulation`, `broadcast`, `tracking` | Chunk simulation including spawning, changed chunk broadcasts and entity tracking updates / スポーンを含むチャンク更新、変更通知、エンティティ追跡の更新 |
| `unload`, `eager_save`, `autosave` | Unload processing, eager save passes and server autosave / アンロード処理、先行保存、自動保存 |
| `connection`, `send`, `other` | Connection tick, chunk sender passes and all remaining tick time / 接続処理、チャンク送信処理、その他の時間 |
| `saveQueue`, `sendQueue` | Largest queue observed at entry to one eager save pass or one player's send pass. Zero means empty, −1 means no pass. / 先行保存とプレイヤー別送信の各処理開始時に観測した待ち件数の最大値。空なら0、呼び出しなしは−1 |

Stage times charge only the innermost measured method on the server thread. They sum to the tick duration before rounding and include waits within the methods. Background CPU time, client latency and work between ticks are outside this breakdown. Queue sizes do not measure completed writes or deliveries. Compare like workloads with tracing enabled on both sides.

各処理の経過時間はサーバースレッドで計測中の最も内側の処理にだけ加算する。処理中の待機を含み、丸め前の合計は Tick の経過時間に一致する。別スレッドの CPU 時間、クライアントの遅延、Tick 間の処理は対象外。待ち件数から保存・送信の完了数は分からない。比較時は両条件で計測を有効にし、同じ負荷をかける。

A capture stops after 1,200 ticks including discarded samples (`dropped`, e.g. unbalanced hooks). Partial ticks at start and stop are excluded. Starting again while active keeps the capture. Starting after a stop replaces it. Reset or shutdown clears the in-memory trace. Dust records no player identities or coordinates.

開始・停止時に途中の Tick は除外する。開始と終了が対応しないなどで破棄したサンプル（`dropped`）も含め1,200 Tick で自動停止する。計測中の再開始は結果を維持し、停止後の再開始は前回の結果を消去する。リセットとサーバー終了で記録を消去する。メモリ内にのみ保持し、プレイヤーの識別情報や座標は記録しない。

## Capture one activity / 操作を一つずつ測る

On a test world, let startup work settle. Run `/dust timings start`, explore new terrain, and run `/dust timings stop`. Repeat on a previously saved route after its chunks have unloaded. Keep the server, route, view distance and player count fixed. Record the elapsed time to usable terrain separately.

テスト用ワールドで起動直後の処理が落ち着いたら、`/dust timings start` を実行する。未生成の地形を探索して `/dust timings stop` で終了する。保存済みの同じ経路でもアンロード後に試し、サーバー・経路・描画距離・人数を揃える。地形が実際に利用可能になるまでの時間は別途記録する。

- `/dust timings` shows the current or frozen report. Only administrators and the console have access. / 計測中または停止後の結果を表示。管理者とコンソールが対象。
- `start` opens a fresh capture. Repeating it while active preserves samples. `stop` freezes the results. The capture also stops automatically after 1,200 tick ends. / 開始時に前回の詳細計測を消去。計測中の再指定では消去しない。手動停止または Tick 終了 1,200 回で結果を確定。
- `/dust reset` clears all Dust reports. A late callback cannot enter a later capture. The mod makes no periodic report writes. / 全統計を消去。前回の処理が遅れて完了しても新しい計測には混ざらない。定期的な統計の書き込みは行わない。

[Capture the next automatic save / 自動保存の内訳を 1 回だけ計測](saves.md) · `/dust timings autosave`

## Locating a stall / 停止した区間を調べる

During a capture Dust also samples the server thread at Fabric's start and end events. This keeps the longest tick, the longest gap and the longest complete cycle in memory. The first partial tick after starting and any incomplete cycle at the end are excluded from their respective measurements.

詳細計測中は Fabric の開始・終了イベントでサーバースレッドも計測する。最長の Tick、最長の間隔、開始から次の開始までが最長の周期をメモリに保持する。開始時にすでに処理中の Tick と、次の開始を観測する前に計測が終わった周期は、それぞれの集計に含めない。

| Row | Meaning / 読み方 |
| --- | --- |
| `tick` | Longest start-to-end time. / 開始から終了までが最長だった Tick。 |
| `gap` | Longest end-to-next-start time, including scheduled sleep and work between callbacks. A long gap alone does not prove a stall. / 終了から次の開始までの最長時間。意図的な待機やイベント外の処理も含み、長さだけでは停止と判断できない。 |
| `cycle` | Longest start-to-start time and its two actual parts. The two independent maxima above can come from different ticks. / 開始から次の開始までの最長時間と、その回の内訳。上の二つの最大値は別々の回に生じることがある。 |

`#` numbers complete ticks within this capture. All times use milliseconds. For the two individual maxima, `cpu` measures server-thread CPU time and `gc` is the change in JVM-wide reported collection time. Missing or decreasing counters show `n/a`. Collection time can overlap application work or be reported late. Check GC logs to confirm a pause. Dust does not enable CPU tracking, change JVM settings or sample stacks.

`#` は計測した Tick の通し番号。単位はミリ秒。`tick` と `gap` の `cpu` はサーバースレッドの CPU 時間、`gc` は JVM 全体の GC 累積時間の差。取得できない値や逆行した値は `n/a` になる。GC は処理と重なる場合や遅れて計上される場合がある。停止の確認には GC ログも使う。Dust は CPU 計測の有効化、JVM 設定の変更、スタックの記録を行わない。

### Server chunk work / サーバースレッド上のチャンク処理

When work is observed, `server chunks` shows totals for the capture, including the partial intervals at both ends. The `tick` and `gap` rows show work **inside their own longest interval**. The counters describe the server thread only.

対象の処理があるとき、`server chunks` は計測開始・終了時の不完全な区間も含めた合計を示す。`tick` と `gap` にはそれぞれ最長だった区間内の値を示す。集計対象はサーバースレッドのみ。

| Fields / 項目 | Meaning / 読み方 |
| --- | --- |
| `batches`, `holders`, `holderMs` | Nonempty update batches, sum of their initial set sizes and elapsed time across both passes over each set, including callbacks. A holder can occur in several batches. / 空でない更新の回数、各回開始時の対象チャンク数の合計、各集合を 2 回走査する時間の合計。コールバックを含み、同じチャンクが複数回登場することがある。 |
| `submits`, `submitMs` | Calls to `ChunkMap.runGenerationTask` and time inside those calls. Work running later on workers is outside this measurement. / 生成タスクの投入回数と呼び出しにかかった時間。投入後のワーカー側の実行時間は含まない。 |

Each timer counts nested calls of the same kind once for elapsed time. Different timers can overlap each other and GC. Empty queue checks do not start either timer.

同種の呼び出しが入れ子になった場合、経過時間は一度だけ数える。異なる種類の計測時間や GC とは重なり得る。空のキューの確認だけでは計時を開始しない。

## Chunk stages / チャンクの処理段階

Each row shows successful observations (`n`), the mean and maximum over the capture, and nearest-rank p95 over its latest 512 successes. Times are wall-clock milliseconds. Small samples can put p95 at the maximum. Rows can overlap across threads and nest inside one another. Adding them double-counts time.

各行は正常に完了した観測件数（`n`）、区間全体の平均・最大、直近最大 512 件の p95（昇順で件数の 95% を切り上げた順位）を示す。単位は経過ミリ秒。件数が少ないと p95 が最大値になる。並列処理と入れ子の処理があるため、各行を足すと時間を重複して数える。

| Row | Scope / 範囲 |
| --- | --- |
| `initial_load` | Initial EMPTY step, including region lookup, data preparation, point-of-interest work and return to the server thread. This also runs for new terrain. / 初期段階。リージョン検索、データ準備、POI 処理、サーバースレッドに戻るまでを含む。未生成地形でも実行される。 |
| `restore` | Loading steps for already saved stages. / 保存済みの段階を復元した処理。 |
| `structure_starts` … `full` | Individual generation steps including biomes, terrain, features and lighting. A request can require many neighboring steps. `other` covers unfamiliar steps. / バイオーム、地形、装飾、照明などの生成段階別。周辺チャンクの処理も含む。識別できない段階は `other`。 |
| `region_read`, `region_empty` | Terrain storage read through NBT decode, split by data returned or empty. / 地形ストレージの読み込み。NBT の復号を含み、データの有無で分類。 |
| `save_copy`, `save_tag` | Copying chunk state for a save and constructing its NBT representation. / 保存用の状態コピーと NBT データの組み立て。 |
| `save_request` | From submission of a terrain write through completion of its future. Can overlap NBT construction and include queueing, merging and storage time. / 地形の書き込み依頼から完了通知まで。NBT の組み立てと重なる場合があり、待機、要求の統合、ストレージ処理を含み得る。 |
| `region_write` | Non-deletion terrain write inside region storage, including encoding and stream close. / リージョンへの書き込み処理。符号化とストリームのクローズを含み、削除は除外。 |

The observer follows completion without replacing the original future. `pending` counts callbacks still outstanding when read or stopped. `failed` counts exceptional or canceled futures. `skipped` includes unsupported futures, invalid elapsed times and observations beyond the global 2,048-callback cap. Only normally returning synchronous calls are measured. Failure inside the game may be handled before its future completes. A capture with unfinished or missing observations can understate long delays.

元の Future をそのまま返し、完了を観測する。`pending` は表示時または停止時の完了待ち、`failed` は例外終了・キャンセル、`skipped` は未対応の Future、無効な経過時間、全区間共通の完了待ち上限 2,048 件を超えた観測を表す。同期処理は正常に戻った場合のみ記録する。ゲーム内で回復済みの失敗は検出できない。未完了や欠測があると長い遅延を過小評価し得る。

## Example from the server test / サーバー試験での観測例

[One Fabric GameTest run on GitHub Actions](https://github.com/oz-coden/Dust/actions/runs/52486033689/job/162372138916) requested a chunk 32 chunks from the test arena. It flushed saves, verified the stored coordinates, waited for unload, drained outstanding writes and requested the same chunk again.

[GitHub Actions 上での Fabric GameTest 1 回分](https://github.com/oz-coden/Dust/actions/runs/52486033689/job/162372138916)。テスト会場から 32 チャンク先の地形を要求し、保存後に座標を照合した。アンロードと残りの保存を待ち、同じ場所を再度要求した。

| Measurement / 計測対象 | First request / 初回 | Revisit / 再訪 |
| --- | ---: | ---: |
| Synchronous `getChunk` elapsed / 呼び出し時間 | 96.29 ms | 41.76 ms |
| Initial load steps / 初期読み込み | 529 | 9 |
| Region reads with data / データあり | 0 | 9 |
| Region reads without data / データなし | 529 | 0 |
| Terrain generation steps / 地形生成段階 | 25 | 0 |

The separate save interval saw one 584-byte terrain record. The write request took 1.93 ms, including 1.22 ms in region storage. The whole server save call took 31.35 ms. The two visits perform different work on a test world. This single run does not estimate speedup or predict performance on a Raspberry Pi.

別に測った保存区間では、地形レコード 1 件（584 バイト）を観測した。書き込み依頼から完了までは 1.93 ms、うちリージョン書き込みが 1.22 ms。サーバー全体の保存呼び出しは 31.35 ms だった。初回と再訪では仕事量が異なる。テスト用ワールドでの 1 試行から高速化率や Raspberry Pi の性能は推定できない。

## Scheduling review for 26.4.1 / 制御候補の検討

- **Generation and loading.** `ChunkGenerationTask` requests neighbors to satisfy dependencies. Distance alone cannot classify those requests as optional. Preserve the existing ticket priorities and cancellation paths. / 周辺チャンクが手元の地形生成に必要なことがある。距離だけで延期対象を選ばず、既存のチケット優先度とキャンセル経路を維持する。
- **Empty reads.** [Load dispatch](loads.md) tests the overhead of submitting upgrade and parse tasks for absent data. It preserves the original reads, dependencies and generation work. / [読み込み処理の試験](loads.md)ではデータがない場合の変換・解析の実行方法を切り替える。元の読み込み、依存関係、地形生成を維持する。
- **Saving.** `IOWorker` can merge pending stores and serve reads from pending data. A separate write buffer would have to preserve read-after-write, errors, explicit flush and shutdown. A high `save_request` time alone cannot isolate queue delay or justify buffering. / 保存待ちの統合と未書き込みデータの読み戻しは既に存在する。追加のバッファには読み戻し、エラー、明示フラッシュ、終了順序の検証が必要。依頼時間だけでは待ち時間を特定できない。
- **Sending.** The [candidate filter](selection.md) can compare ordered selections before activation. Minecraft retains readiness checks, pending-set updates, quotas and batch acknowledgments. The experiment is disabled by default. / [送信候補の絞り込み](selection.md)は、有効化前に順序まで照合できる。送信可否の判定、待ち集合の更新、送信枠、受信確認は Minecraft に任せる。初期状態では無効。
