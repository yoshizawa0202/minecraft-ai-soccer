package com.aisoccer.mod.match;

import net.minecraft.world.phys.AABB;

/**
 * A goal's scoring volume (docs/05_communication_specification.md 2.6 GoalInfo; that DTO's "line"
 * representation is itself still marked undecided there, so an AABB is used here for the actual
 * in-game contact check rather than a literal line).
 *
 * <p>Field/goal structures (roadmap Milestone 1 "フィールド"/"ゴール") aren't built yet, so for now
 * the volume is whatever region {@code /aisoccer match setgoal} was told to use - a debug stand-in
 * ahead of the real Field, the same "commands first" pattern BallCommands used ahead of
 * {@link MatchManager}.
 *
 * @param team the team this goal belongs to; the OTHER team scores when the ball enters {@link #box}
 */
public record Goal(String team, AABB box) {
}
