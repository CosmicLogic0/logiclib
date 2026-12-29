package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.LogicColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import java.io.IOException;
import java.util.function.Consumer;

/**
 * A color picker (0.4.0): sliders for hue, saturation and brightness, a #RRGGBB box and the 16 dye colors. Every color in a
 * {@link LogicConfigScreen} has a "..." button that opens it. To open it from your own screen, on the client:
 *
 * <pre>{@code
 * LogicColorScreen.open(parent, "Outline color", config.color, color -> config.color = color);
 * }</pre>
 *
 * The last argument is called with every color the player tries, so a preview follows along, and with the first one again
 * if they press Cancel.
 */
public class LogicColorScreen extends GuiScreen {

    /** Draws an example of what the color is for. Called every frame with the space it may use. */
    public interface Example {
        void draw(LogicDraw d, int x0, int y0, int x1, int y1);
    }

    private static final int W = 208;
    private static final int[] SLIDER_Y = {46, 72, 98};
    private static final String[] NAMES = {"hue", "saturation", "brightness"};

    private final String name, before;
    private final LogicColor color;
    private final Consumer<String> change;
    private final Runnable back;
    private final Example example;
    private final Slider[] sliders = new Slider[3];
    private GuiTextField box;
    private int frames;

    /** Opens the picker; {@code parent} is the screen it goes back to (null = the game). */
    public static void open(GuiScreen parent, String title, String color, Consumer<String> change) {
        open(parent, title, color, change, null);
    }

    /** The same with a live example on the right (null = none). */
    public static void open(GuiScreen parent, String title, String color, Consumer<String> change, Example example) {
        Minecraft mc = Minecraft.getMinecraft();
        LogicConfigScreen.open(mc, new LogicColorScreen(title, color, change, () -> LogicConfigScreen.open(mc, parent), example));
    }

    LogicColorScreen(String title, String start, Consumer<String> change, Runnable back, Example example) {
        this.name = title;
        this.before = start;
        this.color = new LogicColor(start);
        this.change = change;
        this.back = back;
        this.example = example;
    }

    /** The color as it is now, as #RRGGBB. */
    public String color() {
        return color.hex();
    }

    /** How often it has been drawn (for tests). */
    public int frames() {
        return frames;
    }

    private int left() {
        return example == null ? Math.max(4, (width - W) / 2) : Math.max(4, width / 2 - W - 6);
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int x = left();
        for (int i = 0; i < 3; i++) {
            sliders[i] = new Slider(i, x, SLIDER_Y[i]);
            buttonList.add(sliders[i]);
        }
        box = new GuiTextField(1000, fontRenderer, x + 119, 126, W - 120, 18);
        box.setMaxStringLength(7);
        box.setText(color.hex());
        for (int i = 0; i < 16; i++) {
            String dye = LogicColor.DYES.get(i);
            add(x + i % 8 * 26, 150 + i / 8 * 21, 26, 20, "", () -> pick(dye));
        }
        add(width / 2 - 102, height - 26, 100, 20, LogicConfigScreen.text("gui.done", "Done"), this::pressDone);
        add(width / 2 + 2, height - 26, 100, 20, LogicConfigScreen.text("logiclib.config.cancel", "Cancel"), this::onClose);
    }

