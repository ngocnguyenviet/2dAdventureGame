package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.ScarecrowComponent;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.ui.model.GameViewModel;

public class DamagedSystem extends IteratingSystem {
    private static final int GREEN_TOWER_TILE_ID = 15;
    private static final int BOSS_TILE_ID = 16;

    private final GameViewModel viewModel;

    public DamagedSystem(GameViewModel viewModel) {
        super(Family.all(Damaged.class).get());
        this.viewModel = viewModel;
    }

    private boolean areTowersAlive() {
        ImmutableArray<Entity> entities = getEngine().getEntitiesFor(
            Family.all(Tiled.class, Life.class).get()
        );
        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (Dead.MAPPER.has(e)) {
                continue;
            }
            Tiled tiled = Tiled.MAPPER.get(e);
            if (tiled != null && tiled.getTileId() == GREEN_TOWER_TILE_ID) {
                Life life = Life.MAPPER.get(e);
                if (life != null && life.getLife() > 0f) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Damaged damaged = Damaged.MAPPER.get(entity);
        entity.remove(Damaged.class);
        if (damaged == null || Dead.MAPPER.has(entity)) {
            return;
        }

        Life life = Life.MAPPER.get(entity);
        ScarecrowComponent scarecrow = ScarecrowComponent.MAPPER.get(entity);
        if (scarecrow != null && (life == null || life.getLife() > 0f)) {
            Entity source = damaged.getSourceEntity();
            if (source == null || Player.MAPPER.has(source)) {
                ScarecrowPuzzleManager.INSTANCE.onScarecrowHit(scarecrow.getIndex(), getEngine());
            }
            return;
        }

        if (life == null || life.getLife() <= 0f) {
            return;
        }

        Tiled tiled = Tiled.MAPPER.get(entity);
        if (tiled != null && tiled.getTileId() == BOSS_TILE_ID && areTowersAlive()) {
            // Boss is immune while any green tower remains alive
            Transform transform = Transform.MAPPER.get(entity);
            Entity source = damaged.getSourceEntity();
            boolean sourceIsPlayer = source != null && Player.MAPPER.has(source);
            if (transform != null && sourceIsPlayer && viewModel != null) {
                float x = transform.getPosition().x + transform.getSize().x * 0.5f;
                float y = transform.getPosition().y;
                viewModel.playerDamage(0, x, y);
            }
            return;
        }

        life.addLife(-damaged.getDamage());
        if (Player.MAPPER.has(entity) && viewModel != null) {
            viewModel.updateLifeInfo(life.getMaxLife(), Math.max(0f, life.getLife()));
        }

        Transform transform = Transform.MAPPER.get(entity);
        // Only show floating damage text when source is the player
        Entity source = damaged.getSourceEntity();
        boolean sourceIsPlayer = source != null && Player.MAPPER.has(source);
        if (transform != null && sourceIsPlayer && viewModel != null) {
            float x = transform.getPosition().x + transform.getSize().x * 0.5f;
            float y = transform.getPosition().y;
            viewModel.playerDamage((int) damaged.getDamage(), x, y);
        }
    }
}
