package pl.pattu.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import pl.pattu.PartyConfig;

/** Reads Hypixel party chat lines (read only) and keeps the party members and the invite inbox. */
final class PartyTracker {
    static final class Invite {
        final String name;
        final long at;

        Invite(String name, long at) {
            this.name = name;
            this.at = at;
        }
    }

    static final List<Invite> invites = new ArrayList<>();
    static final Set<String> members = new LinkedHashSet<>(); // other players, not you
    private record Reason(String text, long at) {}

    private static final java.util.Map<String, Reason> reasons = new java.util.HashMap<>();
    private static final Pattern FROM = Pattern.compile("^From (?:\\[[^\\]]+\\]\\s*)?(\\w{1,16}): (.+)$");
    private static final Pattern REASON = Pattern.compile("^((?:\\d+[VTUL] ?)+)([A-Za-z]{0,12})\\s*$");

    /** Why this player invited you (from their mod's /msg), or null. */
    static String reasonFor(String name) {
        Reason r = reasons.get(name.toLowerCase());
        return r == null ? null : r.text();
    }

    static String leader = "";
    static int version = 0; // goes up whenever anything changes, screens watch it

    private static boolean pendingOpenInbox = false;
    private static long openRequestedAt = 0;
    private static int scanCounter = 0;
    private static boolean corpsesWerePresent = false;

    private static final Pattern INVITE_IN = Pattern.compile("(\\w{1,16}) has invited you to join");
    private static final Pattern INVITED = Pattern.compile(
            "invited (?:\\[[^\\]]+\\]\\s*)?(\\w{1,16}) to (?:your|the) party");
    private static final Pattern ERROR = Pattern.compile(
            "(?i)(couldn't find a player|not online|cannot invite|can't invite|unable to invite)");
    private static final Pattern JOINED = Pattern.compile("(\\w{1,16}) joined the party\\.");
    private static final Pattern YOU_JOINED = Pattern.compile(
            "You have joined (?:\\[[^\\]]+\\]\\s*)?(\\w{1,16})'s? party");
    private static final Pattern LEFT = Pattern.compile("(\\w{1,16}) has left the party\\.");
    private static final Pattern REMOVED1 = Pattern.compile("(\\w{1,16}) was removed from your party");
    private static final Pattern REMOVED2 = Pattern.compile("(\\w{1,16}) has been removed from the party");
    private static final Pattern TRANSFER = Pattern.compile(
            "transferred to (?:\\[[^\\]]+\\]\\s*)?(\\w{1,16}) by");
    private static final Pattern LIST_HEAD = Pattern.compile("^Party Members \\(\\d+\\)");
    private static final Pattern RANK = Pattern.compile("\\[[^\\]]*\\]");
    private static final Pattern WORD = Pattern.compile("\\w{1,16}");

    private PartyTracker() {}

