# Terrain near structures / 構造物と地形の接合

[Fabric server / Fabric サーバー](fabric.md) · [Comparison / 比較試験](comparison.md)

**Experimental and off at startup.** For a chunk with many nearby structure pieces, Dust groups samples into tiles up to 4 × 8 × 4 blocks (X, Y, Z). For each tile it rejects only candidates whose contribution is zero everywhere in the tile. Minecraft evaluates the remaining pieces and junctions in their original order.

**起動時は無効の試験機能。** 近くに構造物の部品が多いチャンクでは、最大 4 × 8 × 4 ブロック（X、Y、Z）ごとに計算対象を絞る。領域内の全点で寄与が 0 になる候補だけを外し、残りの部品と接続点は Minecraft が元の順番で計算する。

| Command | Effect / 動作 |
| --- | --- |
| `/dust blend` | Show mode and counters. / モードと件数を表示する。 |
| `/dust blend verify` | Compare every raw float bit against Minecraft and keep its output. A difference disables this session. / 全点を浮動小数点のビット単位で照合し、元の結果を使用する。差があればそのセッションの処理を停止する。 |
| `/dust blend on` | Use the filtered candidates on eligible volumes. / 対象領域で絞り込んだ候補を使う。 |
| `/dust blend off` | Use the original volume sampler. / 元の処理に戻る。 |

Use a disposable world with natural structures enabled. Explore new terrain and inspect `volumes` (eligible calls), `skipped` (candidate visits omitted by the trial) and `mismatches` (volumes with any different value). Zero volumes give no evidence of equivalence. A mode change or `/dust reset` clears counters. Reset preserves the effective mode, including a stop after a mismatch. In-flight calls retain their session.

構造物を有効にしたテスト用ワールドで新しい地形を探索する。`volumes` は対象領域の数、`skipped` は試験処理で省けた延べ候補数、`mismatches` は 1 点以上の差があった領域数。`volumes` が 0 なら照合できていない。モード指定か `/dust reset` で集計が消える。リセットでは不一致による停止を含め、現在の動作を維持する。実行中の処理は開始時のセッションに計上する。

## Bounds / 対象条件

The adapter targets Minecraft 26.4.1. It accepts a 16 × 384 × 16 unit-step volume, ordinary game buffers and a combined 8–256 candidates within guarded coordinate limits. It clips to the original affected box. A margin of 12 blocks on each axis covers the beard kernel and the widest burial falloff. Vertical bounds include both the original box and the shifted ground. The inclusive margin keeps boundary candidates even where the kernel is asymmetric. Empty tiles stay at positive zero. Lists are local to one call. Verification allocates an extra 384 KiB float buffer per eligible call.

Minecraft 26.4.1 の 1 ブロック間隔の 16 × 384 × 16 領域、標準のバッファ、座標の安全範囲内にある計 8～256 候補を対象とする。元の影響範囲内で各軸に 12 ブロックの余裕を取り、接合と埋め込みの両方を覆う。高さ方向は元の部品の範囲と補正後の地面を両方含める。影響が非対称でも境界の候補を残す。空の領域の値は正のゼロで、候補の一覧は呼び出しの中だけで使う。照合時は対象領域ごとに 384 KiB の追加バッファを確保する。

Other mods can change the support radius or sampling semantics. Verify compatibility separately. No change is made to structure placement, the save format or the JVM configuration.

ほかの Mod が影響範囲や計算方法を変える場合は別途互換性を確認する。構造物の配置規則、保存形式、JVM 設定は変更しない。
