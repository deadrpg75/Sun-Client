package com.vortexclient.module.mods;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.mixin.mods.AccessorGuiNewChat;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.fml.client.config.GuiUtils;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Chat Tweaks. With chat open, hovering a message shows two small buttons at the end of its line:
 * copy (click: whole message, Cmd-click: just that line, Shift-click: a picture of the message) and delete
 * (removes it from your own chat; nothing is sent to the server). Also stacks repeated messages as "(x3)"
 * and keeps a longer chat history.
 */
public class ChatTweaks extends Module {
    public static ChatTweaks INSTANCE;

    private final BoolSetting copyButton = add(new BoolSetting("Copy button", true));
    private final BoolSetting deleteButton = add(new BoolSetting("Delete button", true));
    private final BoolSetting stack = add(new BoolSetting("Stack repeated messages", true));
    private final ModeSetting history = add(new ModeSetting("Chat history", "500 lines", "1000 lines", "100 lines (vanilla)"));

    /** Which whole message each drawn (wrapped) chat line belongs to. */
    private static final Map<ChatLine, IChatComponent> owner = new WeakHashMap<ChatLine, IChatComponent>();

    private static final int BTN = 9, GAP = 2;
    private static final int NONE = 0, COPY = 1, DELETE = 2;

    private String lastKey;
    private IChatComponent lastShown;
    private int repeats;

    private List<String> screenshotPending;
    private String feedback;
    private long feedbackUntil;
    private ChatLine feedbackLine;

    public ChatTweaks() {
        super("Chat Tweaks", "Copy, delete and screenshot chat messages, stack repeats, longer history", Category.MODS, true);
        INSTANCE = this;
    }

    // ------------------------------------------------------------------ hooks from MixinGuiNewChat

    public static void linesAdded(List<ChatLine> drawn, IChatComponent message, int updateCounter) {
        // new lines are inserted at the top of the list (index 0); stop at the first one already known
        for (int i = 0; i < drawn.size(); i++) {
            ChatLine l = drawn.get(i);
            if (owner.containsKey(l) || l.getUpdatedCounter() != updateCounter) break;
            owner.put(l, message);
        }
    }

    public static int historyLength(int vanilla) {
        ChatTweaks t = INSTANCE;
        if (t == null || !t.isEnabled()) return vanilla;
        return t.history.is("1000 lines") ? 1000 : t.history.is("500 lines") ? 500 : vanilla;
    }

    // ------------------------------------------------------------------ stacking

    /**
     * Called for every incoming chat message. {@code original} is the message as the server sent it (used to
     * spot repeats), {@code shown} what will be printed. Returns what to print instead.
     */
    public IChatComponent onChat(IChatComponent original, IChatComponent shown) {
        if (!isEnabled() || !stack.on()) return shown;
        String key = original.getFormattedText();
        String plain = EnumChatFormatting.getTextWithoutFormattingCodes(original.getUnformattedText()).trim();
        // blank lines and separators (Hypixel prints lots of them) are never stacked
        boolean stackable = plain.replaceAll("[-=_▬▀▄█\\s*]", "").length() > 0;
        if (stackable && key.equals(lastKey) && lastShown != null && remove(lastShown)) {
            repeats++;
            IChatComponent out = shown.createCopy();
            out.appendSibling(new ChatComponentText(EnumChatFormatting.GRAY + " (x" + repeats + ")"));
            lastShown = out;
            return out;
        }
        repeats = 1;
        lastKey = stackable ? key : null;
        lastShown = shown;
        return shown;
    }

    // ------------------------------------------------------------------ chat access

    private GuiNewChat chat() { return mc.ingameGUI.getChatGUI(); }

    private AccessorGuiNewChat lines() { return (AccessorGuiNewChat) chat(); }

    /** Removes a whole message from the chat. False if it wasn't there any more. */
    private boolean remove(IChatComponent message) {
        boolean found = false;
        for (Iterator<ChatLine> it = lines().vortex$chatLines().iterator(); it.hasNext(); ) {
            if (it.next().getChatComponent() == message) { it.remove(); found = true; }
        }
        for (Iterator<ChatLine> it = lines().vortex$drawnChatLines().iterator(); it.hasNext(); ) {
            if (owner.get(it.next()) == message) { it.remove(); found = true; }
        }
        clampScroll();
        return found;
    }

    private void clampScroll() {
        int max = Math.max(0, lines().vortex$drawnChatLines().size() - chat().getLineCount());
        if (lines().vortex$scrollPos() > max) lines().vortex$setScrollPos(max);
    }

    // ------------------------------------------------------------------ layout

    /** Index in drawnChatLines of the line under the mouse (anywhere along the row up to the buttons), or -1. */
    private int hoveredLine(GuiChat gui, int mx, int my) {
        GuiNewChat chat = chat();
        float f = chat.getChatScale();
        float bottom = gui.height - 28;
        if (my >= bottom || mx < 0 || mx > buttonsX() + 2 * (BTN + GAP)) return -1;
        int row = (int) ((bottom - my) / (9 * f));
        int index = row + lines().vortex$scrollPos();
        if (row >= chat.getLineCount() || index >= lines().vortex$drawnChatLines().size()) return -1;
        return index;
    }

