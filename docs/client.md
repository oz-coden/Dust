# Fabric client and rendering batches / クライアント版と描画計測

Minecraft Java Edition 26.4.1 · Java 25 · Fabric Loader 0.20.1 · Fabric API 0.170.1+26.4.1

Use a separate installation with Fabric API and one copy of `dust-0.1.0-alpha.41.jar` in `mods/`. The same JAR can run on a dedicated server, on a client, or on both. Client installation does not activate dedicated server hooks in singleplayer.

検証用のゲームディレクトリを用意し、`mods/` に Fabric API と `dust-0.1.0-alpha.41.jar` を各1個入れる。専用サーバーだけ、クライアントだけ、両方のいずれでも使える。シングルプレイで専用サーバー向けの処理は動かない。

| Command | Effect / 効果 |
| --- | --- |
| `/dustclient` | Show the current server’s Fabric peer_v1 advertisement and detail setting. 接続先の対応状況と描画設定を表示。 |
| `/dustclient gui` | Edit rendering and equipment for this connection. 接続中の描画と装備の表示を画面で調整。 |
| `/dustclient borderCache on` · `/dustclient borderCache off` | Toggle reuse of visible frame models. 表示中の枠モデルの再利用をオン・オフ。 |
| `/dustclient frames flat` · `/dustclient frames vanilla` | Flatten eligible items or restore standard geometry. 対応アイテムを平面化・通常の形状に戻す。 |
| `/dustclient border hide` · `/dustclient border show` | Toggle item-only display at all distances. 全距離で中身入り額縁の枠を隠す設定をオン・オフ。 |
| `/dustclient reduce` | Hide sign text and non-map frame contents beyond 16 blocks for this connection. 16ブロックより遠い看板の文字と額縁の中身を非表示にする。地図は維持。 |
| `/dustclient signs plain` | Remove colored glowing outlines while retaining brightness and text. 発光と文字色を保って縁取りを省略。 |
| `/dustclient signs shadow` | Replace these outlines with a font shadow. 縁取りを文字の影に置換。 |
| `/dustclient signs near` | Keep original outlines within six blocks, using shadows farther away where applicable. 6ブロック以内は通常、より遠い縁取りは影に置換。 |
| `/dustclient signs auto` | Distance-based outlines, shadows and plain text. 距離別に縁取り・影・文字のみを切り替える。 |
| `/dustclient signs vanilla` | Restore sign outlines only. 縁取りだけを通常に戻す。 |
| `/dustclient full` | Restore full detail (default, also reset on disconnect). 通常表示に戻す。切断時にもリセット。 |
| `/dustclient occlusion on\|leaves\|auto\|auto_leaves\|off` | Enable opaque walls, include opaque leaves, or disable. 壁・不透明な葉を含む壁・オフを選択。 |
| `/dustclient gear` | Configure equipment display by subject and layer. 対象・部位別の装備表示設定。 |
| `/dustclient reload` | Reload [client defaults](switches.md) for this connection. 接続中に設定ファイルを再読込。 |
| `/dustbatch15` · `/dustbatch15 stop` | Compare storage, signs and an optional map at 10 and 20 blocks. 距離別の倉庫・看板・地図を比較。 |
| `/dustbatch14` · `/dustbatch14 stop` | Compare frame reuse, flat models and item-only rendering. 枠の再利用・平面化・中身だけの描画を比較。 |
| `/dustbatch13` · `/dustbatch13 stop` | Compare frame geometry and flat icons. 額縁と平面アイコンの比較。 |
| `/dustbatch12` · `/dustbatch12 stop` | Baked item models and sign outline costs. 額縁モデルと発光看板の比較・中止。 |
| `/dustbatch11` · `/dustbatch11 stop` | Static snapshots and virtual motion. 静的描画と仮想視点の移動試験・中止。 |
| `/dustbatch10` | Compare cached, padded and rectangle tests with idle sampling controls. 個別・旧一括・矩形再利用と休止を比較。 |
| `/dustbatch10 stop` | Cancel Batch 10. 測定を中止。 |
| `/dustbatch9` | Test rest and group checks separately. 休止と一括判定を個別に測定。 |
| `/dustbatch9 stop` | Cancel Batch 9. 測定を中止。 |
| `/dustbatch8` | Compare automatic occlusion and gear. 自動遮蔽と装備表示の比較。 |
| `/dustbatch8 stop` | Cancel Batch 8. 測定を中止。 |
| `/dustbatch7` | Run the automatic occlusion comparison. 遮蔽の自動比較を実行。 |
| `/dustbatch7 live` | Compare the current view. 現在の景色で比較。 |
| `/dustbatch7 stop` | Cancel either Batch 7 test. いずれの試験も中止。 |
| `/dustbatch6` | Compare visible and occluded storage, signs and optional map frames in singleplayer. 倉庫・看板・地図の遮蔽試験を開始。 |
| `/dustbatch6 stop` | Cancel Batch 6. Batch 6 を中止。 |
| `/dustbatch5` | Run the sign and frame comparison in singleplayer. 看板・額縁の比較試験を開始。 |
| `/dustbatch5 stop` | Cancel Batch 5. Batch 5 を中止。 |
| `/dustbatch4` | Start the singleplayer rendering experiment. シングルプレイで描画計測を開始。 |
| `/dustbatch4 stop` | Cancel without writing results. 測定を中止。 |

