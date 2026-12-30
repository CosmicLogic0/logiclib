package com.cosmiclogic.logiclib.config;

import com.cosmiclogic.logiclib.LogicLib;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Presets of one mod's settings (0.10.0): all settings of a {@link SettingsForm} under a name, one small JSON file each in
 * {@code config/logiclib-presets/<modid>}. The settings screen has a Presets button for them. Using one only fills in the
 * form; nothing is written to the mod's config until the player presses Save.
 *
 * <p>A mod can bring presets of its own with {@link SettingsForm#preset}. What was there before the last Save is always kept
 * as one more preset, so even a saved change can be taken back.
 */
public final class Presets {

    public enum Kind { MOD, OWN, LAST, PASTED }

    /** The longest name. */
    public static final int NAME = 32;
    private static final int MOST = 200;
    private static final long BIGGEST = 1 << 20;
    /** Names of the player's presets never have a _ in their file name. */
    private static final String LAST_FILE = "_before_last_save.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** One preset. */
    public static final class Preset {
        public final Kind kind;
        /** The player's name for it; for one that comes with the mod the end of its language key. */
        public final String name;
        /** When it was saved (milliseconds), or 0. */
        public final long time;
        public final Map<String, String> values;
        final Path file;

        Preset(Kind kind, String name, long time, Map<String, String> values, Path file) {
            this.kind = kind;
            this.name = name;
            this.time = time;
            this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
            this.file = file;
        }
    }

    private final SettingsForm form;
    private final Path dir;
    private final Set<Path> unreadable = new HashSet<>();

    Presets(SettingsForm form, Path dir) {
        this.form = form;
        this.dir = dir.resolve(form.modId().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_"));
    }

    /** The folder with the files. It is made when the first preset is saved. */
    public Path folder() {
        return dir;
    }

    /** All presets as they are on disk now: those of the mod, the player's by name, and what was there before the last Save. */
    public List<Preset> list() {
        List<Preset> own = new ArrayList<>();
        Preset last = null;
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.json")) {
                for (Path file : files) {
                    boolean isLast = file.getFileName().toString().equals(LAST_FILE);
                    Preset p = own.size() < MOST || isLast ? read(file, isLast) : null;
                    if (p != null && isLast) {
                        last = p;
                    } else if (p != null) {
                        own.add(p);
                    }
                }
            } catch (IOException | RuntimeException e) {
                LogicLib.LOG.warn("Could not list the presets in {}: {}", dir.getFileName(), e.toString());
            }
        }
        own.sort((a, b) -> {
            int c = a.name.compareToIgnoreCase(b.name);
            return c != 0 ? c : a.file.compareTo(b.file);
        });
        List<Preset> out = new ArrayList<>(form.modPresets());
        out.addAll(own);
        if (last != null) {
            out.add(last);
        }
        return out;
    }

    private Preset read(Path file, boolean last) {
        try {
            if (Files.size(file) > BIGGEST) {
                return null;
            }
            JsonObject json = GSON.fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), JsonObject.class);
            if (json == null || !json.has("settings")) {
                throw new IllegalArgumentException("there are no settings in it");
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("settings").entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    values.put(e.getKey(), e.getValue().getAsString());
                }
            }
            String stem = file.getFileName().toString().replaceAll("\\.json$", "");
            String name = clean(json.has("name") ? json.get("name").getAsString() : stem);
            return new Preset(last ? Kind.LAST : Kind.OWN, name.isEmpty() ? stem : name, json.has("time") ? json.get("time").getAsLong() : 0, values, file);
        } catch (IOException | RuntimeException e) {   // one broken file doesn't hide the others
            if (unreadable.add(file)) {   // once, not every time the list is shown
                LogicLib.LOG.warn("Can't read the preset {}: {}", file.getFileName(), e.toString());
            }
            return null;
        }
    }

    /** The name as it is stored: without color codes and extra spaces, at most {@link #NAME} letters. */
    public static String clean(String name) {
        String n = name == null ? "" : name.replaceAll("\u00a7.?", "").replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        return n.length() <= NAME ? n : n.substring(0, NAME).trim();
    }

    /** The player's preset with this name (big and small letters are the same), or null. */
    public Preset find(String name) {
        String n = clean(name);
        for (Preset p : list()) {
            if (p.kind == Kind.OWN && p.name.equalsIgnoreCase(n)) {
                return p;
            }
        }
        return null;
    }

    /** Saves the settings as they are in the form under this name; one with the same name is replaced. False if that didn't work. */
    public boolean save(String name) {
        return form.firstProblem() == null && save(name, form.clean());
    }

    /** Saves these values under this name (0.11.0). */
    public boolean save(String name, Map<String, String> values) {
        String n = clean(name);
        if (n.isEmpty()) {
            return false;
        }
        Preset old = find(n);
        return write(old != null ? old.file : free(n), n, values);
    }

    /** Gives one of the player's presets another name. False if that name is taken or empty. */
    public boolean rename(Preset p, String name) {
        String n = clean(name);
        Preset taken = find(n);
        if (p.kind != Kind.OWN || n.isEmpty() || taken != null && !taken.file.equals(p.file)) {
            return false;
        }
        return write(p.file, n, p.values, p.time);
    }

    public boolean delete(Preset p) {
        if (p.file == null) {
            return false;
        }
        try {
            return Files.deleteIfExists(p.file);
        } catch (IOException e) {
            LogicLib.LOG.warn("Could not delete the preset {}: {}", p.file.getFileName(), e.toString());
            return false;
        }
    }

    /** Keeps what was there before a Save. */
    void keep(Map<String, String> before) {
        write(dir.resolve(LAST_FILE), "Before the last Save", before);
    }

    /** A file name for a new preset: its letters and numbers, and a number if that is taken. */
    private Path free(String name) {
        String stem = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (stem.isEmpty() || stem.matches("con|prn|aux|nul|com\\d|lpt\\d")) {   // Windows doesn't allow those
            stem = "preset" + (stem.isEmpty() ? "" : "-" + stem);
        }
        Path file = dir.resolve(stem + ".json");
        for (int i = 2; Files.exists(file); i++) {
            file = dir.resolve(stem + "-" + i + ".json");
        }
        return file;
    }

    private boolean write(Path file, String name, Map<String, String> values) {
        return write(file, name, values, System.currentTimeMillis());
    }

    private boolean write(Path file, String name, Map<String, String> values, long time) {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("mod", form.modId());
        json.addProperty("time", time);
        JsonObject settings = new JsonObject();
        for (Map.Entry<String, String> e : values.entrySet()) {
            settings.addProperty(e.getKey(), e.getValue());
        }
        json.add("settings", settings);
        try {
            Files.createDirectories(dir);
            Path half = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(half, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
            Files.move(half, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            LogicLib.LOG.warn("Could not save the preset {}: {}", file.getFileName(), e.toString());
            return false;
        }
    }
}
