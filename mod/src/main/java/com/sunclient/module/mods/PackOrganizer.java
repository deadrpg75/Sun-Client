package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.GuiScreenEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.ResourcePackListEntry;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Resource pack screen: a search box over the available packs and a sort button (A-Z, Z-A, as found). */
public class PackOrganizer extends Module {
    public static PackOrganizer INSTANCE;
    public final ModeSetting sort = add(new ModeSetting("Sort", "As found", "A to Z", "Z to A"));
    public final BoolSetting search = add(new BoolSetting("Search box", true));
    public final BoolSetting stripColours = add(new BoolSetting("Ignore colour codes when sorting", true));

    private GuiTextField box;
    private GuiScreenResourcePacks screen;
    private final List<ResourcePackListEntry> hidden = new ArrayList<ResourcePackListEntry>();
    private String applied = null, appliedSort = null;
    private int sx, sy, sw = 70;

    public PackOrganizer() {
        super("Pack Organizer", "Search and sort your resource packs", Category.MODS, false);
        withId("pack_organizer");
        INSTANCE = this;
        EventBus.register(this);
    }

    private static String name(ResourcePackListEntry e) {
        try { String n = ((com.sunclient.mixin.mods.AccessorPackEntry) e).sun$name(); return n == null ? "" : n; } catch (Throwable t) { return ""; }
    }

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post e) {
        if (!(e.gui instanceof GuiScreenResourcePacks)) return;
        screen = (GuiScreenResourcePacks) e.gui;
        hidden.clear();
        applied = appliedSort = null;
        String keep = box == null ? "" : box.getText();
        box = new GuiTextField(9182, mc.fontRendererObj, e.gui.width / 2 - 4 - 200 + 10, 18, 160, 14);
        box.setText(keep);
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Post e) {
        if (!(e.gui instanceof GuiScreenResourcePacks) || e.gui != screen) return;
        List<ResourcePackListEntry> list = screen.getAvailableResourcePacks();
        if (!isEnabled()) { if (!hidden.isEmpty()) { list.addAll(hidden); hidden.clear(); } return; }
        String q = search.get() && box != null ? box.getText().trim().toLowerCase() : "";
        // re-filter every frame (packs move between the two lists when clicked)
        if (!q.equals(applied) || !sort.get().equals(appliedSort) || !hidden.isEmpty() || !q.isEmpty() || !sort.is("As found")) {
            List<ResourcePackListEntry> all = new ArrayList<ResourcePackListEntry>(list);
            for (ResourcePackListEntry h : hidden) if (!screen.getSelectedResourcePacks().contains(h) && !all.contains(h)) all.add(h);
            hidden.clear();
            list.clear();
            for (ResourcePackListEntry en : all) {
                if (q.isEmpty() || plain(name(en)).contains(q) || en.getClass().getSimpleName().contains("Default") && "default".contains(q)) list.add(en);
                else hidden.add(en);
            }
            if (!sort.is("As found")) {
                final boolean rev = sort.is("Z to A");
                Collections.sort(list, new Comparator<ResourcePackListEntry>() {
                    public int compare(ResourcePackListEntry a, ResourcePackListEntry b) {
                        int c = key(a).compareTo(key(b));
                        return rev ? -c : c;
                    }
                });
            }
            applied = q; appliedSort = sort.get();
        }
        if (search.get() && box != null) {
            box.drawTextBox();
            if (box.getText().isEmpty() && !box.isFocused()) mc.fontRendererObj.drawStringWithShadow("§7Search packs...", box.xPosition + 4, box.yPosition + 3, 0xFFFFFF);
        }
        sx = (box != null ? box.xPosition + box.getWidth() : e.gui.width / 2 - 200) + 4;
        sy = 18;
        boolean over = e.mouseX >= sx && e.mouseX < sx + sw && e.mouseY >= sy && e.mouseY < sy + 14;
        Gui.drawRect(sx, sy, sx + sw, sy + 14, over ? 0xC0505050 : 0xA0202020);
        String label = "⇅ " + sort.get();
        mc.fontRendererObj.drawStringWithShadow(label, sx + (sw - mc.fontRendererObj.getStringWidth(label)) / 2f, sy + 3, 0xFFFFFF);
    }

    private String key(ResourcePackListEntry e) {
        String n = name(e);
        return (stripColours.get() ? plain(n) : n.toLowerCase());
    }

    private static String plain(String s) { return s.replaceAll("§.", "").trim().toLowerCase(); }

    @SubscribeEvent
    public void onMouse(GuiScreenEvent.MouseInputEvent.Pre e) {
        if (!isEnabled() || e.gui != screen || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) return;
        int mx = com.sunclient.util.Retina.px(Mouse.getEventX()) * e.gui.width / mc.displayWidth;
        int my = e.gui.height - com.sunclient.util.Retina.px(Mouse.getEventY()) * e.gui.height / mc.displayHeight - 1;
        if (box != null && search.get()) box.mouseClicked(mx, my, 0);
        if (mx >= sx && mx < sx + sw && my >= sy && my < sy + 14) {
            sort.cycle(1);
            com.sunclient.SunClient.config.save(com.sunclient.SunClient.modules);
            com.sunclient.util.UiSound.click();
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onKey(GuiScreenEvent.KeyboardInputEvent.Pre e) {
        if (!isEnabled() || e.gui != screen || box == null || !box.isFocused() || !Keyboard.getEventKeyState()) return;
        if (Keyboard.getEventKey() == Keyboard.KEY_ESCAPE) return;
        box.textboxKeyTyped(Keyboard.getEventCharacter(), Keyboard.getEventKey());
        e.setCanceled(true);
    }
}
