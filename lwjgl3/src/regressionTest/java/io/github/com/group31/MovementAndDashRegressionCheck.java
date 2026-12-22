package io.github.com.group31;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.Box2D;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.viewport.FitViewport;
import io.github.com.group31.ai.AnimationState;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.Ai;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Animation2D.AnimationType;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Fsm;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Transform;
import io.github.com.group31.input.Command;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.input.UiControllerState;
import io.github.com.group31.input.UiEvent;
import io.github.com.group31.screen.MenuScreen;
import io.github.com.group31.system.AiSystem;
import io.github.com.group31.system.AttackSystem;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.FacingSystem;
import io.github.com.group31.system.FsmSystem;
import io.github.com.group31.system.PhysicMoveSystem;
import io.github.com.group31.system.PhysicSystem;
import io.github.com.group31.ui.model.GameViewModel;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Compact dependency-free regression check for M2 movement, alias/modal boundaries,
 * lifecycle resets, and fixed-step collision-safe rolls across refresh rates.
 */
public final class MovementAndDashRegressionCheck {
    private static final float DT_60 = 1f / 60f;
    private static final float WALK_SPEED = 4f;
    private static final float DASH_SPEED = 10f;
    private static final float DASH_DURATION = 0.25f;
    private static final float EXPECTED_DASH_DIST = DASH_SPEED * DASH_DURATION;
    private static final int[] ALL_RATES = {30, 60, 75, 90, 120, 144, 165};

    private static int checksRun = 0;

    public static void main(String[] args) {
        GdxNativesLoader.load();
        Box2D.init();

        testAliasesOppositesDuplicatesAndDiagonals();
        testShortcutsQuestInventoryPotionAndWeaponSwitch();
        testUiArrowNavigationAndReset();
        testModalContextSwitchesAndStaleAliases();
        testFocusLossPauseAndPortalReset();
        testFreeSpaceDashAcrossRatesAndOffsets();
        for (int hz : new int[]{30, 60, 120}) {
            testIdleMovingWallDashCooldownAndRecovery(1f / hz);
        }
        testAttackRootingDeathAndAiPreserved();

        System.out.println("MovementAndDashRegressionCheck: OK (" + checksRun + " checks passed)");
    }

