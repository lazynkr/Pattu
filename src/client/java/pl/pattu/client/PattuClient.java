package pl.pattu.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class PattuClient implements ClientModInitializer {
    private static KeyMapping openMenuKey;
    private static KeyMapping acceptKey;

    static KeyMapping openKey() {
        return openMenuKey;
    }

    static KeyMapping acceptKey() {
        return acceptKey;
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("pattu", "party_manager"));

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pattu.open_menu",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_P,
                category));

        acceptKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pattu.accept_invite",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_Y,
                category));

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                PartyTracker.onMessage(message.getString());
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PartyTracker.tick(client);
            while (acceptKey.consumeClick()) {
                PartyTracker.acceptTop(); // one key press = one /p accept
            }
            while (openMenuKey.consumeClick()) {
                if (client.player == null) {
                    return;
                }
                client.gui.setScreen(new DashScreen());
            }
        });
    }
}