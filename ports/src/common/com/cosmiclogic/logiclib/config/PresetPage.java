package com.cosmiclogic.logiclib.config;

import com.cosmiclogic.logiclib.config.Presets.Kind;
import com.cosmiclogic.logiclib.config.Presets.Preset;
import com.cosmiclogic.logiclib.config.SettingsForm.Change;
import com.cosmiclogic.logiclib.config.SettingsForm.Row;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * What the screen with the presets shows and does (0.10.0). Plain Java, the same on every version;
 * {@code client.LogicPresetScreen} draws it.
 */
public final class PresetPage {

    /** Looks up a text: language key, text to use without a translation, what goes in it. */
    public interface Texts {
        String get(String key, String fallback, Object... args);
    }

    /** Presets in the list at once. */
    public static final int ROWS = 7;

    private final SettingsForm form;
    private final Presets presets;
    private final Texts texts;
    private final Function<Row, String> label;
    private final BiFunction<Row, String, String> value;
    private List<Preset> all;
    private Preset selected;
    private int page;
    private String message, asked;
    private boolean problem;

    /**
     * @param label a setting's name as the player knows it
     * @param value one of its values as the player knows it
     */
    public PresetPage(SettingsForm form, Texts texts, Function<Row, String> label, BiFunction<Row, String, String> value) {
        this.form = form;
        this.presets = form.presets();
        this.texts = texts;
        this.label = label;
        this.value = value;
        this.all = presets.list();
    }

    // ---- the list ----

    public int pages() {
        return Math.max(1, (all.size() + ROWS - 1) / ROWS);
    }

    public int page() {
        return page;
    }

    public void go(int target) {
        page = Math.floorMod(target, pages());
    }

    /** The presets on this page of the list. */
    public List<Preset> rows() {
        int from = Math.min(all.size(), page * ROWS);
        return all.subList(from, Math.min(all.size(), from + ROWS));
    }

    public Preset selected() {
        return selected;
    }

    public void select(Preset p) {
        selected = p;
        say(null, false);
    }

    /** The name the player sees. */
    public String name(Preset p) {
        return p.kind == Kind.OWN ? p.name : p.kind == Kind.LAST ? texts.get("logiclib.preset.last", "Before the last Save")
                : texts.get("config." + form.modId() + ".preset." + p.name, SettingsForm.words(p.name));
    }

    /** True if the settings are exactly this preset now. */
    public boolean inUse(Preset p) {
        return form.changesTo(p.values).isEmpty() && form.leftOut(p.values) < p.values.size();
    }

    /** What to write in the name box: the selected preset's name, else one that is free. */
    public String suggest() {
        if (selected != null && selected.kind == Kind.OWN) {
            return selected.name;
        }
        for (int i = 1; ; i++) {
            String n = texts.get("logiclib.preset.new", "Preset " + i, i);
            if (i > 999 || presets.find(n) == null) {
                return n;
            }
        }
    }

    /** The lines about the selected preset: where it's from, then every setting it would change. At most {@code most} lines. */
    public List<String> about(int most) {
        List<String> out = new ArrayList<>();
        if (selected == null) {
            out.add(all.isEmpty() ? texts.get("logiclib.preset.none", "No presets yet. Type a name below and press Save as.")
                    : texts.get("logiclib.preset.pick", "Pick one to see what it changes."));
            return out;
        }
        out.add(selected.kind == Kind.MOD ? texts.get("logiclib.preset.of_mod", "Comes with the mod")
                : selected.time <= 0 ? texts.get("logiclib.preset.own", "Your preset")
                : when(selected.time));
        List<Change> changes = form.changesTo(selected.values);
        int n = changes.size(), unknown = form.leftOut(selected.values);
        out.add(n == 0 ? texts.get("logiclib.preset.same", "These are your settings now.")
                : n == 1 ? texts.get("logiclib.preset.changes_one", "Changes 1 setting:") : texts.get("logiclib.preset.changes", "Changes " + n + " settings:", n));
        int room = most - out.size() - (unknown > 0 ? 1 : 0);
        for (int i = 0; i < n; i++) {
            if (i == room - 1 && n > room) {
                out.add(texts.get("logiclib.preset.more", "and " + (n - i) + " more", n - i));
                break;
            }
            Change c = changes.get(i);
            out.add(label.apply(c.row) + ": " + shown(c.row, c.from) + " > " + shown(c.row, c.to));
        }
        if (unknown > 0) {
            out.add(texts.get("logiclib.preset.left_out", unknown + " left out: not in this version", unknown));
        }
        return out;
    }

