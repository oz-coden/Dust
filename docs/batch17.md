# Fabric experiments · α40 / Fabric の実験機能

[Profiles / プリセット](profiles.md) · [Startup switches / 起動設定](switches.md)

All three switches below are independent and off by default. The example enables them on a dedicated server in `config/dust.yml`. See the profile guide for collision thresholds and the early leaf budget.

以下の3機能は独立しており、既定ではすべて無効。専用サーバーの `config/dust.yml` で有効にする例を示す。衝突候補のしきい値と早期落葉の上限はプリセットの説明を参照。

```yaml
feature.candidates: true
candidates.minimum: 64
recipes.single: true
network.terrain: true
network.mib: 4
```

## Crafting / 作業台

For plain single-slot inputs, each recipe map keeps ordered candidate lists for at most 128 item types. A data reload replaces the map. Unknown recipes and custom ingredients remain eligible. Minecraft still tests matches. Check `recipeHits` in `/dust config`. Disable the recipes hook on conflicts with altered matching rules.

通常の1枠入力について、レシピ一覧ごとに最大128種類のアイテムの候補を元の順で保持する。データ再読み込みで一覧が入れ替わる。未知のレシピや独自の材料も候補に残し、最終判定は毎回 Minecraft が行う。`/dust config` の `recipeHits` で再利用を確認できる。判定を変更するModと競合する場合は recipes の差し込みを無効にする。

## Complete chunk replay / チャンク全体の再送省略

Use matching builds and add `-Ddust.terrain=true` to the client's JVM arguments. The client must advertise the play receiver. Other clients use normal packets. The first payload includes the full encoded chunk with lighting and block entities. A reference may replace a later full packet only for the same dimension and coordinates, after receipt and byte equality. The client decodes it through the ordinary chunk handler. Incremental updates, chunk unloading and simulation continue. Unconfirmed identical chunks or payloads over 512 KiB use ordinary packets. Disconnect or a server configuration reload discards the server history.

同じ版を導入し、クライアントのJVM引数に `-Ddust.terrain=true` を追加する。受信対応を通知した接続だけで使う。初回は光源・ブロックエンティティを含む全体を送り、同じディメンション・座標で受領確認済みのバイト列と完全一致した場合に限り参照を返す。復元後は通常のチャンク受信処理を通る。差分更新・アンロード・シミュレーションは継続する。未確認の同一データや512 KiB超は通常送信。切断または設定再読み込みでサーバーの履歴を破棄する。

`network.mib` (1–16) limits retained payload bytes per connection on each side, up to 512 entries. Metadata and temporary buffers cost extra. `/dust config` reports active connections' full frames, references and retained bytes as `wireFull`, `wireRefs`, `wireBytes`. This experiment adds encoding and confirmation overhead. Offline replay cannot establish live bandwidth or latency savings. Leave it off with proxies or mods that inspect, filter or transform outgoing chunks.

`network.mib`（1～16）は接続ごと・送受信側それぞれの保持データ上限で、最大512件。管理情報や一時領域は別途必要。`/dust config` の `wireFull`、`wireRefs`、`wireBytes` は現在の接続での全体送信数・参照数・保持バイト数を示す。符号化と受領通知の負担が増える。記録の再生だけでは実回線での通信量や遅延の改善は確定できない。送信チャンクの検査・除外・加工を行うModやプロキシとの併用時は無効のままにする。

## Multi-slot inputs since α41 / α41の複数枠入力

`recipes.grid: true` in `config/dust.yml` enables a separate index for multi-slot crafting up to 3×3. It defaults off and is independent of `recipes.single`. Both require the recipes hook. `/dust config` reports the two hit counters as `gridHits` and `recipeHits`. The index checks dimensions, slot order, empty slots and exact item identity. It keeps original candidate order, allows mirrored shaped patterns and leaves final matching to Minecraft. Modified stacks and saturated hash probes fall back to the original candidates. Each index retains up to 128 input patterns per recipe map.

`config/dust.yml` の `recipes.grid: true` は最大3×3の複数枠入力を対象にする。既定は無効。`recipes.single` と独立に選択でき、どちらも recipes の差し込みが必要。`/dust config` で複数枠の `gridHits` と1枠の `recipeHits` を確認できる。寸法・並び・空き枠・アイテムの同一性を照合する。候補の順番と左右反転の可能性を維持し、最終判定はMinecraftに任せる。追加データがある場合やハッシュ表の探索上限に達した場合は通常の候補を使う。レシピ一覧ごとに各索引は最大128種類の入力を保持する。
