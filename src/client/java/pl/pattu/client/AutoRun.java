package pl.pattu.client;

import java.util.List;
import pl.pattu.PartyConfig;

/**
 * Optional helpers, both OFF by default.
 * Auto invite: when corpses show up, invite the best matches once.
 * Auto warp: after an invite, wait a little, warp when the first player joined,
 * then warp again (short delay) for every late joiner, until the party is full.
 */
final class AutoRun {
    private static boolean invitedThisShaft = false;
    private static boolean armed = false;
    private static boolean firstWarpDone = false;
    private static long armedAt = 0;
    private static long dueAt = 0;
    private static int warpedCount = 0;
    private static final java.util.ArrayDeque<String> msgQueue = new java.util.ArrayDeque<>();
    private static long nextMsgAt = 0;

    private AutoRun() {}

    private static void disarm() {
        armed = false;
        firstWarpDone = false;
        dueAt = 0;
        warpedCount = 0;
    }

    /** After an invite in a mineshaft: queue "/msg name 1L 1U 1T jasper" for each invited player. */
    private static void queueReasons(List<String> names) {
        if (!PartyConfig.get().sendReason) {
            return;
        }
        String text = Mineshaft.reasonText();
        if (text.isEmpty()) {
            return;
        }
        for (String n : names) {
            if (Invites.valid(n)) {
                msgQueue.add("msg " + n + " " + text);
            }
        }
        nextMsgAt = System.currentTimeMillis() + 200;
    }

    /** Called by Invites after any invite was sent (button or auto). */
    static void onInviteSent(List<String> names) {
        queueReasons(names);
        if (!PartyConfig.get().autoWarp || Mineshaft.presentTypes().isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!armed) {
            armed = true;
            firstWarpDone = false;
            warpedCount = PartyTracker.members.size();
        }
        armedAt = now;
    }

    /** About once a second: auto invite and reset when the corpses are gone. */
    static void tick(boolean corpsesPresent) {
        PartyConfig c = PartyConfig.get();
        if (!corpsesPresent) {
            invitedThisShaft = false;
            disarm();
            return;
        }
        if (c.autoInvite && !invitedThisShaft) {
            List<String> names = Mineshaft.pick();
            if (!names.isEmpty()) {
                String r = Invites.sendInvite(names);
                if (r.startsWith("Invited")) {
                    invitedThisShaft = true;
                    Invites.setStatus("Auto: " + r, 4000);
                    PartyTracker.version++;
                }
            }
        }
    }

    /** Every client tick: the warp sequence (needs fine timing). */
    static void fast(long now) {
        PartyConfig c = PartyConfig.get();
        if (!msgQueue.isEmpty() && now >= nextMsgAt) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.connection.sendCommand(msgQueue.poll()); // one message every 0.2s
            } else {
                msgQueue.clear();
            }
            nextMsgAt = now + 200;
        }
        if (!armed || !c.autoWarp) {
            return;
        }
        if (Mineshaft.presentTypes().isEmpty() || now - armedAt > 65000) {
            disarm();
            return;
        }
        int joined = PartyTracker.members.size();
        if (joined > warpedCount) {
            if (dueAt == 0) {
                if (!firstWarpDone) {
                    // first join: wait until the invite wait time is over (instantly if already over)
                    dueAt = Math.max(now, armedAt + Math.round(c.warpWaitSeconds * 1000));
                } else {
                    dueAt = now + Math.round(c.lateWarpSeconds * 1000);
                }
            }
            if (now >= dueAt) {
                Invites.command("p warp");
                warpedCount = PartyTracker.members.size();
                firstWarpDone = true;
                dueAt = 0;
                PartyTracker.version++;
            }
        } else {
            dueAt = 0;
        }
        // stop when the party is full, or nobody is left to wait for
        if (firstWarpDone && joined == warpedCount
                && (joined >= 3 || Invites.waitingCount() == 0)) {
            disarm();
        }
    }
}
