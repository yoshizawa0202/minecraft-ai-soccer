package com.aisoccer.mod.match;

import com.aisoccer.mod.AiSoccerMod;
import com.aisoccer.mod.ball.BallManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Milestone 1 (docs/03_roadmap_and_milestones.md) match state owner: the {@link MatchState}
 * machine, score, and seed bookkeeping described in docs/02_system_architecture.md 2.1.
 *
 * <p>Field/goal structures and AIPlayerEntity (Milestone 2) don't exist yet, so this only drives
 * the ball (via {@link BallManager}) through kickoff/restart; goal regions are supplied at runtime
 * via {@link #setGoal} (wired to {@code /aisoccer match setgoal}, a debug stand-in ahead of the
 * real Field - see {@link Goal}). REST wiring (match/start etc.,
 * docs/05_communication_specification.md 3.3-3.5) is left for when the full GameState DTO
 * (teams/ball/goals) is implemented; {@code MatchCommands} exercises this class in the meantime,
 * the same "commands first, API later" pattern BallCommands used ahead of this class.
 *
 * <p>All methods assume they are called on the server thread (matching {@link BallManager}'s
 * convention) - true both for command execution and for the {@code ServerTickEvents.END_SERVER_TICK}
 * hook that drives {@link #tick}.
 */
public class MatchManager {
    private final BallManager ballManager;

    /**
     * Where the ball is placed on kickoff/restart. No Field exists yet (see class doc), so this is
     * a fixed placeholder near world origin rather than an actual field center.
     */
    private final Vec3 kickoffPosition = new Vec3(0.5, 65.0, 0.5);

    private MatchState state = MatchState.READY;
    private String matchId;
    private long seed;
    private List<String> homeTeamPlayerIds = List.of();
    private List<String> awayTeamPlayerIds = List.of();
    private int homeScore;
    private int awayScore;
    private Goal homeGoal;
    private Goal awayGoal;

    public MatchManager(BallManager ballManager) {
        this.ballManager = ballManager;
    }

    /**
     * Starts a new match: assigns a fresh match ID, records the seed and rosters (D-010, FR-008),
     * and resets score/state to READY. No RNG is consumed by the ball/goal logic today, so
     * reproducibility already holds without further seed wiring; it's recorded here for Match Log /
     * replay use once those are implemented (Q-005, 01_requirements.md 8.1).
     */
    public void start(long seed, List<String> homeTeamPlayerIds, List<String> awayTeamPlayerIds) {
        this.matchId = UUID.randomUUID().toString();
        this.seed = seed;
        this.homeTeamPlayerIds = List.copyOf(homeTeamPlayerIds);
        this.awayTeamPlayerIds = List.copyOf(awayTeamPlayerIds);
        this.homeScore = 0;
        this.awayScore = 0;
        this.state = MatchState.READY;
        AiSoccerMod.LOGGER.info("[aisoccer] Match started matchId={} seed={} home={} away={}",
                matchId, seed, this.homeTeamPlayerIds, this.awayTeamPlayerIds);
    }

    /**
     * READY/GOAL/HALFTIME -&gt; KICKOFF -&gt; PLAYING: places the ball at {@link #kickoffPosition}
     * with zero velocity and resumes play. Used both for the initial kickoff and for restarting
     * play after a goal or halftime - the architecture doc's state diagram doesn't route
     * GOAL/HALFTIME back through a separate KICKOFF state, but re-centering the ball is the same
     * operation each time, so this method covers all three.
     */
    public void kickoff(MinecraftServer server) {
        if (state != MatchState.READY && state != MatchState.GOAL && state != MatchState.HALFTIME) {
            throw new IllegalStateException("Cannot kick off from state " + state);
        }
        state = MatchState.KICKOFF;
        ballManager.resetBall(server, kickoffPosition);
        state = MatchState.PLAYING;
        AiSoccerMod.LOGGER.info("[aisoccer] Kickoff -> PLAYING (matchId={})", matchId);
    }

    /** Resets to the initial READY state (score cleared) and re-centers the ball. */
    public void reset(MinecraftServer server) {
        homeScore = 0;
        awayScore = 0;
        state = MatchState.READY;
        ballManager.resetBall(server, kickoffPosition);
        AiSoccerMod.LOGGER.info("[aisoccer] Match reset (matchId={})", matchId);
    }

    /** PLAYING -&gt; HALFTIME. No automatic half-length timer yet (01_requirements.md 10章 未決定事項); triggered manually. */
    public void halftime() {
        if (state != MatchState.PLAYING) {
            throw new IllegalStateException("Cannot go to halftime from state " + state);
        }
        state = MatchState.HALFTIME;
        AiSoccerMod.LOGGER.info("[aisoccer] Halftime (matchId={})", matchId);
    }

    /** Any state -&gt; FULLTIME. */
    public void stop() {
        state = MatchState.FULLTIME;
        AiSoccerMod.LOGGER.info("[aisoccer] Match stopped -> FULLTIME (matchId={})", matchId);
    }

    /** Registers (or replaces) the scoring volume for {@code team}'s goal. See {@link Goal}. */
    public void setGoal(String team, AABB box) {
        Goal goal = new Goal(team, box);
        if ("home".equals(team)) {
            homeGoal = goal;
        } else if ("away".equals(team)) {
            awayGoal = goal;
        } else {
            throw new IllegalArgumentException("Unknown team: " + team + " (expected 'home' or 'away')");
        }
    }

    /**
     * Drives goal detection; call once per server tick (see AiSoccerMod's
     * {@code ServerTickEvents.END_SERVER_TICK} hook). Only acts while PLAYING: checks the ball's
     * standard Minecraft bounding box against both goals (Q-007 - reusing that box rather than
     * implementing custom collision) and scores/transitions to GOAL on contact.
     */
    public void tick(MinecraftServer server) {
        if (state != MatchState.PLAYING || !ballManager.hasBall()) {
            return;
        }
        AABB ballBox = ballManager.getBall().getBoundingBox();
        if (homeGoal != null && homeGoal.box().intersects(ballBox)) {
            onGoal("away");
        } else if (awayGoal != null && awayGoal.box().intersects(ballBox)) {
            onGoal("home");
        }
    }

    private void onGoal(String scoringTeam) {
        if ("home".equals(scoringTeam)) {
            homeScore++;
        } else {
            awayScore++;
        }
        state = MatchState.GOAL;
        AiSoccerMod.LOGGER.info("[aisoccer] GOAL for {} -> score home={} away={} (matchId={})",
                scoringTeam, homeScore, awayScore, matchId);
    }

    public MatchState getState() {
        return state;
    }

    public String getMatchId() {
        return matchId;
    }

    public long getSeed() {
        return seed;
    }

    public int getHomeScore() {
        return homeScore;
    }

    public int getAwayScore() {
        return awayScore;
    }

    public List<String> getHomeTeamPlayerIds() {
        return homeTeamPlayerIds;
    }

    public List<String> getAwayTeamPlayerIds() {
        return awayTeamPlayerIds;
    }
}