    /** Right edge of the chat background, where the buttons start. */
    private float buttonsX() {
        GuiNewChat chat = chat();
        float f = chat.getChatScale();
        int l = (int) Math.ceil(chat.getChatWidth() / f);
        return 2 + (l + 4) * f + GAP;
    }

    private float lineTop(GuiChat gui, int index) {
        float f = chat().getChatScale();
        int row = index - lines().vortex$scrollPos();
        return gui.height - 28 - (row + 1) * 9 * f;
    }

    private float buttonY(GuiChat gui, int index) {
        return lineTop(gui, index) + (9 * chat().getChatScale() - BTN) / 2f;
    }

    private int buttonAt(GuiChat gui, int index, int mx, int my) {
        float y = buttonY(gui, index), x = buttonsX();
        if (my < y || my >= y + BTN) return NONE;
        int i = 0;
        if (copyButton.on()) {
            if (mx >= x && mx < x + BTN) return COPY;
            i++;
        }
        float dx = x + i * (BTN + GAP);
        if (deleteButton.on() && mx >= dx && mx < dx + BTN) return DELETE;
        return NONE;
    }

    // ------------------------------------------------------------------ drawing (chat open)

    public void drawOverlay(GuiChat gui, int mx, int my) {
        if (screenshotPending != null) {
            List<String> l = screenshotPending;
            screenshotPending = null;
            screenshot(l);
        }
        if (!isEnabled() || (!copyButton.on() && !deleteButton.on())) return;
        int index = hoveredLine(gui, mx, my);
        List<ChatLine> drawn = lines().vortex$drawnChatLines();
        boolean showFeedback = feedback != null && System.currentTimeMillis() < feedbackUntil && drawn.contains(feedbackLine);
        if (index < 0 && !showFeedback) return;
        if (index >= 0) {
            float x = buttonsX(), y = buttonY(gui, index);
            int hover = buttonAt(gui, index, mx, my);
            if (copyButton.on()) {
                button(x, y, hover == COPY);
                copyIcon(x, y, hover == COPY ? 0xFFFFFFFF : 0xFFC8C8C8);
                x += BTN + GAP;
            }
            if (deleteButton.on()) {
                button(x, y, hover == DELETE);
                deleteIcon(x, y, hover == DELETE ? 0xFFFF6B6B : 0xFFC8C8C8);
            }
            com.vortexclient.ClientEvents.restoreGuiState();
            if (hover == COPY) {
                String cmd = net.minecraft.client.Minecraft.isRunningOnMac ? "CMD CLICK" : "CTRL CLICK";
                tooltip(gui, mx, my, EnumChatFormatting.YELLOW + "Copy To Clipboard",
                        EnumChatFormatting.AQUA + "NORMAL CLICK " + EnumChatFormatting.DARK_GRAY + "- " + EnumChatFormatting.GRAY + "Full Message",
                        EnumChatFormatting.AQUA + cmd + " " + EnumChatFormatting.DARK_GRAY + "- " + EnumChatFormatting.GRAY + "Single Line",
                        EnumChatFormatting.AQUA + "SHIFT CLICK " + EnumChatFormatting.DARK_GRAY + "- " + EnumChatFormatting.GRAY + "Screenshot Message");
            } else if (hover == DELETE) {
                tooltip(gui, mx, my, EnumChatFormatting.RED + "Delete Message",
                        EnumChatFormatting.GRAY + "Removes it from your chat only");
            }
        }
        if (showFeedback) {
            int fi = drawn.indexOf(feedbackLine);
            int row = fi - lines().vortex$scrollPos();
            if (row >= 0 && row < chat().getLineCount()) {
                float fx = buttonsX() + (copyButton.on() ? 1 : 0) * (BTN + GAP) + (deleteButton.on() ? 1 : 0) * (BTN + GAP) + 2;
                float fy = lineTop(gui, fi) + (9 * chat().getChatScale() - 8) / 2f;
                mc.fontRendererObj.drawStringWithShadow(feedback, fx, fy, 0xFF7CF29A);
            }
        }
        com.vortexclient.ClientEvents.restoreGuiState();
    }

    private void tooltip(GuiChat gui, int mx, int my, String... lines) {
        GuiUtils.drawHoveringText(Arrays.asList(lines), mx, my, gui.width, gui.height, -1, mc.fontRendererObj);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.disableRescaleNormal();
    }

    private static void button(float x, float y, boolean hover) {
        RenderUtil.roundedRect(x, y, BTN, BTN, 2, hover ? 0xE0404048 : 0xB0101014);
    }

    /** Two overlapping sheets. */
    private static void copyIcon(float x, float y, int c) {
        RenderUtil.outline(x + 3.5f, y + 1.5f, 4, 4.5f, 0.75f, c);
        RenderUtil.rect(x + 1.5f, y + 3.5f, 4, 4, 0xFF101014);
        RenderUtil.outline(x + 1.5f, y + 3.5f, 4, 4.5f, 0.75f, c);
    }

