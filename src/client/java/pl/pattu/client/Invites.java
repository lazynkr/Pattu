package pl.pattu.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import pl.pattu.PartyConfig;

/** Sends party commands (one click = one command) and remembers who was invited. */
final class Invites {
    private record Rec(String name, long at) {}

    static final long FAIL_MS = 10 * 60 * 1000L;
    static final long WAIT_MS = 60 * 1000L;

    private static long lastSendAt = 0;
    private static long errorAt = 0;
    private static final Map<String, Rec> pending = new LinkedHashMap<>();
    private static final Map<String, Rec> waiting = new HashMap<>();
    private static final Map<String, Rec> failed = new HashMap<>();
    private static String status = "";
    private static long statusUntil = 0;

    private Invites() {}

    static long lastSendAt() {
        return lastSendAt;
    }

    static void setStatus(String text, long ms) {
        status = text;
        statusUntil = System.currentTimeMillis() + ms;
    }

    static String status() {
        return System.currentTimeMillis() < statusUntil ? status : "";
    }

    static boolean valid(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{1,16}");
    }

    /** Sends ONE command: /p invite a b c. Returns a short message for the status line. */
    static String sendInvite(List<String> names) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return "Not in a world";
        }
        List<String> ok = new ArrayList<>();
        for (String n : names) {
            if (valid(n) && !ok.contains(n)) {
                ok.add(n);
            }
        }
        if (ok.isEmpty()) {
            return "Nobody to invite";
        }
        long now = System.currentTimeMillis();
        long left = PartyConfig.get().delayMs() - (now - lastSendAt);
        if (left > 0) {
            return "Wait " + String.format("%.1f", left / 1000.0) + "s";
        }
        mc.player.connection.sendCommand("p invite " + String.join(" ", ok));
        lastSendAt = now;
        for (String n : ok) {
            String key = n.toLowerCase();
            Rec r = new Rec(n, now);
            pending.put(key, r);
            waiting.put(key, r);
            failed.remove(key);
        }
        AutoRun.onInviteSent(ok);
        return "Invited " + String.join(", ", ok);
    }

    /** Sends one party command such as "p kick Name" or "p warp". */
    static void command(String cmd) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        mc.player.connection.sendCommand(cmd);
        setStatus("Sent /" + cmd, 2500);
    }

    static void onInviteConfirmed(String name) {
        pending.remove(name.toLowerCase());
    }

    static void onJoined(String name) {
        String key = name.toLowerCase();
        pending.remove(key);
        waiting.remove(key);
        failed.remove(key);
    }

    static void onInviteError() {
        errorAt = System.currentTimeMillis();
    }

    static void tick(long now) {
        List<String> done = new ArrayList<>();
        for (Map.Entry<String, Rec> e : pending.entrySet()) {
            Rec r = e.getValue();
            if (now - r.at() > 4000) {
                done.add(e.getKey());
            }
        }
        for (String key : done) {
            Rec r = pending.remove(key);
            // only call it a failure when Hypixel also printed an error after we sent it
            if (r != null && errorAt >= r.at()) {
                failed.put(key, new Rec(r.name(), now));
                waiting.remove(key);
                PartyTracker.version++;
            }
        }
        waiting.values().removeIf(r -> now - r.at() > WAIT_MS);
        failed.values().removeIf(r -> now - r.at() > FAIL_MS);
    }

    static boolean isFailed(String name) {
        return failed.containsKey(name.toLowerCase());
    }

    static boolean waiting(String name) {
        return waiting.containsKey(name.toLowerCase());
    }

    static int waitingCount() {
        return waiting.size();
    }

    static List<String> waitingNames() {
        List<String> out = new ArrayList<>();
        for (Rec r : waiting.values()) {
            out.add(r.name());
        }
        return out;
    }

    static List<String> failedNames() {
        List<String> out = new ArrayList<>();
        for (Rec r : failed.values()) {
            out.add(r.name());
        }
        return out;
    }

    static void clearFailed() {
        failed.clear();
        PartyTracker.version++;
    }
}
