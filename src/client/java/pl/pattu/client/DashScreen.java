package pl.pattu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.pattu.PartyData;

/** The main Party Manager screen: party on the left, players in the middle, inbox + mineshaft on the right. */
public class DashScreen extends Screen {
    private static final int WANT_W = 464;
    private static final int WANT_H = 440;
    private static final int LW = 100; // left column width
    private static final int RW = 116; // right column width
    private static final int CARD_H = 46;
    private static final int[] CORPSE_COLORS = {0xFFB388FF, 0xFFC0C0C8, 0xFFC68B59, 0xFF4D7CFF};

    private static String keepGroup = null;
    private static String keepSearch = "";
    private static String keepInput = "";
    private static int keepPage = 0;
    private static String pendingKey = null;
    private static long pendingAt = 0;
    private static String flashName = "";
    private static long flashAt = 0;
    private static final List<String> keepSel = new ArrayList<>();
    private static boolean keepSelectMode = false;
    private static String selGroup = null;

    /** A button we draw ourselves (the real widget behind it is invisible). */
    private static final class Btn {
        final int x;
        final int y;
        final int w;
        final int h;
        Supplier<String> label = () -> "";
        IntSupplier fg = () -> 0xFFDDDDEE;
        IntSupplier bg = () -> 0xFF22222A;
        BooleanSupplier enabled = () -> true;
        String tip = null;

        Btn(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private record TabRect(int x, int w, String name, int color, boolean selected) {}

    private record Card(int x, int y, PartyData.Player p) {}

    private int px;
    private int py;
    private int pw;
    private int ph;
    private int bottom;
    private int lx;
    private int rx;
    private int midX;
    private int midW;
    private int cardW;
    private int cardGap;
    private int perPage;
    private int cardsY;
    private int statusY;
    private int pageY;
    private int addY;
    private int invY;
    private int seen;
    private boolean dirty = false;
    private String lastSig = "";
    private int page;
    private int pages = 1;
    private String selected;
    private int gc;
    private EditBox search;
    private EditBox input;
    private final List<Btn> btns = new ArrayList<>();
    private final List<TabRect> tabs = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private final List<String> memberRows = new ArrayList<>();

    public DashScreen() {
        super(Component.literal("Party Manager"));
    }

    private void reopen() {
        if (search != null) {
            keepSearch = search.getValue();
        }
        if (input != null) {
            keepInput = input.getValue();
        }
        Minecraft.getInstance().gui.setScreen(new DashScreen());
    }

    private static boolean confirm(String key) {
        long now = System.currentTimeMillis();
        if (key.equals(pendingKey) && now - pendingAt < 2500) {
            pendingKey = null;
            return true;
        }
        pendingKey = key;
        pendingAt = now;
        return false;
    }

    private static boolean armed(String key) {
        return key.equals(pendingKey) && System.currentTimeMillis() - pendingAt < 2500;
    }

    /** Creates an invisible click target plus the drawing info for it. */
    private Btn btn(int x, int y, int w, int h, Supplier<String> label, String tip, Runnable action) {
        Btn b = new Btn(x, y, w, h);
        b.label = label;
        b.tip = tip;
        addRenderableWidget(Button.builder(Component.empty(), x0 -> {
                    if (b.enabled.getAsBoolean()) {
                        action.run();
                    }
                })
                .bounds(x, y, w, h).build());
        btns.add(b);
        return b;
    }

    @Override
    protected void init() {
        pw = Math.min(WANT_W, this.width - 8);
        ph = Math.min(WANT_H, this.height - 8);
        px = this.width / 2 - pw / 2;
        py = Math.max(2, this.height / 2 - ph / 2);
        bottom = py + ph - 8;
        lx = px + 8;
        rx = px + pw - 8 - RW;
        midX = px + 8 + LW + 8;
        midW = rx - 8 - midX;
        cardW = (midW - 4) / 2;
        invY = bottom - 28;
        addY = invY - 26;
        pageY = addY - 22;
        statusY = pageY - 14;
        cardsY = py + 62;
        int areaH = statusY - 4 - cardsY;
        int rows = Math.max(1, (areaH + 4) / (CARD_H + 4));
        cardGap = rows > 1 ? Math.max(2, Math.min(10, (areaH - rows * CARD_H) / (rows - 1))) : 4;
        perPage = rows * 2;

        seen = PartyTracker.version;
        lastSig = signature();
        btns.clear();
        tabs.clear();
        cards.clear();
        memberRows.clear();

        PartyData.mineshaftGroup();
        List<String> groupNames = new ArrayList<>(PartyData.groups.keySet());
        selected = keepGroup != null && PartyData.groups.containsKey(keepGroup)
                ? keepGroup : groupNames.get(0);
        keepGroup = selected;
        if (!selected.equals(selGroup)) {
            keepSel.clear();
            keepSelectMode = false;
            selGroup = selected;
        }
        gc = Nav.groupColor(selected);
        final String group = selected;

        // ---- header ----
        int searchW = Math.max(60, px + pw - 90 - midX);
        if (search == null) {
            search = new EditBox(this.font, midX, py + 4, searchW, 20, Component.literal("Search"));
            search.setMaxLength(20);
            search.setValue(keepSearch);
            search.setResponder(v -> {
                if (!v.equals(keepSearch)) {
                    keepSearch = v; // filter the cards while typing
                    keepPage = 0;
                    dirty = true;
                }
            });
        }
        search.setX(midX);
        search.setY(py + 4);
        search.setWidth(searchW);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.empty(),
                        b -> Minecraft.getInstance().gui.setScreen(new SettingsScreen()))
                .bounds(px + pw - 86, py + 4, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"),
                        b -> Minecraft.getInstance().gui.setScreen(null))
                .bounds(px + pw - 62, py + 4, 54, 20).build());

