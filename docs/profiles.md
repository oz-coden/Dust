# Fabric server profiles / Fabric サーバー設定

[Setup / 導入](fabric.md) · Minecraft Java Edition 26.4.1

Create `config/dust.properties` using UTF-8. Write one key=value per line. Blank lines and whole lines starting with # are ignored. The server reads this file at startup and on the admin command `/dust config reload`. A missing file restores defaults. Unknown keys, duplicates or invalid values reject the entire file. A failed reload leaves the current state intact. In-game switches are temporary and a successful reload replaces them. Use `/dust config` for the selected profile and tuning values, then `/dust status` for actual feature switches.

`config/dust.properties` をUTF-8で作成し、1行に1つの key=value を書く。空行と # で始まる行は無視する。起動時と管理者コマンド `/dust config reload` で読み込む。ファイルがない場合は既定値に戻る。未知のキー、重複、不正な値があるとファイル全体を適用せず、再読み込み時は直前の設定を維持する。ゲーム内の切り替えは一時的で、再読み込みに成功すると置き換わる。`/dust config` は設定値、`/dust status` は各機能の現在のモードを表示する。

```properties
preset=compatible
priority=cpu
feature.slots=false
```

| preset | Enabled switches / 有効な機能 |
| --- | --- |
| vanilla (default / 既定) | None / すべて無効 |
| compatible | candidates, slots, goals |
| balanced | compatible + selection, ranges, loads, uniform, paths |
| performance | balanced + noise, blend, biomes, palettes, walk |

Override any switch listed in `/dust status` with `feature.<name>=true` or `false`. This selects on or off. Use commands for verification, observation and adaptive pacing. Profile names describe the selection, with no guarantee of compatibility with other mods.

`/dust status` の各スイッチは `feature.<名前>=true` または `false` で上書きできる。照合・観測・負荷連動の保存制御はコマンドから選ぶ。プリセット名は選択内容の目安で、他Modとの互換性は個別に確認する。

`priority` controls candidate retention only. When candidates is active, mixed sections with at least 16 entries may retain non-item entries up to a quarter of the section size, capped at 4 (balanced, default), 8 (cpu) or 0 (memory). Membership changes invalidate the list. New limits take effect on the next eligible query. Item-only sections remain eligible in every profile with candidates enabled.

`priority` は衝突候補の保持上限だけを変える。candidates が有効で16体以上の混在区画では通常のドロップ以外を最大で全体の4分の1まで保持する。上限は balanced（既定）で4体、cpu で8体、memory で0体。出入りで破棄し、設定変更は次の対象検索で反映する。ドロップだけの区画はどの優先設定でも省略対象になる。

## Independent experiments / 個別試験

These keys are independent of presets. All default to false or vanilla timing. Changing cadence can break sorting, comparator behavior, automation and mob interactions. Try a disposable copy first. Existing hopper cooldowns can persist after a reload.

下記はすべてプリセットから独立し、既定では無効または通常の間隔。間隔の変更は仕分け、コンパレーター、自動化設備や動物の反応に影響する。検証用コピーで試すこと。既存のホッパーの待ち時間は設定を戻した後も残ることがある。

| Key | Default / 既定 | Scope / 適用範囲 |
| --- | --- | --- |
| hopper.interval | 8 | 1–64 ticks after a successful operation, including pulls / 吸引を含む成功後の待機 |
| hopper.amount | 1 | 1–16 items from one slot pushed into a plain barrel only / 通常ホッパーから通常の樽へ1枠から押し出す最大数 |
| hopper.idle | 1 | 1–20 eligible ticks per empty hopper poll / 空のホッパーの確認間隔。中身が入ると通常の確認に戻る |
| mob.passenger | 1 | 1–20 ticks per AI step while riding a Boat / ボート乗船中のAI実行間隔 |
| mob.confined | 1 | 1–20 ticks per AI step in a stationary 1×1 enclosure / 静止中の1×1の囲い内でのAI実行間隔 |
| crop.speed | false | Same-chunk growth calculation with unchanged randomness / 同一チャンク内で成長係数の計算を短縮。乱数は元のまま |

AI throttling only covers adult pigs, cows and sheep. Movement, environmental damage and world ticks continue. The enclosure check requires full collision blocks at two heights on four sides, away from chunk edges. Breeding, leashes, targets, recent damage, fire and fluids disqualify a mob. Interactions can still be delayed. Use separate settings for riding and confinement.

AI間引きの対象は成体のブタ・ウシ・ヒツジ。物理更新や環境ダメージ、ワールドのTickは継続する。囲い判定はチャンク内部で四方が高さ2の完全な衝突ブロックで囲まれた場合に限定する。繁殖中、リード装着中、攻撃対象あり、負傷直後、炎上中、水中や溶岩中などでは間引かない。プレイヤーへの反応が遅れる可能性がある。乗船中と囲い内の設定は独立している。
