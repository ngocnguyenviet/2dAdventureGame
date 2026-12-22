# Independent review log

## A0 · APPROVED for planning and dispatch · 2026-12-22

Codex inspected 9877201, Gradle settings, desktop target, game systems, assets and [runtime trace](baseline/trace.txt). [Project audit](PROJECT_AUDIT.md) contains reproduction and gaps. [Manifest](ASSET_MANIFEST.md) records the verified source image. Baseline build in the original worktree is BLOCKED by incompatible daemon provisioning. Export without the pin ran build, test and dist with no test sources. Stock launcher reached loading complete. Temporary LWJGL3 probe exercised input, death, retry and 12 map loads. No full campaign, sound hardware or non-Linux check. B1, I1, S1, Q1, C1, L1, U1 and menu polish remain open. A0 approval covers preparation only.

Each implementation review records task/dispatch, exact revision, diff, executed tests, gameplay and asset observations, remaining defects, decision and revision count.

## R1 · CHANGES_REQUIRED · 2026-12-22 · initial review

M1 task_cbbbedeed3cb, dispatch ctx_0201fe0deb4a, Gemini Helium High. Reviewed the working diff from 214dc9a (build patch ID 5ad5d3e8d7f5d4d9d378ce53773a66ccdac425c9). Changed root and lwjgl3 build.gradle, removed incompatible gradle/gradle-daemon-jvm.properties, made gradlew executable on disk. Codex must stage mode 100755 at integration because core.filemode is false. No application changes.

- Independent in-place `bash gradlew --no-daemon build test :lwjgl3:dist` succeeded in 6s. Fresh copy with matching script checksums ran `./gradlew --offline --no-daemon clean build test :lwjgl3:dist --warning-mode all` in 11s. verifyPackaging ran. Module tests still NO-SOURCE. Existing Gradle deprecation and GameView unchecked warnings remain.
- Checked SHA-256 of eight synthetic saves and stale source assets.txt after build. All unchanged. The JAR and its copy in the ZIP each matched all 139 Git assets byte-for-byte, exact sorted list, 120 application classes at major 61. No synthetic saves in resources or archives. All modules emitted Java 17 bytecode.
- Ran the temporary LWJGL3 probe with the clean JAR, null audio and isolated saves. Menu, play, Continue, forced death, Retry and all 12 map loads reached frame 480 and shutdown. Visually checked ice spawn. Inventory capture matched baseline. Movement and texture defects remain for M2 and M5.
- Revision 1 requested. The 190-line verifyPackaging block in lwjgl3/build.gradle more than doubles the script, duplicates exclusion logic and introduces a dependency from desktop check to the unrelated util compiler and its tools. It checks membership for selected files but would miss an asset omitted from both generated list and JAR outside that subset. Replace with a compact comparison to actual eligible source paths, keep save leak detection and remove cross-module class directory scans. Java 17 bytecode across modules is independently verified above. Retest with synthetic saves and missing asset failure. R1 remains open.

## R1 · APPROVED · 2026-12-22 · revision 1 of 3

Antigravity Gemini Helium High task_5e6cfa46d527, dispatch ctx_bbf99ee1a6f9. Codex reviewed root and desktop Gradle changes against 214dc9a. Approved implementation commit 3d4ebfb46a26efb9f5db196711d3f41db24c04c9 includes the obsolete daemon pin removal and verified Git mode 100755 for gradlew. No game, dependency or asset edits.

- In-place `bash gradlew --no-daemon build test :lwjgl3:dist` passed in 5s on JDK 21. Isolated `./gradlew --offline --no-daemon clean build test :lwjgl3:dist --warning-mode all` passed in 11s. Desktop check dry run has no util compilation. verifyPackaging executed. Java unit tests still NO-SOURCE.
- Independent audit found all 139 tracked assets byte-identical in JAR and ZIP-contained JAR, correct sorted list, 120 game classes at major 61 and Java 17 output across modules. Eight synthetic saves and a stale source list retained their checksums. No save leaks.
- Ran verifyPackaging with jar rebuild excluded on two CRC-checked negative fixtures. It rejected audio/heal.wav missing from both archive and list and maps/save.json.bak injected into the archive alone. An initial corrupt ZIP fixture was discarded and rebuilt before evaluating the result.
- The isolated desktop probe loaded all 12 maps, reached frame 480 and exited. Inventory screenshot matched baseline. Existing warnings, input, gameplay and texture issues remain as documented. No actual JDK 17 runtime, non-Linux or audible playback check. R1 releases M2.

