package io.github.com.group31.system;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.combat.Weapon.ProjectileType;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.Chest;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Projectile;
import io.github.com.group31.component.Respawnable;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.input.Command;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.screen.MenuScreen;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameViewModel;

import java.util.List;

public class ControllerSystem extends IteratingSystem {
    private static final float POTION_HEAL_AMOUNT = 4f;

    /** Dash duration, speed, and cooldown */
    private static final float DASH_DURATION = 0.25f;
    private static final float DASH_SPEED    = 10f;
    private static final float DASH_COOLDOWN = 1.0f;

    /** Auto-aim range for magic wand projectiles (world units = tiles). */
    private static final float AUTO_AIM_RANGE = 6f;

    private final GdxGame game;
    private final AudioService audioService;
    private final GameViewModel viewModel;
    private final World physicWorld;
    private final Vector2 fixtureVertex = new Vector2();
    private final AssetService assetService;
    private final TiledAshleyConfigurator configurator;
    private final KeyboardController keyboardController;
    private final Vector2 tmpDir = new Vector2();
    private ImmutableArray<Entity> npcEntities;
    private Entity activeNpcEntity = null;
    private boolean wasInModal = false;

    public ControllerSystem(GdxGame game, AudioService audioService,
                            GameViewModel viewModel, World physicWorld,
                            AssetService assetService) {
        this(game, audioService, viewModel, physicWorld, assetService, null, null);
    }

    public ControllerSystem(GdxGame game, AudioService audioService,
                            GameViewModel viewModel, World physicWorld,
                            AssetService assetService, KeyboardController keyboardController) {
        this(game, audioService, viewModel, physicWorld, assetService, null, keyboardController);
    }

    public ControllerSystem(GdxGame game, AudioService audioService,
                            GameViewModel viewModel, World physicWorld,
                            AssetService assetService, TiledAshleyConfigurator configurator,
                            KeyboardController keyboardController) {
        super(Family.all(Controller.class).get());
        this.game               = game;
        this.audioService       = audioService;
        this.viewModel          = viewModel;
        this.physicWorld        = physicWorld;
        this.assetService       = assetService;
        this.configurator       = configurator;
        this.keyboardController = keyboardController;
    }

    @Override
    public void addedToEngine(Engine engine) {
        super.addedToEngine(engine);
        this.npcEntities = engine.getEntitiesFor(Family.all(Npc.class, Transform.class).get());
    }

    @Override
    public void removedFromEngine(Engine engine) {
        super.removedFromEngine(engine);
        this.npcEntities = null;
        this.activeNpcEntity = null;
        this.wasInModal = false;
    }

    /**
     * Clears held input, locomotion and any active dash (preserving dash cooldown)
     * on focus loss or pause without resetting unrelated screen state.
     */
    public void clearHeldInputs() {
        clearEntities(false);
    }

    /**
     * Resets active NPC dialogue tracking, held inputs, locomotion and dash state
     * across portals and screen transitions.
     */
    public void resetState() {
        clearActiveNpc(false);
        clearEntities(true);
        this.wasInModal = false;
    }

    private void clearEntities(boolean resetDashCooldown) {
        ImmutableArray<Entity> entities = getEntities();
        if (entities == null) return;
        for (int i = 0; i < entities.size(); i++) {
            Entity entity = entities.get(i);
            Controller controller = Controller.MAPPER.get(entity);
            if (controller != null) {
                controller.clearAll();
            }
            stopLocomotion(entity, resetDashCooldown);
        }
    }

    /**
     * Processes input commands for the entity, handling movement, modals, combat, and interactions.
     */
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        validateActiveNpc();

        Controller controller = Controller.MAPPER.get(entity);
        if (Dead.MAPPER.has(entity)) {
            controller.clearAll();
            stopLocomotion(entity, false);
            return;
        }

        // Poll UI item use button regardless of keyboard events
        Item.Type typeToUse = viewModel.consumeItemToUse();
        if (typeToUse != null) {
            handleInventoryItemUse(entity, typeToUse);
        }

        boolean inModal = viewModel.isMenuOpen() || activeNpcEntity != null;
        if (inModal != wasInModal) {
            onModalBoundary(entity, controller);
            wasInModal = inModal;
        }

        List<Command> pressed = controller.getPressedCommands();

