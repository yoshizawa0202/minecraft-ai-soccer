package com.aisoccer.mod.ball;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Op-only debug commands to manually verify {@link BallEntity} physics in-game (rolling, friction,
 * kicking) ahead of Milestone 1's field/MatchManager/Action-API wiring, which will eventually
 * drive the ball through those systems instead of these commands.
 */
public final class BallCommands {
    private BallCommands() {
    }

    public static void register(BallManager ballManager) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerCommands(dispatcher, ballManager));
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, BallManager ballManager) {
        dispatcher.register(Commands.literal("aisoccer")
                .then(Commands.literal("ball")
                        .then(Commands.literal("spawn")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> spawn(ctx.getSource(), ballManager)))
                        .then(Commands.literal("kick")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("dx", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("dz", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("power", DoubleArgumentType.doubleArg())
                                                        .executes(ctx -> kick(ctx.getSource(), ballManager,
                                                                DoubleArgumentType.getDouble(ctx, "dx"),
                                                                DoubleArgumentType.getDouble(ctx, "dz"),
                                                                DoubleArgumentType.getDouble(ctx, "power")))))))));
    }

    private static int spawn(CommandSourceStack source, BallManager ballManager) {
        Vec3 pos = spawnPosition(source);
        ballManager.spawnBall(source.getServer(), pos);
        source.sendSuccess(() -> Component.literal("[aisoccer] Spawned ball at " + pos), true);
        return 1;
    }

    /**
     * 1.5 blocks in front of (at the same height as) whoever ran the command, so the ball doesn't
     * spawn embedded inside the executing player. {@code source.getPosition()} alone (used
     * previously) is the executor's exact feet position, which visually looked like a bad spawn
     * location. Falls back to the raw source position when there's no executing entity (console).
     */
    private static Vec3 spawnPosition(CommandSourceStack source) {
        Entity executor = source.getEntity();
        if (executor == null) {
            return source.getPosition();
        }
        Vec3 look = executor.getLookAngle();
        double horizontalLen = Math.sqrt(look.x * look.x + look.z * look.z);
        Vec3 direction = horizontalLen < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0)
                : new Vec3(look.x / horizontalLen, 0.0, look.z / horizontalLen);
        return executor.position().add(direction.scale(1.5));
    }

    private static int kick(CommandSourceStack source, BallManager ballManager, double dx, double dz, double power) {
        try {
            ballManager.kick(dx, dz, power);
        } catch (IllegalStateException e) {
            source.sendFailure(Component.literal("[aisoccer] " + e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
                "[aisoccer] Kicked ball dir=(" + dx + ", " + dz + ") power=" + power), true);
        return 1;
    }
}