## R2 · CHANGES_REQUIRED · 2026-12-22 · initial review

M2 task_bbc561d95daa, dispatch ctx_a94a778c5566, Gemini Neon High. Reviewed the 90c5f9c working tree, tracked code patch e53917e68048575d5c16f97925c39fcf9db78cb8 and MovementAndDashRegressionCheck.java blob ea19c2e997c3456a9bb6e889fabf03ecc3dde637. Changes span KeyboardController, GameControllerState, Controller, Move, ControllerSystem, FacingSystem, PhysicMoveSystem, AnimationState, GameViewModel, game/menu/game-over screens, Lwjgl3Launcher, desktop Gradle and the regression test. No asset edits.

Codex ran `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` (11s, 14 tasks, 341 regression assertions and 139 assets passed). The independent LWJGL3 probe exercised all 12 maps, Continue, forced death and Retry, with movement stopped after releasing D in inventory. A separate 60 Hz desktop probe observed all three roll frames, return to IDLE, cooldown rejection, pause reset and attack recovery. Window focus was simulated via pause. Real focus switching and physical keyboard untested.

1. KeyboardController retains physical alias counts when ControllerSystem clears logical held flags on modal boundaries. Hold D, tap I, tap Right while still holding D. Tab stayed 0 at frames 78–80. Hold D across opening and closing inventory, press Right, then release D while Right remains down. Direction stayed zero through frames 104–109. A fresh key must work in the new context while stale keys cannot restart movement.
2. PhysicMoveSystem advances dash on render delta while PhysicSystem consumes 1/60 s steps. A free-body probe started a stationary rightward roll at ten different render offsets for each rate. Travel was 2.5 units at 30/60/120 Hz, but 2.458–2.625 at 75, 2.417–2.583 at 90, 2.333–2.5 at 144 and 2.375–2.542 at 165 Hz. Consume the 0.25 s roll on simulation steps and keep collisions intact.
3. Simplify unused duplicate command bookkeeping. No production or test caller directly writes the released/pressed lists after GameControllerState switched to pressCommand/releaseCommand. Remove the speculative syncDirectHeldCommands path. Keep regression checks focused.

Revision 1 requested. R2 remains open. No M3 dispatch until approval.

## R2 · APPROVED · 2026-12-22 · revision 1 of 3

Gemini Neon High task_8662052f249c, dispatch ctx_0425460744ee. Codex reviewed and committed 84c4024f3141772690f664fb2d42f207cf12e64e. KeyboardController distinguishes stale keys on modal transitions. Controller and ControllerSystem no longer maintain the extra release queue or touched flags. GameScreen resets input and modal state together. PhysicSystem drives PhysicMoveSystem before each fixed step. The movement regression file is 629 lines on disk, longer than the worker estimate. Its test scaffolding runs separately from the shipped application.

- Independently reran `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` in 11s. verifyMovementAndDash passed 532 assertions, including wall collisions, dialogue, cooldown, diagonal motion, rooting, death and AI. verifyPackaging matched 139 assets. Standard test source sets remain empty.
- Independent free-space Box2D probe measured 2.5 units for all ten offsets at each of 30, 60, 75, 90, 120, 144 and 165 Hz. No displacement variance observed.
- [Desktop trace](m2/trace.txt) and [roll capture](m2/roll.png) show indices 0, 1, 2 and return to idle. With D held across inventory open, Right advanced tab 0 to 1. After closing with D held, a new Right moved until its own release despite releasing D first. Pause, attack, menu, Continue, forced death and Retry recovered. All 12 maps loaded.
- For [portal verification](m2/portal.png) the probe placed the body at the ice portal entrance and held D through actual contact. At frame 28 the player entered VILLAGE and remained still through frame 60. Left then moved and released cleanly. Linux LWJGL3, synthetic keys, simulated pause and null audio only. HUD overlap and texture growth remain for M5. M3 may proceed.

## R3 · CHANGES_REQUIRED · 2026-12-22 · initial submission

Antigravity Neon High task_e7643b19f47f, dispatch ctx_26241788b9f9. Codex reviewed the uncommitted candidate on 4c42a9a, tracked code patch ID 2ecbd0b8af316629575edb7c9a38b635f54ba310 and new SaveAndQuestRegressionCheck blob 6fdbf49ebf89937891a74963ff77cc89b5a0222c. No source commit approved.

