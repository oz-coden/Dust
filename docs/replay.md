# Scheduler replay / スケジューラーの負荷再現

[English](../README.md) · [日本語](../README.ja.md) · [Real-server protocol / 実機検証](benchmarks.md)

Run `gradle :dust-benchmark:simulate` with JDK 21 and Gradle 8.14.3. The clock advances by supplied durations. The output is identical on different CPUs.  
JDK 21 と Gradle 8.14.3 で上記コマンドを実行する。入力した処理時間で仮想時刻を進めるため、CPU の性能は結果に影響しない。

## Fixture / 入力

| Parameter / 項目 | Value / 値 |
| --- | --- |
| Arrival window / 要求を追加する期間 | 200 ticks |
| Explorer / 探索者 1 人 | 4 × 3 ms per tick |
| Base / 拠点 4 人 | 1 × 1 ms per player per tick |
| Period and reserve / 周期と余裕 | 50 ms, 5 ms |
| Mandatory / 必須処理 | 30 ms, rising to 41 ms for the last 10 of each 50 ticks / 50 Tick ごとに末尾 10 Tick は 41 ms |
| Credit per round / 1 巡の配分 | 4 ms per active owner / 所有者ごと |
| Limit / 上限 | 512 subscriptions / 共有分を含む要求数 |

## Expected output / 期待値

```text
Result[completed=1600, worstBaseWaitTicks=2, backlog=322, drainTicks=64, workNanos=3200000000]
```

All 1,600 jobs finish. At the cutoff 322 remain, and 64 more ticks are needed to drain them. Base requests wait at most two tick boundaries before dispatch. The 3.2 s of optional work exceeds the initial 2.56 s budget, so some backlog is unavoidable.  
全 1,600 件が完了する。要求の追加を止めた時点で 322 件が残り、完了までさらに 64 Tick かかる。拠点側の最大待ちは実行開始まで 2 Tick。任意処理の総量 3.2 秒が当初の処理枠 2.56 秒を超えているため、残件は必ず発生する。

## Scope / 適用範囲

The prototype uses one thread and one outstanding dispatch. A bounded scan selects the highest priority fitting job per owner, preserving insertion order on ties. Each poll considers at most four rounds. A null result ends the pass. One owner pays for shared work. The caller must handle rejection and finish each dispatch before mutating the queue.  
単一スレッドで一度に 1 件を扱う。各所有者について枠に収まる最高優先度の要求を選び、同順位なら登録順に処理する。探索は最大 4 巡で打ち切り、候補がなければその回の処理を終える。共有処理は 1 人分の処理枠から差し引く。呼び出し側が受付拒否を扱い、実行中の処理を完了してからキューを変更する。

Only optional, ready work belongs here. Costs are exact in this fixture. Oversized tasks can wait indefinitely. Queue scanning, thermal limits and real client latency still need evaluation before Fabric integration.  
対象は実行可能な任意処理のみ。試験では予測コストと実測値を一致させる。毎回の予算を超える処理は待ち続ける可能性がある。走査コスト、温度制約、実際の通信遅延は今後の検証項目とする。

## Variable costs / 変動負荷

**Experimental. Do not promote this policy to a default.**  
**実験段階。標準採用は保留。**

The same command also runs a paired workload. Each of 200 ticks adds four 1 ms reads and two generation jobs. For the first 35 ticks of each 50, generation costs cycle through 2–4 ms. For the other 15 they cost 9 ms. Mandatory work takes 29 ms except for 41 ms on the last five ticks per cycle. Both runs use a 5 ms quantum and a 1,024-subscription limit.  
同じコマンドで変動負荷も比較する。200 Tick にわたり毎回 1 ms の読み込み 4 件と生成 2 件を追加する。50 Tick 周期の最初の 35 Tick では生成が 2〜4 ms で変動し、残りは 9 ms。必須処理は通常 29 ms、各周期の末尾 5 Tick は 41 ms。両構成とも配分単位は 5 ms、要求上限は 1,024 件。

| Metric / 指標 | Fixed / 固定 | Adaptive / 適応 |
| --- | ---: | ---: |
| Completed / 完了件数 | 1,200 | 1,200 |
| Optional work / 任意処理の総時間 | 2,720 ms | 2,720 ms |
| Ticks over 50 ms / 50 ms 超過回数 | 53 | 1 |
| Worst base wait / 拠点最大待ち (ticks) | 2 | 1 |
| Worst explorer wait / 探索最大待ち (ticks) | 5 | 23 |
| Backlog / 終了時の残件 | 13 | 23 |
| Drain / 残件処理 (ticks) | 5 | 13 |

Both start from 1 ms for reads and 3 ms for generation. The adaptive arm updates each estimate after completion using a moving mean (weight 1/2) plus half the smoothed absolute error (weight 1/4). History expires after 40 ticks without samples. Aged jobs take priority within their owner's fitting jobs after 20 ticks. Neither aging nor prediction can make an oversized job fit.  
両構成の初期見積もりは読み込み 1 ms、生成 3 ms。適応側は種類別に移動平均（重み 1/2）と平滑化した絶対誤差（重み 1/4）の半分を足す。未観測が 40 Tick 続くと初期値に戻す。両構成で 20 Tick 待った要求は同じ所有者の予算内の候補で優先する。予算に収まらない要求の実行は保証しない。

The adaptive ceiling grows by at most 3 ms per tick and drops immediately when necessary. Only this experiment allows borrowing up to 3.75 ms of the 5 ms reserve when earlier requests remain and normal headroom is positive. This changes multiple factors at once. Fewer overruns came with longer exploration waits. Regression checks track these bounds, not a release pass. Neither replay models scheduler overhead, concurrent work or network delivery.  
適応側の上限は 1 Tick に最大 3 ms ずつ戻し、必要時は即座に下げる。この実験に限り、前回の残件があり通常枠に余裕があれば、予備 5 ms のうち最大 3.75 ms を使える。複数条件を同時に変更している。超過は減ったが探索待ちが延びた。自動検証の上限は回帰検出用で、リリース合格基準とは別に扱う。どちらの試験も制御コスト、並列処理、通信遅延は含まない。
