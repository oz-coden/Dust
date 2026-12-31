# Fabric α42 · Activation and caches / 稼働制御とキャッシュ

[Profiles / プリセット](profiles.md) · [Startup switches / 起動設定](switches.md) · [Chunk protocol / チャンク通信](batch17.md)

For Minecraft 26.4.1 dedicated servers. All additions are opt-in. Put flat keys in `config/dust.yml` and use `/dust config reload`. Test timing changes in a disposable world. Existing presets keep the prior timings.

Minecraft 26.4.1の専用サーバー向け。追加機能は既定で無効。`config/dust.yml` にフラットなキーを書き、`/dust config reload` で反映する。既存プリセットのタイミングは変わらない。間隔を変える場合は検証用ワールドで動作を確認する。

## Experiments / 個別設定

| Key | Default | Scope / 対象 |
| --- | --- | --- |
| `items.cells` | false | Cache clear block space for grounded, horizontally stationary drops. / 接地し水平移動のないドロップの空間判定。 |
| `items.water` | false | Allow clear air and water cells for submerged drops. / 水中のドロップについて空気と水で構成される空間を調べる。 |
| `drops.wetMerge` | 1 | 1–8. Run the first and then every Nth eligible tick merge in water. / 水中での通常の合流機会を初回と以後N回ごとに限定。 |
| `mob.range` | 48 | 1–256 blocks, 3D distance to the nearest player in that dimension. / 同ディメンションの最寄りプレイヤーとの三次元距離。 |
| `mob.inactive` | 1 | 1–20. AI step interval for eligible distant idle animals. / 遠方で静止した対象動物のAI実行間隔。 |
| `mob.repath` | 20 | 20–100. Cooldown for delayed recomputation of an existing path. / 既存経路の再計算の待ち時間。 |
| `mob.memories` | false | Check the last unmet immutable prerequisite first. / 最後に失敗した記憶条件を先に再確認。 |
| `sleep.furnace` | false | Skip cold, zero-progress furnaces, blast furnaces and smokers missing input or fuel. / 燃焼・進行がなく材料または燃料が空のかまど系。 |
| `sleep.brewing` | false | Skip empty brewing stands once bottle state is synchronized. / 瓶表示を同期した空の醸造台。 |
| `recipes.cooking` | false | Up to 128 type and item pairs per recipe map. / 精錬・溶鉱・燻製・焚き火をレシピ種別とアイテムで最大128組まで保持。 |
| `network.auto` | false | With terrain replay, grow the sender budget when recently evicted chunks return. / チャンク再送省略時に追い出した座標を再訪すると履歴上限を拡張。 |

Both space options require `feature.items: true` and the section stamps installed by the revisit hook. The proof covers one section including a one-block margin. Changes to a cell, its margin or the section token force a fresh check. Entity collisions, borders, fluid movement, age and pickup still run. The sparse candidate shortcut uses a count attached to the source item's section. Below `candidates.minimum` the original query covers all neighbours. Turn these experiments off if another mod replaces collision semantics or writes palettes outside section mutation hooks.

空間判定の2項目には `feature.items: true` と revisit の変更監視が必要。周囲1ブロックも含めて同一セクションに収まる場合に限り、対象範囲と変更トークンを照合する。エンティティ衝突、境界、流体移動、寿命、拾得は継続する。候補省略では検索元のセクションの総数も参照し、しきい値未満では隣接区画も通常探索する。衝突規則を変えたりセクションの変更通知を通さずパレットを直接編集したりするModとの併用時は無効化を推奨。

## Timing and compatibility / 挙動と互換性

Water merge spacing can delay consolidation and change ownership timing, collection and expiry. Only unowned vanilla drops qualify. For animals the new range rules cover adult pigs, cows, sheep, chickens and turtles. They exempt young, hurt, targeted, mounted, leashed, breeding, named, swimming or otherwise guarded animals. A walking animal keeps its AI. The optional path cooldown also affects moving eligible animals. The older passenger, enclosure and unobserved policies remain independent. The memory check re-reads the current brain and never memoizes a successful decision. Time and world predicates continue to run when requirements pass.

水中の合流間隔を変えると、回収や消滅に影響しうる。所有者指定のない通常のドロップが対象。距離制御の対象は成体のブタ・ウシ・ヒツジ・ニワトリ・カメ。負傷、標的、乗車、リード、繁殖、名札、水中などの例外を設けている。歩行中のAIは維持するが、経路再計算の待ち時間は移動中にも適用する。既存の乗車・閉所・非追跡時設定は別に有効になる。記憶条件はその時点の状態を再確認し、成功を固定しない。時間や外界を参照する条件は前提を満たした場合に通常どおり評価する。

Machine guards still visit each ticker and read live slots. A fuel write wakes processing on the next tick. No sleeping registry is persisted. Cooking candidates retain custom ingredients and original order. Final matching runs in Minecraft. Disable `furnace`, `brewing`, `repath` or `memoryGate` in `dust-hooks.yml` to remove the corresponding startup hook.

設備は毎Tick訪問し、現在のスロットとタイマーを確認する。燃料の追加は次のTickから反映され、休眠情報は保存されない。調理候補は独自材料と元の順序を保持し、最終照合をゲームに任せる。起動時の除外は `dust-hooks.yml` の `furnace`、`brewing`、`repath`、`memoryGate` で個別に指定できる。

With `network.terrain: true` and compatible peers, automatic mode starts at up to 2 MiB per connection and doubles on recent eviction misses until `network.mib` (1–16) is reached. Default ceiling in automatic mode is 8 MiB, or 4 with memory priority. Up to 512 evicted keys are remembered. The limit resets on disconnect or reload. No extra packet types are required. The spatial tracking model in the benchmark project is a synthetic coverage test only.

`network.terrain: true` と対応クライアントが必要。自動モードは接続ごとに最大2 MiBで始め、直近の追い出し座標を最大512件記録する。再訪に応じて `network.mib`（1～16）まで倍増する。自動時の既定上限は8 MiB、メモリ優先時は4 MiB。接続終了または再読み込みでリセットされる。ベンチマークの空間索引は追跡対象の取りこぼしを検査する合成モデルで、実際の追跡処理には適用しない。
