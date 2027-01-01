# Fabric configuration / Fabric 個別設定

Minecraft 26.4.1 · Dust alpha.53

Create only the UTF-8 files you need under the instance's `config/` folder. Each uses a **flat YAML subset**. Write one dotted key and plain scalar per line, with a space after the colon. Comments starting with # are allowed. Nested mappings, quotes, lists, duplicate keys and unknown options are rejected. A missing file restores defaults. Explicit values override presets in any order. Reload failures retain the last applied policy.

インスタンスの `config/` に必要なファイルだけを UTF-8 で作成する。YAML のうち、階層なしの「キー、コロン、半角空白、値」と # コメントに対応。入れ子、引用符、リスト、重複、未知の項目は使えない。明示した値をプリセットより優先する。再読込の失敗時は現在値を維持し、ファイル削除後の再読込で既定値に戻る。

## Dedicated server / 専用サーバー · dust.yml

No settings file selects `optimized`. A file without a preset starts from `vanilla`.
設定ファイルなしでは `optimized`、ファイル内でプリセットを省略すると `vanilla` です。

[Water and fluid searches / 水中判定と流体探索](water.md)

```yaml
preset: aggressive
xp.group: false
feature.paths: false
drops.filter: true
drops.range: 1
cache.entries: 64
cache.kib: 8192
```

Use `/dust config reload`. Keep only one of `dust.yml` and `dust.properties`. All [server profile keys](profiles.md) work in either format. The example opts into performance features except path optimization, keeps ordinary XP and pickup merge distance, and enables packet caching and sharing.

`/dust config reload` で適用する。`dust.properties` との併用は不可。[既存の設定一覧](profiles.md)の全項目を指定できる。例では aggressive から経路探索の最適化と経験値の集約を外し、ドロップ合流距離を通常に戻す。ホッパー・作物・Mob の間隔変更は別途指定する。

| Key | Default → aggressive | Scope / 効果 |
| --- | --- | --- |
| xp.group | false → true | Same-value XP awards / 同じ値の経験値の集約 |
| drops.range | 1 → 3 | Horizontal search multiplier 1–6, 0.5 blocks per step / 合流探索の水平範囲倍率。1段階あたり0.5ブロック |
| drops.filter | false → true | Skip different ordinary item types before collecting candidates / 異種の通常アイテムを候補リストから除外 |
| chunk.revisit | false → true | Reuse unchanged section bytes / 未変更のチャンク内セクションの再送データを再利用 |
| cache.share | false → true | Share identical whole payloads within that cache / 同じ内容のバイト列を共有 |
| cache.entries | 64 | 1–512 entries, including bypass windows / 休止中を含む件数 |
| cache.kib | 8192 | 1–65536 KiB, unique payload bytes only / 重複を除く保持バイト列の上限 |

A wider range can merge drops across walls, change collection order and increase search cost. XP grouping can change pickup timing. Use a test world first. Sharing trades comparison work for space and only applies with chunk.revisit. Limits exclude metadata, temporary buffers and the rest of the heap. Reload clears the cache. Level unload releases that dimension. Inspect bytes, hits, shared reuses and evictions with `/dust config`.

範囲拡大は壁越しの合流や回収順の変化、探索負荷の増加を招くことがある。経験値の取得タイミングも変わり得るため、テスト用ワールドで試す。共有は chunk.revisit 使用時のみ有効で、比較処理が増える。容量上限に管理情報や一時領域、ほかのヒープ使用量は含まない。再読込で全件、ディメンション終了時に該当分を解放。`/dust config` で保持量・ヒット・共有・追い出し回数を確認できる。

### Priority and adaptive options / 処理の優先度と自動調整

As of alpha.32, priority also controls defaults for packet retention, sharing and item filtering. Existing explicit options win. When upgrading an aggressive CPU profile, set `cache.share: true` and `drops.filter: true` explicitly to retain the previous behavior. No priority enables the revisit cache on its own.

α32 では優先設定によって保持上限と共有・絞り込みの既定値も変わる。明示した値は常に優先される。従来の aggressive と cpu の組み合わせで共有・絞り込みを維持する場合は両方を true と指定する。優先度だけで再送キャッシュは有効にならない。

| priority | cache.entries | cache.kib | aggressive defaults for drops.filter and cache.share / 両設定の既定値 |
| --- | ---: | ---: | --- |
| balanced | 64 | 8192 | true |
| cpu | 128 | 16384 | false |
| memory | 32 | 2048 | true |

- `drops.adaptive: true` uses drops.range as the search maximum. Count ordinary candidates of the same item type once within that box. Below four neighbours use ×1, from four to eleven use at most ×3, otherwise use the maximum. Owner, component and stack checks still apply at merge time. The wider search still costs CPU. Default false.
- `xp.rest: true` postpones three of four periodic merge scans for grounded ordinary orbs moving ≤0.0001 blocks per tick horizontally and ≤0.05 vertically without an attraction target, outside water and lava. The first scan and pickup, attraction and age updates remain active. Merges can be delayed by 60 ticks. Default false.
- `cache.sample: true` (default) indexes candidates by length and nine small samples when sharing is enabled. Reuse requires full byte equality. Collisions may reduce sharing. False selects the original full-key index.