    static String me() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? "" : mc.player.getName().getString();
    }

    static boolean inParty(String name) {
        for (String m : members) {
            if (m.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static void clearParty() {
        if (!members.isEmpty() || !leader.isEmpty()) {
            members.clear();
            leader = "";
            version++;
        }
    }

    private static void addMember(String name, String me) {
        if (name.equalsIgnoreCase(me) || inParty(name)) {
            return;
        }
        members.add(name);
        Invites.onJoined(name);
        version++;
    }

    private static void removeMember(String name) {
        if (members.removeIf(m -> m.equalsIgnoreCase(name))) {
            version++;
        }
    }

    static void onMessage(String raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String text = raw.replace('●', ' ');
        Mineshaft.onChat(text);
        for (String line : text.split("\n")) {
            Matcher fm = FROM.matcher(line.trim());
            if (fm.find()) {
                Matcher rm = REASON.matcher(fm.group(2).trim());
                if (rm.find()) {
                    String v = rm.group(2);
                    String t = rm.group(1).trim() + (v.isEmpty() ? "" : " " + v);
                    reasons.put(fm.group(1).toLowerCase(), new Reason(t, System.currentTimeMillis()));
                    version++;
                    final String from = fm.group(1);
                    if (PartyConfig.get().inviteMode == 0
                            && invites.stream().anyMatch(i -> i.name.equalsIgnoreCase(from))) {
                        alertInvite(Minecraft.getInstance(), from, false); // add the reason, no 2nd sound
                    }
                }
            }
        }
        String me = me();
        long now = System.currentTimeMillis();

        Matcher m = INVITE_IN.matcher(text);
        if (m.find() && !m.group(1).equalsIgnoreCase(me)) {
            addInvite(m.group(1), now);
        }
        m = INVITED.matcher(text);
        while (m.find()) {
            Invites.onInviteConfirmed(m.group(1));
        }
        if (ERROR.matcher(text).find()) {
            Invites.onInviteError();
        }

        // party list lines (answer to /p list)
        for (String line : text.split("\n")) {
            String l = line.trim();
            if (LIST_HEAD.matcher(l).find()) {
                members.clear();
                leader = "";
                version++;
            } else if (l.startsWith("Party Leader:")) {
                for (String n : namesIn(l.substring("Party Leader:".length()))) {
                    leader = n;
                    addMember(n, me);
                }
            } else if (l.startsWith("Party Moderators:") || l.startsWith("Party Members:")) {
                String rest = l.substring(l.indexOf(':') + 1);
                for (String n : namesIn(rest)) {
                    addMember(n, me);
                }
            }
        }

        m = YOU_JOINED.matcher(text);
        if (m.find()) {
            members.clear();
            leader = m.group(1);
            addMember(m.group(1), me);
            version++;
        }
        m = JOINED.matcher(text);
        while (m.find()) {
            addMember(m.group(1), me);
        }
        m = LEFT.matcher(text);
        while (m.find()) {
            removeMember(m.group(1));
        }
        m = REMOVED1.matcher(text);
        while (m.find()) {
            removeMember(m.group(1));
        }
        m = REMOVED2.matcher(text);
        while (m.find()) {
            removeMember(m.group(1));
        }
        m = TRANSFER.matcher(text);
        if (m.find()) {
            leader = m.group(1);
            version++;
        }
        if (text.contains("You left the party")
                || text.contains("has disbanded the party")
                || text.contains("The party was disbanded")
                || text.contains("You have been kicked from the party")
                || text.contains("You are not currently in a party")
                || text.contains("You are not in a party")) {
            clearParty();
        }
    }

    private static List<String> namesIn(String s) {
        List<String> out = new ArrayList<>();
        Matcher w = WORD.matcher(RANK.matcher(s).replaceAll(" "));
        while (w.find()) {
            out.add(w.group());
        }
        return out;
    }

    private static void addInvite(String name, long now) {
        invites.removeIf(i -> i.name.equalsIgnoreCase(name));
        invites.add(new Invite(name, now));
        version++;
        int mode = PartyConfig.get().inviteMode;
        if (mode == 1) {
            pendingOpenInbox = true;
            openRequestedAt = now;
        } else if (mode == 0) {
            alertInvite(Minecraft.getInstance(), name, true);
        }
    }

    /** Accepts the invite at the top of the inbox (one key press = one command). */
    static void acceptTop() {
        if (invites.isEmpty()) {
            Invites.setStatus("No invites", 2000);
            return;
        }
        String n = invites.get(0).name;
        if (Invites.valid(n)) {
            Invites.command("p accept " + n);
            ignore(n);
        }
    }

    /** Small alert above the hotbar (and a sound) instead of opening a screen. */
    static void alertInvite(Minecraft mc, String name, boolean sound) {
        if (mc.player == null) {
            return;
        }
        String why = reasonFor(name);
        var key = PattuClient.acceptKey();
        String msg = "Party invite from " + name + (why != null ? " (" + why + ")" : "")
                + (key != null && !key.isUnbound() ? " - press " + key.getTranslatedKeyMessage().getString()
                + " to accept" : "");
        mc.player.sendSystemMessage(Component.literal("\u00a7b[Party Manager] \u00a7f" + msg));
        if (sound) {
            mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        }
    }

    static void alertCorpses(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        var key = PattuClient.openKey();
        String msg = "Mineshaft: " + Mineshaft.reasonText()
                + (key != null && !key.isUnbound() ? " - press " + key.getTranslatedKeyMessage().getString()
                + " to open Party Manager" : "");
        mc.player.sendSystemMessage(Component.literal("\u00a7b[Party Manager] \u00a7f" + msg));
        mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 0.9f);
    }

    static void ignore(String name) {
        if (invites.removeIf(i -> i.name.equalsIgnoreCase(name))) {
            version++;
        }
    }

    static void clearInvites() {
        if (!invites.isEmpty()) {
            invites.clear();
            version++;
        }
    }

    /** Called every client tick. */
    static void tick(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (invites.removeIf(i -> now - i.at > 62000)) {
            version++;
        }
        reasons.values().removeIf(r -> now - r.at() > 120000);
        Invites.tick(now);
        AutoRun.fast(now);

        boolean free = mc.mouseHandler.isMouseGrabbed(); // true when no menu is open

        if (pendingOpenInbox) {
            if (free) {
                pendingOpenInbox = false;
                mc.gui.setScreen(new DashScreen());
                return;
            } else if (now - openRequestedAt > 10000) {
                pendingOpenInbox = false;
            }
        }

        scanCounter++;
        if (scanCounter >= 20) {
            scanCounter = 0;
            Mineshaft.scan(mc);
            boolean present = !Mineshaft.presentTypes().isEmpty();
            if (present && !corpsesWerePresent && PartyConfig.get().corpseMode == 1 && free) {
                mc.gui.setScreen(new DashScreen());
            } else if (present && !corpsesWerePresent && PartyConfig.get().corpseMode == 0) {
                alertCorpses(mc);
            }
            corpsesWerePresent = present;
            AutoRun.tick(present);
        }
    }
}
