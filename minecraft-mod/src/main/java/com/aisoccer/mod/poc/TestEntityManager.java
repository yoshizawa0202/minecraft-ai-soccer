package com.aisoccer.mod.poc;

import com.aisoccer.mod.AiSoccerMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Owns the single "test entity" used to verify Milestone 0 communication
 * (docs/03_roadmap_and_milestones.md Milestone 0 completion condition:
 * Python -&gt; MOVE -&gt; test entity moves in Minecraft).
 */
public class TestEntityManager {
    private static final String TEST_TAG = "aisoccer_test_entity";
    private static final double MOVE_SPEED = 0.6;
    /** Chunk radius kept force-loaded (entity-ticking) around the test entity's spawn point. */
    private static final int FORCE_LOAD_CHUNK_RADIUS = 3;

    private MinecraftServer server;
    private Sheep entity;
    private final List<ChunkPos> forcedChunks = new ArrayList<>();

    public void spawnTestEntity(MinecraftServer server) {
        this.server = server;
        ServerLevel level = server.overworld();
        BlockPos spawnPos = level.getSharedSpawnPos();

        AABB searchBox = new AABB(spawnPos).inflate(512);
        List<Sheep> existing = level.getEntitiesOfClass(Sheep.class, searchBox,
                e -> e.getTags().contains(TEST_TAG));
        existing.forEach(Sheep::discard);

        forceLoadArea(level, spawnPos);

        Sheep sheep = EntityType.SHEEP.create(level);
        if (sheep == null) {
            AiSoccerMod.LOGGER.error("[aisoccer] Failed to create test entity (Sheep)");
            return;
        }
        sheep.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0f, 0f);
        sheep.setCustomName(Component.literal("AISoccerTestEntity"));
        sheep.setCustomNameVisible(true);
        sheep.setPersistenceRequired();
        sheep.addTag(TEST_TAG);
        disableVanillaAiGoals(sheep);
        level.addFreshEntity(sheep);

        this.entity = sheep;
        AiSoccerMod.LOGGER.info("[aisoccer] Spawned test entity '{}' at {}", PocConfig.TEST_PLAYER_ID, spawnPos);
    }

    /**
     * Force-loads the chunks around {@code center} at entity-ticking level (the same mechanism
     * as the vanilla {@code /forceload} command), so the test entity keeps moving even with no
     * player connected. Without this, chunks near the world spawn are only kept in a "loaded but
     * not ticking" state when no player is nearby (a deliberate anti-AFK-farm vanilla behavior),
     * which silently prevents MOVE_TO from ever making progress.
     */
    private void forceLoadArea(ServerLevel level, BlockPos center) {
        ChunkPos centerChunk = new ChunkPos(center);
        for (int dx = -FORCE_LOAD_CHUNK_RADIUS; dx <= FORCE_LOAD_CHUNK_RADIUS; dx++) {
            for (int dz = -FORCE_LOAD_CHUNK_RADIUS; dz <= FORCE_LOAD_CHUNK_RADIUS; dz++) {
                ChunkPos pos = new ChunkPos(centerChunk.x + dx, centerChunk.z + dz);
                level.setChunkForced(pos.x, pos.z, true);
                forcedChunks.add(pos);
            }
        }
        AiSoccerMod.LOGGER.info("[aisoccer] Force-loaded {} chunks around {} (entity ticking without a player)",
                forcedChunks.size(), centerChunk);
    }

    /** Must be called on the server thread, before/around server shutdown. */
    public void unforceChunks() {
        if (server == null || forcedChunks.isEmpty()) {
            return;
        }
        ServerLevel level = server.overworld();
        for (ChunkPos pos : forcedChunks) {
            level.setChunkForced(pos.x, pos.z, false);
        }
        forcedChunks.clear();
    }

    /**
     * Strips all vanilla goal-selector AI (wandering, panic, look-around, ...) from the test
     * entity so its position only changes in response to explicit MOVE_TO/STOP actions, making
     * Milestone 0 verification deterministic. goalSelector/targetSelector are widened to
     * accessible via aisoccer.accesswidener (they have no public accessor in vanilla Mob).
     */
    private void disableVanillaAiGoals(Sheep sheep) {
        sheep.goalSelector.removeAllGoals(goal -> true);
        sheep.targetSelector.removeAllGoals(goal -> true);
    }

    public boolean hasEntity() {
        return entity != null && entity.isAlive();
    }

    /** Must be called on the server thread. */
    public void moveTo(double x, double z) {
        if (!hasEntity()) {
            throw new IllegalStateException("Test entity not available (server not fully started yet?)");
        }
        ServerLevel level = server.overworld();
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                new BlockPos((int) Math.floor(x), 0, (int) Math.floor(z)));
        boolean pathFound = entity.getNavigation().moveTo(x, ground.getY(), z, MOVE_SPEED);
        AiSoccerMod.LOGGER.info("[aisoccer] moveTo({}, {}) groundY={} from={} pathFound={}",
                x, z, ground.getY(), entity.position(), pathFound);
    }

    /** Must be called on the server thread. */
    public void stop() {
        if (hasEntity()) {
            entity.getNavigation().stop();
        }
    }

    /** Must be called on the server thread. */
    public JsonObject buildStateJson() {
        JsonObject state = new JsonObject();
        state.addProperty("tick", server.getTickCount());

        JsonObject self = new JsonObject();
        self.addProperty("player_id", PocConfig.TEST_PLAYER_ID);
        if (hasEntity()) {
            self.add("position", vec3ToJson(entity.position()));
            self.add("velocity", vec3ToJson(entity.getDeltaMovement()));
            self.addProperty("is_moving", !entity.getNavigation().isDone());
        } else {
            self.addProperty("error", "test entity not spawned");
        }
        state.add("self", self);
        return state;
    }

    private JsonArray vec3ToJson(Vec3 v) {
        JsonArray arr = new JsonArray();
        arr.add(v.x);
        arr.add(v.y);
        arr.add(v.z);
        return arr;
    }
}
