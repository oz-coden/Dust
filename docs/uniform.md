# Uniform section packing / 単一値のセクションの変換

[Server setup / 導入](fabric.md) · [Comparison / 比較条件](comparison.md) · [Palette templates / パレット再利用](palettes.md)

## Trial / 試し方

Use a copy of the world and the same route for each mode. From the console or an administrator account, choose one mode and inspect the counters with `/dust uniform`. Each mode command starts a fresh session. `/dust reset` clears counters while keeping the mode. A new server starts with the feature off.

ワールドを複製し、各モードで同じ経路を試す。コンソールまたは管理権限でモードを選び、`/dust uniform` で集計を確認する。モード指定で集計を初期化し、`/dust reset` ではモードを維持して集計を消去する。起動時は無効。

| Command / コマンド | Behavior / 動作 |
| --- | --- |
| `/dust uniform off` | Original packing. / 元の変換を使う。 |
| `/dust uniform verify` | Check the original palette and every temporary index, retaining the original result. / 元のパレットと一時配列の全要素を照合し、元の結果を返す。 |
| `/dust uniform on` | Skip the temporary array when eligible. / 適用条件を満たす場合に一時配列を省く。 |

`checked` counts comparisons. A nonzero `mismatches` switches the feature off. Reset keeps it off. Keep the feature off and investigate before switching to `on`. Only `verify` compares results. `skipped` counts avoided arrays. Each would contain 4,096 integers (16 KiB of payload). The counter says nothing about peak heap, GC pauses or physical writes.

`checked` は照合件数。`mismatches` が 1 以上になると、自動的に無効になり、リセットしても再開しない。原因を調べるまで無効のままにする。照合するのは `verify` だけ。`skipped` は省いた一時配列の数で、1 件につき整数 4,096 個分（データ部 16 KiB）に相当する。ヒープの最大使用量、GC 停止時間、物理書き込み量は別途計測する。

## Scope / 適用範囲

In Minecraft 26.4.1, `PalettedContainer.pack` maps all positions to palette indices. For a section with exactly one value, every index is zero. The packed format uses zero bits per entry and reads none of these indices. Dust inserts the original value once into Minecraft's fresh destination palette and returns an empty intermediate array. Minecraft creates the output list and optional storage under its usual access guard. No mutable section or palette is cached.

Minecraft 26.4.1 の `PalettedContainer.pack` は各位置の値をパレットの番号に変換する。値が 1 種類だけのとき、全番号は 0 で、保存形式が 0 ビットならこの配列は参照されない。Dust は元の値を空の変換先に一度登録し、中間配列として空配列を返す。出力リストや格納形式の決定、アクセス制御は Minecraft が担当する。可変のセクションやパレットは保持しない。

The shortcut requires exactly the vanilla zero-bit storage, single-value source and empty hash-map destination classes. The input and strategy must both have 4,096 entries and the strategy must produce zero storage bits for one value. This includes matching block and biome sections. Mixed values, small noise-biome containers and the entire unpack path retain the original behavior. When palette templates bypass packing, those calls cannot also count as skipped arrays.

対象はバニラの 0 ビットストレージ、単一値の変換元、空のハッシュマップ型の変換先が揃った場合に限る。入力と変換規則がともに 4,096 要素で、単一値に対する格納幅が 0 ビットの場合のみ適用する。ブロックとバイオームの両方が対象になる。混在した値、小さいノイズバイオームのコンテナ、復号処理は元の経路を通す。パレット再利用で変換自体を省いた分は集計しない。
