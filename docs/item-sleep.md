# Fabric 26.4.1 · Full server trial and resting drops / 全機能の試験と静止アイテム

## Full profile / 一括設定

Use a copy of the world. With a dedicated α51 server, put these two lines in
`config/dust.yml`. Use only one of the YAML and legacy properties files.

専用サーバー α51 で複製したワールドを使い、次の2行を `config/dust.yml` に指定します。
同じ項目を重複させず、旧形式の dust.properties と併用しないでください。

```yaml
preset: full
priority: cpu
```

The profile requests all 20 server features in `/dust status`, including the
fixed [save pacing](saves.md) experiment. It also enables the switches below.
In α52 the [no-file profile](profiles.md) is optimized. Item sleep remains opt-in. Clients need no mod.

`/dust status` の20機能をすべて on にします。[先行保存](saves.md) は固定上限5件の on です。
さらに次の個別設定を有効にします。α52 の[ファイルなしの既定値](profiles.md)は optimized で、静止アイテム休眠は無効です。
クライアント側への導入は不要です。

| Area / 分野 | Enabled keys / 追加設定 |
| --- | --- |
| Items / アイテム | items.cells, items.water, items.flow, items.sleep |
| Machines / 設備 | sleep.furnace, sleep.brewing, sleep.crafter, sleep.shulker, sleep.events, sleep.local |
| Recipes / レシピ | recipes.cooking, recipes.single, recipes.grid |
| World / ワールド | crop.speed, leaves.distance, fluids.positions |
| Other / その他 | mob.memories, chunk.revisit, cache.share |

This is a measurement profile. Some workloads cost more CPU or memory.
Hopper quantities, AI intervals, leaf rescheduling, machine detachment, XP
combination and custom client terrain transport keep their ordinary defaults.
The event sleep paths rely on inventory notifications. Disable them for mods
that silently mutate inventories. Explicit settings override the profile.

性能比較用の設定です。負荷によっては CPU 時間やメモリ消費が増えます。
ホッパーの搬送量、AI 間隔、葉の再予約、設備の取り外し、経験値の合算、専用クライアント向けの
地形転送は既定どおりです。インベントリを通知なしで変更する Mod では
`sleep.events: false` でイベント休眠を外します。各キーの明示値が優先されます。

1. Check `/dust hooks` first. If startup groups were trimmed or explicitly excluded, back up
   `config/dust-hooks.yml`, restore its defaults and restart the server.
2. Run `/dust config reload`, inspect `/dust status` and `/dust config`. Check for unavailable hooks.
3. To roll back, restore both prior files and restart. Runtime changes alone only require a reload.

1. `/dust hooks` で起動時に除外された項目を確認します。全機能を試す際は
   `config/dust-hooks.yml` を退避して既定の状態に戻し、サーバーを再起動します。
2. `/dust config reload` 後に `/dust status` と `/dust config` を確認します。
3. 元の設定に戻すには両ファイルを復元して再起動します。実行時設定だけなら再読み込みで反映できます。

## Dry items / 乾いた床のアイテム

Set `items.sleep: true` independently to test only this change. The startup group
`itemSleep` requires `sectionStamp`. A grounded vanilla item in a single air cell
can reuse a dry fluid result and a downward floor collision while its local revision matches. Starting in α52, 4×4×4 cells track writes that can overlap the 3×4×3 scan. Bulk changes still expire the entire section. Only interior cells above stone, cobblestone, dirt, smooth stone
or stone bricks qualify. Moving pistons and large shapes in the surrounding
scan disable reuse. Entity collisions and world borders remain live. The original
tick continues to update gravity, age, pickup delay, merging and block interactions.
With a changed section, the first query runs normally. Reloading expires the proof.
The cache keeps no reference to a level, chunk or section.

`items.sleep: true` だけでも試せます。起動時のグループは `itemSleep` で、
`sectionStamp` に依存します。対象は石、丸石、土、滑らかな石、石レンガの上で
1マスの空気ブロック内に収まる接地中の通常アイテムです。セクション境界付近、
移動ピストンや大きな衝突形状の近くは対象外です。α52 では4×4×4の区画単位で、3×4×3の判定範囲に影響し得る変更を追跡します。一括変更はセクション全体を無効化します。対象範囲が変化した直後の
問い合わせは通常処理に戻ります。他のエンティティやワールド境界の判定、重力、
寿命、回収待ち、合流、ブロックとの相互作用は維持します。

| /dust config | Count / 回数 |
| --- | --- |
| drySkips | Dry fluid scans avoided / 空の流体探索の省略 |
| floorSkips | Downward block collision sweeps avoided / 床への衝突計算の省略 |
| itemInvalidations | Cached proofs invalidated on lookup / 参照時に無効になった判定 |
