package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Physic;

public class PhysicMoveSystem extends IteratingSystem {
    private static final Vector2 TMP_VEC2 = new Vector2();

    public PhysicMoveSystem() {
        super(Family.all(Physic.class, Move.class).get());
    }

    @Override
    public void update(float deltaTime) {
        if (getEngine() != null && getEngine().getSystem(PhysicSystem.class) != null) {
            // Driven per fixed physics step by PhysicSystem so motion and dashes are framerate-independent.
            return;
        }
        stepPhysics(deltaTime);
    }

    public void stepPhysics(float stepDelta) {
        super.update(stepDelta);
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Move move = Move.MAPPER.get(entity);
        Physic physic = Physic.MAPPER.get(entity);
        Body body = physic.getBody();

        move.decDashCooldown(deltaTime);

        if (Dead.MAPPER.has(entity) || move.isRooted()) {
            if (move.isDashing()) {
                move.stopDash();
            }
            body.setLinearVelocity(0f, 0f);
            return;
        }

        if (move.isDashing()) {
            Vector2 dashDir = move.getDashDirection();
            float dashSpeed = move.getDashSpeed();
            body.setLinearVelocity(dashDir.x * dashSpeed, dashDir.y * dashSpeed);
            move.decDashTimer(deltaTime);
            return;
        }

        if (move.getDirection().isZero()) {
            // no direction given -> stop movement
            body.setLinearVelocity(0f, 0f);
            return;
        }

        float maxSpeed = move.getMaxSpeed();
        TMP_VEC2.set(move.getDirection()).nor();
        body.setLinearVelocity(maxSpeed * TMP_VEC2.x, maxSpeed * TMP_VEC2.y);
    }
}