    private static void testAliasesOppositesDuplicatesAndDiagonals() {
        try (Harness h = new Harness()) {
            // Arrow aliases + overlapping D/RIGHT + duplicate keyDown/stray keyUp
            h.keyDown(Input.Keys.D);
            h.keyDown(Input.Keys.D);
            h.keyDown(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Overlapping D+RIGHT and duplicate D stay (1,0)");
            h.keyUp(Input.Keys.D);
            h.keyUp(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Releasing D while RIGHT held keeps moving");
            h.keyUp(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Releasing last alias stops");

            // Opposites cancel and resume cleanly
            h.keyDown(Input.Keys.A);
            h.keyDown(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Opposite A+RIGHT cancel");
            h.keyUp(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), -1f, 0f, "Releasing RIGHT resumes A");
            h.keyUp(Input.Keys.A);
            h.step(DT_60);

            // Normalized diagonal walk speed
            h.keyDown(Input.Keys.UP);
            h.keyDown(Input.Keys.D);
            h.step(DT_60);
            h.step(DT_60);
            checkNear(h.body.getLinearVelocity().len(), WALK_SPEED, 0.05f, "Diagonal walk normalized");
            h.keyUp(Input.Keys.UP);
            h.keyUp(Input.Keys.D);
            h.step(DT_60);

            h.tap(Input.Keys.TAB, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 2, "Tab opens the map");
            h.tap(Input.Keys.I, DT_60);
            check(h.viewModel.getCurrentTab() == 0, "I selects inventory from the map");
            h.tap(Input.Keys.TAB, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 2, "Tab returns to the map");
            h.tap(Input.Keys.TAB, DT_60);
            check(!h.viewModel.isMenuOpen(), "Second Tab closes the map");

            // Simultaneous shortcuts open only one panel.
            h.keyDown(Input.Keys.I);
            h.keyDown(Input.Keys.TAB);
            h.step(DT_60);
            check(h.viewModel.isMenuOpen(), "Overlapping I+TAB opens menu once");
            h.keyUp(Input.Keys.I);
            h.step(DT_60);
            check(h.viewModel.isMenuOpen(), "Releasing I while TAB held keeps menu open");
            h.keyUp(Input.Keys.TAB);
            h.tap(Input.Keys.TAB, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 2, "Tab selects map from inventory");
            h.tap(Input.Keys.ESCAPE, DT_60);
            check(!h.viewModel.isMenuOpen(), "Escape closes the map");

            // Escape in gameplay still opens MenuScreen
            h.tap(Input.Keys.ESCAPE, DT_60);
            check(h.game.lastScreen == MenuScreen.class, "Escape routes to MenuScreen");
        }
    }

    private static void testShortcutsQuestInventoryPotionAndWeaponSwitch() {
        try (Harness h = new Harness()) {
            // Q opens Quest tab (1) directly while stopping held movement
            h.keyDown(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Moving right before Q shortcut");
            h.tap(Input.Keys.Q, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 1,
                "Q opens menu directly on Quest tab (1)");
            checkVec(h.move.getDirection(), 0f, 0f, "Q stops locomotion at modal boundary");

            // Pressing I while on Quest tab switches to Inventory tab (0) without closing
            h.tap(Input.Keys.I, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 0,
                "I switches open menu from Quest (1) to Inventory (0)");

            // Pressing Q again switches back to Quest (1), then Q closes menu
            h.tap(Input.Keys.Q, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 1,
                "Q switches open menu from Inventory (0) to Quest (1)");
            h.tap(Input.Keys.Q, DT_60);
            check(!h.viewModel.isMenuOpen(), "Pressing Q while on Quest tab closes menu");
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Stale D does not auto-resume after closing Quest menu");
            h.keyUp(Input.Keys.D);

            // I opens directly on Inventory (0), pressing I again closes menu
            h.tap(Input.Keys.I, DT_60);
            check(h.viewModel.isMenuOpen() && h.viewModel.getCurrentTab() == 0,
                "I opens menu directly on Inventory tab (0)");
            h.tap(Input.Keys.I, DT_60);
            check(!h.viewModel.isMenuOpen(), "Pressing I while on Inventory tab closes menu");

            // H drinks potion directly without prior inventory selection
            Life life = Life.MAPPER.get(h.player);
            Inventory inv = Inventory.MAPPER.get(h.player);
            life.setLife(10f);
            inv.addItem(Item.Type.POTION_HEALTH, 2);
            inv.addItem(Item.Type.HEART_CONTAINER, 1);
            h.tap(Input.Keys.H, DT_60);
            checkNear(life.getLife(), 14f, 0.01f, "H hotkey heals +4 HP with potion even when nothing selected");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == 1, "H hotkey consumes 1 potion");

            // Selecting Heart Container and using via UI USE button increases max HP +4 and full heals
            h.viewModel.setSelectedItemType(Item.Type.HEART_CONTAINER);
            h.viewModel.useInventoryItem();
            h.step(DT_60);
            checkNear(life.getMaxLife(), 24f, 0.01f, "UI USE Heart Container increases Max HP by +4");
            checkNear(life.getLife(), 24f, 0.01f, "UI USE Heart Container restores full HP");
            check(inv.getItemCount(Item.Type.HEART_CONTAINER) == 0, "UI USE consumes Heart Container");

            // V switches unlocked weapons and syncs viewModel weapon name
            CombatState cs = CombatState.MAPPER.get(h.player);
            cs.unlockWeapon(Weapon.RUSTY_SWORD);
            cs.unlockWeapon(Weapon.BOW);
            check(cs.getCurrentWeapon() == Weapon.FIST, "Starts equipped with FIST");
            h.tap(Input.Keys.V, DT_60);
            check(cs.getCurrentWeapon() == Weapon.RUSTY_SWORD
                && Weapon.RUSTY_SWORD.displayName.equals(h.viewModel.getCurrentWeaponName()),
                "V switches to RUSTY_SWORD and syncs HUD");
            h.tap(Input.Keys.V, DT_60);
            check(cs.getCurrentWeapon() == Weapon.BOW
                && Weapon.BOW.displayName.equals(h.viewModel.getCurrentWeaponName()),
                "V switches to BOW and syncs HUD");
        }
    }

    private static void testUiArrowNavigationAndReset() {
        Graphics prevGraphics = Gdx.graphics;
        GL20 prevGl = Gdx.gl;
        Batch noopBatch = noopProxy(Batch.class);
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(
            Graphics.class.getClassLoader(),
            new Class<?>[]{Graphics.class},
            (p, m, a) -> {
                String n = m.getName();
                if ("getWidth".equals(n) || "getBackBufferWidth".equals(n)) return 800;
                if ("getHeight".equals(n) || "getBackBufferHeight".equals(n)) return 450;
                return defaultReturn(m.getReturnType());
            }
        );
        Gdx.gl = noopProxy(GL20.class);
        try {
            Stage stage = new Stage(new FitViewport(800f, 450f), noopBatch);
            List<Command> received = new ArrayList<>();
            stage.addListener((EventListener) event -> {
                if (event instanceof UiEvent uiEvent) {
                    received.add(uiEvent.getCommand());
                    return true;
                }
                return false;
            });

            KeyboardController kc = new KeyboardController(UiControllerState.class, null, stage);
            kc.keyDown(Input.Keys.DOWN);
            kc.keyDown(Input.Keys.S); // same-context alias overlap must not double-fire
            kc.keyUp(Input.Keys.DOWN);
            kc.keyUp(Input.Keys.S);
            for (int k : new int[]{Input.Keys.UP, Input.Keys.LEFT, Input.Keys.RIGHT}) {
                kc.keyDown(k);
                kc.keyUp(k);
            }
            kc.keyDown(Input.Keys.SPACE);
            kc.reset();
            kc.keyDown(Input.Keys.SPACE);

            check(received.equals(List.of(
                Command.DOWN, Command.UP, Command.LEFT, Command.RIGHT, Command.SELECT, Command.SELECT
            )), "UI arrow navigation deduplicates aliases and recovers SPACE after reset");
        } finally {
            Gdx.graphics = prevGraphics;
            Gdx.gl = prevGl;
        }
    }

    private static void testModalContextSwitchesAndStaleAliases() {
        try (Harness h = new Harness()) {
            // Repro 1 (R2): hold D, open inventory with I, tap RIGHT while D still held -> tab advances
            h.keyDown(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Walking right before inventory");
            h.tap(Input.Keys.I, DT_60);
            check(h.viewModel.isMenuOpen(), "Inventory opened");
            checkVec(h.move.getDirection(), 0f, 0f, "Inventory stopped locomotion");

            h.tap(Input.Keys.RIGHT, DT_60);
            check(h.viewModel.getCurrentTab() == 1, "Fresh RIGHT advances tab while stale D still held");

            // Same-context overlap in inventory (release D first, then hold D + tap RIGHT) does not double-advance
            h.keyUp(Input.Keys.D);
            h.keyDown(Input.Keys.D);
            h.keyDown(Input.Keys.RIGHT);
            h.step(DT_60);
            check(h.viewModel.getCurrentTab() == 2, "Same-context D+RIGHT advances tab once");
            h.keyUp(Input.Keys.D);
            h.keyUp(Input.Keys.RIGHT);
            h.tap(Input.Keys.ESCAPE, DT_60);
            check(!h.viewModel.isMenuOpen(), "Escape closes inventory");
            checkVec(h.move.getDirection(), 0f, 0f, "No leaked direction after closing inventory");

            // Repro 2 (R2): hold D through open and close I -> no auto-resume; press RIGHT -> moves;
            // release stale D while RIGHT remains down -> stays moving; release RIGHT -> stops
            h.keyDown(Input.Keys.D);
            h.tap(Input.Keys.I, DT_60);
            check(h.viewModel.isMenuOpen(), "Inventory opened while D held");
            h.tap(Input.Keys.I, DT_60);
            check(!h.viewModel.isMenuOpen(), "Inventory closed while D still held");
            h.keyDown(Input.Keys.D); // duplicate keyDown for stale D must not auto-resume
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Stale D does not auto-resume after closing inventory");

            h.keyDown(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Fresh RIGHT works immediately while stale D still held");
            h.keyUp(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Releasing stale D does not cancel fresh RIGHT");
            h.keyUp(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Releasing fresh RIGHT stops cleanly");

            // NPC dialogue boundary: hold D across open & close dialogue, then fresh RIGHT + stale D release
            Entity npc = h.addNpc(h.body.getPosition().x + 0.5f, h.body.getPosition().y, "Elder", "Hello");
            h.keyDown(Input.Keys.D);
            h.step(DT_60);
            h.tap(Input.Keys.E, DT_60);
            check(h.viewModel.getActiveDialogue() != null, "Dialogue started");
            checkVec(h.move.getDirection(), 0f, 0f, "Dialogue stops locomotion");
            h.viewModel.setDialogueTyping(false);
            h.tap(Input.Keys.E, DT_60);
            check(h.viewModel.getActiveDialogue() == null, "Dialogue closed");
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Stale D does not auto-resume after dialogue");
            h.keyDown(Input.Keys.RIGHT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Fresh RIGHT works immediately after dialogue");
            h.keyUp(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Stale D release does not cancel fresh RIGHT after dialogue");
            h.keyUp(Input.Keys.RIGHT);
            h.step(DT_60);

            // External NPC removal clears stale dialogue cleanly
            h.tap(Input.Keys.E, DT_60);
            check(h.viewModel.getActiveDialogue() != null, "Dialogue reopened");
            h.engine.removeEntity(npc);
            h.step(DT_60);
            check(h.viewModel.getActiveDialogue() == null, "Removed NPC clears stale dialogue");
            h.keyDown(Input.Keys.A);
            h.step(DT_60);
            checkVec(h.move.getDirection(), -1f, 0f, "Locomotion works after stale NPC removal");
            h.keyUp(Input.Keys.A);
        }
    }

    private static void testFocusLossPauseAndPortalReset() {
        try (Harness h = new Harness()) {
            h.keyDown(Input.Keys.D);
            h.keyDown(Input.Keys.SHIFT_LEFT);
            h.step(DT_60);
            h.step(DT_60);
            check(h.move.isDashing(), "Dashing before pause");

            h.keyboard.reset();
            h.controllerSystem.clearHeldInputs();
            check(!h.move.isDashing() && h.move.getDashCooldown() > 0f, "Pause stops active dash and keeps cooldown");
            checkVec(h.move.getDirection(), 0f, 0f, "Pause zeroes move direction");
            checkVec(h.body.getLinearVelocity(), 0f, 0f, "Pause zeroes velocity");

            h.keyUp(Input.Keys.D);
            h.keyUp(Input.Keys.SHIFT_LEFT);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 0f, 0f, "Stray release after pause does not drift");
            h.keyDown(Input.Keys.D);
            h.step(DT_60);
            checkVec(h.move.getDirection(), 1f, 0f, "Fresh movement works after pause");

            // Portal / screen re-entry reset clears NPC, cooldown, and held input
            h.addNpc(h.body.getPosition().x + 0.3f, h.body.getPosition().y, "Guard", "Hi");
            h.tap(Input.Keys.E, DT_60);
            h.keyboard.setActiveState(GameControllerState.class);
            h.controllerSystem.resetState();
            h.viewModel.closeMenu();
            h.viewModel.hideDialogue();
            check(h.move.getDashCooldown() == 0f && h.viewModel.getActiveDialogue() == null, "Reset clears cooldown and dialogue");
            checkVec(h.move.getDirection(), 0f, 0f, "Reset clears direction");
        }
    }

    private static void testFreeSpaceDashAcrossRatesAndOffsets() {
        for (int hz : ALL_RATES) {
            float dt = 1f / hz;
            int simSteps = Math.max(1, Math.round(0.5f * hz));
            for (int offset = 0; offset < 10; offset++) {
                World world = new World(Vector2.Zero, true);
                try {
                    world.setAutoClearForces(false);
                    Engine engine = new Engine();
                    engine.addSystem(new PhysicMoveSystem());
                    engine.addSystem(new PhysicSystem(world, DT_60));

                    BodyDef bDef = new BodyDef();
                    bDef.type = BodyDef.BodyType.DynamicBody;
                    Body body = world.createBody(bDef);
                    Move move = new Move(WALK_SPEED);
                    engine.addEntity(new Entity()
                        .add(move)
                        .add(new Physic(body, new Vector2()))
                        .add(new Transform(new Vector2(), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f)));

                    for (int i = 0; i < offset; i++) engine.update(dt);
                    check(move.startDash(1f, 0f, DASH_SPEED, DASH_DURATION, 1.0f), "Start dash at " + hz + "Hz offset " + offset);
                    for (int i = 0; i < simSteps; i++) engine.update(dt);

                    checkNear(body.getPosition().x, EXPECTED_DASH_DIST, 0.005f,
                        "Free-space dash 2.5u at " + hz + "Hz offset " + offset);
                    check(!move.isDashing(), "Dash completed at " + hz + "Hz offset " + offset);
                } finally {
                    world.dispose();
                }
            }
        }
    }

    private static void testIdleMovingWallDashCooldownAndRecovery(float dt) {
        // 1. Idle dash + ROLL animation + 1s cooldown rejection + second dash
        try (Harness h = new Harness()) {
            h.facing.setDirection(FacingDirection.RIGHT);
            float startX = h.body.getPosition().x;
            h.tap(Input.Keys.SHIFT_LEFT, dt);

            boolean sawRoll = false;
            int halfSecFrames = Math.round(0.5f / dt);
            for (int i = 0; i < halfSecFrames; i++) {
                h.step(dt);
                if (h.fsm.getAnimationFsm().getCurrentState() == AnimationState.ROLL) {
                    sawRoll = true;
                    check(h.anim.getType() == AnimationType.ROLL && h.anim.getPlayMode() == Animation.PlayMode.NORMAL,
                        "ROLL animation plays NORMAL at dt=" + dt);
                }
                check(!h.move.isRooted(), "Roll never sets Move.isRooted at dt=" + dt);
            }
            check(sawRoll, "Entered ROLL state at dt=" + dt);
            checkNear(h.body.getPosition().x - startX, EXPECTED_DASH_DIST, 0.005f, "Idle dash exact 2.5u at dt=" + dt);
            check(h.fsm.getAnimationFsm().getCurrentState() == AnimationState.IDLE
                && h.anim.getPlayMode() == Animation.PlayMode.LOOP, "Returned to IDLE LOOP at dt=" + dt);

            // Second Shift during cooldown rejected
            float afterFirstX = h.body.getPosition().x;
            h.tap(Input.Keys.SHIFT_LEFT, dt);
            h.step(dt);
            check(!h.move.isDashing() && Math.abs(h.body.getPosition().x - afterFirstX) < 0.005f,
                "Cooldown blocks second roll at dt=" + dt);

            // After 1.0s cooldown completes, second roll succeeds
            int restFrames = Math.round(0.6f / dt);
            for (int i = 0; i < restFrames; i++) h.step(dt);
            check(h.move.canDash(), "Ready after 1s cooldown at dt=" + dt);
            h.tap(Input.Keys.SHIFT_LEFT, dt);
            for (int i = 0; i < halfSecFrames; i++) h.step(dt);
            checkNear(h.body.getPosition().x - afterFirstX, EXPECTED_DASH_DIST, 0.005f, "Second roll travels 2.5u at dt=" + dt);
        }

        // 2. Moving diagonal dash & recovery to WALK/IDLE
        try (Harness h = new Harness()) {
            h.keyDown(Input.Keys.W);
            h.keyDown(Input.Keys.D);
            h.tap(Input.Keys.SHIFT_LEFT, dt);
            float startX = h.body.getPosition().x;
            float startY = h.body.getPosition().y;
            int dashFrames = Math.round(DASH_DURATION / dt);
            for (int i = 0; i < dashFrames + 1; i++) h.step(dt);
            float moved = Vector2.dst(startX, startY, h.body.getPosition().x, h.body.getPosition().y);
            check(moved >= EXPECTED_DASH_DIST - 0.05f && moved <= EXPECTED_DASH_DIST + WALK_SPEED * (dt + DT_60) + 0.05f,
                "Diagonal moving dash normalized at dt=" + dt + ", got=" + moved);
            check(!h.move.isDashing() && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.WALK,
                "Moving dash recovers directly to WALK at dt=" + dt);
            h.step(dt);
            h.step(dt);
            checkNear(h.body.getLinearVelocity().len(), WALK_SPEED, 0.05f, "Walk speed resumed at dt=" + dt);
            h.keyUp(Input.Keys.W);
            h.keyUp(Input.Keys.D);
            h.step(dt);
            h.step(dt);
            check(h.fsm.getAnimationFsm().getCurrentState() == AnimationState.IDLE, "Stop returns to IDLE at dt=" + dt);
        }

        // 3. Solid wall collision safety & recovery
        try (Harness h = new Harness()) {
            h.addWall(1.5f, 0f, 0.5f, 2f); // solid wall face at x = 1.0
            h.facing.setDirection(FacingDirection.RIGHT);
            h.tap(Input.Keys.SHIFT_LEFT, dt);
            int steps = Math.round(0.4f / dt);
            for (int i = 0; i < steps; i++) {
                h.step(dt);
                check(h.body.getPosition().x < 1.0f, "Solid wall never bypassed at dt=" + dt);
            }
            check(!h.move.isDashing() && !h.move.isRooted()
                && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.IDLE, "Blocked dash recovers cleanly at dt=" + dt);
            float blockedX = h.body.getPosition().x;
            h.keyDown(Input.Keys.A);
            for (int i = 0; i < Math.max(4, Math.round(0.15f / dt)); i++) h.step(dt);
            check(h.body.getPosition().x < blockedX - 0.1f, "Walk away works after blocked dash at dt=" + dt);
        }
    }

    private static void testAttackRootingDeathAndAiPreserved() {
        try (Harness h = new Harness()) {
            h.facing.setDirection(FacingDirection.RIGHT);
            h.tap(Input.Keys.SHIFT_LEFT, DT_60);
            for (int i = 0; i < 16; i++) h.step(DT_60);

            // Attack roots player; Shift during attack blocked without breaking root
            h.tap(Input.Keys.SPACE, DT_60);
            h.step(DT_60);
            check(h.move.isRooted() && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.ATTACK,
                "Attack roots player and enters ATTACK");
            h.move.resetDash();
            h.tap(Input.Keys.SHIFT_LEFT, DT_60);
            check(!h.move.isDashing() && h.move.isRooted(), "Cannot dash during attack and root stays intact");
            for (int i = 0; i < 15; i++) h.step(DT_60);
            check(!h.move.isRooted() && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.IDLE,
                "Attack completion unroots to IDLE");

            // Death cancels active dash and roots permanently
            h.move.resetDash();
            h.tap(Input.Keys.SHIFT_LEFT, DT_60);
            h.step(DT_60);
            check(h.move.isDashing(), "Dashing before death");
            h.player.add(new Dead());
            h.step(DT_60);
            check(!h.move.isDashing() && h.move.isRooted()
                && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.DEAD, "Death cancels dash and enters DEAD");
            checkVec(h.body.getLinearVelocity(), 0f, 0f, "Dead velocity is zero");

            // AI mob chases player normally through PhysicMoveSystem + PhysicSystem
            Entity mob = h.addMob(h.body.getPosition().x + 2.0f, h.body.getPosition().y);
            Body mobBody = Physic.MAPPER.get(mob).getBody();
            float mobStartX = mobBody.getPosition().x;
            for (int i = 0; i < 10; i++) h.step(DT_60);
            check(mobBody.getPosition().x < mobStartX - 0.1f, "AI mob chases player normally");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T noopProxy(Class<T> iface) {
        return (T) Proxy.newProxyInstance(
            iface.getClassLoader(),
            new Class<?>[]{iface},
            (p, m, a) -> defaultReturn(m.getReturnType())
        );
    }

    private static Object defaultReturn(Class<?> rt) {
        if (rt == boolean.class) return false;
        if (rt == float.class) return 0f;
        if (rt == int.class) return 0;
        return null;
    }

    private static void check(boolean condition, String message) {
        checksRun++;
        if (!condition) throw new AssertionError("FAILED: " + message);
    }

    private static void checkNear(float actual, float expected, float eps, String message) {
        check(Math.abs(actual - expected) <= eps, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void checkVec(Vector2 actual, float ex, float ey, String message) {
        check(Math.abs(actual.x - ex) <= 0.01f && Math.abs(actual.y - ey) <= 0.01f,
            message + " (expected=(" + ex + "," + ey + "), actual=" + actual + ")");
    }

    private static final class StubGame extends GdxGame {
        private final AudioService audio = new AudioService(null) {
            @Override
            public void playSound(SoundAsset soundAsset) {
            }
        };
        Class<? extends Screen> lastScreen;

        @Override
        public AudioService getAudioService() {
            return audio;
        }

        @Override
        public void setScreen(Class<? extends Screen> screenClass) {
            this.lastScreen = screenClass;
        }
    }

    private static final class Harness implements AutoCloseable {
        final StubGame game = new StubGame();
        final GameViewModel viewModel = new GameViewModel(game);
        final World world = new World(Vector2.Zero, true);
        final Engine engine = new Engine();
        final KeyboardController keyboard;
        final ControllerSystem controllerSystem;
        final Entity player;
        final Move move;
        final Facing facing;
        final Fsm fsm;
        final Animation2D anim;
        final Body body;

        Harness() {
            world.setAutoClearForces(false);
            this.keyboard = new KeyboardController(GameControllerState.class, engine, null);
            this.controllerSystem = new ControllerSystem(game, game.getAudioService(), viewModel, world, null, keyboard);

            engine.addSystem(new AiSystem());
            engine.addSystem(new PhysicMoveSystem());
            engine.addSystem(new PhysicSystem(world, DT_60));
            engine.addSystem(new FacingSystem());
            engine.addSystem(new AttackSystem(world, game.getAudioService()));
            engine.addSystem(new FsmSystem());
            engine.addSystem(controllerSystem);

            this.player = engine.createEntity();
            this.move = new Move(WALK_SPEED);
            this.facing = new Facing(FacingDirection.DOWN);
            this.fsm = new Fsm(player);
            this.anim = new Animation2D(AtlasAsset.OBJECTS, "player", AnimationType.IDLE, Animation.PlayMode.LOOP, 2f);
            this.body = createBody(player, 0f, 0f, 0.25f, true);

            player.add(new Player()).add(new Controller()).add(move).add(facing).add(fsm).add(anim)
                .add(new Attack(10f, 0.2f, SoundAsset.SWING))
                .add(new Life(20, 0f))
                .add(new Inventory())
                .add(new CombatState())
                .add(new Transform(new Vector2(), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(player);
        }

        Body createBody(Entity owner, float x, float y, float halfSize, boolean attackSensors) {
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.DynamicBody;
            bDef.position.set(x, y);
            bDef.fixedRotation = true;
            Body b = world.createBody(bDef);
            b.setUserData(owner);

            PolygonShape box = new PolygonShape();
            box.setAsBox(halfSize, halfSize);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = box;
            b.createFixture(fDef);
            box.dispose();

            if (attackSensors) {
                for (FacingDirection dir : FacingDirection.values()) {
                    PolygonShape sensor = new PolygonShape();
                    sensor.setAsBox(0.5f, 0.5f);
                    FixtureDef sDef = new FixtureDef();
                    sDef.shape = sensor;
                    sDef.isSensor = true;
                    Fixture f = b.createFixture(sDef);
                    f.setUserData("attack_sensor_" + dir.getAtlasKey());
                    sensor.dispose();
                }
            }
            return b;
        }

        void addWall(float cx, float cy, float hw, float hh) {
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(cx, cy);
            Body wall = world.createBody(bDef);
            wall.setUserData("environment");
            PolygonShape box = new PolygonShape();
            box.setAsBox(hw, hh);
            wall.createFixture(box, 0f);
            box.dispose();
        }

        Entity addNpc(float x, float y, String name, String... lines) {
            Entity npc = engine.createEntity();
            npc.add(new Npc(name, lines))
                .add(new Transform(new Vector2(x, y), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            engine.addEntity(npc);
            return npc;
        }

        Entity addMob(float x, float y) {
            Entity mob = engine.createEntity();
            Body mobBody = createBody(mob, x, y, 0.25f, false);
            mob.add(new Move(2f)).add(new Life(10, 0f)).add(new Ai(5f, 0.5f))
                .add(new Facing(FacingDirection.LEFT)).add(new Fsm(mob))
                .add(new Animation2D(AtlasAsset.OBJECTS, "slime", AnimationType.IDLE, Animation.PlayMode.LOOP, 1f))
                .add(new Transform(new Vector2(x, y), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(mobBody, new Vector2(mobBody.getPosition())));
            engine.addEntity(mob);
            return mob;
        }

        void keyDown(int keycode) { keyboard.keyDown(keycode); }
        void keyUp(int keycode) { keyboard.keyUp(keycode); }
        void tap(int keycode, float dt) { keyDown(keycode); keyUp(keycode); step(dt); }
        void step(float dt) { engine.update(dt); }

        @Override
        public void close() {
            engine.removeAllEntities();
            world.dispose();
        }
    }
}