- Independent `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` succeeded in 12s. Movement 532, save and quest 141, packaging 139 assets and zero leaked saves. Standard test tasks have no sources. Free roll remained 2.5 units in 70 timing cases.
- Isolated Linux LWJGL3 with null audio and synthetic input crossed the ice portal at frame 28 and saved the final village position on close. Loaded a legacy village stage 5 fixture with SWORD, used E for RUSTY_SWORD and collected the physical key. Escape saved stage 6. Continue, death and [Retry](m3/retry.png) preserved level 2, 45 XP, 7 coins, selected SWORD, three weapons and one key. New Game reset all observed fields. Probes placed the body near pickups and forced death. The screenshot still shows HUD overlap for M5.
- Separate file checks loaded a baseline VILLAGE_HOUSE save, rejected a dead snapshot, retained two partial kills and preserved malformed bytes. However, temporarily replacing the file with a directory at Continue and restoring it before Escape caused GameScreen to replace the original VILLAGE_HOUSE checkpoint with ICEMAP1. MenuViewModel also ignores failure from clearSave. Block writes from failed reads and keep failed resets recoverable.
- SaveService deleted a pre-existing save.json.tmp directory on failure and replaced an unrelated file at that path on success. Use owned sibling files and safe cleanup for all temporary and recovery paths.
- The parser accepted 1e12 max HP. GameView.updateLife would request 536,870,912 heart actors after integer conversion. Only parsing was exercised. An accepted Integer.MAX_VALUE coin count wraps after a reward of 20. Bound unsafe input and share validation between read and write.
- SaveAndQuestRegressionCheck assumes POSIX file permissions. Guard that check and retain portable failure coverage. Windows was not executed. Request revision 1 before M4.

## R3 · CHANGES_REQUIRED · 2026-12-22 · revision 1 of 3

Antigravity Neon High task_aaa6481e1215, dispatch ctx_7bcd615d3df5. Codex checked patch ID 1b9de4a77d09f2410e41da51cf600256b7a5a9d2 on 4c42a9a plus regression test blob 858ec0deb676373684aace5ec50a788ba6c5e424. No approval yet.

- `git diff --check` clean. Independent `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` passed in 9s with 532 movement and 199 save/quest checks, 139 assets and no save leaks. Standard tests NO-SOURCE. Rechecked 70 roll cases, ice portal and close, village pickups, Escape, Continue, death, Retry and reset on isolated Linux LWJGL3 with synthetic saves and null audio.
- Transient read failure now keeps the player on the [menu with feedback](m3/read-error.png). File comparison confirmed exact original bytes. Existing temp files and directories survived, malformed bytes were preserved, pathological max HP now loads as 200 and the tested reward no longer wraps. Guarded POSIX tests and reviewed the new menu/reset/Retry checks. No Windows or macOS execution.
- P1 unresolved in SaveService.replaceTargetFile. Forced AtomicMoveNotSupportedException then simulated moveReplacing writing eight bytes (`{partial`) to the target before throwing IOException. The save returned false but the only file left was the truncated save.json. The fallback deletes its completed backup whenever a target exists. The existing test deletes the target before failure so misses this case. Separate successful backup preparation from failed replacement, restore prior bytes even when a partial target exists, retain the recovery file if restoration fails and add a regression. Keep M4 pending.

## R3 · APPROVED · 2026-12-22 · revision 2 of 3

Antigravity Neon High task_5540f732b56a, dispatch ctx_2a593ba7ce0e. Codex approved 15b0914570b5cdaca81dec0252da89070af68185. The revision separates backup preparation and restoration in SaveService, rejects special files and extends SaveAndQuestRegressionCheck. The parser and its regression suite are lengthy. Keep later changes localized.

- Independent staged diff check and `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` passed. 9s build, 532 movement checks, 221 save/quest checks, 139 packaged assets, zero save leaks. The standard test tasks still have no sources. Roll distance stayed 2.5 across 70 timing cases.
- Separate probes against the fat JAR forced an unsupported atomic move and a failed replacement after either removal or truncation. Both recovered all 107 original bytes with no temporary sibling left. The regression suite also simulates backup preparation failure, a failed restore retaining the intact backup and a FIFO. When both replacement and restore fail, recover manually from the logged save.json.bak.*.tmp path.
- Repeated Linux LWJGL3 null-audio checks with temporary working directories. Transient Continue failure preserved the original bytes. Ice portal and app close saved the village position. Stage 5 plus regular SWORD now allows the rusty sword and key, stage 6 survives Escape, Continue, death and [Retry](m3/retry.png). New Game reset level, XP, inventory and weapons.
- Placed the body at actual map trigger contacts. The jungle entrance refused entry with zero keys. The house transition saved VILLAGE_HOUSE at (6,3), the return saved VILLAGE, and giving one key allowed [JUNGLEMAP1](m3/jungle.png) with the key, level 2 and 45 XP preserved. Fixtures exercised individual scenarios, without a full campaign, hardware audio or native Windows/macOS checks. M4 may proceed.