        // ---- group tabs (middle column) ----
        int tx = midX;
        for (int i = 0; i < groupNames.size(); i++) {
            final String g = groupNames.get(i);
            int w = this.font.width(g) + 14;
            if (tx + w > midX + midW) {
                break;
            }
            tabs.add(new TabRect(tx, w, g, Nav.COLORS[i % Nav.COLORS.length], g.equals(group)));
            addRenderableWidget(Button.builder(Component.empty(), b -> {
                        keepGroup = g;
                        keepPage = 0;
                        reopen();
                    })
                    .bounds(tx, py + 38, w, 18).build());
            tx += w + 3;
        }

        // ---- player cards ----
        String q = keepSearch.trim().toLowerCase();
        List<PartyData.Player> list = new ArrayList<>();
        for (PartyData.Player p : PartyData.groups.get(group)) {
            if (q.isEmpty() || p.name.toLowerCase().contains(q) || p.note.toLowerCase().contains(q)
                    || (p.role != null && p.role.toLowerCase().contains(q))) {
                list.add(p);
            }
        }
        list.sort((a, b) -> Boolean.compare(b.fav, a.fav));
        pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(keepPage, pages - 1));
        keepPage = page;
        for (int i = 0; i < perPage && page * perPage + i < list.size(); i++) {
            PartyData.Player p = list.get(page * perPage + i);
            int cx = midX + (i % 2) * (cardW + 4);
            int cy = cardsY + (i / 2) * (CARD_H + cardGap);
            cards.add(new Card(cx, cy, p));
            final String name = p.name;
            addRenderableWidget(Button.builder(Component.empty(), b -> {
                        if (p.away) {
                            Invites.setStatus(name + " is away", 2000);
                        } else if (keepSelectMode) {
                            if (!keepSel.remove(name)) {
                                if (keepSel.size() >= 4) {
                                    Invites.setStatus("Max 4 selected", 2000);
                                } else {
                                    keepSel.add(name);
                                }
                            }
                        } else {
                            Invites.setStatus(shortStatus(Invites.sendInvite(List.of(name))), 2000);
                            flashName = name;
                            flashAt = System.currentTimeMillis();
                        }
                    })
                    .bounds(cx, cy, cardW - 12, CARD_H).build());
            addRenderableWidget(Button.builder(Component.empty(),
                            b -> Minecraft.getInstance().gui.setScreen(new PlayerEditScreen(group, name)))
                    .bounds(cx + cardW - 12, cy, 12, CARD_H).build());
        }

