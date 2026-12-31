# Fabric α46 · Tick order and scheduled leaves / 更新順と葉の予約処理

Minecraft 26.4.1, dedicated Fabric server. All new optimizations are opt-in.
The flat YAML keys remain valid. Internally, 13 typed groups replace the long
policy argument list and the catch-all experiments record. Integrations that
construct or unpack the Java record directly must migrate.

> **alpha.46 compatibility** · Enabling `chunk.revisit` (including via `aggressive`) with the `revisit` hook present and `sectionStamp: false` can crash a server during chunk transmission. Upgrade to alpha.47 or set `chunk.revisit: false` before starting the server.
>
> **α46 の注意点** · `revisit` の差し込みが残った状態で `sectionStamp: false` を指定し、`chunk.revisit` を有効にすると、チャンク送信時にサーバーが停止する場合がある。`aggressive` も対象。α47 に更新するか、起動前に `chunk.revisit: false` を指定する。

## Machine wake-up / 設備の復帰

With `sleep.events: true`, a sleeping device now retains its place in the
ticker list. A write before its turn can wake it in the same pass. A write
after its turn waits for the next pass. The dispatch test checks both orders
with coal from two sides and raw iron from above, including the following tick.
The list still has to be traversed. For mods that mutate contents without
notifying the block entity, keep event sleep disabled.

```yaml
sleep.furnace: true
sleep.events: true
sleep.detach: false
```

To reproduce α45 removal, set **both** event sleep and detach to true. This
removes up to 256 eligible handles per server tick. Re-registration can move a
device behind others or postpone ignition by a tick. Reloading the configuration
cannot reconstruct a previously detached list's original order.

`sleep.events` は休眠中も更新順を維持します。上記ではホッパーの後に更新順が来る
かまどは投入時に着火できます。通知のない書き換えをする Mod ではイベント休眠を
無効にしてください。α45 の取り外し方式は `sleep.detach: true` を追加した場合だけ
使用します。復帰が次の Tick に遅れたり、以後の順序が変わったりする場合があります。

## Configuration and hooks / 設定とフック

`/dust config` describes the requested policy. For the 17 command-controlled
features, `/dust status` reports `off`, `on`, `verify`, `failed` (verification
stopped after a mismatch), or `unavailable` (excluded by startup hooks).
Existing specialized modes retain their own names. Unavailable feature commands
return a failure. Re-enable the group in `config/dust-hooks.yml` and restart.
This reports Dust's startup choices. It cannot detect arbitrary third-party
code replacing a hook later. The `sectionStamp` group is shared by items,
flow and revisit. Trim retains it for any of these groups unless explicitly
disabled. Disabling revisit alone leaves the shared hook intact.

起動時に除外した機能は `unavailable`、照合不一致による停止は `failed` です。
設定の再読込だけでは起動時の除外を解除できません。全 Mod の競合検出は行いません。

## Independent trials / 個別試験

| Key in config/dust.yml | Default | Scope |
| --- | --- | --- |
| `leaves.distance` | false | Reuse a loaded vanilla section for the six neighbours of an interior leaf. Delegate at edges, for missing chunks or unsupported worlds. |
| `leaves.spread` | false | **Changes timing.** Requeue scheduled vanilla leaves in the native block tick queue. Independent of fast decay. |
| `leaves.batch` | 384 | 1–4096 leaves per group per level. Process the first group now and defer the next eight groups by 1–8 ticks. |
| `items.minimum` | 1 | 1–4096 entities in the section, including non-items. Above 1, skip the dry resting-item shortcut below the threshold or without the density hook. Water and verification bypass this gate. |

Spreading lets overflow, pre-existing duplicate schedules and the next eight
game ticks through. It is a burst experiment with no hard cap or guaranteed
deadline for unloaded chunks. Decay, neighbour notifications and observable
order may change. With `server.trim: true`, include `leaves: true` for either
leaf trial and `items: true` plus `candidates: true` for the density trial.
Enable `feature.items: true` separately in the runtime configuration.

`leaves.distance` は同一区画の内側で葉の距離計算を短縮します。
`leaves.spread` は一度に集中した葉の更新を最大 8 Tick 先まで予約し直す実験です。
上限超過分とその後 8 Tick は通常処理を通すため、毎 Tick の件数を制限する設定では
ありません。枯れ方や周囲の更新順が変わり得ます。`items.minimum` は落下アイテム
以外も含むセクション内の総数で判定します。性能評価では最大の Tick と区間合計、
CPU 時間、割り当て、GC、配送完了までの時間を分けて比較してください。
