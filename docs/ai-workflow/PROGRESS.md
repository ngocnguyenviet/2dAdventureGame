# Orca progress

## NPC idle and map follow-up · 2026-12-23

Codex High under the existing quota handoff. task_3ad05d9954bc and task_c8b7bb4a9eeb APPROVED at 3c54492 on NamPhong. Static Tiled village poses, isolated alternate monk artwork, Tab map and hover labels, controls and regressions. 23,463 assertions, 164 packaged files and [12 areas at two window sizes](namphong/map/checks.txt) passed. See REVIEW_LOG for the separate review pass. No outstanding work in this follow-up.

## Campaign outcome before the map follow-up · NamPhong · 2026-12-23

All NamPhong milestones through W1-R are APPROVED. Code at 92fbb85, based on f9116a8 with the approved main integration. [Review evidence](REVIEW_LOG.md) and [weapon preview](namphong/w1/motion.gif). The earlier cleanup was published at d3d6087 on improve-libgdx-game. NamPhong remains local. No pending implementation gate. Suggested follow-up is a manual balance and audio pass on the target machines. Earlier assignments and partial results below are retained for traceability.

## Codex takeover · 2026-12-23

The owner's quota fallback now applies to N3I and every remaining implementation and revision. Codex GPT-6.3 Astra takes ownership at High, Extra High for complex work. The active Codex implementation worker supersedes the original Antigravity owner line in the N3I task. Continue directly from the existing 12-file worktree patch at da6ed0ea5123f0972aebe8f7428831ae9e51bae3. Inspect and retain useful edits. Keep all original deliverables, testing and review gates. No waiting for Gemini. Codex coordinator reviews separately from the implementation session.

Orca reported HTTP 429 on ctx_c00ed8c72007, task_e7bd059f387e. Gemini usage showed 0% remaining in five hours, 8% weekly. Saved the binary diff, exact files and path list under `/tmp/hawkfish.5Bk2Qyq8/namphong/N3Ireview/` (gemini.patch, gemini.tar, paths.txt, baseline.txt). SHA-256 of `git diff --binary -- assets core lwjgl3` was 99bd07eaa65ece64df6d2324641705983372c21bb64c88d8b8516d2a36ba1269. Orca stopped the dispatch and closed only its supervised terminal. Patch bytes matched after stop.

Partial work includes three ice maps, TextureAsset, QuestManager, SaveData, SaveService, GameScreen, ControllerSystem, ItemSystem, TiledAshleyConfigurator and GameView. No new tests or completion report from Gemini. Codex verified `git diff --check` and `bash gradlew --no-daemon :core:compileJava`. The isolated snapshot built dist and reached the dungeon in the scripted live combat route. Save regression failed at SaveAndQuestRegressionCheck.java:974. See REVIEW_LOG. Complete the implementation, preserve compatible saves, add regression coverage and run the full original task including isolated packaged gameplay. N3I-R remains pending.

Orca dispatch ctx_5ba2719c01e1 timed out before receiving its brief. Released the idle terminal without changing hook trust. Current Codex GPT-6.3 Astra High session took over implementation and performed a separate review pass. No fresh reviewer terminal was available. Full evidence below supersedes the handoff snapshot.

## Owner redirection to NamPhong