The peer flag reflects the current Fabric connection. Optional [terrain replay](batch17.md) requires a separate channel and explicit opt-in on both ends. The server's optional section encoding cache works with ordinary clients. All vanilla updates are still sent, including on a cache hit.

対応状況は Fabric が接続ごとに通知するチャンネルで確認する。[地形の再送省略](batch17.md)は別のチャンネルを使い、双方で明示的に有効化した場合に限る。サーバー側のセクション再利用は通常のクライアントでも使え、再利用時も Minecraft の更新パケットは省略しない。

Black glowing text retains its special outline. Scoping retains normal outline behavior. Distance reduction is independent and takes precedence beyond 16 blocks. It now skips non-map item models before resolution. All settings are connection-local and disabled by default. These are visual tradeoffs. Check readability against light and dark backgrounds.

黒い発光文字の専用の縁取りと望遠鏡の使用中の縁取りは保持する。遠距離の省略は独立した設定で、16ブロックを超えると優先する。地図以外の額縁の中身はモデルの準備前に省略する。初期状態はすべて通常表示。変更は切断時にリセットする。背景によって文字の読みやすさが変わるため、明暗両方で確認する。

## Batch 10

Follow the Batch 9 setup and run `/dustbatch10`. Allow 90 seconds for 15 cases in mirrored order. For each layout, compare CACHE (individual), GROUP (legacy 2×2×2), PLANE (reuse proven rectangles), REST (individual with rest) and SMART (rectangles with rest). The grouped column counts reused positive proofs per frame. Compare submitted counts before comparing timings. Older batch commands retain their original algorithms.

Batch 9 と同じ準備で `/dustbatch10` を実行する。15条件を往復して約90秒。各配置で個別キャッシュ、従来の一括判定、矩形再利用、個別＋休止、矩形＋休止の順に比較する。grouped は1フレーム中に遮蔽の判定結果を再利用した回数。描画数の一致を先に確認する。以前の測定コマンドでは従来の方式を維持する。

## Batch 9

Use the Batch 4 singleplayer setup below with an open view, no map required. Set Reduce FPS When to Minimized. Run `/dustbatch9` and keep the window focused for about 72 seconds. The synthetic 120-object storage scene compares OPEN, HALF and WALL with four policies each, then repeats in reverse. CACHE uses individual cached tests, REST adds idle sampling, GROUP adds shared proofs, AUTO adds both. Compare within one layout. The grouped column counts reused positive proofs per frame and resting counts idle frames. The command leaves connection preferences intact. Results go to `dust-results/Dust-Batch9-*.zip`.

下記の Batch 4 と同じシングルプレイの空中で、前方を空けて水平に東西南北のいずれかを向く。地図は不要。「FPS制限の条件」は「最小化時」。`/dustbatch9` で約72秒、画面を切り替えず静止する。倉庫120個の描画対象について、壁なし・半面・全面ごとに個別キャッシュ、休止追加、一括判定追加、両方の4条件を往復する。grouped は1フレームあたりの遮蔽結果のグループ再利用回数、resting は休止フレーム数。通常プレイの設定は維持する。

## Batch 8 and equipment / Batch 8 と装備表示

Use the Batch 4 singleplayer setup below with a clear view and keep the window focused. Set Reduce FPS When to Minimized. Run `/dustbatch8` without a map. Stop with `/dustbatch8 stop`. The 17 conditions run in both orders in about 102 seconds. Open `dust-results/Dust-Batch8-*.zip` for the results. No entities or blocks are placed in the world.

下記 Batch 4 と同じシングルプレイの空中で、前方を空けて一人称で水平に東西南北のいずれかを向く。地図は不要。「FPS制限の条件」を「最小化時」にして `/dustbatch8` を実行し、画面を切り替えず約102秒静止する。中断は `/dustbatch8 stop`。17条件を往復して `dust-results/Dust-Batch8-*.zip` に保存する。実際のワールドには設置しない。

