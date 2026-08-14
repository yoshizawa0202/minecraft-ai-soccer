package com.aisoccer.mod.match;

/**
 * FR-004 state machine (docs/01_requirements.md, docs/02_system_architecture.md 2.1):
 *
 * <pre>
 * READY -&gt; KICKOFF -&gt; PLAYING &lt;-&gt; GOAL
 *                         |
 *                     HALFTIME
 *                         |
 *                     PLAYING
 *                         |
 *                     FULLTIME
 * </pre>
 */
public enum MatchState {
    READY,
    KICKOFF,
    PLAYING,
    GOAL,
    HALFTIME,
    FULLTIME
}
