package com.vortexclient.event;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import java.util.List;

public class GuiScreenEvent extends Event {
    public final GuiScreen gui;

    public GuiScreenEvent(GuiScreen gui) { this.gui = gui; }

    /** After a screen drew its dark world / dirt background. */
    public static class BackgroundDrawnEvent extends GuiScreenEvent {
        public BackgroundDrawnEvent(GuiScreen gui) { super(gui); }
    }

    public static class DrawScreenEvent extends GuiScreenEvent {
        public final int mouseX, mouseY;
        public final float renderPartialTicks;

        public DrawScreenEvent(GuiScreen gui, int mouseX, int mouseY, float renderPartialTicks) {
            super(gui);
            this.mouseX = mouseX; this.mouseY = mouseY; this.renderPartialTicks = renderPartialTicks;
        }

        /** Cancel to skip the screen's drawScreen. */
        public static class Pre extends DrawScreenEvent {
            public Pre(GuiScreen gui, int mouseX, int mouseY, float t) { super(gui, mouseX, mouseY, t); }
        }

        public static class Post extends DrawScreenEvent {
            public Post(GuiScreen gui, int mouseX, int mouseY, float t) { super(gui, mouseX, mouseY, t); }
        }
    }

    public static class MouseInputEvent extends GuiScreenEvent {
        public MouseInputEvent(GuiScreen gui) { super(gui); }

        /** Cancel to keep the screen from seeing this mouse event. */
        public static class Pre extends MouseInputEvent { public Pre(GuiScreen gui) { super(gui); } }
        public static class Post extends MouseInputEvent { public Post(GuiScreen gui) { super(gui); } }
    }

    public static class KeyboardInputEvent extends GuiScreenEvent {
        public KeyboardInputEvent(GuiScreen gui) { super(gui); }

        /** Cancel to keep the screen from seeing this key. */
        public static class Pre extends KeyboardInputEvent { public Pre(GuiScreen gui) { super(gui); } }
        public static class Post extends KeyboardInputEvent { public Post(GuiScreen gui) { super(gui); } }
    }

    public static class InitGuiEvent extends GuiScreenEvent {
        public List<GuiButton> buttonList;

        public InitGuiEvent(GuiScreen gui, List<GuiButton> buttonList) { super(gui); this.buttonList = buttonList; }

        public static class Pre extends InitGuiEvent { public Pre(GuiScreen gui, List<GuiButton> b) { super(gui, b); } }
        /** After initGui: add or move buttons here. */
        public static class Post extends InitGuiEvent { public Post(GuiScreen gui, List<GuiButton> b) { super(gui, b); } }
    }

    public static class ActionPerformedEvent extends GuiScreenEvent {
        public GuiButton button;
        public List<GuiButton> buttonList;

        public ActionPerformedEvent(GuiScreen gui, GuiButton button, List<GuiButton> buttonList) {
            super(gui);
            this.button = button; this.buttonList = buttonList;
        }

        /** Before the screen handles a button; cancel to handle it yourself. */
        public static class Pre extends ActionPerformedEvent {
            public Pre(GuiScreen gui, GuiButton button, List<GuiButton> list) { super(gui, button, list); }
        }
    }
}
