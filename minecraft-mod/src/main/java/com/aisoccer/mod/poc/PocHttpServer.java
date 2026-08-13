package com.aisoccer.mod.poc;

import com.aisoccer.mod.AiSoccerMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Milestone 0 (PoC) REST API. Implements the subset of
 * docs/05_communication_specification.md 3章 needed for the Milestone 0
 * completion condition: a single test entity ("test-entity"), MOVE_TO/STOP
 * actions only. The full GameState/Action DTOs (teams, ball, goals, ...)
 * are Milestone 1+ work.
 *
 * Binds to the loopback address only (NFR-008: localhost限定).
 */
public class PocHttpServer {
    private final MinecraftServer server;
    private final TestEntityManager testEntityManager;
    private final ExternalApiNotifier externalApiNotifier;

    private HttpServer httpServer;
    private ExecutorService executor;

    public PocHttpServer(MinecraftServer server, TestEntityManager testEntityManager,
                          ExternalApiNotifier externalApiNotifier) {
        this.server = server;
        this.testEntityManager = testEntityManager;
        this.externalApiNotifier = externalApiNotifier;
    }

    public void start() {
        try {
            httpServer = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), PocConfig.HTTP_PORT), 0);
            executor = Executors.newFixedThreadPool(4);
            httpServer.setExecutor(executor);
            httpServer.createContext("/api/v1/health", this::handleHealth);
            httpServer.createContext("/api/v1/match/state", this::handleState);
            httpServer.createContext("/api/v1/player/action", this::handleAction);
            httpServer.start();
            AiSoccerMod.LOGGER.info("[aisoccer] PoC REST API listening on http://127.0.0.1:{} (localhost only)",
                    PocConfig.HTTP_PORT);
        } catch (IOException e) {
            AiSoccerMod.LOGGER.error("[aisoccer] Failed to start PoC REST API on port {}: {}",
                    PocConfig.HTTP_PORT, e.getMessage());
        }
    }

    public void stop() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        AiSoccerMod.LOGGER.info("[aisoccer] PoC REST API stopped");
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, error("METHOD_NOT_ALLOWED", "Only GET is supported"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("status", "ok");
        body.addProperty("tick", server.getTickCount());
        sendJson(exchange, 200, body);
    }

    private void handleState(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, error("METHOD_NOT_ALLOWED", "Only GET is supported"));
            return;
        }
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String playerId = query.get("player_id");
        if (playerId == null || !playerId.equals(PocConfig.TEST_PLAYER_ID)) {
            sendJson(exchange, 404, error("PLAYER_NOT_FOUND",
                    "Unknown player_id: " + playerId + " (PoC only supports '" + PocConfig.TEST_PLAYER_ID + "')"));
            return;
        }
        try {
            JsonObject state = runOnServerThread(testEntityManager::buildStateJson);
            sendJson(exchange, 200, state);
        } catch (Exception e) {
            sendJson(exchange, 500, error("INTERNAL_ERROR", String.valueOf(rootMessage(e))));
        }
    }

    private void handleAction(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, error("METHOD_NOT_ALLOWED", "Only POST is supported"));
            return;
        }

        JsonObject json;
        try {
            json = JsonParser.parseString(readBody(exchange)).getAsJsonObject();
        } catch (Exception e) {
            sendJson(exchange, 400, error("INVALID_ACTION", "Malformed JSON body"));
            return;
        }

        String playerId = json.has("player_id") && !json.get("player_id").isJsonNull()
                ? json.get("player_id").getAsString() : null;
        String type = json.has("type") && !json.get("type").isJsonNull()
                ? json.get("type").getAsString() : null;

        if (playerId == null || !playerId.equals(PocConfig.TEST_PLAYER_ID)) {
            sendJson(exchange, 404, error("PLAYER_NOT_FOUND",
                    "Unknown player_id: " + playerId + " (PoC only supports '" + PocConfig.TEST_PLAYER_ID + "')"));
            return;
        }
        if (type == null) {
            sendJson(exchange, 400, error("INVALID_ACTION", "Missing required field 'type'"));
            return;
        }
        JsonObject params = json.has("params") && json.get("params").isJsonObject()
                ? json.getAsJsonObject("params") : new JsonObject();

        try {
            int appliedTick = runOnServerThread(() -> applyAction(type, params));
            JsonObject resp = new JsonObject();
            resp.addProperty("accepted", true);
            resp.addProperty("applied_tick", appliedTick);
            sendJson(exchange, 202, resp);
            externalApiNotifier.notifyActionApplied(type, appliedTick, playerId);
        } catch (Exception e) {
            Object cause = rootCause(e);
            if (cause instanceof IllegalArgumentException || cause instanceof IllegalStateException) {
                sendJson(exchange, 400, error("INVALID_ACTION", ((Throwable) cause).getMessage()));
            } else {
                sendJson(exchange, 500, error("INTERNAL_ERROR", String.valueOf(rootMessage(e))));
            }
        }
    }

    /** Runs on the server thread (invoked from within runOnServerThread). */
    private int applyAction(String type, JsonObject params) {
        switch (type) {
            case "MOVE_TO": {
                if (!params.has("target") || !params.get("target").isJsonArray()
                        || params.getAsJsonArray("target").size() != 2) {
                    throw new IllegalArgumentException("MOVE_TO requires params.target=[x,z]");
                }
                JsonArray target = params.getAsJsonArray("target");
                testEntityManager.moveTo(target.get(0).getAsDouble(), target.get(1).getAsDouble());
                break;
            }
            case "STOP":
                testEntityManager.stop();
                break;
            default:
                throw new IllegalArgumentException(
                        "Unsupported action type in PoC (Milestone 0): " + type
                                + " (only MOVE_TO and STOP are implemented)");
        }
        return server.getTickCount();
    }

    private <T> T runOnServerThread(Supplier<T> supplier) throws Exception {
        CompletableFuture<T> future = new CompletableFuture<>();
        server.execute(() -> {
            try {
                future.complete(supplier.get());
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future.get(5, TimeUnit.SECONDS);
    }

    private Object rootCause(Exception e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private String rootMessage(Exception e) {
        Object cause = rootCause(e);
        return cause instanceof Throwable ? ((Throwable) cause).getMessage() : e.getMessage();
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx < 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            result.put(key, value);
        }
        return result;
    }

    private String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private JsonObject error(String code, String message) {
        JsonObject e = new JsonObject();
        e.addProperty("error_code", code);
        e.addProperty("message", message);
        return e;
    }

    private void sendJson(HttpExchange exchange, int status, JsonObject body) throws IOException {
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
