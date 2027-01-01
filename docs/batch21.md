# Fabric α44 — item, device and map updates / ドロップ・設備・地図の更新

> Since α46, ticker removal requires both `sleep.events` and `sleep.detach`. See [migration notes](batch24.md).
> α46 以降、更新リストからの取り外しには `sleep.detach` の明示指定も必要です。

Dedicated Fabric server, Minecraft 26.4.1. Start with [the startup and runtime policy guide](batch20.md).
All device and item optimizations remain opt-in. The normal map period is 1.

## Settings / 設定

| `config/dust.yml` | Default | Effect |
| --- | --- | --- |
| `sleep.crafter` | false | Skip a vanilla crafter with no remaining crafting animation. Resume on a new countdown. |
| `sleep.shulker` | false | Skip a vanilla shulker box only after its lid is fully closed, with no viewers. Resume on a lid event. |
| `decor.mapWake` | true | When `decor.mapEvery` exceeds 1, a color change bypasses the period at the next vanilla frame-map check. Set false to use the old sampling schedule. |

With `server.trim: true`, include `crafter: true` and/or `shulker: true` in `config/dust-hooks.yml`, or use `machines: true` for all device hooks. The `maps` group includes color tracking. The `items` and `flow` groups include section revisions. Restart after changing startup groups. Use `/dust config reload` for runtime options.

The two new device settings support [event sleep](batch20.md). The parked handle rejoins the tick list on wake. This may change update order or delay an update during iteration. Leave event sleep off with timing-sensitive builds or mods that change machine state without notifications. The crafter's normal scheduled redstone logic is unchanged.

A map color revision is shared by all trackers. A color write invalidates the revision without allocating a token per pixel. Trackers observe the new token independently. Periodic checks still run for decoration-only changes. The setting cannot force immediate network delivery. Direct writes to a raw color array must use the vanilla dirty notification.

For the current cross-section behavior see [Water and spread searches / 現行の水流・境界判定](water.md).

In α44 the water cache keeps two cell results on one section revision, including the exact fluid state and position. It drops both on a revision or generation change. Border cells, falling water and other fluids follow vanilla. `/dust config` reports `spaceHits` and `flowHits` since the last reset. These count reused results, not time saved.

## 日本語

専用サーバー用。自動作業台は `sleep.crafter`、シュルカーボックスは `sleep.shulker` を個別に有効にする。作業台は作動表示の残り時間がゼロになった後、箱は閲覧者がなく開閉が完了した後に休眠する。クラフト開始や開閉イベントで復帰する。両方とも既定で無効。`sleep.events` 併用時は処理順や復帰Tickが変わり得る。レッドストーンの予約処理は変更しない。

起動時の絞り込みを使う場合は `dust-hooks.yml` に対象の `crafter: true`、`shulker: true` または `machines: true` が必要。地図の変更監視は `maps` に含む。起動時の設定は再起動後に反映する。

`decor.mapEvery` が2以上のとき、地図の色が変われば次の通常確認で更新する。装飾だけの変更は従来の周期で確認する。`decor.mapWake: false` で従来の間引きに戻る。通常の確認間隔は1のまま。

[α50 の水中判定と流体探索](water.md) では上下の境界にも対応する。α44 の水流は同じセクションの直近2マス分を保持し、ブロック更新や再読み込みで両方を無効化する。位置・流体状態が異なる場合は再計算する。回数は `/dust config` の `flowHits`、空間判定は `spaceHits` で確認できる。
