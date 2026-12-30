package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.PresetPage;
import com.cosmiclogic.logiclib.config.Presets.Kind;
import com.cosmiclogic.logiclib.config.Presets.Preset;
import com.cosmiclogic.logiclib.config.SettingsForm;
import com.cosmiclogic.logiclib.platform.Services;
import net.minecraft.client.Minecraft;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * The presets of a mod's settings (0.10.0): pick one to see what it would change, use it, or save, rename and delete your
 * own. The Presets button of a {@link LogicConfigScreen} opens it by itself. To open it from your own screen, on the client:
 *
 * <pre>{@code
 * LogicPresetScreen.open(parent, "My mod", form);
 * }</pre>
 *
 * Copy puts the selected preset (or the settings as they are now) on the clipboard as a short text, and Paste reads one
 * back (0.11.0).
 *
 * Using a preset fills in the form; call {@code form.save()} when the player saves.
 */
public class LogicPresetScreen extends Screen {

    private static final int W = 312;
    private static final int LIST_W = 124;
    private static final int TOP = 22;
    private static final int ROW_H = 19;

    private final String name;
    private final PresetPage page;
    private final Consumer<String> back;
    private String typed;
    private List<String> about;
    private boolean[] inUse;
    private int frames;

    /** Opens it for a form of your own; {@code parent} is the screen it goes back to (null = the game). */
    public static void open(Screen parent, String title, SettingsForm form) {
        Minecraft mc = Minecraft.getInstance();
        form.presetsIn(folder());
        if (form.presets() != null) {
            LogicConfigScreen.open(mc, new LogicPresetScreen(title, new PresetPage(form, LogicConfigScreen::text, row -> SettingsForm.words(row.key), (row, v) -> v),
                    null, message -> LogicConfigScreen.open(mc, parent)));
        }
    }

    /** Where the presets of every mod are. */
    static Path folder() {
        return Services.PLATFORM.getConfigDir().resolve("logiclib-presets");
    }

    /** @param back gets what the settings screen should say, or null */
    LogicPresetScreen(String title, PresetPage page, String typed, Consumer<String> back) {
        super(Component.nullToEmpty(title));
        this.name = title;
        this.page = page;
        this.typed = typed == null ? page.suggest() : typed;
        this.back = back;
    }

    PresetPage page() {
        return page;
    }

    /** How often it has been drawn (for tests). */
    public int frames() {
        return frames;
    }

    private int left() {
        return Math.max(4, (width - W) / 2);
    }

    /** The space for the lines on the right. */
    private int lines() {
        return Math.max(3, (height - 66 - TOP) / 11);
    }

    @Override
    protected void init() {
        int x = left();
        List<Preset> rows = page.rows();
        inUse = new boolean[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            Preset p = rows.get(i);
            inUse[i] = page.inUse(p);
            String color = p == page.selected() ? "\u00a7e" : p.kind == Kind.OWN ? "" : "\u00a77";
            add(x, TOP + i * ROW_H, LIST_W, 18, color + fit(page.name(p), LIST_W - 22), () -> pressRow(p));
        }
        if (page.pages() > 1) {
            int y = TOP + PresetPage.ROWS * ROW_H;
            add(x, y, 20, 18, "<", () -> turn(-1));
            add(x + LIST_W - 20, y, 20, 18, ">", () -> turn(1));
        }
        about = page.about(lines());
        EditBox box = new EditBox(font, x + 1, height - 49, LIST_W - 2, 18, Component.nullToEmpty(LogicConfigScreen.text("logiclib.preset.name", "Name")));
        box.setMaxLength(com.cosmiclogic.logiclib.config.Presets.NAME);
        box.setValue(typed);
        box.setResponder(this::type);
        add(box);
        add(x + 130, height - 50, 60, 20, LogicConfigScreen.text("logiclib.preset.save", "Save as"), this::pressSave);
        add(x + 191, height - 50, 60, 20, LogicConfigScreen.text("logiclib.preset.rename", "Rename"), this::pressRename);
        add(x + 252, height - 50, 60, 20, LogicConfigScreen.text("logiclib.preset.delete", "Delete"), this::pressDelete);
        add(x, height - 26, 116, 20, LogicConfigScreen.text("logiclib.preset.use", "Use this preset"), this::pressUse);
        add(x + 120, height - 26, 60, 20, LogicConfigScreen.text("logiclib.preset.copy", "Copy"), this::pressCopy);
        add(x + 184, height - 26, 60, 20, LogicConfigScreen.text("logiclib.preset.paste", "Paste"), this::pressPaste);
        add(x + 248, height - 26, 64, 20, LogicConfigScreen.text("gui.back", "Back"), this::onClose);
    }

