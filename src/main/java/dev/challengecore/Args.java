package dev.challengecore;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.arguments.EntityArgument;

import java.lang.reflect.InvocationTargetException;

/**
 * Command arguments that work on every supported version. Since 26.4 Minecraft only accepts its own argument classes,
 * which 26.3 does not have, so they are looked up by name. Read the values as usual, with IntegerArgumentType.getInteger.
 */
public final class Args {
    private static final String OWN = "net.minecraft.commands.arguments.";

    private Args() {}

    @SuppressWarnings("unchecked")
    public static ArgumentType<Integer> integer(int min, int max) {
        Object own = make(OWN + "IntegerArgument", "integer", new Class<?>[]{int.class, int.class}, min, max);
        return own != null ? (ArgumentType<Integer>) own : IntegerArgumentType.integer(min, max);
    }

    /** The rest of the line. */
    @SuppressWarnings("unchecked")
    public static ArgumentType<String> text() {
        Object own = make(OWN + "StringArgument", "greedyString", new Class<?>[0]);
        return own != null ? (ArgumentType<String>) own : StringArgumentType.greedyString();
    }

    /** Names or selectors. The return type of Minecraft's own method differs between 26.3 and 26.4. */
    public static ArgumentType<?> players() {
        return (ArgumentType<?>) make(EntityArgument.class.getName(), "players", new Class<?>[0]);
    }

    private static Object make(String type, String method, Class<?>[] parameters, Object... values) {
        try {
            return Class.forName(type).getMethod(method, parameters).invoke(null, values);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("This Minecraft version changed its command arguments", e);
        }
    }
}
