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

The prototype uses one thread and one outstanding dispatch. A bounded scan selects the highest priority fitting job per owner, preserving insertion order on ties. Each poll considers at most two rounds. A null result ends the pass. One owner pays for shared work. The caller must handle rejection and finish each dispatch before mutating the queue.  
単一スレッドで一度に 1 件を扱う。各所有者について枠に収まる最高優先度の要求を選び、同順位なら登録順に処理する。探索は最大 2 巡で打ち切り、候補がなければその回の処理を終える。共有処理は 1 人分の処理枠から差し引く。呼び出し側が受付拒否を扱い、実行中の処理を完了してからキューを変更する。

Only optional, ready work belongs here. Costs are exact in this fixture. Oversized tasks can wait indefinitely. Queue scanning, aging, prediction error, thermal limits and real client latency still need evaluation before Fabric integration.  
対象は実行可能な任意処理のみ。試験では予測コストと実測値を一致させる。毎回の予算を超える処理は待ち続ける可能性がある。走査コスト、待ち時間による優先度補正、予測誤差、温度制約、実際の通信遅延は今後の検証項目とする。
