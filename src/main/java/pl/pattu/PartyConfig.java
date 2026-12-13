package pl.pattu;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class PartyConfig {
    public int sizeIndex = 1;
    public double delaySeconds = 2.0;
    public double opacity = 1.0;
    public int inviteMode = 0; // what happens on a new invite: 0 alert + sound, 1 open the screen, 2 nothing
    public int corpseMode = 0; // same for mineshaft corpses
    public boolean vanguardOnly = true;
    public boolean autoInvite = false;
    public boolean autoWarp = false;
    public boolean sendReason = false;
    public double warpWaitSeconds = 2.0; // wait after invite before the first warp
    public double lateWarpSeconds = 1.0; // delay before warping for a late joiner

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static PartyConfig instance = new PartyConfig();
    private static Path file;

    public static PartyConfig get() {
        return instance;
    }

    public static void load(Path configDir) {
        file = configDir.resolve("partymanager-settings.json");
        try {
            if (Files.exists(file)) {
                PartyConfig loaded = GSON.fromJson(Files.readString(file), PartyConfig.class);
                if (loaded != null) {
                    instance = loaded;
                }
            } else {
                save();
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
        instance.clamp();
    }

    public static void save() {
        if (file == null) {
            return;
        }
        try {
            Files.writeString(file, GSON.toJson(instance));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void reset() {
        instance = new PartyConfig();
        save();
    }

    private void clamp() {
        sizeIndex = Math.max(0, Math.min(2, sizeIndex));
        inviteMode = Math.max(0, Math.min(2, inviteMode));
        corpseMode = Math.max(0, Math.min(2, corpseMode));
        delaySeconds = Math.max(0.5, Math.min(5.0, delaySeconds));
        opacity = Math.max(0.0, Math.min(1.0, opacity));
        warpWaitSeconds = Math.max(1.0, Math.min(5.0, warpWaitSeconds));
        lateWarpSeconds = Math.max(0.3, Math.min(3.0, lateWarpSeconds));
    }

    public double scale() {
        return 1.0;
    }

    public long delayMs() {
        return Math.round(delaySeconds * 1000);
    }

    public int panelAlpha() {
        return (int) Math.round(opacity * 255);
    }
}