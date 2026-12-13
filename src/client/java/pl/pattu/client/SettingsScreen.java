package pl.pattu.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.pattu.PartyConfig;

public class SettingsScreen extends Screen {
    private static boolean listening = false;
    private static final String[] MODES = {"Alert + sound", "Open screen", "Nothing"};



    private static class DelaySlider extends AbstractSliderButton {
        DelaySlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), (PartyConfig.get().delaySeconds - 0.5) / 4.5);
            updateMessage();
        }

        private double seconds() {
            return Math.round((0.5 + this.value * 4.5) * 10) / 10.0;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Invite delay: " + String.format("%.1f", seconds()) + "s"));
        }

        @Override
        protected void applyValue() {
            PartyConfig.get().delaySeconds = seconds();
            PartyConfig.save();
        }
    }

    private static class OpacitySlider extends AbstractSliderButton {
        OpacitySlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), PartyConfig.get().opacity);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Panel opacity: " + Math.round(this.value * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            PartyConfig.get().opacity = Math.round(this.value * 100) / 100.0;
            PartyConfig.save();
        }
    }

    private static class WarpSlider extends AbstractSliderButton {
        private final boolean first;

        WarpSlider(int x, int y, int w, int h, boolean first) {
            super(x, y, w, h, Component.empty(), first
                    ? (PartyConfig.get().warpWaitSeconds - 1.0) / 4.0
                    : (PartyConfig.get().lateWarpSeconds - 0.3) / 2.7);
            this.first = first;
            updateMessage();
        }

        private double seconds() {
            return first ? Math.round((1.0 + this.value * 4.0) * 10) / 10.0
                    : Math.round((0.3 + this.value * 2.7) * 10) / 10.0;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal((first ? "Wait before 1st warp: " : "Late joiner warp delay: ")
                    + String.format("%.1f", seconds()) + "s"));
        }

        @Override
        protected void applyValue() {
            if (first) {
                PartyConfig.get().warpWaitSeconds = seconds();
            } else {
                PartyConfig.get().lateWarpSeconds = seconds();
            }
            PartyConfig.save();
        }
    }

    private final int pw = 240;
    private final int ph = 278;
    private int px;
    private int py;

    public SettingsScreen() {
        super(Component.literal("Party Manager Settings"));
    }

    private static void reopen() {
        PartyConfig.save();
        Minecraft.getInstance().gui.setScreen(new SettingsScreen());
    }

    @Override
    protected void init() {
        PartyConfig c = PartyConfig.get();
        px = this.width / 2 - pw / 2;
        py = Math.max(2, this.height / 2 - ph / 2);
        int x = px + 20;
        int w = pw - 40;
        int y = py + 26;



        addRenderableWidget(new DelaySlider(x, y, w, 18));
        y += 20;

        addRenderableWidget(new OpacitySlider(x, y, w, 18));
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(
                "On invite: " + MODES[c.inviteMode]), b -> {
            c.inviteMode = (c.inviteMode + 1) % 3;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(
                "On mineshaft corpses: " + MODES[c.corpseMode]), b -> {
            c.corpseMode = (c.corpseMode + 1) % 3;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(
                "Invite on corpses: " + (c.autoInvite ? "ON" : "OFF")), b -> {
            c.autoInvite = !c.autoInvite;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(
                "Warp when all join: " + (c.autoWarp ? "ON" : "OFF")), b -> {
            c.autoWarp = !c.autoWarp;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(
                "Send reason msg to invited: " + (c.sendReason ? "ON" : "OFF")), b -> {
            c.sendReason = !c.sendReason;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(new WarpSlider(x, y, w, 20, true));
        y += 20;

        addRenderableWidget(new WarpSlider(x, y, w, 20, false));
        y += 20;

        addRenderableWidget(Button.builder(Component.literal(listening
                ? "Press a key... (Esc = cancel)"
                : "Accept invite key: " + PattuClient.acceptKey().getTranslatedKeyMessage().getString()), b -> {
            listening = true;
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 20;

        addRenderableWidget(Button.builder(Component.literal("Reset to defaults"), b -> {
            PartyConfig.reset();
            reopen();
        }).bounds(x, y, w, 18).build());
        y += 24;

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> {
            PartyConfig.save();
            Minecraft.getInstance().gui.setScreen(new DashScreen());
        }).bounds(x, y, w, 18).build());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening) {
            int code = event.key();
            listening = false;
            KeyMapping k = PattuClient.acceptKey();
            if (code == InputConstants.KEY_ESCAPE) {
                // cancel, keep the old key
            } else if (code == InputConstants.KEY_BACKSPACE || code == InputConstants.KEY_DELETE) {
                k.setKey(InputConstants.UNKNOWN);
            } else {
                k.setKey(InputConstants.Type.KEYSYM.getOrCreate(code));
            }
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
            reopen();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(px, py, px + pw, py + ph, 0xE0181820);
        graphics.outline(px, py, pw, ph, 0xFF4A4A5C);

        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(this.font, "Settings", px + 20, py + 10, 0xFFFFFFFF, true);

    }
}