package com.aisoccer.mod;

import com.aisoccer.mod.ball.BallCommands;
import com.aisoccer.mod.ball.BallManager;
import com.aisoccer.mod.ball.ModEntities;
import com.aisoccer.mod.match.MatchCommands;
import com.aisoccer.mod.match.MatchManager;
import com.aisoccer.mod.poc.ExternalApiNotifier;
import com.aisoccer.mod.poc.PocHttpServer;
import com.aisoccer.mod.poc.TestEntityManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.resources.ResourceLocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AiSoccerMod implements ModInitializer {
	public static final String MOD_ID = "aisoccer";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private PocHttpServer pocHttpServer;

	@Override
	public void onInitialize() {
		// This code runs as soon as Minecraft is in a mod-load-ready state.
		// However, some things (like resources) may still be uninitialized.
		// Proceed with mild caution.

		LOGGER.info("Hello Fabric world!");

		// Milestone 1: ball entity + physics (docs/03_roadmap_and_milestones.md Milestone 1,
		// FR-002/Q-002/Q-007 in docs/01_requirements.md). Attribute registration must happen at
		// mod init, before any ball is ever spawned.
		ModEntities.registerAttributes();
		BallManager ballManager = new BallManager();
		BallCommands.register(ballManager);

		// Milestone 1: match state machine (docs/03_roadmap_and_milestones.md Milestone 1,
		// FR-004/docs/02_system_architecture.md 2.1). Drives the ball through kickoff/restart and
		// checks it against debug-configured goal regions every tick; see MatchManager's class doc
		// for why this precedes the real Field and the REST Match Control API.
		MatchManager matchManager = new MatchManager(ballManager);
		MatchCommands.register(matchManager);
		ServerTickEvents.END_SERVER_TICK.register(matchManager::tick);

		// Milestone 0 PoC: Python <-> Minecraft REST communication check.
		// See docs/03_roadmap_and_milestones.md Milestone 0 and
		// docs/05_communication_specification.md for the design this implements.
		TestEntityManager testEntityManager = new TestEntityManager();
		ExternalApiNotifier externalApiNotifier = new ExternalApiNotifier();

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			testEntityManager.spawnTestEntity(server);
			pocHttpServer = new PocHttpServer(server, testEntityManager, externalApiNotifier);
			pocHttpServer.start();
			externalApiNotifier.notifyServerStarted(server.getTickCount());
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (pocHttpServer != null) {
				pocHttpServer.stop();
				pocHttpServer = null;
			}
			testEntityManager.unforceChunks();
		});
	}

	public static ResourceLocation id(String path) {
		return new ResourceLocation(MOD_ID, path);
	}
}
