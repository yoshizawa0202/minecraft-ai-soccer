package com.aisoccer.mod.ball;

import com.aisoccer.mod.AiSoccerMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Owns the single ball entity. Field/MatchManager-driven spawning (Milestone 1) doesn't exist yet;
 * for now this is spawned/kicked manually via {@link BallCommands} to verify the physics in
 * {@link BallEntity} (rolling, friction, kicking) in-game.
 */
public class BallManager {
    private MinecraftServer server;
    private BallEntity ball;

    /** Must be called on the server thread. Replaces any previously spawned ball. */
    public void spawnBall(MinecraftServer server, Vec3 pos) {
        this.server = server;
        ServerLevel level = server.overworld();
        if (hasBall()) {
            ball.discard();
        }

        BallEntity newBall = ModEntities.BALL.create(level);
        if (newBall == null) {
            AiSoccerMod.LOGGER.error("[aisoccer] Failed to create ball entity");
            return;
        }
        newBall.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        newBall.setDeltaMovement(Vec3.ZERO);
        newBall.setPersistenceRequired();
        level.addFreshEntity(newBall);

        this.ball = newBall;
        AiSoccerMod.LOGGER.info("[aisoccer] Spawned ball at {}", pos);
    }

    /**
     * Must be called on the server thread. Repositions the existing ball with zero velocity, or
     * spawns one if none exists yet. Used by MatchManager for kickoff/restart, where discarding and
     * recreating the entity (as {@link #spawnBall} does) on every goal would be wasteful and would
     * needlessly reset NBT state such as {@link BallEntity#getLastTouchedPlayerId()}.
     */
    public void resetBall(MinecraftServer server, Vec3 pos) {
        if (hasBall()) {
            ball.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
            ball.setDeltaMovement(Vec3.ZERO);
        } else {
            spawnBall(server, pos);
        }
    }

    public boolean hasBall() {
        return ball != null && ball.isAlive();
    }

    public BallEntity getBall() {
        return ball;
    }

    /** Must be called on the server thread. */
    public void kick(double dirX, double dirZ, double power) {
        if (!hasBall()) {
            throw new IllegalStateException("Ball not spawned yet (use /aisoccer ball spawn first)");
        }
        ball.kick(dirX, dirZ, power);
        AiSoccerMod.LOGGER.info("[aisoccer] Kicked ball dir=({}, {}) power={} -> velocity={}",
                dirX, dirZ, power, ball.getDeltaMovement());
    }
}
