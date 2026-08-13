package com.aisoccer.mod.ball;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Soccer ball. Implements Q-002 / FR-002 (docs/01_requirements.md): extends an existing mob
 * (Slime, for its small size-1 hitbox and reusable renderer/model), strips all vanilla AI so the
 * only way its velocity changes is {@link #kick}, and lets Minecraft's standard collision
 * ({@link #move}) resolve blocks/entities rather than implementing custom collision (Q-007).
 *
 * <p>{@link #travel} is fully overridden with ball-specific physics (gravity, ground friction,
 * air drag) instead of Slime's jump-based AI movement; see the constants below.
 */
public class BallEntity extends Slime {
    /** Downward velocity added per tick, unless {@link #isNoGravity()}. */
    private static final double GRAVITY = 0.04;
    /** Horizontal velocity multiplier applied per tick while airborne. */
    private static final double AIR_DRAG = 0.98;
    /**
     * Horizontal velocity multiplier applied per tick while on the ground. Deliberately gentle
     * (and deliberately NOT derived from the ground block's own friction, unlike vanilla
     * ItemEntity's ~0.6*0.98 - that decays a kick to a stop within a handful of blocks, which reads
     * as "the kick barely moved it" for something meant to roll across a field) so a kick actually
     * travels a visible distance before settling.
     */
    private static final double GROUND_FRICTION = 0.97;
    /** Below this horizontal speed while on the ground, velocity snaps to zero instead of decaying forever. */
    private static final double STOP_THRESHOLD = 0.005;

    /** Player (or other entity) that most recently kicked/touched the ball, if any. */
    private UUID lastTouchedPlayerId;

    public BallEntity(EntityType<? extends Slime> type, Level level) {
        super(type, level);
        this.setSize(1, true);
        this.setInvulnerable(true);
        this.xpReward = 0;
    }

    /** No vanilla AI: the ball only moves in response to {@link #kick} plus its own physics. */
    @Override
    protected void registerGoals() {
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (!this.isNoGravity()) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -GRAVITY, 0.0));
        }

        // this.move() only resolves position/onGround/collision flags; unlike what its name might
        // suggest it does NOT reset deltaMovement itself on landing (verified against vanilla
        // ItemEntity#tick, which does that reset explicitly below) - skipping that step here was an
        // earlier bug that made the ball's residual downward velocity fight the ground every tick,
        // which looked like it was "jumping" continuously instead of settling.
        this.move(MoverType.SELF, this.getDeltaMovement());

        Vec3 motion = this.getDeltaMovement();
        double vy = this.onGround() && motion.y < 0.0 ? 0.0 : motion.y;

        double horizontalDrag = this.onGround() ? GROUND_FRICTION : AIR_DRAG;
        double vx = motion.x * horizontalDrag;
        double vz = motion.z * horizontalDrag;
        if (this.onGround() && vx * vx + vz * vz < STOP_THRESHOLD * STOP_THRESHOLD) {
            vx = 0.0;
            vz = 0.0;
        }

        this.setDeltaMovement(vx, vy, vz);
        this.calculateEntityAnimation(false);
    }

    /** Sets the ball's horizontal velocity toward (dirX, dirZ) with magnitude {@code power}. */
    public void kick(double dirX, double dirZ, double power) {
        kick(null, dirX, dirZ, power);
    }

    /** Same as {@link #kick(double, double, double)}, additionally recording the kicking entity. */
    public void kick(Entity kicker, double dirX, double dirZ, double power) {
        double lengthSq = dirX * dirX + dirZ * dirZ;
        if (lengthSq < 1.0E-6) {
            return;
        }
        double scale = power / Math.sqrt(lengthSq);
        this.setDeltaMovement(dirX * scale, this.getDeltaMovement().y, dirZ * scale);
        this.hasImpulse = true;
        if (kicker != null) {
            this.lastTouchedPlayerId = kicker.getUUID();
        }
    }

    public UUID getLastTouchedPlayerId() {
        return lastTouchedPlayerId;
    }

    /** Tiny (size-1) slimes deal no contact damage in vanilla too; kept explicit for clarity. */
    @Override
    protected boolean isDealsDamage() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (lastTouchedPlayerId != null) {
            tag.putUUID("LastTouchedPlayer", lastTouchedPlayerId);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("LastTouchedPlayer")) {
            lastTouchedPlayerId = tag.getUUID("LastTouchedPlayer");
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.ATTACK_DAMAGE, 0.0);
    }
}