        if (viewModel.isMenuOpen()) {
            controller.clearHeldCommands();
            stopLocomotion(entity, false);
            for (int i = 0; i < pressed.size(); i++) {
                Command command = pressed.get(i);
                if (command == Command.TOGGLE_MENU && viewModel.getCurrentTab() != 2) {
                    viewModel.setCurrentTab(2);
                } else if (command == Command.TOGGLE_MENU || command == Command.CANCEL) {
                    viewModel.toggleMenu();
                    onModalBoundary(entity, controller);
                    wasInModal = false;
                    break;
                } else if (command == Command.OPEN_QUEST) {
                    if (viewModel.getCurrentTab() == 1) {
                        viewModel.toggleMenu();
                        onModalBoundary(entity, controller);
                        wasInModal = false;
                        break;
                    } else {
                        viewModel.setCurrentTab(1);
                    }
                } else if (command == Command.OPEN_INVENTORY) {
                    if (viewModel.getCurrentTab() == 0) {
                        viewModel.toggleMenu();
                        onModalBoundary(entity, controller);
                        wasInModal = false;
                        break;
                    } else {
                        viewModel.setCurrentTab(0);
                    }
                } else if (command == Command.LEFT) {
                    viewModel.prevTab();
                } else if (command == Command.RIGHT) {
                    viewModel.nextTab();
                }
            }
            controller.clearPressedCommands();
            return;
        }

        if (activeNpcEntity != null) {
            controller.clearHeldCommands();
            stopLocomotion(entity, false);
            for (int i = 0; i < pressed.size(); i++) {
                if (pressed.get(i) == Command.INTERACT) {
                    interactWithNpc(entity);
                    if (activeNpcEntity == null) {
                        onModalBoundary(entity, controller);
                        wasInModal = false;
                    }
                    break;
                }
            }
            controller.clearPressedCommands();
            return;
        }

        updateMoveDirection(entity, controller);