- `drops.adaptive` は既定オフ。drops.range を上限として一度探索し、同種の通常アイテム候補が4体未満なら等倍、4〜11体なら最大3倍、12体以上なら指定倍率で合流を試す。所有者・付加情報・上限は合流時に従来どおり判定する。広く探すコストは残る。
- `xp.rest` は既定オフ。接地中で水平速度が毎Tick 0.0001ブロック以下、鉛直速度の絶対値が0.05以下で、水・溶岩の外にあり、追跡先がない通常の経験値オーブで、初回以降の定期合流探索を4回中1回にする。吸引・取得・寿命は毎回処理する。合流は最大60 Tick遅れ得る。
- `cache.sample` は既定オン。共有時に長さと9か所の抜き取りで候補を探し、全バイト一致時のみ共有する。衝突時は共有率が下がる場合がある。false で従来の全体を使った索引に戻す。

## Client / クライアント · dust-client.yml

```yaml
preset: aggressive
frames.reduce: false
frames.hideBorder: false
frames.cacheBorder: false
signs.reduce: true
signs.outline: near
occlusion.enabled: true
occlusion.rest: true
occlusion.groups: false
occlusion.leaves: false
gear.self.armor: hide
gear.others.armor: show
gear.stands.hands: near
```

Loaded on join or `/dustclient reload`. [Commands](client.md) are temporary. `/dustclient full` resets this connection only. Vanilla shows all equipment and keeps original rendering. Balanced enables occlusion with idle sampling. Aggressive also enables groups, reduces distant frame contents and sign text, uses near outlines and sets all armor stand layers to near. Leaves are opt-in and require opaque leaves. Other equipment remains visible unless explicitly configured.

接続時または `/dustclient reload` に読み込む。[コマンド](client.md)は一時変更で、`/dustclient full` は接続中だけ通常に戻す。vanilla は通常表示、balanced は遮蔽と休止、aggressive はさらに一括判定、遠距離の額縁の中身と看板文字の省略、縁取りと防具立て全装備の near を有効にする。葉は不透明描画時のみ別途指定。他人の装備は明示しない限り残る。

- `signs.outline` accepts `vanilla`, `plain`, `shadow`, `near`, `auto`.
- `gear.<self|others|mobs|stands>.<armor|glint|trim|hands|wings>` accepts `show`, `near` (≤16 blocks), `hide`.
- Other client switches accept `true` or `false`. Occlusion sub-options require `occlusion.enabled`.

## Startup conflicts / 起動時の競合 · dust-hooks.yml

```yaml
xp: false
drops: false
```

Restart after editing. A false value excludes the corresponding Mixin family even if the runtime profile requests it. True permits injection and leaves the runtime setting in control. Invalid hook files can prevent startup. Correct or remove the file to recover. Disabling hooks can remove related counters. Keep all hooks for benchmarking.

変更後は再起動する。false はプリセットやコマンドにかかわらず該当する Mixin を除外する。true は差し込みを許可し、有効化は通常設定に従う。不正な場合は起動に失敗することがあるため、修正するかファイルを取り除く。関連する計測も止まる場合がある。ベンチマーク時は全フックを許可する。

Use `/dust hooks` to list available and excluded server groups. It reports Dust's [startup decisions](../dust-fabric/src/main/java/com/oz_coden/dust/fabric/HookPlan.java). It cannot detect arbitrary changes by other mods. The independent client switches are `occlusion` and `frames`.

- With `server.trim: true`, request the server groups you need. Dust includes prerequisites. Explicit exclusions take priority.
- `revisit` and `flow` require `sectionStamp`. With `sectionStamp: false`, both are excluded. The basic `items` check still works without cell caching.
- Selecting `furnace`, `brewing`, `crafter` or `shulker` includes the shared `machines` hooks. Selecting `machines` includes all four unless individually excluded. Setting it to false excludes all four.
- `/dust config` shows the applied file settings. Compare `requestedFeatures` with `/dust status` for the current [command modes](../dust-server/src/main/java/com/oz_coden/dust/server/ServerFeature.java). An excluded feature reports `unavailable` and refuses mode changes. A verification mismatch stops that session and reports `failed`. Resetting counters leaves a failed feature off. To retry, set the mode explicitly or reload the configuration.

`/dust hooks` で専用サーバーの各グループを確認できる。表示は Dust 自身の起動時の選択に基づき、他 Mod による変更は検出しない。クライアントには独立した `occlusion` と `frames` がある。