- STORAGE compares 120 objects in open, half and full wall scenes. Each uses no test, cached individual tests or automatic grouping. The grouped column counts targets skipped using a previous proof in the same view, averaged per frame. The resting column counts frames without a scan due to backoff.
- EQUIPPED uses 30 detached armor stands. Compare DECORATED with NO_GLINT, NO_TRIM, NO_ARMOR, NO_HANDS and BARE. Compare WINGS only with NO_WINGS. Both replace the chestplate with an elytra. Counts refer to stands, not individual layers. These are visual tradeoffs. Results include item preparation and any copies made during filtering.
- STORAGE は壁なし・半面・全面で、120個を判定なし・個別キャッシュ・自動で比較する。grouped は同一画面内でグループ判定を再利用して省略した件数のフレーム平均、resting は探索を休んだフレーム数。
- EQUIPPED は装飾・輝き付きの防具と剣・盾を持つ防具立て30体を使う。DECORATED を基準に、輝き・装飾・防具・手持ち・防具と手持ちの両方を省いた場合を比較する。胸当てをエリトラに変えた WINGS は NO_WINGS と比較する。件数は防具立ての数。装備の準備や表示用コピーのコストも含む。

### Display controls / 表示設定

`/dustclient gear <self|others|mobs|stands> <armor|glint|trim|hands|wings> <show|near|hide>`

For example, `/dustclient gear self armor hide` hides your armor in third person. `/dustclient gear others glint near` retains equipment glint within 16 blocks. Each setting is independent. Use `/dustclient gear reset` to restore all equipment. The filter acts on humanoid world snapshots. It leaves first-person hands, inventory, armor attributes and other clients unchanged. Custom layers can still draw items. Hiding others' gear can remove important combat cues.

自分・他人・人型の Mob・防具立てごとに、防具・装備の輝き・防具の装飾・手持ち・エリトラを設定できる。show は通常、near はカメラから16ブロック以内のみ表示、hide は非表示。例として `/dustclient gear self armor hide` は三人称の自分の防具を隠す。装備全体の復元は `/dustclient gear reset`。一人称の手元、インベントリ、装備の性能、他人の画面には影響しない。独自描画は残る場合がある。対戦中は相手の装備を隠すと判断材料が減る。

`/dustclient occlusion auto` reuses an opaque rectangle only on the same axis and slice in the current view, when it contains the entire projected target. Other targets use individual tests. After three unsuccessful views with a stationary camera, the next 15 views draw normally without probing. Camera translation wakes the probe. `auto_leaves` includes opaque leaves. The client never hides a target using a previous frame's visibility result.

`/dustclient occlusion auto` は同一画面内で同じ軸・断面の確認済みの不透明な矩形に投影範囲が完全に収まる場合のみ結果を再利用し、ほかは個別に判定する。カメラの位置が同じで3回続けて省略できなければ、次の15回は探索を休んで通常描画する。位置が変われば探索を再開する。`auto_leaves` は不透明設定の葉も含む。前フレームの結果だけで対象を隠すことはない。

## Occlusion and Batch 7 / 遮蔽判定と Batch 7

Client-side occlusion is experimental and off by default. Use `/dustclient occlusion on` for opaque walls or `/dustclient occlusion leaves` to include leaves when the client's leaf cutout option is off. The latter does not change the graphics setting. Use `/dustclient occlusion off` to disable just occlusion. `/dustclient` shows counters for the last active view. Disconnecting or using `/dustclient full` resets the mode.

クライアント用の試験機能で、初期状態はオフ。`/dustclient occlusion on` は不透明な壁を使う。`/dustclient occlusion leaves` は葉の透過がオフのときだけ葉も対象にする。グラフィック設定は変更しない。`/dustclient occlusion off` で遮蔽判定だけを無効にする。`/dustclient` で直近の判定件数を確認できる。切断時と `/dustclient full` でリセットする。

The world pass tests ordinary item frames (including filled maps), glow item frames, regular signs and single chests before render-state extraction. For each padded target box, the client searches along its longest camera-relative axis for a fully opaque slice covering its projection. A single blocked center ray is insufficient. The test uses up to 16 slices for targets 4–32 blocks away along this axis, and up to 4,096 grid reads per view. Blocks are memoized within the view only. The last successful slice is a search hint, rechecked against fresh blocks every frame. Uncertain cases stay visible. No server, map or entity data is edited.

