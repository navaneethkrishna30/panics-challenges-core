package dev.challengecore.client;

import dev.challengecore.Status;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;

/** The list at the top right: a green mark means it affects you, grey means only others, yellow means paused. */
final class ActiveList implements HudElement {
    private static final int GREEN = 0xFF55FF55, GREY = 0xFF8A8A8A, YELLOW = 0xFFFFD54A;
    private static final int ROW = 12, EFFECT_ROW = 26;

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        draw(graphics);
    }

    /** 26.4 calls this one instead. */
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        draw(graphics);
    }

    private static void draw(GuiGraphicsExtractor graphics) {
        List<Status.Line> lines = ClientChallenges.lines();
        Minecraft client = Minecraft.getInstance();
        if (lines.isEmpty() || client.player == null || client.getDebugOverlay().showDebugScreen()) return;
        int y = 2 + effectRows(client) * EFFECT_ROW;
        for (Status.Line line : lines) {
            String who = "  " + who(line);
            int width = client.font.width(line.name() + who) + 12;
            int x = graphics.guiWidth() - width - 2;
            graphics.fill(x, y, x + width, y + ROW - 1, 0x90000000);
            graphics.fill(x, y, x + 2, y + ROW - 1, line.paused() ? YELLOW : line.you() ? GREEN : GREY);
            graphics.text(client.font, line.name(), x + 6, y + 2, line.you() && !line.paused() ? 0xFFFFFFFF : 0xFFB8B8B8);
            graphics.text(client.font, who, x + 6 + client.font.width(line.name()), y + 2, line.paused() ? YELLOW : GREY);
            y += ROW;
        }
    }

    /** The game draws good effects in one row up there and bad ones in a second row. */
    private static int effectRows(Minecraft client) {
        int rows = 0;
        for (MobEffectInstance e : client.player.getActiveEffects()) {
            if (e.showIcon()) rows = Math.max(rows, e.getEffect().value().isBeneficial() ? 1 : 2);
        }
        return rows;
    }

    static String who(Status.Line line) {
        if (line.paused()) return "paused";
        if (line.everyone()) return "everyone";
        List<String> names = new ArrayList<>(line.others());
        if (line.you()) names.addFirst("you");
        return names.size() <= 3 ? String.join(", ", names)
                : String.join(", ", names.subList(0, 2)) + " +" + (names.size() - 2);
    }
}