# Fabric α45 — server dispatch and map cadence / サーバーの更新処理と地図の確認間隔

> Since α46, ticker removal requires both `sleep.events` and `sleep.detach`. See [migration notes](batch24.md).
> α46 以降、更新リストからの取り外しには `sleep.detach` の明示指定も必要です。

Minecraft Java 26.4.1. [Setup and profiles](profiles.md) · [Device wake conditions](batch21.md)

## Server configuration

Existing defaults are unchanged. The following example opts into reduced polling of idle frame maps in `config/dust.yml`.

```yaml
decor.mapEvery: 4
decor.mapWake: true
decor.mapAuto: true
```

Reload with `/dust config reload`. If startup trimming is active, enable the `maps` group and restart first.

- `decor.mapAuto` defaults to false. It requires color wake-ups and a period greater than 1. It applies to vanilla item frames and glow item frames.
- After three consecutive color revision changes, the tracker returns to ordinary checks for eight vanilla map polls. It reads no revision during this window. The next poll checks the revision again. An unchanged map returns to the configured cadence. The normal periodic schedule continues to advance throughout.
- The interval counts vanilla checks. A change in color may cause an extra poll, including one when the window closes. The server still controls packet delivery. Decoration-only changes on quiet maps may wait for the periodic check.
- Frequent updates can cost more than normal polling. Use `decor.mapEvery: 1` for normal behavior. Compare with the same number of maps and viewers before adopting a longer period.

## Other server changes

The opt-in livestock rule rejects moving and airborne animals before scanning players, and nearby animals before the remaining safety checks. It still requires the same species, distance, health, navigation and activity conditions. Nearby checks may incur extra work in a large player list. No player positions or safety decisions are retained.

On construction and on every rebind, a block ticker records a candidate only for devices with a sleep hook. The wrapper retains one additional reference slot. A changed delegate falls back to normal processing. Idle state, level ownership and active configuration are checked at dispatch. Existing limitations on event sleep and redstone timing still apply.

## 日本語

上記の例では、通常の確認で地図の色が3回連続で変わると、次の8回は通常どおり地図を処理します。その後で再び変更を確認します。単位はバニラの地図確認回数です。色が変化しない場合は指定した周期に戻ります。装飾だけの変更をすぐに反映したい場合は `decor.mapEvery: 1` を使用してください。

自動切り替えは初期状態で無効です。`decor.mapWake: true` と2以上の周期が必要です。設定変更後は `/dust config reload` を実行してください。起動時の絞り込みを使う場合は `maps` の有効化と再起動が必要です。

家畜のAI制御では移動中・空中の個体を早めに除外します。設備の休眠では更新対象の登録・再登録時に対象の種類を判定します。設定や稼働状態の判定は更新時に行います。イベントによる休眠では従来どおり更新順が変わる可能性があります。
