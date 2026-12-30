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

Use `/dust pacing` to inspect the session. Changing modes or running `/dust reset` clears counters and pressure history. Reset retains the selected mode. A restart selects `off`. Try `observe` first on a disposable copy.

`/dust pacing` で現在の状態を確認する。モード指定と `/dust reset` は集計と負荷履歴を消去する。リセットではモードを維持し、再起動で `off` に戻る。複製したワールドで `observe` から試す。

| Command / 操作 | Effect / 動作 |
| --- | --- |
| `/dust pacing off` | Minecraft limits, no pacing counts / 元の処理。分散を集計しない |
| `/dust pacing observe` | Count proposed adaptive caps without applying them / 自動制御の判断だけを集計 |
| `/dust pacing adaptive` | Adjust the cap using elapsed tick time / Tick 経過時間に応じて上限を調整 |
| `/dust pacing on` | Original fixed experiment, cap of five / 従来の固定上限 5 件 |

## Adaptive limits / 自動制御

At each completed server tick and once after the first successful save in an eligible pass, compare elapsed wall time with the tick period at tick start. At 75% tighten to at most 10 saves, at 90% to 5. At 20 TPS these thresholds are 37.5 and 45 ms. Four consecutive completed ticks below 60% (30 ms at 20 TPS) restore one step, from 5 to 10 or 10 to 20. A period change clears history. Without a valid tick start, use Minecraft's limit. A decision stays fixed within a pass.

サーバーの Tick 終了時と、対象の先行保存で最初の 1 件が成功した後に、開始時の Tick 周期と経過時間を比較する。75% 以上で最大 10 件、90% 以上で最大 5 件に絞る。20 TPS なら 37.5 ms と 45 ms が境界。60% 未満（20 TPS で 30 ms 未満）の Tick が 4 回続くごとに 5 → 10 → 20 件と戻す。周期が変わると履歴を消去する。開始時刻が無効なら Minecraft の上限を使う。同じ処理回の途中で上限は変えない。

Only ordinary eager saves with a starting queue larger than the proposed cap and at most 20 entries qualify. Each dimension skips the cap on its fourth consecutive qualifying pass with progress. A pass without a successful save does not spend a slot. Minecraft retains the queue, time budget, cooldown, outstanding-write checks and all autosave, manual flush, shutdown and player save paths. A limit counts successful saves per pass, not bytes or time. Deferring work may increase unsaved changes at a crash.

対象は通常の先行保存で、開始時の待ち件数が提案上限を超え、かつ 20 件以下のときだけ。ディメンションごとに対象の保存が連続して進んだ 4 回目は制限を外す。保存成功がない回は数えない。待ち行列・時間予算・再保存間隔・書き込み中の件数制限、自動保存・手動フラッシュ・終了時・プレイヤーの保存は Minecraft に任せる。上限は処理回あたりの保存成功件数であり、バイト数や処理時間の制限ではない。先送りすると異常終了時の未保存分が増える可能性がある。

| Counter / 表示 | Meaning / 意味 |
| --- | --- |
| `ticks`, `target` | Completed pressure samples and current target before queue checks / 計測済み Tick 数と待ち件数判定前の目標上限 |
| `plan5`, `plan10`, `candidates` | Proposed caps after recovery exemptions and their sum / 制限解除後に残った上限別の提案回数と合計 |
| `limited`, `recovery` | Caps applied and fourth-pass exemptions / 制限を適用した回数と 4 回目の解除回数 |
| `saves`, `peak` | Total successful eager saves and maximum per pass / 先行保存成功件数の合計と 1 回の最大値 |

Observation does not simulate the queue that deferral would create. Compare tick delays, drain time, record volume and restart results under matching loads. No reduction in physical writes, wear or gameplay latency has been established.

観測モードでは先送り後の待ち行列を再現しない。同じ負荷で Tick の遅れ、完了までの時間、記録量、再起動後の内容を比較する。物理書き込みや摩耗、実プレイ時の遅延の低減は未確認。