    private String fit(String s, int max) {
        int n = s.length();
        while (n > 0 && font.width(s.substring(0, n)) > max) {
            n--;
        }
        return n == s.length() ? s : s.substring(0, Math.max(0, n - 2)) + "...";
    }

    // ---- the buttons ----

    private void again(String typed) {
        LogicConfigScreen.open(Minecraft.getInstance(), new LogicPresetScreen(name, page, typed, back));
    }

    void pressRow(Preset p) {
        page.select(p);
        again(null);
    }

    private void turn(int by) {
        page.go(page.page() + by);
        again(typed);
    }

    void type(String text) {
        typed = text;
    }

    public void pressSave() {
        again(page.save(typed) ? null : typed);
    }

    public void pressRename() {
        again(page.rename(typed) ? null : typed);
    }

    public void pressDelete() {
        again(page.delete() ? null : typed);
    }

    /** The selected preset, or the settings as they are now, on the clipboard as text (0.11.0). */
    public void pressCopy() {
        String text = page.copy();
        if (text != null) {
            LogicConfigScreen.copy(text);
        }
        again(typed);
    }

    /** Settings from the clipboard: shows what they would change (0.11.0). */
    public void pressPaste() {
        again(page.paste(LogicConfigScreen.pasted()) ? null : typed);
    }

    /** Fills in the preset and goes back to the settings. */
    public void pressUse() {
        String message = page.use();
        if (message == null) {
            again(typed);
        } else {
            back.accept(message);
        }
    }

    /** Escape and Back: nothing is filled in. */
    @Override
    public void onClose() {
        back.accept(null);
    }

    // ---- drawing ----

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
        String title = LogicConfigScreen.text("logiclib.preset.title", name + ": presets", name);
        d.centered(d.fit(title, width - 16), width / 2, 7, 0xFFFFFF);
        for (int i = 0; i < inUse.length; i++) {
            if (inUse[i]) {   // these are the settings as they are now
                d.fill(x + 5, TOP + 6 + i * ROW_H, x + 10, TOP + 11 + i * ROW_H, 0xFF55FF55);
            }
        }
        if (page.pages() > 1) {
            d.centered((page.page() + 1) + "/" + page.pages(), x + LIST_W / 2, TOP + PresetPage.ROWS * ROW_H + 5, 0xC0C0C0);
        }
        int y = TOP + 2, room = Math.min(width - x - 134, W - 130);
        if (page.selected() == null) {
            for (String line : d.wrap(about.get(0), room, 4)) {
                d.text(line, x + 132, y, 0xC0C0C0, true);
                y += 11;
            }
        } else {
            for (int i = 0; i < about.size(); i++) {
                d.text(d.fit(about.get(i), room), x + 132, y, i == 0 ? 0x909090 : i == 1 ? 0xFFE08A : 0xFFFFFF, true);
                y += 11;
            }
        }
        if (page.message() != null) {
            d.centered(d.fit(page.message(), width - 12), width / 2, height - 62, page.isProblem() ? 0xFF6060 : 0x80FF80);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void add(int x, int y, int w, int h, String label, Runnable action) {
        add(LogicConfigScreen.button(x, y, w, h, label, action));
    }

    private void add(AbstractWidget w) {
        //#if MC >= 1.17
        addRenderableWidget(w);
        //#else
        addButton(w);
        //#endif
    }
}