| Work | State | Owner | Evidence and next step |
|---|---|---|---|
| NamPhong audit | APPROVED | Codex | Confirmed f9116a8, built the original, ran twelve synthetic loads and captured village and inventory. See PROJECT_AUDIT. |
| N1 · task_276aac7b94b3 | CHANGES_REQUIRED | Antigravity Neon High | Combined the ten Java files, retained M1 build, grouped seven chest previews and added regressions. Real village shard handling failed independent review. |
| N1 revision 1 · task_83e9bb45c156 | APPROVED | Antigravity Neon High | ctx_d8b31413ee77. Corrected village.tmx, QuestManager, GameScreen and SaveAndQuestRegressionCheck. One Chief reward, early gate locked, legacy shard recognized. |
| N1-R · task_117da2f0e98b | APPROVED | Codex | 17,017 assertions, 12 map loads, native stage 20, checkpoint, fresh game and both stage 10 routes through stage 13 passed. See REVIEW_LOG. |
| N2 · task_5af1f062a664 and task_fbb943a6bb19 | APPROVED | Antigravity Neon High | Ported b8900cb onto fbbcc7e. Village and house, quest and saved progress, pickups, respawns, gates, HUD and regression checks. Follow-up fixed map IDs. |
| N2-R · task_b75b2568d464 and D1-R · task_7728aa073c32 | APPROVED | Codex | 19,967 assertions, build, distribution, village to forest, legacy 6 and 20 and 12 map loads. See REVIEW_LOG and namphong/n2. Approval covers the NamPhong adaptation. |
| N3F · task_85a9946d8043 | APPROVED | Antigravity Neon High | ctx_5869423017c0 on 09e226f. Implemented three trials, ambushes, saved counters, unique relics and key. Approved with revision 1. |
| N3F-R · task_51ec267dfa6a | CHANGES_REQUIRED | Codex | Build, 22,452 assertions, scripted stages 6–13 and legacy Retry passed. Correct the HUD overlap, indistinct inventory coin and overly explicit puzzle solutions. Ice remains gated. |
| N3F revision 1 · task_802de4fd7697 | APPROVED | Antigravity Neon High | ctx_86f5ae4b45e6. Corrected GameView, TextureAsset, three Stone Tables and regressions. |
| N3F-R after revision 1 · task_51ec267dfa6a | APPROVED | Codex | 22,378 assertions, 161 packaged assets, both desktop routes passed. See namphong/n3f. Sword rendering deferred to W1. |
| N3I · task_e7bd059f387e | APPROVED | Gemini Neon High then Codex GPT-6.3 Astra High | Three ice maps, forge, training, inventory icons and gate. Fixed native flag preservation and added tests. |
| N3I-R · task_fce90206f173 | APPROVED | Codex High | 22,393 checks, legacy stage 20 and 12 loads, wand kill and dungeon arrival. See namphong/n3i. |
| E1 · task_8ddeb07c7e19 | APPROVED | Codex GPT-6.3 Astra High | Dungeon victory and village cure from 2563aa8. |
| E1-R · task_9e3bbae8cbc9 | APPROVED | Codex High | 22,407 assertions, all four north gates and one-time reward, cured village after Continue. See namphong/e1. |
| W1 · task_46978be60530 | APPROVED | Codex High | Weapon motion and projectile origin from a968523. |
| W1-R · task_23cc38c360c9 | APPROVED | Codex High | 23,449 assertions, 164 packaged assets, four-direction attacks at 30/60/120 Hz and one linked campaign save. See namphong/w1. |

After D1 revision 1 the owner requested transferring recent work to NamPhong. GitHub main 5c0f5f7 already includes C1 through PR #17. The original D1 revision is preserved for selective porting and has no independent approval on this branch. Review the adapted village on NamPhong against the group's own quest and persistence model. Do not launch the previous F1 plan on improve-libgdx-game.

## Repository cleanup and original campaign (historical snapshot)

Run `run_9ad425f4d4a4` starts from a990753 on improve-libgdx-game. The owner requested a cleanup and GitHub publication before new features. The SSH push dry run succeeded for this branch. The default main branch is outside the publishing scope.

