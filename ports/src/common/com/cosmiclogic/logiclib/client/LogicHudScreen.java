package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.HudSpot;
import net.minecraft.client.Minecraft;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * Drag a HUD into place (0.9.0). In a {@link LogicConfigScreen} the "..." button next to a HUD's corner opens it by
 * itself. To open it from your own screen, on the client:
 *
 * <pre>{@code
 * HudSpot spot = new HudSpot(config.corner, config.x, config.y, config.scale).sizes(0.5, 3, 0.1);
 * LogicHudScreen.open(parent, "My HUD", spot, defaults, s -> { config.corner = s.corner; config.x = s.x; ... }, example);
 * }</pre>
 *
 * The change is called with every place the player tries, and with the first one again if they press Cancel.
 */
public class LogicHudScreen extends Screen {

    /** What the HUD looks like. Without one a gray box is shown. */
    public interface Example {
        /** Its size before scaling. */
        int width(LogicDraw d);

        int height(LogicDraw d);

        /** Draws it with its top left at 0, 0; scaling is done already. */
        void draw(LogicDraw d);
    }

    private final String name;
    private final HudSpot spot, before, defaults;
    private final Consumer<HudSpot> change;
    private final Runnable back;
    private final Example example;
    private final boolean off;
    private boolean dragging;
    private double grabX, grabY;
    private int[] lines = {-1, -1};
    private int boxW = 90, boxH = 34;
    private int frames;

    /**
     * @param parent   the screen it goes back to (null = the game)
     * @param defaults where the Default button puts it; null = no such button
     * @param example  null = a gray box
     */
    public static void open(Screen parent, String title, HudSpot spot, HudSpot defaults, Consumer<HudSpot> change, Example example) {
        Minecraft mc = Minecraft.getInstance();
        LogicConfigScreen.open(mc, new LogicHudScreen(title, spot, defaults, change, () -> LogicConfigScreen.open(mc, parent), example, false));
    }

    LogicHudScreen(String title, HudSpot spot, HudSpot defaults, Consumer<HudSpot> change, Runnable back, Example example, boolean off) {
        super(Component.nullToEmpty(title));
        this.name = title;
        this.spot = spot.copy();
        this.before = spot.copy();
        this.defaults = defaults;
        this.change = change;
        this.back = back;
        this.example = example;
        this.off = off;
    }

    /** Where it is now. */
    public HudSpot spot() {
        return spot.copy();
    }

    /** How often it has been drawn (for tests). */
    public int frames() {
        return frames;
    }

    private int w() {
        return (int) Math.ceil(boxW * spot.scale - 1e-6);
    }

    private int h() {
        return (int) Math.ceil(boxH * spot.scale - 1e-6);
    }

    int left() {
        return spot.left(width, w());
    }

    int top() {
        return spot.top(height, h());
    }

    @Override
    protected void init() {
        int n = defaults == null ? 2 : 3, x = width / 2 - (n * 74 - 4) / 2, y = height / 2 + 24;
        add(LogicConfigScreen.button(x, y, 70, 20, LogicConfigScreen.text("gui.done", "Done"), this::pressDone));
        if (defaults != null) {
            add(LogicConfigScreen.button(x + 74, y, 70, 20, LogicConfigScreen.text("logiclib.hud.default", "Default"), this::pressDefault));
        }
        add(LogicConfigScreen.button(x + (n - 1) * 74, y, 70, 20, LogicConfigScreen.text("logiclib.config.cancel", "Cancel"), this::onClose));
    }

    public void pressDone() {
        back.run();
    }

    public void pressDefault() {
        spot.set(defaults);
        moved();
    }

    /** Escape and Cancel put it back where it was. */
    @Override
    public void onClose() {
        change.accept(before.copy());
        back.run();
    }

    private void moved() {
        change.accept(spot.copy());
    }

    // ---- the mouse ----

    /** Takes hold of the HUD. False if the mouse isn't on it. */
    boolean grab(double mouseX, double mouseY) {
        int l = left(), t = top();
        dragging = mouseX >= l && mouseX < l + w() && mouseY >= t && mouseY < t + h();
        grabX = mouseX - l;
        grabY = mouseY - t;
        return dragging;
    }

    /** The right button moves it without snapping. */
    boolean drag(double mouseX, double mouseY, int button) {
        if (dragging) {
            String was = place();
            lines = spot.move(mouseX - grabX, mouseY - grabY, width, height, w(), h(), button != 1);
            if (!place().equals(was)) {
                moved();
            }
        }
        return dragging;
    }

    private String place() {
        return spot.corner + spot.x + " " + spot.y;
    }

    boolean drop() {
        boolean was = dragging;
        dragging = false;
        lines = new int[]{-1, -1};
        return was;
    }

    /** The wheel makes it bigger or smaller, around the middle of where it is. */
    boolean wheel(int steps) {
        double middleX = left() + w() / 2.0, middleY = top() + h() / 2.0;
        boolean edgeX = spot.x <= HudSpot.EDGE, edgeY = spot.y <= HudSpot.EDGE;
        int l = left(), t = top(), right = l + w(), bottom = t + h();
        if (steps == 0 || dragging || !spot.resize(steps)) {
            return false;
        }
        // Next to an edge it stays there.
        spot.move(edgeX ? spot.right() ? right - w() : l : middleX - w() / 2.0, edgeY ? spot.bottom() ? bottom - h() : t : middleY - h() / 2.0,
                width, height, w(), h(), false);
        moved();
        return true;
    }

