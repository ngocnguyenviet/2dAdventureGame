package io.github.com.group31.combat;

import com.badlogic.gdx.math.MathUtils;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Facing.FacingDirection;

/** Transient player motion. Positions are relative to the center of a 32 px player frame. */
public final class WeaponPose {
    private Weapon held;
    private int seenWeapons, sequence;
    private float clock, equipTime, attackTime = 1f;
    public Weapon pickup, holstered;
    public float pickupTime;
    public float x, y, angle, scale, flash, sweep;

    private static float ease(float t) {
        t = MathUtils.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    public void update(CombatState state, Attack attack, FacingDirection dir, boolean walking,
                       boolean hidden, float delta) {
        Weapon weapon = state.getCurrentWeapon();
        int count = state.getUnlockedWeapons().size();
        if (seenWeapons > 0 && count > seenWeapons) {
            pickup = state.getUnlockedWeapons().get(count - 1);
            pickupTime = 0f;
        }
        seenWeapons = count;
        pickupTime += delta;
        if (hidden || pickupTime >= .55f) pickup = null;

        if (held != weapon || hidden) {
            equipTime = held == null ? .2f : 0f;
            holstered = !hidden && weapon == Weapon.FIST ? held : null;
            held = weapon;
            attackTime = 1f;
        }
        float delay = attack.getDamageDelay();
        if (attack.getSequence() != sequence) {
            sequence = attack.getSequence();
            if (!hidden && attack.isAttacking() && attack.isMeleeAttack() == weapon.isMelee()) {
                attackTime = 0f;
                equipTime = .2f;
                pickup = holstered = null;
            }
        }
        if (hidden) {
            scale = flash = 0f;
            return;
        }
        clock = (clock + delta) % 4f;
        equipTime += delta;
        attackTime = Math.min(1f, attackTime + delta);
        float draw = ease(equipTime / .16f);
        if (draw >= 1f) holstered = null;
        if (holstered != null) {
            weapon = holstered;
            draw = 1f - draw;
        }
        scale = draw;
        float bob = MathUtils.sin(clock * MathUtils.PI * (walking ? 6f : 1.5f));
        boolean side = dir == FacingDirection.RIGHT || dir == FacingDirection.LEFT;
        float sign = dir == FacingDirection.RIGHT || dir == FacingDirection.UP ? 1f : -1f;
        float forward = switch (dir) {
            case RIGHT -> 0f;
            case UP -> 90f;
            case LEFT -> 180f;
            case DOWN -> -90f;
        };
        float turn = dir == FacingDirection.RIGHT ? -1f : 1f;
        float rest = weapon == Weapon.BOW ? -12f : (side ? -32f : -43f);
        float offset = rest + (1f - draw) * 65f + bob * 2f;
        float reach = 0f;
        flash = sweep = 0f;
        if (attackTime < delay + .14f && delay > 0f) {
            float t = attackTime / delay;
            if (weapon.isMelee()) {
                // Cross the facing axis at the exact instant AttackSystem resolves damage.
                float wind = ease(t / .58f);
                float cut = ease((t - .7f) / .6f);
                float recover = ease((attackTime - delay * 1.3f) / .08f);
                offset = MathUtils.lerp(rest, -68f, wind) + 136f * cut;
                offset = MathUtils.lerp(offset, rest, recover);
                reach = .21f * ease((t - .52f) / .45f) * (1f - ease((t - 1f) / .65f));
                flash = ease((t - .67f) / .33f) * (1f - ease((t - 1.12f) / .43f));
                sweep = turn * 76f * cut;
            } else {
                // Ranged projectiles leave immediately. Spring back, then settle.
                flash = 1f - ease(t / .8f);
                reach = .15f * flash - .09f * MathUtils.sin(MathUtils.PI * Math.min(1f, t));
                offset = MathUtils.lerp(rest, weapon == Weapon.BOW ? 2f : 8f, flash);
            }
        }
        angle = forward + turn * offset;
        x = sign * (side ? .23f : .34f) + MathUtils.cosDeg(forward) * reach;
        y = -.29f + (walking ? .045f : .018f) * bob + MathUtils.sinDeg(forward) * reach;
        if (weapon == Weapon.BOW) {
            if (side) x += sign * .21f;
            else {
                if (dir == FacingDirection.DOWN) x *= .55f;
                y += sign * .25f;
            }
        }
        if (dir == FacingDirection.UP) y += .12f;
        y -= (1f - draw) * .13f;
    }
}