額縁（地図入りを含む）、輝く額縁、通常の看板、単体のチェストを描画準備前に判定する。カメラからの座標差が最大の軸に沿い、対象を余裕を持って囲む箱の投影範囲が、同じ断面上ですべて不透明な場合だけ省略する。対象との軸方向の距離は4～32ブロック、探索は最大16断面、1視点あたり最大4,096回のブロック参照。ブロックの照会結果を共有するのはそのフレーム内だけ。前回成功した断面を先に試し、毎フレーム改めて確認する。判断できない場合は描画を残す。サーバー・地図・エンティティのデータは変更しない。

Use vanilla models and textures. Custom geometry, shaders, resource packs, or a delay between block updates and chunk remeshing can cause incorrect hiding. Disable occlusion if anything disappears. Open scenes can be slower. The pass skips spectator views, outlined frames and double chests. It does not cull the static chunk mesh.

標準のモデルとテクスチャを想定。独自形状、シェーダー、リソースパック、ブロック更新とチャンク再描画の時間差で表示が欠ける場合はオフにする。遮蔽物が少ない場所では判定の分だけ遅くなることがある。スペクテイター視点、輪郭強調中の額縁、ラージチェストは対象外。チャンクに組み込まれた静的な形状は省略しない。

### Singleplayer measurements / シングルプレイの計測

- `/dustbatch7` uses the Batch 6 setup. Keep the game focused and Reduce FPS When set to Minimized. Allow about 84 s, or 102 s with an initialized map in the offhand. The client overlays test voxels in clear space, reading the actual client grid outside the fixture. Compare the same open, partial or full view with no test, an uncached scan and a cached scan. The leaf pair uses the same stone display for both cases and models cutout vs. opaque oak leaves in the test grid only. It does not benchmark leaf shading.
- `/dustbatch7 live` uses the current real-world view without adding fixtures. Stand still in first person outside spectator mode facing a warehouse or a wall hiding targets. Allow about 24 s. Compare STANDARD (test off), SCAN (uncached), CACHE (cached), LEAVES (cached with the current leaf setting). If leaf cutout is enabled, LEAVES follows CACHE. Ordinary world activity can change the workload. Extraction here spans the entity and block entity loops, so compare within this mode only.
- `/dustbatch7 stop` cancels either test. The ZIP in `dust-results/Dust-Batch7-*.zip` contains only frame statistics and display settings. Reads, same-frame hits and successful plane reuses are per-frame means. Live tested/hidden counts are also means. STANDARD records zero because the test is disabled. The automatic test reports prepared and submitted object counts, excluding the display wall. See Batch 6 for the map and camera requirements.

1. `/dustbatch7` は Batch 6 と同じ準備で実行する。「FPS制限の条件」を「最小化時」に設定し、画面を切り替えずに約84秒待つ。読み込み済みの地図をオフハンドに持つと約102秒。空間に試験用の壁を仮定し、その外側は実際のワールドを参照する。壁なし・半面・全面について、判定なし、毎回探索、キャッシュありを比較する。葉の2条件は同じ石の表示を使い、判定に用いるオークの葉の透過だけを模擬する。葉の描画速度は測らない。
2. `/dustbatch7 live` は実ワールドに何も追加しない。スペクテイター以外の一人称で倉庫や対象を隠す壁に向かい、約24秒静止する。STANDARD は判定なし、SCAN は毎回探索、CACHE はキャッシュあり、LEAVES はキャッシュと現在の葉の設定を使用する。葉の透過がオンなら LEAVES は CACHE と同じ条件。描画準備の時間はエンティティとブロックエンティティの処理区間全体なので、自動試験との直接比較はできない。周辺の変化にも注意する。
3. いずれも `/dustbatch7 stop` で中断できる。`dust-results/Dust-Batch7-*.zip` はフレーム集計と表示設定だけを含む。ブロック参照数、同一フレーム内のキャッシュ命中数、前回の断面が再び使えた回数は1フレーム平均。実景の判定数・省略数も平均値で、判定しない STANDARD では0を記録する。自動試験の準備数・描画に渡した数からは壁を除く。地図と視点の設定は Batch 6 を参照。

## Batch 6

Use the Batch 4 singleplayer setup below and run `/dustbatch6`. Keep the game focused with **Reduce FPS When** set to **Minimized**. The test runs in both orders, nominally 72 seconds (24 intervals). An initialized filled map in the offhand adds six intervals for a total of 90 seconds. Check the start message for “with map”. One loaded map is repeated in 60 frames. The test does not simulate 60 independent textures or server updates. Results go to `dust-results/Dust-Batch6-*.zip`. The wall and objects are client render fixtures only. This command never enables occlusion culling during gameplay.

