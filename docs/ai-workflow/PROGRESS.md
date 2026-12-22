# Orca progress

## Repository cleanup and original campaign

Run `run_9ad425f4d4a4` starts from a990753 on improve-libgdx-game. The owner requested a cleanup and GitHub publication before new features. The SSH push dry run succeeded for this branch. The default main branch is outside the publishing scope.

| Work | State | Owner | Deliverable and dependency |
|---|---|---|---|
| C1 · task_5aa7249150ed | APPROVED | Antigravity Helium High | Source packs under assets_raw/vendor, editor project under assets_raw/ui, tools grouped under tools/art and tools/legacy. Path checks and desktop build passed. |
| C1-R · task_e55b634554da | IN_PROGRESS | Codex | Review passed. Publish the approved branch and verify remote HEAD. |
| Campaign | PENDING | Codex design, Antigravity Neon High | After publication, use the owner's four-region brief. Compare local 2a2c9da as a read-only reference for existing quest work. |
| Weapon motion | PENDING | Codex design, Antigravity Neon High | Follow campaign review. Verify hand placement, interaction, transitions and timing against the approved combat behavior. |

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