- `server.trim: true` では必要なグループを指定する。依存先も読み込むが、明示した除外を優先する。
- `sectionStamp: false` は変更監視が必要な `revisit` と `flow` を除外する。`items` の基本判定はセルのキャッシュなしで使える。
- `furnace`、`brewing`、`crafter`、`shulker` は個別指定でも共通処理を読み込む。`machines: true` は個別に除外した設備を除く全種類を読み込み、`machines: false` は全種類を除外する。
- `/dust config` の `requestedFeatures` は読み込んだ設定、`/dust status` は現在のモードを示す。起動時に除外した機能は `unavailable` となり、モード変更を拒否する。照合不一致で停止した機能は `failed` と表示し、カウンターをリセットしても停止を維持する。再試行にはモードを明示するか、設定を再読み込みする。

## Batch 12 · Optional optimizations / 追加の最適化

The following server flags default to false for every preset. See [hopper transport](profiles.md#batch-12--hopper-transport--ホッパー輸送) for the separate transfer controls. Each flag can be changed with a configuration reload.

専用サーバー向け。全プリセットで既定オフ。輸送関連の設定は[ホッパー輸送](profiles.md)を参照。設定の再読み込みで反映する。

- `drops.index` groups ordinary drops by item type. `drops.grid` indexes their horizontal bounds in four-block cells. They apply only to merge searches in sections with 32–1024 ordinary drops. Small type buckets skip the grid. The exact intersection and vanilla merge tests still run in source order. Changes of membership, item or occupied cells invalidate the index. After a rebuild, further invalidations fall back to scanning for the rest of the tick. Indexes trade memory for fewer candidate checks and are rebuilt lazily.
- `drops.index` は種類別、`drops.grid` は水平4ブロックごとの索引。通常のドロップが32〜1,024体ある区画の合流探索に限る。種類別候補が少ないときは位置索引を使わない。元の順で交差と合流条件を再判定する。出入り、中身や区画の変化で無効化し、同一 Tick 内で再構築済みなら通常走査に戻す。メモリと候補検査回数の交換になる。
- `cache.sections` requires `chunk.revisit` and `cache.share`. Deduplicate exact section bytes within and across packets. This can increase first-write CPU time and metadata. Reported bytes count retained payloads only. Shared counts now refer to section reuses. Packet frequency is unchanged.
- `cache.sections` は上記2項目との併用で、同じセクションのバイト列を送信データ内・データ間で共有する。初回の比較負荷と管理情報が増える場合がある。保持量はバイト列のみ、共有数はセクション単位。送信頻度は変えない。
- `xp.ground` skips up to three in four downward moves for stationary, untracked ordinary orbs centered over stone, cobblestone, smooth stone or deepslate. Recheck support on each tick. Movement callbacks can change. Attraction, age and pickup still run.
- `xp.ground` は追跡先がなく石・丸石・滑らかな石・深層岩の1ブロック内に静止するオーブの下向き移動を最大4回中3回省略する。足場は毎回確認する。移動イベントは変わり得る。吸引、寿命、取得処理は維持する。

## Batch 13 · Index selection / 索引の選択

Set `drops.autoIndex: true` to choose a single index or a scan per section. This enables both candidate methods unless explicitly disabled by `drops.index: false` or `drops.grid: false`. CPU, balanced and memory priority require 32, 64 and 128 drops respectively for type indexing. A sample of up to 64 items qualifies if at least one eighth differ from its first item. Grid indexing requires double the count and at least four touched cells. Membership, item and cell changes still invalidate the relevant index. Scan decisions can persist until membership or settings change. Priority changes the allocation threshold, never the query box.

`drops.autoIndex: true` では種類別・位置別・全走査から一つを選ぶ。種類別と位置別は個別に false を指定して除外できる。種類別は CPU 優先で32体、標準で64体、メモリ優先で128体以上が対象。区画全体から分散して選んだ最大64体のうち先頭と異なる種類が8分の1以上なら種類別を優先する。位置別はその倍の個体数と4区画以上の広がりが条件。全走査の選択は出入りや設定の変更まで残り得る。優先度は探索範囲に影響しない。

See [long lines](profiles.md) for the bulk preset and [frame detail](client.md) for `frames.detail` and `frames.hideBorder`. 大量輸送と額縁の各設定はリンク先を参照。

### Dedicated server baseline / 専用サーバーの切り分け

`server.mixins: false` in `dust-hooks.yml` excludes **all Dust dedicated server mixins**, including profiling and accessors, at the next launch. It takes precedence over individual opt-ins. Client mixins, Fabric events, commands and the standard tick monitor remain registered. To measure the switch itself, use a fresh instance with no `dust.yml` or legacy settings. All command-controlled features then report `unavailable`. Remove the switch and restart to restore normal operation.

`dust-hooks.yml` に `server.mixins: false` を指定すると、次回起動時に計測用・アクセサーを含むDustの専用サーバー向けMixinをすべて除外する。各機能の許可より優先する。クライアント側、Fabricイベント、コマンド、基本のTick計測は残る。切り分けには `dust.yml` と旧形式の設定を置かない新規環境を使用する。コマンドでモードを指定できる全機能が `unavailable` になる。指定を削除して再起動すると通常に戻る。

[Crafting candidates and optional terrain replay / 作業台の候補と地形の再送省略](batch17.md)
