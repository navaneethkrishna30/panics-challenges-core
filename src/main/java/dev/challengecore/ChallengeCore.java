package dev.challengecore;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps the state of all challenges in the world, and has the /challenge command. */
public class ChallengeCore implements ModInitializer {
    static final String ID = "challenge-core";
    /** On the overworld: every challenge that is on, by id. */
    private static final AttachmentType<Map<String, Challenge.State>> STATES = AttachmentRegistry.createPersistent(
            Identifier.fromNamespaceAndPath(ID, "states"), Codec.unboundedMap(Codec.STRING, Challenge.State.CODEC));

    /** On the overworld: the numbers people chose, by challenge id. */
    private static final AttachmentType<Map<String, Integer>> VALUES = AttachmentRegistry.createPersistent(
            Identifier.fromNamespaceAndPath(ID, "values"), Codec.unboundedMap(Codec.STRING, Codec.INT));

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(Status.TYPE, Status.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(server, handler.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> register(dispatcher));
    }

    static Map<String, Challenge.State> states(MinecraftServer server) {
        return server.overworld().getAttachedOrElse(STATES, Map.of());
    }

    static void save(MinecraftServer server, String id, Challenge.State state) {
        Map<String, Challenge.State> all = new HashMap<>(states(server));
        if (state == null) all.remove(id);
        else all.put(id, state);
        server.overworld().setAttached(STATES, Map.copyOf(all));
    }

    static Map<String, Integer> values(MinecraftServer server) {
        return server.overworld().getAttachedOrElse(VALUES, Map.of());
    }

    static void saveValue(MinecraftServer server, String id, int value) {
        Map<String, Integer> all = new HashMap<>(values(server));
        all.put(id, value);
        server.overworld().setAttached(VALUES, Map.copyOf(all));
    }

    static void sync(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(p -> send(server, p));
    }

    private static void send(MinecraftServer server, ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, Status.TYPE)) return;
        List<Status.Line> lines = new ArrayList<>();
        for (Challenge c : Challenge.all()) {
            Challenge.State s = c.state(server);
            if (s == null) continue;
            Map<String, String> others = new HashMap<>(s.players());
            others.remove(player.getStringUUID());
            lines.add(new Status.Line(c.id, c.name, s.paused(), s.everyone(), s.includes(player), others.values().stream().sorted().toList()));
        }
        ServerPlayNetworking.send(player, new Status(lines));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var start = op("start");
        var stop = op("stop").then(Commands.literal("all").executes(c -> stopAll(c.getSource())));
        var pause = op("pause");
        var resume = op("resume");
        var set = op("set");
        for (Challenge ch : Challenge.all()) {
            start.then(Commands.literal(ch.id)
                    .executes(c -> report(c.getSource(), ch, ch.start(c.getSource().getServer()), "is already on for everyone"))
                    .then(Commands.argument("players", Args.players()).executes(c -> report(c.getSource(), ch,
                            ch.start(c.getSource().getServer(), EntityArgument.getPlayers(c, "players")), "already affects them"))));
            stop.then(Commands.literal(ch.id)
                    .executes(c -> report(c.getSource(), ch, ch.stop(c.getSource().getServer()), "is already off"))
                    .then(Commands.argument("players", Args.players()).executes(c -> report(c.getSource(), ch,
                            ch.stop(c.getSource().getServer(), EntityArgument.getPlayers(c, "players")), "does not affect them"))));
            pause.then(Commands.literal(ch.id).executes(c -> report(c.getSource(), ch,
                    ch.setPaused(c.getSource().getServer(), true), "is not running")));
            resume.then(Commands.literal(ch.id).executes(c -> report(c.getSource(), ch,
                    ch.setPaused(c.getSource().getServer(), false), "is not paused")));
            if (ch.setting != null) set.then(Commands.literal(ch.id).then(
                    Commands.argument("number", Args.integer(ch.setting.min(), ch.setting.max())).executes(c ->
                            set(c.getSource(), ch, IntegerArgumentType.getInteger(c, "number")))));
        }
        dispatcher.register(Commands.literal("challenge").executes(c -> list(c.getSource()))
                .then(Commands.literal("list").executes(c -> list(c.getSource())))
                .then(start).then(stop).then(pause).then(resume).then(set));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> op(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)));
    }

    private static int set(CommandSourceStack source, Challenge challenge, int value) {
        MinecraftServer server = source.getServer();
        challenge.setValue(server, value);
        server.getPlayerList().broadcastSystemMessage(Component.literal(
                challenge.name + ": " + challenge.settingText(server) + ".").withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    /** Tells everyone what a command changed, or the sender why nothing did. For the commands of challenge mods too. */
    public static int report(CommandSourceStack source, Challenge challenge, boolean changed, String whyNot) {
        MinecraftServer server = source.getServer();
        if (!changed) {
            source.sendFailure(Component.literal(challenge.name + " " + whyNot + "."));
            return 0;
        }
        boolean on = challenge.isRunning(server);
        String text = !challenge.isOn(server) ? " is off." : !on ? " is paused." : " is on for " + challenge.affected(server)
                + (challenge.setting == null ? "" : ", " + challenge.settingText(server)) + ".";
        MutableComponent message = Component.literal(challenge.name + text).withStyle(ChatFormatting.GOLD);
        if (on) message.append(Component.literal(" " + challenge.description).withStyle(ChatFormatting.GRAY));
        server.getPlayerList().broadcastSystemMessage(message, false);
        return 1;
    }

    private static int stopAll(CommandSourceStack source) {
        int count = 0;
        for (Challenge c : Challenge.all()) if (c.stop(source.getServer())) count++;
        if (count == 0) source.sendFailure(Component.literal("No challenge is on."));
        else source.getServer().getPlayerList().broadcastSystemMessage(Component.literal("All challenges are off.").withStyle(ChatFormatting.GOLD), false);
        return count;
    }

    /** Every challenge with its state. Hovering explains it. Operators can click to start or stop. */
    private static int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        boolean op = Commands.<CommandSourceStack>hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)).test(source);
        MutableComponent out = Component.literal("Challenges").withStyle(ChatFormatting.GOLD);
        for (Challenge c : Challenge.all()) {
            boolean on = c.isOn(server);
            String hint = c.description + (c.setting == null ? "" : "\n" + c.settingText(server)
                    + ". Change it with /challenge set " + c.id + " <" + c.setting.min() + "-" + c.setting.max() + ">");
            out.append("\n").append(Component.literal(c.name + ": ").withStyle(s -> s.withColor(ChatFormatting.WHITE)
                            .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint)))))
                    .append(Component.literal(!on ? "off" : (c.isPaused(server) ? "paused, " : "on, ") + c.affected(server))
                            .withStyle(!on ? ChatFormatting.GRAY : c.isPaused(server) ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
            if (!op) continue;
            String command = "/challenge " + (on ? "stop " : "start ") + c.id;
            out.append(Component.literal(on ? " [stop]" : " [start]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent.SuggestCommand(command))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(command)))));
        }
        source.sendSuccess(() -> out, false);
        return Challenge.all().size();
    }
}
