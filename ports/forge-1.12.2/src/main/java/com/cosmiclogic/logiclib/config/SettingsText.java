package com.cosmiclogic.logiclib.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * All settings of a mod as a short text that fits in a chat message, and back (0.11.0):
 *
 * <pre>
 * [mymod settings, the rest is default]
 * range = 48
 * hud.scale = 1.5
 * </pre>
 *
 * Only what isn't on its default is written. Reading also takes a config file or a preset file (JSON), and forgives what
 * chats do to a text: code marks, quote marks, other text around it, ":" for "=". It is only ever read as text; every
 * value still has to fit its setting. Settings with {@link SettingsForm.Row#keepPrivate} are never written or read.
 */
public final class SettingsText {

    /** The longest text that is read. */
    private static final int LONGEST = 200_000;
    private static final Pattern HEAD = Pattern.compile("\\[([^\\[\\]]{1,64}?) settings(, the rest is default)?\\]");
    private static final Pattern LINE = Pattern.compile("([A-Za-z0-9_.-]+)\\s*[=:]\\s*(.*)");

    /** What was in a text. */
    public static final class Read {
        /** The mod it says it is for, or null if it doesn't say. */
        public final String mod;
        /** The settings in it; empty if there are none for this form. */
        public final Map<String, String> values;

        Read(String mod, Map<String, String> values) {
            this.mod = mod;
            this.values = values;
        }
    }

    private SettingsText() {
    }

    /** The values as text. Everything that is missing here and is on its default is covered by the first line. */
    public static String write(SettingsForm form, Map<String, String> values) {
        StringBuilder sb = new StringBuilder();
        boolean all = true;
        for (SettingsForm.Row r : form.rows()) {
            if (r.isPrivate()) {
                continue;
            }
            String v = values.containsKey(r.key) ? r.check(values.get(r.key)) : null;
            if (v == null) {
                all = false;
            }
        }
        for (SettingsForm.Row r : form.rows()) {
            String v = r.isPrivate() || !values.containsKey(r.key) ? null : r.check(values.get(r.key));
            if (v != null && !(all && v.equals(r.check(r.start())))) {
                sb.append('\n').append(r.key).append(" = ").append(quote(v));
            }
        }
        return "[" + form.modId() + " settings" + (all ? ", the rest is default" : "") + "]" + sb;
    }

    /** Settings in the text for this form. A text for another mod has {@code mod} set and no values. */
    public static Read read(SettingsForm form, String text) {
        String t = text == null ? "" : text.length() > LONGEST ? text.substring(0, LONGEST) : text;
        int brace = t.indexOf('{'), end = t.lastIndexOf('}');
        if (brace >= 0 && end > brace && !HEAD.matcher(t).find()) {
            try {
                JsonObject json = new Gson().fromJson(t.substring(brace, end + 1), JsonObject.class);
                return json(form, json);
            } catch (RuntimeException notJson) {
                // then it may still have lines
            }
        }
        return lines(form, t);
    }

    private static Read json(SettingsForm form, JsonObject json) {
        Map<String, String> found = new LinkedHashMap<>();
        String mod = null;
        if (json.has("settings") && json.get("settings").isJsonObject() && json.has("mod") && json.get("mod").isJsonPrimitive()) {
            mod = json.get("mod").getAsString();   // a preset file
            json = json.getAsJsonObject("settings");
        }
        flat("", json, found);
        return done(form, mod, found, false);
    }

    private static void flat(String start, JsonObject json, Map<String, String> found) {
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if (e.getValue().isJsonObject()) {
                if (start.length() < 200) {
                    flat(start + e.getKey() + ".", e.getValue().getAsJsonObject(), found);
                }
            } else if (e.getValue().isJsonPrimitive()) {
                found.put(start + e.getKey(), e.getValue().getAsString());
            }
        }
    }

    private static Read lines(SettingsForm form, String text) {
        Map<String, String> found = new LinkedHashMap<>();
        String mod = null;
        boolean rest = false, ours = true;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.replaceAll("^[\\s>`*]+|[\\s`]+$", "");
            Matcher head = HEAD.matcher(line);
            if (head.find()) {
                String is = head.group(1).trim();
                if (is.equalsIgnoreCase(form.modId())) {
                    mod = is;
                    rest = head.group(2) != null;
                    ours = true;
                    found.clear();   // whatever was said before it isn't part of it
                    if (head.end() == line.length()) {
                        continue;
                    }
                    line = line.substring(head.end()).trim();
                } else {
                    mod = mod == null ? is : mod;
                    ours = false;
                    continue;
                }
            }
            Matcher m = LINE.matcher(line);
            if (ours && m.matches()) {
                found.put(m.group(1), unquote(m.group(2).trim()));
            }
        }
        return done(form, mod, found, rest);
    }

    private static Read done(SettingsForm form, String mod, Map<String, String> found, boolean rest) {
        Map<String, String> out = new LinkedHashMap<>();
        if (mod != null && !mod.equalsIgnoreCase(form.modId())) {
            return new Read(mod, out);
        }
        Map<String, String> keys = new LinkedHashMap<>();
        for (SettingsForm.Row r : form.rows()) {
            if (!r.isPrivate()) {
                keys.put(r.key.toLowerCase(Locale.ROOT), r.key);
                if (rest) {
                    out.put(r.key, r.start());
                }
            }
        }
        boolean any = rest;
        for (Map.Entry<String, String> e : found.entrySet()) {
            String key = keys.get(e.getKey().toLowerCase(Locale.ROOT));
            SettingsForm.Row hidden = key == null ? form.row(e.getKey()) : null;
            if (hidden == null) {   // unknown ones stay in, so the player hears how many were left out
                out.put(key == null ? e.getKey() : key, e.getValue());
                any |= key != null;
            }
        }
        return new Read(mod, any ? out : new LinkedHashMap<String, String>());
    }

    private static String quote(String v) {
        boolean plain = !v.isEmpty() && v.equals(v.trim()) && v.charAt(0) != '"' && v.indexOf('\n') < 0 && v.indexOf('\r') < 0
                && !v.endsWith("`");
        return plain ? v : "\"" + v.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    private static String unquote(String v) {
        if (v.length() < 2 || v.charAt(0) != '"' || v.charAt(v.length() - 1) != '"') {
            return v;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < v.length() - 1; i++) {
            char c = v.charAt(i);
            if (c == '\\' && i + 1 < v.length() - 1) {
                char n = v.charAt(++i);
                sb.append(n == 'n' ? '\n' : n == 'r' ? '\r' : n);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