    private void add(int x, int y, int w, int h, String label, Runnable action) {
        buttonList.add(new LogicConfigScreen.Click(buttonList.size(), x, y, w, h, label, action));
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b instanceof LogicConfigScreen.Click) {   // sliders move by themselves
            ((LogicConfigScreen.Click) b).action.run();
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == 1) {
            onClose();
        } else if (box.textboxKeyTyped(c, key)) {
            typed();
        }
    }

    private void typed() {
        if (color.set(box.getText())) {
            changed(false);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
        box.mouseClicked(x, y, button);
    }

    @Override
    public void updateScreen() {
        box.updateCursorCounter();
    }

    /** Sets the color, like a click on a ready-made one. */
    public void pick(String hex) {
        if (color.set(hex)) {
            changed(true);
        }
    }

    /** Self-test: moves a slider (0 to 1), like a drag. */
    void slide(int part, double to) {
        sliders[part].move(to);
    }

    /** Self-test: types in the box. */
    void type(String text) {
        box.setText(text);
        typed();
    }

    private void changed(boolean setBox) {
        for (Slider s : sliders) {
            s.follow();
        }
        if (setBox) {
            box.setText(color.hex());
        }
        change.accept(color.hex());
    }

    public void pressDone() {
        back.run();
    }

    /** Escape and Cancel bring the first color back. */
    public void onClose() {
        change.accept(before);
        back.run();
    }

    /** A slider drawn like a button with a knob. */
    private final class Slider extends GuiButton {
        private final int part;
        private boolean dragging;

        Slider(int part, int x, int y) {
            super(part, x, y, W, 18, "");
            this.part = part;
            follow();
        }

        void follow() {
            displayString = LogicConfigScreen.text("logiclib.color." + NAMES[part], NAMES[part]) + ": " + color.shown(part)
                    + (part == LogicColor.HUE ? "\u00b0" : "%");
        }

        void move(double to) {
            color.set(part, to);
            changed(true);
        }

        private void drag(int mouseX) {
            move((mouseX - x - 4) / (double) (W - 8));
        }

        @Override
        protected int getHoverState(boolean mouseOver) {
            return 0;   // the dark button texture, the knob goes on top
        }

        @Override
        public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
            dragging = super.mousePressed(mc, mouseX, mouseY);
            if (dragging) {
                drag(mouseX);
            }
            return dragging;
        }

        @Override
        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {   // called while the button is drawn, before its text
            if (dragging) {
                drag(mouseX);
            }
            int at = x + (int) Math.round(color.get(part) * (W - 8));
            Gui.drawRect(at, y, at + 8, y + 18, 0xFF000000);
            Gui.drawRect(at + 1, y + 1, at + 7, y + 17, dragging ? 0xFFD8DCFF : 0xFFA0A0A0);
        }

        @Override
        public void mouseReleased(int mouseX, int mouseY) {
            dragging = false;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        box.drawTextBox();
        paint(new LogicDraw());
        frames++;
    }

    private void paint(LogicDraw d) {
        int x = left();
        d.centered(name, width / 2, 5, 0xFFFFFF);
        // the color before and now, side by side
        d.fill(x, 19, x + W, 42, 0xFF000000);
        d.fill(x + 1, 20, x + W / 2, 41, 0xFF000000 | new LogicColor(before).rgb());
        d.fill(x + W / 2, 20, x + W - 1, 41, 0xFF000000 | color.rgb());
        d.centered(LogicConfigScreen.text("logiclib.color.before", "Before"), x + W / 4, 27, 0xFFFFFF);
        d.centered(LogicConfigScreen.text("logiclib.color.now", "Now"), x + W * 3 / 4, 27, 0xFFFFFF);
        // the colors along each slider, right under it
        for (int i = 0; i < 3; i++) {
            for (int c = 0; c < W; c += 4) {
                d.fill(x + c, SLIDER_Y[i] + 19, x + c + 4, SLIDER_Y[i] + 23, 0xFF000000 | color.with(i, c / (W - 4.0)));
            }
        }
        d.text(d.fit(LogicConfigScreen.text("logiclib.color.code", "Color code"), 112), x, 131, 0xFFFFFF, true);
        for (int i = 0; i < 16; i++) {
            int bx = x + i % 8 * 26, by = 150 + i / 8 * 21;
            d.fill(bx + 3, by + 3, bx + 23, by + 17, 0xFF000000 | new LogicColor(LogicColor.DYES.get(i)).rgb());
        }
        if (example != null) {
            int x0 = width / 2 + 8, x1 = Math.min(width - 4, x0 + 200);
            if (x1 - x0 >= 120) {
                example.draw(d, x0, 42, x1, Math.min(height - 50, 189));
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
