package io.github.com.group31.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.ComponentMapper;

/**
 * Marker component — entity has died and is pending removal.
 */
public class Dead implements Component {
    public static final ComponentMapper<Dead> MAPPER = ComponentMapper.getFor(Dead.class);

    private float timer;
    private boolean resolved;

    public Dead() {
        this.timer = 0f;
        this.resolved = false;
    }

    public void incTimer(float deltaTime) {
        this.timer += deltaTime;
    }

    public float getTimer() {
        return timer;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void markResolved() {
        this.resolved = true;
    }
}
