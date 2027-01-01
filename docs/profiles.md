# Fabric server profiles / Fabric サーバー設定

[Fabric α54 — remote chunk selection limit / チャンク送信候補の上限](selection.md#remote-batch-limit--リモート接続の送信上限)

[Fabric α50 — water and spread searches / 水中と流体](water.md) · [最適化一覧](optimization-status.ja.md)

[Fabric α49 — ore target scans / 鉱石配置の候補走査](ore-targets.md)

[Fabric α48 — section buffers, navigation and local machine state / 保存用配列・経路通知と設備の休眠](batch25.md)

[Fabric α46 — ordered machine sleep, hook availability and leaf updates / 設備の復帰順・フックと葉の更新](batch24.md)

[Fabric α45 — livestock, device checks and adaptive map polling / 家畜・設備と地図の自動制御](batch23.md)

[Fabric α44 — dropped items, machine and map wake-ups / ドロップ・設備と地図の復帰](batch21.md)

[Fabric α43 — startup selection and idle machines / 起動時の選択と設備の休眠](batch20.md)

[Fabric α42 — activity and caches / 稼働制御とキャッシュ](batch19.md)

[Setup / 導入](fabric.md) · Minecraft Java Edition 26.4.1

## Starting with α52 / α52 の既定値

Without either server settings file, including on upgrade, the dedicated server requests
`optimized`. This enables 17 controls and `items.cells`, `items.water`, `items.flow`,
`fluids.positions`, `mob.memories`, `leaves.distance` and `crop.speed`. Save pacing,
empty-load continuations and send selection remain opt-in. Item sleep, device sleep, recipe
indexes, packet sharing and revisit caches also remain opt-in. Gameplay intervals and quantities
are unchanged. No client mod is required. Startup exclusions still take precedence.

アップグレード時も設定ファイルがなければ専用サーバーは `optimized` で起動します。
17機能に加えて、水中や流体の探索、Mob の記憶、葉の距離、作物の成長速度計算の上記7設定を有効にします。
動作間隔や搬送量は変更しません。起動フックの除外設定が優先されます。

If a YAML or properties file exists without a preset, even if empty, it keeps the previous
`vanilla` baseline. To customize the new default, include the preset explicitly.
To keep the previous no-file behavior, set `preset: vanilla` before upgrading.
Deleting the settings file and reloading now selects `optimized`.

既存の YAML または properties にプリセット指定がない場合は、空ファイルも含めて従来どおり
`vanilla` を基準にします。旧版のファイルなしの挙動を保つには更新前に `preset: vanilla` を指定します。
ファイルを削除して再読み込みすると `optimized` に戻ります。新しい既定値の一部を無効にする例です。

```yaml
preset: optimized
feature.candidates: false
```

## Configuration files / 設定ファイル

Use [flat YAML and compatibility switches](switches.md) or the legacy format below. Create `config/dust.properties` using UTF-8. Write one key=value per line. Blank lines and whole lines starting with # are ignored. The server reads this file at startup and on the admin command `/dust config reload`. A missing file restores defaults. Unknown keys, duplicates or invalid values reject the entire file. A failed reload leaves the current state intact. In-game switches are temporary and a successful reload replaces them. Use `/dust config` for the selected profile and tuning values, then `/dust status` for actual feature switches.

[フラットな YAML と競合回避設定](switches.md) または下記の従来形式を使う。`config/dust.properties` をUTF-8で作成し、1行に1つの key=value を書く。空行と # で始まる行は無視する。起動時と管理者コマンド `/dust config reload` で読み込む。ファイルがない場合は既定値に戻る。未知のキー、重複、不正な値があるとファイル全体を適用せず、再読み込み時は直前の設定を維持する。ゲーム内の切り替えは一時的で、再読み込みに成功すると置き換わる。`/dust config` は設定値、`/dust status` は各機能の現在のモードを表示する。

```properties
preset=compatible
priority=cpu
feature.slots=false
```

| preset | Enabled switches / 有効な機能 |
| --- | --- |
| optimized (no file / ファイルなし) | All 17 controls other than selection, loads and pacing / 送信候補・空読み込み・先行保存を除く17機能 |
| vanilla (file without preset / ファイル内で未指定) | None / すべて無効 |
| compatible | slots, goals |
| balanced | compatible + selection, ranges, loads, uniform, paths |
| performance | balanced + noise, blend, biomes, palettes, walk |
| [full](item-sleep.md) | All 20 server controls plus selected individual options / サーバー20機能と追加設定（α51） |
| bulk | Large hopper transfers only / 大量輸送専用 (Batch 13) |
| aggressive | performance + candidates, xp.group, drops.range=3, chunk.revisit, drops.filter and cache.share (except priority=cpu) |

Override any switch listed in `/dust status` with `feature.<name>=true` or `false`. This selects on or off. Use commands for verification, observation and adaptive pacing. Profile names describe the selection, with no guarantee of compatibility with other mods.

`/dust status` の各スイッチは `feature.<名前>=true` または `false` で上書きできる。照合・観測・負荷連動の保存制御はコマンドから選ぶ。プリセット名は選択内容の目安で、他Modとの互換性は個別に確認する。

In α52 optimized, aggressive and full enable candidates by default. `candidates.minimum` (1–4096, default 64) gates all sections by total entity count. Smaller sections keep the ordinary scan.

α52 では optimized、aggressive、full で衝突候補の省略を標準で有効にする。区画内の総エンティティ数が `candidates.minimum`（1～4096、既定64）未満なら通常どおり探索する。

`priority` controls candidate retention and [packet and filter defaults](switches.md). When candidates is active, mixed sections with at least 16 entries may retain non-item entries up to a quarter of the section size, capped at 4 (balanced, default), 8 (cpu) or 0 (memory). Membership changes invalidate the list. New limits take effect on the next eligible query. Item-only sections remain eligible in every profile with candidates enabled.

`priority` は衝突候補の保持上限と[キャッシュ・絞り込みの初期値](switches.md)を変える。candidates が有効で16体以上の混在区画では通常のドロップ以外を最大で全体の4分の1まで保持する。上限は balanced（既定）で4体、cpu で8体、memory で0体。出入りで破棄し、設定変更は次の対象検索で反映する。ドロップだけの区画はどの優先設定でも省略対象になる。

## Independent experiments / 個別試験

The bulk preset changes hopper defaults only. Other presets retain vanilla timing and quantities. Changing cadence can break sorting, comparator behavior, automation and mob interactions. Try a disposable copy first. Existing hopper cooldowns can persist after a reload.

bulk はホッパーの設定だけを変更する。ほかのプリセットでは通常の間隔・個数を維持する。間隔の変更は仕分け、コンパレーター、自動化設備や動物の反応に影響する。検証用コピーで試すこと。既存のホッパーの待ち時間は設定を戻した後も残ることがある。

| Key | Default / 既定 | Scope / 適用範囲 |
| --- | --- | --- |
| hopper.interval | 8 | 1–64 ticks after a successful operation, including pulls / 吸引を含む成功後の待機 |
| hopper.amount | 1 | 1–64 items from one slot pushed into a plain barrel only / 通常ホッパーから通常の樽へ1枠から押し出す最大数 |
| hopper.idle | 1 | 1–20 eligible ticks per empty hopper poll / 空のホッパーの確認間隔。中身が入ると通常の確認に戻る |
| mob.passenger | 1 | 1–20 ticks per AI step while riding a Boat / ボート乗船中のAI実行間隔 |
| mob.confined | 1 | 1–20 ticks per AI step in a stationary 1×1 enclosure / 静止中の1×1の囲い内でのAI実行間隔 |
| crop.speed | false | Same-chunk growth calculation with unchanged randomness / 同一チャンク内で成長係数の計算を短縮。乱数は元のまま |

AI throttling only covers adult pigs, cows and sheep. Movement, environmental damage and world ticks continue. The enclosure check requires full collision blocks at two heights on four sides, away from chunk edges. Breeding, leashes, targets, recent damage, fire and fluids disqualify a mob. Interactions can still be delayed. Use separate settings for riding and confinement.

AI間引きの対象は成体のブタ・ウシ・ヒツジ。物理更新や環境ダメージ、ワールドのTickは継続する。囲い判定はチャンク内部で四方が高さ2の完全な衝突ブロックで囲まれた場合に限定する。繁殖中、リード装着中、攻撃対象あり、負傷直後、炎上中、水中や溶岩中などでは間引かない。プレイヤーへの反応が遅れる可能性がある。乗船中と囲い内の設定は独立している。

## Additional Fabric experiments / 追加の試験設定

All keys below are opt-in even under `performance`. Existing configurations retain the previous timing. Test on a copy before changing a live world. / 下記の項目は `performance` でも自動的に有効にならない。従来の設定ファイルでは従来の動作を維持する。実運用前に複製したワールドで試すこと。

| Key | Default / 既定 | Scope / 対象 |
| --- | --- | --- |
| hopper.chestAmount | 1 | 1–64 items pushed from one slot to a normal single or double chest / 通常のチェストとダブルチェストへ1枠から押し出す最大数 |
| hopper.wake | false | Watch the plain barrel above an empty hopper / 空ホッパーの直上の通常の樽を監視 |
| mob.distant | 1 | 1–20 ticks per unobserved livestock AI step / 未追跡の家畜のAI実行間隔 |
| mob.push | 1 | 1–20 ticks per unobserved livestock push and cramming check / 未追跡の家畜の押し合いと密集ダメージ判定の間隔 |
| decor.frames | 1 | 1–20 ticks per unobserved empty, non-glowing frame update / 未追跡の空の通常額縁の更新間隔 |
| decor.paintings | 1 | 1–20 ticks per unobserved painting update / 未追跡の絵画の更新間隔 |
| decor.stands | 1 | 1–20 ticks per unobserved stationary, gravity-free armor stand update / 未追跡の重力なしで静止中の防具立ての更新間隔 |
| xp.group | false | Group newly awarded equal-value experience units / 新規の同値経験値を集約 |
| chunk.revisit | false | Adaptive reuse of serialized sections for repeated sends / 再送時にチャンクのセクションのバイト列を再利用 |

**Hoppers / ホッパー**

`hopper.amount` still applies only to barrels. `hopper.chestAmount` excludes trapped chests and other inventory types. Both share `hopper.interval`, including its effect on pulls. For example, 16 ticks with two items per push matches the average rate of eight ticks with one item only with sufficient stock in one slot and free space at the destination. Pulse timing changes.

`hopper.amount` は従来通り樽専用。`hopper.chestAmount` はトラップチェストなどを除外する。吸引にも影響する `hopper.interval` は共通。例えば16 Tickごとに2個送ると、同じ枠に十分な在庫があり送り先に空きがある場合、8 Tickごとに1個送る場合と平均搬送量が一致する。信号のタイミングは変わる。

With `hopper.wake=true`, an empty hopper checks for changes to an empty barrel above it instead of using `hopper.idle` for that source. It retries on the next eligible tick after a change or replacement and at least once every 64 eligible ticks if a change was silent. Power and cooldown still take priority. Other sources keep the configured polling interval.

`hopper.wake=true` の空ホッパーは、直上の通常の空樽に限り `hopper.idle` より変更検知を優先する。変更や交換の次の動作可能なTickで再確認し、通知がなくても動作可能な64回ごとに再確認する。動力による停止と待機時間は維持し、他の搬入元には設定した確認間隔を適用する。

**Entities / エンティティ**

Unobserved means that no player tracks the entity and no player in the dimension is within 64 blocks. Distant AI takes priority over confinement for eligible livestock. Riding uses its own setting. Slower push checks can change crowd movement and damage. Decoration intervals skip the entire entity update and can delay detachment, equipment updates and environmental reactions. Filled frames, glow frames and signs are unaffected. These settings do not optimize client drawing.

未追跡は誰も追跡しておらず、同じディメンションの半径64ブロック以内にプレイヤーもいない状態を指す。対象の家畜では遠距離AI設定を囲い設定より優先し、乗船時は別設定を使う。押し合いの間引きは移動や密集時のダメージを変え得る。装飾は個体の更新全体を間引くため、支持ブロックを外した後の脱落、装備更新や環境への反応が遅れ得る。中身のある額縁、輝く額縁、看板は対象外。クライアントの描画には作用しない。

**Chunk packets / チャンク送信**

The server thread by default keeps up to 64 section payloads of at most 128 KiB each. Two consecutive misses trigger eight ordinary writes. Reloading the configuration clears the cache. Block entities, heightmaps and light data are not cached. This preserves packet frequency and does not keep chunks loaded. Disable when using mods that customize per-player packets or modify retained palette references without section updates.

既定の容量設定ではサーバースレッドで1件128 KiB以下、最大64件のセクションデータを保持する。連続2回再利用できない場合は次の8回を通常処理に戻す。設定の再読み込みで破棄する。ブロックエンティティ・高さマップ・光源データは対象外。送信頻度は変えず、チャンクのロードも維持しない。プレイヤー別に送信内容を加工するModや、保持したパレットをセクション更新を通さず直接書き換えるModと併用する場合は無効にすること。

**Experience awards / 経験値の集約**

On a dedicated Fabric server, `xp.group=true` lets newly awarded experience join nearby ordinary orbs of the same value regardless of ID bucket. The award path stops adding units at 64. Subsequent vanilla merges can exceed this number. The setting leaves per-unit pickup delay, Mending, saved count format and periodic merging unchanged. Fewer orbs can change where experience travels, when it expires and who picks it up. Avoid combining this with other orb merging modifications. Disabling affects future awards and does not split existing orbs.

Fabric 専用サーバーで `xp.group=true` にすると、新しく発生する経験値を、ID のグループにかかわらず近くの同じ値の通常オーブにまとめる。発生時の追加は64回分まで。後から通常の統合でこれを超えることはある。取得間隔、1回ごとの修繕、保存形式、定期的な統合は変更しない。個数が減るため移動経路・消滅時刻・拾うプレイヤーは変わり得る。他の経験値統合 Mod との併用は避ける。無効化しても既存のオーブは分割されない。

## Inventory checks and mixed XP / インベントリ監視と経験値の合算

All four options are off in every preset. Set them individually in `config/dust.yml`.
全プリセットで既定オフ。専用サーバーの `config/dust.yml` で個別に指定する。

| Key | Meaning / 効果 |
| --- | --- |
| hopper.sources | Skip repeated empty-source scans / 空の搬入元の再走査を省く |
| hopper.full | Remember a full output face / 搬出先の接続面が満杯なら再走査を省く |
| hopper.machines | Extend sources and full checks to machines and special slots / かまど等の機械・特殊収納にも上記2判定を許可 |
| xp.combine | Add new XP to a nearby single-unit orb up to 1,024 points, including unlike values / 発生時に異なる値も近くの1回分のオーブへ最大1,024ポイントまで加算 |

The hopper checks use the container resolved by Minecraft, including both halves of a double chest. Changes invalidate the observation. With no notification, recheck on the 16th eligible check for barrels, single or double chests (including trapped), shulker boxes, dispensers and droppers. Only with hopper.machines enabled, for hoppers, crafters, brewing stands, all three furnace types, decorated pots, shelves, chiseled bookshelves and jukeboxes, recheck on the fourth. Only ordinary vanilla container classes qualify. Pending loot, custom containers and mobile inventories use the original checks. Hopper access rules, sided slots and the barrel and chest transfer limits still apply. Leave hopper.idle at 1 and hopper.wake off to isolate these options. Silent changes may delay transfer. Avoid timing-sensitive sorters.

通常の樽、チェスト・トラップチェスト（大チェストの両側を含む）、シュルカーボックス、ディスペンサー、ドロッパーは最大16回目の確認で再走査する。追加で hopper.machines を有効にした場合のみ、ホッパー、自動作業台、醸造台、かまど・溶鉱炉・燻製器、飾り壺、棚、模様入りの本棚、ジュークボックスは最大4回目。対象はゲームがホッパーの接続先として返した標準クラスに限る。変更通知で判定を破棄する。未生成の戦利品、独自の収納、移動する収納は通常処理を使う。方向や搬入出の制約、一括輸送の対象は変えない。単独で試すときは hopper.idle を1、hopper.wake をオフにする。通知されない変更で遅れる場合があるため、タイミング依存の装置には注意。

Combining XP runs before normal award grouping. Existing multi-unit orbs and orbs following a player cannot receive a sum. The cap applies to each sum, not to all vanilla awards. This changes pickup granularity, Mending distribution, expiry and multiplayer collection. Disabling it leaves existing orbs intact.
合算は通常の経験値グループ化より先に試す。複数回分を保持するオーブとプレイヤーを追跡中のオーブには加算しない。上限は合算時だけに適用する。取得単位、修繕の配分、消滅時刻、取得者が変わり得る。オフに戻しても合算済みのオーブは分割されない。

## Batch 12 · Hopper transport / ホッパー輸送

These dedicated Fabric options can override the bulk preset. Each successful batch comes from one slot. The destination still enforces stack limits. A partial insertion leaves the remainder in the source. A changed interval also governs an empty receiving hopper, preserving the tick-order correction with a minimum of one tick.

bulk の初期値も個別指定で変更できる。1回につき搬出元の1枠を使い、入り切らない分は元の枠に残す。間隔を変更した場合、空のホッパーの受け取り時にも反映する。処理順による1 Tickの補正後も最小値は1 Tick。

| Key | Default | Effect / 効果 |
| --- | --- | --- |
| hopper.intake | 1 | Pull 1–64 items from a regular barrel or single chest / 通常の樽・単体チェストからの吸い出し数 |
| hopper.linkAmount | 1 | Push 1–64 items into a regular hopper / 通常のホッパー同士の押し出し数 |
| hopper.route | false | Direct delivery through empty, enabled hoppers / 空の稼働中ホッパーを経由した直送 |
| hopper.routeCache | false | Reuse up to 16 positions per sending hopper while routing / 直送経路の座標を最大16個再利用 |
| hopper.autoWatch | false | Restrict enabled input and full watches to chests (including trapped and double), barrels and shulker boxes / 有効な空・満杯監視をチェスト類、樽、シュルカーに限定 |

The following flat YAML example is for a dedicated bulk storage line. It affects **all eligible hoppers in the server**. Test on a copy. For physical transfers at every hop, set `hopper.route` to false. For normal timing and quantity, restore interval 8 and all four amounts to 1.

以下は大量輸送向けの設定例。**サーバー全体の対象ホッパーに作用する**ため、複製したワールドで試すこと。各段で実物を受け渡す場合は hopper.route を false にする。通常の間隔と個数に戻すには間隔を8、4種類の個数を1に戻す。

```yaml
hopper.interval: 8
hopper.intake: 16
hopper.linkAmount: 16
hopper.amount: 16
hopper.chestAmount: 16
hopper.route: true
```

With the original limits, a push may bypass 1–15 empty relays within the same chunk, following their output directions to a plain barrel or single chest. The limit is the smaller of linkAmount and the destination amount. Intermediate cooldowns, comparator pulses and side extraction opportunities are bypassed. Relays remain real blocks with normal ticks. Every push rechecks block entities, directions, enabled state and contents. If the route is invalid, locked, cyclic, outside the chunk, occupied or cannot accept any items, Dust attempts the usual adjacent push with the configured link amount. A locked hopper can still receive a physical push. There is no queue or virtual inventory to save. Disable routing on sorters, gated lines or with mods that intercept transfers.

初期上限では、同じチャンク内で空の中継ホッパー1〜15台の出口をたどり、通常の樽または単体チェストへ直送できる。上限は linkAmount と搬出先の設定の小さい方。中継段の待機、コンパレーター出力や横からの取り出し機会は省略される。各ホッパー自体の Tick は残る。毎回ブロックエンティティ、方向、稼働状況と中身を確認する。中継のロック、在庫、循環、チャンク境界、搬入不能などでは設定した個数で隣への搬出を試す。ロック中でも隣から押し込まれる場合がある。仮想在庫や輸送待ちの永続データは作らない。仕分け機、信号制御や搬送を変更する Mod と併用する場合は直送を無効にする。


## Batch 13 · Long lines / 長距離輸送

In dedicated Fabric `config/dust.yml`, `preset: bulk` sets intake, linkAmount, amount and chestAmount to 64, enables route, wake and storageSleep, sets routeLimit to 127 and relayIdle to 8. The interval stays at 8 ticks. Other features keep vanilla defaults. Explicit overrides win. This changes **every eligible line** and can break sorters, locks that rely on intermediate timing and comparator circuits. Test in a copy.

専用 Fabric の `config/dust.yml` で `preset: bulk` を指定すると、吸い出し・中継・樽搬出・単体チェスト搬出を各64個にする。直送、空樽監視、収納休眠を有効化し、中継上限は127台、中継の確認間隔は8 Tick。転送間隔は8 Tickのまま。ほかの機能は vanilla と同じで、個別指定を優先する。**対象の全輸送路に作用する。** 途中の信号や搬送時間に依存する仕分け機等に影響するため、複製したワールドで試すこと。

| Key / キー | Default / 通常 | bulk | Behavior / 動作 |
| --- | --- | --- | --- |
| hopper.routeLimit | 15 | 127 | 1–127 empty relays after the source. The destination is separate. / 発送元と終点を除く空の中継台数 |
| hopper.crossChunks | false | false | Allow routes into already loaded, entity-ticking chunks only. / 読み込み済みでエンティティ更新中の隣接チャンクへ延長 |
| hopper.relayIdle | 1 | 8 | 1–64 eligible ticks between intake checks for empty relays after a successful route. / 直送に成功した空の中継器で吸い込みを再確認する間隔 |
| hopper.storageSleep | false | true | Watch empty single chests, single trapped chests and shulker boxes above empty hoppers. / 空の単体チェスト・単体トラップチェスト・シュルカーボックスを直下から監視 |

Long routes still inspect each relay at send time. Any failed path follows the normal adjacent transfer with the configured quantity. No intermediate items are held outside the world. Routing never requests a new chunk beyond the ordinary first hop. A successful push grants each traversed relay 64 eligible empty polls of reduced intake frequency. Traffic renews this window without resetting the countdown. Changes to a watched source take precedence. Other inputs can be delayed, including loose items or new containers. Nonempty relays immediately leave this sleep path. Empty storage uses the same dirty notifications as barrels and rechecks after at most 63 skipped polls. Unannounced stack edits can be delayed. Reloading replaces the policy and invalidates sleep decisions.

直送のたびに経路を検査する。失敗時は設定個数で隣への搬出を試す。仮想在庫は持たず、通常の隣接処理より先のチャンクを新たに読み込まない。中継の吸い込み間引きは、直送成功後の空かつ動作可能な64回が対象。連続輸送でも次の確認を先送りしない。監視中の収納変更が優先され、中継に中身があれば休眠を解除する。落下物や新しい収納からの回収は遅れる場合がある。空の収納は変更通知を使い、通知がなくても最大63回の省略後に再確認する。設定の再読み込みで監視判断を破棄する。

## Batch 14 · Optional transport and drops / 直送経路とドロップの実験

All three switches default to false, including in bulk. Test on a disposable world copy.

- `hopper.virtual: true` enables routing unless `hopper.route: false` is explicit. After a successful push inside one chunk, remember the relays and output coordinates for that source. Recheck every relay's state, removal, loot table and contents before each push. Look up the output live. Changed lines take the normal route search or physical first hop. A path leaving the chunk never acquires a binding. No stock is stored outside inventories. This still checks each relay and can change comparator signals and transfer timing. It is intended for dedicated storage lines.
- `drops.pile: true` lets one merge search group 16–1,024 identical, coincident, untargeted vanilla drops with the same count, default components and a stack limit of at most 64. Each pair still goes through Minecraft's merger. Consolidation can happen earlier, changing the surviving entities and pickup timing.
- `drops.fit: true` filters out incompatible types and pairs that cannot fit in one stack, using current counts. It defers to the existing candidate rules when adaptive range needs original neighbour counts. Type and spatial indexes remain independent. Automatic selection samples up to 64 entries spread across the section.

3項目とも bulk を含め既定はオフ。ワールドの複製で検証する。

- `hopper.virtual: true` を指定すると `hopper.route: false` を明示しない限り直送を有効にする。同一チャンク内で直送に成功した発送元が中継機と出口座標を覚える。毎回すべての中継機の状態、撤去、未開封の戦利品、在庫を調べ、出口は現物を確認する。経路変更時は再探索か通常の隣接搬送に戻る。途中でチャンクを越える経路は記憶しない。外部に在庫は持たない。信号や搬送タイミングが変わるので、仕分けのない専用線向け。
- `drops.pile: true` では同じ位置・種類・個数で、取得者指定や追加データがなくスタック上限64以下の通常ドロップ16〜1,024体を、1回の検索で順にまとめる。個々の合流は Minecraft の処理を使う。合流が早まり、残る個体や回収タイミングが変わることがある。
- `drops.fit: true` は種類や現在の個数から1スタックに収まらない組を候補から除く。近隣数が必要な可変範囲の使用中は従来の判定を優先する。種類・位置の索引とは独立して指定できる。自動索引は区画全体から最大64体を分散して調べる。

## Batch 15 · Maps and leaves / 額縁の地図と葉

Both changes require explicit configuration on the dedicated server. All presets use these defaults. To exclude either hook at startup, set `maps: false` or `leaves: false` in [dust-hooks.yml](switches.md).

Fabric 専用サーバーの `config/dust.yml` で個別に設定する。全プリセットの既定値は次の通り。起動時にフックごと除外する場合は [dust-hooks.yml](switches.md) に `maps: false` または `leaves: false` を指定する。

```yaml
decor.mapEvery: 1
leaves.fast: false
leaves.perTick: 8
```

- `decor.mapEvery` (1–6) samples the player loop for maps in vanilla item frames once per N regular 10-tick checks. The tracker processes the first map and each observed change of map ID immediately at the next regular check. Later checks use a phase based on the frame ID. Setting 4 can add up to 30 ticks of latency for a new viewer or color update. Rapid changes may coalesce. Decoration updates can take longer. Frame metadata still synchronizes normally.
- `leaves.fast` requests an early random tick when a scheduled distance update changes a nonpersistent Minecraft leaf from supported to unsupported. Replacing the log afterwards may be too late. This changes drop timing. `leaves.perTick` (1–1024) limits early attempts per server tick across worlds. Up to 4096 excess positions wait for a state and support recheck. Overflow falls back to natural decay. Normal random ticks remain independent. Persistent leaves and worlds with zero random tick speed are excluded.

- `decor.mapEvery`（1〜6）は通常・輝く額縁の地図に対するプレイヤーごとの処理を、通常の10 Tickごとの検査のうち指定回数に1回実行する。最初と地図IDの変更時にはその検査で処理し、以後は額縁のIDで処理回を分散する。4に設定すると新しい閲覧者や色の更新が最大30 Tick余分に待つことがある。途中の変化がまとまることがあり、装飾の反映にはさらに時間がかかり得る。額縁本体の同期は継続する。
- `leaves.fast` は、予約された距離更新で支えを失った通常の葉に対して、早期の落葉を試す。原木をすぐに戻しても間に合わない場合がある。全ワールド合計で1 Tickに `leaves.perTick`（1～1024）件まで試し、残りは4096件まで保留して状態と支えを再検査する。あふれた分は自然落葉に任せる。通常のランダム Tick は制限しない。永続化された葉やランダム Tick 速度が0のワールドは対象外。

## Cache accounting / キャッシュの計測

For two snapshots of `/dust config` in the same configuration, divide the change in hits by the change in requests. Treat a zero denominator as no observations. Settings reload, lifecycle cleanup and resets can invalidate comparisons.

同じ設定中に `/dust config` を2回取得し、ヒット数の差を照会数の差で割る。照会がなければ未測定。設定再読込やサーバー停止、統計リセットをまたいで比較しない。

| Cache / 対象 | Hits / 再利用 | Requests / 対象照会 |
| --- | --- | --- |
| Item block space / アイテム周囲の空間 | spaceHits | spaceRequests |
| Water currents / 水流 | flowHits | flowRequests |
| Revisit payload / チャンク再送 | hits | packetRequests |

Request counters begin after eligibility checks. Revisit requests include attempts that skip reuse under the cache policy. `bytes` counts retained payload bytes, with shared buffers counted once. It excludes JVM object overhead and item cache memory. `packets` counts indexed entries and may include entries without a payload.

各照会数は適用条件を満たした時点から数える。再送では再利用を見送った照会も含む。`bytes` は共有分を一度だけ数えた保持中のペイロードのバイト数。オブジェクトの管理領域やアイテム用キャッシュは含まない。`packets` は索引の件数で、ペイロードのない項目も含む。