    /** A small bin. */
    private static void deleteIcon(float x, float y, int c) {
        RenderUtil.rect(x + 1.5f, y + 2f, 6, 0.75f, c);
        RenderUtil.rect(x + 3.5f, y + 1.25f, 2, 0.75f, c);
        RenderUtil.outline(x + 2.25f, y + 3f, 4.5f, 5f, 0.75f, c);
        RenderUtil.rect(x + 4.15f, y + 4f, 0.7f, 3f, c);
    }

    // ------------------------------------------------------------------ clicks (chat open)

    /** True if the click hit one of our buttons (the chat then ignores it). */
    public boolean click(GuiChat gui, int mx, int my) {
        if (!isEnabled()) return false;
        int index = hoveredLine(gui, mx, my);
        if (index < 0) return false;
        int which = buttonAt(gui, index, mx, my);
        if (which == NONE) return false;
        List<ChatLine> drawn = lines().vortex$drawnChatLines();
        ChatLine line = drawn.get(index);
        IChatComponent whole = owner.get(line);
        com.vortexclient.util.UiSound.click();
        if (which == DELETE) {
            if (whole == null || !remove(whole)) {
                drawn.remove(index);
                clampScroll();
            }
            return true;
        }
        if (GuiScreen.isShiftKeyDown()) {
            screenshotPending = messageLines(line, whole);
            say(line, "Screenshot copied");
        } else if (GuiScreen.isCtrlKeyDown()) {
            GuiScreen.setClipboardString(plain(line.getChatComponent()));
            say(line, "Line copied");
        } else {
            GuiScreen.setClipboardString(plain(whole != null ? whole : line.getChatComponent()));
            say(line, "Copied");
        }
        return true;
    }

    private void say(ChatLine line, String text) {
        feedback = text;
        feedbackLine = line;
        feedbackUntil = System.currentTimeMillis() + 1400;
    }

    private static String plain(IChatComponent c) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(c.getUnformattedText());
    }

    /** The wrapped lines of the whole message, top to bottom, as they look in chat. */
    private List<String> messageLines(ChatLine clicked, IChatComponent whole) {
        List<String> out = new ArrayList<String>();
        List<ChatLine> drawn = lines().vortex$drawnChatLines();
        if (whole != null) {
            for (int i = drawn.size() - 1; i >= 0; i--) if (owner.get(drawn.get(i)) == whole) out.add(drawn.get(i).getChatComponent().getFormattedText());
        }
        if (out.isEmpty()) out.add(clicked.getChatComponent().getFormattedText());
        return out;
    }

    // ------------------------------------------------------------------ screenshot

    /** Draws the message on a chat-coloured card at 4x and puts the picture on the clipboard. */
    private void screenshot(List<String> lines) {
        if (!OpenGlHelper.isFramebufferEnabled()) {
            StringBuilder sb = new StringBuilder();
            for (String s : lines) sb.append(sb.length() > 0 ? "\n" : "").append(EnumChatFormatting.getTextWithoutFormattingCodes(s));
            GuiScreen.setClipboardString(sb.toString());
            return;
        }
        FontRenderer fr = mc.fontRendererObj;
        int tw = 0;
        for (String s : lines) tw = Math.max(tw, fr.getStringWidth(s));
        int pad = 4, scale = 4;
        int gw = tw + 2 * pad, gh = lines.size() * 9 + 2 * pad - 1;
        int w = gw * scale, h = gh * scale;

        Framebuffer fb = new Framebuffer(w, h, true);
        fb.setFramebufferColor(0.07f, 0.07f, 0.08f, 1f);
        fb.framebufferClear();
        fb.bindFramebuffer(true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, gw, gh, 0, 1000, 3000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 0, -2000);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f);
        for (int i = 0; i < lines.size(); i++) fr.drawStringWithShadow(lines.get(i), pad, pad + i * 9, 0xFFFFFFFF);

        ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        fb.unbindFramebuffer();
        fb.deleteFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);

        final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = ((h - 1 - y) * w + x) * 4;
                img.setRGB(x, y, ((buf.get(i) & 0xFF) << 16) | ((buf.get(i + 1) & 0xFF) << 8) | (buf.get(i + 2) & 0xFF));
            }
        }
        Thread t = new Thread(new Runnable() {
            public void run() {
                try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageSelection(img), null); }
                catch (Throwable ignored) {}
            }
        }, "Sun Client chat screenshot");
        t.setDaemon(true);
        t.start();
    }

    private static final class ImageSelection implements Transferable {
        private final BufferedImage image;

        ImageSelection(BufferedImage image) { this.image = image; }

        public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.imageFlavor}; }

        public boolean isDataFlavorSupported(DataFlavor flavor) { return DataFlavor.imageFlavor.equals(flavor); }

        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
            return image;
        }
    }
}
