package dev.challengecore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * One challenge. A mod registers it once at launch and then asks {@link #affects} before it does anything.
 * Every challenge is off in a new world. Its state is saved with the world.
 */
public final class Challenge {
    /** Saved for a challenge that is on. No players means everyone, also those who join later. */
    record State(boolean paused, Map<String, String> players) {
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("paused").forGetter(State::paused),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("players").forGetter(State::players)
        ).apply(i, State::new));

        boolean everyone() {
            return players.isEmpty();
        }

        boolean includes(ServerPlayer player) {
            return everyone() || players.containsKey(player.getStringUUID());
        }
    }

    /** One number people can change with /challenge set. The text says what it means, such as "every 20 s". */
    record Setting(int normal, int min, int max, IntFunction<String> text) {
    }

    private static final Map<String, Challenge> ALL = new TreeMap<>();

    public final String id;
    public final String name;
    public final String description;
    private Consumer<MinecraftServer> onStart = s -> {};
    private Consumer<MinecraftServer> onChange = s -> {};
    private Consumer<MinecraftServer> onStop = s -> {};
    Setting setting;

    private Challenge(String id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }

    /** Call this from the mod's initializer. The id is what people type in commands. */
    public static Challenge register(String id, String name, String description) {
        Challenge c = new Challenge(id, name, description);
        if (ALL.putIfAbsent(id, c) != null) throw new IllegalArgumentException("Challenge " + id + " exists twice");
        return c;
    }

    public static Collection<Challenge> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    /** Runs when it goes from off to on. */
    public Challenge onStart(Consumer<MinecraftServer> action) {
        onStart = action;
        return this;
    }

    /** Runs after every change, such as a pause or another affected player. */
    public Challenge onChange(Consumer<MinecraftServer> action) {
        onChange = action;
        return this;
    }

    /** Runs when it goes off. */
    public Challenge onStop(Consumer<MinecraftServer> action) {
        onStop = action;
        return this;
    }

    /** Gives it one number that people can change with /challenge set. It is saved with the world. */
    public Challenge setting(int normal, int min, int max, IntFunction<String> text) {
        setting = new Setting(normal, min, max, text);
        return this;
    }

    /** The number people chose, or the normal one. */
    public int value(MinecraftServer server) {
        return Math.clamp(ChallengeCore.values(server).getOrDefault(id, setting.normal()), setting.min(), setting.max());
    }

    public void setValue(MinecraftServer server, int value) {
        ChallengeCore.saveValue(server, id, value);
        onChange.accept(server);
    }

    /** What the number means now, or an empty text if it has none. */
    public String settingText(MinecraftServer server) {
        return setting == null ? "" : setting.text().apply(value(server));
    }

    State state(MinecraftServer server) {
        return ChallengeCore.states(server).get(id);
    }

    public boolean isOn(MinecraftServer server) {
        return state(server) != null;
    }

    public boolean isPaused(MinecraftServer server) {
        State s = state(server);
        return s != null && s.paused();
    }

    /** On and not paused. */
    public boolean isRunning(MinecraftServer server) {
        State s = state(server);
        return s != null && !s.paused();
    }

    /** Whether it runs and this player is one of those it is meant for. */
    public boolean affects(ServerPlayer player) {
        State s = state(player.level().getServer());
        return s != null && !s.paused() && s.includes(player);
    }

    /** Whether this player is one of those it is meant for, also while it is paused. */
    public boolean includes(ServerPlayer player) {
        State s = state(player.level().getServer());
        return s != null && s.includes(player);
    }

    /** Whether it is on for everyone, and not only for chosen players. */
    public boolean isForEveryone(MinecraftServer server) {
        State s = state(server);
        return s != null && s.everyone();
    }

    /** Turns it on for everyone. */
    public boolean start(MinecraftServer server) {
        State old = state(server);
        if (old != null && old.everyone() && !old.paused()) return false;
        return set(server, new State(false, Map.of()));
    }

    /** Turns it on for these players, on top of those it already affects. */
    public boolean start(MinecraftServer server, Collection<ServerPlayer> players) {
        State old = state(server);
        if (players.isEmpty() || old != null && old.everyone()) return false;
        Map<String, String> all = new LinkedHashMap<>(old == null ? Map.of() : old.players());
        int before = all.size();
        for (ServerPlayer p : players) all.put(p.getStringUUID(), p.getName().getString());
        return all.size() != before && set(server, new State(old != null && old.paused(), all));
    }

    /** Turns it off. */
    public boolean stop(MinecraftServer server) {
        return isOn(server) && set(server, null);
    }

    /** Frees these players. If it was on for everyone, the others online keep it. It goes off with the last player. */
    public boolean stop(MinecraftServer server, Collection<ServerPlayer> players) {
        State old = state(server);
        if (old == null) return false;
        Map<String, String> left = new LinkedHashMap<>(old.players());
        if (old.everyone()) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) left.put(p.getStringUUID(), p.getName().getString());
        }
        int before = left.size();
        for (ServerPlayer p : players) left.remove(p.getStringUUID());
        return left.size() != before && set(server, left.isEmpty() ? null : new State(old.paused(), left));
    }

    public boolean setPaused(MinecraftServer server, boolean paused) {
        State old = state(server);
        return old != null && old.paused() != paused && set(server, new State(paused, old.players()));
    }

    private boolean set(MinecraftServer server, State now) {
        boolean wasOn = isOn(server);
        ChallengeCore.save(server, id, now);
        if (!wasOn) onStart.accept(server);
        if (now == null) onStop.accept(server);
        onChange.accept(server);
        ChallengeCore.sync(server);
        return true;
    }

    /** "everyone", or the names of the players. */
    public String affected(MinecraftServer server) {
        State s = state(server);
        return s == null ? "nobody" : s.everyone() ? "everyone" : String.join(", ", s.players().values());
    }
}