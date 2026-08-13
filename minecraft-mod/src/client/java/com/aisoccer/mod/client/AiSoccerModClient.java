package com.aisoccer.mod.client;

import com.aisoccer.mod.ball.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.SlimeRenderer;

public class AiSoccerModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// BallEntity extends Slime (docs/01_requirements.md Q-002); reuse the vanilla slime
		// model/texture for now so it renders instead of crashing the client. A dedicated
		// ball model/texture is future work, not part of the physics implemented so far.
		EntityRendererRegistry.register(ModEntities.BALL, SlimeRenderer::new);
	}
}