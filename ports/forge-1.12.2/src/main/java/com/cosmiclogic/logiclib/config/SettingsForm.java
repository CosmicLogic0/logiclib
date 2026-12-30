package com.cosmiclogic.logiclib.config;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What a settings screen shows (0.3.0): pages of rows, the values being edited (as text) and how they are saved.
 * Plain Java, the same on every version; {@code client.LogicConfigScreen} draws it.
 *
 * <p>Most mods only need {@link #of(String, LogicConfig, Map)}, which makes one row per public field of the config.
 * A mod with its own way to store settings adds the pages itself:
 *
 * <pre>{@code
 * SettingsForm form = new SettingsForm("mymod")
 *     .page("colors", SettingsForm.color("outline", "#FFAA00"), SettingsForm.choice("style", "dots", "dots", "lines"))
 *     .page("limits", SettingsForm.number("range", 16, 1, 256, true))
 *     .onSave(values -> { ...write them...; return null; });
 * form.set("range", "32");
 * }</pre>
 *
 * Text comes from the mod's language file: {@code config.<modid>.<key>} (label), {@code config.<modid>.<key>.tip}
 * (description), {@code config.<modid>.<key>.<choice>} and {@code config.<modid>.page.<page>}. A missing one is made from
 * the key itself ("maxRange" becomes "Max range"), so a screen never shows raw keys.
 *
 * <p>Nothing is written until {@link #save()}; if one value isn't valid it is named and nothing is saved.
 */
public final class SettingsForm {

    public enum Kind { NUMBER, TEXT, ON_OFF, CHOICE, COLOR, BUTTON }

    /** The most rows an automatic page gets (fits the smallest Minecraft window). */
    public static final int ROWS = 7;

    /** One setting. */
    public static final class Row {
        public final String key;
        public final Kind kind;
        public final String def;
        /** The values a CHOICE row goes through. */
        public final List<String> choices;
        final double min, max;
        final boolean whole;
        private double step;
        private String emptyKey;
        private boolean hidden;
        private Function<SettingsForm, String> press, buttonText;

        private Row(String key, Kind kind, String def, List<String> choices, double min, double max, boolean whole) {
            this.key = key;
            this.kind = kind;
            this.def = def;
            this.choices = choices;
            this.min = min;
            this.max = max;
            this.whole = whole;
        }

        /** Lets the player leave this setting empty; {@code textKey} (a language key) says what empty means, like "Server default". */
        public Row orEmpty(String textKey) {
            emptyKey = textKey;
            return this;
        }

        /** Never copied as text and never pasted (0.11.0): a password, a token, a path on this computer. */
        public Row keepPrivate() {
            hidden = true;
            return this;
        }

        public boolean isPrivate() {
            return hidden || kind == Kind.BUTTON;
        }

        /** The language key for an empty value, or null if this setting can't be empty. */
        public String emptyKey() {
            return emptyKey;
        }

        /** The value cleaned up ("20.0" to "20", "ffaa00" to "#FFAA00"), or null if it isn't valid. */
        public String check(String value) {
            String v = value == null ? "" : value.trim();
            if (v.isEmpty() && emptyKey != null) {
                return "";
            }
            switch (kind) {
                case NUMBER:
                    try {
                        BigDecimal n = new BigDecimal(v.replace(',', '.'));
                        double d = n.doubleValue();
                        if (d < min || d > max || Double.isInfinite(d) || (whole && n.stripTrailingZeros().scale() > 0)) {
                            return null;
                        }
                        return n.signum() == 0 ? "0" : n.stripTrailingZeros().toPlainString();
                    } catch (NumberFormatException e) {
                        return null;
                    }
                case ON_OFF:
                    return v.equalsIgnoreCase("true") ? "true" : v.equalsIgnoreCase("false") ? "false" : null;
                case CHOICE:
                    for (String c : choices) {
                        if (c.equalsIgnoreCase(v)) {
                            return c;
                        }
                    }
                    return null;
                case COLOR:
                    return color(v);
                default:
                    return value == null ? "" : value;
            }
        }

        /** What this setting accepts, for the message when a value isn't valid. */
        public String wanted() {
            switch (kind) {
                case NUMBER:
                    String n = whole ? "a whole number" : "a number";
                    boolean low = !Double.isInfinite(min) && min > -1e9, high = !Double.isInfinite(max) && max < 1e9;
                    return low && high ? n + " from " + number(min) + " to " + number(max)
                            : low ? n + ", " + number(min) + " or more" : high ? n + ", " + number(max) + " or less" : n;
                case ON_OFF:
                    return "true or false";
                case CHOICE:
                    return "one of " + String.join(", ", choices);
                case COLOR:
                    return "a color like #FFAA00";
                default:
                    return "text";
            }
        }

        /** The value a setting starts with: empty where that is allowed, else its default. */
        String start() {
            return emptyKey != null ? "" : def;
        }

        /** The lowest and highest number, or null if this isn't a number or one of the ends is open (0.5.0). */
        public String[] limits() {
            return kind == Kind.NUMBER && Math.abs(min) < 1e9 && Math.abs(max) < 1e9 ? new String[]{number(min), number(max)} : null;
        }

        /** How far one step of the slider or the mouse wheel goes (0.6.0). Without it: 1, or about a hundredth of the range. */
        public Row step(double step) {
            if (!(step > 0) || whole && step != Math.rint(step)) {
                throw new IllegalArgumentException(key + ": a step of " + step);
            }
            this.step = step;
            return this;
        }

        /** The step in use (0.6.0). */
        public double step() {
            if (step > 0) {
                return step;
            }
            if (whole || limits() == null) {
                return whole ? 1 : 0.1;
            }
            double about = (max - min) / 100, ten = Math.pow(10, Math.floor(Math.log10(about) + 1e-9));
            return !(about > 0) ? 0.1 : about / ten >= 5 - 1e-9 ? 5 * ten : ten;
        }

        /** True for a number that is easy to pick with a slider: it has both limits and not too many steps (0.6.0). */
        public boolean slides() {
            return limits() != null && emptyKey == null && max > min && (max - min) / step() <= 1000;
        }

        /** Where a value is between the lowest (0) and highest (1) number (0.6.0). */
        public double position(String value) {
            String v = check(value);
            return v == null || v.isEmpty() || !(max > min) ? 0 : (Double.parseDouble(v) - min) / (max - min);
        }

        /** The value at a place between the lowest (0) and highest (1) number, on a whole step (0.6.0). */
        public String at(double position) {
            double p = Math.max(0, Math.min(1, position));
            return p >= 1 ? number(max) : onStep(BigDecimal.valueOf(Math.round(p * (max - min) / step())));
        }

        /** The value so many steps up (or down), never past the limits (0.6.0). Something that isn't a number starts at the default. */
        public String nudge(String value, int steps) {
            String now = check(value);
            if (now == null || now.isEmpty()) {
                now = def;
            }
            BigDecimal to = new BigDecimal(now).add(BigDecimal.valueOf(step()).multiply(BigDecimal.valueOf(steps)));
            if (to.doubleValue() <= min || to.doubleValue() >= max) {
                return number(to.doubleValue() <= min ? min : max);
            }
            return plain(to);
        }

        private String onStep(BigDecimal steps) {
            BigDecimal v = BigDecimal.valueOf(min).add(BigDecimal.valueOf(step()).multiply(steps));
            return v.doubleValue() >= max ? number(max) : plain(v);
        }

        /** The value after this one, for on/off and choice buttons (empty comes first where it is allowed). */
        public String next(String value) {
            return next(value, 1);
        }

        /** Like {@link #next(String)}, any number of values further or back (0.6.0). */
        public String next(String value, int steps) {
            List<String> all = new ArrayList<>();
            if (emptyKey != null) {
                all.add("");
            }
            all.addAll(kind == Kind.ON_OFF ? Arrays.asList("true", "false") : choices);
            String now = check(value);
            return all.get(Math.floorMod(all.indexOf(now == null ? "" : now) + steps, all.size()));
        }

        /** BUTTON rows: the language key of the text on the button. */
        public String buttonText(SettingsForm form) {
            return buttonText == null ? key : buttonText.apply(form);
        }

        /** BUTTON rows: does what the button does. */
        public void press(SettingsForm form) {
            if (press != null) {
                press.apply(form);
            }
        }
    }

    /** One page of rows. */
    public static final class Page {
        public final String key;
        public final List<Row> rows;
        /** Language key of a small line under the title, or null. */
        public final String noteKey;

        Page(String key, String noteKey, List<Row> rows) {
            this.key = key;
            this.noteKey = noteKey;
            this.rows = Collections.unmodifiableList(rows);
        }
    }

    // ---- rows ----

    public static Row number(String key, double def, double min, double max, boolean whole) {
        return new Row(key, Kind.NUMBER, number(def), Collections.<String>emptyList(), min, max, whole);
    }

    public static Row onOff(String key, boolean def) {
        return new Row(key, Kind.ON_OFF, String.valueOf(def), Collections.<String>emptyList(), 0, 0, false);
    }

    public static Row text(String key, String def) {
        return new Row(key, Kind.TEXT, def == null ? "" : def, Collections.<String>emptyList(), 0, 0, false);
    }

    public static Row choice(String key, String def, String... choices) {
        return new Row(key, Kind.CHOICE, def, Collections.unmodifiableList(Arrays.asList(choices.clone())), 0, 0, false);
    }

    /** A color as #RRGGBB, with a swatch next to it. */
    public static Row color(String key, String def) {
        return new Row(key, Kind.COLOR, def, Collections.<String>emptyList(), 0, 0, false);
    }

    /** A button that isn't a setting (a theme picker, "Open controls"). {@code textKey} gives the text on it. */
    public static Row button(String key, Function<SettingsForm, String> textKey, java.util.function.Consumer<SettingsForm> press) {
        Row r = new Row(key, Kind.BUTTON, "", Collections.<String>emptyList(), 0, 0, false);
        r.buttonText = textKey;
        r.press = f -> {
            press.accept(f);
            return null;
        };
        return r;
    }

    // ---- the form ----

    private final String modId;
    private final List<Page> pages = new ArrayList<>();
    private final Map<String, Row> rows = new LinkedHashMap<>();
    private final Map<String, String> values = new LinkedHashMap<>();
    private Function<Map<String, String>, String> save = v -> null;

    public SettingsForm(String modId) {
        this.modId = modId;
    }

    public SettingsForm page(String key, Row... rows) {
        return page(key, null, rows);
    }

    /** A page with a small line under its title ({@code noteKey}: a language key). */
    public SettingsForm page(String key, String noteKey, Row... rows) {
        for (Row r : rows) {
            if (this.rows.put(r.key, r) != null) {
                throw new IllegalArgumentException("two settings are called " + r.key);
            }
            if (r.kind != Kind.BUTTON) {
                values.put(r.key, r.start());
            }
        }
        pages.add(new Page(key, noteKey, Arrays.asList(rows.clone())));
        return this;
    }

    /** Writes the (already checked) values. Returns null when saved, else what went wrong. */
    public SettingsForm onSave(Function<Map<String, String>, String> save) {
        this.save = save;
        return this;
    }

    /** Runs after a successful save, for example to tell the server. */
    public SettingsForm afterSave(Runnable run) {
        Function<Map<String, String>, String> before = save;
        save = v -> {
            String problem = before.apply(v);
            if (problem == null) {
                run.run();
            }
            return problem;
        };
        return this;
    }

    public String modId() {
        return modId;
    }

    public List<Page> pages() {
        return Collections.unmodifiableList(pages);
    }

    /** Every row, buttons too. */
    java.util.Collection<Row> rows() {
        return rows.values();
    }

    public Row row(String key) {
        return rows.get(key);
    }

    /** The text being edited, as the player typed it. */
    public String get(String key) {
        String v = values.get(key);
        return v == null ? "" : v;
    }

    public SettingsForm set(String key, String value) {
        if (!values.containsKey(key)) {
            throw new IllegalArgumentException("no setting called " + key);
        }
        change(key, value == null ? "" : value);
        return this;
    }

    // ---- where a HUD is (0.9.0) ----

    private final Map<String, HudSpot.Keys> huds = new LinkedHashMap<>();

    /**
     * Says which settings are the place of a HUD, so the player can drag it there. Only needed if their names don't show it:
     * hudCorner with hudOffsetX and hudOffsetY (or hudX and hudY), hudScale and hudEnabled are found by themselves.
     * {@code scale} and {@code on} may be null.
     */
    public SettingsForm hud(String corner, String x, String y, String scale, String on) {
        for (String key : new String[]{corner, x, y, scale, on}) {
            if (key != null && !values.containsKey(key)) {
                throw new IllegalArgumentException("no setting called " + key);
            }
        }
        huds.put(corner, new HudSpot.Keys(corner, x, y, scale, on));
        return this;
    }

    /** The settings of the HUD whose corner this row is, or null. */
    public HudSpot.Keys hud(Row row) {
        HudSpot.Keys k = huds.get(row.key);
        return k != null ? k : HudSpot.find(this, row);
    }

    /** Where that HUD is now, or by default. */
    public HudSpot hudSpot(HudSpot.Keys keys, boolean byDefault) {
        return HudSpot.read(this, keys, byDefault);
    }

    /** Puts it somewhere else: writes its settings (not saved yet). */
    public void moveHud(HudSpot.Keys keys, HudSpot to) {
        HudSpot.write(this, keys, to);
    }

    // ---- undo and what isn't saved yet (0.7.0) ----

    /** Changes that are undone together: what each setting was and what it became. */
    private static final class Step {
        final Map<String, String> before = new LinkedHashMap<>();
        final Map<String, String> after = new LinkedHashMap<>();
        long time;
    }

    /** How many steps can be undone. */
    private static final int STEPS = 100;

    private final List<Step> undo = new ArrayList<>();
    private final List<Step> redo = new ArrayList<>();
    private Map<String, String> saved = new LinkedHashMap<>();
    /** The step that every change belongs to until {@link #end()}, or null. */
    private Step open;
    private int depth;
    private boolean askFirst = true;

    private void change(String key, String value) {
        String old = values.put(key, value);
        if (value.equals(old)) {
            return;
        }
        redo.clear();
        Step step = open;
        if (step == null) {
            // Typing a word or dragging a slider is one step, not one for every letter.
            Step last = undo.isEmpty() ? null : undo.get(undo.size() - 1);
            long now = System.currentTimeMillis();
            step = last != null && last.after.size() == 1 && last.after.containsKey(key) && now - last.time < 1000 ? last : new Step();
            step.time = now;
            if (step != last) {
                add(step);
            }
        }
        if (!step.before.containsKey(key)) {
            step.before.put(key, old == null ? "" : old);
        }
        step.after.put(key, value);
        if (step != open && step.before.equals(step.after)) {
            undo.remove(step);   // back where it was: nothing to undo
        }
    }

    private void add(Step step) {
        undo.add(step);
        if (undo.size() > STEPS) {
            undo.remove(0);
        }
    }

    /** Everything changed until {@link #end()} is one step for {@link #undo()}. For buttons that change several settings. */
    public void begin() {
        if (depth++ == 0) {
            open = new Step();
        }
    }

    public void end() {
        if (depth > 0 && --depth == 0) {
            Step step = open;
            open = null;
            if (!step.before.equals(step.after)) {
                add(step);
            }
        }
    }

    /** The values as they are now count as saved, and there's nothing to undo. The screen calls this when it is opened. */
    public void remember() {
        saved = new LinkedHashMap<>(values);
        undo.clear();
        redo.clear();
        open = null;
        depth = 0;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    /** Takes back the last change. Returns the settings that are different now (nothing if there was nothing to undo). */
    public List<Row> undo() {
        return travel(undo, redo, true);
    }

    /** Does the last undone change again. */
    public List<Row> redo() {
        return travel(redo, undo, false);
    }

    private List<Row> travel(List<Step> from, List<Step> to, boolean back) {
        List<Row> out = new ArrayList<>();
        if (!from.isEmpty()) {
            Step step = from.remove(from.size() - 1);
            step.time = 0;   // the next change is a step of its own
            to.add(step);
            for (Map.Entry<String, String> e : (back ? step.before : step.after).entrySet()) {
                if (!e.getValue().equals(values.put(e.getKey(), e.getValue()))) {
                    out.add(rows.get(e.getKey()));
                }
            }
        }
        return out;
    }

    /** One setting back to its default (empty where that is allowed). False if it was there already. */
    public boolean reset(String key) {
        Row r = rows.get(key);
        if (r == null || !changed(key)) {
            return false;
        }
        begin();
        change(key, r.start());
        end();
        return true;
    }

    /** What this setting was when the screen was opened or last saved. */
    public String saved(String key) {
        String v = saved.get(key);
        return v == null ? get(key) : v;
    }

    /** True if this setting was changed and not saved yet. */
    public boolean unsaved(String key) {
        Row r = rows.get(key);
        if (r == null || r.kind == Kind.BUTTON || get(key).equals(saved(key))) {
            return false;
        }
        String now = r.check(get(key)), then = r.check(saved(key));
        return now == null || !now.equals(then);
    }

    /** How many settings were changed and not saved yet. */
    public int unsaved() {
        int n = 0;
        for (String key : rows.keySet()) {
            n += unsaved(key) ? 1 : 0;
        }
        return n;
    }

    /** Cancel asks before it throws away changes, unless this is set to false. */
    public SettingsForm askBeforeClosing(boolean ask) {
        askFirst = ask;
        return this;
    }

    public boolean asksBeforeClosing() {
        return askFirst;
    }

    /** The value if it is valid, else the default. For previews, which must draw something while the player types. */
    public String shown(String key) {
        Row r = rows.get(key);
        String ok = r == null ? null : r.check(values.get(key));
        return ok == null || ok.isEmpty() && r.emptyKey != null ? r == null ? "" : r.def : ok;
    }

    /** True if this setting isn't on its default; a value that isn't valid counts too (0.5.0). */
    public boolean changed(String key) {
        Row r = rows.get(key);
        if (r == null || r.kind == Kind.BUTTON) {
            return false;
        }
        String now = r.check(values.get(key)), def = r.check(r.start());
        return now == null || !now.equals(def == null ? r.start() : def);
    }

    /** How many settings aren't on their default (0.5.0). */
    public int changed() {
        int n = 0;
        for (String key : rows.keySet()) {
            n += changed(key) ? 1 : 0;
        }
        return n;
    }

    /** The page a row is on (0.5.0). */
    public int pageOf(Row row) {
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).rows.contains(row)) {
                return i;
            }
        }
        return 0;
    }

    /**
     * The settings that have every typed word somewhere in their texts, best first (0.5.0): the name starts with it, the
     * name has it, then the rest (description, page, choices, key). Nothing typed finds everything, in the usual order.
     *
     * @param name the name the player sees
     * @param more everything else the player may look for
     */
    public List<Row> find(String typed, Function<Row, String> name, Function<Row, String> more) {
        String q = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        List<List<Row>> groups = Arrays.<List<Row>>asList(new ArrayList<Row>(), new ArrayList<Row>(), new ArrayList<Row>());
        for (Row r : rows.values()) {
            String n = String.valueOf(name.apply(r)).toLowerCase(Locale.ROOT);
            String all = n + " " + words(r.key).toLowerCase(Locale.ROOT) + " " + r.key.toLowerCase(Locale.ROOT) + " "
                    + String.valueOf(more.apply(r)).toLowerCase(Locale.ROOT);
            boolean fits = true, inName = true;
            for (String word : q.split("\\s+")) {
                fits &= all.contains(word);
                inName &= n.contains(word);
            }
            if (fits) {
                groups.get(n.startsWith(q) ? 0 : inName ? 1 : 2).add(r);
            }
        }
        List<Row> out = new ArrayList<>();
        for (List<Row> g : groups) {
            out.addAll(g);
        }
        return out;
    }

    /** Every setting back to its default (empty where that is allowed). Not written until {@link #save()}. */
    public void reset() {
        begin();
        for (Row r : rows.values()) {
            if (r.kind != Kind.BUTTON) {
                change(r.key, r.start());
            }
        }
        end();
    }

    /** The first setting whose value isn't valid, or null if all are fine. */
    public Row firstProblem() {
        for (Row r : rows.values()) {
            if (r.kind != Kind.BUTTON && r.check(values.get(r.key)) == null) {
                return r;
            }
        }
        return null;
    }

    /** Checks every value and writes them. Returns null when saved, else what is wrong (then nothing was written). */
    public String save() {
        Row bad = firstProblem();
        if (bad != null) {
            return words(bad.key) + ": \"" + get(bad.key) + "\" isn't " + bad.wanted();
        }
        Map<String, String> clean = clean(), before = unsaved() > 0 ? new LinkedHashMap<>(saved) : null;
        String problem = save.apply(clean);
        if (problem == null) {
            if (before != null && presets != null) {
                presets.keep(before);
            }
            values.putAll(clean);
            remember();
        }
        return problem;
    }

    /** Every value cleaned up; only call it when there is no {@link #firstProblem()}. */
    Map<String, String> clean() {
        Map<String, String> clean = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : values.entrySet()) {
            clean.put(e.getKey(), rows.get(e.getKey()).check(e.getValue()));
        }
        return clean;
    }

    // ---- many values at once, and presets (0.10.0) ----

    /** One setting that would get another value. */
    public static final class Change {
        public final Row row;
        public final String from, to;

        Change(Row row, String from, String to) {
            this.row = row;
            this.from = from;
            this.to = to;
        }
    }

    /** All settings as they are on the screen now, as a short text to share (0.11.0). Null while a value isn't valid. */
    public String copy() {
        return firstProblem() != null ? null : SettingsText.write(this, clean());
    }

    private final List<Presets.Preset> modPresets = new ArrayList<>();
    private Presets presets;
    private boolean noPresets;

    /** What {@link #fill} would change. Settings that aren't here, and values they don't accept, are left out. */
    public List<Change> changesTo(Map<String, String> to) {
        List<Change> out = new ArrayList<>();
        for (Row r : rows.values()) {
            String then = r.kind == Kind.BUTTON || !to.containsKey(r.key) ? null : r.check(to.get(r.key)), now = get(r.key);
            if (then != null && !then.equals(r.check(now))) {
                out.add(new Change(r, now, then));
            }
        }
        return out;
    }

    /** How many of these can't be used: settings that aren't here, or values they don't accept. */
    public int leftOut(Map<String, String> to) {
        int n = 0;
        for (Map.Entry<String, String> e : to.entrySet()) {
            Row r = rows.get(e.getKey());
            n += r == null || r.kind == Kind.BUTTON || r.check(e.getValue()) == null ? 1 : 0;
        }
        return n;
    }

    /** Fills in many values as one step to undo; everything else stays. Not written until {@link #save()}. Returns what changed. */
    public List<Change> fill(Map<String, String> to) {
        List<Change> changes = changesTo(to);
        begin();
        for (Change c : changes) {
            change(c.row.key, c.to);
        }
        end();
        return changes;
    }

    /**
     * A preset that comes with the mod: {@code preset("simple", "hudEnabled", "false", "range", "16")}. Settings that aren't
     * named stay as the player has them. Its name is the language key {@code config.<modid>.preset.<key>}.
     */
    public SettingsForm preset(String key, String... settings) {
        Map<String, String> v = new LinkedHashMap<>();
        for (int i = 0; i + 1 < settings.length; i += 2) {
            Row r = rows.get(settings[i]);
            if (r == null || r.kind == Kind.BUTTON || r.check(settings[i + 1]) == null) {
                throw new IllegalArgumentException("preset " + key + ": no setting " + settings[i] + " that can be " + settings[i + 1]);
            }
            v.put(r.key, r.check(settings[i + 1]));
        }
        if (v.isEmpty() || settings.length % 2 != 0) {
            throw new IllegalArgumentException("preset " + key + " needs pairs of a setting and its value");
        }
        modPresets.add(new Presets.Preset(Presets.Kind.MOD, key, 0, v, null));
        return this;
    }

    List<Presets.Preset> modPresets() {
        return modPresets;
    }

    /** No Presets button for this form. */
    public SettingsForm withoutPresets() {
        noPresets = true;
        presets = null;
        return this;
    }

    /** Where presets are kept; the settings screen sets this to {@code config/logiclib-presets} by itself. */
    public SettingsForm presetsIn(java.nio.file.Path folder) {
        if (!noPresets && presets == null && !values.isEmpty()) {
            presets = new Presets(this, folder);
        }
        return this;
    }

    /** The presets of this form, or null if it has none. */
    public Presets presets() {
        return presets;
    }

    // ---- somebody edits the file while the screen is open (0.8.0) ----

    private Supplier<Map<String, String>> edits = () -> null;
    private Supplier<List<String>> problems = Collections::emptyList;

    /**
     * Lets the screen follow a file that is edited elsewhere: {@code edits} is asked about once a second for the values
     * in the file, and answers null while nothing changed. {@link #of} does this by itself.
     */
    public SettingsForm follow(Supplier<Map<String, String>> edits) {
        this.edits = edits;
        return this;
    }

    /** What the screen says when it opens, like settings in the file that weren't valid. */
    public SettingsForm problems(Supplier<List<String>> problems) {
        this.problems = problems;
        return this;
    }

    public List<String> problems() {
        return problems.get();
    }

    /** Takes over what was edited in the file. What the player already changed on the screen stays. Returns the settings that are different now. */
    public List<Row> catchUp() {
        Map<String, String> file = edits.get();
        List<Row> out = new ArrayList<>();
        if (file == null) {
            return out;
        }
        for (Map.Entry<String, String> e : file.entrySet()) {
            Row r = rows.get(e.getKey());
            if (r == null || !values.containsKey(r.key) || e.getValue().equals(saved(r.key))) {
                continue;
            }
            if (!unsaved(r.key)) {
                values.put(r.key, e.getValue());
                out.add(r);
            }
            saved.put(r.key, e.getValue());
        }
        return out;
    }

    // ---- from a LogicConfig ----

    /**
     * One row per public field of the config, in the order they are written in the class: numbers, on/off, text, choices
     * (enums) and colors (a String whose default looks like #RRGGBB). A field that is itself a class of settings gets its
     * own page. Lists and maps are left out; they stay in the file.
     *
     * @param limits lowest and highest number per field, for fields without {@link LogicConfig.Range}; may be null
     */
    public static SettingsForm of(String modId, LogicConfig<?> config, Map<String, int[]> limits) {
        SettingsForm form = new SettingsForm(modId);
        Object defaults = config.newDefaults();
        Map<String, Field[]> paths = new LinkedHashMap<>();
        form.addFields("general", new Field[0], config.get(), defaults, limits, paths);
        form.problems(config::problems);
        form.follow(() -> {
            Object file = config.editedOnDisk() ? config.peek() : null;
            Map<String, String> texts = new LinkedHashMap<>();
            for (Map.Entry<String, Field[]> e : paths.entrySet()) {
                try {
                    Object at = file == null ? config.get() : file;
                    for (Field step : e.getValue()) {
                        at = at == null ? null : step.get(at);
                    }
                    if (at != null) {
                        texts.put(e.getKey(), text(at));
                    }
                } catch (ReflectiveOperationException | RuntimeException skip) {
                    // that one stays as it is on the screen
                }
            }
            return texts;
        });
        form.onSave(values -> {
            if (config.editedOnDisk() && config.peek() != null) {
                config.load();   // lists and other things that aren't on the screen may have been edited in the file
            }
            for (Map.Entry<String, Field[]> e : paths.entrySet()) {
                try {
                    write(config.get(), e.getValue(), values.get(e.getKey()));
                } catch (ReflectiveOperationException | RuntimeException x) {
                    return words(e.getKey()) + ": " + x;
                }
            }
            config.save();
            config.tellListeners();
            return null;
        });
        return form;
    }

    private void addFields(String page, Field[] path, Object now, Object defaults, Map<String, int[]> limits, Map<String, Field[]> paths) {
        List<Row> found = new ArrayList<>();
        Map<String, String> texts = new LinkedHashMap<>();
        List<Runnable> groups = new ArrayList<>();
        String prefix = path.length == 0 ? "" : page + ".";
        for (Field f : fields(defaults.getClass())) {
            String key = prefix + f.getName();
            try {
                f.setAccessible(true);
                Object def = f.get(defaults), value = f.get(now);
                Field[] here = Arrays.copyOf(path, path.length + 1);
                here[path.length] = f;
                Row r = row(key, f, def, limits == null ? null : limits.get(key));
                if (r != null) {
                    found.add(r);
                    texts.put(key, text(value == null ? def : value));
                    paths.put(key, here);
                } else if (path.length == 0 && def != null && value != null && isGroup(f.getType())) {
                    groups.add(() -> addFields(f.getName(), here, value, def, limits, paths));
                }
            } catch (ReflectiveOperationException | RuntimeException skip) {
                // A field that can't be read stays out of the screen; the file still has it.
            }
        }
        for (int i = 0; i < found.size(); i += ROWS) {
            List<Row> part = found.subList(i, Math.min(found.size(), i + ROWS));
            page(page, part.toArray(new Row[0]));
        }
        values.putAll(texts);
        for (Runnable g : groups) {
            g.run();
        }
    }

    private static List<Field> fields(Class<?> type) {
        List<Field> out = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            List<Field> here = new ArrayList<>();
            for (Field f : c.getDeclaredFields()) {
                int m = f.getModifiers();
                if (Modifier.isPublic(m) && !Modifier.isStatic(m) && !Modifier.isFinal(m) && !Modifier.isTransient(m) && !f.isSynthetic()) {
                    here.add(f);
                }
            }
            out.addAll(0, here);
        }
        return out;
    }

    private static boolean isGroup(Class<?> c) {
        return LogicConfig.isGroup(c) && !c.isPrimitive() && !c.isEnum() && !c.isArray();
    }

    private static Row row(String key, Field f, Object def, int[] limit) {
        Class<?> t = f.getType();
        if (t == boolean.class) {
            return onOff(key, (Boolean) def);
        }
        if (t == String.class) {
            return def != null && ((String) def).startsWith("#") && color((String) def) != null ? color(key, color((String) def)) : text(key, (String) def);
        }
        if (t.isEnum() && def != null) {
            Object[] all = t.getEnumConstants();
            String[] names = new String[all.length];
            for (int i = 0; i < all.length; i++) {
                names[i] = ((Enum<?>) all[i]).name();
            }
            return choice(key, ((Enum<?>) def).name(), names);
        }
        boolean whole = t == int.class || t == long.class || t == short.class || t == byte.class;
        if (!whole && t != double.class && t != float.class) {
            return null;
        }
        double min = t == int.class ? Integer.MIN_VALUE : t == short.class ? Short.MIN_VALUE : t == byte.class ? Byte.MIN_VALUE
                : whole ? -9e15 : Double.NEGATIVE_INFINITY;
        double max = t == int.class ? Integer.MAX_VALUE : t == short.class ? Short.MAX_VALUE : t == byte.class ? Byte.MAX_VALUE
                : whole ? 9e15 : Double.POSITIVE_INFINITY;
        LogicConfig.Range range = f.getAnnotation(LogicConfig.Range.class);
        if (range != null) {
            min = Math.max(min, range.min());
            max = Math.min(max, range.max());
        }
        if (limit != null && limit.length == 2) {
            min = Math.max(min, limit[0]);
            max = Math.min(max, limit[1]);
        }
        return new Row(key, Kind.NUMBER, text(def), Collections.<String>emptyList(), min, max, whole);
    }

    private static String text(Object value) {
        if (value instanceof Enum) {
            return ((Enum<?>) value).name();
        }
        return value instanceof Number ? new BigDecimal(value.toString()).signum() == 0 ? "0"
                : new BigDecimal(value.toString()).stripTrailingZeros().toPlainString() : value == null ? "" : value.toString();
    }

    private static void write(Object target, Field[] path, String text) throws ReflectiveOperationException {
        for (int i = 0; i < path.length - 1; i++) {
            target = path[i].get(target);
        }
        Field f = path[path.length - 1];
        Class<?> t = f.getType();
        if (t == boolean.class) {
            f.setBoolean(target, Boolean.parseBoolean(text));
        } else if (t == String.class) {
            f.set(target, text);
        } else if (t.isEnum()) {
            for (Object c : t.getEnumConstants()) {
                if (((Enum<?>) c).name().equals(text)) {
                    f.set(target, c);
                }
            }
        } else {
            BigDecimal n = new BigDecimal(text);
            Object box = Array.newInstance(t, 1);   // turns the number into exactly the field's type
            if (t == double.class) {
                Array.setDouble(box, 0, n.doubleValue());
            } else if (t == float.class) {
                Array.setFloat(box, 0, n.floatValue());
            } else if (t == long.class) {
                Array.setLong(box, 0, n.longValueExact());
            } else if (t == int.class) {
                Array.setInt(box, 0, n.intValueExact());
            } else if (t == short.class) {
                Array.setShort(box, 0, n.shortValueExact());
            } else {
                Array.setByte(box, 0, n.byteValueExact());
            }
            f.set(target, Array.get(box, 0));
        }
    }

    // ---- text helpers ----

    /** "#RRGGBB" in capitals, or null if this isn't a color. The # may be left out. */
    public static String color(String text) {
        String v = text == null ? "" : text.trim();
        if (v.startsWith("#")) {
            v = v.substring(1);
        }
        return v.matches("[0-9a-fA-F]{6}") ? "#" + v.toUpperCase(Locale.ROOT) : null;
    }

    /** A color as a number (0xRRGGBB); 0xFFFFFF if the text isn't one. */
    public static int rgb(String text) {
        String c = color(text);
        return c == null ? 0xFFFFFF : Integer.parseInt(c.substring(1), 16);
    }

    /** "maxRange", "max_range" and "MAX_RANGE" become "Max range"; only the part after the last dot counts. */
    public static String words(String key) {
        String k = key.substring(key.lastIndexOf('.') + 1);
        if (k.equals(k.toUpperCase(Locale.ROOT))) {
            k = k.toLowerCase(Locale.ROOT);
        }
        k = k.replace('_', ' ').replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT).trim();
        return k.isEmpty() ? key : Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    private static String plain(BigDecimal n) {
        return n.signum() == 0 ? "0" : n.stripTrailingZeros().toPlainString();
    }

    private static String number(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : BigDecimal.valueOf(d).toPlainString();
    }
}
