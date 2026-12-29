package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.LogicColor;
import net.minecraft.client.Minecraft;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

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
public class LogicColorScreen extends Screen {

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
    private EditBox box;
    private boolean updating;
    private int frames;

    /** Opens the picker; {@code parent} is the screen it goes back to (null = the game). */
    public static void open(Screen parent, String title, String color, Consumer<String> change) {
        open(parent, title, color, change, null);
    }

    /** The same with a live example on the right (null = none). */
    public static void open(Screen parent, String title, String color, Consumer<String> change, Example example) {
        Minecraft mc = Minecraft.getInstance();
        LogicConfigScreen.open(mc, new LogicColorScreen(title, color, change, () -> LogicConfigScreen.open(mc, parent), example));
    }

    LogicColorScreen(String title, String start, Consumer<String> change, Runnable back, Example example) {
        super(Component.nullToEmpty(title));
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
    protected void init() {
        int x = left();
        for (int i = 0; i < 3; i++) {
            sliders[i] = new Slider(i, x, SLIDER_Y[i]);
            add(sliders[i]);
        }
        box = new EditBox(font, x + 119, 126, W - 120, 18, Component.nullToEmpty("#RRGGBB"));
        box.setMaxLength(7);
        box.setValue(color.hex());
        box.setResponder(v -> {
            if (!updating && color.set(v)) {
                changed(false);
            }
        });
        add(box);
        for (int i = 0; i < 16; i++) {
            String dye = LogicColor.DYES.get(i);
            add(button(x + i % 8 * 26, 150 + i / 8 * 21, 26, 20, "", () -> pick(dye)));
        }
        add(button(width / 2 - 102, height - 26, 100, 20, LogicConfigScreen.text("gui.done", "Done"), this::pressDone));
        add(button(width / 2 + 2, height - 26, 100, 20, LogicConfigScreen.text("logiclib.config.cancel", "Cancel"), this::onClose));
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
        box.setValue(text);
    }

    private void changed(boolean setBox) {
        updating = true;
        for (Slider s : sliders) {
            s.follow();
        }
        if (setBox) {
            box.setValue(color.hex());
        }
        updating = false;
        change.accept(color.hex());
    }

    public void pressDone() {
        back.run();
    }

    /** Escape and Cancel bring the first color back. */
    @Override
    public void onClose() {
        change.accept(before);
        back.run();
    }

    private final class Slider extends AbstractSliderButton {
        private final int part;

        Slider(int part, int x, int y) {
            super(x, y, W, 18, Component.nullToEmpty(""), color.get(part));
            this.part = part;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.nullToEmpty(LogicConfigScreen.text("logiclib.color." + NAMES[part], NAMES[part]) + ": " + color.shown(part)
                    + (part == LogicColor.HUE ? "\u00b0" : "%")));
        }

        @Override
        protected void applyValue() {
            color.set(part, value);
            changed(true);
        }

        void follow() {
            value = color.get(part);
            updateMessage();
        }

        void move(double to) {
            value = to;
            applyValue();
        }
    }

    @Override
    //#if MC >= 26.4
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
    //#elif MC >= 26.1
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    //#elif MC >= 1.20
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        //#if MC < 1.20.2
        renderBackground(g);
        //#endif
        super.render(g, mouseX, mouseY, partialTick);
    //#else
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
    //#endif
        paint(new LogicDraw(g));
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
    public boolean isPauseScreen() {
        return false;
    }

    private void add(AbstractWidget w) {
        //#if MC >= 1.17
        addRenderableWidget(w);
        //#else
        addButton(w);
        //#endif
    }

    private static Button button(int x, int y, int w, int h, String label, Runnable action) {
        return LogicConfigScreen.button(x, y, w, h, label, action);
    }
}
