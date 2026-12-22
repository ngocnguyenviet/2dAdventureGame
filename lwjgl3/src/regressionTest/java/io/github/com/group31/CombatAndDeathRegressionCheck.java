package io.github.com.group31;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.Box2D;
import com.badlogic.gdx.physics.box2d.ChainShape;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.Contact;
import com.badlogic.gdx.physics.box2d.ContactImpulse;
import com.badlogic.gdx.physics.box2d.ContactListener;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.Manifold;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.utils.GdxNativesLoader;
import io.github.com.group31.ai.AnimationState;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Animation2D.AnimationType;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.BombComponent;
import io.github.com.group31.component.Chest;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Door;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Fsm;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Projectile;
import io.github.com.group31.component.Respawnable;
import io.github.com.group31.component.ScarecrowComponent;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.system.AttackSystem;
import io.github.com.group31.system.BombSystem;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.DamagedSystem;
import io.github.com.group31.system.DeadSystem;
import io.github.com.group31.system.DoorSystem;
import io.github.com.group31.system.FacingSystem;
import io.github.com.group31.system.FsmSystem;
import io.github.com.group31.system.ItemSystem;
import io.github.com.group31.system.LifeSystem;
import io.github.com.group31.system.PhysicMoveSystem;
import io.github.com.group31.system.PhysicSystem;
import io.github.com.group31.system.ProjectileSystem;
import io.github.com.group31.system.TriggerSystem;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameViewModel;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Dependency-free regression checks for M4 combat hit and death resolution:
 * ranged/melee separation, mid-action weapon switch, multi-fixture/multi-target melee,
 * AI & player damage, both Box2D contact orders, sensors/walls/expiry/multi-contact,
 * green_tower terminal ruins, GiantBlueSamurai immunity & 6-gate removal, XP & quest once.
 */
public final class CombatAndDeathRegressionCheck {
    private static final float DT_60 = 1f / 60f;
    private static final float DT_30 = 1f / 30f;

    private static int checksRun = 0;

    public static void main(String[] args) {
        GdxNativesLoader.load();
        Box2D.init();

        Application prevApp = Gdx.app;
        Gdx.app = (Application) Proxy.newProxyInstance(
            Application.class.getClassLoader(),
            new Class<?>[]{Application.class},
            (p, m, a) -> {
                Class<?> rt = m.getReturnType();
                if (rt == boolean.class) return false;
                if (rt == int.class) return 0;
                if (rt == long.class) return 0L;
                return null;
            }
        );
        try {
            testMeleeMultiFixtureSimultaneousSensorsDeadAndRepeat();
            testAiMeleeAndAttackerDeathMidSwing();
            testRangedNoDelayedMeleeLocksAndMidActionSwitch();
            testWeaponPoses();
            testShootingBesideWall();
            testRangedCloseFarDirectionAndWandAutoAim();
            testProjectileBothContactOrdersSensorsWallsExpiryAndMultiContact();
            testGreenTowerStabilityBossImmunityGatesXpAndPlayerDeath();
            testNamPhongScarecrowBossDropSnowSpriteRespawnDoorsChestsAndBombs();
        } finally {
            Gdx.app = prevApp;
        }

        System.out.println("CombatAndDeathRegressionCheck: OK (" + checksRun + " checks passed)");
    }

    private static void testMeleeMultiFixtureSimultaneousSensorsDeadAndRepeat() {
        try (Harness h = new Harness()) {
            h.facing.setDirection(FacingDirection.RIGHT);

            // Target 1: overlapping 2 solid fixtures + 4 attack sensors + 1 extra sensor
            Entity multiFixtureTarget = h.addEnemy(0.8f, 0f, 350, 0f, 1f, 0.3f, true, true, 10f, 9);
            // Target 2: second valid target inside same right attack AABB
            Entity secondTarget = h.addEnemy(0.9f, 0.3f, 250, 0f, 1f, 0.3f, true, false, 10f, 9);
            // Target 3: hurtbox outside right attack AABB (x=2.2), ONLY its huge left sensor overlaps player's AABB
            Entity sensorOnlyTarget = h.addEnemy(2.2f, 0f, 200, 0f, 1f, 0.3f, false, false, 10f, 9);
            addCustomSensor(Physic.MAPPER.get(sensorOnlyTarget).getBody(), -1.0f, 0.5f, 1.0f, 0.5f, "attack_sensor_left");
            // Target 4: already dead target inside AABB
            Entity deadTarget = h.addEnemy(0.7f, -0.2f, 50, 0f, 1f, 0.3f, false, false, 10f, 9);
            deadTarget.add(new Dead());

            float playerHpBefore = Life.MAPPER.get(h.player).getLife();
            h.soundsPlayed.clear();

            // Swing 1 (player melee damage = 100, delay = 0.2s per objects.tsx)
            h.tap(Input.Keys.SPACE, DT_60);
            h.step(DT_60);
            check(h.soundsPlayed.contains(SoundAsset.SWING), "Melee swing plays SWING SFX once");
            check(h.move.isRooted(), "Melee swing roots player");
            check(h.fsm.getAnimationFsm().getCurrentState() == AnimationState.ATTACK, "Melee enters ATTACK state");

            h.stepFrames(13, DT_60);
            check(!h.move.isRooted(), "Melee completion unroots player");
            checkNear(Life.MAPPER.get(multiFixtureTarget).getLife(), 250f, 0.01f,
                "Multi-fixture target takes exact 100 damage once per swing (not 2x or 6x)");
            checkNear(Life.MAPPER.get(secondTarget).getLife(), 150f, 0.01f,
                "Simultaneous second target takes exact 100 damage once per swing");
            checkNear(Life.MAPPER.get(sensorOnlyTarget).getLife(), 200f, 0.01f,
                "Target overlapped only by attack sensor takes 0 damage");
            checkNear(Life.MAPPER.get(deadTarget).getLife(), 50f, 0.01f,
                "Already-dead target ignored by melee");
            checkNear(Life.MAPPER.get(h.player).getLife(), playerHpBefore, 0.01f,
                "Attacker never damages self");

            // Repeat swing 2 hits surviving targets again for another exact 100 damage
            h.soundsPlayed.clear();
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(15, DT_60);
            check(h.soundsPlayed.size() == 1 && h.soundsPlayed.get(0) == SoundAsset.SWING,
                "Repeat swing plays SWING SFX once");
            checkNear(Life.MAPPER.get(multiFixtureTarget).getLife(), 150f, 0.01f,
                "Repeat melee hits multi-fixture target for exact 100 again");
            checkNear(Life.MAPPER.get(secondTarget).getLife(), 50f, 0.01f,
                "Repeat melee hits second target for exact 100 again");
        }
    }

    private static void testAiMeleeAndAttackerDeathMidSwing() {
        try (Harness h = new Harness()) {
            // Slime (damage=1, delay=0.3) attacks player hurtbox once despite player's 4 attack sensors
            Entity slime = h.addEnemy(0.8f, 0f, 20, 0f, 1f, 0.3f, true, false, 10f, 9);
            Facing.MAPPER.get(slime).setDirection(FacingDirection.LEFT);
            Attack slimeAttack = Attack.MAPPER.get(slime);
            Life playerLife = Life.MAPPER.get(h.player);
            playerLife.setLife(20f);

            slimeAttack.startAttack();
            h.stepFrames(22, DT_60);
            checkNear(playerLife.getLife(), 19f, 0.01f,
                "Enemy melee hits player hurtbox once for exact configured damage (1.0)");

            // Boss-like enemy (damage=0.3, delay=0.45) attacks player hurtbox once
            Entity boss = h.addEnemy(-0.8f, 0f, 800, 0f, 0.3f, 0.45f, true, false, 10f, 16);
            Facing.MAPPER.get(boss).setDirection(FacingDirection.RIGHT);
            Attack.MAPPER.get(boss).startAttack();
            h.stepFrames(30, DT_60);
            checkNear(playerLife.getLife(), 18.7f, 0.01f,
                "Boss melee hits player once for exact configured damage (0.3)");

            // If attacker dies mid-swing, pending melee hit is cancelled and dead attacker is NOT unrooted
            Entity dyingMob = h.addEnemy(0.75f, 0f, 20, 0f, 5f, 0.3f, true, false, 10f, 9);
            Facing.MAPPER.get(dyingMob).setDirection(FacingDirection.LEFT);
            Attack.MAPPER.get(dyingMob).startAttack();
            h.stepFrames(3, DT_60);
            dyingMob.add(new Dead());
            h.stepFrames(25, DT_60);
            checkNear(playerLife.getLife(), 18.7f, 0.01f,
                "Attacker killed mid-swing never resolves melee damage after death");
            check(Move.MAPPER.get(dyingMob).isRooted(),
                "Dead attacker stays rooted when mid-swing attack is cancelled");
        }
    }