## R4 · APPROVED · 2026-12-22 · initial submission

Antigravity Neon High task_846c83530d62, dispatch ctx_bfb712a7b102. Codex reviewed and committed 1768d71fc059d14dd6ff5c5b666a8bc9eb30bd17 on top of 8310ad3. Reviewed 13 files including Attack and Dead state, contact handling, animation and weapon gates, deferred removal, test source and Gradle wiring. No asset or balance data changed.

- Independent staged diff check and `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` passed in 9s. Combat 16,099 assertions include 16,000 repeated tower state checks across 1,000 frames. Other checks cover multi-fixture and simultaneous targets, AI and player hits, both contact orders, solid walls, owner and sensor handling, expiry and death. Movement 532, save/quest 221 and packaging 139 assets with no save leaks. Standard test tasks NO-SOURCE.
- [Independent desktop trace](m4/trace.txt) from the packaged game in DUNGEONMAP3. Synthetic save and keys, body placement beside a tower and later beside the boss. Bow then V to sword left tower HP at 198.5 after cooldown. Melee then V to wand left 98.5. Wand left 96. Projectile count returned to zero with 1,135 Box2D bodies. An injected 100 damage hit left the protected boss at 800 HP.
- Forced tower HP to zero to check [four stationary ruins](m4/ruins.png). Nine [melee hits](m4/melee.png) defeated the regenerating boss. Six gate entities disappeared, body count fell to 1,128, and XP stayed at 10 through frame 555. Repeated M3 stage 5 pickup, Retry, reset, house and guarded jungle checks passed. This verifies combat cases with instrumentation, without measuring total memory, native Windows/macOS or audible playback.
- Remaining presentation work for M5 includes the difficult-to-read weapon label, HUD overlap and screen-owned textures. Keep the configured 100 player melee damage, 0.2s delay and projectile damage unless balance changes are separately approved.

## R5 · CHANGES_REQUIRED · 2026-12-22 · initial submission

Antigravity Helium High task_f395c75b3bcb, dispatch ctx_a4fe26c72fe3. Codex checked tracked code patch 32c7ee7749fff11b9c50f035fa97480981f43e6d on 2921dc8 plus TextureAsset blob ce069408a09c60abd64ba80146f2f5c2422e52f5.

- Independent `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` passed in 9s with 16,099 + 532 + 221 assertions and 139 packaged assets. Standard test tasks NO-SOURCE. Packaged snow-village.png SHA-256 matched the manifest. Checked loading and sole manager ownership, stage disposal and listener cleanup.
- Isolated LWJGL3 at 1120×630 and 700×700 with null audio. Centered menu, black bars, keyboard music change to 0.55, synthetic pointer sound drag to 0.85, New Game and Continue clicks, Quest click, Right to Map, Retry and transient error banner worked. Across ten cycles at each size, managed textures were stable at 55 in game and 53 on the menu, briefly 56 with a portrait. GameViewModel property listeners were 14 in game and zero on hide.
- [Inventory](m5/inventory-initial.png) shows 1234 coins overlapping the potion slot. Smaller quantities blend into icons. The modal is now above the HUD but leaves partial hearts and clipped level text on the edges. Keep quantities readable within their slots and hide the HUD panel while a modal is open, restoring it on close.
- [Dialogue](m5/dialogue-initial.png) shows faint text and the portrait name touching the border. Quest and Map text have the same contrast issue. Requested localized color and spacing fixes in GameView and DialogueBox without changing game content or shared skin settings. R5 remains open.

## R5 · CHANGES_REQUIRED · 2026-12-22 · revision 1 of 3

Antigravity Helium High task_3ad978a2e7ea, dispatch ctx_70bdd14217e9. Codex reviewed tracked patch 3c0ee9f01687bfebb25c6cfb388d859c49f114fc and unchanged TextureAsset on 2921dc8. GameView and DialogueBox updated.

