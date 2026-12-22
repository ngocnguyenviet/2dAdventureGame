package io.github.com.group31.system;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.utils.Array;
import io.github.com.group31.ai.AnimationState;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Fsm;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.ui.model.GameViewModel;

/**
 * DeadSystem: waits for dead enemy's death animation to finish,
 * awards XP and death side-effects once, then removes the entity or
 * transitions persistent ruined structures out of death handling permanently.
 */
public class DeadSystem extends IteratingSystem {
    private static final float REMOVAL_DELAY = 1.5f;
    private static final int SLIME_TILE_ID = 9;
    private static final int GREEN_TOWER_TILE_ID = 15;
    private static final int BOSS_TILE_ID = 16;

    private final GameViewModel viewModel;
    private final Array<Entity> toRemove = new Array<>();
    private final Array<Entity> toFinalizeTowers = new Array<>();
    private ImmutableArray<Entity> playerEntities;

    public DeadSystem(GameViewModel viewModel) {
        super(Family.all(Dead.class).get());
        this.viewModel = viewModel;
    }

    @Override
    public void addedToEngine(Engine engine) {
        super.addedToEngine(engine);
        playerEntities = engine.getEntitiesFor(Family.all(Player.class, Experience.class).get());
    }

    @Override
    public void removedFromEngine(Engine engine) {
        super.removedFromEngine(engine);
        playerEntities = null;
        toRemove.clear();
        toFinalizeTowers.clear();
    }

    @Override
    public void update(float deltaTime) {
        toRemove.clear();
        toFinalizeTowers.clear();
        super.update(deltaTime);

        for (int i = 0; i < toFinalizeTowers.size; i++) {
            finalizeRuinedTower(toFinalizeTowers.get(i));
        }
        toFinalizeTowers.clear();

        for (int i = 0; i < toRemove.size; i++) {
            getEngine().removeEntity(toRemove.get(i));
        }
        toRemove.clear();
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Dead dead = Dead.MAPPER.get(entity);
        if (dead == null || dead.isResolved()) {
            return;
        }
        dead.incTimer(deltaTime);

        Animation2D anim = Animation2D.MAPPER.get(entity);
        boolean animDone = (anim == null) || (anim.getAnimation() == null) || anim.isFinished();

        if (animDone && dead.getTimer() >= REMOVAL_DELAY) {
            // Không xóa Player — Player chết được xử lý bởi Game Over screen
            if (Player.MAPPER.has(entity)) {
                return;
            }

            dead.markResolved();

            // Award XP to player once
            Experience enemyXp = Experience.MAPPER.get(entity);
            if (enemyXp != null && enemyXp.getXpReward() > 0 && playerEntities != null && playerEntities.size() > 0) {
                Entity playerEntity = playerEntities.first();
                Experience playerXp = Experience.MAPPER.get(playerEntity);
                if (playerXp != null) {
                    boolean leveledUp = playerXp.addXp(enemyXp.getXpReward());
                    if (viewModel != null) {
                        viewModel.updateXpInfo(playerXp.getXp(), playerXp.getXpToNextLevel(), playerXp.getLevel(), leveledUp);
                    }
                }
            }

            // If it is a green tower, keep it on the map permanently as a ruined structure.
            Tiled tiled = Tiled.MAPPER.get(entity);
            if (isGreenTower(tiled)) {
                toFinalizeTowers.add(entity);
                return;
            }

            if (isGiantBlueSamurai(tiled)) {
                removeStoneBlockGates();
            }
            if (tiled != null && tiled.getTileId() == SLIME_TILE_ID) {
                io.github.com.group31.quest.QuestManager.INSTANCE.onSlimeDefeated();
            }

            toRemove.add(entity);
        }
    }

    private void finalizeRuinedTower(Entity entity) {
        Animation2D anim = Animation2D.MAPPER.get(entity);
        if (anim != null) {
            if (anim.getType() != Animation2D.AnimationType.DEAD) {
                anim.setType(Animation2D.AnimationType.DEAD);
            }
            anim.setPlayMode(Animation.PlayMode.NORMAL);
        }
        Fsm fsm = Fsm.MAPPER.get(entity);
        if (fsm != null && fsm.getAnimationFsm().getCurrentState() != AnimationState.DEAD) {
            fsm.getAnimationFsm().changeState(AnimationState.DEAD);
        }
        entity.remove(Damaged.class);
        entity.remove(Experience.class);
        entity.remove(Life.class);
        entity.remove(Dead.class);
    }

    private static boolean isGreenTower(Tiled tiled) {
        if (tiled == null) {
            return false;
        }
        if (tiled.getTileId() == GREEN_TOWER_TILE_ID) {
            return true;
        }
        if (tiled.getMapObjectRef() != null) {
            String name = tiled.getMapObjectRef().getName();
            return name != null && name.contains("green_tower");
        }
        return false;
    }

    private static boolean isGiantBlueSamurai(Tiled tiled) {
        if (tiled == null) {
            return false;
        }
        if (tiled.getTileId() == BOSS_TILE_ID) {
            return true;
        }
        return tiled.getMapObjectRef() != null && "GiantBlueSamurai".equals(tiled.getMapObjectRef().getName());
    }

    private void removeStoneBlockGates() {
        ImmutableArray<Entity> entities = getEngine().getEntitiesFor(Family.all(Tiled.class).get());
        int removedCount = 0;
        for (int i = 0; i < entities.size(); i++) {
            Entity entity = entities.get(i);
            Tiled tiled = Tiled.MAPPER.get(entity);
            if (tiled != null && tiled.getMapObjectRef() != null
                && "stone_block_gate".equals(tiled.getMapObjectRef().getName())) {
                toRemove.add(entity);
                removedCount++;
            }
        }
        if (Gdx.app != null) {
            Gdx.app.log("DeadSystem", "GiantBlueSamurai defeated! Removed " + removedCount + " stone block gates.");
        }
    }
}
