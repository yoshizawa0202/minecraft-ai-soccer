package com.aisoccer.mod.poc;

/**
 * Milestone 0 (PoC) configuration.
 * See docs/05_communication_specification.md 1.1 and 9 for the values decided here.
 */
public final class PocConfig {
    /** REST API port. Overridable via -Daisoccer.port for local testing. */
    public static final int HTTP_PORT = Integer.getInteger("aisoccer.port", 25566);

    /** Outbound "Minecraft -> external API" target. Overridable via -Daisoccer.externalApiUrl. */
    public static final String EXTERNAL_API_URL =
            System.getProperty("aisoccer.externalApiUrl", "http://127.0.0.1:8765/events");

    /** The PoC only exposes a single test entity; this is its fixed player_id. */
    public static final String TEST_PLAYER_ID = "test-entity";

    private PocConfig() {
    }
}
