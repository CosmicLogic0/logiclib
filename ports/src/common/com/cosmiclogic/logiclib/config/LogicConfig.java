package com.cosmiclogic.logiclib.config;

import com.cosmiclogic.logiclib.LogicLib;
import com.cosmiclogic.logiclib.platform.Services;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A simple JSON config file in the game's config folder. Same API on every version.
 *
 * <pre>{@code
 * public class MyConfig {
 *     public boolean addCreatorServer = true;
 *     @LogicConfig.Range(min = 1, max = 64)
 *     public int range = 16;
 * }
 *
 * public static final LogicConfig<MyConfig> CONFIG = LogicConfig.create("mymod", MyConfig.class, MyConfig::new);
 * int range = CONFIG.get().range;
 * }</pre>
 *
 * New fields added in a mod update are written into existing files automatically, keeping the player's other values.
 *
 * <p>Since 0.2.0 one bad value only costs that one setting: it goes back to its default, a warning names it, and
 * {@link #problems()} lists it so a mod can tell the player. Text that means the right thing ({@code "20"} for a number,
 * {@code "off"} for true/false) is accepted. Only a file that isn't JSON at all is replaced with the defaults; the old
 * one is kept as {@code <name>.json.broken}.
 */
public final class LogicConfig<T> {

    /** The numbers a field may have. Anything outside is a bad value: a warning, and the default is used (0.2.0). */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Range {
        double min() default Double.NEGATIVE_INFINITY;

        double max() default Double.POSITIVE_INFINITY;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final Class<T> type;
    private final Supplier<T> defaults;
    private volatile List<String> problems = Collections.emptyList();
    private T value;

    private LogicConfig(Path file, Class<T> type, Supplier<T> defaults) {
        this.file = file;
        this.type = type;
        this.defaults = defaults;
    }

    /** Creates and loads {@code config/<fileName>.json}. Usually fileName is your mod id. */
    public static <T> LogicConfig<T> create(String fileName, Class<T> type, Supplier<T> defaults) {
        return at(Services.PLATFORM.getConfigDir().resolve(fileName + ".json"), type, defaults);
    }

    static <T> LogicConfig<T> at(Path file, Class<T> type, Supplier<T> defaults) {
        LogicConfig<T> config = new LogicConfig<>(file, type, defaults);
        config.load();
        return config;
    }

    public T get() {
        return value;
    }

    /** A new object with the default values (0.3.0). */
    T newDefaults() {
        return defaults.get();
    }

    public Path getFile() {
        return file;
    }

    /** What was wrong in the file the last time it was loaded, one line per setting. Empty if nothing was (0.2.0). */
    public List<String> problems() {
        return problems;
    }

    /** Reloads from disk, adding any missing fields with their default values. */
    public synchronized void load() {
        List<String> found = new ArrayList<>();
        JsonObject defaultsJson = GSON.toJsonTree(defaults.get()).getAsJsonObject();
        JsonObject merged = defaultsJson;

        if (Files.exists(file)) {
            try {
                JsonElement parsed = parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
                if (parsed == null || !parsed.isJsonObject()) {
                    throw new IllegalStateException("not a JSON object");
                }
                merged = merge(type, defaultsJson, parsed.getAsJsonObject(), "", found);
                value = GSON.fromJson(merged, type);
                for (String problem : found) {
                    LogicLib.LOG.warn("Config {}: {}", file.getFileName(), problem);
                }
            } catch (Exception e) {
                LogicLib.LOG.warn("Config {} is broken ({}). Backing it up and using defaults.", file.getFileName(), e.getMessage());
                backupBroken();
                found.clear();
                found.add("the file couldn't be read, so every setting uses its default (your file was kept as "
                        + file.getFileName() + ".broken)");
                merged = defaultsJson;
                value = GSON.fromJson(defaultsJson, type);
            }
        } else {
            value = GSON.fromJson(defaultsJson, type);
        }
        problems = Collections.unmodifiableList(found);
        write(merged);
    }

    /** Saves the current values to disk (call after changing fields of {@link #get()}). */
    public synchronized void save() {
        write(GSON.toJsonTree(value).getAsJsonObject());
    }

    // ---- reading the file setting by setting ----

    /** The defaults with every good value of the player's file on top. */
    private static JsonObject merge(Class<?> type, JsonObject defaults, JsonObject file, String path, List<String> problems) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
            String key = entry.getKey();
            JsonElement def = entry.getValue(), found = file.get(key);
            if (found == null) {
                out.add(key, def);
                continue;
            }
            Field field = field(type, key);
            if (field != null && def.isJsonObject() && found.isJsonObject() && isGroup(field.getType())) {
                out.add(key, merge(field.getType(), def.getAsJsonObject(), found.getAsJsonObject(), path + key + ".", problems));
                continue;
            }
            JsonElement good = field == null ? found : fit(field, found);
            String why = good == null ? "isn't " + wanted(field.getType()) : outOfRange(field, good);
            if (why == null) {
                out.add(key, good);
            } else {
                problems.add("\"" + path + key + "\" is " + shorten(found.toString()) + ", which " + why
                        + ". Using the default (" + shorten(def.toString()) + ").");
                out.add(key, def);
            }
        }
        // Fields that are null by default aren't in the defaults' JSON, but the player's value still counts.
        for (Map.Entry<String, JsonElement> entry : file.entrySet()) {
            Field field = defaults.has(entry.getKey()) ? null : field(type, entry.getKey());
            JsonElement good = field == null || Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())
                    || entry.getValue().isJsonNull() ? null : fit(field, entry.getValue());
            if (good != null && outOfRange(field, good) == null) {
                out.add(entry.getKey(), good);
            }
        }
        return out;
    }

    /** The field Gson fills for this key, or null (renamed with @SerializedName: then the value is taken as it is). */
    private static Field field(Class<?> type, String key) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(key);
            } catch (NoSuchFieldException next) {
                // look in the parent class
            }
        }
        return null;
    }

    /** A class of settings inside the config (not a map, list or library type). */
    static boolean isGroup(Class<?> c) {
        return !Map.class.isAssignableFrom(c) && !c.isInterface() && !c.getName().startsWith("java.") && !c.getName().startsWith("com.google.");
    }

    /** The value in the shape the field needs, or null if it can't be that. */
    private static JsonElement fit(Field field, JsonElement v) {
        Class<?> t = field.getType();
        String text = v.isJsonPrimitive() ? v.getAsString().trim() : null;
        try {
            if (t == boolean.class || t == Boolean.class) {
                String s = text == null ? "" : text.toLowerCase(Locale.ROOT);
                if (s.equals("true") || s.equals("on") || s.equals("yes")) {
                    return new JsonPrimitive(true);
                }
                return s.equals("false") || s.equals("off") || s.equals("no") ? new JsonPrimitive(false) : null;
            }
            if (t == String.class) {
                return text == null ? null : new JsonPrimitive(v.getAsString());
            }
            if (t == int.class || t == Integer.class) {
                return text == null ? null : new JsonPrimitive(new BigDecimal(text).intValueExact());
            }
            if (t == long.class || t == Long.class) {
                return text == null ? null : new JsonPrimitive(new BigDecimal(text).longValueExact());
            }
            if (t == short.class || t == Short.class) {
                return text == null ? null : new JsonPrimitive(new BigDecimal(text).shortValueExact());
            }
            if (t == byte.class || t == Byte.class) {
                return text == null ? null : new JsonPrimitive(new BigDecimal(text).byteValueExact());
            }
            if (t == float.class || t == Float.class) {
                float f = text == null ? Float.NaN : new BigDecimal(text).floatValue();
                return Float.isNaN(f) || Float.isInfinite(f) ? null : new JsonPrimitive(f);
            }
            if (t == double.class || t == Double.class) {
                double d = text == null ? Double.NaN : new BigDecimal(text).doubleValue();
                return Double.isNaN(d) || Double.isInfinite(d) ? null : new JsonPrimitive(d);
            }
            if (t.isEnum()) {
                for (Object constant : t.getEnumConstants()) {
                    JsonElement name = GSON.toJsonTree(constant, t);
                    if (text != null && (name.getAsString().equalsIgnoreCase(text) || ((Enum<?>) constant).name().equalsIgnoreCase(text))) {
                        return name;
                    }
                }
                return null;
            }
            // Lists, maps and everything else: good if Gson can read it.
            return GSON.fromJson(v, field.getGenericType()) == null ? null : v;
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private static String outOfRange(Field field, JsonElement v) {
        Range r = field == null ? null : field.getAnnotation(Range.class);
        if (r == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        double d = v.getAsDouble();
        if (d >= r.min() && d <= r.max()) {
            return null;
        }
        if (Double.isInfinite(r.min())) {
            return "is more than " + number(r.max());
        }
        return Double.isInfinite(r.max()) ? "is less than " + number(r.min()) : "isn't between " + number(r.min()) + " and " + number(r.max());
    }

    private static String wanted(Class<?> t) {
        if (t == boolean.class || t == Boolean.class) {
            return "true or false";
        }
        if (t == int.class || t == Integer.class || t == long.class || t == Long.class || t == short.class || t == Short.class
                || t == byte.class || t == Byte.class) {
            return "a whole number";
        }
        if (t == float.class || t == Float.class || t == double.class || t == Double.class) {
            return "a number";
        }
        if (t == String.class) {
            return "text";
        }
        if (t.isEnum()) {
            StringBuilder b = new StringBuilder("one of ");
            for (Object c : t.getEnumConstants()) {
                b.append(b.length() == 7 ? "" : ", ").append(GSON.toJsonTree(c, t).getAsString());
            }
            return b.toString();
        }
        return "a value this setting can use";
    }

    private static String number(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }

    private static String shorten(String s) {
        return s.length() <= 60 ? s : s.substring(0, 57) + "...";
    }

    @SuppressWarnings("deprecation") // the newer JsonParser.parseString isn't in old Minecraft versions' Gson
    private static JsonElement parse(String text) {
        return new JsonParser().parse(text);
    }

    private void write(JsonObject json) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            LogicLib.LOG.warn("Could not save config {}: {}", file.getFileName(), e.getMessage());
        }
    }

    private void backupBroken() {
        try {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // Nothing else we can do; defaults will overwrite the broken file.
        }
    }
}
