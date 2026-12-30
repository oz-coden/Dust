# Saving uniform sections / 単一パレットの保存

[Fabric server / Fabric サーバー](fabric.md) · [Comparison / 比較試験](comparison.md)

**Experimental, off at startup.** Minecraft may save partially generated neighbors while exploring new terrain. The first saved stage, `structure_starts`, can already contain different structure pieces at each coordinate. Dust keeps every record. It can reuse the encoded air and plains palettes across sections of one such record.

**試験機能。起動時は無効。** 探索中は生成途中の周辺チャンクも保存される。初期の `structure_starts` 段階ですでに構造物の部品が座標ごとに異なる場合がある。全件を保存したまま、同じチャンクの複数のセクションで、空気と平原のパレットを保存形式に変換した結果を再利用する。

| Command / コマンド | Behavior / 動作 |
| --- | --- |
| `/dust palettes` | Report mode, comparisons, reuses and mismatches. / モード・照合数・再利用数・不一致数を表示。 |
| `/dust palettes verify` | Run the original encoding, compare candidates and keep Minecraft's output. / 元の処理を実行して候補と照合し、元の結果を保存。 |
| `/dust palettes on` | Copy matching templates within each eligible save. / 条件を満たす保存処理の中でテンプレートを複製。 |
| `/dust palettes off` | Use Minecraft's encoder for all new writes. / 新たに開始する保存で常に元の変換を使用。 |

Use a disposable world. Explore fresh terrain and leave the area to let neighbors unload. Look for a positive `checked` count and zero `mismatches` in verification mode. A mismatch switches the feature off. Reset clears the counters and leaves it off until an explicit mode selection. An in-flight encoding retains its original session.

試験用ワールドで新しい地形を探索し、その場を離れて周辺のアンロードを待つ。照合モードで `checked` が増え、`mismatches` が 0 であることを確認する。不一致で自動的に無効になる。統計をリセットしても無効のまま維持し、明示的なモード選択で再開する。処理中の保存は開始時のセッションを維持する。

## Scope / 適用範囲

For Minecraft 26.4.1, the Fabric adapter wraps the two section encoders in `SerializableChunkData.write`. It only accepts a zero-bit vanilla container holding default air or a plains biome reference. The original codec must first produce a single expected palette entry with no additional fields. A hit requires the same codec and value by identity. Each section receives its own mutable copy. No template outlives the call. Other stages, mixed palettes, lighting and structure data follow Minecraft's normal path.

Minecraft 26.4.1 の `SerializableChunkData.write` でブロック・バイオームの変換を対象とする。バニラのコンテナが 0 ビットで既定の空気または平原の参照だけを持ち、初回の変換結果に所定の 1 要素のパレット以外のフィールドがない場合に限定する。変換器と値がそれぞれ同一のときだけ再利用し、書き換え可能なデータはセクションごとに複製する。テンプレートは保存処理をまたがない。他の生成段階、混合パレット、光源、構造物データの処理は従来通り。

This targets CPU work. It does not defer saves, change compression, coalesce records or change the world format. Measure time through flush and process writes separately. Mods that alter serialization need independent tests.

目的は保存時の CPU 負荷軽減。保存の延期、圧縮の変更、レコードの統合、ワールド形式の変更は行わない。保存完了までの時間とプロセス書き込み量は別に比較する。保存処理を変更するほかの Mod との併用は別途検証が必要。