    private String when(long time) {
        String date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(time)).replaceAll("[\\u202f\\u00a0]", " ");
        return texts.get("logiclib.preset.saved_at", "Saved " + date, date);
    }

    private String shown(Row row, String v) {
        String s = value.apply(row, v);
        return s.isEmpty() ? texts.get("logiclib.config.empty", "empty") : s;
    }

    // ---- the buttons ----

    public String message() {
        return message;
    }

    public boolean isProblem() {
        return problem;
    }

    private void say(String text, boolean problem) {
        message = text;
        this.problem = problem;
        asked = null;
    }

    /** True when this button was pressed for the second time, else asks for it. */
    private boolean sure(String what, String question) {
        if (what.equals(asked)) {
            return true;
        }
        say(question, true);
        asked = what;
        return false;
    }

    /** Fills in the selected preset (one step to undo). Returns what the settings screen should say, or null if there's nothing selected. */
    public String use() {
        if (selected == null) {
            say(texts.get("logiclib.preset.pick_first", "Pick a preset first."), true);
            return null;
        }
        String name = name(selected);
        int n = form.fill(selected.values).size();
        return n == 0 ? texts.get("logiclib.preset.nothing", name + ": nothing to change.", name)
                : texts.get("logiclib.preset.used", name + " is filled in (changes: " + n + "). Press Save to keep it, Undo to take it back.", name, n);
    }

    /** Saves the settings under this name; asks once before it replaces another preset. True if saved. */
    public boolean save(String typed) {
        String name = Presets.clean(typed);
        if (name.isEmpty()) {
            say(texts.get("logiclib.preset.no_name", "Type a name first."), true);
            return false;
        }
        Row bad = form.firstProblem();
        if (bad != null) {
            String what = label.apply(bad), v = form.get(bad.key);
            say(texts.get("logiclib.config.bad_value", what + ": \"" + v + "\" isn't " + bad.wanted(), what, v, bad.wanted()), true);
            return false;
        }
        Preset old = presets.find(name);
        if (old != null && !inUse(old) && !sure("save " + old.file, texts.get("logiclib.preset.replace", "Press again to replace " + old.name + ".", old.name))) {
            return false;
        }
        return done(presets.save(name), name, texts.get("logiclib.preset.saved", name + " is saved.", name));
    }

    /** Gives the selected preset the typed name. True if it worked. */
    public boolean rename(String typed) {
        String name = Presets.clean(typed);
        if (selected == null || selected.kind != Kind.OWN) {
            say(texts.get("logiclib.preset.own_first", "Pick one of your own presets first."), true);
            return false;
        }
        Preset taken = presets.find(name);
        if (name.isEmpty() || taken != null && !taken.file.equals(selected.file)) {
            say(name.isEmpty() ? texts.get("logiclib.preset.no_name", "Type a name first.")
                    : texts.get("logiclib.preset.taken", "There is a preset called " + taken.name + " already.", taken.name), true);
            return false;
        }
        String was = selected.name;
        return done(presets.rename(selected, name), name, texts.get("logiclib.preset.renamed", was + " is called " + name + " now.", was, name));
    }

    /** Deletes the selected preset; asks once first. True if it's gone. */
    public boolean delete() {
        if (selected == null || selected.kind == Kind.MOD) {
            say(texts.get("logiclib.preset.own_first", "Pick one of your own presets first."), true);
            return false;
        }
        String name = name(selected);
        if (!sure("delete " + selected.file, texts.get("logiclib.preset.delete_sure", "Press again to delete " + name + ".", name))) {
            return false;
        }
        return done(presets.delete(selected), null, texts.get("logiclib.preset.deleted", name + " is deleted.", name));
    }

    private boolean done(boolean ok, String select, String text) {
        all = presets.list();
        selected = select == null ? null : Collections.unmodifiableList(all).stream()
                .filter(p -> p.kind == Kind.OWN && p.name.equalsIgnoreCase(select)).findFirst().orElse(null);
        go(selected == null ? Math.min(page, pages() - 1) : all.indexOf(selected) / ROWS);
        say(ok ? text : texts.get("logiclib.preset.failed", "That didn't work. The log says why."), !ok);
        return ok;
    }
}
