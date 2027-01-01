# Fabric 26.4.1 · Water and spread searches / 水中判定と流体探索

## Configuration / 設定

All of these options are enabled in `optimized` and [full](item-sleep.md). Choose the options to measure in
`config/dust.yml` and use `/dust config reload`. With startup trimming, enable
the groups in `config/dust-hooks.yml` and restart. Inspect `/dust hooks` and
`/dust config` to check availability and counters.

`optimized` と [full](item-sleep.md) では既定で有効です。`config/dust.yml` に試す項目を追加し、
`/dust config reload` で反映します。起動時にフックを絞る場合は
`config/dust-hooks.yml` で該当グループを有効にし、再起動してください。

| dust.yml | Startup groups / フック | Counters / 利用回数 |
| --- | --- | --- |
| `feature.items: true` + `items.water: true` | `items`, `sectionStamp` | `wetSpaceHits` (included in `spaceHits`) |
| `items.flow: true` | `flow`, `sectionStamp` | `flowHits`, `positionHits` |
| `fluids.positions: true` | `fluids` | `spreadPositionHits` |

## Item interactions / アイテム

The block-only test can cover two vertical sections of one loaded chunk.
It checks both revisions and whether the deflated box still ends strictly
below a plain full-cube ceiling. Entity and border queries still run. A
cache miss that cannot establish clearance uses the original query.
`/dust items verify` compares positive proofs against the block query.
It does not verify currents or spread. For a two-cell current cache, the
lowest cell of a section also depends on the section below. The flow
shortcut excludes falling water, horizontal boundaries and other fluids.
An item with a current cache can also reuse an immutable tracker coordinate.
Fluid height, velocity, buoyancy, pickup, age and damage updates still run.

水中の落下アイテムでは、同じ読み込み済みチャンク内で上下2セクションに
またがる場合も、両方の更新と天井への食い込みを確認します。ブロックとの
衝突がないことを確認できないときは通常の判定を使います。他のエンティティや
ワールド境界の判定は毎回実行します。`/dust items verify` の照合対象は
ブロックとの衝突判定です。水流の再利用はセクション底面の直下も監視し、
落下水・水平境界・溶岩には適用しません。流体との接触位置については
同一座標の不変オブジェクトを再利用します。水位・浮力・寿命・取得処理は維持します。

## Spread / 広がり方

`fluids.positions` only reuses immutable coordinates for horizontal searches
by vanilla water and lava on the server thread. The table has 256 entries,
checks all coordinates on a hit and keeps no chunk, world, fluid state or
path result. Reloading the configuration releases the old table.
Updates are never postponed or skipped. Measure the hit count, allocation
and CPU together. A sparse workload may spend more time checking coordinates
than it saves in allocation.

`fluids.positions` は水と溶岩が横に広がる際に使う座標を、サーバースレッドで
最大256件保持します。再利用時に全座標を比較します。流れる向きやブロックの
状態は保存せず、更新の間引きや順序変更も行いません。設定再読み込みで
古い表を破棄します。負荷が小さいと照合コストが上回る可能性があるため、
利用回数だけでなく CPU 時間と確保量も比較してください。
