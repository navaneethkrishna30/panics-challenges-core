package dev.challengecore.client;

import dev.challengecore.Status;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

import java.util.List;

/** What the server said about the challenges that are on. */
public class ClientChallenges implements ClientModInitializer {
    private static volatile List<Status.Line> lines = List.of();

    public static List<Status.Line> lines() {
        return lines;
    }

    /** Whether this challenge runs and affects the player at this computer. */
    public static boolean affectsMe(String id) {
        for (Status.Line line : lines) if (line.id().equals(id)) return line.you() && !line.paused();
        return false;
    }

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Status.TYPE, (status, context) -> lines = status.lines());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> lines = List.of());
        HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS,
                Identifier.fromNamespaceAndPath("challenge-core", "active"), new ActiveList());
    }
}