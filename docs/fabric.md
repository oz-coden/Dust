# Fabric server preview / Fabric サーバー試作版

[English overview](../README.md) · [日本語概要](../README.ja.md) · [Benchmark protocol / 性能検証](benchmarks.md)

See [client commands and rendering benchmarks / クライアント版と描画計測](client.md) for optional client installation.

This preview measures tick times, entity activity and chunk activity on a dedicated server. With no settings file, the dedicated server uses the optimized profile. The [block contact](#contacts), [collision box](#collisions), [resting items](#items), [item collision candidates](#candidates), [menu synchronization](#slots), [goal cleanup](mobs.md), [walking path search](mobs.md), [route reconstruction](mobs.md), [chunk range](ranges.md), [structure blending](blend.md), [terrain noise](noise.md), [biome generation](biomes.md), [empty load](loads.md), [palette encoding](palettes.md), [uniform sections](uniform.md), [save pacing](saves.md) and [send selection](selection.md) switches are independent. Dust keeps measurements in memory and does no periodic statistics writes. Normal server logs and world saves continue.

専用サーバーの Tick、エンティティ処理、チャンク処理を計測する試作版。設定ファイルがない場合は optimized プリセットで起動する。[ブロック接触](#contacts)・[衝突判定](#collisions)・[接地アイテム](#items)・[アイテムの衝突候補](#candidates)・[メニュー同期](#slots)・[行動終了時のフラグ解放](mobs.md)・[歩行経路の探索](mobs.md)・[経路復元](mobs.md)・[周辺チャンクの集約](ranges.md)・[構造物と地形の接合](blend.md)・[地形ノイズ](noise.md)・[バイオーム生成](biomes.md)・[読み込み結果が空のときの処理](loads.md)・[保存時のパレット変換](palettes.md)・[単一値の変換](uniform.md)・[先行保存の分散](saves.md)・[送信候補の選択](selection.md)を個別に切り替えられる。統計はメモリに保持し、定期書き込みは行わない。サーバー本来のログ出力とワールド保存は継続する。

[Server profiles and gameplay options / プリセットと挙動変更](profiles.md)

## Try it / 導入と確認

Tested with Minecraft Java Edition **26.4.1**, **Java 25**, **Fabric Loader 0.20.1** and **Fabric API 0.170.1+26.4.1**. Use a separate test server with a disposable world.

上記の組み合わせで動作を確認。検証用ワールドを用意した別の Fabric 専用サーバーを使う。

1. Download the `dust-fabric-observer` ZIP from a successful [main workflow run](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain) while available, or build below.

   [main の CI](https://github.com/oz-coden/Dust/actions/workflows/ci.yml?query=branch%3Amain) で成功した実行の Artifacts から `dust-fabric-observer` を取得して展開する。保管期限後は下記の手順でビルドできる。
2. With the server stopped, place `dust-0.1.0-alpha.54.jar` alongside Fabric API in the server's `mods/` directory. Remove any previous Dust JAR before starting the server. No client installation or Dust configuration is required.

   サーバーを停止し、Fabric API が入っているサーバーの `mods/` に `dust-0.1.0-alpha.54.jar` を追加し、旧版の Dust があれば外してから起動する。クライアントへの導入や Dust の設定は不要。
3. Use the console (omit the slash) or a player with admin command permission. Run `/dust status`, then `/dust reset`. Explore a few chunks, then run `/dust stats` and `/dust chunks`. A paused server may have no new samples.

   コンソール（先頭の `/` は省略）か管理コマンド権限のあるプレイヤーで `/dust status`、`/dust reset` の順に実行する。少し探索してから `/dust stats` と `/dust chunks` を確認する。サーバーの一時停止中はサンプルが増えない場合がある。

To remove Dust, stop the server, remove its JAR and restart.

取り外すときはサーバーを停止して Dust の JAR を外し、再起動する。

From alpha.13, the server Mod ID is `oz_coden_dust` and Java packages begin with `com.oz_coden.dust`. Update any external dependency declarations and imports. Install only one version. The command prefix remains `/dust`. The test IDs `oz_coden_dust_test` and `oz_coden_dust_compare` are for separate, disposable test worlds.

alpha.13 から本体の Mod ID は `oz_coden_dust`、Java パッケージは `com.oz_coden.dust` 配下に変更。外部から参照している場合は依存宣言や import を更新し、旧版と同時に入れない。コマンドは引き続き `/dust`。テスト用の `oz_coden_dust_test` と比較用の `oz_coden_dust_compare` は使い捨ての検証用ワールドでのみ使用する。

## `/dust entities` · Entity counters / エンティティ計測

Run `/dust entities start` before a build or a mob activity test. Use `/dust entities` to inspect counts, then `/dust entities stop` to freeze them. Capture ends automatically after 1,200 server ticks. See [counter definitions](mobs.md) before interpreting possible cache hits.

建築や Mob の動作確認の前に `/dust entities start` を実行。`/dust entities` で途中経過を読み、`/dust entities stop` で集計を止める。サーバーの 1,200 Tick で自動停止する。[カウンターの定義](mobs.md)も参照。

<a id="contacts"></a>
## `/dust contacts` · Block contacts / ブロック接触

Run `/dust contacts verify` near dropped items and mobs. The comparison checks positions and step numbers in order. Only Minecraft invokes the real block visitor during verification. A mismatch disables the experiment. Inspect `/dust contacts` before trying `/dust contacts on`. Use `/dust contacts off` to restore the original traversal.

`/dust contacts verify` で落ちたアイテムや Mob の接触判定を調べる。訪問座標・ステップ番号・順序を照合し、ブロックの効果を適用する処理は Minecraft 側だけで実行する。不一致時は自動で無効になる。`/dust contacts` で結果を確認し、`/dust contacts on` で有効化、`/dust contacts off` で無効化する。

- `scans` counts eligible traversals. `still` is the subset below Minecraft's motion threshold. These use the closed block range, X first, then Y and Z. / `scans` は対象の走査回数。`still` はそのうち移動量が Minecraft のしきい値未満の回数で、両端を含む範囲を X、Y、Z の順で走査する。
- For motion above this threshold, the first directional pass suffices if every face stays within its grid interval. A separate path visits the initial cell at step 0 and its neighbour at step 1 for straight moves up to one block, when the entire box fits strictly inside one cell at each endpoint. Both paths leave a margin of 0.000001 blocks. Other cases count as `fallback` and use Minecraft's traversal.
- しきい値以上の移動で各面が同じ区間に収まる場合は、最初の方向付き走査を使う。1軸方向へ1ブロック以内の移動で、移動前後の当たり判定がそれぞれ隣接するマスの内側に収まる場合は、出発側をステップ0、到着側をステップ1で調べる。両経路とも格子面から0.000001ブロックの余裕を設ける。対象外は元の走査に戻し、`fallback` に数える。

Tick frequency, block effects, pickup delays, merging and despawn rules are unchanged. Nothing is reused across ticks. / 更新頻度、ブロック効果、拾得待ち時間、結合、消滅条件は変更せず、判定結果を次の Tick に持ち越さない。

<a id="collisions"></a>
## `/dust collisions` · Collision boxes / 衝突判定

Run `/dust collisions verify` while moving across solid blocks and fluids. Minecraft still supplies the results. `checks` counts eligible comparisons, including `shifts` for zero offsets during movement resolution. The other checks compare the swept intersection with one target box. `fallback` counts unsupported calls. A mismatch disables the experiment. Check `/dust collisions` before enabling `/dust collisions on`. Use `/dust collisions off` to disable it. Counters are collected only in verification mode.

`/dust collisions verify` で、地面や水中を移動しながら照合する。判定には Minecraft の結果を使う。`checks` は対象の照合数、うち `shifts` は移動の各軸を処理するときに変位がゼロで当たり判定の箱を再利用できる回数。残りは接触先の箱が1個の場合の交差判定。対象外は `fallback` に数え、不一致があれば自動で無効にする。`/dust collisions` で確認してから `/dust collisions on` で有効化し、`/dust collisions off` で解除する。計数は照合時のみ。

<a id="items"></a>
## `/dust items` · Grounded item collision checks / 接地アイテムの衝突判定

Use `/dust items verify` with dropped items resting on a solid floor. For a grounded vanilla item with zero horizontal velocity, Dust checks whether its shrunken collision box lies in a single normal air cell. The surrounding cells must be in the same loaded chunk. Large collision shapes on faces and moving pistons on edges force the original path. Changes are read every time. No world state or previous collision result is retained.

In verification mode, `checks` counts eligible block queries, `clear` counts confirmations from Minecraft and `fallback` counts other queries. A mismatch disables the trial. `/dust items on` skips the block shape iterator only for eligible queries. The counters are collected only in verification mode. Entity and world border checks, movement, block effects, fluid updates, merging, pickup and aging stay in Minecraft. Use `/dust items off` to restore the default. Leave this off with mods that replace collision rules or alter the collision of air.

固い床にアイテムを落とし、`/dust items verify` で照合する。水平速度がゼロの接地した標準アイテムで、判定用に縮めた箱が通常の空気1マスに収まり、周囲も同じ読み込み済みチャンク内にある場合が対象。面で隣接する大きな当たり判定や辺で接する移動中のピストンがあるときは元の処理を使う。周囲の状態は毎回読み直し、判定結果を次回に持ち越さない。

照合時のみ、対象件数を `checks`、元のブロック判定で衝突なしを確認した件数を `clear`、対象外を `fallback` に数える。不一致なら機能を停止する。`/dust items on` で対象のブロック形状の列挙を省く。ほかの個体やワールド境界の判定、移動、接触効果、流体、結合、拾得、寿命の処理はそのまま続く。`/dust items off` で既定に戻す。衝突規則や空気の当たり判定を変更するModとの併用時は無効のままにする。

<a id="candidates"></a>
## `/dust candidates` · Item collision candidates / アイテムの衝突候補

Only sections with at least `candidates.minimum` entities (default 64) qualify. Use `/dust candidates verify` near a pile of drops. For a vanilla item querying entity collisions on the server thread, Dust classifies each section on first use and invalidates the classification on addition or removal, including section crossings. With `/dust candidates on`, the query skips bounds checks in sections containing only exact `ItemEntity` instances. Eligible mixed sections retain a bounded list of other entities, including item subclasses, in their original order. Other sections keep the normal scan. Merge searches, pickup, block collisions and tick frequency are unchanged. This switch works independently of `/dust items`.

Verification keeps Minecraft's scan. `sections` counts eligible section visits, `entries` counts the bounds checks that could be skipped and `fallback` counts visits that require the full scan. A stale classification or a returned vanilla item disables the trial. Leave it off (the default, `/dust candidates off`) with mods that change collision rules or bypass section membership updates. Verification covers observed queries only.

総数が `candidates.minimum`（既定64）以上の区画が対象。ドロップが密集した場所で `/dust candidates verify` を実行する。サーバースレッドで通常のアイテムが他のエンティティとの衝突を調べるとき、セクションの中身を初回に分類する。境界をまたぐ移動を含め、追加・削除のたびに分類を破棄する。`/dust candidates on` では、通常の `ItemEntity` だけの区画で各個体の当たり判定の参照を省く。条件を満たす混在区画では、派生クラスを含む他の個体を元の順序で保持し、それ以外では通常通り探索する。結合相手の検索、拾得、ブロック衝突、更新頻度は変わらない。`/dust items` と独立して使える。

照合中は元の探索を実行し、対象区画を訪れた回数を `sections`、省略可能な参照数を `entries`、全件走査が必要な区画の訪問回数を `fallback` に記録する。分類のずれや通常アイテムの衝突候補への混入を検出すると停止する。照合できるのは観測した状況に限る。衝突ルールや所属区画の更新方法を変える Mod と併用する場合は既定の `/dust candidates off` を保つ。

<a id="slots"></a>
## `/dust slots` · Menu synchronization / メニュー同期

Use `/dust slots verify` while moving items into and out of a chest. `checked` counts inspected slots and `empty` counts references to the canonical empty stack in verification mode only. For these empty slots, when a snapshot is requested, the original lazy copy must return that same instance. A mismatch disables the experiment. `/dust slots on` shares a constant supplier for this case. For other stacks the first request calls the original copy operation. The local and remote checks share that snapshot for one slot in one broadcast. A failed copy can be retried. Verification keeps the original supplier for these stacks and checks identity only for the canonical empty stack. Use `/dust slots off` to disable it. Unknown supplier classes use the original path and increment `fallback`.

チェストを開き、`/dust slots verify` でアイテムを出し入れする。照合中だけ調べた枠数を `checked`、共通の空スタックを参照する枠数を `empty` に表示する。空になった枠のコピーを求められたときに同一の空スタックが返ることを確認し、不一致なら無効にする。`/dust slots on` でこの空スタックを返す処理を共有し、`/dust slots off` で解除する。それ以外の枠では、オンのときに最初の要求で元のコピー処理を呼び、同じ同期処理内の同じ枠に限り、通知と送信で結果を共有する。失敗したコピーは再試行できる。照合モードではこれらの枠に元の処理を使い、同一性の検査は共通の空スタックだけに行う。想定外のコピー処理は元の経路に戻して `fallback` に数える。

Slot checks, listener order and packet decisions stay in Minecraft. This switch does not affect closed chests, hoppers, map updates or frame visibility. / 枠の比較、通知順序、送信の判断は Minecraft が行う。閉じたチェスト、ホッパー、地図更新、額縁の表示は対象外。

## `/dust goals` · Goal selection / 行動選択

Run `/dust goals verify` near active mobs. Check `/dust goals` for rising `passes` and `locks`, zero mismatches and mode `verify`. See [eligibility and limitations](mobs.md) before timing `/dust goals on`. Stop with `/dust goals off`.

活動中の Mob の近くで `/dust goals verify` を実行し、`/dust goals` で `passes` と `locks` の増加、不一致ゼロ、照合の継続を確認する。[適用条件と制約](mobs.md)を確認してから `/dust goals on` で性能を測る。停止は `/dust goals off`。

## `/dust walk` · Walking path search / 歩行経路の探索

Try `/dust walk verify` near walking pigs or cows. Check `/dust walk` for increasing column counts, zero mismatches and a mode of `verify`. To measure the change separately, leave `paths` off and run `/dust walk on`. Stop with `/dust walk off`. See [eligible mobs and compatibility](mobs.md).

歩くブタやウシの近くで `/dust walk verify` を試す。`/dust walk` で列数の増加、不一致ゼロ、照合の継続を確認する。単独で測るときは `paths` を無効のまま `/dust walk on` を実行する。停止は `/dust walk off`。[対象と互換性](mobs.md)も参照。

## `/dust paths` · Route reconstruction / 経路復元

Use `/dust paths verify` near walking mobs. Run `/dust paths` to check counts. [Review the scope](mobs.md) before trying `/dust paths on`. Use `/dust paths off` to stop.

歩行する Mob の近くで `/dust paths verify` を試し、`/dust paths` で集計を確認する。[対象条件](mobs.md)を確認してから `/dust paths on` を試し、終了時は `/dust paths off` に戻す。

## `/dust ranges` · Neighbor results / 周辺チャンクの結果

Use `/dust ranges on` before loading a new area. Read the [counts and fallback rules](ranges.md) with `/dust ranges`. Use `/dust ranges off` to restore the original collector for new requests.

新しい範囲に移動する前に `/dust ranges on` を実行し、`/dust ranges` で[処理件数と対象外の件数](ranges.md)を確認する。`/dust ranges off` で以降の要求を元の処理に戻す。

## `/dust blend` · Terrain near structures / 構造物周辺の地形

Use `/dust blend verify` near new structures. Read [eligibility and counters](blend.md) before using `on`. Use `off` to restore the original volume sampler.

構造物を含む新しい地形で `/dust blend verify` を試す。`on` を使う前に[対象条件と計測値](blend.md)を確認する。`off` で元のサンプリングに戻る。

## `/dust uniform` · Uniform sections / 単一値のセクション

Use `/dust uniform verify` to check eligible block and biome sections, then inspect `/dust uniform`. [Uniform packing](uniform.md) skips temporary index arrays in `on` mode. The default is `off`.

`/dust uniform verify` でブロックとバイオームの対象セクションを照合し、`/dust uniform` で結果を確認する。[単一値の変換](uniform.md)は `on` で一時配列を省く。初期状態は `off`。

## `/dust palettes` · Saving early chunks / 生成初期の保存

Try `/dust palettes verify` when exploring fresh terrain. Check `/dust palettes` after unloading it. The [palette experiment](palettes.md) can reuse encoded values with `on`. Use `off` to return to the original encoding. All modes keep every write.

`/dust palettes verify` で未生成の地形を探索し、アンロード後に `/dust palettes` で照合件数を確認する。[パレットの試験](palettes.md)は `on` で変換結果を再利用し、`off` で元の処理に戻る。全モードで書き込みを維持する。

## `/dust noise` · Terrain noise / 地形ノイズ

Run `/dust noise verify` and explore new terrain. Check `/dust noise` for positive `plain` and `smeared` counts with zero mismatches. Use `/dust noise off` to stop. Review the [scope and tests](noise.md) before trying `/dust noise on`.

`/dust noise verify` を実行して未探索の場所に進み、`/dust noise` で `plain` と `smeared` が共に増え、`mismatches` が 0 であることを確認する。`/dust noise off` で停止する。`/dust noise on` を試す前に[対象範囲と試験内容](noise.md)を参照。

## `/dust biomes` · Biome generation / バイオーム生成

Start with `/dust biomes verify` and generate new terrain. Run `/dust biomes` to check the number of blocks compared and any mismatches. Use `/dust biomes off` to stop. Read the [scope and tests](biomes.md) before trying `/dust biomes on`.

`/dust biomes verify` で照合を開始し、未探索の地形を生成する。`/dust biomes` で照合したブロック数と不一致を確認し、`/dust biomes off` で停止する。`/dust biomes on` を使う前に[対象範囲と試験内容](biomes.md)を参照。

## `/dust loads` · Empty chunk reads / 読み込み結果が空のとき

Use `/dust loads observe` before exploring new terrain. Read the two counters with `/dust loads` and test `/dust loads on` on a comparable unexplored route. The server starts in `off` mode. See [dispatch and measurement details](loads.md).

未探索の場所へ移動する前に `/dust loads observe` を実行する。`/dust loads` で 2 段階の集計を確認し、別の同条件の未探索経路で `/dust loads on` を試す。起動時は `off`。[処理範囲と測定方法](loads.md)も参照。

## `/dust selection` · Send experiment / 送信候補の比較

The optimized profile starts with `selection=off` and full enables it. Use `/dust selection verify` to compare ordered candidates in large queues and `/dust selection` to read counters. Verification doubles selection work on qualifying batches. Use `/dust selection off` to stop or `/dust selection on` to enable both small and large queue optimizations. See [scope and measurements](selection.md) before enabling.

optimized は `selection=off`、full は有効。`/dust selection verify` で大きな待ち集合の順序を含めた照合を開始し、`/dust selection` で集計を表示する。照合中は対象の候補選択を二重に実行する。`/dust selection off` で終了し、`/dust selection on` で最適化だけを試せる。有効化の前に[対象条件と測定結果](selection.md)を確認する。

## `/dust stats` · Tick timings / Tick 処理時間

| Field | Meaning / 意味 |
| --- | --- |
| `samples` | Last 1,200 completed ticks at most, about 60 seconds at 20 TPS. Reset discards the current partial tick. Restart clears the window. / 直近最大 1,200 Tick。20 TPS なら約 60 秒分。リセット中の Tick は除外し、再起動時も統計を消去する。 |
| `p50`, `p95`, `p99`, `max` | Nearest-rank percentiles and maximum elapsed milliseconds between Dust's Fabric tick callbacks. / Fabric の開始・終了コールバック間の経過時間（ミリ秒）。昇順で「件数 × 割合」を切り上げた順位の値と最大値。 |
| `over-period` | Count strictly above the target period sampled at each tick's end. / 各 Tick 終了時点の目標周期を超えた回数。 |
| `last period`, `estimated slack` | Latest target period and the time left after subtracting 10% reserve and the latest duration, floored at zero. / 直近の目標周期と、そこから約 10% の余裕と実測時間を引いた残り時間の推計。下限はゼロ。 |

Work outside the callbacks is excluded. These figures alone cannot establish overall TPS, spare CPU capacity, player latency or a performance improvement.

コールバックの外で行う処理は計測に含まれない。この値だけでは TPS、実際の CPU の余力、プレイヤーの体感遅延、性能向上は判断できない。

## `/dust chunks` · Chunk activity / チャンクの集計

Counters cover all dimensions since server start or `/dust reset`. This command reads counters in memory. It never requests a chunk, triggers a save or scans files.

全ディメンションのサーバー起動時または `/dust reset` 以降の累計。コマンドはメモリ内の統計を表示する。チャンクの要求、保存、ファイルの走査は行わない。

| Field | What is counted / 集計対象 |
| --- | --- |
| `generated`, `existing`, `unloaded` | Fabric full-chunk load events split by the generated flag, plus unload events. Repeated visits can count again. / Fabric が新規生成・既存と判定したチャンクのロード回数とアンロード回数。同じ場所を複数回数える場合がある。 |
| `reads`, `empty` | Region reads returning terrain NBT or null, respectively. Null alone cannot diagnose why data was unavailable. / 地形の読み込みで NBT データが返った回数と、データが返らなかった回数。空になった原因は特定できない。 |
| `writes`, `recordBytes` | Normally returned terrain record writes and total encoded bytes, including each five-byte record header. / 正常に戻った地形レコード書き込みの回数と、各 5 バイトのヘッダーを含む符号化後の合計バイト数。 |
| `saves`, `flushes`, `last`, `max` | Completed server save calls, how many requested a flush, and last/longest call times in ms. Timings appear after the first save. / サーバー全体の保存処理が戻った回数、うちフラッシュ要求付きの回数、直近・最長の経過時間（ミリ秒）。初回の保存後に時間を表示する。 |

Two return hooks in Minecraft 26.4.1 observe `RegionFileStorage.read` and `RegionFile.write` for the `chunk` storage type. They omit entity and point-of-interest files, scans, deletions and calls that throw. A worker finishing after reset counts in the new interval. A server save spanning reset is discarded.

Minecraft 26.4.1 の `RegionFileStorage.read` と `RegionFile.write` が戻るときに、種別が `chunk` のものだけを集計する。エンティティ・POI 用ファイル、走査、削除、例外終了は対象外。リセット後に完了した I/O は新しい区間に含める。リセットをまたいだサーバー全体の保存時間は除外する。

A full chunk can become available without a region read, and a save can involve many records. `recordBytes` excludes filesystem overhead, padding and storage-controller behavior. It cannot establish physical SD-card writes, durability or wear. For optional stage timings see [Profiling and intervention limits](timings.md).

チャンクのロードとファイルの読み込みは一対一に対応しない。1 回の保存で複数レコードを書き込むこともある。`recordBytes` にはファイルシステムの処理、領域の余白、ストレージ内部の処理は含まれない。microSD の実書き込み量、永続化の完了、寿命は判定できない。生成などの処理時間については [詳細計測と制御の範囲](timings.md) を参照。

## `/dust trace` · Individual ticks / Tick 別の内訳

Use `/dust trace start` and `/dust trace stop` to capture up to 1,200 ticks. Inspect the longest tick with `/dust trace` or select a sample with `/dust trace 12`. See [stage and queue definitions](timings.md).

`/dust trace start` から `/dust trace stop` まで、最大1,200 Tickを計測する。`/dust trace` で最長 Tick、`/dust trace 12` で12番目の有効なサンプルを確認できる。[区間と待ち件数の定義](timings.md)を参照。

## `/dust timings` · Optional profile / 詳細計測

Run `/dust timings start`, perform one activity, then `/dust timings stop`. Use `/dust timings` to inspect current or frozen results, including the longest tick, the gap between ticks and their longest complete cycle. Recording stops after 1,200 tick ends. `/dust reset` clears the reports and all experiment counters and stops timing capture. It keeps each experiment in its current mode.

`/dust timings start` を実行し、調べたい操作を一つ行ってから `/dust timings stop` で終了する。`/dust timings` で計測中・停止後の結果を確認できる。最長の Tick、Tick 間の空白、開始から次の開始までが最長の周期も表示する。Tick 終了を 1,200 回観測すると自動停止する。`/dust reset` は詳細計測を止め、統計を消去する。各試験機能のモードは変わらない。

## `/dust timings autosave` · `/dust pacing`

[Profile the next automatic save](saves.md) with `/dust timings autosave`. Read the frozen report with `/dust timings`. On a disposable copy, try `/dust pacing observe` to preview the decisions of `/dust pacing adaptive`. The existing `on` mode uses a fixed cap. Delayed writes can increase unsaved changes at a crash.

`/dust timings autosave` で[次の自動保存の計測](saves.md)を予約し、終了後に `/dust timings` で内訳を確認できる。先行保存の分散を試す場合はワールドを複製し、`/dust pacing observe` で判断を確認する。負荷連動は `/dust pacing adaptive`、従来の固定上限は `/dust pacing on`。分散を有効にすると異常終了時の未保存分が増える可能性がある。

## Build and test / ビルドとテスト

From the repository root with JDK 25, Gradle 9.9.4 and Python 3. Loom downloads game dependencies for the server GameTest.

JDK 25、Gradle 9.9.4、Python 3 を用意し、リポジトリのルートで実行する。Loom がサーバーの GameTest 用にゲームの依存ファイルを取得する。

```sh
gradle --no-daemon -Pfabric :dust-fabric:clean :dust-fabric:build
python3 scripts/check_fabric.py
```

To compare the packaged JAR against Fabric alone, follow the [workload instructions](comparison.md). The comparison fixture is a separate test mod.

配布用 JAR と Fabric 単体を比べる場合は[比較試験の手順](comparison.md)を参照。比較用コードは別のテスト専用 Mod に入る。

The check requires the Dust GameTest to run and pass, then inspects the mod in `dust-fabric/build/libs/`. Minecraft and Fabric API are separate dependencies.

Dust の GameTest が実行されて合格したことと、`dust-fabric/build/libs/` に出力された JAR の内容を検査する。Minecraft と Fabric API は別途必要。

### Cache counters / キャッシュの集計

In `/dust config`, `localSpaceHits` is the subset of `spaceHits` served by dry single-column proofs. These reuse the item sleep revision for a 4×4×4 region with a neighbor halo. Wider boxes and water keep section-level checks. The cache does not decide entity contact, world border or fluid motion.

`/dust config` の `localSpaceHits` は `spaceHits` のうち、水中を除く 1 列内の空間判定を再利用した回数。周囲の変更も検出する 4×4×4 の領域単位の印をアイテム休眠と共用する。複数列と水中では従来のセクション単位の検査を維持する。エンティティ接触、ワールド境界、流体の動きはキャッシュ対象外。