| Work | State | Owner | Deliverable and dependency |
|---|---|---|---|
| C1 · task_5aa7249150ed | APPROVED | Antigravity Helium High | Source packs under assets_raw/vendor, editor project under assets_raw/ui, tools grouped under tools/art and tools/legacy. Path checks and desktop build passed. |
| C1-R · task_e55b634554da | APPROVED | Codex | Verified [d3d6087 on GitHub](https://github.com/ngocnguyenviet/2dAdventureGame/tree/improve-libgdx-game) by SSH. Main remained at 9877201. |
| D1 · task_b9ebe0c3b644 | CHANGES_REQUIRED | Antigravity Neon High | Desert village, quest, pickup, HUD, gate and tests on 20ac997. 27,703 assertions passed. D1-R found problems with the hut return, notice readability and early slime kills. See REVIEW_LOG. |
| D1 revision 1 · task_e47cb28ca90a | REVIEW | Antigravity Neon High | ctx_839da58403cd reported changes to hut, notifications and hunt continuity, with 28,285 assertions. Recheck on the new base. |
| D1-R · task_7728aa073c32 | IN_PROGRESS | Codex | Repeat travel, save and visual checks on the revision before forest work. |
| F1 | PENDING | Antigravity Neon High | Three forest trials and the dungeon key after D1 review. |
| I1 | PENDING | Antigravity Neon High | Ice mentors and permanent upgrades after F1 review. |
| E1 | PENDING | Antigravity Neon High | Dungeon victory and village cure after I1 review. |
| W1 | PENDING | Antigravity Neon High | Weapon pickup, switching and attacks after E1 review. |

## Initial repair and polish

Run `run_5ca8049ebf10` · branch `improve-libgdx-game` · starting revision `987720131db72d447bb044c1ff87336626df79f4`. Sequential work in hawkfish. All gates require independent Codex review. Model names for pending work are assignments.

| Gate | State | Owner | Evidence, open work and next step |
|---|---|---|---|
| A0 · task_079b929f2dcd | APPROVED | Codex, Astra listed as default, effort unverified | Audit, plan, art direction, manifest, progress, review log, baseline screenshots and trace, assets/ui/snow-village.png. Baseline fails in-place, isolated JDK 21 export builds and launches. See review. |
| M1 · task_cbbbedeed3cb | APPROVED | Antigravity · Helium High, Codex R1 | Revision 1 task_5e6cfa46d527 approved at 3d4ebfb. Root and desktop Gradle scripts, daemon pin removal and wrapper mode. Both builds, positive and negative archive tests and 12-map launch passed. Unit tests NO-SOURCE. See REVIEW_LOG. |
| M2 · task_bbc561d95daa | APPROVED | Antigravity · Neon High, Codex R2 | Revision 1 task_8662052f249c approved at 84c4024. Input, fixed-step movement, FSM, screen lifecycle and regression test. Build, 532 assertions, 70 timing cases, modal keys, portal crossing and 12-map launch passed. See REVIEW_LOG. |
| M3 · task_e7643b19f47f | APPROVED | Antigravity · Neon High, Codex R3 | Revision 2 task_5540f732b56a approved at 15b0914. SaveService, GameScreen, quest, inventory, HUD, menu, Retry and tests. Build and 532 + 221 checks passed. Both rollback cases, transient read, physical rewards, respawn, reset, village house and jungle gate verified. See REVIEW_LOG. |
| M4 · task_846c83530d62 | APPROVED | Antigravity · Neon High, Codex R4 | Approved at 1768d71. Attack, Dead, combat, physics, effects, desktop test wiring and regression checks. Build and 16,099 + 532 + 221 assertions passed. Confirmed close shots, switch, boss immunity, four ruins, six gates removed, 10 XP once. See REVIEW_LOG. |
| M5 · task_f395c75b3bcb | APPROVED | Antigravity · Helium High, Codex R5 | Revision 2 task_6eaa5306b4ec approved at b762b5f. TextureAsset, LoadingScreen, MenuScreen/View, GameScreen/View and DialogueBox. Rebuild, 16,852 assertions, 12 maps, 20 transitions, long and short dialogue and integration checks passed. See [final review](REVIEW_LOG.md) and [menu](m5/continue.png). |

All planned milestones passed independent review. The Linux desktop JAR is produced by `bash gradlew --no-daemon build test :lwjgl3:dist`. Launch with `java -jar lwjgl3/build/libs/mystictutorial-1.0.0.jar` from the project root. Checkpoints are relative to the launch directory. The remaining candidates in DEVELOPMENT_PLAN.md are follow-up work.

## Availability and handoff

At the M4 checkpoint on 2026-12-22, Orca reported ctx_bfb712a7b102 live and working on 8310ad3. Gemini Models had 39% weekly and 57% five-hour quota remaining per `agy usage`. The Codex catalog supports `gpt-6.3-astra` with `high` and `xhigh`. No handoff was needed at this check.

M4 worker_done succeeded. Gemini Models had 37% weekly and 46% five-hour quota remaining at R4. No transfer needed.

M5 initial submission succeeded. Gemini Models had 36% weekly and 42% five-hour quota remaining at R5. No transfer needed.

M5 revision 1 delivered with 36% weekly and 38% five-hour Gemini quota remaining at review.

M5 revision 2 delivered with 35% weekly and 37% five-hour Gemini quota remaining at review. Antigravity completed implementation without transfer. Codex GPT-6.3 Astra performed the final independent review. Earlier active reasoning settings were not independently verifiable.

Use native Orca wake-ups for completion, escalation and worker failure. Check `agy usage` at dispatch, handoff and worker updates, and inspect worker-show and bounded worker-read on suspected failure. Usage is a point-in-time report. Keep this Run event-driven without polling scripts.

On confirmed quota exhaustion, rate limiting or unavailability, capture the worker note, task and dispatch IDs, HEAD, dirty paths including untracked files, test evidence and open criteria. Preserve the shared worktree. Stop the affected active worker through Orca or release a settled worker and verify it has stopped writing. Recheck changes before transferring all remaining implementation to Codex Astra High, or Extra High for complex problems. Use the same Run and failed-task retry where supported, update ownership here and retain review dependencies. Do not wait for quota renewal. Resume unfinished work and keep every acceptance check. Require a separate Codex review pass, preferably in a fresh session. If Codex also reaches its limit, preserve unfinished work and record the remaining steps and evidence here.