下の Batch 4 と同じシングルプレイ環境で「FPS制限の条件」を「最小化時」にして `/dustbatch6` を実行する。画面を切り替えず、往復24区間で約72秒。使用済みで読み込み済みの地図をオフハンドに持つと、開始時に「with map」と表示され、往復30区間で約90秒になる。同じ地図を額縁60個に複製するため、異なる60枚のテクスチャやサーバーの更新は測定しない。出力先は `dust-results/Dust-Batch6-*.zip`。壁と対象は描画試験専用で、通常プレイの遮蔽判定は変更しない。

| Mode / モード | Fixture / 配置 | Work / 処理 |
| --- | --- | --- |
| STANDARD | Open / 壁なし | Prepare and submit all / 全件を準備して渡す |
| HALF, WALL | Left or full wall / 左半分または全面の壁 | Prepare and submit all / 全件を準備して渡す |
| WALL_LATE | Full wall / 全面の壁 | Prepare all, then omit hidden objects / 準備後に隠れた対象を省く |
| HALF_EARLY, WALL_EARLY | Left or full wall / 左半分または全面の壁 | Omit fully covered cells before extraction / 完全に隠れた区画を準備前に省く |

Compare modes with the **same wall**. A stone block display at five blocks covers a 10 × 6 grid at ten blocks. STORAGE places 60 diamond frames in front of 60 chests. Each frame projects the padded cell bounds onto the known wall, retaining edge cases. The wall itself is excluded from `objects`, `prepared` and `submitted` (per-frame counts of targets, states extracted and states passed to rendering). Timing includes the display and filtering. The test bypasses world traversal and measures potential savings once a wall is known. It does not include the cost of finding reliable occluders in a real world. Use default opaque stone textures.

**同じ壁の条件同士**を比較する。5ブロック先の石の表示で10ブロック先の10列×6段の対象を隠す。STORAGE ではチェスト60個の手前にダイヤ入り額縁60個を置く。判定時は余裕を持たせた区画を壁に投影し、端にかかる対象を残す。`objects`、`prepared`、`submitted` は1フレームの対象数・準備数・描画に渡した数。壁は件数から除くが、壁の処理や判定の時間は含む。実ワールドで遮蔽物を探すコストは含まない。石が不透明な標準テクスチャで測定する。

## Batch 5

Follow the setup below and run `/dustbatch5` instead of `/dustbatch4`. Nine cases in each order take about 54 seconds. The output is `dust-results/Dust-Batch5-*.zip`. The CSV replaces `reduced` with `mode`. On the same 60 white glowing signs at 10 blocks, compare STANDARD, PLAIN and SHADOW. On 60 glow frames holding diamonds at 24 blocks compare STANDARD, REDUCED (clear after extraction) and EARLY (skip the item during extraction). The final two render the same empty frame. Controls are baseline, ordinary text and near glow frames. No map is required. Batch 4 keeps its original comparison and format.

下記の準備後に `/dustbatch5` を実行。9条件を往復して約54秒。出力は `dust-results/Dust-Batch5-*.zip`。CSV の reduced 列が mode 列に変わる。10ブロック先の白い発光文字の看板60枚で通常・縁取りなし・影の3条件を比較する。24ブロック先のダイヤ入り発光額縁60枚では通常・描画準備後に中身を省略・準備前に省略を比較する。後者2条件は同じ空の額縁を表示する。基準、通常文字、近距離の発光額縁も測定する。地図は不要。Batch 4 の比較条件と形式は維持する。

## Procedure / 測定手順

1. Create a disposable creative superflat world, preferably peaceful. Fly at least 10 blocks above ground in an open area. Use first person, normal FOV and an unobstructed view for 30 blocks. Turn off VSync and raise the FPS cap for the test. Set Reduce FPS When to Minimized. Active idle throttling cancels the run. Keep resolution and other mods constant. A loaded filled map in the off hand adds the optional shared-map case.
2. Look horizontally along a cardinal direction. With commands enabled, use `/tp @s ~ ~ ~ 0 0` while hovering. Let loading finish, then run `/dustbatch4`. The starting area must have an empty 10 × 6 × 26 block volume. Keep still and focused for about two minutes. Movement, a menu or focus loss can cancel the run.
3. Find the new `dust-results/Dust-Batch4-*.zip` under the game directory. It contains only scene statistics and graphics settings. No automatic upload. Restore your usual display settings.

