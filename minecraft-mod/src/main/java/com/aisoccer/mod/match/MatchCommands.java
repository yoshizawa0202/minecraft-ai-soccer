package com.aisoccer.mod.match;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Op-only debug commands to drive {@link MatchManager} ahead of the REST Match Control API
 * (docs/05_communication_specification.md 3.3-3.5), which is deferred until the full GameState DTO
 * exists - the same "commands first, API later" pattern {@code BallCommands} used ahead of
 * {@link MatchManager}.
 */
public final class MatchCommands {
    private MatchCommands() {
    }

    public static void register(MatchManager matchManager) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerCommands(dispatcher, matchManager));
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, MatchManager matchManager) {
        dispatcher.register(Commands.literal("aisoccer")
                .then(Commands.literal("match")
                        .then(Commands.literal("start")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .then(Commands.argument("home", StringArgumentType.word())
                                                .then(Commands.argument("away", StringArgumentType.word())
                                                        .executes(ctx -> start(ctx.getSource(), matchManager,
                                                                LongArgumentType.getLong(ctx, "seed"),
                                                                StringArgumentType.getString(ctx, "home"),
                                                                StringArgumentType.getString(ctx, "away")))))))
                        .then(Commands.literal("kickoff")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> kickoff(ctx.getSource(), matchManager)))
                        .then(Commands.literal("reset")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> reset(ctx.getSource(), matchManager)))
                        .then(Commands.literal("stop")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> stop(ctx.getSource(), matchManager)))
                        .then(Commands.literal("halftime")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> halftime(ctx.getSource(), matchManager)))
                        .then(Commands.literal("status")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> status(ctx.getSource(), matchManager)))
                        .then(Commands.literal("setgoal")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .then(Commands.argument("corner1", Vec3Argument.vec3())
                                                .then(Commands.argument("corner2", Vec3Argument.vec3())
                                                        .executes(ctx -> setGoal(ctx.getSource(), matchManager,
                                                                StringArgumentType.getString(ctx, "team"),
                                                                Vec3Argument.getVec3(ctx, "corner1"),
                                                                Vec3Argument.getVec3(ctx, "corner2")))))))));
    }

    private static int start(CommandSourceStack source, MatchManager matchManager, long seed, String home, String away) {
        matchManager.start(seed, List.of(home), List.of(away));
        source.sendSuccess(() -> Component.literal("[aisoccer] Match started seed=" + seed
                + " home=" + home + " away=" + away + " state=" + matchManager.getState()), true);
        return 1;
    }

    private static int kickoff(CommandSourceStack source, MatchManager matchManager) {
        try {
            matchManager.kickoff(source.getServer());
        } catch (IllegalStateException e) {
            source.sendFailure(Component.literal("[aisoccer] " + e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("[aisoccer] Kickoff -> " + matchManager.getState()), true);
        return 1;
    }

    private static int reset(CommandSourceStack source, MatchManager matchManager) {
        matchManager.reset(source.getServer());
        source.sendSuccess(() -> Component.literal("[aisoccer] Match reset -> " + matchManager.getState()), true);
        return 1;
    }

    private static int stop(CommandSourceStack source, MatchManager matchManager) {
        matchManager.stop();
        source.sendSuccess(() -> Component.literal("[aisoccer] Match stopped -> " + matchManager.getState()), true);
        return 1;
    }

    private static int halftime(CommandSourceStack source, MatchManager matchManager) {
        try {
            matchManager.halftime();
        } catch (IllegalStateException e) {
            source.sendFailure(Component.literal("[aisoccer] " + e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("[aisoccer] " + matchManager.getState()), true);
        return 1;
    }

    private static int status(CommandSourceStack source, MatchManager matchManager) {
        source.sendSuccess(() -> Component.literal(String.format(
                "[aisoccer] state=%s score home=%d away=%d matchId=%s seed=%d",
                matchManager.getState(), matchManager.getHomeScore(), matchManager.getAwayScore(),
                matchManager.getMatchId(), matchManager.getSeed())), false);
        return 1;
    }

    private static int setGoal(CommandSourceStack source, MatchManager matchManager, String team, Vec3 corner1, Vec3 corner2) {
        try {
            matchManager.setGoal(team, new AABB(corner1.x, corner1.y, corner1.z, corner2.x, corner2.y, corner2.z));
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.literal("[aisoccer] " + e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("[aisoccer] Set " + team + " goal box"), true);
        return 1;
    }
}
