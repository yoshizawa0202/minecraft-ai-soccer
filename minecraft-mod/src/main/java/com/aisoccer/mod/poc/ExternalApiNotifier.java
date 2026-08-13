package com.aisoccer.mod.poc;

import com.aisoccer.mod.AiSoccerMod;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Milestone 0 "Minecraftから外部APIへの通信" check: fires best-effort outbound
 * HTTP POSTs to an external API. Failures (e.g. no listener running) are logged,
 * never thrown, so they can't affect match/tick progress.
 *
 * ai/tools/event_listener.py is a minimal stub that can receive these calls.
 */
public class ExternalApiNotifier {
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    public void notifyServerStarted(int tick) {
        JsonObject payload = new JsonObject();
        payload.addProperty("tick", tick);
        notifyEvent("server_started", payload);
    }

    public void notifyActionApplied(String actionType, int tick, String playerId) {
        JsonObject payload = new JsonObject();
        payload.addProperty("player_id", playerId);
        payload.addProperty("action_type", actionType);
        payload.addProperty("tick", tick);
        notifyEvent("action_applied", payload);
    }

    private void notifyEvent(String eventType, JsonObject payload) {
        payload.addProperty("event", eventType);

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(PocConfig.EXTERNAL_API_URL))
                    .timeout(Duration.ofSeconds(2))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
        } catch (IllegalArgumentException e) {
            AiSoccerMod.LOGGER.warn("[aisoccer] Invalid external API URL '{}': {}",
                    PocConfig.EXTERNAL_API_URL, e.getMessage());
            return;
        }

        client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .whenComplete((response, error) -> {
                    if (error != null) {
                        AiSoccerMod.LOGGER.warn("[aisoccer] External API notify '{}' failed: {}",
                                eventType, error.getMessage());
                    } else {
                        AiSoccerMod.LOGGER.info("[aisoccer] External API notify '{}' -> HTTP {}",
                                eventType, response.statusCode());
                    }
                });
    }
}