1. クリエイティブのスーパーフラットで、できればピースフルにする。空中飛行で地面から10ブロック以上離れ、前方30ブロックを空ける。開始時に幅10・高さ6・奥行き26の範囲が空気か確認する。一人称・標準視野で垂直同期をオフ、FPS 上限を高くする。「ビデオ設定」の「FPS制限の条件」を「最小化時」に変更する。放置時の制限が作動した場合は測定を打ち切る。解像度や他の Mod は途中で変えない。読み込み済みの記入済み地図を左手に持つと、同じ地図を60枚並べる条件が加わる。
2. 東西南北のいずれかを水平に向く。コマンドを許可したワールドならホバリング中に `/tp @s ~ ~ ~ 0 0` で向きを合わせられる。読み込みが落ち着いたら `/dustbatch4` を実行し、約2分間そのまま待つ。移動、メニュー表示、別ウィンドウへの切り替えで中断する場合がある。
3. ゲームディレクトリの `dust-results/Dust-Batch4-*.zip` に測定結果と表示設定が入る。自動送信はない。終了後は表示設定を元に戻す。

## Interpretation / 読み方

In Batches 4 and 5 the wall submits 60 fresh render states per frame (30 for armor stands, zero for the baseline). Objects are never registered with the world. Each case warms for 1 s and samples for 2 s, in forward and reverse order. Distances are nominal grid offsets. Far pairs use the same detail policy as the client command, scoped to the wall. The ambient scene uses normal detail during the experiment.

`frames.csv` uses nearest-rank percentiles in nanoseconds. Divide by 1,000,000 for milliseconds. Intervals include the whole client frame and any waiting. Extraction covers only building and filtering the synthetic states. Check both passes and sample counts before interpreting tails. Sign scenes measure the block entity text pass. Static sign geometry baked into chunks is absent. This bypasses world visibility selection and does not measure GPU time in isolation, server tick costs, map traffic or a Dust-free baseline.

Batch 4・5 では描画データだけを毎フレーム60個（防具立ては30個、基準は0個）追加し、ワールドに登録しない。各条件は準備1秒・記録2秒で順方向と逆方向の2回。距離は配置の基準値。遠距離の省略あり・なしは測定物だけに適用し、周囲は測定中に通常表示する。

`frames.csv` の時間はナノ秒。100万で割るとミリ秒になる。p50・p95・p99 は待機も含むフレーム間隔、extract は測定物の描画データ準備と省略処理の経過時間。フレーム数と往復の差も確認する。看板で測るのは文字の描画処理。チャンクに含まれる板の形状は描画しない。可視性判定を経由しないため、遮蔽の効果、GPU 単独の時間、サーバーの Tick、地図の通信量、Dust 未導入時との差は測れない。

## Batch 11 · static snapshots and a moving occlusion probe / 静的な描画データと移動判定

Run `/dustbatch11` in a clear area as for Batch 10. Stay still for 26 three-second intervals. Stop with `/dustbatch11 stop`. Compare STANDARD and SNAPSHOT within each scene. SNAPSHOT reuses extracted render states only for detached, static test objects during a single scene. All objects are still submitted. It does not cache live world objects.

SWEEP moves the occlusion test origin ±2 blocks across a partial wall, keeping the real camera and submissions fixed. Compare SCAN, CACHE and PLANE by reads and extraction times. `virtual_hidden` is the mean number hidden by the simulated view per frame. Different frame counts can end on different parts of the sweep.

Batch 10 と同じ空き地で `/dustbatch11` を実行し、26区間（約78秒）静止する。中止は `/dustbatch11 stop`。額縁、輝く額縁、看板、発光文字の看板、倉庫ごとに通常と静的データ再利用を比較する。再利用は各試験内の固定モデルに限定し、実際のワールドには適用しない。後半は遮蔽判定用の視点のみを左右2ブロック移動し、全モデルを描画したまま3方式を比較する。virtual_hidden は仮想視点から隠れた数のフレーム平均。区間のフレーム数により移動周期の終点が異なる。

## Batch 12 · Fixed models and sign detail / 額縁モデルと看板の詳細度

In `config/dust-client.yml`, `frames.cache: true` allows each item-frame renderer to reuse up to 256 fixed item models. This defaults to false. Only ordinary and glowing frames containing simple, unmodified cuboid models qualify. Maps, glint, tint sources, animation and conditional models bypass reuse. Light, orientation, labels and each entity's frame state are extracted afresh. Disable this option for custom renderers that mutate extracted item layers.

