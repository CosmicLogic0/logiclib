package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.config.HudSpot;
import com.cosmiclogic.logiclib.config.LogicConfig;
import com.cosmiclogic.logiclib.config.PresetPage;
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
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if MC < 1.19
import net.minecraft.network.chat.TranslatableComponent;
//#endif

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 *
 * <p>Since 0.5.0 a form with more than one page also gets a search box (the Search button or Ctrl+F) and a list of the
 * settings that aren't on their default. Changed settings have a yellow mark, and every description ends with the
 * limits and the default.
 *
 * <p>Since 0.6.0 a number with limits is a slider (the # button switches to typing it) and the mouse wheel changes the
 * number, choice or on/off setting under the mouse; {@code SettingsForm.Row.step} sets how far one step goes.
 *
 * <p>Since 0.7.0 there are Undo and Redo buttons (Ctrl+Z, Ctrl+Y), a right-click puts one setting back to its default,
 * Save shows how many settings aren't saved yet, and Cancel asks once before it drops them.
 *
 * <p>Since 0.8.0 the screen follows the config file: what is edited there while the screen is open shows up in it.
 *
 * <p>Since 0.9.0 a HUD's corner has a "..." button to drag it into place ({@link LogicHudScreen}); the settings are found by
 * their names, or named with {@link SettingsForm#hud}. {@link #hud} says what the HUD looks like.
 *
 * <p>Since 0.10.0 a Presets button saves all settings under a name and brings them back ({@link LogicPresetScreen}); a mod
 * adds its own with {@link SettingsForm#preset}, or leaves the button out with {@link SettingsForm#withoutPresets}.
 *
 * <p>Since 0.11.0 all settings can be copied as a short text and pasted again (Copy and Paste next to the presets, or
 * Ctrl+Shift+C and Ctrl+Shift+V); {@link SettingsForm.Row#keepPrivate} leaves a setting out of it.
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
        form.presetsIn(LogicPresetScreen.folder());
        form.catchUp();
        form.remember();
        LogicConfigScreen screen = new LogicConfigScreen(parent, form, null, 0, null, false, 0);
        List<String> problems = form.problems();
        if (!problems.isEmpty()) {   // 0.8.0: a bad value in the file would only be in the log otherwise
            screen.message = text("logiclib.config.problem", "In the file: " + problems.get(0), problems.get(0));
            screen.messageIsProblem = true;
        }
        return screen;
    }

    /** This screen with a live example on the right. */
    public LogicConfigScreen preview(Preview preview) {
        LogicConfigScreen screen = new LogicConfigScreen(parent, form, preview, page, query, onlyChanged, back);
        screen.message = message;
        screen.messageIsProblem = messageIsProblem;
        screen.hudExample = hudExample;
        return screen;
    }

    /** What the HUD looks like while the player drags it (0.9.0). Without this it is a gray box. */
    public LogicConfigScreen hud(LogicHudScreen.Example example) {
        hudExample = example;
        return this;
    }

    // ---- the screen ----

    private final Screen parent;
    private final SettingsForm form;
    private final Preview preview;
    private final int page;
    /** What is typed in the search box, or null when it isn't open (0.5.0). */
    private final String query;
    /** Only settings that aren't on their default (0.5.0). */
    private final boolean onlyChanged;
    /** The page to go back to after a search. */
    private final int back;
    /** All settings of a search or of the "changed" list; null on a normal page. */
    private final List<Row> found;
    private final List<Object[]> boxes = new ArrayList<>();   // {Row, EditBox}
    private final List<Object[]> sliders = new ArrayList<>(); // {Row, NumberSlider}
    private final List<Object[]> clicks = new ArrayList<>();  // {Row, Runnable}
    private final List<Object[]> refresh = new ArrayList<>(); // {Row, Runnable}: shows the value again after the wheel
    /** Numbers the player wants to type instead of slide (0.6.0). */
    private Set<String> typing = new HashSet<>();
    private LogicHudScreen.Example hudExample;
    private String message;
    private boolean messageIsProblem;
    private int frames;
    /** True after Cancel asked about changes that aren't saved. */
    private boolean asked;
    private Button undoButton, redoButton, saveButton;

    private LogicConfigScreen(Screen parent, SettingsForm form, Preview preview, int page, String query, boolean onlyChanged, int back) {
        super(title(form));
        this.parent = parent;
        this.form = form;
        this.preview = preview;
        this.query = query;
        this.onlyChanged = onlyChanged;
        this.back = back;
        this.found = query == null && !onlyChanged ? null : form.find(query, this::label, this::searchText);
        if (onlyChanged) {
            found.removeIf(row -> !form.changed(row.key));
        }
        this.page = Math.floorMod(page, pageCount());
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

    /** True if {@link #message} says that something is wrong. */
    public boolean messageIsProblem() {
        return messageIsProblem;
    }

    /** What is typed in the search box, or null when it isn't open. */
    public String query() {
        return query;
    }

    private int pageCount() {
        return Math.max(1, found == null ? form.pages().size() : (found.size() + SettingsForm.ROWS - 1) / SettingsForm.ROWS);
    }

    /** The settings shown now. */
    List<Row> rows() {
        if (found != null) {
            int from = Math.min(found.size(), page * SettingsForm.ROWS);
            return found.subList(from, Math.min(found.size(), from + SettingsForm.ROWS));
        }
        return form.pages().isEmpty() ? new ArrayList<>() : form.pages().get(page).rows;
    }

    private int left() {
        return preview == null ? Math.max(8, (width - LABEL_W - FIELD_W) / 2) : Math.max(8, width / 2 - LABEL_W - FIELD_W - 4);
    }

    @Override
    protected void init() {
        boxes.clear();
        clicks.clear();
        refresh.clear();
        sliders.clear();
        int x = left() + LABEL_W, y = TOP;
        for (Row row : rows()) {
            add(widget(row, x, y));
            y += ROW_H;
        }
        if (pageCount() > 1) {
            add(button(width / 2 - 110, 18, 20, 18, "<", () -> go(page - 1)));
            add(button(width / 2 + 90, 18, 20, 18, ">", () -> go(page + 1)));
        }
        if (form.pages().size() > 1) {
            int w = Math.min(80, width / 2 - 116);
            add(button(width / 2 + 114, 18, w, 18, query == null ? text("logiclib.config.search", "Search") : "x", this::toggleSearch));
            add(button(width / 2 - 114 - w, 18, w, 18, changedText(w - 6), this::toggleChanged));
            if (query != null) {
                EditBox search = new EditBox(font, width / 2 - 86, 18, 172, 18, Component.nullToEmpty(text("logiclib.config.search", "Search")));
                search.setMaxLength(60);
                search.setValue(query);
                search.setResponder(this::find);
                add(search);
                setInitialFocus(search);
            }
        }
        if (form.presets() != null) {
            add(button(width - 66, 1, 62, 16, text("logiclib.preset.button", "Presets"), this::pressPresets));
        }
        int bw = Math.min(100, (width - 104) / 3), bx = (width - bw * 3 - 88) / 2;
        String reset = text("logiclib.config.reset", "Reset to defaults");
        if (font.width(reset) > bw - 6) {
            reset = text("logiclib.config.reset_short", "Reset all");
        }
        undoButton = button(bx, height - 26, 36, 20, "", this::pressUndo);
        add(undoButton);
        redoButton = button(bx + 40, height - 26, 36, 20, "", this::pressRedo);
        add(redoButton);
        add(button(bx + 80, height - 26, bw, 20, reset, this::pressReset));
        saveButton = button(bx + 84 + bw, height - 26, bw, 20, "", this::pressSave);
        add(saveButton);
        add(button(bx + 88 + bw * 2, height - 26, bw, 20, text("logiclib.config.cancel", "Cancel"), this::onClose));
        labels();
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
            refresh.add(new Object[]{row, (Runnable) () -> b[0].setMessage(Component.nullToEmpty(valueText(row)))});
            boolean hud = form.hud(row) != null;
            if (hud) {
                add(button(x + FIELD_W - 20, y, 20, 18, "...", () -> place(row)));
            }
            b[0] = button(x, y, FIELD_W - (hud ? 22 : 0), 18, valueText(row), click);
            return b[0];
        }
        if (row.slides()) {
            add(button(x + FIELD_W - 18, y, 18, 18, slider(row) ? "#" : "<>", () -> toggleTyping(row)));
        }
        if (slider(row)) {
            NumberSlider bar = new NumberSlider(x, y, row);
            sliders.add(new Object[]{row, bar});
            refresh.add(new Object[]{row, (Runnable) bar::follow});
            return bar;
        }
        boolean color = row.kind == Kind.COLOR;
        if (color) {
            Runnable click = () -> pick(row);
            clicks.add(new Object[]{row, click});
            add(button(x + FIELD_W - 20, y, 20, 18, "...", click));
        }
        EditBox box = new EditBox(font, x + 1, y, FIELD_W - (color || row.slides() ? 24 : 2), 18, Component.nullToEmpty(label(row)));
        box.setMaxLength(row.kind == Kind.TEXT ? 256 : color ? 7 : 24);
        box.setValue(form.get(row.key));
        box.setResponder(v -> {
            form.set(row.key, v);
            message = null;
        });
        boxes.add(new Object[]{row, box});
        refresh.add(new Object[]{row, (Runnable) () -> box.setValue(form.get(row.key))});
        return box;
    }

    /** The texts of the buttons that show what can be undone and saved; gray when there's nothing. */
    private void labels() {
        int n = form.unsaved();
        undoButton.setMessage(Component.nullToEmpty((form.canUndo() ? "" : "\u00a78") + text("logiclib.config.undo", "Undo")));
        redoButton.setMessage(Component.nullToEmpty((form.canRedo() ? "" : "\u00a78") + text("logiclib.config.redo", "Redo")));
        saveButton.setMessage(Component.nullToEmpty(text("logiclib.config.save", "Save") + (n > 0 ? " (" + n + ")" : "")));
    }

    /** A number between its limits (0.6.0). */
    private final class NumberSlider extends AbstractSliderButton {
        private final Row row;

        NumberSlider(int x, int y, Row row) {
            super(x, y, FIELD_W - 20, 18, Component.nullToEmpty(""), row.position(form.get(row.key)));
            this.row = row;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.nullToEmpty(form.get(row.key)));
        }

        @Override
        protected void applyValue() {
            form.set(row.key, row.at(value));
            message = null;
        }

        void follow() {
            value = row.position(form.get(row.key));
            updateMessage();
        }

        void move(double to) {
            value = to;
            applyValue();
            updateMessage();
        }
    }

    @Override
    //#if MC >= 1.20.2
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return wheel(mouseX, mouseY, (int) Math.signum(scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
    //#else
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return wheel(mouseX, mouseY, (int) Math.signum(scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollY);
    }
    //#endif

    /** Ctrl+F opens the search box, Ctrl+Z and Ctrl+Y (or Ctrl+Shift+Z) undo and redo. */
    private boolean shortcut(int key, boolean ctrl, boolean shift) {
        //#if MC >= 26.1
        boolean f = key == com.mojang.blaze3d.platform.InputConstants.KEY_F;
        boolean z = key == com.mojang.blaze3d.platform.InputConstants.KEY_Z;
        boolean y = key == com.mojang.blaze3d.platform.InputConstants.KEY_Y;
        boolean c = key == com.mojang.blaze3d.platform.InputConstants.KEY_C;
        boolean v = key == com.mojang.blaze3d.platform.InputConstants.KEY_V;
        //#else
        boolean f = key == 70, z = key == 90, y = key == 89, c = key == 67, v = key == 86;
        //#endif
        if (ctrl && shift && (c || v) && form.presets() != null) {
            if (c) {
                pressCopy();
            } else {
                pressPaste();
            }
            return true;
        }
        if (ctrl && (z || y)) {
            if (y || shift) {
                pressRedo();
            } else {
                pressUndo();
            }
            return true;
        }
        if (f && ctrl && query == null && form.pages().size() > 1) {
            toggleSearch();
            return true;
        }
        return false;
    }

    @Override
    //#if MC >= 1.21.9
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        return shortcut(e.key(), e.hasControlDown(), e.hasShiftDown()) || super.keyPressed(e);
    }
    //#else
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return shortcut(key, hasControlDown(), hasShiftDown()) || super.keyPressed(key, scanCode, modifiers);
    }
    //#endif

    @Override
    //#if MC >= 1.21.9
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        return resetAt(e.x(), e.y(), e.button()) || super.mouseClicked(e, doubleClick);
    }
    //#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return resetAt(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }
    //#endif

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

    /** In a search the names of a group say which group: "Hud: Scale". */
    private String rowLabel(Row row) {
        return found != null && row.key.indexOf('.') >= 0 ? pageName(row) + ": " + label(row) : label(row);
    }

    private String pageName(Row row) {
        String key = form.pages().get(form.pageOf(row)).key;
        return text("config." + form.modId() + ".page." + key, SettingsForm.words(key));
    }

    /** What the search looks through besides the name. */
    private String searchText(Row row) {
        StringBuilder sb = new StringBuilder(pageName(row)).append(' ').append(keyText(row.key, ".tip", ""));
        for (String c : row.choices) {
            sb.append(' ').append(valueText(row, c));
        }
        return sb.toString();
    }

    private String changedText(int room) {
        if (onlyChanged) {
            return text("logiclib.config.all", "All");
        }
        String s = text("logiclib.config.changed", "Changed: " + form.changed(), form.changed());
        return font.width(s) <= room ? s : "* " + form.changed();
    }

    /** The description with the limits and the default, if there is room for them. */
    private String tip(Row row, LogicDraw d) {
        String tip = keyText(row.key, ".tip", "");
        if (row.kind == Kind.BUTTON) {
            return tip;
        }
        String[] limits = row.limits();
        String more = limits == null ? "" : text("logiclib.config.limits", limits[0] + " to " + limits[1] + ". ", limits[0], limits[1]);
        String def = row.emptyKey() != null ? text(row.emptyKey(), "Default") : row.kind == Kind.ON_OFF || row.kind == Kind.CHOICE ? valueText(row, row.def) : row.def;
        more += text("logiclib.config.default", "Default: " + (def.isEmpty() ? "empty" : def), def);
        if (form.unsaved(row.key)) {
            String was = row.check(form.saved(row.key));
            was = was == null ? form.saved(row.key) : row.kind == Kind.ON_OFF || row.kind == Kind.CHOICE || was.isEmpty() && row.emptyKey() != null ? valueText(row, was) : was;
            more += text("logiclib.config.was", ". Saved: " + (was.isEmpty() ? "empty" : was), was);
        }
        if (form.changed(row.key)) {
            more += text("logiclib.config.right_click", ". Right-click: default");
        }
        if (form.hud(row) != null) {
            more += text("logiclib.hud.tip", ". Press ... to drag the HUD into place");
        }
        String all = tip.isEmpty() ? more : tip + (tip.endsWith(".") ? " " : ". ") + more;
        return tip.isEmpty() || d.wrap(all, width - 16, 3).size() <= 2 ? all : tip;
    }

    private String valueText(Row row) {
        return valueText(row, form.get(row.key));
    }

    private String valueText(Row row, String value) {
        String v = row.check(value);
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

    /** Opens or closes the search box (0.5.0). */
    public void toggleSearch() {
        LogicConfigScreen next = query == null ? new LogicConfigScreen(parent, form, preview, 0, "", onlyChanged, found == null ? page : back)
                : new LogicConfigScreen(parent, form, preview, onlyChanged ? 0 : back, null, onlyChanged, back);
        to(next);
    }

    /** Shows the settings that fit what is typed, from every page (0.5.0). */
    public void find(String typed) {
        to(new LogicConfigScreen(parent, form, preview, 0, typed, onlyChanged, found == null ? page : back));
    }

    /** Shows only the settings that aren't on their default, or everything again (0.5.0). */
    public void toggleChanged() {
        int from = found == null ? page : back;
        to(new LogicConfigScreen(parent, form, preview, onlyChanged && query == null ? from : 0, query, !onlyChanged, from));
    }

    private void show(int target, String message, boolean problem) {
        // A bad value may be on any page, so that leaves the search.
        LogicConfigScreen next = problem ? new LogicConfigScreen(parent, form, preview, target, null, false, 0)
                : new LogicConfigScreen(parent, form, preview, target, query, onlyChanged, back);
        next.message = message;
        next.messageIsProblem = problem;
        to(next);
    }

    private void to(LogicConfigScreen next) {
        next.typing = typing;
        next.hudExample = hudExample;
        open(Minecraft.getInstance(), next);
    }

    /** A number shows as a slider, unless it isn't valid now or the player wants to type it. */
    private boolean slider(Row row) {
        return row.slides() && !typing.contains(row.key) && row.check(form.get(row.key)) != null;
    }

    private void toggleTyping(Row row) {
        if (!typing.remove(row.key)) {
            typing.add(row.key);
        }
        go(page);
    }

    /** The mouse wheel: changes the setting under the mouse, or turns the page over the page's name. False if there's nothing there. */
    boolean wheel(double mouseX, double mouseY, int steps) {
        if (steps == 0) {
            return false;
        }
        if (mouseY >= 18 && mouseY < 36 && Math.abs(mouseX - width / 2.0) < 110 && pageCount() > 1) {
            go(page - steps);
            return true;
        }
        int i = (int) Math.floor((mouseY - TOP) / ROW_H);
        if (i < 0 || i >= rows().size() || mouseX < left() || mouseX >= left() + LABEL_W + FIELD_W) {
            return false;
        }
        Row row = rows().get(i);
        String now = form.get(row.key);
        String then = row.kind == Kind.NUMBER ? row.nudge(now, steps)
                : row.kind == Kind.ON_OFF || row.kind == Kind.CHOICE ? row.next(now, -steps) : null;
        if (then == null) {
            return false;
        }
        form.set(row.key, then);
        message = null;
        for (Object[] o : refresh) {
            if (o[0] == row) {
                ((Runnable) o[1]).run();
            }
        }
        return true;
    }

    private void press(Row row) {
        form.begin();   // a theme button changes many settings: one step to undo
        try {
            row.press(form);
        } finally {
            form.end();
        }
        if (current(Minecraft.getInstance()) == this) {   // unless the button opened another screen
            go(page);
        }
    }

    /** Opens the presets (0.10.0). */
    public void pressPresets() {
        if (form.presets() != null) {
            openPresets(presetPage());
        }
    }

    private void openPresets(PresetPage presets) {
        open(Minecraft.getInstance(), new LogicPresetScreen(title.getString(), presets, null, said -> show(page, said, false)));
    }

    static void copy(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    static String pasted() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    private PresetPage presetPage() {
        return new PresetPage(form, LogicConfigScreen::text,
                row -> row.key.indexOf('.') >= 0 ? pageName(row) + ": " + label(row) : label(row), this::plainText);
    }

    /** Ctrl+Shift+C: all settings on the clipboard as a short text (0.11.0). */
    public void pressCopy() {
        if (form.presets() == null) {
            return;
        }
        PresetPage presets = presetPage();
        String text = presets.copy();
        if (text != null) {
            copy(text);
        }
        message = presets.message();
        messageIsProblem = presets.isProblem();
    }

    /** Ctrl+Shift+V: settings from the clipboard, with what they would change (0.11.0). */
    public void pressPaste() {
        if (form.presets() == null) {
            return;
        }
        PresetPage presets = presetPage();
        if (presets.paste(pasted())) {
            openPresets(presets);
        } else {
            message = presets.message();
            messageIsProblem = true;
        }
    }

    /** A value for a list of changes: the words on its button, or what is in its box. */
    private String plainText(Row row, String value) {
        String v = row.check(value);
        return v == null ? value : row.kind == Kind.ON_OFF || row.kind == Kind.CHOICE || v.isEmpty() && row.emptyKey() != null ? valueText(row, v) : v;
    }

    /** Opens the color picker for a color; every color tried there shows in the preview. */
    private void pick(Row row) {
        String before = form.get(row.key), start = form.shown(row.key);
        form.begin();   // every color tried in the picker is one step
        LogicColorScreen.Example example = preview == null ? null : (d, x0, y0, x1, y1) -> preview.draw(d, this, x0, y0, x1, y1);
        open(Minecraft.getInstance(), new LogicColorScreen(label(row), start,
                color -> form.set(row.key, color.equals(start) ? before : color), () -> {
            form.end();
            go(page);
        }, example));
    }

    /** Opens the screen where the player drags this HUD into place (0.9.0). False if this setting isn't a HUD's corner. */
    boolean place(Row row) {
        HudSpot.Keys keys = row == null ? null : form.hud(row);
        if (keys == null) {
            return false;
        }
        List<String> all = new ArrayList<>(java.util.Arrays.asList(keys.corner, keys.x, keys.y));
        if (keys.scale != null) {
            all.add(keys.scale);
        }
        List<String> were = new ArrayList<>();
        for (String key : all) {
            were.add(form.get(key));
        }
        HudSpot start = form.hudSpot(keys, false);
        form.begin();   // however long it is dragged around, it is one step to undo
        open(Minecraft.getInstance(), new LogicHudScreen(title.getString(), start, form.hudSpot(keys, true), spot -> {
            for (int i = 0; i < all.size(); i++) {
                form.set(all.get(i), were.get(i));   // back where it was means the same text as before, too
            }
            if (!spot.same(start)) {
                form.moveHud(keys, spot);
            }
        }, () -> {
            form.end();
            go(page);
        }, hudExample, keys.on != null && form.shown(keys.on).equals("false")));
        return true;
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
            show(form.pageOf(bad), text("logiclib.config.bad_value", what + ": \"" + value + "\" isn't " + bad.wanted(), what, value, bad.wanted()), true);
            return;
        }
        String problem = form.save();
        if (problem != null) {
            show(found == null ? page : back, problem, true);
            return;
        }
        onClose();
    }

    @Override
    public void onClose() {
        int n = form.unsaved();
        if (n > 0 && form.asksBeforeClosing() && !(asked && message != null)) {
            asked = true;
            message = n == 1 ? text("logiclib.config.unsaved_one", "1 change isn't saved. Cancel again to drop it.")
                    : text("logiclib.config.unsaved", n + " changes aren't saved. Cancel again to drop them.", n);
            messageIsProblem = true;
            return;
        }
        open(Minecraft.getInstance(), parent);
    }

    // ---- the file is edited while the screen is open (0.8.0) ----

    private long lastLook = System.currentTimeMillis();

    /** About once a second: shows what was edited in the file. What was changed on the screen stays. */
    private void followFile() {
        long now = System.currentTimeMillis();
        if (now - lastLook < 1000L) {
            return;
        }
        lastLook = now;
        List<Row> edited = form.catchUp();
        if (edited.isEmpty()) {
            return;
        }
        for (Object[] o : refresh) {
            if (edited.contains(o[0])) {
                ((Runnable) o[1]).run();
            }
        }
        message = edited.size() == 1 ? text("logiclib.config.edited_one", "Edited in the file: " + label(edited.get(0)), label(edited.get(0)))
                : text("logiclib.config.edited", edited.size() + " settings were edited in the file.", edited.size());
        messageIsProblem = false;
    }

    // ---- undo and reset one (0.7.0) ----

    /** Takes back the last change and shows its page. */
    public void pressUndo() {
        moved(form.undo(), "logiclib.config.undone", "Undone: ");
    }

    /** Does the last undone change again. */
    public void pressRedo() {
        moved(form.redo(), "logiclib.config.redone", "Done again: ");
    }

    private void moved(List<Row> changed, String key, String fallback) {
        if (changed.isEmpty()) {
            return;
        }
        Row row = changed.get(0);
        String what = changed.size() > 1 ? text("logiclib.config.found", changed.size() + " settings", changed.size()) : label(row);
        int target = page;
        boolean elsewhere = changed.size() == 1 && !rows().contains(row);
        if (elsewhere) {
            target = form.pageOf(row);
        }
        LogicConfigScreen next = elsewhere ? new LogicConfigScreen(parent, form, preview, target, null, false, 0)
                : new LogicConfigScreen(parent, form, preview, target, query, onlyChanged, back);
        next.message = text(key, fallback + what, what);
        to(next);
    }

    /** Right-click (or a click on the yellow mark): this setting back to its default. False if there's nothing to do there. */
    boolean resetAt(double mouseX, double mouseY, int button) {
        int i = (int) Math.floor((mouseY - TOP) / ROW_H);
        boolean mark = button == 0 && mouseX >= left() - 7 && mouseX < left();
        if (i < 0 || i >= rows().size() || !mark && (button != 1 || mouseX < left() || mouseX >= left() + LABEL_W + FIELD_W)) {
            return false;
        }
        Row row = rows().get(i);
        if (!form.reset(row.key)) {
            return false;
        }
        String what = label(row);
        show(page, text("logiclib.config.one_reset", what + " is back to its default.", what), false);
        return true;
    }

    /** Self-test: right-clicks this row. */
    boolean rightClick(String key) {
        for (int i = 0; i < rows().size(); i++) {
            if (rows().get(i).key.equals(key)) {
                return resetAt(left() + 10, TOP + i * ROW_H + 5, 1);
            }
        }
        return false;
    }

    /** Self-test: the text on the Save button. */
    String saveText() {
        labels();
        return saveButton.getMessage().getString();
    }

    /** Self-test: drags this row's slider (0 to 1). False if it isn't a slider here. */
    boolean slide(String key, double to) {
        for (Object[] o : sliders) {
            if (((Row) o[0]).key.equals(key)) {
                ((NumberSlider) o[1]).move(to);
                return true;
            }
        }
        return false;
    }

    /** Self-test: turns the wheel over this row. */
    boolean wheelOver(String key, int steps) {
        for (int i = 0; i < rows().size(); i++) {
            if (rows().get(i).key.equals(key)) {
                return wheel(left() + 10, TOP + i * ROW_H + 5, steps);
            }
        }
        return false;
    }

    /** Self-test: the ... button of a HUD's corner. */
    boolean pressPlace(String key) {
        return place(form.row(key));
    }

    /** Self-test: the # button of a number. */
    void pressTyping(String key) {
        toggleTyping(form.row(key));
    }

    /** Self-test: clicks this row's button, or types in its box. False if the row isn't on this page. */
    boolean use(String key, String typed) {
        for (Row row : rows()) {
            if (typed != null && row.key.equals(key) && slider(row)) {   // like the # button, then typing
                form.set(key, typed);
                return true;
            }
        }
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
        d.centered(d.fit(title.getString(), width - 144), width / 2, 5, 0xFFFFFF);
        if (found != null) {
            if (query == null) {
                d.centered(text("logiclib.config.only_changed", "Changed settings") + "  (" + (page + 1) + "/" + pageCount() + ")", width / 2, 23, 0xFFE08A);
            }
            if (found.isEmpty()) {
                d.centered(onlyChanged && (query == null || query.isEmpty()) ? text("logiclib.config.none_changed", "Everything is on its default.")
                        : text("logiclib.config.none_found", "No setting with that name."), width / 2, TOP + 20, 0x909090);
            }
        } else if (form.pages().size() > 1) {
            Page p = form.pages().get(page);
            d.centered(d.fit(text("config." + form.modId() + ".page." + p.key, SettingsForm.words(p.key)), 140)
                    + "  (" + (page + 1) + "/" + form.pages().size() + ")", width / 2, 23, 0xFFE08A);
        }
        if (found == null && !form.pages().isEmpty() && form.pages().get(page).noteKey != null) {
            d.centered(text(form.pages().get(page).noteKey, ""), width / 2, 33, 0x909090);
        }
        int x = left(), y = TOP;
        Row over = null;
        for (Row row : rows()) {
            boolean color = row.kind == Kind.COLOR;
            boolean changed = form.changed(row.key);
            if (changed) {
                d.fill(x - 4, y + 3, x - 2, y + 15, 0xFFFFD75E);
            }
            d.text(d.fit(rowLabel(row), LABEL_W - (color ? 20 : 6)), x, y + 5, changed ? 0xFFE9A8 : 0xFFFFFF, true);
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
        String tip = over != null ? tip(over, d) : query == null || found.isEmpty() ? ""
                : found.size() == 1 ? text("logiclib.config.found_one", "1 setting") : text("logiclib.config.found", found.size() + " settings", found.size());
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
        labels();
        followFile();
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
