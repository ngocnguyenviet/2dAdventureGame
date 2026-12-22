package io.github.com.group31.system;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.FixtureDef;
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
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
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
import io.github.com.group31.component.Transform;
import io.github.com.group31.input.Command;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.screen.MenuScreen;
import io.github.com.group31.ui.model.GameViewModel;

import java.util.List;

public class ControllerSystem extends IteratingSystem {
    private static final float POTION_HEAL_AMOUNT = 4f;

    /** Thời gian Dash: thời lượng, tốc độ, cooldown */
    private static final float DASH_DURATION   = 0.25f;
    private static final float DASH_SPEED      = 10f;
    private static final float DASH_COOLDOWN   = 1.0f;

    /** Tầm auto-aim của phép (tính bằng game units = tiles). */
    private static final float AUTO_AIM_RANGE  = 6f;

    private final GdxGame game;
    private final AudioService audioService;
    private final GameViewModel viewModel;
    private final World physicWorld;
    private final AssetService assetService;
    private final KeyboardController keyboardController;
    private final Vector2 tmpDir = new Vector2();
    private ImmutableArray<Entity> npcEntities;
    private Entity activeNpcEntity = null;
    private boolean wasInModal = false;

    public ControllerSystem(GdxGame game, AudioService audioService,
                            GameViewModel viewModel, World physicWorld,
                            AssetService assetService) {
        this(game, audioService, viewModel, physicWorld, assetService, null);
    }

