package io.github.com.group31.puzzle;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.ui.model.GameViewModel;

/**
 * Manages the Jungle 2 scarecrow puzzle (scarecrow_1 -> 1, scarecrow_2 -> 2, scarecrow_3 -> 3)
 * and the reveal/claim lifecycle of the Silver Cup without retaining stale entity references
 * across map transitions or reloads.
 */
public class ScarecrowPuzzleManager {
    public static final ScarecrowPuzzleManager INSTANCE = new ScarecrowPuzzleManager();

    private int hits1 = 0;
    private int hits2 = 0;
    private int hits3 = 0;
    private boolean solved = false;
    private boolean silverCupCollected = false;

    private Entity silverCupEntity = null;
    private Engine activeEngine = null;
    private GameViewModel viewModel = null;

    private ScarecrowPuzzleManager() {
    }

    /** Full reset for New Game or clean test setup. */
    public void reset() {
        hits1 = 0;
        hits2 = 0;
        hits3 = 0;
        solved = false;
        silverCupCollected = false;
        detachScene();
    }

    /**
     * Detaches transient scene/entity references when leaving Jungle 2 or hiding GameScreen
     * while preserving puzzle counters and solved/claimed progress.
     */
    public void detachScene() {
        silverCupEntity = null;
        activeEngine = null;
    }

    public void setViewModel(GameViewModel viewModel) {
        this.viewModel = viewModel;
    }

    public void restoreState(int hits1, int hits2, int hits3, boolean solved, boolean silverCupCollected) {
        this.hits1 = clamp(hits1, 0, 1);
        this.hits2 = clamp(hits2, 0, 2);
        this.hits3 = clamp(hits3, 0, 3);
        this.silverCupCollected = silverCupCollected;
        this.solved = solved || silverCupCollected || (this.hits1 == 1 && this.hits2 == 2 && this.hits3 == 3);
        if (this.solved) {
            this.hits1 = 1;
            this.hits2 = 2;
            this.hits3 = 3;
        }
    }

    public void markSolvedAndClaimed() {
        this.hits1 = 1;
        this.hits2 = 2;
        this.hits3 = 3;
        this.solved = true;
        this.silverCupCollected = true;
        removeRegisteredCupIfPresent();
    }

    public void registerSilverCup(Entity entity) {
        registerSilverCup(entity, null);
    }

    public void registerSilverCup(Entity entity, Engine engine) {
        this.silverCupEntity = entity;
        this.activeEngine = engine;
        if (entity == null) {
            return;
        }
        if (silverCupCollected) {
            removeRegisteredCupIfPresent();
            return;
        }
        if (solved) {
            applyCupVisibility(true);
        } else {
            applyCupVisibility(false);
        }
    }

    private void removeRegisteredCupIfPresent() {
        if (silverCupEntity != null) {
            applyCupVisibility(false);
            if (activeEngine != null && activeEngine.getEntities().contains(silverCupEntity, true)) {
                activeEngine.removeEntity(silverCupEntity);
            }
            silverCupEntity = null;
        }
    }

    private boolean isRegisteredCupLive() {
        if (silverCupEntity == null) {
            return false;
        }
        if (activeEngine != null && !activeEngine.getEntities().contains(silverCupEntity, true)) {
            silverCupEntity = null;
            return false;
        }
        return true;
    }

    private void applyCupVisibility(boolean visible) {
        if (!isRegisteredCupLive()) {
            return;
        }
        Graphic g = Graphic.MAPPER.get(silverCupEntity);
        if (g != null) {
            g.getColor().a = visible ? 1f : 0f;
        }
        Physic p = Physic.MAPPER.get(silverCupEntity);
        if (p != null && p.getBody() != null) {
            p.getBody().setActive(visible);
        }
    }

    public void showSilverCup() {
        showSilverCup(true);
    }

    private void showSilverCup(boolean announce) {
        if (silverCupCollected || !isRegisteredCupLive()) {
            return;
        }
        applyCupVisibility(true);
        if (announce && viewModel != null) {
            float cx = 0f;
            float cy = 0f;
            Transform transform = Transform.MAPPER.get(silverCupEntity);
            if (transform != null) {
                cx = transform.getPosition().x;
                cy = transform.getPosition().y + 1f;
            } else {
                Tiled tiled = Tiled.MAPPER.get(silverCupEntity);
                if (tiled != null && tiled.getMapObjectRef() != null) {
                    cx = tiled.getMapObjectRef().getProperties().get("x", 0f, Float.class) * io.github.com.group31.GdxGame.UNIT_SCALE;
                    cy = tiled.getMapObjectRef().getProperties().get("y", 0f, Float.class) * io.github.com.group31.GdxGame.UNIT_SCALE + 1f;
                }
            }
            viewModel.showFloatingText("[GOLD]Trial of Wisdom solved! Silver Cup appeared in the clearing![]", cx, cy);
        }
    }

    public boolean isSilverCupCollectible(Entity entity) {
        if (!solved || silverCupCollected || entity == null) {
            return false;
        }
        if (silverCupEntity != null && silverCupEntity != entity) {
            return false;
        }
        return true;
    }

    public void onSilverCupCollected(Entity collectedEntity) {
        this.silverCupCollected = true;
        this.solved = true;
        this.hits1 = 1;
        this.hits2 = 2;
        this.hits3 = 3;
        if (this.silverCupEntity == collectedEntity) {
            this.silverCupEntity = null;
        }
    }

    public int getHits(int index) {
        return switch (index) {
            case 1 -> hits1;
            case 2 -> hits2;
            case 3 -> hits3;
            default -> 0;
        };
    }

    public void onScarecrowHit(int index, Engine engine) {
        if (solved) return;

        if (index == 1) {
            hits1 = (hits1 + 1) % 2; // wraps 0 -> 1 -> 0
        } else if (index == 2) {
            hits2 = (hits2 + 1) % 3; // wraps 0 -> 1 -> 2 -> 0
        } else if (index == 3) {
            hits3 = (hits3 + 1) % 4; // wraps 0 -> 1 -> 2 -> 3 -> 0
        } else {
            return;
        }

        if (activeEngine == null && engine != null) {
            activeEngine = engine;
        }

        if (viewModel != null) {
            viewModel.scarecrowHitsChanged(index, getHits(index));
        }

        if (hits1 == 1 && hits2 == 2 && hits3 == 3) {
            solved = true;
            showSilverCup(true);
        }
    }

    public boolean isSolved() {
        return solved;
    }

    public boolean isSilverCupCollected() {
        return silverCupCollected;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }
}
