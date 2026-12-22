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