    boolean arrow(int dx, int dy) {
        spot.nudge(dx, dy, width, height, w(), h());
        moved();
        return true;
    }

    @Override
    //#if MC >= 1.21.9
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        return super.mouseClicked(e, doubleClick) || grab(e.x(), e.y());
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
        return drag(e.x(), e.y(), e.button()) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
        return drop() || super.mouseReleased(e);
    }
    //#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button) || grab(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return drag(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return drop() || super.mouseReleased(mouseX, mouseY, button);
    }
    //#endif

    @Override
    //#if MC >= 1.20.2
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return wheel((int) Math.signum(scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
    //#else
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return wheel((int) Math.signum(scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollY);
    }
    //#endif

    // ---- the keys ----

    private boolean key(int key, boolean shift) {
        //#if MC >= 26.1
        boolean left = key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, right = key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT;
        boolean up = key == com.mojang.blaze3d.platform.InputConstants.KEY_UP, down = key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
        //#else
        boolean left = key == 263, right = key == 262, up = key == 265, down = key == 264;
        //#endif
        int step = shift ? 10 : 1;
        return (left || right || up || down) && arrow(left ? -step : right ? step : 0, up ? -step : down ? step : 0);
    }

    @Override
    //#if MC >= 1.21.9
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        return key(e.key(), e.hasShiftDown()) || super.keyPressed(e);
    }
    //#else
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return key(key, hasShiftDown()) || super.keyPressed(key, scanCode, modifiers);
    }
    //#endif

    // ---- drawing ----

    // Nothing blurs or hides the world behind this screen: the player has to see what the HUD would cover. Before 1.20.2
    // nobody calls a background by itself; from 26.1 on it has another name, and there it doesn't hurt if that changes.
    //#if MC >= 26.1
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
    }

    public void extractBackground(GuiGraphicsExtractor g) {
    }
    //#elif MC >= 1.20.2
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }
    //#endif

    @Override
    //#if MC >= 26.4
    public void extractRenderState(GuiGraphicsExtractor g) {
        paint(new LogicDraw(g));
        super.extractRenderState(g);
    //#elif MC >= 26.1
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        paint(new LogicDraw(g));
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    //#elif MC >= 1.20
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        paint(new LogicDraw(g));
        super.render(g, mouseX, mouseY, partialTick);
    //#else
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        paint(new LogicDraw(g));
        super.render(g, mouseX, mouseY, partialTick);
    //#endif
        frames++;
    }

    private void paint(LogicDraw d) {
        d.fill(0, 0, width, height, Minecraft.getInstance().level == null ? 0xFF24262E : 0x50000000);
        if (example != null) {
            boxW = Math.max(8, example.width(d));
            boxH = Math.max(8, example.height(d));
        }
        // the game's own things at the bottom: hotbar, hearts and food
        d.frame(width / 2 - 91, height - 39, width / 2 + 91, height, 0x40FFFFFF);
        int y = height / 2 - 40;
        d.centered(name, width / 2, y, 0xFFE08A);
        String help = LogicConfigScreen.text("logiclib.hud.help", "Drag it with the mouse (right button: no snapping) or press the arrow keys (Shift: 10 at once).")
                + (spot.resizes() ? " " + LogicConfigScreen.text("logiclib.hud.help_size", "The wheel changes its size.") : "");
        List<String> text = d.wrap(help, Math.min(width - 16, 260), 3);
        for (String line : text) {
            d.centered(line, width / 2, y += 11, 0xE0E0E0);
        }
        d.centered(where(), width / 2, y + 13, off ? 0xFF9060 : 0x80FF80);
        if (lines[0] >= 0) {
            d.fill(lines[0], 0, lines[0] + 1, height, 0xA055FFFF);
        }
        if (lines[1] >= 0) {
            d.fill(0, lines[1], width, lines[1] + 1, 0xA055FFFF);
        }
        int l = left(), t = top();
        d.push(l, t, (float) spot.scale);
        if (example != null) {
            example.draw(d);
        } else {
            d.fill(0, 0, boxW, boxH, 0x90000000);
            d.text(d.fit(name, boxW - 8), 4, 4, 0xFFFFFF, true);
            d.fill(4, 16, boxW - 20, 18, 0xFFA0A0A0);
            d.fill(4, 23, boxW - 34, 25, 0xFFA0A0A0);
        }
        d.pop();
        d.frame(l - 1, t - 1, l + w() + 1, t + h() + 1, dragging ? 0xFF55FFFF : 0xC0FFD75E);
    }

    /** "Top left, 4 from the side, 12 from the top, 100%". */
    private String where() {
        if (off) {
            return LogicConfigScreen.text("logiclib.hud.off", "This HUD is switched off, but you can place it already.");
        }
        String corner = LogicConfigScreen.text("logiclib.hud." + spot.corner, com.cosmiclogic.logiclib.config.SettingsForm.words(spot.corner));
        return corner + ": " + spot.x + ", " + spot.y + (spot.resizes() ? "  (" + Math.round(spot.scale * 100) + "%)" : "");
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
}
