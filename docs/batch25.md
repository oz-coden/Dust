# Fabric 26.4.1 · Allocation experiments / メモリ割り当ての試験

Packing and navigation are enabled in `optimized` and [full](item-sleep.md). Only full also enables local machine sleep. Add only the desired lines to
`config/dust.yml`, then run `/dust config reload`. Check `/dust status` for the
effective modes. When using `server.trim`, enable the corresponding groups
in `config/dust-hooks.yml` before starting the server.

`optimized` と [full](item-sleep.md) は packing と navigation を、full はさらに sleep.local を有効にします。必要な項目を `config/dust.yml` に追加し、
`/dust config reload` で反映します。`server.trim` を使う場合は、対応するフックを
`config/dust-hooks.yml` で有効にして再起動してください。

| Runtime setting | Startup group | Check |
| --- | --- | --- |
| `feature.packing: true` | `packing` | `/dust packing verify` |
| `feature.navigation: true` | `navigation` | `/dust navigation verify` |
| `sleep.local: true` | `machines` and the chosen devices | `/dust config` |

## Saving sections / セクションの保存

Packing reuses the 4,096 temporary indices for supported nonzero-width
palettes. The separate [uniform](uniform.md) switch handles zero-bit data.
Eight slots retain at most 128 KiB of array payload. Concurrent and recursive
calls take exclusive buffers and can allocate more while busy. For a global source palette, the temporary lookup table needs at most 12 bits because no section can contain more than 4,096 distinct values. Only a normal
return recycles a buffer. The packed long array belongs to the caller.
Loading, the storage format and output ownership are unchanged.

`/dust packing` reports eligible sections and successful buffer reuses.
Verification checks every index and the order and identity of palette values
against the original result and returns that result. A mismatch stops the
trial. The saved-terrain audit requires actual coverage and compares a cold
Fabric reader with the original writer.

保存時の作業配列だけを再利用します。保持上限は待機中の配列の合計で、同時処理中の
配列は別途必要です。全体の登録数が多い場合も保存用の一時テーブルは最大4,096種類に抑えます。単一値の区画には従来の `uniform` を使います。`verify` は元の
結果を返しながら全添字とパレットの順序・値を照合します。計測時には `on` を使います。

## Machine state / 設備の休眠状態

Enable `sleep.events` and at least one supported device, for example
`sleep.furnace`. Keep `sleep.detach` off. Local sleep preserves the original
ticker slot and uses a marker on the machine and a shared generation per
level. It avoids a central lookup on each sleeping tick. The machine and
level mixins add a reference field even when local sleep is disabled.
Reloading the configuration or unloading a level expires its markers.
As with other event modes, mods that mutate inventory without a wake
notification can leave a machine asleep. Disable event sleep in that case.

`sleep.events: true` と対象の設備（例は `sleep.furnace: true`）が必要です。
`sleep.detach` と併用できません。元の更新順を維持し、設備自身が休眠を記録します。
対象のフックがあると無効時にも参照フィールドが増えます。更新通知を出さずに中身を
書き換える Mod との併用で復帰が遅れる場合は、イベント休眠を無効にしてください。

## Other changes / その他

Navigation skips the list and iterator for a shape change only when the
server thread sees an empty navigation set outside a nested update.
Verification checks emptiness against the iterator. Map wake-ups share a
revision counter per observed map. The opt-in leaf distance path reads the
decay-prevention tag before the distance property and avoids optional values.

経路通知は変更対象の集合が空のときだけ省略します。チャンク通知と経路キャッシュの
無効化は続けます。地図の更新検知では同じ地図の変更カウンターを共有します。
`leaves.distance` では枯死を防ぐタグを優先し、距離を直接読み取ります。
