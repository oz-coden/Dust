# Fabric 26.4.1 · Ore target scans / 鉱石配置の候補走査

The experimental `ores` feature is enabled in `optimized` and [full](item-sleep.md). Set `feature.ores: true` in
`config/dust.yml` and run `/dust config reload` to enable it. With `server.trim`,
also enable `ores: true` in `config/dust-hooks.yml` before starting the server.

`optimized` と [full](item-sleep.md) では有効です。`config/dust.yml` に `feature.ores: true` を設定し、
`/dust config reload` で有効にします。`server.trim` を使う場合は起動前に
`config/dust-hooks.yml` でも `ores: true` を指定してください。

| Command | Behavior | 動作 |
| --- | --- | --- |
| `/dust ores verify` | Compare identity and order, then use the original iterator | 参照と順番を照合し、元のイテレータで処理 |
| `/dust ores on` | Rewind one cursor inside each supported placement | 配置処理内でカーソルを再利用 |
| `/dust ores off` | Use the original iterator | 元の処理に戻す |
| `/dust ores` | Show mode and counters | モードとカウンターを表示 |

The 26.4.1 ore placement loop scans the same replacement rules for many block
positions. Each scan finishes or stops at the first match before another starts.
A cursor stays local to one invocation of `OreFeature.doPlace`. Nested calls
and concurrent workers never share it. Only known JDK immutable list classes
are eligible. Rule evaluation, exposure tests, random draws and writes remain
in Minecraft. If another mod changes how the iterator is retained or consumed,
disable the hook at startup.

`scans` counts supported scans and `reused` counts those using a previous
cursor. In verification mode these refer to the comparison cursor only.
`fallback` counts unsupported lists. A mismatch disables the trial.
The reuse fraction does not measure bytes saved. Even when the runtime mode
is off, an installed hook can affect execution cost.

同じ鉱脈内で候補ブロックごとに繰り返す走査を対象にします。既知のJDK製不変リストだけで
カーソルを使い回し、入れ子の呼び出しや別スレッドとは共有しません。置換判定、露出判定、
乱数の消費、書き込みは従来通りです。イテレータを保持するよう挙動を変えるModとの併用時は、
起動時にフックを無効にしてください。

`scans` は対象走査数、`reused` は再利用回数、`fallback` は対象外の回数です。
照合モードでは比較側の走査を数え、不一致で試験を停止します。再利用率からメモリ削減率は
求められません。実行時に無効でもフック自体の負荷が残る場合があります。

## Diagnostic runs / 診断

The comparison runner's separate `--profile` pass records JFR allocation
samples in chunk request windows. It groups sample weights by allocated class
and call site and reports the top 20 in `execution.allocations.top`. Each
thread's first sample per window is excluded because it may cover work
outside the window. Use `allocatedBytes` for total allocation through flush.
The saved-terrain audit compares all tags across writers after normalizing
only the root `LastUpdate` long. A cold read checks the unmodified digest too.

地形生成の比較スクリプトの `--profile` はチャンク要求中の割り当てをJFRで標本調査します。
各区間の各スレッドの初回は除外し、割り当て型と呼び出し元別に重みの上位20件を集計します。
保存完了までの総割り当て量は `allocatedBytes` で確認してください。保存データは書き手間では
最上位の長整数 `LastUpdate` の値だけを正規化し、再読込時は元の値も検査します。
