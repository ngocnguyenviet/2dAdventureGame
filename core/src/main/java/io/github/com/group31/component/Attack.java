package io.github.com.group31.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.math.MathUtils;
import io.github.com.group31.asset.SoundAsset;

public class Attack implements Component {
    public static final ComponentMapper<Attack> MAPPER = ComponentMapper.getFor(Attack.class);

    public enum Mode {
        NONE,
        MELEE,
        RANGED
    }

    private float damage;
    private float damageDelay;
    private float attackTimer;
    private SoundAsset sfx;
    private Mode activeMode;
    private boolean startPending;
    private int sequence;

    public int getSequence() { return sequence; }

    public Attack(float damage, float damageDelay, SoundAsset sfx) {
        this.damage = damage;
        this.damageDelay = damageDelay;
        this.sfx = sfx;
        this.attackTimer = 0f;
        this.activeMode = Mode.NONE;
        this.startPending = false;
    }

    public boolean canAttack() {
        return this.attackTimer == 0f;
    }

    public boolean isAttacking() {
        return this.attackTimer > 0f;
    }

    public boolean hasAttackStarted() {
        return this.startPending
            || (this.attackTimer > 0f && MathUtils.isEqual(this.attackTimer, this.damageDelay, 0.0001f));
    }

    public boolean consumeAttackStart() {
        if (!this.startPending) {
            return false;
        }
        this.startPending = false;
        return true;
    }

    public void startAttack() {
        startMeleeAttack();
    }

    public void startMeleeAttack() {
        startTimedAttack(Mode.MELEE);
    }

    public void startRangedAttack() {
        startTimedAttack(Mode.RANGED);
    }

    private void startTimedAttack(Mode mode) {
        if (this.damageDelay <= 0f) {
            this.attackTimer = 0f;
            this.activeMode = Mode.NONE;
            this.startPending = false;
            return;
        }
        this.attackTimer = this.damageDelay;
        this.activeMode = mode;
        this.startPending = true;
        sequence++;
    }

    public void finishAttack() {
        this.attackTimer = 0f;
        this.activeMode = Mode.NONE;
        this.startPending = false;
    }

    public void cancelAttack() {
        finishAttack();
    }

    public void decAttackTimer(float deltaTime) {
        if (deltaTime <= 0f) {
            return;
        }
        attackTimer = Math.max(0f, attackTimer - deltaTime);
    }

    public Mode getActiveMode() {
        return activeMode;
    }

    public boolean isMeleeAttack() {
        return this.activeMode == Mode.MELEE;
    }

    public boolean isRangedAttack() {
        return this.activeMode == Mode.RANGED;
    }

    public float getDamage() {
        return damage;
    }

    public float getDamageDelay() {
        return damageDelay;
    }

    public SoundAsset getSfx() {
        return sfx;
    }
}
