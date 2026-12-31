# Fabric α43 — server overhead / サーバー側の追加負荷

> Since α46, ticker removal requires both `sleep.events` and `sleep.detach`. See [migration notes](batch24.md).
> α46 以降、更新リストからの取り外しには `sleep.detach` の明示指定も必要です。

Minecraft Java 26.4.1, dedicated Fabric server. All new switches default to off. See [α42](batch19.md) for the underlying features.

## Startup / 起動時

Example `config/dust-hooks.yml` for a server testing drops and idle machines. Restart after editing.

```yaml
server.trim: true
items: true
flow: true
machines: true
```

* With `server.trim: true`, only requested groups of server mixins and their prerequisites load. Explicit exclusions win. The client groups are independent. `server.mixins: false` still blocks every server mixin. The mod entry point, commands and event listeners remain installed.
* Without trimming, `diagnostics: false` removes the timing hooks alone. Timings may then be absent or incomplete. The group names are defined in [HookPlan](../dust-fabric/src/main/java/com/oz_coden/dust/fabric/HookPlan.java).
* Runtime options cannot restore an omitted hook. A reported policy describes requested settings. Check the startup log or use `/dust hooks` (alpha.47 and later) for disabled hooks.

専用サーバーの起動時に読み込む処理を選ぶ。例ではアイテム、水流、設備と必要な変更監視を残す。明示した無効化を優先する。クライアント設定は独立。全サーバーMixinを外して比較する場合は `server.mixins: false` を使う。コマンドやイベント登録は残る。計測用の差し込みだけを外すには通常構成で `diagnostics: false` を指定する。設定の再読み込みで起動時の除外は解除できない。起動ログまたは α47 以降の `/dust hooks` で除外対象を確認する。

## Runtime / 動作設定

Example `config/dust.yml` for the startup selection above. Apply with `/dust config reload`.

```yaml
preset: vanilla
feature.items: true
items.cells: true
items.water: true
items.flow: true
sleep.furnace: true
sleep.brewing: true
sleep.events: true
```

* `items.flow` reuses only the last water current of a vanilla dropped item, independent of `feature.items`. The fluid state, cell, section revision and configuration generation must match. Falling water and section boundaries use the original calculation. Contact, fluid height, buoyancy and movement still update. Block collision proofs avoid a second halo scan on failure. Sparse item queries retain the original search, including neighbouring sections.
* `sleep.furnace` and `sleep.brewing` check the bound machine before dispatch. The vanilla tick methods themselves have no Dust sleep callbacks. Eligible devices need canonical empty stacks in the relevant slots. A mutable stack with count zero can keep a device active.
* `sleep.events` additionally detaches eligible tickers (up to 256 per server tick) and retains one handle per sleeping device. Slot writes, inventory replacement, dirty notifications, data loads and rebinding wake a device. Reload restores registered tickers. Removing a device, unloading a world or stopping the server releases its sleep state. Wake order may change and a write during iteration can defer work until the next tick. Leave this option off for timing-sensitive machines or mods that edit storage without notifications. Check `sleeping`, `parked`, `resumed` and `flowHits` with `/dust config`.
* Separately, with the `network` group, negotiated terrain transfer and `network.auto`, set `network.initialMiB` from 1 to `network.mib` (default start 2 MiB, capped at the limit). Larger starts can reduce early evictions at higher memory cost per connection. Fixed budgets ignore this setting.

水流は通常のドロップアイテムごとに直近の計算結果だけを保持する。同じ区画内で位置、流体、ブロック更新世代、設定世代が一致する場合に限る。落下する水や境界付近は通常処理。水深、浮力、移動は毎回処理する。

設備の判定を更新の呼び出し側に移した。`sleep.events` を併用すると、休眠条件を満たした設備を更新リストから毎Tick最大256台外し、復帰用の参照を保持する。スロット変更、内容の置換、変更通知、データ読込、更新先の変更や設定再読込で復帰する。個数0でも書き換え可能なスタックは空スロットと区別する。復帰で実行順が変わることがあり、更新中の書き込みは次のTickに回る場合がある。通知せず内部データを変更するModや、更新順が重要な設備では無効を推奨する。

通信履歴の自動拡張時は `network.initialMiB` で初期容量を1から `network.mib` まで選べる。既定は上限と2 MiBの小さい方。大きくすると接続ごとのメモリ消費が早く増え得る。
