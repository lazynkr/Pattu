package pl.pattu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.pattu.PartyConfig;
import pl.pattu.PartyData;

/** Small window to edit one player: pin, away, mineshaft needs, note, delete. */
public class PlayerEditScreen extends Screen {
    private static final int W = 260;
    private static final int H = 172;
    private static long deleteAt = 0;

    private final String group;
    private final String name;
    private int px;
    private int py;
    private EditBox note;
    private EditBox role;
    private Button delete;

    public PlayerEditScreen(String group, String name) {
        super(Component.literal("Edit player"));
        this.group = group;
        this.name = name;
    }

    private void reopen() {
        Minecraft.getInstance().gui.setScreen(new PlayerEditScreen(group, name));
    }

    private void done() {
        Minecraft.getInstance().gui.setScreen(new DashScreen());
    }

    @Override
    protected void init() {
        px = this.width / 2 - W / 2;
        py = Math.max(2, this.height / 2 - H / 2);
        PartyData.Player p = PartyData.find(group, name);
        if (p == null) {
            done();
            return;
        }

        addRenderableWidget(Button.builder(Component.literal("Pinned: " + (p.fav ? "ON" : "OFF")), b -> {
            PartyData.toggleFav(group, name);
            reopen();
        }).bounds(px + 10, py + 26, 115, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Away: " + (p.away ? "ON" : "OFF")), b -> {
            PartyData.toggleAway(group, name);
            reopen();
        }).bounds(px + 135, py + 26, 115, 18).build());

        if (group.equalsIgnoreCase("Mineshaft")) {
            for (int k = 0; k < Mineshaft.TYPES.length; k++) {
                final String type = Mineshaft.TYPES[k];
                boolean on = p.needs != null && p.needs.contains(type);
                addRenderableWidget(Button.builder(Component.literal(type + ": " + (on ? "ON" : "OFF")), b -> {
                    PartyData.toggleNeed(group, name, type);
                    reopen();
                }).bounds(px + 10 + (k % 2) * 125, py + 62 + (k / 2) * 20, 115, 18).build());
            }
        } else {
            role = new EditBox(this.font, px + 10, py + 66, 240, 18, Component.literal("Role"));
            role.setMaxLength(16);
            role.setValue(p.role == null ? "" : p.role);
            addRenderableWidget(role);
        }

        note = new EditBox(this.font, px + 10, py + 116, 190, 18, Component.literal("Note"));
        note.setMaxLength(40);
        note.setValue(p.note);
        addRenderableWidget(note);
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
            PartyData.setNote(group, name, note.getValue().trim());
            if (role != null) {
                PartyData.setRole(group, name, role.getValue().trim());
            }
            reopen();
        }).bounds(px + 205, py + 116, 45, 18).build());

        delete = Button.builder(Component.literal("Delete player"), b -> {
            long now = System.currentTimeMillis();
            if (now - deleteAt < 2500) {
                PartyData.removePlayer(group, name);
                done();
            } else {
                deleteAt = now;
            }
        }).bounds(px + 10, py + 144, 115, 18).build();
        addRenderableWidget(delete);
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> done())
                .bounds(px + 135, py + 144, 115, 18).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(px, py, px + W, py + H, (PartyConfig.get().panelAlpha() << 24) | 0x181820);
        graphics.outline(px, py, W, H, 0xFF4A4A5C);
        if (delete != null) {
            boolean armed = System.currentTimeMillis() - deleteAt < 2500;
            delete.setMessage(Component.literal(armed ? "Sure? Click again" : "Delete player"));
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(this.font, name, px + 10, py + 10, Nav.groupColor(group), true);
        graphics.text(this.font, group.equalsIgnoreCase("Mineshaft")
                        ? "Mineshaft needs (what this player wants to loot):"
                        : "Role tag (short, e.g. Mage, Healer, Tank):", px + 10, py + 50,
                0xFFAAAAAA, false);
        graphics.text(this.font, "Note:", px + 10, py + 104, 0xFFAAAAAA, false);
    }
}