- Independent `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` passed in 9s, 16,852 assertions, 139 assets, class version 61 and correct packaged image SHA-256. All 12 maps launched in isolated LWJGL3. The 70 roll cases, physical rewards, death and Retry, house and jungle gates, boss and tower checks passed again.
- Quantity labels 3, 1234, 2, 999999 and 5 stayed inside their slots at 1120×630 and 700×700. Improved Quest, Map and two-line portrait text. Confirmed HUD invisible during all overlays and visible on close, pointer drag, keyboard input and the same stable texture/listener counts across ten cycles at each size.
- [Long dialogue reproduction](m5/dialogue-long-r1.png) used the existing stage 0 village chief line from QuestManager.java:266 after ControllerSystem strips the leading animation tag. At 1120×630, after skip, the name renders above the panel and the fifth line runs below the screen. DialogueBox fixes its height to 58 units regardless of wrapping. Revision 2 must fit real shipped lines, preserve timing and portrait proportions, and return to compact size for short text.

## R5 · APPROVED · 2026-12-22 · revision 2 of 3

Antigravity Helium High task_6eaa5306b4ec, dispatch ctx_f2932a9cd585. Codex approved source b762b5f32afdb65aaa50b89d0be367599a65ca21. DialogueBox measures the complete wrapped line before typing and borrows GameView's existing quest panel for expanded dialogue. The portrait frame uses a region of the existing texture. Seven M5 source files passed staged diff checks.

- Independently ran `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` on JDK 21. Build completed in 11s, class version 61, 139 assets and zero leaked saves. The packaged menu PNG matched the manifest. The three custom regression tasks passed 532 movement, 221 save/quest and 16,099 combat assertions, including 16,000 repeated tower checks. Standard test tasks remain NO-SOURCE. Gradle deprecation and GameView unchecked warnings remain.
- The stock JAR logged asset loading complete and was stopped by a deliberate seven-second timeout (124). Separate desktop probes ran against the same JAR in temporary directories and exited successfully. All 12 maps rendered with one player each. Roll displacement stayed 2.5 across 70 timing cases. Repeated stage 5 rewards, Escape, Continue, death, Retry, reset, house, jungle, tower and boss scenarios. At frame 555, four ruins remained, six gates were gone and XP stayed at 10.
- [Menu with Continue](m5/continue.png) and [letterboxed New Game](m5/menu-square.png) retained both sides of the landscape. Pointer clicks, drag, keyboard, read error, [equipped HUD](m5/equipped.png), [inventory](m5/inventory.png) and [quest](m5/quest.png) passed. The English weapon labels avoid unsupported accented glyphs in the existing skin. [Trace](m5/trace.txt) records ten cycles at each size. Managed textures remained 55 in play, 53 on the menu and 56 with portrait, with 14 game property listeners in play and zero after hide.
- [Chief at 1120×630](m5/chief.png) and [700×700](m5/chief-square.png) show all five lines through the final word. The same text measured 91 virtual units during typing and after skip, then 58 for a short line without a portrait. A separate unskipped run completed at frame 1119 with height 91. The first unskipped harness incorrectly expected the HUD back at frame 79 while dialogue was still active. Correcting this assertion required no game changes.
- Evidence covers Linux LWJGL3, synthetic inputs, fixture placement and null audio. No full campaign, physical input, hardware sound, Windows or macOS verification. The skin still lacks underscores and full Vietnamese coverage. Map remains a locked placeholder. The audit and earlier review sections describe historical states.

## C1 · APPROVED · repository organization

Run run_9ad425f4d4a4, task_5aa7249150ed, dispatch ctx_a4beb1648970. Antigravity Helium High on a990753. Codex compared Git blob IDs to all 2,428 unmodified relocations and the private backup of the obsolete debug_run.log. Both packs and license files were preserved. The 13 Python helpers parsed and 172 Tiled source references resolved. Historical Skin Composer paths need relinking. The Samurai source folder and the original external key PNG are missing from the source packs. Existing runtime graphics are intact.

Codex reran `bash gradlew --no-daemon build test :lwjgl3:dist --rerun-tasks` in 9s. All 16,852 assertions passed. Packaging matched 139 assets with zero saves, class version 61. An isolated Linux LWJGL3 probe loaded and rendered all 12 maps. The owner authorized GitHub publication after cleanup on the current branch.
