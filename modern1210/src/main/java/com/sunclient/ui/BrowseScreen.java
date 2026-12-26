package com.sunclient.ui;

import com.sunclient.net.Browse;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.Map;

/**
 * Browse, a tab of the Right Shift menu: search Modrinth and CurseForge and install mods, modpacks, resource packs,
 * shaders, maps and data packs into the instance you are playing.
 */
public class BrowseScreen extends SunScreen {
    static { Browse.game = new com.sunclient.hooks.BrowseGame(); }

    private String query = Browse.query;
    private long searchAt;

    public BrowseScreen(Screen parent) {
        super(parent);
        if (Browse.available() && (Browse.results.isEmpty() || Browse.mine) && !Browse.loading) Browse.search();
    }

    @Override protected boolean panel() { return true; }
    @Override protected String menuTab() { return "Browse"; }

    @Override
    protected void render(float pt) {
        float x = 14, y = menuBar(), w = width - 28;
        if (!Browse.available()) {
            Text.centered("Browse needs the Sun Client launcher", width / 2f, height / 2f - 10, 10, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.centered("Start this instance from the launcher to add mods in game.", width / 2f, height / 2f + 6, 7.5f, Text.REGULAR, Theme.INK_SOFT);
            return;
        }
        if (searchAt != 0 && System.currentTimeMillis() >= searchAt) { searchAt = 0; Browse.query = query; fresh(); }

        // what to look for, and where
        float cx = x;
        for (int i = 0; i < Browse.KINDS.length; i++) {
            final int k = i;
            float cw = Text.width(Browse.LABELS[i], 7, Text.SEMIBOLD) + 16;
            chip("bk" + i, Browse.LABELS[i], cx, y, cw, 16, Browse.kind == i, Theme.ACCENT, () -> { if (Browse.kind != k) { Browse.kind = k; fresh(); } });
            cx += cw + 4;
        }
        float sw = Text.width("CurseForge", 7, Text.SEMIBOLD) + 16, mw = Text.width("Modrinth", 7, Text.SEMIBOLD) + 16;
        float iw = Text.width("Installed", 7, Text.SEMIBOLD) + 16;
        chip("bsm", "Modrinth", x + w - iw - sw - mw - 8, y, mw, 16, !Browse.mine && !Browse.curseforge, Theme.OK, () -> source(false, false));
        chip("bsc", "CurseForge", x + w - iw - sw - 4, y, sw, 16, !Browse.mine && Browse.curseforge, Theme.OK, () -> source(true, false));
        chip("bsi", "Installed", x + w - iw, y, iw, 16, Browse.mine, Theme.OK, () -> source(Browse.curseforge, true));
        y += 22;

        // search and order
        float ow = 104, fw = Browse.mine ? w : w - ow - 6;
        RenderUtil.roundedRect(x, y, fw, 18, 5, Theme.SURFACE_LO);
        Icons.search(x + 11, y + 9, Theme.INK_SOFT);
        float ty = y + (18 - Text.height(8)) / 2f;
        if (query.isEmpty()) Text.draw((Browse.mine ? "Search your " : "Search ") + Browse.LABELS[Browse.kind].toLowerCase() + (Browse.mine || Browse.target.isEmpty() ? "" : " for " + Browse.target), x + 22, ty, 8, Text.REGULAR, Theme.INK_FAINT);
        float qw = query.isEmpty() ? 0 : Text.draw(query, x + 22, ty, 8, Text.MEDIUM, Theme.INK_STRONG);
        if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(x + 23 + qw, y + 4, 0.8f, 10, Theme.ACCENT);
        if (!Browse.mine) chip("bsort", "Sort: " + Browse.SORTS[Browse.sort], x + w - ow, y, ow, 18, false, Theme.ACCENT, () -> { Browse.sort = (Browse.sort + 1) % Browse.SORTS.length; fresh(); });
        y += 24;

        // results
        String status = Browse.status;
        float bottom = height - (status.isEmpty() && Browse.restart == null ? 10 : 26), lh = bottom - y;
        List<Map<String, Object>> list = Browse.results;
        String error = Browse.error;
        if (list.isEmpty()) {
            String head = error != null ? "Nothing to show" : Browse.loading ? "Searching…" : "No results";
            Text.centered(head, x + w / 2f, y + lh / 2f - 12, 10, Text.SEMIBOLD, Theme.INK);
            if (error != null) {
                float ey = y + lh / 2f + 4;
                for (String line : Text.wrap(error, w * 0.7f, 7.5f, Text.REGULAR)) { Text.centered(line, x + w / 2f, ey, 7.5f, Text.REGULAR, Theme.INK_SOFT); ey += Text.height(7.5f) + 2; }
                if (!Browse.mine) button("bretry", "Try again", x + w / 2f - 32, ey + 6, 64, 16, false, () -> Browse.search());
            }
            scrollMax = 0;
        } else {
            clip(x - 2, y, w + 4, lh);
            float gap = 6, cw = (w - gap) / 2f, ch = 66;
            for (int i = 0; i < list.size(); i++) {
                float px = x + (i % 2) * (cw + gap), py = y + (i / 2) * (ch + gap) - scroll;
                if (py + ch >= y && py <= bottom) card(list.get(i), px, py, cw, ch);
            }
            unclip();
            float full = ((list.size() + 1) / 2) * (ch + gap) - gap;
            scrollMax = Math.max(0, full - lh);
            if (scroll > scrollMax - ch * 2) Browse.more();
        }
        String again = Browse.restart;
        float rw = 0;
        if (again != null) {
            String[] at = Browse.game.place();
            String label = !again.isEmpty() ? "Play it now" : at[0] != null || at[1] != null ? "Restart and rejoin" : "Restart now";
            rw = Text.width(label, 7.5f, Text.SEMIBOLD) + 24;
            button("brestart", label, x + w - rw, height - 22, rw, 16, true, () -> Browse.restartNow());
            rw += 8;
        }
        if (!status.isEmpty()) Text.draw(Text.trim(status, w - rw, 7.5f, Text.MEDIUM), x, height - 18, 7.5f, Text.MEDIUM, status.startsWith("Couldn't") ? Theme.DANGER : Theme.INK);
    }

    private void card(final Map<String, Object> p, float x, float y, float w, float h) {
        float f = fade("bc" + p.get("id"), hover(x, y, w, h));
        MenuStyle.box(x, y, w, h, 7, RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f), RenderUtil.lerpColor(0x18FFFFFF, 0x40FFFFFF, f));
        String title = str(p, "title"), icon = str(p, "icon");
        int[] px = Browse.icon(icon);
        if (px != null) WebImage.draw(icon, px, x + 8, y + 8, 34);
        else {
            RenderUtil.roundedRect(x + 8, y + 8, 34, 34, 7, Theme.alpha(Theme.ACCENT, 0x40));
            Text.centered(title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(), x + 25, y + 8 + (34 - Text.height(14)) / 2f, 14, Text.BOLD, Theme.INK_STRONG);
        }
        float bw = 58, tx = x + 50, tw = w - 50 - bw - 16;
        String s = Browse.state(p);
        boolean removing = Boolean.TRUE.equals(p.get("removing")), removable = s.equals("done") && p.get("file") != null && !removing;
        Text.draw(Text.trim(title, tw, 8.5f, Text.SEMIBOLD), tx, y + 7, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        String by = str(p, "author");
        Text.draw(Text.trim(p.get("about") != null ? str(p, "about") : (by.isEmpty() ? "" : by + "  ·  ") + str(p, "downloads") + " downloads", tw, 6.5f, Text.REGULAR), tx, y + 18, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        float dy = y + 29;
        int n = 0;
        for (String line : Text.wrap(str(p, "description").replace('\n', ' '), removable ? tw : w - 58, 7, Text.REGULAR)) {
            if (n++ == 2) break;
            Text.draw(line, tx, dy, 7, Text.REGULAR, Theme.INK);
            dy += Text.height(7) + 1.5f;
        }
        if (!s.equals("done") && !removing) {                            // will it join the game you're playing?
            String live = Browse.live(p);
            if ("mod".equals(p.get("kind")) && fitsHere(p)) {
                String line = live == null ? "Checking if it needs a restart…" : live.isEmpty() ? "Does not require a restart" : "Requires a restart: " + live;
                int col = live == null ? Theme.INK_FAINT : live.isEmpty() ? Theme.OK : Theme.DANGER;
                Text.draw(Text.trim(line, w - 58, 6.5f, Text.MEDIUM), tx, y + h - 11, 6.5f, Text.MEDIUM, col);
            }
        }
        String label = removing ? "Removing" : s.equals("done") ? "Installed" : s.equals("installing") ? "Installing…" : s.equals("waiting") ? "Waiting…" : s.equals("failed") ? "Try again" : "Install";
        boolean open = s.isEmpty() || s.equals("failed"), fits = !Boolean.FALSE.equals(p.get("fits"));
        if (!fits) label = "Other version";
        if (removable) {
            boolean sure = p.get("id").equals(Browse.sure);
            button("br" + p.get("id"), sure ? "Really?" : "Remove", x + w - bw - 8, y + 27, bw, 16, sure, () -> Browse.remove(p));
        }
        if (removing && Browse.mine) button("bk" + p.get("id"), "Keep", x + w - bw - 8, y + 7, bw, 16, true, () -> Browse.keep(p));
        else if (s.equals("done") && Browse.usable(p)) button("bu" + p.get("id"), "datapack".equals(p.get("kind")) ? "Add to world" : "Use", x + w - bw - 8, y + 7, bw, 16, false, () -> Browse.use(p));
        else if (open && fits) button("bi" + p.get("id"), label, x + w - bw - 8, y + 7, bw, 16, true, () -> Browse.install(p));
        else {
            RenderUtil.roundedRect(x + w - bw - 8, y + 7, bw, 16, 8, Theme.alpha(s.equals("done") ? Theme.OK : Theme.INK, 0x28));
            Text.centered(label, x + w - bw / 2f - 8, y + 7 + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, s.equals("done") ? Theme.OK : Theme.INK_SOFT);
        }
    }

    private static boolean fitsHere(Map<String, Object> p) { return !Boolean.FALSE.equals(p.get("fits")); }

    private static String str(Map<String, Object> p, String k) { Object o = p.get(k); return o == null ? "" : o.toString(); }

    private void source(boolean curseforge, boolean mine) {
        if (Browse.curseforge == curseforge && Browse.mine == mine) return;
        Browse.curseforge = curseforge;
        Browse.mine = mine;
        fresh();
    }

    private void fresh() { scrollTarget = 0; Browse.search(); }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        String was = query;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (key == Keyboard.KEY_RETURN) { searchAt = 1; return; }
        else if (c >= 32 && c != 127 && query.length() < 48) query += c;
        if (!was.equals(query)) searchAt = System.currentTimeMillis() + 350;      // search once you stop typing
    }

    @Override public boolean isPauseScreen() { return false; }
}
