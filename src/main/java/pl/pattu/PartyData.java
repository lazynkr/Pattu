package pl.pattu;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PartyData {
    public static class Player {
        public String name;
        public String note = "";
        public boolean fav = false;
        public boolean away = false;
        public List<String> needs = new ArrayList<>();
        public String role = "";

        public Player() {}

        public Player(String name) {
            this.name = name;
        }
    }

    public static final Map<String, List<Player>> groups = new LinkedHashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file;

    public static void load(Path configDir) {
        file = configDir.resolve("partymanager.json");
        try {
            if (Files.exists(file)) {
                groups.clear();
                JsonElement root = JsonParser.parseString(Files.readString(file));
                if (root.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
                        List<Player> list = new ArrayList<>();
                        if (entry.getValue().isJsonArray()) {
                            for (JsonElement el : entry.getValue().getAsJsonArray()) {
                                if (el.isJsonPrimitive()) {
                                    list.add(new Player(el.getAsString()));
                                } else if (el.isJsonObject()) {
                                    Player p = GSON.fromJson(el, Player.class);
                                    if (p != null && p.name != null) {
                                        if (p.note == null) {
                                            p.note = "";
                                        }
                                        if (p.needs == null) {
                                            p.needs = new ArrayList<>();
                                        }
                                        if (p.role == null) {
                                            p.role = "";
                                        }
                                        list.add(p);
                                    }
                                }
                            }
                        }
                        groups.put(entry.getKey(), list);
                    }
                }
            } else {
                groups.put("Dungeons", new ArrayList<>());
                groups.put("Mining", new ArrayList<>());
                groups.put("Vanguard", new ArrayList<>());
                save();
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    public static void save() {
        try {
            Files.writeString(file, GSON.toJson(groups));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static Player find(String group, String name) {
        List<Player> list = groups.get(group);
        if (list == null) {
            return null;
        }
        for (Player p : list) {
            if (p.name.equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }

    public static boolean addPlayer(String group, String name) {
        List<Player> list = groups.computeIfAbsent(group, g -> new ArrayList<>());
        if (find(group, name) != null) {
            return false;
        }
        list.add(new Player(name));
        save();
        return true;
    }

    public static void removePlayer(String group, String name) {
        List<Player> list = groups.get(group);
        if (list != null) {
            list.removeIf(p -> p.name.equalsIgnoreCase(name));
            save();
        }
    }

    public static void setNote(String group, String name, String note) {
        Player p = find(group, name);
        if (p != null) {
            p.note = note;
            save();
        }
    }

    public static void toggleFav(String group, String name) {
        Player p = find(group, name);
        if (p != null) {
            p.fav = !p.fav;
            save();
        }
    }

    public static void toggleAway(String group, String name) {
        Player p = find(group, name);
        if (p != null) {
            p.away = !p.away;
            save();
        }
    }

    public static void toggleNeed(String group, String name, String type) {
        Player p = find(group, name);
        if (p != null) {
            if (p.needs == null) {
                p.needs = new ArrayList<>();
            }
            if (!p.needs.remove(type)) {
                p.needs.add(type);
            }
            save();
        }
    }

    /** The group used by the Mineshaft tab (created if missing). */
    public static String mineshaftGroup() {
        for (String k : groups.keySet()) {
            if (k.equalsIgnoreCase("Mineshaft")) {
                return k;
            }
        }
        addGroup("Mineshaft");
        return "Mineshaft";
    }

    public static void addGroup(String group) {
        groups.computeIfAbsent(group, g -> new ArrayList<>());
        save();
    }

    public static void setRole(String group, String name, String role) {
        Player p = find(group, name);
        if (p != null) {
            p.role = role;
            save();
        }
    }

    public static void removeGroup(String group) {
        if (group == null || group.equalsIgnoreCase("Mineshaft")) {
            return; // the Mineshaft group is locked
        }
        groups.remove(group);
        save();
    }
}