# Autosave profiling and save pacing / 自動保存の計測と保存負荷の分散

[Server setup / 導入](fabric.md) · [Timings / 計測](timings.md)

## Capture the next autosave / 次の自動保存を測る

Run `/dust timings autosave`, then check `/dust timings` after a normal autosave. Waiting has no tick timeout and does not trigger a save. Arming clears an old report and leaves a running profile alone. `stop` or `/dust reset` cancels the wait. `start` replaces it with a regular profile. The one-shot report freezes when the autosave returns, so it can show zero ticks and pending writes. Use a regular profile for tick context and later completions.

`/dust timings autosave` で前の結果を消して待機する。次の自動保存が終わったら `/dust timings` で結果を確認する。待機に Tick 数の制限はなく、保存を誘発しない。計測中の指定では既存の計測を維持する。`/dust timings stop` または `/dust reset` で予約を取り消し、`/dust timings start` で通常計測に切り替える。自動保存から戻った瞬間に集計を止めるため、Tick 数が 0 になったり、非同期書き込みが未完了のまま残ったりする。前後の Tick や完了までの時間は通常計測で調べる。

| Row / 項目 | Scope / 範囲 |
| --- | --- |
| `autosave` | Automatic save including scheduling overhead / 次回の設定を含む自動保存全体 |
| `save_everything` | Combined player and world save / プレイヤーとワールドの一括保存 |
| `save_players`, `save_player` | Entire list and individual save calls / 全員分と 1 人ごとの処理 |
| `player_data`, `player_stats`, `player_advancements` | Player file, statistics and advancements / 個人データ・統計・進捗 |
| `save_worlds` | Server world save, also counted by `/dust chunks` / ワールド保存。従来の保存回数の対象 |

These times overlap. Do not sum the rows. Durations measure calls returning, not durable writes. A regular profile can include manual saves and disconnects. No player names or identifiers are recorded.

各行には内側の呼び出し時間も含まれる。単純に合計しない。各時間はメソッドが戻るまでで、媒体への永続化を保証しない。通常計測では手動保存や切断時の処理も含み得る。プレイヤー名や ID は記録しない。

## Test on a copy / 複製したワールドで試す

- `/dust pacing off` is the startup default. `observe` counts without changing limits. `on` enables an experimental limit. Each mode command resets the counters. `/dust pacing` reads them.
- `/dust pacing off` が初期状態。`observe` は観測のみ、`on` は試験的な上限制御。モード指定で集計をリセットし、引数なしで表示する。

Only ordinary per-dimension eager saves are eligible. If 6–20 entries are queued at entry, Dust permits up to five successful saves in a pass. On the fourth consecutive qualifying pass with work, or outside that range, Minecraft retains its limit of 20. Its time budget, eligibility checks, cooldown and outstanding-write limit still apply. Dust owns no queue. Autosave, manual flush, shutdown and player saves use their normal paths.

対象は各ディメンションの通常 Tick で行う先行保存のみ。開始時の待ち行列が 6～20 件なら 1 回の処理で成功する保存を最大 5 件にする。保存が進んだ対象回の 4 回目、または範囲外では元の上限 20 件に戻る。時間予算・保存可否・再保存間隔・書き込み中の件数制限は維持する。独自キューは持たず、自動保存・手動フラッシュ・終了時・プレイヤーの保存経路は変更しない。

`candidates` counts eligible non-recovery passes with a save. `limited` counts applied caps, even if fewer than five saves succeeded. `recovery` counts fourth passes. `saves` and `peak` count successful eager saves in total and per busiest pass. Compare tick delays, time to drain, record volume and restart results under the same workload. Delaying a save can increase unsaved changes at a crash. No reduction in physical writes, wear or latency has been established.

`candidates` は保存が進み上限を変更できた回数、`limited` は上限を適用した回数（実際の保存が 5 件未満でも計上）、`recovery` は 4 回目の回数。`saves` と `peak` は先行保存の合計と 1 回の最大件数。Tick の遅れ、処理完了までの時間、記録量、再起動後の内容を同条件で比較する。保存を遅らせると異常終了時の未保存分が増える可能性がある。物理書き込みや摩耗、遅延の減少は未確認。