        // ---- page row ----
        Btn prev = btn(midX, pageY, 18, 16, () -> "<", "Previous page", () -> {
            keepPage = page - 1;
            reopen();
        });
        prev.enabled = () -> page > 0;
        Btn next = btn(midX + 20, pageY, 18, 16, () -> ">", "Next page", () -> {
            keepPage = page + 1;
            reopen();
        });
        next.enabled = () -> page < pages - 1;
        Btn sel = btn(midX + 40, pageY, 62, 16,
                () -> "Select: " + (keepSelectMode ? "ON" : "OFF"),
                "Turn on, click up to 4 players, then press the green Invite button", () -> {
                    keepSelectMode = !keepSelectMode;
                    if (!keepSelectMode) {
                        keepSel.clear();
                    }
                });
        sel.fg = () -> keepSelectMode ? 0xFF6EE08A : 0xFFDDDDEE;
        sel.bg = () -> keepSelectMode ? 0xFF1F3A28 : 0xFF22222A;
        Btn del = btn(midX + midW - 36, pageY, 36, 16,
                () -> armed("g") ? "!" : "Del", "Delete this group (click twice). The Mineshaft group is locked.", () -> {
                    if (confirm("g")) {
                        PartyData.removeGroup(group);
                        keepGroup = null;
                        keepPage = 0;
                        reopen();
                    }
                });
        del.enabled = () -> !group.equalsIgnoreCase("Mineshaft");
        del.fg = () -> armed("g") ? 0xFFFFFFFF : 0xFFFF8A8A;
        del.bg = () -> armed("g") ? 0xFFB03030 : 0xFF22222A;