    private static void testRangedNoDelayedMeleeLocksAndMidActionSwitch() {
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.unlockWeapon(Weapon.MAGIC_WAND);
            h.combatState.unlockWeapon(Weapon.SWORD);
            h.facing.setDirection(FacingDirection.RIGHT);

            // Enemy right inside player's melee attack AABB (close range!)
            Entity closeEnemy = h.addEnemy(0.8f, 0f, 200, 0f, 1f, 0.3f, true, false, 10f, 9);
            int bodiesBefore = h.world.getBodyCount();

            // Equip BOW (index 1) and fire at close range
            h.combatState.setCurrentIndex(1);
            check(h.combatState.getCurrentWeapon() == Weapon.BOW, "Equipped BOW");
            h.soundsPlayed.clear();

            h.tap(Input.Keys.SPACE, DT_60);
            Attack playerAttack = Attack.MAPPER.get(h.player);
            check(playerAttack.isAttacking() && playerAttack.isRangedAttack() && !playerAttack.isMeleeAttack(),
                "BOW shot starts RANGED cooldown without melee mode");

            // Next frame: projectile hits close enemy, player enters ATTACK & rooted, NO SWING SFX
            h.step(DT_60);
            check(h.soundsPlayed.isEmpty(), "Ranged shot never plays melee SWING SFX");
            check(h.move.isRooted(), "Ranged shot preserves movement root lock during cooldown");
            check(h.fsm.getAnimationFsm().getCurrentState() == AnimationState.ATTACK,
                "Ranged shot preserves ATTACK animation");

            // Cooldown blocks second shot and dash during the 0.2s window
            h.tap(Input.Keys.SPACE, DT_60);
            h.tap(Input.Keys.SHIFT_LEFT, DT_60);
            check(!h.move.isDashing(), "Cannot dash during ranged cooldown");
            h.stepFrames(2, DT_60); // still within 0.2s (12-frame) cooldown; arrow reaches closeEnemy at x=0.55
            check(h.countProjectiles() == 0, "Close-range arrow resolved and removed; second shot blocked by cooldown");

            // Switch weapon mid-action to SWORD (melee!) before the 0.2s timer expires
            h.combatState.setCurrentIndex(3);
            check(h.combatState.getCurrentWeapon() == Weapon.SWORD, "Switched to SWORD mid-ranged-action");

            // Let full 0.2s+ timer finish
            h.stepFrames(20, DT_60);
            check(!h.move.isRooted() && h.fsm.getAnimationFsm().getCurrentState() == AnimationState.IDLE,
                "Ranged cooldown ends cleanly and returns to IDLE");
            checkNear(Life.MAPPER.get(closeEnemy).getLife(), 200f - Weapon.BOW.damage, 0.01f,
                "Close-range BOW shot deals ONLY 1.5 damage (no delayed 100-damage melee hit even after switching to SWORD)");
            check(h.soundsPlayed.isEmpty(), "Mid-action switch to SWORD still never plays SWING SFX for ranged shot");
            check(h.world.getBodyCount() == bodiesBefore, "No projectile Box2D body leak after close BOW hit");

            // Now fire MAGIC_WAND (index 2) and switch to FIST (index 0) mid-action
            h.combatState.setCurrentIndex(2);
            h.tap(Input.Keys.SPACE, DT_60);
            h.step(DT_60);
            h.combatState.setCurrentIndex(0); // FIST mid-action
            h.stepFrames(20, DT_60);
            checkNear(Life.MAPPER.get(closeEnemy).getLife(), 200f - Weapon.BOW.damage - Weapon.MAGIC_WAND.damage, 0.01f,
                "Close-range MAGIC_WAND shot deals ONLY 2.5 damage (no delayed melee hit after switching to FIST)");
            check(h.soundsPlayed.isEmpty(), "MAGIC_WAND shot never plays melee SWING SFX");

            // Next SPACE with SWORD executes a real 100-damage melee swing
            h.combatState.setCurrentIndex(3);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(16, DT_60);
            check(h.soundsPlayed.size() == 1 && h.soundsPlayed.get(0) == SoundAsset.SWING,
                "Subsequent SWORD swing works normally and plays SWING SFX");
            checkNear(Life.MAPPER.get(closeEnemy).getLife(),
                200f - Weapon.BOW.damage - Weapon.MAGIC_WAND.damage - 100f, 0.01f,
                "Subsequent SWORD swing deals exact configured 100 melee damage");
        }
    }

    private static void testWeaponPoses() {
        for (int hz : new int[]{30, 60, 120}) {
            float dt = 1f / hz;
            for (FacingDirection dir : FacingDirection.values()) {
                for (Weapon weapon : new Weapon[]{Weapon.SWORD, Weapon.RUSTY_SWORD, Weapon.BOW, Weapon.MAGIC_WAND}) {
                    CombatState state = new CombatState();
                    Attack attack = new Attack(100f, .2f, null);
                    var pose = state.pose;
                    pose.update(state, attack, dir, false, false, dt);
                    state.unlockWeapon(weapon);
                    pose.update(state, attack, dir, false, false, dt);
                    check(pose.pickup == weapon && state.getCurrentWeapon() == Weapon.FIST,
                        "Pickup previews the item without equipping it");
                    state.nextWeapon();
                    pose.update(state, attack, dir, false, false, dt);
                    check(pose.scale > 0f && pose.scale < 1f, "Draw starts at a partial scale");
                    if (weapon.isMelee()) attack.startMeleeAttack();
                    else attack.startRangedAttack();
                    for (int i = 1; i <= hz / 5; i++) {
                        attack.decAttackTimer(dt);
                        pose.update(state, attack, dir, false, false, dt);
                        if (i == 1 && weapon.isRanged()) check(pose.flash > .8f, "Release is immediate");
                        check(Float.isFinite(pose.angle) && Math.abs(pose.x) < .7f && Math.abs(pose.y) < .8f,
                            "Grip stays within the player frame");
                    }
                    attack.finishAttack();
                    if (weapon.isMelee()) {
                        float angle = switch (dir) {
                            case RIGHT -> 0f;
                            case LEFT -> 180f;
                            case UP -> 90f;
                            case DOWN -> -90f;
                        };
                        checkNear(pose.angle, angle, .01f, "Blade crosses target at impact");
                        checkNear(pose.flash, 1f, .01f, "Arc peaks at impact");
                    }
                    for (int i = 0; i < hz / 5; i++) pose.update(state, attack, dir, false, false, dt);
                    check(pose.flash == 0f && pose.scale == 1f && pose.pickup == null, "Attack settles");
                    state.nextWeapon();
                    pose.update(state, attack, dir, false, false, dt);
                    check(pose.holstered == weapon && pose.scale < 1f, "Switch to fists stows the weapon");
                    attack.startMeleeAttack();
                    pose.update(state, attack, dir, false, true, dt);
                    check(pose.scale == 0f && pose.flash == 0f, "Roll or death hides the weapon");
                    attack.cancelAttack();
                    pose.update(state, attack, dir, true, false, dt);
                    check(pose.scale < 1f && pose.flash == 0f, "Return without replaying an interrupted strike");
                }
            }
        }
    }

    private static void testShootingBesideWall() {
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.nextWeapon();
            // Mirror Ice 1 where the head overlaps a bush but the feet are clear.
            Body body = Physic.MAPPER.get(h.player).getBody();
            for (int i = body.getFixtureList().size - 1; i >= 0; i--) {
                Fixture f = body.getFixtureList().get(i);
                if (!f.isSensor()) body.destroyFixture(f);
            }
            PolygonShape feet = new PolygonShape();
            feet.setAsBox(.25f, .15f, new Vector2(.5f, .2f), 0f);
            body.createFixture(feet, 0f);
            feet.dispose();
            h.addWall(0f, .4f, 1f, .5f, "environment");
            Entity target = h.addEnemy(0f, -3f, 20, 0f, 1f, .3f, false, false, 10f, 9);
            h.facing.setDirection(FacingDirection.DOWN);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(24, DT_60);
            checkNear(Life.MAPPER.get(target).getLife(), 20f - Weapon.BOW.damage, .01f, "Shoot away from bush");
            h.facing.setDirection(FacingDirection.UP);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(5, DT_60);
            check(h.countProjectiles() == 0, "The same bush blocks a shot toward it");
        }
    }

    private static void testRangedCloseFarDirectionAndWandAutoAim() {
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.unlockWeapon(Weapon.MAGIC_WAND);

            // Far BOW shots in all 4 cardinal directions fly straight and hit target once for 1.5
            Entity rightTarget = h.addEnemy(4.5f, 0f, 50, 0f, 1f, 0.3f, true, false, 10f, 9);
            Entity upTarget = h.addEnemy(0f, 4.5f, 50, 0f, 1f, 0.3f, true, false, 10f, 9);

            h.combatState.setCurrentIndex(1); // BOW
            h.facing.setDirection(FacingDirection.RIGHT);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(35, DT_60);
            checkNear(Life.MAPPER.get(rightTarget).getLife(), 50f - Weapon.BOW.damage, 0.01f,
                "Far BOW shot RIGHT hits target once for 1.5");
            checkNear(Life.MAPPER.get(upTarget).getLife(), 50f, 0.01f,
                "Far BOW shot RIGHT does not curve toward UP target");

            h.facing.setDirection(FacingDirection.UP);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(35, DT_60);
            checkNear(Life.MAPPER.get(upTarget).getLife(), 50f - Weapon.BOW.damage, 0.01f,
                "Far BOW shot UP hits target once for 1.5");

            // MAGIC_WAND auto-aim ignores closer dead target and hits living diagonal target within 6u
            Entity deadCloser = h.addEnemy(0f, -1.5f, 20, 0f, 1f, 0.3f, false, false, 10f, 9);
            deadCloser.add(new Dead());
            Entity diagTarget = h.addEnemy(-3.0f, -2.5f, 50, 0f, 1f, 0.3f, true, false, 10f, 9);

            h.combatState.setCurrentIndex(2); // MAGIC_WAND
            h.facing.setDirection(FacingDirection.RIGHT); // facing AWAY from diagTarget
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(60, DT_60);
            checkNear(Life.MAPPER.get(diagTarget).getLife(), 50f - Weapon.MAGIC_WAND.damage, 0.01f,
                "MAGIC_WAND auto-aim skips dead closer enemy and hits living diagonal target once for 2.5");
            checkNear(Life.MAPPER.get(deadCloser).getLife(), 20f, 0.01f,
                "Dead closer enemy never damaged by wand");
        }
    }

    private static void testProjectileBothContactOrdersSensorsWallsExpiryAndMultiContact() {
        // 1. Both Box2D contact orders against non-entity map walls ("environment" and null userData)
        //    AND against entity targets, verified via a ContactListener spy wrapping PhysicSystem.
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.setCurrentIndex(1);

            final boolean[] sawWallProjAsA = {false};
            final boolean[] sawWallProjAsB = {false};
            final boolean[] sawTargetProjAsA = {false};
            final boolean[] sawTargetProjAsB = {false};
            final PhysicSystem ps = h.engine.getSystem(PhysicSystem.class);
            h.world.setContactListener(new ContactListener() {
                @Override
                public void beginContact(Contact contact) {
                    Object ua = contact.getFixtureA().getBody().getUserData();
                    Object ub = contact.getFixtureB().getBody().getUserData();
                    boolean aIsProj = ua instanceof Entity ea && Projectile.MAPPER.has(ea);
                    boolean bIsProj = ub instanceof Entity eb && Projectile.MAPPER.has(eb);
                    if (aIsProj && !(ub instanceof Entity)) sawWallProjAsA[0] = true;
                    if (bIsProj && !(ua instanceof Entity)) sawWallProjAsB[0] = true;
                    if (aIsProj && ub instanceof Entity eb && Life.MAPPER.has(eb) && !Player.MAPPER.has(eb)) sawTargetProjAsA[0] = true;
                    if (bIsProj && ua instanceof Entity ea && Life.MAPPER.has(ea) && !Player.MAPPER.has(ea)) sawTargetProjAsB[0] = true;
                    ps.beginContact(contact);
                }
                @Override public void endContact(Contact contact) { ps.endContact(contact); }
                @Override public void preSolve(Contact contact, Manifold oldManifold) { ps.preSolve(contact, oldManifold); }
                @Override public void postSolve(Contact contact, ContactImpulse impulse) { ps.postSolve(contact, impulse); }
            });

            // Wall order A: wall body created BEFORE projectile
            h.addWall(3.0f, 0f, 0.5f, 2.0f, "environment");
            int bodiesWithWall1 = h.world.getBodyCount();
            h.facing.setDirection(FacingDirection.RIGHT);
            h.tap(Input.Keys.SPACE, DT_60);
            check(h.countProjectiles() == 1, "Projectile spawned toward pre-existing wall");
            h.stepFrames(25, DT_60);
            check(h.countProjectiles() == 0, "Projectile stops and is removed on pre-existing 'environment' wall");
            check(h.world.getBodyCount() == bodiesWithWall1, "No Box2D body leak after wall hit (order A)");

            // Wall order B: ChainShape solid wall (TiledPhysics polygon/polyline) + CircleShape wall created after projectile (A=proj, B=wall)
            h.facing.setDirection(FacingDirection.LEFT);
            h.tap(Input.Keys.SPACE, DT_60);
            check(h.countProjectiles() == 1, "Projectile spawned before CircleShape wall");
            h.addCircleWall(-2.0f, 0f, 0.5f, null);
            int bodiesWithWall2 = h.world.getBodyCount();
            h.stepFrames(25, DT_60);
            check(h.countProjectiles() == 0, "Projectile stops and is removed on CircleShape null-userData solid wall");
            check(h.world.getBodyCount() == bodiesWithWall2 - 1, "No Box2D body leak after wall hit (order B)");
            check(sawWallProjAsA[0] && sawWallProjAsB[0],
                "Verified BOTH Box2D contact orders against non-entity walls (A=proj=" + sawWallProjAsA[0] + ", B=proj=" + sawWallProjAsB[0] + ")");

            // Also verify ChainShape non-entity wall stops projectile cleanly
            h.facing.setDirection(FacingDirection.LEFT);
            h.addChainWall(-1.2f, -2.0f, -1.2f, 2.0f, "environment");
            int bodiesWithChain = h.world.getBodyCount();
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(25, DT_60);
            check(h.countProjectiles() == 0 && h.world.getBodyCount() == bodiesWithChain,
                "Projectile stops cleanly on ChainShape map wall with 0 body leak");

            // Target order A: PolygonShape target created BEFORE projectile -> A=target, B=proj
            Entity preTarget = h.addEnemy(0f, 2.5f, 50, 0f, 1f, 0.3f, false, false, 10f, 9);
            h.facing.setDirection(FacingDirection.UP);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(25, DT_60);
            checkNear(Life.MAPPER.get(preTarget).getLife(), 50f - Weapon.BOW.damage, 0.01f,
                "Target hit cleanly when PolygonShape target is fixtureA");

            // Target order B: CircleShape target created AFTER projectile -> A=proj, B=target
            h.facing.setDirection(FacingDirection.DOWN);
            h.tap(Input.Keys.SPACE, DT_60);
            Entity postTarget = h.addCircleEnemy(0f, -2.5f, 50);
            h.stepFrames(25, DT_60);
            checkNear(Life.MAPPER.get(postTarget).getLife(), 50f - Weapon.BOW.damage, 0.01f,
                "Target hit cleanly when CircleShape target is fixtureB");
            check(sawTargetProjAsA[0] && sawTargetProjAsB[0],
                "Verified BOTH Box2D contact orders against living targets (A=proj=" + sawTargetProjAsA[0] + ", B=proj=" + sawTargetProjAsB[0] + ")");
        }

        // 2. Sensors ignored (item, trigger, hidden gate, enemy attack_sensor, another projectile),
        //    while player item pickup & trigger contacts still work!
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.setCurrentIndex(1);
            h.facing.setDirection(FacingDirection.RIGHT);

            // Place nonblocking sensors along the arrow's path from x=0 to x=5
            Entity coinItem = h.addItemSensor(1.5f, 0f, Item.Type.COIN);
            final boolean[] portalFired = {false};
            h.triggerSystem.registerTrigger("portal_trigger", (trig, ent) -> portalFired[0] = true);
            h.addTriggerSensor(2.2f, 0f, "portal_trigger");
            h.addGate(2.8f, 0f, true); // hidden barrier (sensor=true)
            // Enemy at x=4.5 whose attack_sensor_left sticks out toward x=3.5
            Entity target = h.addEnemy(4.5f, 0f, 50, 0f, 1f, 0.3f, true, true, 10f, 9);
            // Spawn a stationary sensor-only projectile in the path too
            h.spawnRawProjectile(h.player, 3.2f, 0f, 0f, 0f, 1.5f);

            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(40, DT_60);
            checkNear(Life.MAPPER.get(target).getLife(), 50f - Weapon.BOW.damage, 0.01f,
                "Arrow passes through owner, item, portal trigger, hidden gate, other projectile, and attack sensors to hit target hurtbox once");
            check(!portalFired[0], "Projectile passing through portal_trigger never triggers portal");
            check(Item.MAPPER.get(coinItem).getCollectedBy() == null, "Projectile never collects item");

            // Now move player onto item and portal trigger -> both still work normally!
            h.movePlayerCenterTo(1.5f, 0f);
            h.stepFrames(3, DT_60);
            check(Inventory.MAPPER.get(h.player).getItemCount(Item.Type.COIN) == 1,
                "Player item pickup preserved");
            h.movePlayerCenterTo(2.2f, 0f);
            h.stepFrames(3, DT_60);
            check(portalFired[0], "Player portal trigger contact preserved");
        }

        // 3. Projectile expiry in open space destroys entity and Box2D body cleanly
        try (Harness h = new Harness()) {
            h.combatState.unlockWeapon(Weapon.BOW);
            h.combatState.setCurrentIndex(1);
            int bodiesBefore = h.world.getBodyCount();

            h.facing.setDirection(FacingDirection.UP);
            h.tap(Input.Keys.SPACE, DT_60);
            check(h.countProjectiles() == 1, "Open-space arrow active");
            h.stepFrames(100, DT_60); // > 1.5s ARROW maxLifeTime
            check(h.countProjectiles() == 0, "Open-space arrow expired and removed");
            check(h.world.getBodyCount() == bodiesBefore, "Expired arrow Box2D body destroyed (no leak)");
        }

        // 4. Multi-contact & 30 Hz multi-step: two overlapping multi-fixture targets hit by 1 projectile -> ONLY ONE hit total
        try (Harness h = new Harness()) {
            Entity enemyA = h.addEnemy(1.5f, 0f, 100, 0f, 1f, 0.3f, true, true, 10f, 9);
            Entity enemyB = h.addEnemy(1.55f, 0f, 100, 0f, 1f, 0.3f, true, true, 10f, 9);
            int bodiesBefore = h.world.getBodyCount();

            // Spawn projectile flying straight into both overlapping multi-fixture targets at 30 Hz (2 physics steps/frame)
            h.spawnRawProjectile(h.player, 0.5f, 0f, 12f, 0f, Weapon.BOW.damage);
            for (int i = 0; i < 12; i++) {
                h.step(DT_30);
            }
            float totalDamage = (100f - Life.MAPPER.get(enemyA).getLife())
                + (100f - Life.MAPPER.get(enemyB).getLife());
            checkNear(totalDamage, Weapon.BOW.damage, 0.01f,
                "Single projectile colliding with multiple overlapping multi-fixture targets at 30Hz deals exact damage once");
            check(h.countProjectiles() == 0 && h.world.getBodyCount() == bodiesBefore,
                "Multi-contact projectile cleaned up with 0 body leaks");
        }
    }

    private static void testGreenTowerStabilityBossImmunityGatesXpAndPlayerDeath() {
        try (Harness h = new Harness()) {
            QuestManager qm = QuestManager.INSTANCE;
            qm.reset();
            qm.setViewModel(h.viewModel);
            qm.setPlayer(h.player);
            qm.restoreState(3, 0);

            // Set up dungeon_map3-equivalent entities: 4 green_towers (tileId=15, HP=200),
            // 1 GiantBlueSamurai (tileId=16, HP=800, XP=10), 6 stone_block_gate (tileId=17), 1 barrier_trigger
            List<Entity> towers = new ArrayList<>();
            towers.add(h.addGreenTower(4f, 4f, 200, 25f)); // synthetic XP on tower 0 to prove XP granted ONCE!
            towers.add(h.addGreenTower(8f, 4f, 200, 0f));
            towers.add(h.addGreenTower(4f, 8f, 200, 0f));
            towers.add(h.addGreenTower(8f, 8f, 200, 0f));

            Entity boss = h.addBoss(0.8f, 0f, 800, 10f);
            List<Entity> gates = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                gates.add(h.addGate(12f + i, 0f, true));
            }
            h.addTriggerSensor(0f, -3f, "barrier_trigger");

            // Activate barrier_trigger -> all 6 gates become visible and solid
            h.movePlayerCenterTo(0f, -3f);
            h.stepFrames(3, DT_60);
            for (Entity gate : gates) {
                check(Graphic.MAPPER.get(gate).getColor().a == 1f, "Barrier trigger makes stone_block_gate visible");
                check(!Physic.MAPPER.get(gate).getBody().getFixtureList().first().isSensor(),
                    "Barrier trigger makes stone_block_gate solid");
            }

            // Return player in front of boss and attack while all 4 towers alive (also capture stdout to verify no spam!)
            h.movePlayerCenterTo(0f, 0f);
            h.facing.setDirection(FacingDirection.RIGHT);

            PrintStream origOut = System.out;
            ByteArrayOutputStream captured = new ByteArrayOutputStream();
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            try {
                h.tap(Input.Keys.SPACE, DT_60);
                h.stepFrames(16, DT_60);
                checkNear(Life.MAPPER.get(boss).getLife(), 800f, 0.01f,
                    "GiantBlueSamurai immune while 4 green towers alive");

                // Destroy first 3 towers -> boss STILL immune while 1 tower remains alive
                for (int i = 0; i < 3; i++) {
                    Entity tower = towers.get(i);
                    Life.MAPPER.get(tower).setLife(0f);
                }
                h.stepFrames(120, DT_60); // > 1.5s death delay
                h.tap(Input.Keys.SPACE, DT_60);
                h.stepFrames(16, DT_60);
                checkNear(Life.MAPPER.get(boss).getLife(), 800f, 0.01f,
                    "GiantBlueSamurai STILL immune while 1 green tower alive");
            } finally {
                System.setOut(origOut);
            }
            check(captured.toString(StandardCharsets.UTF_8).isEmpty(),
                "No repetitive combat stdout logging during boss immunity checks");

            // Destroy 4th tower and run 1000 repeated frames (~16.6s) to prove terminal ruined stability!
            Life.MAPPER.get(towers.get(3)).setLife(0f);
            h.stepFrames(120, DT_60); // settle 4th tower death

            Experience playerXp = Experience.MAPPER.get(h.player);
            checkNear(playerXp.getXp(), 25f, 0.01f, "Tower XP granted exactly once");

            for (int f = 0; f < 1000; f++) {
                h.step(DT_60);
                for (Entity tower : towers) {
                    check(!Dead.MAPPER.has(tower), "Ruined tower never re-enters Dead on frame " + f);
                    check(!Life.MAPPER.has(tower), "Ruined tower exited Life handling permanently on frame " + f);
                    check(Animation2D.MAPPER.get(tower).getType() == AnimationType.DEAD,
                        "Ruined tower preserves DEAD graphic animation on frame " + f);
                    check(Fsm.MAPPER.get(tower).getAnimationFsm().getCurrentState() == AnimationState.DEAD,
                        "Ruined tower stays in AnimationState.DEAD on frame " + f);
                }
            }
            checkNear(playerXp.getXp(), 25f, 0.01f,
                "Tower XP stays at 25 after 1000 repeated updates (no infinite death loop)");

            // Verify ruined tower remains in engine AND stops projectiles without resurrecting damage/death
            int towersInEngine = 0;
            for (Entity e : h.engine.getEntitiesFor(Family.all(Tiled.class, Graphic.class).get())) {
                if (Tiled.MAPPER.get(e).getTileId() == 15) towersInEngine++;
            }
            check(towersInEngine == 4, "All 4 ruined green_tower entities remain on map with Graphics");

            int bodiesBeforeRuinedShot = h.world.getBodyCount();
            h.spawnRawProjectile(h.player, 3.0f, 4.0f, 12f, 0f, Weapon.BOW.damage);
            h.stepFrames(20, DT_60);
            check(h.countProjectiles() == 0 && h.world.getBodyCount() == bodiesBeforeRuinedShot,
                "Projectile stops on solid ruined tower without body leak");
            check(!Dead.MAPPER.has(towers.get(0)), "Ruined tower never re-enters Dead after being hit");

            // Now GiantBlueSamurai takes full melee (100) and ranged damage!
            for (int swing = 1; swing <= 8; swing++) {
                h.tap(Input.Keys.SPACE, DT_60);
                h.stepFrames(16, DT_60);
                checkNear(Life.MAPPER.get(boss).getLife(), Math.max(0f, 800f - swing * 100f), 0.01f,
                    "Boss takes exact 100 melee damage on swing " + swing + " after all 4 towers destroyed");
            }
            check(Dead.MAPPER.has(boss), "Boss entered Dead state at 0 HP");

            int bodiesBeforeBossRemoval = h.world.getBodyCount();
            h.stepFrames(120, DT_60); // > 1.5s death delay

            // Verify boss + all 6 stone_block_gate entities and their 7 Box2D bodies removed ONCE
            int remainingGates = 0;
            int remainingBoss = 0;
            for (Entity e : h.engine.getEntitiesFor(Family.all(Tiled.class).get())) {
                Tiled t = Tiled.MAPPER.get(e);
                if (t.getTileId() == 16) remainingBoss++;
                if (t.getMapObjectRef() != null && "stone_block_gate".equals(t.getMapObjectRef().getName())) {
                    remainingGates++;
                }
            }
            check(remainingBoss == 0, "GiantBlueSamurai removed after death animation");
            check(remainingGates == 0, "All 6 stone_block_gate entities removed on boss death");
            check(h.world.getBodyCount() == bodiesBeforeBossRemoval - 7,
                "Boss body + all 6 stone_block_gate collision bodies destroyed (delta=-7)");
            checkNear(playerXp.getXp(), 35f, 0.01f, "Boss XP (+10) granted exactly once");

            // Normal enemy (Slime, tileId=9) death grants XP once and quest slime credit once
            Entity slime = h.addEnemy(0.8f, 0f, 20, 0f, 1f, 0.3f, true, false, 10f, 9);
            int bodiesWithSlime = h.world.getBodyCount();
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(16, DT_60);
            check(Dead.MAPPER.has(slime), "Slime enters Dead at 0 HP");
            h.stepFrames(120, DT_60);
            check(h.world.getBodyCount() == bodiesWithSlime - 1, "Slime body removed after death");
            checkNear(playerXp.getXp(), 45f, 0.01f, "Slime XP (+10) granted once");
            check(qm.getSlimesDefeated() == 1, "Slime quest credit incremented exactly once");

            // Player death fires onPlayerDead once, keeps player in engine, and resets on Retry (new player)
            final int[] deathEvents = {0};
            h.viewModel.onPropertyChange(GameViewModel.PLAYER_DEAD, Boolean.class, isDead -> {
                if (Boolean.TRUE.equals(isDead)) deathEvents[0]++;
            });
            Life.MAPPER.get(h.player).setLife(0f);
            h.stepFrames(120, DT_60);
            check(deathEvents[0] == 1, "Player death triggers PLAYER_DEAD exactly once");
            check(Dead.MAPPER.has(h.player), "Player remains marked Dead");
            check(h.engine.getEntitiesFor(Family.all(Player.class).get()).size() == 1,
                "DeadSystem does not remove Player entity");

            // Simulate Retry: clear entities and add fresh player -> LifeSystem resets playerDeadFired
            h.engine.removeAllEntities();
            Entity retryPlayer = h.createPlayerEntity(0f, 0f);
            h.engine.addEntity(retryPlayer);
            Life.MAPPER.get(retryPlayer).setLife(0f);
            h.stepFrames(5, DT_60);
            check(deathEvents[0] == 2, "Retry resets player death flag cleanly");
            qm.reset();
        }
    }

    private static void testNamPhongScarecrowBossDropSnowSpriteRespawnDoorsChestsAndBombs() {
        RespawnState.getInstance().setEntityRespawnTimes(null);
        ScarecrowPuzzleManager.INSTANCE.reset();
        QuestManager.INSTANCE.reset();

        try (Harness h = new Harness()) {
            TiledAshleyConfigurator cfg = new TiledAshleyConfigurator(h.engine, h.world, null);
            h.engine.removeSystem(h.engine.getSystem(DeadSystem.class));
            h.engine.addSystem(new DeadSystem(h.viewModel, cfg));
            h.engine.addSystem(new BombSystem(h.game.getAudioService(), h.viewModel));
            h.engine.addSystem(new DoorSystem());

            QuestManager.INSTANCE.setConfigurator(cfg);
            QuestManager.INSTANCE.setViewModel(h.viewModel);
            QuestManager.INSTANCE.setPlayer(h.player);

            // 1. Scarecrow puzzle: melee hits increment counters and reveal hidden silver cup
            Entity silverCup = h.engine.createEntity();
            Body cupBody = h.createCombatBody(silverCup, 10f, 10f, BodyDef.BodyType.StaticBody, 0.25f, false, false);
            silverCup.add(new Graphic(null, Color.WHITE.cpy()))
                .add(new Physic(cupBody, new Vector2(cupBody.getPosition())))
                .add(new Transform(new Vector2(9.5f, 9.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            h.engine.addEntity(silverCup);

            ScarecrowPuzzleManager.INSTANCE.reset();
            ScarecrowPuzzleManager.INSTANCE.setViewModel(h.viewModel);
            ScarecrowPuzzleManager.INSTANCE.registerSilverCup(silverCup);
            check(Graphic.MAPPER.get(silverCup).getColor().a == 0f && !cupBody.isActive(),
                "Silver cup starts hidden and inactive before scarecrow puzzle solved");

            Entity sc1 = h.addScarecrow(0.8f, 0f, 1);
            Entity sc2 = h.addScarecrow(0.8f, 4f, 2);
            Entity sc3 = h.addScarecrow(0.8f, 8f, 3);
            h.facing.setDirection(FacingDirection.RIGHT);

            // Hit scarecrow 1 once
            h.movePlayerCenterTo(0f, 0f);
            h.tap(Input.Keys.SPACE, DT_60);
            h.stepFrames(16, DT_60);
            check(ScarecrowPuzzleManager.INSTANCE.getHits(1) == 1 && !ScarecrowPuzzleManager.INSTANCE.isSolved(),
                "Scarecrow 1 registers 1 hit");

            // Hit scarecrow 2 twice
            h.movePlayerCenterTo(0f, 4f);
            for (int i = 0; i < 2; i++) {
                h.tap(Input.Keys.SPACE, DT_60);
                h.stepFrames(16, DT_60);
            }
            check(ScarecrowPuzzleManager.INSTANCE.getHits(2) == 2 && !ScarecrowPuzzleManager.INSTANCE.isSolved(),
                "Scarecrow 2 registers 2 hits");

            // Hit scarecrow 3 three times -> puzzle solved!
            h.movePlayerCenterTo(0f, 8f);
            for (int i = 0; i < 3; i++) {
                h.tap(Input.Keys.SPACE, DT_60);
                h.stepFrames(16, DT_60);
            }
            check(ScarecrowPuzzleManager.INSTANCE.getHits(3) == 3 && ScarecrowPuzzleManager.INSTANCE.isSolved(),
                "Scarecrow puzzle solved on 1/2/3 hits");
            check(Graphic.MAPPER.get(silverCup).getColor().a == 1f && cupBody.isActive(),
                "Solved scarecrow puzzle reveals and activates Silver Cup");
            ScarecrowPuzzleManager.INSTANCE.reset();
            check(!ScarecrowPuzzleManager.INSTANCE.isSolved() && ScarecrowPuzzleManager.INSTANCE.getHits(1) == 0,
                "ScarecrowPuzzleManager.reset clears static puzzle state");
            h.engine.removeEntity(sc1);
            h.engine.removeEntity(sc2);
            h.engine.removeEntity(sc3);

            // 2. Boss death spawns Laurel Leaf once + Snow Sprite death at Stage 18 spawns Frozen Heart & registers Respawnable
            h.movePlayerCenterTo(0f, 0f);
            Entity boss = h.addBoss(0.8f, 0f, 100, 10f);
            Life.MAPPER.get(boss).setLife(0f);
            h.stepFrames(120, DT_60);
            int laurelCount = 0;
            for (Entity e : h.engine.getEntitiesFor(Family.all(Item.class).get())) {
                if (Item.MAPPER.get(e).getType() == Item.Type.LAUREL_LEAF) laurelCount++;
            }
            check(laurelCount == 1, "GiantBlueSamurai death spawns exactly 1 Laurel Leaf");

            QuestManager.INSTANCE.restoreState(18, 4, 5, true, false, true);
            Entity snowSprite = h.addEnemy(5f, 5f, 20, 0f, 1f, 0.3f, false, false, 10f, 19);
            snowSprite.add(new Respawnable("ICEMAP1_33", -1f));
            Life.MAPPER.get(snowSprite).setLife(0f);
            h.stepFrames(120, DT_60);
            int frozenHeartCount = 0;
            for (Entity e : h.engine.getEntitiesFor(Family.all(Item.class).get())) {
                if (Item.MAPPER.get(e).getType() == Item.Type.FROZEN_HEART) frozenHeartCount++;
            }
            check(frozenHeartCount == 1, "Snow Sprite death at Stage 18 spawns Frozen Heart once");
            check(Long.valueOf(Long.MAX_VALUE).equals(RespawnState.getInstance().getEntityRespawnTimes().get("ICEMAP1_33")),
                "Permanent (-1f) Respawnable death stores exact Long.MAX_VALUE");

            // 3. DoorSystem: opens near player (sensor=true) and closes after leaving >= 0.5s (sensor=false)
            TextureRegion closedReg = new TextureRegion();
            TextureRegion openReg = new TextureRegion();
            Entity door = h.engine.createEntity();
            Body doorBody = h.createCombatBody(door, 0f, -3f, BodyDef.BodyType.StaticBody, 0.3f, false, false);
            door.add(new Door(closedReg, openReg, 90f))
                .add(new Graphic(closedReg, Color.WHITE.cpy()))
                .add(new Transform(new Vector2(-0.5f, -3.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(doorBody, new Vector2(doorBody.getPosition())));
            h.engine.addEntity(door);

            h.movePlayerCenterTo(0f, -3f);
            h.step(DT_60);
            check(Door.MAPPER.get(door).isOpen() && doorBody.getFixtureList().first().isSensor()
                && Graphic.MAPPER.get(door).getRegion() == openReg,
                "DoorSystem opens door and sets fixture to sensor near player");

            h.movePlayerCenterTo(0f, 0f);
            h.stepFrames(40, DT_60); // > 0.5s close delay
            check(!Door.MAPPER.get(door).isOpen() && !doorBody.getFixtureList().first().isSensor()
                && Graphic.MAPPER.get(door).getRegion() == closedReg,
                "DoorSystem closes door and restores solid fixture after player leaves");

            // 4. Chest interaction: exact WEAPON_RUSTY_SWORD + RespawnState registration, and trap chest damage
            Entity weaponChest = h.engine.createEntity();
            weaponChest.add(new Chest(closedReg, openReg, "WEAPON_RUSTY_SWORD", 0f))
                .add(new Respawnable("VILLAGE_CHEST_1", 60f))
                .add(new Graphic(closedReg, Color.WHITE.cpy()))
                .add(new Transform(new Vector2(0.2f, 0f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            h.engine.addEntity(weaponChest);

            h.tap(Input.Keys.E, DT_60);
            check(Chest.MAPPER.get(weaponChest).isOpen(), "E opens nearby chest");
            check(h.combatState.getUnlockedWeapons().contains(Weapon.RUSTY_SWORD)
                && !h.combatState.getUnlockedWeapons().contains(Weapon.SWORD),
                "Chest with WEAPON_RUSTY_SWORD unlocks exact RUSTY_SWORD (not SWORD)");
            check(RespawnState.getInstance().isRespawning("VILLAGE_CHEST_1"),
                "Opened Respawnable chest registers respawn timer in RespawnState");

            Entity trapChest = h.engine.createEntity();
            trapChest.add(new Chest(closedReg, openReg, "TRAP", 3f))
                .add(new Graphic(closedReg, Color.WHITE.cpy()))
                .add(new Transform(new Vector2(-0.2f, 0f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            h.engine.addEntity(trapChest);
            Life playerLife = Life.MAPPER.get(h.player);
            playerLife.setLife(20f);
            h.tap(Input.Keys.E, DT_60);
            h.step(DT_60);
            checkNear(playerLife.getLife(), 17f, 0.01f, "Trap chest deals configured 3 damage to player");

            // 5. BombSystem: detonates after timer, removes bomb entity, and deals 4 damage to nearby player
            Entity bomb = h.engine.createEntity();
            bomb.add(new BombComponent())
                .add(new Transform(new Vector2(-0.25f, -0.25f), 1, new Vector2(0.5f, 0.5f), new Vector2(1f, 1f), 0f, 0f));
            h.engine.addEntity(bomb);
            float hpBeforeBomb = playerLife.getLife();
            h.stepFrames(65, DT_60); // > 1.0s fuse
            check(h.engine.getEntitiesFor(Family.all(BombComponent.class).get()).size() == 0,
                "Exploded bomb is removed from engine");
            checkNear(playerLife.getLife(), hpBeforeBomb - 4f, 0.01f,
                "Bomb explosion deals 4 damage to nearby player");

            RespawnState.getInstance().setEntityRespawnTimes(null);
            QuestManager.INSTANCE.reset();
        }
    }

    private static void addCustomSensor(Body body, float cx, float cy, float hw, float hh, String userData) {
        PolygonShape shape = new PolygonShape();
        shape.setAsBox(hw, hh, new Vector2(cx, cy), 0f);
        FixtureDef def = new FixtureDef();
        def.shape = shape;
        def.isSensor = true;
        Fixture f = body.createFixture(def);
        f.setUserData(userData);
        shape.dispose();
    }

    private static void check(boolean condition, String message) {
        checksRun++;
        if (!condition) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void checkNear(float actual, float expected, float eps, String message) {
        check(Math.abs(actual - expected) <= eps,
            message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static final class StubGame extends GdxGame {
        final List<SoundAsset> soundsPlayed = new ArrayList<>();
        private final AudioService audio = new AudioService(null) {
            @Override
            public void playSound(SoundAsset soundAsset) {
                soundsPlayed.add(soundAsset);
            }
        };

        @Override
        public AudioService getAudioService() {
            return audio;
        }
    }

    private static final class Harness implements AutoCloseable {
        final StubGame game = new StubGame();
        final List<SoundAsset> soundsPlayed = game.soundsPlayed;
        final GameViewModel viewModel = new GameViewModel(game);
        final World world = new World(Vector2.Zero, true);
        final Engine engine = new Engine();
        final KeyboardController keyboard;
        final TriggerSystem triggerSystem;
        final Entity player;
        final Move move;
        final Facing facing;
        final Fsm fsm;
        final CombatState combatState;

        Harness() {
            world.setAutoClearForces(false);
            this.keyboard = new KeyboardController(GameControllerState.class, engine, null);
            this.triggerSystem = new TriggerSystem(game.getAudioService());

            // Mirror GameScreen system order
            engine.addSystem(new PhysicMoveSystem());
            engine.addSystem(new PhysicSystem(world, DT_60));
            engine.addSystem(new FacingSystem());
            engine.addSystem(new AttackSystem(world, game.getAudioService()));
            engine.addSystem(new FsmSystem());
            engine.addSystem(new DamagedSystem(viewModel));
            engine.addSystem(triggerSystem);
            engine.addSystem(new ItemSystem(game.getAudioService(), viewModel));
            engine.addSystem(new LifeSystem(viewModel));
            engine.addSystem(new DeadSystem(viewModel));
            engine.addSystem(new HeadlessAnimationSystem());
            engine.addSystem(new ProjectileSystem());
            engine.addSystem(new ControllerSystem(game, game.getAudioService(), viewModel, world, null, keyboard));

            this.player = createPlayerEntity(0f, 0f);
            this.move = Move.MAPPER.get(player);
            this.facing = Facing.MAPPER.get(player);
            this.fsm = Fsm.MAPPER.get(player);
            this.combatState = CombatState.MAPPER.get(player);
            engine.addEntity(player);
        }

        void movePlayerCenterTo(float cx, float cy) {
            float bx = cx - 0.5f;
            float by = cy - 0.5f;
            Physic physic = Physic.MAPPER.get(player);
            physic.getBody().setTransform(bx, by, 0f);
            physic.getBody().setAwake(true);
            physic.getPrevPosition().set(bx, by);
            Transform.MAPPER.get(player).getPosition().set(bx, by);
        }

        Entity createPlayerEntity(float cx, float cy) {
            Entity e = engine.createEntity();
            Body body = createCombatBody(e, cx, cy, BodyDef.BodyType.DynamicBody, 0.25f, true, false);
            e.add(new Player())
                .add(new Controller())
                .add(new Move(4f))
                .add(new Facing(FacingDirection.DOWN))
                .add(new Fsm(e))
                .add(new Animation2D(AtlasAsset.OBJECTS, "player", AnimationType.IDLE, Animation.PlayMode.LOOP, 2f))
                .add(new Attack(100f, 0.2f, SoundAsset.SWING))
                .add(new Life(20, 0f))
                .add(new Experience(0f, 1, 100f))
                .add(new Inventory())
                .add(new CombatState())
                .add(new Transform(new Vector2(cx - 0.5f, cy - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            return e;
        }

        Body createCombatBody(Entity owner, float cx, float cy, BodyDef.BodyType bodyType,
                              float halfSize, boolean attackSensors, boolean extraHurtboxFixture) {
            BodyDef bDef = new BodyDef();
            bDef.type = bodyType;
            bDef.position.set(cx - 0.5f, cy - 0.5f);
            bDef.fixedRotation = true;
            Body b = world.createBody(bDef);
            b.setUserData(owner);

            PolygonShape box = new PolygonShape();
            box.setAsBox(halfSize, halfSize, new Vector2(0.5f, 0.5f), 0f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = box;
            b.createFixture(fDef);
            box.dispose();

            if (extraHurtboxFixture) {
                PolygonShape box2 = new PolygonShape();
                box2.setAsBox(halfSize * 0.9f, halfSize * 0.9f, new Vector2(0.5f, 0.5f), 0f);
                FixtureDef fDef2 = new FixtureDef();
                fDef2.shape = box2;
                b.createFixture(fDef2);
                box2.dispose();

                addCustomSensor(b, 0.5f, 0.5f, halfSize * 1.4f, halfSize * 1.4f, "extra_irrelevant_sensor");
            }

            if (attackSensors) {
                addAttackSensor(b, FacingDirection.RIGHT, 1.2f, 0.5f, 0.55f, 0.6f);
                addAttackSensor(b, FacingDirection.LEFT, -0.2f, 0.5f, 0.55f, 0.6f);
                addAttackSensor(b, FacingDirection.UP, 0.5f, 1.2f, 0.6f, 0.55f);
                addAttackSensor(b, FacingDirection.DOWN, 0.5f, -0.2f, 0.6f, 0.55f);
            }
            return b;
        }

        private static void addAttackSensor(Body b, FacingDirection dir, float cx, float cy, float hw, float hh) {
            addCustomSensor(b, cx, cy, hw, hh, "attack_sensor_" + dir.getAtlasKey());
        }

        Entity addEnemy(float x, float y, int maxHp, float lifeReg, float damage, float delay,
                        boolean attackSensors, boolean extraFixtures, float xpReward, int tileId) {
            Entity e = engine.createEntity();
            Body body = createCombatBody(e, x, y, BodyDef.BodyType.DynamicBody, 0.25f, attackSensors, extraFixtures);
            e.add(new Move(1.2f))
                .add(new Life(maxHp, lifeReg))
                .add(new Attack(damage, delay, SoundAsset.SWING))
                .add(new Facing(FacingDirection.LEFT))
                .add(new Fsm(e))
                .add(new Animation2D(AtlasAsset.OBJECTS, "slime", AnimationType.IDLE, Animation.PlayMode.LOOP, 1f))
                .add(new Experience(xpReward))
                .add(new Tiled(tileId))
                .add(new Transform(new Vector2(x - 0.5f, y - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity addScarecrow(float x, float y, int index) {
            Entity e = engine.createEntity();
            Body body = createCombatBody(e, x, y, BodyDef.BodyType.StaticBody, 0.3f, false, false);
            e.add(new ScarecrowComponent(index))
                .add(new Life(99999, 9999f))
                .add(new Transform(new Vector2(x - 0.5f, y - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity addGreenTower(float x, float y, int hp, float xpReward) {
            Entity e = engine.createEntity();
            Body body = createCombatBody(e, x, y, BodyDef.BodyType.StaticBody, 0.35f, false, false);
            MapObject mapObj = new MapObject();
            mapObj.setName("green_tower");
            e.add(new Life(hp, 0f))
                .add(new Facing(FacingDirection.DOWN))
                .add(new Fsm(e))
                .add(new Animation2D(AtlasAsset.OBJECTS, "green_tower", AnimationType.IDLE, Animation.PlayMode.LOOP, 0.625f))
                .add(new Graphic(null, Color.WHITE.cpy()))
                .add(new Tiled(mapObj, 15))
                .add(new Transform(new Vector2(x - 0.5f, y - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            if (xpReward > 0f) {
                e.add(new Experience(xpReward));
            }
            engine.addEntity(e);
            return e;
        }

        Entity addBoss(float x, float y, int hp, float xpReward) {
            Entity e = engine.createEntity();
            Body body = createCombatBody(e, x, y, BodyDef.BodyType.DynamicBody, 0.35f, true, false);
            MapObject mapObj = new MapObject();
            mapObj.setName("GiantBlueSamurai");
            e.add(new Move(1.5f))
                .add(new Life(hp, 0f))
                .add(new Attack(0.3f, 0.45f, SoundAsset.SWING))
                .add(new Facing(FacingDirection.DOWN))
                .add(new Fsm(e))
                .add(new Animation2D(AtlasAsset.OBJECTS, "GiantBlueSamurai_Idle_00", AnimationType.IDLE, Animation.PlayMode.LOOP, 0.67f))
                .add(new Experience(xpReward))
                .add(new Tiled(mapObj, 16))
                .add(new Transform(new Vector2(x - 0.5f, y - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity addGate(float x, float y, boolean hiddenSensor) {
            Entity e = engine.createEntity();
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(x, y);
            Body body = world.createBody(bDef);
            body.setUserData(e);

            PolygonShape box = new PolygonShape();
            box.setAsBox(0.5f, 0.5f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = box;
            fDef.isSensor = hiddenSensor;
            body.createFixture(fDef);
            box.dispose();

            MapObject mapObj = new MapObject();
            mapObj.setName("stone_block_gate");
            Color color = Color.WHITE.cpy();
            if (hiddenSensor) color.a = 0f;
            e.add(new Graphic(null, color))
                .add(new Tiled(mapObj, 17))
                .add(new Transform(new Vector2(x - 0.5f, y - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Body addWall(float x, float y, float hw, float hh, Object userData) {
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(x, y);
            Body wall = world.createBody(bDef);
            wall.setUserData(userData);
            PolygonShape box = new PolygonShape();
            box.setAsBox(hw, hh);
            wall.createFixture(box, 0f);
            box.dispose();
            return wall;
        }

        Body addCircleWall(float x, float y, float radius, Object userData) {
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(x, y);
            Body wall = world.createBody(bDef);
            wall.setUserData(userData);
            CircleShape circle = new CircleShape();
            circle.setRadius(radius);
            wall.createFixture(circle, 0f);
            circle.dispose();
            return wall;
        }

        Body addChainWall(float x1, float y1, float x2, float y2, Object userData) {
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            Body wall = world.createBody(bDef);
            wall.setUserData(userData);
            ChainShape chain = new ChainShape();
            chain.createChain(new float[]{x1, y1, x2, y2});
            wall.createFixture(chain, 0f);
            chain.dispose();
            return wall;
        }

        Entity addCircleEnemy(float cx, float cy, int maxHp) {
            Entity e = engine.createEntity();
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.DynamicBody;
            bDef.position.set(cx, cy);
            bDef.fixedRotation = true;
            Body body = world.createBody(bDef);
            body.setUserData(e);
            CircleShape circle = new CircleShape();
            circle.setRadius(0.35f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = circle;
            body.createFixture(fDef);
            circle.dispose();

            e.add(new Life(maxHp, 0f))
                .add(new Transform(new Vector2(cx - 0.5f, cy - 0.5f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(body, new Vector2(body.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity addItemSensor(float x, float y, Item.Type type) {
            Entity e = engine.createEntity();
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(x, y);
            Body b = world.createBody(bDef);
            b.setUserData(e);
            PolygonShape box = new PolygonShape();
            box.setAsBox(0.3f, 0.3f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = box;
            fDef.isSensor = true;
            b.createFixture(fDef);
            box.dispose();

            e.add(new Item(type, 1f, SoundAsset.COIN))
                .add(new Transform(new Vector2(x - 0.25f, y - 0.25f), 1, new Vector2(0.5f, 0.5f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(b, new Vector2(b.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity addTriggerSensor(float x, float y, String triggerName) {
            Entity e = engine.createEntity();
            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.StaticBody;
            bDef.position.set(x, y);
            Body b = world.createBody(bDef);
            b.setUserData(e);
            PolygonShape box = new PolygonShape();
            box.setAsBox(0.3f, 0.3f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = box;
            fDef.isSensor = true;
            b.createFixture(fDef);
            box.dispose();

            MapObject mapObj = new MapObject();
            mapObj.setName(triggerName);
            e.add(new Trigger(triggerName, 0, mapObj))
                .add(new Tiled(mapObj))
                .add(new Transform(new Vector2(x - 0.3f, y - 0.3f), 0, new Vector2(0.6f, 0.6f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(b, new Vector2(b.getPosition())));
            engine.addEntity(e);
            return e;
        }

        Entity spawnRawProjectile(Entity owner, float x, float y, float vx, float vy, float damage) {
            Entity e = engine.createEntity();
            Projectile proj = new Projectile(owner, Weapon.ProjectileType.ARROW);
            proj.getVelocity().set(vx, vy);

            BodyDef bDef = new BodyDef();
            bDef.type = BodyDef.BodyType.DynamicBody;
            bDef.position.set(x, y);
            bDef.fixedRotation = true;
            Body b = world.createBody(bDef);
            b.setUserData(e);

            CircleShape circle = new CircleShape();
            circle.setRadius(0.125f);
            FixtureDef fDef = new FixtureDef();
            fDef.shape = circle;
            fDef.isSensor = true;
            b.createFixture(fDef);
            circle.dispose();
            b.setLinearVelocity(vx, vy);

            e.add(proj)
                .add(new Attack(damage, 0f, null))
                .add(new Transform(new Vector2(x - 0.125f, y - 0.125f), 1, new Vector2(0.25f, 0.25f), new Vector2(1f, 1f), 0f, 0f))
                .add(new Physic(b, new Vector2(b.getPosition())));
            engine.addEntity(e);
            return e;
        }

        int countProjectiles() {
            return engine.getEntitiesFor(Family.all(Projectile.class).get()).size();
        }

        void tap(int keycode, float dt) {
            keyboard.keyDown(keycode);
            keyboard.keyUp(keycode);
            step(dt);
        }

        void step(float dt) {
            engine.update(dt);
        }

        void stepFrames(int frames, float dt) {
            for (int i = 0; i < frames; i++) {
                step(dt);
            }
        }

        @Override
        public void close() {
            engine.removeAllEntities();
            world.dispose();
        }
    }

    private static final class HeadlessAnimationSystem extends IteratingSystem {
        private final Animation<TextureRegion> dummyAnim = new Animation<>(1f / 8f, new TextureRegion());

        HeadlessAnimationSystem() {
            super(Family.all(Animation2D.class, Facing.class).get());
        }

        @Override
        protected void processEntity(Entity entity, float deltaTime) {
            Animation2D anim = Animation2D.MAPPER.get(entity);
            FacingDirection dir = Facing.MAPPER.get(entity).getDirection();
            if (anim.getAnimation() == null || anim.isDirty() || anim.getDirection() != dir) {
                anim.setAnimation(dummyAnim, dir);
            } else {
                anim.incAndGetStateTime(deltaTime);
            }
            anim.getAnimation().setPlayMode(anim.getPlayMode());
        }
    }
}