    public ControllerSystem(GdxGame game, AudioService audioService,
                            GameViewModel viewModel, World physicWorld,
                            AssetService assetService, KeyboardController keyboardController) {
        super(Family.all(Controller.class).get());
        this.game               = game;
        this.audioService       = audioService;
        this.viewModel          = viewModel;
        this.physicWorld        = physicWorld;
        this.assetService       = assetService;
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
     * Processes input commands for the entity, handling movement and actions.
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
                if (command == Command.TOGGLE_MENU || command == Command.CANCEL) {
                    viewModel.toggleMenu();
                    onModalBoundary(entity, controller);
                    wasInModal = false;
                    break;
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

        // Floating text thông báo tên vũ khí
        Transform t = Transform.MAPPER.get(entity);
        if (t != null) {
            float x = t.getPosition().x + t.getSize().x * 0.5f;
            float y = t.getPosition().y + t.getSize().y;
            viewModel.showFloatingText("[CYAN]" + w.displayName + "[]", x, y);
        }
        viewModel.updateWeaponName(w.displayName);
    }

    // =========================================================================
    // Attack: cận chiến hoặc bắn đạn tuỳ vũ khí hiện tại
    // =========================================================================

    private void handleAttack(Entity entity) {
        Move move = Move.MAPPER.get(entity);
        if (move != null && move.isDashing()) return;

        CombatState cs = CombatState.MAPPER.get(entity);
        Weapon weapon = (cs != null) ? cs.getCurrentWeapon() : null;

        if (weapon == null || weapon.isMelee()) {
            // Cận chiến — dùng Attack component gốc
            startEntityAttack(entity);
        } else {
            // Bắn đạn
            fireProjectile(entity, weapon);
        }
    }

    private void startEntityAttack(Entity entity) {
        Attack attack = Attack.MAPPER.get(entity);
        if (attack != null && attack.canAttack()) {
            attack.startAttack();
        }
    }

    // =========================================================================
    // Projectile spawn
    // =========================================================================

    private void fireProjectile(Entity shooter, Weapon weapon) {
        ProjectileType projType = weapon.projectileType;
        if (projType == null) return;

        // Cooldown đơn giản: dùng Attack component của player
        Attack attack = Attack.MAPPER.get(shooter);
        if (attack != null && !attack.canAttack()) return;
        if (attack != null) attack.startAttack();

        // Xác định hướng bắn
        FacingDirection facing = Facing.MAPPER.get(shooter).getDirection();
        Vector2 dir = directionVector(facing);

        // Auto-aim cho Fireball
        if (projType.autoAim) {
            Vector2 aimTarget = findNearestEnemy(shooter);
            if (aimTarget != null) {
                Transform playerT = Transform.MAPPER.get(shooter);
                Vector2 origin = playerT.getPosition();
                dir = aimTarget.sub(origin).nor();
            }
        }

        // Vị trí xuất phát = tâm nhân vật
        Transform playerT = Transform.MAPPER.get(shooter);
        float spawnX = playerT.getPosition().x + playerT.getSize().x * 0.5f;
        float spawnY = playerT.getPosition().y + playerT.getSize().y * 0.5f;

        spawnProjectileEntity(shooter, projType, spawnX, spawnY, dir, weapon.damage);
    }

    private void spawnProjectileEntity(Entity owner, ProjectileType type,
                                       float x, float y,
                                       Vector2 dir, float damage) {
        Engine engine = getEngine();
        Entity entity = engine.createEntity();

        // --- Transform ---
        float size = 0.25f; // ~8px tại 32px/unit
        Transform transform = new Transform(
            new Vector2(x - size * 0.5f, y - size * 0.5f),
            1,                          // z-layer (trên mặt đất)
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,                         // rotationDeg
            0f                          // sortOffsetY
        );
        entity.add(transform);

        // --- Graphic: lấy region từ atlas ---
        TextureAtlas atlas = assetService.get(AtlasAsset.OBJECTS);
        TextureAtlas.AtlasRegion region = atlas.findRegion(type.atlasKey);
        if (region == null) region = atlas.findRegions(type.atlasKey).first();
        entity.add(new Graphic(region, Color.WHITE));

        // --- Attack (chứa damage) ---
        entity.add(new Attack(damage, 0f, null));

        // --- Projectile ---
        Projectile proj = new Projectile(owner, type);
        Vector2 vel = dir.nor().scl(type.speed);
        proj.getVelocity().set(vel);
        entity.add(proj);

        // --- Box2D body (sensor circle) ---
        BodyDef bDef = new BodyDef();
        bDef.type            = BodyDef.BodyType.DynamicBody;
        bDef.position.set(x, y);
        bDef.fixedRotation   = true;
        bDef.linearDamping   = 0f;
        Body body = physicWorld.createBody(bDef);
        body.setUserData(entity);

        CircleShape circle = new CircleShape();
        circle.setRadius(size * 0.5f);
        FixtureDef fDef = new FixtureDef();
        fDef.shape    = circle;
        fDef.isSensor = true;   // sensor: không đẩy vật lý, chỉ detect va chạm
        body.createFixture(fDef);
        circle.dispose();

        body.setLinearVelocity(vel.x, vel.y);
        entity.add(new Physic(body, new Vector2(body.getPosition())));

        engine.addEntity(entity);
    }

    // =========================================================================
    // Auto-aim: tìm kẻ địch gần nhất trong tầm AUTO_AIM_RANGE
    // =========================================================================

    private Vector2 findNearestEnemy(Entity shooter) {
        Transform shooterT = Transform.MAPPER.get(shooter);
        if (shooterT == null) return null;

        Vector2 origin = shooterT.getPosition();
        float minDist = AUTO_AIM_RANGE;
        Vector2 best  = null;

        for (Entity e : getEngine().getEntitiesFor(Family.all(Life.class, Transform.class).get())) {
            if (e == shooter) continue;
            if (Player.MAPPER.has(e)) continue; // không tự aim mình

            Transform t = Transform.MAPPER.get(e);
            float dist  = origin.dst(t.getPosition());
            if (dist < minDist) {
                minDist = dist;
                best    = new Vector2(t.getPosition().x + t.getSize().x * 0.5f,
                                      t.getPosition().y + t.getSize().y * 0.5f);
            }
        }
        return best;
    }

    // =========================================================================
    // Dash
    // =========================================================================

    private void startDash(Entity entity) {
        if (Dead.MAPPER.has(entity)) return;

        Move move = Move.MAPPER.get(entity);
        if (move == null || !move.canDash()) return;

        Attack attack = Attack.MAPPER.get(entity);
        if (attack != null && attack.isAttacking()) return;

        // Hướng dash = hướng đang chạy hoặc hướng nhìn nếu đứng yên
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
    // Helper: uống thuốc
    // =========================================================================

    private void usePotion(Entity entity) {
        Inventory inventory = Inventory.MAPPER.get(entity);
        Life life = Life.MAPPER.get(entity);
        if (inventory == null || life == null) return;

        if (inventory.getItemCount(Item.Type.POTION_HEALTH) <= 0) return;
        if (life.getLife() >= life.getMaxLife()) return;

        life.addLife(POTION_HEAL_AMOUNT);
        inventory.removeItem(Item.Type.POTION_HEALTH, 1);
        audioService.playSound(SoundAsset.HEAL);
        viewModel.updateLifeInfo(life.getMaxLife(), life.getLife());

        Transform transform = Transform.MAPPER.get(entity);
        if (transform != null) {
            float x = transform.getPosition().x + transform.getSize().x * 0.5f;
            float y = transform.getPosition().y + transform.getSize().y;
            viewModel.showFloatingText("[GREEN]+" + (int) POTION_HEAL_AMOUNT + " HP[]", x, y);
        }

        viewModel.updateInventory(
            inventory.getItemCount(Item.Type.POTION_HEALTH),
            inventory.getItemCount(Item.Type.COIN),
            inventory.getItemCount(Item.Type.KEY),
            inventory.getItemCount(Item.Type.GOLD_KEY),
            inventory.getItemCount(Item.Type.SILVER_KEY),
            inventory.getItemCount(Item.Type.SOOTHING_HERB),
            inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY)
        );
    }

    // =========================================================================
    // NPC Interaction (unchanged)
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

        Entity closestNpc = null;
        float minDistance = 1.5f;

        for (Entity npcEntity : getEngine().getEntitiesFor(Family.all(Npc.class, Transform.class).get())) {
            Transform npcTransform = Transform.MAPPER.get(npcEntity);
            float dist = playerTransform.getPosition().dst(npcTransform.getPosition());
            if (dist < minDistance) {
                minDistance = dist;
                closestNpc = npcEntity;
            }
        }

        if (closestNpc != null) {
            Npc npc = Npc.MAPPER.get(closestNpc);
            if (npc != null && "Heart Container".equalsIgnoreCase(npc.getName())) {
                audioService.playSound(SoundAsset.HEAL);
                Life life = Life.MAPPER.get(player);
                if (life != null) {
                    life.setMaxLife(life.getMaxLife() + 4);
                    life.addLife(4);
                    viewModel.updateLifeInfo(life.getMaxLife(), life.getLife());
                }
                viewModel.showFloatingText("[RED]+4 Max HP![]", 
                    playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);


                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && ("Gold Key".equalsIgnoreCase(npc.getName()) || "Silver Key".equalsIgnoreCase(npc.getName()))) {
                audioService.playSound(SoundAsset.PICKUP);
                Inventory inventory = Inventory.MAPPER.get(player);
                if (inventory != null) {
                    if ("Gold Key".equalsIgnoreCase(npc.getName())) {
                        inventory.addItem(Item.Type.GOLD_KEY, 1);
                        viewModel.showFloatingText("[GOLD]+1 Gold Key![]", 
                            playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                    } else {
                        inventory.addItem(Item.Type.SILVER_KEY, 1);
                        viewModel.showFloatingText("[LIGHT_GRAY]+1 Silver Key![]", 
                            playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                    }
                    viewModel.updateInventory(
                        inventory.getItemCount(Item.Type.POTION_HEALTH),
                        inventory.getItemCount(Item.Type.COIN),
                        inventory.getItemCount(Item.Type.KEY),
                        inventory.getItemCount(Item.Type.GOLD_KEY),
                        inventory.getItemCount(Item.Type.SILVER_KEY),
                        inventory.getItemCount(Item.Type.SOOTHING_HERB),
                        inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY)
                    );
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            if (npc != null && npc.getName() != null && npc.getName().startsWith("WEAPON_")) {
                audioService.playSound(SoundAsset.PICKUP);
                CombatState combatState = CombatState.MAPPER.get(player);
                if (combatState != null) {
                    io.github.com.group31.combat.Weapon unlocked = null;
                    if (npc.getName().endsWith("SWORD")) {
                        unlocked = io.github.com.group31.combat.Weapon.SWORD;
                    } else if (npc.getName().endsWith("BOW")) {
                        unlocked = io.github.com.group31.combat.Weapon.BOW;
                    } else if (npc.getName().endsWith("MAGIC_WAND")) {
                        unlocked = io.github.com.group31.combat.Weapon.MAGIC_WAND;
                    } else if (npc.getName().endsWith("RUSTY_SWORD")) {
                        unlocked = io.github.com.group31.combat.Weapon.RUSTY_SWORD;
                    }

                    if (unlocked != null) {
                        boolean newlyUnlocked = combatState.unlockWeapon(unlocked);
                        if (newlyUnlocked) {
                            viewModel.showFloatingText("[YELLOW]Nhận: " + unlocked.displayName + "![]", 
                                playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                            io.github.com.group31.quest.QuestManager.INSTANCE.checkWeaponPickup(player);
                        } else {
                            viewModel.showFloatingText("Đã có " + unlocked.displayName + "!", 
                                playerTransform.getPosition().x, playerTransform.getPosition().y + 1f);
                        }
                        
                        // Sync to viewModel
                        java.util.List<String> wNames = new java.util.ArrayList<>();
                        for (io.github.com.group31.combat.Weapon w : combatState.getUnlockedWeapons()) {
                            wNames.add(w.name());
                        }
                        viewModel.updateUnlockedWeapons(wNames);
                    }
                }
                getEngine().removeEntity(closestNpc);
                return;
            }

            activeNpcEntity = closestNpc;
            Move move = Move.MAPPER.get(player);
            if (move != null) {
                move.getDirection().setZero();
            }

            // Cập nhật dialogue của NPC dựa trên tiến trình Quest trước khi hiển thị
            io.github.com.group31.quest.QuestManager.INSTANCE.onTalkToNpc(activeNpcEntity, player);

            npc.resetDialogue();
            displayNpcDialogue(activeNpcEntity, npc);
        }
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

        viewModel.showDialogue(npc.getName(), cleanLine, npc.getFacesetPath());
    }

    // =========================================================================
    // Utility
    // =========================================================================

    /** Chuyển FacingDirection thành Vector2 đơn vị. */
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
