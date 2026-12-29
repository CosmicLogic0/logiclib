package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.LogicConfig;
import com.cosmiclogic.logiclib.config.SettingsForm;
import com.cosmiclogic.logiclib.config.SettingsForm.Kind;
import com.cosmiclogic.logiclib.config.SettingsForm.Page;
import com.cosmiclogic.logiclib.config.SettingsForm.Row;
import net.minecraft.client.Minecraft;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if MC < 1.19
import net.minecraft.network.chat.TranslatableComponent;
//#endif

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A settings screen for any mod that uses {@link LogicConfig} (0.3.0). One line gives a mod the "Config" button in the
 * Mods list on every loader (Fabric needs Mod Menu for that list), with pages, limits, colors, Save, Cancel and Reset:
 *
 * <pre>{@code
 * LogicConfigScreen.register(MOD_ID, CONFIG);                                       // limits from @LogicConfig.Range
 * LogicConfigScreen.register(MOD_ID, CONFIG, Map.of("range", new int[]{1, 256}));   // or given here
 * LogicConfigScreen.create(parent, CONFIG);                                         // to open it from your own button
 * }</pre>
 *
 * Call it from client code only. For more than one row per field, build a {@link SettingsForm} and use
 * {@link #create(Screen, SettingsForm)}, with {@link #preview} to draw a live example next to the settings. The language
 * keys are described there.
 */
public class LogicConfigScreen extends Screen {

    /** Draws an example of what the settings look like. Called every frame with the space it may use. */
    public interface Preview {
        void draw(LogicDraw d, LogicConfigScreen screen, int x0, int y0, int x1, int y1);
    }

    private static final int TOP = 42;
    private static final int ROW_H = 21;
    private static final int LABEL_W = 118;
    private static final int FIELD_W = 92;

    // ---- for mods ----

    public static void register(String modId, LogicConfig<?> config) {
        register(modId, config, null);
    }

    /** @param limits lowest and highest number per field name; may be null */
    public static void register(String modId, LogicConfig<?> config, Map<String, int[]> limits) {
        register(modId, parent -> create(parent, SettingsForm.of(modId, config, limits)));
    }

    /** The Config button opens this screen (it gets the screen to go back to). */
    public static void register(String modId, Function<Screen, Screen> screen) {
        ConfigScreens.add(modId, screen);
    }

    /** A screen for the config; the mod id for its texts is the config's file name. */
    public static LogicConfigScreen create(Screen parent, LogicConfig<?> config) {
        String file = config.getFile().getFileName().toString();
        return create(parent, SettingsForm.of(file.endsWith(".json") ? file.substring(0, file.length() - 5) : file, config, null));
    }

    public static LogicConfigScreen create(Screen parent, SettingsForm form) {
        return new LogicConfigScreen(parent, form, null, 0);
    }

    /** This screen with a live example on the right. */
    public LogicConfigScreen preview(Preview preview) {
        return new LogicConfigScreen(parent, form, preview, page);
    }

    // ---- the screen ----

    private final Screen parent;
    private final SettingsForm form;
    private final Preview preview;
    private final int page;
    private final List<Object[]> boxes = new ArrayList<>();   // {Row, EditBox}
    private final List<Object[]> clicks = new ArrayList<>();  // {Row, Runnable}
    private String message;
    private boolean messageIsProblem;
    private int frames;

    private LogicConfigScreen(Screen parent, SettingsForm form, Preview preview, int page) {
        super(title(form));
        this.parent = parent;
        this.form = form;
        this.preview = preview;
        this.page = form.pages().isEmpty() ? 0 : Math.floorMod(page, form.pages().size());
    }

    public SettingsForm form() {
        return form;
    }

    public int page() {
        return page;
    }

    /** How often this page has been drawn (for tests). */
    public int frames() {
        return frames;
    }

    /** What the screen says at the bottom after Save or Reset, or null. */
    public String message() {
        return message;
    }

    private List<Row> rows() {
        return form.pages().isEmpty() ? new ArrayList<>() : form.pages().get(page).rows;
    }

    private int left() {
        return preview == null ? Math.max(4, (width - LABEL_W - FIELD_W) / 2) : Math.max(4, width / 2 - LABEL_W - FIELD_W - 4);
    }

    @Override
    protected void init() {
        boxes.clear();
        clicks.clear();
        int x = left() + LABEL_W, y = TOP;
        for (Row row : rows()) {
            add(widget(row, x, y));
            y += ROW_H;
        }
        if (form.pages().size() > 1) {
            add(button(width / 2 - 110, 18, 20, 18, "<", () -> go(page - 1)));
            add(button(width / 2 + 90, 18, 20, 18, ">", () -> go(page + 1)));
        }
        int bw = Math.min(100, (width - 24) / 3);
        add(button(width / 2 - bw * 3 / 2 - 4, height - 26, bw, 20, text("logiclib.config.reset", "Reset to defaults"), this::pressReset));
        add(button(width / 2 - bw / 2, height - 26, bw, 20, text("logiclib.config.save", "Save"), this::pressSave));
        add(button(width / 2 + bw / 2 + 4, height - 26, bw, 20, text("logiclib.config.cancel", "Cancel"), this::onClose));
    }

    private AbstractWidget widget(Row row, int x, int y) {
        if (row.kind == Kind.BUTTON) {
            Runnable click = () -> press(row);
            clicks.add(new Object[]{row, click});
            return button(x, y, FIELD_W, 18, text(row.buttonText(form), SettingsForm.words(row.buttonText(form))), click);
        }
        if (row.kind == Kind.ON_OFF || row.kind == Kind.CHOICE) {
            final Button[] b = new Button[1];
            Runnable click = () -> {
                form.set(row.key, row.next(form.get(row.key)));
                message = null;
                b[0].setMessage(Component.nullToEmpty(valueText(row)));
            };
            clicks.add(new Object[]{row, click});
            b[0] = button(x, y, FIELD_W, 18, valueText(row), click);
            return b[0];
        }
        boolean color = row.kind == Kind.COLOR;
        if (color) {
            Runnable click = () -> pick(row);
            clicks.add(new Object[]{row, click});
            add(button(x + FIELD_W - 20, y, 20, 18, "...", click));
        }
        EditBox box = new EditBox(font, x + 1, y, FIELD_W - (color ? 24 : 2), 18, Component.nullToEmpty(label(row)));
        box.setMaxLength(row.kind == Kind.TEXT ? 256 : color ? 7 : 24);
        box.setValue(form.get(row.key));
        box.setResponder(v -> {
            form.set(row.key, v);
            message = null;
        });
        boxes.add(new Object[]{row, box});
        return box;
    }

    // ---- texts ----

    private static Component title(SettingsForm form) {
        return Component.nullToEmpty(text("config." + form.modId() + ".title", SettingsForm.words(form.modId()) + " settings"));
    }

    /** The translation, or {@code fallback} when no language file has the key. */
    public static String text(String key, String fallback, Object... args) {
        //#if MC >= 1.19
        String s = Component.translatable(key, args).getString();
        //#else
        String s = new TranslatableComponent(key, args).getString();
        //#endif
        return s.equals(key) ? fallback : s;
    }

    private String keyText(String key, String end, String fallback) {
        String start = "config." + form.modId() + ".";
        String s = text(start + key + end, null);
        int dot = key.lastIndexOf('.');
        if (s == null && dot >= 0) {
            s = text(start + key.substring(dot + 1) + end, null);
        }
        return s == null ? fallback : s;
    }

    private String label(Row row) {
        return keyText(row.key, "", SettingsForm.words(row.key));
    }

    private String valueText(Row row) {
        String v = row.check(form.get(row.key));
        if (v == null) {
            v = row.def;
        }
        if (v.isEmpty() && row.emptyKey() != null) {
            return text(row.emptyKey(), "Default");
        }
        if (row.kind == Kind.ON_OFF) {
            return v.equals("true") ? text("options.on", "On") : text("options.off", "Off");
        }
        return keyText(row.key, "." + v, text("config." + form.modId() + ".choice." + v, SettingsForm.words(v)));
    }

    // ---- buttons ----

    /** Shows a page (with the values as they are now). */
    public void go(int target) {
        show(target, null, false);
    }

    private void show(int target, String message, boolean problem) {
        LogicConfigScreen next = new LogicConfigScreen(parent, form, preview, target);
        next.message = message;
        next.messageIsProblem = problem;
        open(Minecraft.getInstance(), next);
    }

    private void press(Row row) {
        row.press(form);
        if (current(Minecraft.getInstance()) == this) {   // unless the button opened another screen
            go(page);
        }
    }

    /** Opens the color picker for a color; every color tried there shows in the preview. */
    private void pick(Row row) {
        String before = form.get(row.key), start = form.shown(row.key);
        LogicColorScreen.Example example = preview == null ? null : (d, x0, y0, x1, y1) -> preview.draw(d, this, x0, y0, x1, y1);
        open(Minecraft.getInstance(), new LogicColorScreen(label(row), start,
                color -> form.set(row.key, color.equals(start) ? before : color), () -> go(page), example));
    }

    public void pressReset() {
        form.reset();
        show(page, text("logiclib.config.was_reset", "Everything is back to its default. Press Save to keep it."), false);
    }

    /** Saves and closes; if a value isn't valid, says which one, goes to its page and writes nothing. */
    public void pressSave() {
        Row bad = form.firstProblem();
        if (bad != null) {
            String value = form.get(bad.key), what = label(bad);
            int at = page;
            for (int i = 0; i < form.pages().size(); i++) {
                if (form.pages().get(i).rows.contains(bad)) {
                    at = i;
                }
            }
            show(at, text("logiclib.config.bad_value", what + ": \"" + value + "\" isn't " + bad.wanted(), what, value, bad.wanted()), true);
            return;
        }
        String problem = form.save();
        if (problem != null) {
            show(page, problem, true);
            return;
        }
        onClose();
    }

    @Override
    public void onClose() {
        open(Minecraft.getInstance(), parent);
    }

    /** Self-test: clicks this row's button, or types in its box. False if the row isn't on this page. */
    boolean use(String key, String typed) {
        for (Object[] o : typed == null ? clicks : boxes) {
            if (((Row) o[0]).key.equals(key)) {
                if (typed == null) {
                    ((Runnable) o[1]).run();
                } else {
                    ((EditBox) o[1]).setValue(typed);
                }
                return true;
            }
        }
        return false;
    }

    // ---- drawing ----

    @Override
    //#if MC >= 26.4
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int mouseX = g.mouseX(), mouseY = g.mouseY();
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
        LogicDraw d = new LogicDraw(g);
        d.centered(title.getString(), width / 2, 5, 0xFFFFFF);
        if (form.pages().size() > 1) {
            Page p = form.pages().get(page);
            d.centered(d.fit(text("config." + form.modId() + ".page." + p.key, SettingsForm.words(p.key)), 140)
                    + "  (" + (page + 1) + "/" + form.pages().size() + ")", width / 2, 23, 0xFFE08A);
        }
        if (!form.pages().isEmpty() && form.pages().get(page).noteKey != null) {
            d.centered(text(form.pages().get(page).noteKey, ""), width / 2, 33, 0x909090);
        }
        int x = left(), y = TOP;
        Row over = null;
        for (Row row : rows()) {
            boolean color = row.kind == Kind.COLOR;
            d.text(d.fit(label(row), LABEL_W - (color ? 20 : 6)), x, y + 5, 0xFFFFFF, true);
            if (color) {
                int sx = x + LABEL_W - 14;
                d.fill(sx - 1, y + 3, sx + 11, y + 15, 0xFF000000);
                if (row.check(form.get(row.key)) != null) {
                    d.fill(sx, y + 4, sx + 10, y + 14, 0xFF000000 | SettingsForm.rgb(form.shown(row.key)));
                }
            }
            if (row.emptyKey() != null && form.get(row.key).isEmpty() && row.kind != Kind.ON_OFF && row.kind != Kind.CHOICE) {
                d.text(d.fit(text(row.emptyKey(), "Default"), FIELD_W - (color ? 32 : 10)), x + LABEL_W + 5, y + 5, 0x707070, false);
            }
            if (mouseX >= x && mouseX < x + LABEL_W + FIELD_W && mouseY >= y && mouseY < y + ROW_H - 2) {
                over = row;
            }
            y += ROW_H;
        }
        String tip = over == null ? "" : keyText(over.key, ".tip", "");
        List<String> lines = d.wrap(message != null ? message : tip, width - 16, 2);
        for (int i = 0; i < lines.size(); i++) {
            d.centered(lines.get(i), width / 2, height - 38 - 10 * (lines.size() - 1 - i),
                    message == null ? 0xC0C0C0 : messageIsProblem ? 0xFF6060 : 0x80FF80);
        }
        if (preview != null) {
            int x0 = width / 2 + 8, x1 = Math.min(width - 4, x0 + 200);
            if (x1 - x0 >= 120) {
                preview.draw(d, this, x0, TOP, x1, Math.min(height - 50, TOP + SettingsForm.ROWS * ROW_H));
            }
        }
        frames++;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- what changed between versions ----

    private void add(AbstractWidget w) {
        //#if MC >= 1.17
        addRenderableWidget(w);
        //#else
        addButton(w);
        //#endif
    }

    static Button button(int x, int y, int w, int h, String label, Runnable action) {
        //#if MC >= 1.19.3
        return Button.builder(Component.nullToEmpty(label), b -> action.run()).bounds(x, y, w, h).build();
        //#else
        return new Button(x, y, w, h, Component.nullToEmpty(label), b -> action.run());
        //#endif
    }

    /** The screen that is open now, or null. */
    public static Screen current(Minecraft mc) {
        //#if MC >= 26.2
        return mc.gui.screen();
        //#else
        return mc.screen;
        //#endif
    }

    /** Opens a screen; null goes back to the game. */
    public static void open(Minecraft mc, Screen screen) {
        //#if MC >= 26.2
        mc.gui.setScreen(screen);
        //#else
        mc.setScreen(screen);
        //#endif
    }
}