`frames.cache: true` で額縁の描画器ごとに最大256件の静的アイテムモデルを再利用する。既定はオフ。通常・輝く額縁に入れた単純なモデルが対象。地図、追加データ、光沢、可変着色、アニメーションや条件付きモデルは除外する。明るさ、向き、名前、各額縁の状態は毎回取得する。抽出後の描画データを書き換える Mod との併用時は無効にする。

`signs.outline: auto` keeps vanilla outlines within six blocks, uses a shadow out to nine and removes the colored outline beyond nine. Black glowing text keeps its separate outline. Scoping retains vanilla detail.

`signs.outline: auto` は6ブロック以内で通常、9ブロック以内で影、それより遠くでは色付きの縁取りを省略する。発光する黒い文字の縁取りと望遠鏡使用時の表示は維持する。

Use the Batch 10 setup and run `/dustbatch12` for 28 three-second intervals. Compare normal, glowing, block and storage frames, then 7- and 10-block glowing signs. The CSV records total model cache hits over sampled frames. Divide by the frame count to compare reuse. A zero count can indicate a resource pack or disabled hook. This comparison measures frame intervals including rendering, without isolating GPU time.

Batch 10 と同じ準備で `/dustbatch12` を実行し、28区間（約84秒）静止する。通常・発光・ブロック入りの額縁と倉庫、7・10ブロック先の発光看板を往復で比較する。CSV の model_hits は採用されたフレームでの再利用回数の合計で、フレーム数で割って比較する。リソースパックやフック設定によっては0になる。描画を含むフレーム間隔を測定し、GPU 単独の時間は測定しない。


## Batch 13 · Frame detail / 額縁の詳細度

Use `frames.detail` in `config/dust-client.yml` or `/dustclient frames <mode>` for the current connection. The frames hook must be active. Use `/dustclient full` to restore all detail. The following modes are visual only. They preserve maps and the original stack.

`config/dust-client.yml` の `frames.detail` または一時コマンド `/dustclient frames <モード>` で指定する。frames フックが必要。`/dustclient full` で表示設定全体を戻せる。地図、実際のアイテム、サーバーデータは変更しない。

| Mode / モード | Display / 表示 |
| --- | --- |
| vanilla | Default. No additional reduction. / 既定。追加の省略なし |
| flat | One face for supported models at any distance. / 全距離で対応する中身を正面1枚にする |
| icon | Beyond 8 blocks, omit the wooden frame if its item is visible. / 8ブロック超で中身を残して枠を省略 |
| border | Beyond 8 blocks, show the frame without the item. / 8ブロック超で枠だけ表示 |
| auto | Full through 8, flat through 16, icon beyond 16. / 8以内は通常、16以内は平面、それより遠くは中身だけ |

Flat mode follows the model’s fixed display rotation. Standard generated items such as diamonds use the south face with the model’s 180° turn. Simple cubes use the north face on the sprite plane. This changes depth, shading and sometimes size. Packs with additional item transforms may display differently. Unsupported rotations, animation, glint, tints and translucent layers retain their original models. The renderer caches up to 256 decisions until resource reload. Scoping suspends distance modes and flattening.

平面化では額縁用の回転を考慮する。ダイヤなどの標準アイテムは南面を180度回して使い、単純な立方体は北面を平面に移す。奥行きや陰影、サイズが変わる場合がある。独自の変換を加えるリソースパックでは向きも変わることがある。未対応の角度、アニメーション、光沢、着色、半透明のモデルは通常描画に戻す。判定は描画器ごとに最大256件保持し、リソース再読み込みで破棄する。望遠鏡の使用中は距離による表示変更と平面化を停止する。

### Filled frames at any distance / 全距離で中身だけを表示

```yaml
frames.hideBorder: true
frames.detail: vanilla
```

Set these keys in `config/dust-client.yml` and use `/dustclient reload`. The first switch defaults to false for every preset. It hides the border of ordinary and glowing frames when an item or map is rendered, including up close and while scoping. Empty frames remain visible. This takes precedence over `frames.reduce` and the content removal in `border`. Use `flat` instead of `vanilla` to flatten supported models too. For this connection only, use `/dustclient border hide` or `/dustclient border show`. Turning this switch off restores the selected distance rules. Benchmark scenes use their own settings.

`config/dust-client.yml` で設定し、`/dustclient reload` で反映する。全プリセットで既定はオフ。通常・輝く額縁でアイテムや地図が描画されるとき、近距離や望遠鏡使用中でも枠だけを隠す。空の額縁は残す。`frames.reduce` と `border` による中身の省略より優先する。平面化も使う場合は2行目を `frames.detail: flat` に変更する。接続中のみ切り替えるには `/dustclient border hide` または `/dustclient border show` を使う。オフにすると元の距離設定に戻る。計測中は試験ごとの設定を使う。

