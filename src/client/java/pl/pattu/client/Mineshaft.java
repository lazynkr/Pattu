package pl.pattu.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import pl.pattu.PartyConfig;
import pl.pattu.PartyData;

/** Reads the tab list (read only) to see the mineshaft corpses, and picks who to invite. */
final class Mineshaft {
    /** Priority order: first is the most important. */
    static final String[] TYPES = {"Vanguard", "Tungsten", "Umber", "Lapis"};
    static final String[] LABELS = {"V", "T", "U", "L"};

    static boolean inMineshaft = false;
    static final Map<String, Integer> counts = new LinkedHashMap<>();
    private static long lastScan = 0;
    private static boolean chatVanguard = false;
    private static long chatVanguardAt = 0;
    private static long lastInShaft = 0;
    private static long pendingChatAt = 0;
    static final String[] VARIANTS = {"Amber", "Amethyst", "Aquamarine", "Citrine", "Jade", "Jasper",
        "Onyx", "Opal", "Peridot", "Ruby", "Sapphire", "Topaz"};
    static String variant = "";

    private static String variantIn(String line) {
        String low = line.toLowerCase();
        for (String v : VARIANTS) {
            if (low.contains(v.toLowerCase())) {
                return v;
            }
        }
        return "";
    }

    /** Short reason text, like "1L 1U 1T jasper". Empty when there are no corpses. */
    static String reasonText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < TYPES.length; i++) {
            Integer c = counts.get(TYPES[i]);
            if (c != null && c > 0) {
                sb.append(c).append(LABELS[i]).append(' ');
            }
        }
        if (sb.length() == 0) {
            return "";
        }
        if (!variant.isEmpty()) {
            sb.append(variant.toLowerCase());
        }
        return sb.toString().trim();
    }

    /** Reads chat (read only): Hypixel prints a Vanguard line when you enter a Vanguard mineshaft. */
    static void onChat(String text) {
        String t = text.trim();
        if (inMineshaft && t.toLowerCase().contains("mineshaft") && !t.matches("^[^:]{0,40}:\\s.*")) {
            String v = variantIn(t);
            if (!v.isEmpty()) {
                variant = v;
            }
        }
        if (!t.toLowerCase().contains("vanguard")) {
            return;
        }
        // ignore normal player chat like "[MVP+] Name: ..." or "Party > Name: ..."
        if (t.matches("^[^:]{0,40}:\\s.*")) {
            return;
        }
        if (!inMineshaft) {
            pendingChatAt = System.currentTimeMillis(); // tab list may lag, check again on next scan
            return;
        }
        chatVanguard = true;
        chatVanguardAt = System.currentTimeMillis();
        lastInShaft = chatVanguardAt;
        PartyTracker.version++;
    }

    private Mineshaft() {}

    static void scan(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastScan < 400) {
            return;
        }
        lastScan = now;
        counts.clear();
        inMineshaft = false;
        var conn = mc.getConnection();
        if (conn == null) {
            return;
        }
        Map<String, Integer> found = new LinkedHashMap<>();
        for (var info : conn.getOnlinePlayers()) {
            var name = info.getTabListDisplayName();
            if (name == null) {
                continue;
            }
            String s = name.getString().trim();
            if (s.startsWith("Area:") && s.toLowerCase().contains("mineshaft")) {
                inMineshaft = true;
                String v = variantIn(s);
                if (!v.isEmpty()) {
                    variant = v;
                }
            }
            String up = s.toUpperCase();
            if (!up.contains("NOT LOOTED")) {
                continue;
            }
            for (String t : TYPES) {
                if (up.startsWith(t.toUpperCase() + ":")) {
                    found.merge(t, 1, Integer::sum);
                }
            }
        }
        if (!inMineshaft && now - lastInShaft > 10000) {
            variant = "";
        }
        if (inMineshaft) {
            lastInShaft = now;
            if (pendingChatAt > 0 && now - pendingChatAt < 15000) {
                chatVanguard = true;
                chatVanguardAt = now;
            }
            pendingChatAt = 0;
        }
        if (chatVanguard && ((!inMineshaft && now - lastInShaft > 10000) || now - chatVanguardAt > 20 * 60000L)) {
            chatVanguard = false;
        }
        if (chatVanguard && !found.containsKey("Vanguard")) {
            found.put("Vanguard", 1);
        }
        for (String t : TYPES) {
            if (found.containsKey(t)) {
                counts.put(t, found.get(t));
            }
        }
    }

    static List<String> presentTypes() {
        return new ArrayList<>(counts.keySet());
    }

    static int freeSlots() {
        return Math.max(0, 3 - PartyTracker.members.size() - Invites.waitingCount());
    }

    private record Scored(PartyData.Player p, int matches, boolean van, int idx) {}

    /** Players to invite, best first. Away, offline-marked, already invited or already in party are skipped. */
    static List<PartyData.Player> candidates() {
        List<String> present = presentTypes();
        List<PartyData.Player> out = new ArrayList<>();
        List<PartyData.Player> list = PartyData.groups.get(PartyData.mineshaftGroup());
        if (list == null || present.isEmpty()) {
            return out;
        }
        boolean vanguardOnly = PartyConfig.get().vanguardOnly && present.contains("Vanguard");
        List<Scored> scored = new ArrayList<>();
        int idx = 0;
        for (PartyData.Player p : list) {
            idx++;
            if (p.away || Invites.isFailed(p.name) || Invites.waiting(p.name)
                    || PartyTracker.inParty(p.name)) {
                continue;
            }
            int matches = 0;
            boolean van = false;
            for (String t : present) {
                if (p.needs != null && p.needs.contains(t)) {
                    matches++;
                    if (t.equals("Vanguard")) {
                        van = true;
                    }
                }
            }
            if (matches == 0) {
                continue;
            }
            if (vanguardOnly && !van) {
                continue;
            }
            scored.add(new Scored(p, matches, van, idx));
        }
        scored.sort(Comparator.comparing((Scored s) -> !s.van())
                .thenComparingInt(s -> -s.matches())
                .thenComparing(s -> !s.p().fav)
                .thenComparingInt(Scored::idx));
        for (Scored s : scored) {
            out.add(s.p());
        }
        return out;
    }

    static List<String> pick() {
        List<String> names = new ArrayList<>();
        int slots = freeSlots();
        for (PartyData.Player p : candidates()) {
            if (names.size() >= slots) {
                break;
            }
            names.add(p.name);
        }
        return names;
    }
}
