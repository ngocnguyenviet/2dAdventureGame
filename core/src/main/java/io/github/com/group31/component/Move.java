package io.github.com.group31.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.math.Vector2;

public class Move implements Component {
    public static final ComponentMapper<Move> MAPPER = ComponentMapper.getFor(Move.class);
    private static final float TIMER_EPSILON = 1e-5f;

    private float maxSpeed;
    private final Vector2 direction;
    private boolean isRooted;
    private final Vector2 dashDirection;
    private float dashTimer;
    private float dashCooldown;
    private float dashSpeed;

    public Move(float maxSpeed) {
        this.maxSpeed = maxSpeed;
        this.direction = new Vector2();
        this.dashDirection = new Vector2();
        this.dashTimer = 0f;
        this.dashCooldown = 0f;
        this.dashSpeed = 0f;
    }

    public float getMaxSpeed() {
        return maxSpeed;
    }

    public Vector2 getDirection() {
        return direction;
    }

    public void setRooted(boolean rooted) {
        this.isRooted = rooted;
    }

    public boolean isRooted() {
        return isRooted;
    }

    public boolean isDashing() {
        return dashTimer > 0f;
    }

    public boolean canDash() {
        return !isRooted && dashTimer <= 0f && dashCooldown <= 0f;
    }

    public Vector2 getDashDirection() {
        return dashDirection;
    }

    public float getDashTimer() {
        return dashTimer;
    }

    public float getDashCooldown() {
        return dashCooldown;
    }

    public float getDashSpeed() {
        return dashSpeed;
    }

    public boolean startDash(float dirX, float dirY, float speed, float duration, float cooldown) {
        if (!canDash() || speed <= 0f || duration <= 0f) {
            return false;
        }
        dashDirection.set(dirX, dirY);
        if (dashDirection.isZero()) {
            return false;
        }
        dashDirection.nor();
        this.dashSpeed = speed;
        this.dashTimer = duration;
        this.dashCooldown = Math.max(0f, cooldown);
        return true;
    }

    public void decDashTimer(float deltaTime) {
        if (deltaTime <= 0f || dashTimer <= 0f) {
            return;
        }
        dashTimer -= deltaTime;
        if (dashTimer <= TIMER_EPSILON) {
            stopDash();
        }
    }

    public void decDashCooldown(float deltaTime) {
        if (deltaTime <= 0f || dashCooldown <= 0f) {
            return;
        }
        dashCooldown -= deltaTime;
        if (dashCooldown <= TIMER_EPSILON) {
            dashCooldown = 0f;
        }
    }

    public void stopDash() {
        this.dashTimer = 0f;
        this.dashSpeed = 0f;
        this.dashDirection.setZero();
    }

    public void resetDash() {
        stopDash();
        this.dashCooldown = 0f;
    }
}
