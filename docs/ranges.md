# Chunk range results / 周辺チャンクの集約

[Fabric setup / 導入](fabric.md) · [Server timings / 詳細計測](timings.md) · [Comparison / 比較試験](comparison.md)

Minecraft 26.4.1 requests groups of neighbors before changing a chunk's availability. Dust can reduce temporary allocations while collecting their results. It leaves the requested coordinates, generation stages, tickets, priorities, saves and sends with Minecraft.

Minecraft 26.4.1 はチャンクの利用状態を切り替える際に、周囲のチャンクをまとめて要求する。Dust は結果を集めるときの一時オブジェクトを減らす。要求する座標、生成段階、チケット、優先順位、保存、送信は Minecraft が管理する。

## Controls / 操作

| Command | Effect / 動作 |
| --- | --- |
| `/dust ranges on` | Enable a new session and clear its counters. / 有効化し、この機能の件数を初期化する。 |
| `/dust ranges` | Show 3×3 and 5×5 groups handled (`grid3`, `grid5`) and groups delegated to Minecraft (`fallback`). / 3×3・5×5 の処理件数と元の処理に戻った件数を表示する。 |
| `/dust ranges off` | Default on startup. Delegate new groups and discard counts. Outstanding groups still finish. / 起動時の状態に戻す。以後の要求は元の処理で扱い、件数は消去する。処理中の要求は継続する。 |

Counts are per group at dispatch, regardless of later success. `/dust reset` clears counts and preserves the mode. These counters do not measure time saved.

件数は集約を開始したグループ単位で、後から失敗したものも含む。`/dust reset` でモードを維持したまま件数を消去できる。件数から短縮時間は分からない。

## Scope / 適用条件

Only the call to `Util.sequence` in `ChunkMap.getChunkRangeFuture` is intercepted. Groups must contain exactly 9 or 25 standard `CompletableFuture` instances in a standard `ArrayList`. Other shapes, missing entries, subclasses and detected failures take the original path.

対象は `ChunkMap.getChunkRangeFuture` 内の `Util.sequence` 呼び出しに限る。標準の `ArrayList` に標準の `CompletableFuture` が 9 または 25 個あるときに使う。件数違い、要素の欠落、派生型、検出済みの失敗は元の処理に戻す。

- When every input has succeeded, return a completed future with the ordered, unmodifiable results. / すべて成功済みなら、要求順の変更不可リストを完了済み Future で返す。
- Otherwise snapshot all input references. Keep the full `allOf` barrier and read the values in order only on success. Duplicate entries keep their positions. An error or cancellation still waits for the remaining inputs. / 未完了の入力があれば参照を配列に複製し、全件を対象に `allOf` で待つ。すべて成功した場合のみ要求順に結果を取り出す。重複する要素も残す。例外やキャンセルがあっても残りの完了を待つ。

The core checks enumerate all 512 readiness patterns for nine inputs. The Fabric test compares both sizes against Minecraft, varying the pending count and finishing in reverse order. Use the server workload to compare total time and saved data. The collector is only one part of a chunk update.

単体試験では 9 件の完了状態を全 512 通り検証する。Fabric の試験では両サイズで未完了件数を変え、逆順で完了させながら Minecraft と比較する。集約はチャンク更新の一部に限られるため、サーバー全体の所要時間と保存データは比較試験で検証する。
