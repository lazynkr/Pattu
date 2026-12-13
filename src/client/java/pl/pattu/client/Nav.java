package pl.pattu.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;
import pl.pattu.PartyConfig;
import pl.pattu.PartyData;

/** Shared helpers for the Party Manager screens (panel, text fitting, icons, player heads). */
final class Nav {
    static final int PW = 400;
    static final int PH = 270;
    static final int[] COLORS = {
            0xFFE74C3C, 0xFF3498DB, 0xFF2ECC71, 0xFFF1C40F,
            0xFF9B59B6, 0xFFE67E22, 0xFF1ABC9C, 0xFFEC407A
    };
    private static final Map<String, ResolvableProfile> PROFILES = new HashMap<>();

    private Nav() {}

    static int groupColor(String group) {
        int i = new ArrayList<>(PartyData.groups.keySet()).indexOf(group);
        return i < 0 ? 0xFF8A8A9A : COLORS[i % COLORS.length];
    }

    static void panel(GuiGraphicsExtractor g, int px, int py) {
        g.fill(px, py, px + PW, py + PH, (PartyConfig.get().panelAlpha() << 24) | 0x181820);
        g.outline(px, py, PW, PH, 0xFF4A4A5C);
    }

    static void panel(GuiGraphicsExtractor g, int px, int py, int w, int h) {
        g.fill(px, py, px + w, py + h, (PartyConfig.get().panelAlpha() << 24) | 0x181820);
        g.outline(px, py, w, h, 0xFF4A4A5C);
    }

    static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static String fit(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) {
            return s;
        }
        String cut = s;
        while (!cut.isEmpty() && font.width(cut + "...") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "...";
    }

    /** A small crescent (quarter) moon, used for the Away toggle. */
    static void moon(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int cx = x + w / 2;
        int cy = y + h / 2;
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                boolean outer = dx * dx + dy * dy <= 16;
                boolean cut = (dx - 2) * (dx - 2) + (dy + 1) * (dy + 1) <= 11;
                if (outer && !cut) {
                    g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
                }
            }
        }
    }

    static void tip(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY, int screenW, String tip) {
        if (tip == null) {
            return;
        }
        int tw = font.width(tip) + 8;
        int tipX = Math.min(mouseX + 10, screenW - tw - 2);
        int tipY = mouseY - 18 < 2 ? mouseY + 14 : mouseY - 18;
        g.fill(tipX, tipY, tipX + tw, tipY + 14, 0xF0100010);
        g.outline(tipX, tipY, tw, 14, 0xFF5A3A9A);
        g.text(font, tip, tipX + 4, tipY + 3, 0xFFFFFFFF, false);
    }

    /** The player's real skin face; a coloured letter if the skin is not loaded. */
    static void head(GuiGraphicsExtractor g, Font font, String name, int x, int y, int size, int color) {
        try {
            ResolvableProfile profile = PROFILES.computeIfAbsent(
                    name, n -> ResolvableProfile.createUnresolved(n));
            PlayerSkin skin = Minecraft.getInstance()
                    .playerSkinRenderCache().getOrDefault(profile).playerSkin();
            PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
        } catch (Exception e) {
            g.fill(x, y, x + size, y + size, color);
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            g.text(font, letter, x + (size - font.width(letter)) / 2,
                    y + (size - font.lineHeight) / 2 + 1, 0xFFFFFFFF, true);
        }
    }

    static void settingsIcon(GuiGraphicsExtractor g, int x, int y, boolean hover) {
        g.fill(x, y, x + 20, y + 20, 0xFF22222A);
        g.outline(x, y, 20, 20, hover ? 0xFFFFFFFF : 0xFF3A3A46);
        int c = 0xFFCCCCDD;
        g.fill(x + 4, y + 5, x + 16, y + 6, c);
        g.fill(x + 4, y + 10, x + 16, y + 11, c);
        g.fill(x + 4, y + 15, x + 16, y + 16, c);
        g.fill(x + 6, y + 3, x + 9, y + 8, 0xFFFFB347);
        g.fill(x + 11, y + 8, x + 14, y + 13, 0xFFFFB347);
        g.fill(x + 7, y + 13, x + 10, y + 18, 0xFFFFB347);
    }
}
