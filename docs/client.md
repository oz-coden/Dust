# Fabric client and Batch 4 / クライアント版と描画計測

Minecraft Java Edition 26.4.1 · Java 25 · Fabric Loader 0.20.1 · Fabric API 0.170.1+26.4.1

Use a separate installation with Fabric API and one copy of `dust-0.1.0-alpha.26.jar` in `mods/`. The same JAR can run on a dedicated server, on a client, or on both. Client installation does not activate dedicated server hooks in singleplayer.

検証用のゲームディレクトリを用意し、`mods/` に Fabric API と `dust-0.1.0-alpha.26.jar` を各1個入れる。専用サーバーだけ、クライアントだけ、両方のいずれでも使える。シングルプレイで専用サーバー向けの処理は動かない。

| Command | Effect / 効果 |
| --- | --- |
| `/dustclient` | Show the current server’s Fabric peer_v1 advertisement and detail setting. 接続先の対応状況と描画設定を表示。 |
| `/dustclient reduce` | Hide sign text and non-map frame contents beyond 16 blocks for this connection. 16ブロックより遠い看板の文字と額縁の中身を非表示にする。地図は維持。 |
| `/dustclient full` | Restore full detail (default, also reset on disconnect). 通常表示に戻す。切断時にもリセット。 |
| `/dustbatch4` | Start the singleplayer rendering experiment. シングルプレイで描画計測を開始。 |
| `/dustbatch4 stop` | Cancel without writing results. 測定を中止。 |

The peer flag reflects the current Fabric connection. No Dust application payloads are sent. The server's optional section encoding cache works with ordinary clients. All vanilla updates are still sent, including on a cache hit.

対応状況は Fabric が接続ごとに通知するチャンネルで確認する。Dust 独自のデータ送信は行わない。サーバー側のセクション再利用は通常のクライアントでも使え、再利用時も Minecraft の更新パケットは省略しない。

## Procedure / 測定手順

1. Create a disposable creative superflat world, preferably peaceful. Fly at least 10 blocks above ground in an open area. Use first person, normal FOV and an unobstructed view for 30 blocks. Turn off VSync and raise the FPS cap for the test. Keep resolution and other mods constant. A loaded filled map in the off hand adds the optional shared-map case.
2. Look horizontally along a cardinal direction. With commands enabled, use `/tp @s ~ ~ ~ 0 0` while hovering. Let loading finish, then run `/dustbatch4`. The starting area must have an empty 10 × 6 × 26 block volume. Keep still and focused for about two minutes. Movement, a menu or focus loss can cancel the run.
3. Find the new `dust-results/Dust-Batch4-*.zip` under the game directory. It contains only scene statistics and graphics settings. No automatic upload. Restore your usual display settings.

1. クリエイティブのスーパーフラットで、できればピースフルにする。空中飛行で地面から10ブロック以上離れ、前方30ブロックを空ける。開始時に幅10・高さ6・奥行き26の範囲が空気か確認する。一人称・標準視野で垂直同期をオフ、FPS 上限を高くする。解像度や他の Mod は途中で変えない。読み込み済みの記入済み地図を左手に持つと、同じ地図を60枚並べる条件が加わる。
2. 東西南北のいずれかを水平に向く。コマンドを許可したワールドならホバリング中に `/tp @s ~ ~ ~ 0 0` で向きを合わせられる。読み込みが落ち着いたら `/dustbatch4` を実行し、約2分間そのまま待つ。移動、メニュー表示、別ウィンドウへの切り替えで中断する場合がある。
3. ゲームディレクトリの `dust-results/Dust-Batch4-*.zip` に測定結果と表示設定が入る。自動送信はない。終了後は表示設定を元に戻す。

## Interpretation / 読み方

The wall submits 60 fresh render states per frame (30 for armor stands, zero for the baseline). Objects are never registered with the world. Each case warms for 1 s and samples for 2 s, in forward and reverse order. Distances are nominal grid offsets. Far pairs use the same detail policy as the client command, scoped to the wall. The ambient scene uses normal detail during the experiment.

`frames.csv` uses nearest-rank percentiles in nanoseconds. Divide by 1,000,000 for milliseconds. Intervals include the whole client frame and any waiting. Extraction covers only building and filtering the synthetic states. Check both passes and sample counts before interpreting tails. Sign scenes measure the block entity text pass. Static sign geometry baked into chunks is absent. This bypasses world visibility selection and does not measure GPU time in isolation, server tick costs, map traffic or a Dust-free baseline.

描画データだけを毎フレーム60個（防具立ては30個、基準は0個）追加し、ワールドに登録しない。各条件は準備1秒・記録2秒で順方向と逆方向の2回。距離は配置の基準値。遠距離の省略あり・なしは測定物だけに適用し、周囲は測定中に通常表示する。

`frames.csv` の時間はナノ秒。100万で割るとミリ秒になる。p50・p95・p99 は待機も含むフレーム間隔、extract は測定物の描画データ準備と省略処理の経過時間。フレーム数と往復の差も確認する。看板で測るのは文字の描画処理。チャンクに含まれる板の形状は描画しない。可視性判定を経由しないため、遮蔽の効果、GPU 単独の時間、サーバーの Tick、地図の通信量、Dust 未導入時との差は測れない。