        for (int i = 0; i < pressed.size(); i++) {
            Command command = pressed.get(i);
            switch (command) {
                case SELECT        -> handleAttack(entity);
                case CANCEL        -> {
                    controller.clearHeldCommands();
                    stopLocomotion(entity, false);
                    game.setScreen(MenuScreen.class);
                    controller.clearPressedCommands();
                    return;
                }
                case USE_ITEM      -> usePotion(entity);
                case INTERACT      -> {
                    interactWithNpc(entity);
                    if (activeNpcEntity != null) {
                        onModalBoundary(entity, controller);
                        wasInModal = true;
                        controller.clearPressedCommands();
                        return;
                    }
                }
                case DASH          -> startDash(entity);
                case SWITCH_WEAPON -> switchWeapon(entity);
                case TOGGLE_MENU   -> {
                    viewModel.setCurrentTab(2);
                    viewModel.toggleMenu();
                    if (viewModel.isMenuOpen()) {
                        onModalBoundary(entity, controller);
                        wasInModal = true;
                        controller.clearPressedCommands();
                        return;
                    }
                }
                case OPEN_QUEST    -> {
                    viewModel.setCurrentTab(1);
                    viewModel.toggleMenu();
                    if (viewModel.isMenuOpen()) {
                        onModalBoundary(entity, controller);
                        wasInModal = true;
                        controller.clearPressedCommands();
                        return;
                    }
                }
                case OPEN_INVENTORY -> {
                    viewModel.setCurrentTab(0);
                    viewModel.toggleMenu();
                    if (viewModel.isMenuOpen()) {
                        onModalBoundary(entity, controller);
                        wasInModal = true;
                        controller.clearPressedCommands();
                        return;
                    }
                }
                default -> {
                }
            }
        }
        controller.clearPressedCommands();
    }

    private void onModalBoundary(Entity entity, Controller controller) {
        if (keyboardController != null) {
            keyboardController.clearDirectionalKeys();
        }
        controller.clearHeldCommands();
        stopLocomotion(entity, false);
    }

    private static void updateMoveDirection(Entity entity, Controller controller) {
        Move move = Move.MAPPER.get(entity);
        if (move == null) return;

        float dx = (controller.isHeld(Command.RIGHT) ? 1f : 0f) - (controller.isHeld(Command.LEFT) ? 1f : 0f);
        float dy = (controller.isHeld(Command.UP) ? 1f : 0f) - (controller.isHeld(Command.DOWN) ? 1f : 0f);
        move.getDirection().set(dx, dy);
    }

    private static void stopLocomotion(Entity entity, boolean resetDashCooldown) {
        Move move = Move.MAPPER.get(entity);
        if (move != null) {
            move.getDirection().setZero();
            if (resetDashCooldown) {
                move.resetDash();
            } else {
                move.stopDash();
            }
        }
        Physic physic = Physic.MAPPER.get(entity);
        if (physic != null && physic.getBody() != null) {
            physic.getBody().setLinearVelocity(0f, 0f);
        }
    }

    private void validateActiveNpc() {
        if (activeNpcEntity == null) return;
        if (!Npc.MAPPER.has(activeNpcEntity)
            || npcEntities == null
            || !npcEntities.contains(activeNpcEntity, true)) {
            clearActiveNpc(true);
        }
    }

    private void clearActiveNpc(boolean hideDialogue) {
        if (activeNpcEntity != null) {
            Npc npc = Npc.MAPPER.get(activeNpcEntity);
            if (npc != null) {
                npc.resetDialogue();
            }
            Animation2D animation2D = Animation2D.MAPPER.get(activeNpcEntity);
            if (animation2D != null) {
                animation2D.setType(Animation2D.AnimationType.IDLE);
            }
            activeNpcEntity = null;
        }
        if (hideDialogue && viewModel != null) {
            viewModel.hideDialogue();
        }
    }

    // =========================================================================
    // Weapon switching
    // =========================================================================

    private void switchWeapon(Entity entity) {
        CombatState cs = CombatState.MAPPER.get(entity);
        if (cs == null || cs.getUnlockedWeapons().size() <= 1) return;

        cs.nextWeapon();
        Weapon w = cs.getCurrentWeapon();

        Transform t = Transform.MAPPER.get(entity);
        if (t != null) {
            float x = t.getPosition().x + t.getSize().x * 0.5f;
            float y = t.getPosition().y + t.getSize().y;
            viewModel.showFloatingText("[CYAN]" + w.displayName + "[]", x, y);
        }
        viewModel.updateWeaponName(w.displayName);
    }

    // =========================================================================
    // Attack: melee or ranged depending on current weapon
    // =========================================================================

    private void handleAttack(Entity entity) {
        Move move = Move.MAPPER.get(entity);
        if (move != null && move.isDashing()) return;

        CombatState cs = CombatState.MAPPER.get(entity);
        Weapon weapon = (cs != null) ? cs.getCurrentWeapon() : null;

        if (weapon == null || weapon.isMelee()) {
            startEntityAttack(entity);
        } else {
            fireProjectile(entity, weapon);
        }
    }

    private void startEntityAttack(Entity entity) {
        Attack attack = Attack.MAPPER.get(entity);
        if (attack != null && attack.canAttack()) {
            attack.startMeleeAttack();
        }
    }

    // =========================================================================
    // Projectile spawn
    // =========================================================================

    private void fireProjectile(Entity shooter, Weapon weapon) {
        ProjectileType projType = weapon.projectileType;
        if (projType == null) return;

        Transform playerT = Transform.MAPPER.get(shooter);
        if (playerT == null) return;

        // Ranged cooldown uses Attack timer in RANGED mode (never triggers melee AABB or melee SFX)
        Attack attack = Attack.MAPPER.get(shooter);
        if (attack != null && !attack.canAttack()) return;
        if (attack != null) attack.startRangedAttack();

        float spawnX = playerT.getPosition().x + playerT.getSize().x * 0.5f;
        float spawnY = playerT.getPosition().y + playerT.getSize().y * 0.5f;

        // The sprite center can overlap scenery behind the player's solid footprint.
        Physic physics = Physic.MAPPER.get(shooter);
        if (physics != null && physics.getBody() != null) {
            Body body = physics.getBody();
            var fixtures = body.getFixtureList();
            for (int i = 0; i < fixtures.size; i++) {
                var fixture = fixtures.get(i);
                if (fixture.isSensor() || !(fixture.getShape() instanceof PolygonShape polygon)) continue;
                float x = 0f, y = 0f;
                int count = polygon.getVertexCount();
                for (int j = 0; j < count; j++) {
                    polygon.getVertex(j, fixtureVertex);
                    x += fixtureVertex.x;
                    y += fixtureVertex.y;
                }
                Vector2 center = body.getWorldPoint(fixtureVertex.set(x / count, y / count));
                spawnX = center.x;
                spawnY = center.y;
                break;
            }
        }

        Facing facingComp = Facing.MAPPER.get(shooter);
        FacingDirection facing = (facingComp != null) ? facingComp.getDirection() : FacingDirection.DOWN;
        Vector2 dir = directionVector(facing);

        if (projType.autoAim) {
            Vector2 aimTarget = findNearestEnemy(shooter, spawnX, spawnY);
            if (aimTarget != null) {
                aimTarget.sub(spawnX, spawnY);
                if (aimTarget.len2() > 0.0001f) {
                    dir = aimTarget.nor();
                }
            }
        }

        spawnProjectileEntity(shooter, projType, spawnX, spawnY, dir, weapon.damage);
    }

    private void spawnProjectileEntity(Entity owner, ProjectileType type,
                                       float x, float y,
                                       Vector2 dir, float damage) {
        Engine engine = getEngine();
        Entity entity = engine.createEntity();

        float size = 0.25f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        entity.add(transform);

        TextureAtlas.AtlasRegion region = null;
        if (assetService != null) {
            TextureAtlas atlas = assetService.get(AtlasAsset.OBJECTS);
            if (atlas != null) {
                region = atlas.findRegion(type.atlasKey);
                if (region == null) {
                    com.badlogic.gdx.utils.Array<TextureAtlas.AtlasRegion> regions = atlas.findRegions(type.atlasKey);
                    if (!regions.isEmpty()) {
                        region = regions.first();
                    }
                }
            }
        }
        entity.add(new Graphic(region, Color.WHITE));

        entity.add(new Attack(damage, 0f, null));

        Projectile proj = new Projectile(owner, type);
        Vector2 vel = dir.nor().scl(type.speed);
        proj.getVelocity().set(vel);
        transform.setRotationDeg(vel.angleDeg());
        entity.add(proj);

        BodyDef bDef = new BodyDef();
        bDef.type          = BodyDef.BodyType.DynamicBody;
        bDef.position.set(x, y);
        bDef.fixedRotation = true;
        bDef.linearDamping = 0f;
        Body body = physicWorld.createBody(bDef);
        body.setUserData(entity);

        CircleShape circle = new CircleShape();
        circle.setRadius(size * 0.5f);
        FixtureDef fDef = new FixtureDef();
        fDef.shape    = circle;
        fDef.isSensor = true;
        body.createFixture(fDef);
        circle.dispose();

        body.setLinearVelocity(vel.x, vel.y);
        entity.add(new Physic(body, new Vector2(body.getPosition())));

        engine.addEntity(entity);
    }

    // =========================================================================
    // Auto-aim: find nearest living enemy within AUTO_AIM_RANGE
    // =========================================================================

    private Vector2 findNearestEnemy(Entity shooter, float originX, float originY) {
        float minDist = AUTO_AIM_RANGE;
        Vector2 best  = null;

        for (Entity e : getEngine().getEntitiesFor(Family.all(Life.class, Transform.class).get())) {
            if (e == shooter) continue;
            if (Player.MAPPER.has(e)) continue;
            if (Dead.MAPPER.has(e)) continue;

            Life life = Life.MAPPER.get(e);
            if (life == null || life.getLife() <= 0f) continue;

            Transform t = Transform.MAPPER.get(e);
            float targetX = t.getPosition().x + t.getSize().x * 0.5f;
            float targetY = t.getPosition().y + t.getSize().y * 0.5f;
            float dist = Vector2.dst(originX, originY, targetX, targetY);
            if (dist < minDist) {
                minDist = dist;
                if (best == null) {
                    best = new Vector2(targetX, targetY);
                } else {
                    best.set(targetX, targetY);
                }
            }
        }
        return best;
    }

    // =========================================================================
    // Dash (fixed-step via Move + PhysicMoveSystem)
    // =========================================================================

    private void startDash(Entity entity) {
        if (Dead.MAPPER.has(entity)) return;

        Move move = Move.MAPPER.get(entity);
        if (move == null || !move.canDash()) return;

        Attack attack = Attack.MAPPER.get(entity);
        if (attack != null && attack.isAttacking()) return;

        if (!move.getDirection().isZero()) {
            tmpDir.set(move.getDirection());
        } else {
            Facing facing = Facing.MAPPER.get(entity);
            FacingDirection f = (facing != null) ? facing.getDirection() : FacingDirection.DOWN;
            setDirectionVector(f, tmpDir);
        }

        move.startDash(tmpDir.x, tmpDir.y, DASH_SPEED, DASH_DURATION, DASH_COOLDOWN);
    }

    // =========================================================================
    // Item use: H hotkey & inventory USE button
    // =========================================================================

    private void usePotion(Entity entity) {
        Inventory inventory = Inventory.MAPPER.get(entity);
        if (inventory == null) return;

        Item.Type selected = viewModel.getSelectedItemType();
        if ((selected == Item.Type.POTION_HEALTH || selected == Item.Type.HEART_CONTAINER)
            && inventory.getItemCount(selected) > 0) {
            handleInventoryItemUse(entity, selected);
            return;
        }
        handleInventoryItemUse(entity, Item.Type.POTION_HEALTH);
    }

    private void handleInventoryItemUse(Entity entity, Item.Type type) {
        if (entity == null || type == null) return;
        Inventory inventory = Inventory.MAPPER.get(entity);
        Life life = Life.MAPPER.get(entity);
        if (inventory == null || life == null) return;

        if (inventory.getItemCount(type) <= 0) return;

        if (type == Item.Type.POTION_HEALTH) {
            if (life.getLife() >= life.getMaxLife()) return;
            life.addLife(POTION_HEAL_AMOUNT);
            inventory.removeItem(Item.Type.POTION_HEALTH, 1);
            if (audioService != null) {
                audioService.playSound(SoundAsset.HEAL);
            }

            Transform transform = Transform.MAPPER.get(entity);
            if (transform != null) {
                float x = transform.getPosition().x + transform.getSize().x * 0.5f;
                float y = transform.getPosition().y + transform.getSize().y;
                viewModel.showFloatingText("[GREEN]Healed " + (int) POTION_HEAL_AMOUNT + " HP![]", x, y);
            }
        } else if (type == Item.Type.HEART_CONTAINER) {
            float oldMax = life.getMaxLife();
            life.setMaxLife(oldMax + 4f);
            life.setLife(life.getMaxLife());
            inventory.removeItem(Item.Type.HEART_CONTAINER, 1);
            if (audioService != null) {
                audioService.playSound(SoundAsset.HEAL);
            }

            Transform transform = Transform.MAPPER.get(entity);
            if (transform != null) {
                float x = transform.getPosition().x + transform.getSize().x * 0.5f;
                float y = transform.getPosition().y + transform.getSize().y;
                viewModel.showFloatingText("[RED]Max HP up 4![]", x, y);
            }
        } else {
            return;
        }

        viewModel.updateLifeInfo(life.getMaxLife(), life.getLife());
        viewModel.updateInventory(inventory);
    }

    // =========================================================================
    // NPC, Chest, and Special Pickup Interaction
    // =========================================================================

    private void interactWithNpc(Entity player) {
        if (activeNpcEntity != null) {
            if (viewModel.isDialogueTyping()) {
                viewModel.skipDialogueTyping();
                return;
            }
            Npc npc = Npc.MAPPER.get(activeNpcEntity);
            npc.advanceDialogue();
            if (npc.hasMoreDialogue()) {
                displayNpcDialogue(activeNpcEntity, npc);
            } else {
                viewModel.hideDialogue();
                Animation2D animation2D = Animation2D.MAPPER.get(activeNpcEntity);
                if (animation2D != null) {
                    animation2D.setType(Animation2D.AnimationType.IDLE);
                }
                npc.resetDialogue();
                activeNpcEntity = null;
            }
            return;
        }

        Transform playerTransform = Transform.MAPPER.get(player);
        if (playerTransform == null) return;
        float playerCenterX = playerTransform.getPosition().x + playerTransform.getSize().x * 0.5f;
        float playerCenterY = playerTransform.getPosition().y + playerTransform.getSize().y * 0.5f;

        Entity closestNpc = null;
        float minDistance = 1.5f;

        for (Entity npcEntity : getEngine().getEntitiesFor(Family.all(Npc.class, Transform.class).get())) {
            Npc candidateNpc = Npc.MAPPER.get(npcEntity);
            if (candidateNpc != null && "silvercup".equalsIgnoreCase(candidateNpc.getName())
                && !ScarecrowPuzzleManager.INSTANCE.isSilverCupCollectible(npcEntity)) {
                continue;
            }
            Item candidateItem = Item.MAPPER.get(npcEntity);
            if (candidateItem != null && candidateItem.getCollectedBy() != null) {
                continue;
            }
            Transform npcTransform = Transform.MAPPER.get(npcEntity);
            float npcCenterX = npcTransform.getPosition().x + npcTransform.getSize().x * 0.5f;
            float npcCenterY = npcTransform.getPosition().y + npcTransform.getSize().y * 0.5f;
            float dist = Vector2.dst(playerCenterX, playerCenterY, npcCenterX, npcCenterY);
            if (dist < minDistance) {
                minDistance = dist;
                closestNpc = npcEntity;
            }
        }

        Entity closestChest = null;
        float minChestDistance = 1.5f;
        for (Entity chestEntity : getEngine().getEntitiesFor(Family.all(Chest.class, Transform.class).get())) {
            Chest chest = Chest.MAPPER.get(chestEntity);
            if (chest.isOpen()) continue;
            Transform chestTransform = Transform.MAPPER.get(chestEntity);
            float chestCenterX = chestTransform.getPosition().x + chestTransform.getSize().x * 0.5f;
            float chestCenterY = chestTransform.getPosition().y + chestTransform.getSize().y * 0.5f;
            float dist = Vector2.dst(playerCenterX, playerCenterY, chestCenterX, chestCenterY);
            if (dist < minChestDistance) {
                minChestDistance = dist;
                closestChest = chestEntity;
            }
        }

        if (closestChest != null) {
            handleChestInteraction(player, closestChest);
            return;
        }

        if (closestNpc != null) {
            Npc npc = Npc.MAPPER.get(closestNpc);
            if (npc != null && "coin1".equalsIgnoreCase(npc.getName())) {
                if (audioService != null) audioService.playSound(SoundAsset.TRAP);
                Transform coinTransform = Transform.MAPPER.get(closestNpc);
                getEngine().removeEntity(closestNpc);
                if (coinTransform != null && configurator != null) {
                    float cx = coinTransform.getPosition().x;
                    float cy = coinTransform.getPosition().y;
                    configurator.spawnBomb(cx - 1f, cy);
                    configurator.spawnBomb(cx + 1f, cy);
                }
                if (viewModel != null) {
                    viewModel.showFloatingText("[RED]Trap coin! Watch out for the bombs![]",
                        playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                }
                return;
            }

            if (npc != null && "coin2".equalsIgnoreCase(npc.getName())) {
                if (audioService != null) audioService.playSound(SoundAsset.TRAP);
                getEngine().removeEntity(closestNpc);
                if (configurator != null) {
                    configurator.spawnCoin2Slimes();
                }
                if (viewModel != null) {
                    viewModel.showFloatingText("[RED]Trap coin! Slimes ambush you![]",
                        playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                }
                return;
            }

            if (npc != null && "coin3".equalsIgnoreCase(npc.getName())) {
                if (QuestManager.INSTANCE.isForestCoinCollected()) {
                    getEngine().removeEntity(closestNpc);
                    return;
                }
                if (audioService != null) audioService.playSound(SoundAsset.COIN);
                Inventory inventory = Inventory.MAPPER.get(player);
                if (inventory != null) {
                    inventory.addItem(Item.Type.SILVER_COIN, 1);
                    QuestManager.INSTANCE.onForestCoinCollected(player);
                    if (viewModel != null) {
                        viewModel.updateInventory(inventory);
                        int count = countRelics(inventory);
                        viewModel.showFloatingText("[GOLD]Found Silver Coin (" + count + "/3 relics)![]",
                            playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                    }
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && "silvercup".equalsIgnoreCase(npc.getName())) {
                if (!ScarecrowPuzzleManager.INSTANCE.isSilverCupCollectible(closestNpc)) {
                    return;
                }
                if (audioService != null) audioService.playSound(SoundAsset.PICKUP);
                Inventory inventory = Inventory.MAPPER.get(player);
                if (inventory != null) {
                    inventory.addItem(Item.Type.SILVER_CUP, 1);
                    ScarecrowPuzzleManager.INSTANCE.onSilverCupCollected(closestNpc);
                    QuestManager.INSTANCE.onForestCupCollected(player);
                    if (viewModel != null) {
                        viewModel.updateInventory(inventory);
                        int count = countRelics(inventory);
                        viewModel.showFloatingText("[GOLD]Found Silver Cup (" + count + "/3 relics)![]",
                            playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                    }
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && "Heart Container".equalsIgnoreCase(npc.getName())) {
                if (audioService != null) audioService.playSound(SoundAsset.HEAL);
                Life life = Life.MAPPER.get(player);
                if (life != null) {
                    life.setMaxLife(life.getMaxLife() + 4f);
                    life.addLife(4f);
                    viewModel.updateLifeInfo(life.getMaxLife(), life.getLife());
                }
                viewModel.showFloatingText("[RED]+4 Max HP![]",
                    playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && ("Gold Key".equalsIgnoreCase(npc.getName()) || "Silver Key".equalsIgnoreCase(npc.getName()))) {
                Item pickupItem = Item.MAPPER.get(closestNpc);
                if (pickupItem != null && pickupItem.getCollectedBy() != null) {
                    return;
                }
                if (pickupItem != null) {
                    pickupItem.setCollectedBy(player);
                }
                if (audioService != null) audioService.playSound(SoundAsset.PICKUP);
                Inventory inventory = Inventory.MAPPER.get(player);
                if (inventory != null) {
                    if ("Gold Key".equalsIgnoreCase(npc.getName())) {
                        inventory.addItem(Item.Type.GOLD_KEY, 1);
                        if (viewModel != null) {
                            viewModel.updateInventory(inventory);
                            viewModel.showFloatingText("[GOLD]Picked up Golden Key! Return north to the Village Chief![]",
                                playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                        }
                        QuestManager.INSTANCE.checkGoldKeyPickup(player);
                    } else {
                        if (!QuestManager.INSTANCE.isForestKeyCollected()) {
                            inventory.addItem(Item.Type.SILVER_KEY, 1);
                            QuestManager.INSTANCE.onForestKeyCollected(player);
                            if (viewModel != null) {
                                viewModel.updateInventory(inventory);
                                int count = countRelics(inventory);
                                viewModel.showFloatingText("[GOLD]Found Silver Key (" + count + "/3 relics)![]",
                                    playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                            }
                        }
                    }
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && npc.getName() != null && npc.getName().startsWith("WEAPON_")) {
                if (audioService != null) audioService.playSound(SoundAsset.PICKUP);
                CombatState combatState = CombatState.MAPPER.get(player);
                if (combatState != null) {
                    Weapon unlocked = ItemSystem.weaponForItemName(npc.getName());
                    if (unlocked != null) {
                        boolean newlyUnlocked = combatState.unlockWeapon(unlocked);
                        if (newlyUnlocked) {
                            viewModel.showFloatingText("[YELLOW]Acquired " + unlocked.displayName + "! Press V to switch.[]",
                                playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                        } else {
                            viewModel.showFloatingText("Already have " + unlocked.displayName + "!",
                                playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                        }
                        QuestManager.INSTANCE.checkWeaponPickup(player);
                        viewModel.updateCombatState(combatState);
                    }
                }
                Respawnable respawnable = closestNpc.getComponent(Respawnable.class);
                if (respawnable != null) {
                    RespawnState.getInstance().registerDeath(respawnable.getEntityId(), respawnable.getRespawnTimeSec());
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            activeNpcEntity = closestNpc;
            Move move = Move.MAPPER.get(player);
            if (move != null) {
                move.getDirection().setZero();
            }

            // Update dialogue based on Quest progress before showing
            QuestManager.INSTANCE.onTalkToNpc(activeNpcEntity, player);

            npc.resetDialogue();
            displayNpcDialogue(activeNpcEntity, npc);
        }
    }

    private void handleChestInteraction(Entity player, Entity closestChest) {
        Chest chest = Chest.MAPPER.get(closestChest);
        boolean guardianCache = "GUARDIAN_CACHE".equals(chest.getLootType());
        if (guardianCache && !QuestManager.INSTANCE.claimGuardianCache(player)) return;
        chest.setOpen(true);

        Respawnable respawnable = closestChest.getComponent(Respawnable.class);
        if (respawnable != null) {
            RespawnState.getInstance().registerDeath(respawnable.getEntityId(), respawnable.getRespawnTimeSec());
        }

        Graphic graphic = Graphic.MAPPER.get(closestChest);
        if (graphic != null && chest.getOpenRegion() != null) {
            graphic.setRegion(chest.getOpenRegion());
        }
        if (audioService != null) {
            audioService.playSound(SoundAsset.PICKUP);
        }

        if (guardianCache) return;
        Tiled tiled = Tiled.MAPPER.get(closestChest);
        boolean isChest2 = tiled != null && tiled.getMapObjectRef() != null
            && "chest2".equalsIgnoreCase(tiled.getMapObjectRef().getName());
        if (isChest2 && configurator != null) {
            configurator.spawnChest2Skulls();
        }

        Transform chestTransform = Transform.MAPPER.get(closestChest);
        float fx = chestTransform != null ? chestTransform.getPosition().x : 0f;
        float fy = chestTransform != null ? chestTransform.getPosition().y + 1f : 1f;
        String lootType = chest.getLootType();

        if (lootType != null && lootType.startsWith("WEAPON_")) {
            CombatState combatState = CombatState.MAPPER.get(player);
            if (combatState != null) {
                Weapon unlocked = ItemSystem.weaponForItemName(lootType);
                if (unlocked != null) {
                    boolean newlyUnlocked = combatState.unlockWeapon(unlocked);
                    if (viewModel != null) {
                        if (newlyUnlocked) {
                            viewModel.showFloatingText("[YELLOW]Received: " + unlocked.displayName + "![]", fx, fy);
                        } else {
                            viewModel.showFloatingText("Already have " + unlocked.displayName + "!", fx, fy);
                        }
                    }
                    QuestManager.INSTANCE.checkWeaponPickup(player);
                    if (viewModel != null) {
                        viewModel.updateCombatState(combatState);
                    }
                }
            }
        } else if ("EXPLOSION".equalsIgnoreCase(lootType)
            || "BOMB".equalsIgnoreCase(lootType)
            || "TRAP".equalsIgnoreCase(lootType)) {
            if (audioService != null) {
                audioService.playSound(SoundAsset.TRAP);
            }
            float dmg = chest.getTrapDamage();
            if (viewModel != null) {
                String trapMsg = isChest2
                    ? "[RED]Trap chest! Skulls ambush you (-" + (int) dmg + " HP)![]"
                    : "[RED]Trap chest! -" + (int) dmg + " HP[]";
                viewModel.showFloatingText(trapMsg, fx, fy);
            }

            Damaged currentDamage = Damaged.MAPPER.get(player);
            if (currentDamage != null) {
                currentDamage.addDamage(dmg);
            } else {
                player.add(new Damaged(dmg, closestChest));
            }
        } else if (lootType != null) {
            try {
                Item.Type type = Item.Type.valueOf(lootType);
                Inventory inventory = Inventory.MAPPER.get(player);
                if (inventory != null) {
                    if (type == Item.Type.SILVER_KEY) {
                        if (QuestManager.INSTANCE.isForestKeyCollected()) {
                            if (viewModel != null) {
                                viewModel.showFloatingText("[YELLOW]This chest is already empty.[]", fx, fy);
                            }
                        } else {
                            inventory.addItem(type, 1);
                            QuestManager.INSTANCE.onForestKeyCollected(player);
                            if (viewModel != null) {
                                int count = countRelics(inventory);
                                viewModel.showFloatingText("[GOLD]Found Silver Key (" + count + "/3 relics)![]", fx, fy);
                                viewModel.updateInventory(inventory);
                            }
                        }
                    } else {
                        inventory.addItem(type, 1);
                        if (viewModel != null) {
                            viewModel.showFloatingText("+1 " + formatItemDisplayName(type), fx, fy);
                            viewModel.updateInventory(inventory);
                        }
                    }
                }
            } catch (Exception e) {
                if (Gdx.app != null) {
                    Gdx.app.error("ControllerSystem", "Invalid loot type in chest: " + lootType);
                }
            }
        }
    }

    private static int countRelics(Inventory inventory) {
        return QuestManager.INSTANCE.countForestRelics(inventory);
    }

    private static String formatItemDisplayName(Item.Type type) {
        if (type == null) return "Item";
        return switch (type) {
            case COIN -> "Coin";
            case SILVER_COIN -> "Silver Coin";
            case SILVER_CUP -> "Silver Cup";
            case SILVER_KEY -> "Silver Key";
            case GOLD_KEY -> "Golden Key";
            case POTION_HEALTH -> "Health Potion";
            case HEART_CONTAINER -> "Heart Container";
            case JUNGLE_MAP_KEY -> "Jungle Pass";
            case MAGIC_SHARD -> "Magic Shard";
            default -> type.name().replace('_', ' ');
        };
    }

    private void displayNpcDialogue(Entity npcEntity, Npc npc) {
        String rawLine = npc.getCurrentLine();
        String cleanLine = rawLine;
        Animation2D.AnimationType animType = Animation2D.AnimationType.IDLE;

        if (rawLine.startsWith("[")) {
            int closeBracket = rawLine.indexOf("]");
            if (closeBracket > 0) {
                String tag = rawLine.substring(1, closeBracket).toUpperCase();
                try {
                    animType = Animation2D.AnimationType.valueOf(tag);
                    cleanLine = rawLine.substring(closeBracket + 1);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        Animation2D animation2D = Animation2D.MAPPER.get(npcEntity);
        if (animation2D != null) {
            animation2D.setType(animType);
        }

        // Parse speaker prefix (e.g. "Player: ...", "Blacksmith: ...", "Fisherman: ...")
        String displayName = npc.getName();
        String facesetPath = npc.getFacesetPath();

        if (cleanLine.startsWith("Player:") || cleanLine.startsWith("Player :")) {
            displayName = "Player";
            facesetPath = "ui/player_faceset.png";
            int colonIndex = cleanLine.indexOf(":");
            cleanLine = cleanLine.substring(colonIndex + 1).trim();
        } else if (cleanLine.startsWith("Youth:") || cleanLine.startsWith("Youth :")) {
            displayName = "Player";
            facesetPath = "ui/player_faceset.png";
            int colonIndex = cleanLine.indexOf(":");
            cleanLine = cleanLine.substring(colonIndex + 1).trim();
        } else if (cleanLine.startsWith("Blacksmith:") || cleanLine.startsWith("Blacksmith :")) {
            displayName = "Blacksmith";
            int colonIndex = cleanLine.indexOf(":");
            cleanLine = cleanLine.substring(colonIndex + 1).trim();
        } else if (cleanLine.startsWith("Fisherman:") || cleanLine.startsWith("Fisherman :")) {
            displayName = "Fisherman";
            int colonIndex = cleanLine.indexOf(":");
            cleanLine = cleanLine.substring(colonIndex + 1).trim();
        }

        // Normalize display name for UI
        displayName = displaySpeakerName(displayName);

        viewModel.showDialogue(displayName, cleanLine, facesetPath);
    }

    public static String displaySpeakerName(String npcName) {
        if (npcName == null || npcName.isBlank()) {
            return "Villager";
        }
        if ("black_smith".equalsIgnoreCase(npcName)) return "Blacksmith";
        if ("fisher_man".equalsIgnoreCase(npcName)) return "Fisherman";
        if ("tho_san".equalsIgnoreCase(npcName)) return "Hunter";
        if ("truong_lang".equalsIgnoreCase(npcName)) return "Village Chief";
        if ("monk".equalsIgnoreCase(npcName)) return "Monk";
        if ("old man".equalsIgnoreCase(npcName)) return "Elder";
        if ("villager".equalsIgnoreCase(npcName) || "minhbeo".equalsIgnoreCase(npcName)) return "Villager";
        if ("forest_spirit".equalsIgnoreCase(npcName)) return "Forest Spirit";
        if ("fighterwhite".equalsIgnoreCase(npcName) || "fighter_white".equalsIgnoreCase(npcName)) return "Fighter White";
        return npcName.replace('_', ' ');
    }

    // =========================================================================
    // Utility
    // =========================================================================

    private static Vector2 setDirectionVector(FacingDirection dir, Vector2 out) {
        return switch (dir) {
            case UP    -> out.set(0f,  1f);
            case DOWN  -> out.set(0f, -1f);
            case LEFT  -> out.set(-1f, 0f);
            case RIGHT -> out.set(1f,  0f);
        };
    }

    private static Vector2 directionVector(FacingDirection dir) {
        return setDirectionVector(dir, new Vector2());
    }
}