        // ---- add row ----
        if (input == null) {
            input = new EditBox(this.font, midX, addY, midW - 112, 20, Component.literal("Name"));
            input.setMaxLength(16);
            input.setValue(keepInput);
        }
        input.setX(midX);
        input.setY(addY);
        input.setWidth(midW - 112);
        addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("+Player"), b -> {
                    String name = input.getValue().trim();
                    if (!Invites.valid(name)) {
                        Invites.setStatus("Names: 1-16 letters, numbers, _", 3000);
                    } else if (PartyData.addPlayer(group, name)) {
                        keepInput = "";
                        keepSearch = "";
                        keepPage = 999;
                        reopen();
                    } else {
                        Invites.setStatus(name + " is already in " + group, 2500);
                    }
                })
                .bounds(midX + midW - 108, addY, 54, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+Group"), b -> {
                    String name = input.getValue().trim();
                    if (name.isEmpty()) {
                        return;
                    }
                    if (PartyData.groups.containsKey(name)) {
                        Invites.setStatus("Group already exists", 2000);
                        return;
                    }
                    PartyData.addGroup(name);
                    keepGroup = name;
                    keepInput = "";
                    keepPage = 0;
                    reopen();
                })
                .bounds(midX + midW - 52, addY, 52, 20).build());

        // ---- invite the needed players (mineshaft) ----
        final boolean isMine = group.equalsIgnoreCase("Mineshaft");
        Btn inv = btn(midX, invY, midW, 28, () -> {
            List<String> chosen = selectedNames();
            if (!chosen.isEmpty()) {
                return "Invite selected (" + chosen.size() + ")";
            }
            if (isMine) {
                List<String> pick = Mineshaft.pick();
                if (pick.isEmpty()) {
                    return "No one to invite";
                }
                return "Invite " + pick.size() + ": " + String.join(", ", pick);
            }
            return "Select players, then invite";
        }, "Sends ONE /p invite with up to 4 names", () -> {
            List<String> chosen = selectedNames();
            if (!chosen.isEmpty()) {
                String r = Invites.sendInvite(chosen);
                Invites.setStatus(shortStatus(r), 2500);
                if (r.startsWith("Invited")) {
                    keepSel.clear();
                }
            } else if (isMine) {
                List<String> pick = Mineshaft.pick();
                Invites.setStatus(pick.isEmpty() ? "Nobody to invite"
                        : shortStatus(Invites.sendInvite(pick)), 2500);
            }
        });
        inv.enabled = () -> !selectedNames().isEmpty() || (isMine && !Mineshaft.pick().isEmpty());
        inv.bg = () -> 0xFF1F3A28;
        inv.fg = () -> 0xFFBFF0CC;

        // ---- left column: party ----
        List<String> members = new ArrayList<>(PartyTracker.members);
        for (int i = 0; i < members.size() && i < 4; i++) {
            final String m = members.get(i);
            int ry = py + 60 + (i + 1) * 22;
            memberRows.add(m);
            Btn lead = btn(lx + 66, ry + 4, 14, 14, () -> armed("t:" + m) ? "!" : "L",
                    "Make " + m + " the party leader (click twice)", () -> {
                        if (confirm("t:" + m) && Invites.valid(m)) {
                            Invites.command("p transfer " + m);
                        }
                    });
            lead.fg = () -> 0xFFFFD83D;
            Btn kick = btn(lx + 82, ry + 4, 14, 14, () -> armed("k:" + m) ? "!" : "x",
                    "Kick " + m + " (click twice)", () -> {
                        if (confirm("k:" + m) && Invites.valid(m)) {
                            Invites.command("p kick " + m);
                        }
                    });
            kick.fg = () -> 0xFFFF6B6B;
        }
        int by = py + 176;
        btn(lx + 6, by, 88, 20, () -> "Refresh", "Reads your party with /p list",
                () -> Invites.command("p list"));
        btn(lx + 6, by + 24, 88, 20, () -> "Warp", "/p warp", () -> Invites.command("p warp"));
        btn(lx + 6, by + 48, 88, 20, () -> "All-invite", "/p settings allinvite",
                () -> Invites.command("p settings allinvite"));

        Btn ko = btn(lx + 6, bottom - 74, 88, 20, () -> armed("ko") ? "Sure?" : "Kick offline",
                "Removes offline members (click twice)", () -> {
                    if (confirm("ko")) {
                        Invites.command("p kickoffline");
                    }
                });
        ko.fg = () -> 0xFFFFB347;
        Btn lv = btn(lx + 6, bottom - 50, 88, 20, () -> armed("l") ? "Sure?" : "Leave",
                "Leave the party (click twice)", () -> {
                    if (confirm("l")) {
                        Invites.command("p leave");
                    }
                });
        lv.fg = () -> 0xFFFF8A8A;
        Btn db = btn(lx + 6, bottom - 26, 88, 20, () -> armed("d") ? "Sure?" : "Disband",
                "Disband the party (click twice)", () -> {
                    if (confirm("d")) {
                        Invites.command("p disband");
                    }
                });
        db.fg = () -> 0xFFFF8A8A;

        // ---- right column: inbox ----
        List<PartyTracker.Invite> invs = new ArrayList<>(PartyTracker.invites);
        for (int k = 0; k < invs.size() && k < 3; k++) {
            final String n = invs.get(k).name;
            int iy = py + 38 + 20 + k * 40;
            Btn acc = btn(rx + 6, iy + 25, 50, 14, () -> "Accept", "Sends /p accept " + n, () -> {
                if (Invites.valid(n)) {
                    Invites.command("p accept " + n);
                    PartyTracker.ignore(n);
                }
            });
            acc.bg = () -> 0xFF2F6B3F;
            btn(rx + 60, iy + 25, 50, 14, () -> "Ignore", "Remove from the list (sends nothing)",
                    () -> PartyTracker.ignore(n));
        }

        // ---- right column: mineshaft ----
        int my = py + 188;
        int mh = bottom - my;
        Btn vo = btn(rx + 6, my + mh - 50, 104, 20,
                () -> "Vanguard only: " + (pl.pattu.PartyConfig.get().vanguardOnly ? "ON" : "OFF"),
                "When a Vanguard corpse is there, only invite Vanguard players", () -> {
                    pl.pattu.PartyConfig.get().vanguardOnly = !pl.pattu.PartyConfig.get().vanguardOnly;
                    pl.pattu.PartyConfig.save();
                });
        vo.fg = () -> 0xFFBFF0CC;
        btn(rx + 6, my + mh - 26, 104, 20, () -> "Clear offline", "Forget who was marked offline",
                () -> Invites.clearFailed());
    }

    private List<String> selectedNames() {
        List<String> out = new ArrayList<>();
        List<PartyData.Player> list = PartyData.groups.get(selected);
        if (list == null) {
            return out;
        }
        for (PartyData.Player p : list) {
            if (keepSel.contains(p.name) && !p.away && out.size() < 4) {
                out.add(p.name);
            }
        }
        return out;
    }

    private static String shortStatus(String r) {
        if (r != null && r.startsWith("Invited ")) {
            int n = r.split(",").length;
            return "Invited " + n;
        }
        return r;
    }

    /** What the clickable rows depend on: who is in the party and which invites are in the inbox. */
    private static String signature() {
        StringBuilder sb = new StringBuilder();
        for (String m : PartyTracker.members) {
            sb.append(m).append(',');
        }
        sb.append('|');
        for (PartyTracker.Invite i : PartyTracker.invites) {
            sb.append(i.name).append(',');
        }
        return sb.toString();
    }

    @Override
    public void tick() {
        super.tick();
        if (seen != PartyTracker.version) {
            seen = PartyTracker.version;
            if (!signature().equals(lastSig)) {
                dirty = true;
            }
        }
        if (dirty) {
            dirty = false;
            boolean sf = search != null && search.isFocused();
            boolean inf = input != null && input.isFocused();
            this.rebuildWidgets(); // same text boxes are kept, only the buttons are rebuilt
            if (sf) {
                this.setFocused(search);
            } else if (inf) {
                this.setFocused(input);
            }
        }
    }

    private void drawBtn(GuiGraphicsExtractor g, Btn b, int mx, int my) {
        boolean on = b.enabled.getAsBoolean();
        boolean hover = on && Nav.inside(mx, my, b.x, b.y, b.w, b.h);
        g.fill(b.x, b.y, b.x + b.w, b.y + b.h, on ? (hover ? 0xFF3A3A48 : b.bg.getAsInt()) : 0xFF1B1B22);
        g.outline(b.x, b.y, b.w, b.h, hover ? 0xFFFFFFFF : 0xFF3A3A46);
        String s = Nav.fit(this.font, b.label.get(), b.w - 4);
        g.text(this.font, s, b.x + (b.w - this.font.width(s)) / 2,
                b.y + (b.h - this.font.lineHeight) / 2 + 1, on ? b.fg.getAsInt() : 0xFF6A6A7A, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        Mineshaft.scan(mc);
        long now = System.currentTimeMillis();
        String me = PartyTracker.me();
        int my = py + 188;
        int nInv = PartyTracker.invites.size();
        boolean corpses = !Mineshaft.counts.isEmpty();

        Nav.panel(graphics, px, py, pw, ph);
        // header line and the three side boxes (drawn first, widgets sit on top)
        graphics.fill(px + 8, py + 31, px + pw - 8, py + 33, 0xFF2C2C38);
        graphics.fill(lx, py + 38, lx + LW, bottom, 0xFF12121A);
        graphics.outline(lx, py + 38, LW, bottom - (py + 38), 0xFF2C2C38);
        int pulse = 175 + (int) (80 * Math.sin(now / 250.0));
        graphics.fill(rx, py + 38, rx + RW, py + 182, 0xFF12121A);
        graphics.outline(rx, py + 38, RW, 144, nInv > 0 ? ((pulse & 0xFF) << 24) | 0xFF6B6B : 0xFF2C2C38);
        graphics.fill(rx, my, rx + RW, bottom, 0xFF12121A);
        graphics.outline(rx, my, RW, bottom - my, corpses ? 0xFF2ECC71 : 0xFF2C2C38);

        super.extractRenderState(graphics, mouseX, mouseY, delta);

        String tip = null;

        // ---- header ----
        graphics.text(this.font, "Party Manager", px + 10, py + 11, 0xFFFFFFFF, true);
        graphics.fill(px + 10, py + 22, px + 10 + 40, py + 24, gc);
        if (search.getValue().isEmpty() && !search.isFocused()) {
            graphics.text(this.font, "Search...", midX + 6, py + 10, 0xFF777788, false);
        }
        boolean hSet = Nav.inside(mouseX, mouseY, px + pw - 86, py + 4, 20, 20);
        Nav.settingsIcon(graphics, px + pw - 86, py + 4, hSet);
        if (hSet) {
            tip = "Settings";
        }
        long delay = pl.pattu.PartyConfig.get().delayMs();
        long since = now - Invites.lastSendAt();
        if (since < delay) {
            int w = (int) ((pw - 16) * (1.0 - since / (double) delay));
            graphics.fill(px + 8, py + 31, px + 8 + w, py + 33, 0xFFE67E22);
        }

        // ---- tabs ----
        for (TabRect t : tabs) {
            boolean hover = Nav.inside(mouseX, mouseY, t.x(), py + 38, t.w(), 18);
            graphics.fill(t.x(), py + 38, t.x() + t.w(), py + 56,
                    t.selected() ? 0xFF2C2C3A : hover ? 0xFF2A2A34 : 0xFF1C1C24);
            graphics.fill(t.x(), py + 54, t.x() + t.w(), py + 56, t.color());
            graphics.text(this.font, t.name(), t.x() + 7, py + 43,
                    t.selected() ? 0xFFFFFFFF : 0xFFA8A8B8, false);
        }

        // ---- cards ----
        boolean mineshaftGroup = selected.equalsIgnoreCase("Mineshaft");
        int mainW = cardW - 12;
        for (Card c : cards) {
            PartyData.Player p = c.p();
            int cx = c.x();
            int cy = c.y();
            boolean hMain = Nav.inside(mouseX, mouseY, cx, cy, mainW, CARD_H);
            boolean hDots = Nav.inside(mouseX, mouseY, cx + mainW, cy, 12, CARD_H);
            boolean flash = p.name.equals(flashName) && now - flashAt < 400;
            boolean chosen = keepSelectMode && keepSel.contains(p.name);
            graphics.fill(cx, cy, cx + cardW, cy + CARD_H,
                    flash ? 0xFF2F6B3F : chosen ? 0xFF2A3F5A : hMain || hDots ? 0xFF2E2E3A : 0xFF23232C);
            graphics.fill(cx, cy, cx + 3, cy + CARD_H, gc);
            graphics.outline(cx, cy, cardW, CARD_H, hMain ? gc : 0xFF3A3A46);
            graphics.outline(cx + 7, cy + 7, 28, 28, gc);
            Nav.head(graphics, this.font, p.name, cx + 8, cy + 8, 26, gc);

            String nm = (p.fav ? "★ " : "") + p.name;
            int nameW = keepSelectMode ? 38 : mainW - 41;
            graphics.text(this.font, Nav.fit(this.font, nm, nameW), cx + 39, cy + 8, gc, true);
            if (keepSelectMode && !p.away) {
                graphics.outline(cx + mainW - 14, cy + 4, 10, 10, 0xFFFFFFFF);
                if (chosen) {
                    graphics.fill(cx + mainW - 12, cy + 6, cx + mainW - 6, cy + 12, 0xFF2ECC71);
                }
            }
            String line2;
            int col2;
            if (p.away) {
                line2 = "away";
                col2 = 0xFFFFB347;
            } else if (mineshaftGroup && p.needs != null && !p.needs.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int k = 0; k < Mineshaft.TYPES.length; k++) {
                    if (p.needs.contains(Mineshaft.TYPES[k])) {
                        sb.append(Mineshaft.LABELS[k]).append(' ');
                    }
                }
                line2 = sb.toString().trim();
                col2 = 0xFF6EE08A;
            } else if (!mineshaftGroup && p.role != null && !p.role.isEmpty()) {
                line2 = p.role;
                col2 = 0xFF6EC1FF;
            } else if (!p.note.isEmpty()) {
                line2 = p.note;
                col2 = 0xFFB8B8C8;
            } else {
                line2 = "click to invite";
                col2 = 0xFF6A6A7A;
            }
            graphics.text(this.font, Nav.fit(this.font, line2, mainW - 41), cx + 39, cy + 20, col2, false);
            if (p.away) {
                graphics.fill(cx, cy, cx + mainW, cy + CARD_H, 0x88000000);
                Nav.moon(graphics, cx + mainW - 16, cy + 4, 12, 12, 0xFFFFB347);
            }
            // the edit strip
            graphics.fill(cx + mainW, cy, cx + cardW, cy + CARD_H, hDots ? 0xFF3A3A48 : 0xFF1B1B22);
            graphics.outline(cx + mainW, cy, 12, CARD_H, hDots ? 0xFFFFFFFF : 0xFF3A3A46);
            for (int d = 0; d < 3; d++) {
                graphics.fill(cx + mainW + 5, cy + CARD_H / 2 - 6 + d * 5,
                        cx + mainW + 7, cy + CARD_H / 2 - 4 + d * 5, 0xFFB8B8C8);
            }
            if (hDots) {
                tip = "Edit " + p.name + ": pin, away, note, needs, delete";
            } else if (hMain) {
                tip = p.away ? p.name + " is away" : "Invite " + p.name
                        + (p.note.isEmpty() ? "" : " - " + p.note);
            }
        }
        if (cards.isEmpty()) {
            graphics.text(this.font, "No players here yet.", midX + 8, cardsY + 10, 0xFFAAAAAA, false);
            graphics.text(this.font, "Type a name below,", midX + 8, cardsY + 24, 0xFF8A8A9A, false);
            graphics.text(this.font, "then press +Player.", midX + 8, cardsY + 36, 0xFF8A8A9A, false);
        }

        // ---- status line and page counter ----
        String st = Invites.status();
        if (!st.isEmpty()) {
            graphics.text(this.font, Nav.fit(this.font, st, midW - 4), midX + 2, statusY + 1,
                    0xFFFFB347, true);
        } else {
            graphics.text(this.font, Nav.fit(this.font, "Click a card to invite. The 3 dots edit.", midW - 4),
                    midX + 2, statusY + 1, 0xFF55556A, false);
        }
        graphics.text(this.font, (page + 1) + " / " + pages, midX + 108, pageY + 4, 0xFFCCCCCC, false);

        // ---- left column ----
        int total = PartyTracker.members.size() + 1;
        graphics.text(this.font, "PARTY " + total + "/4", lx + 6, py + 44, 0xFF8A8A9A, false);
        String leader = PartyTracker.leader;
        boolean iLead = leader.isEmpty() || leader.equalsIgnoreCase(me);
        Nav.head(graphics, this.font, me.isEmpty() ? "?" : me, lx + 6, py + 63, 16, 0xFFFFD83D);
        graphics.text(this.font, "You", lx + 26, py + 67, iLead ? 0xFFFFD83D : 0xFFFFFFFF, true);
        if (iLead && !leader.isEmpty()) {
            graphics.text(this.font, "lead", lx + 50, py + 67, 0xFFFFD83D, false);
        }
        for (int i = 0; i < memberRows.size(); i++) {
            String m = memberRows.get(i);
            boolean isL = m.equalsIgnoreCase(leader);
            int ry = py + 60 + (i + 1) * 22;
            Nav.head(graphics, this.font, m, lx + 6, ry + 3, 16, 0xFF8A8A9A);
            graphics.text(this.font, Nav.fit(this.font, m, 38), lx + 26, ry + 7,
                    isL ? 0xFFFFD83D : 0xFFFFFFFF, false);
        }
        if (PartyTracker.members.size() > 4) {
            graphics.text(this.font, "+" + (PartyTracker.members.size() - 4) + " more", lx + 6,
                    py + 60 + 5 * 22 + 4, 0xFF8A8A9A, false);
        } else if (PartyTracker.members.isEmpty()) {
            graphics.text(this.font, "Alone? Press", lx + 8, py + 60 + 22 + 5, 0xFF6A6A7A, false);
            graphics.text(this.font, "Refresh.", lx + 8, py + 60 + 22 + 15, 0xFF6A6A7A, false);
        }
        graphics.fill(lx + 6, bottom - 82, lx + LW - 6, bottom - 81, 0xFF2C2C38);

        // ---- inbox ----
        graphics.text(this.font, "INBOX" + (nInv > 0 ? " (" + nInv + ")" : ""), rx + 6, py + 44,
                nInv > 0 ? 0xFFFF8A8A : 0xFF8A8A9A, false);
        if (nInv == 0) {
            graphics.text(this.font, "No invites", rx + 8, py + 66, 0xFF6A6A7A, false);
        }
        List<PartyTracker.Invite> invs = new ArrayList<>(PartyTracker.invites);
        for (int k = 0; k < invs.size() && k < 3; k++) {
            PartyTracker.Invite iv = invs.get(k);
            int iy = py + 38 + 20 + k * 40;
            String grp = null;
            PartyData.Player saved = null;
            for (String g : PartyData.groups.keySet()) {
                PartyData.Player pp = PartyData.find(g, iv.name);
                if (pp != null) {
                    grp = g;
                    saved = pp;
                    break;
                }
            }
            int color = grp == null ? 0xFF8A8A9A : Nav.groupColor(grp);
            long left = Math.max(0, 60 - (now - iv.at) / 1000);
            graphics.fill(rx + 3, iy, rx + 5, iy + 38, color);
            graphics.text(this.font, Nav.fit(this.font, iv.name, 64), rx + 8, iy + 1, color, true);
            graphics.text(this.font, left + "s", rx + RW - 6 - this.font.width(left + "s"), iy + 1,
                    left < 15 ? 0xFFFF6B6B : 0xFFCCCCCC, false);
            String why = PartyTracker.reasonFor(iv.name);
            String info = why != null ? why
                    : saved == null ? "not in lists"
                    : grp + (saved.note.isEmpty() ? "" : " - " + saved.note);
            graphics.text(this.font, Nav.fit(this.font, info, RW - 14), rx + 8, iy + 12,
                    why != null ? 0xFF7FD67F : 0xFF8A8A9A, false);
        }

        // ---- mineshaft ----
        graphics.text(this.font, "MINESHAFT", rx + 6, my + 6, 0xFF8A8A9A, false);
        if (!corpses) {
            graphics.text(this.font, Mineshaft.inMineshaft ? "No corpses left" : "Not in one",
                    rx + 8, my + 19, 0xFF6A6A7A, false);
        } else {
            graphics.text(this.font, "In mineshaft", rx + 8, my + 19, 0xFF6EE08A, false);
            int cy2 = my + 34;
            for (int k = 0; k < Mineshaft.TYPES.length; k++) {
                Integer cnt = Mineshaft.counts.get(Mineshaft.TYPES[k]);
                if (cnt == null) {
                    continue;
                }
                graphics.fill(rx + 8, cy2, rx + 16, cy2 + 8, CORPSE_COLORS[k]);
                graphics.text(this.font, Mineshaft.TYPES[k] + (cnt > 1 ? " x" + cnt : ""),
                        rx + 20, cy2, 0xFFDDEEDD, false);
                cy2 += 14;
            }
        }
        // party slots: you + 3 (blue = joined, orange = invited, green outline = free)
        graphics.text(this.font, "Slots", rx + 8, my + 100, 0xFFCCCCCC, false);
        int joined = PartyTracker.members.size();
        int waiting = Invites.waitingCount();
        for (int i = 0; i < 3; i++) {
            int sx = rx + 44 + i * 16;
            if (i < joined) {
                graphics.fill(sx, my + 98, sx + 12, my + 110, 0xFF3498DB);
            } else if (i < joined + waiting) {
                graphics.fill(sx, my + 98, sx + 12, my + 110, 0xFFE67E22);
            } else {
                graphics.outline(sx, my + 98, 12, 12, 0xFF2ECC71);
            }
        }
        graphics.text(this.font, "Free slots: " + Mineshaft.freeSlots(), rx + 8, my + 118, 0xFFCCCCCC, false);
        graphics.text(this.font, "Waiting: " + waiting, rx + 8, my + 130, 0xFF8A8A9A, false);
        List<String> failed = Invites.failedNames();
        if (!failed.isEmpty()) {
            graphics.text(this.font, Nav.fit(this.font, "Offline? " + String.join(",", failed), RW - 14),
                    rx + 8, my + 144, 0xFFFF6B6B, false);
        }

        // ---- our own buttons, drawn on top of the invisible ones ----
        for (Btn b : btns) {
            drawBtn(graphics, b, mouseX, mouseY);
            if (b.tip != null && b.enabled.getAsBoolean()
                    && Nav.inside(mouseX, mouseY, b.x, b.y, b.w, b.h)) {
                tip = b.tip;
            }
        }
        Nav.tip(graphics, this.font, mouseX, mouseY, this.width, tip);
    }
}