### Measurement / 測定

Run `/dustbatch13` with the Batch 10 setup. Allow about 120 seconds. Each pass compares standard, model reuse, flat, item only and frame only at 10 blocks. The 60 objects show crafting tables, diamonds, glow frames with diamonds or diamonds backed by 60 chests. In frames.csv, flat_icons and model_hits are totals over sampled frames. Borders and contents count the last extracted wall per interval. Check both passes before interpreting timings.

Batch 10 と同じ環境で `/dustbatch13` を実行する。40区間、約120秒。10ブロック先の作業台・ダイヤ・輝く額縁のダイヤ・チェスト付き倉庫の各60枚で通常、モデル再利用、平面化、中身のみ、枠のみを往復で比較する。flat_icons と model_hits は採用フレームでの合計。borders と contents は区間最後の描画準備で枠と中身が残った数。

## Batch 14 · Frame reuse / 額縁の枠を再利用

Set `frames.cacheBorder: true` in `config/dust-client.yml` or run `/dustclient borderCache on` for this connection. The default is off in all presets. Use `/dustclient borderCache off` to disable it. The renderer reuses up to four fixed-seed frame models for ordinary and glowing frames, with and without a map. Light, pose, map contents and labels still come from each frame. Reloading resources replaces the renderer and its cache. Disable reuse with mods that mutate extracted models. Hiding the border skips both its resolution and reuse.

`config/dust-client.yml` で `frames.cacheBorder: true` を指定するか、接続中に `/dustclient borderCache on` を実行する。全プリセットで既定はオフ。解除は `/dustclient borderCache off`。通常・輝く額縁と地図の有無で最大4種類の枠モデルを描画器ごとに再利用する。光量、向き、地図の中身、名前は個別に取得する。リソース再読み込みで破棄する。抽出済みモデルを改変する Mod との併用時は無効にする。枠を非表示にした場合は枠の生成も再利用も行わない。

Run `/dustbatch14` in singleplayer using the Batch 13 setup. Allow about 144 seconds. Each of four scenes at 10 blocks compares normal rendering, border reuse, border and item reuse, flat models, items only and flat items only in both orders. The 48 intervals include one second of warmup each. Divide border_hits, model_hits and flat_icons by frames for per-frame counts. An unsupported model can legitimately fall back. The older commands retain their formats.

Batch 13 と同じ準備で `/dustbatch14` を実行する。10ブロック先の4場面で、通常・枠再利用・枠と中身の再利用・平面化・中身だけ・平面の中身だけを往復で比較する。48区間で約144秒。各区間の最初の1秒は除外する。border_hits、model_hits、flat_icons は frames で割ると1フレームあたりの適用枚数になる。未対応モデルは通常描画を使う。過去の測定形式は維持する。

## Batch 15 · Settings and map walls / 表示設定と地図の壁

Use `/dustclient gui` outside a benchmark to adjust frames, sign outlines, occlusion and equipment. Click a value to cycle it. In Equipment, change the target before changing a layer. Apply changes the current connection only. Cancel and Escape discard the draft. For persistent preferences, use [dust-client.yml](switches.md). A hook disabled at startup stays disabled.

計測を止めて `/dustclient gui` を実行する。描画タブで額縁、看板、遮蔽を、装備タブで対象ごとの表示を切り替えられる。ボタンを押すたびに次の値に進む。「適用」は現在の接続中だけ有効。「キャンセル」と Esc は変更を破棄する。永続化には [dust-client.yml](switches.md) を使う。起動時に除外したフックは画面から有効にできない。

Run `/dustbatch15` in singleplayer with the Batch 4 setup. At 10 and 20 blocks, compare storage walls and glowing signs in both orders. To add map walls, open a map first and keep the loaded filled map in the offhand. The wall displays 60 copies of that map. Allow about 96 seconds without a map or 132 seconds with one. The snapshot case reuses a fixed scene for measurement only. The command never changes the active display preferences.

Batch 4 と同じシングルプレイの空中で `/dustbatch15` を実行する。10・20 ブロック先の倉庫と発光看板を往復で比較する。地図を開いて読み込み、オフハンドに持って開始すると同じ地図を60枚並べた条件を追加する。地図なしは32区間で約96秒、ありは44区間で約132秒。SNAPSHOT は固定した場面の描画状態を再利用する試験専用の条件。接続中の表示設定は変更しない。
