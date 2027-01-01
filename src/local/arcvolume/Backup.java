package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * The look as text, to copy to another TV or keep: every setting but the ones that belong to this TV. And up to five
 * saved looks, kept on this TV, to go back to without setting it all again.
 */
final class Backup {
    private Backup() { }

    /** What belongs to this TV and not a look: its sound system, where its pill was moved to, and the switch. */
    private static final Set<String> OWN = new HashSet<>(Arrays.asList(
            "soundbar", "soundbar_manual", "model", "sonos_picture_of", "move_left", "move_down", "on",
            "fine_steps", "always", "denon_live", Sonos.PRETEND));
    static final int SLOTS = 5;

    /** Every setting but this TV's own, with the kind of each, so it can be put back as it was. */
    static String export(Context c) {
        JSONObject all = new JSONObject();
        try {
            all.put("lookHear", 1);
            JSONObject values = new JSONObject();
            for (Map.Entry<String, ?> e : Style.prefs(c).getAll().entrySet()) {
                if (OWN.contains(e.getKey()) || e.getValue() == null) continue;
                Object v = e.getValue();
                String kind = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : v instanceof String ? "s" : null;
                if (kind == null) continue;
                values.put(e.getKey(), new JSONArray().put(kind).put(v));
            }
            all.put("settings", values);
        } catch (JSONException e) {
            return "{}";
        }
        return all.toString();
    }

    /**
     * Puts back what export wrote. This TV's own settings stay as they are. With replace, what the look didn't have goes
     * back to how it starts, so it's just as it was when it was saved.
     */
    static boolean load(Context c, String text, boolean replace) {
        try {
            JSONObject all = new JSONObject(text);
            if (all.optInt("lookHear") != 1) return false;
            JSONObject values = all.getJSONObject("settings");
            SharedPreferences.Editor e = Style.prefs(c).edit();
            if (replace) for (String key : Style.prefs(c).getAll().keySet()) if (!OWN.contains(key) && !values.has(key)) e.remove(key);
            for (Iterator<String> keys = values.keys(); keys.hasNext(); ) {
                String key = keys.next();
                if (OWN.contains(key) || key.length() > 200) continue;
                JSONArray kv = values.getJSONArray(key);
                switch (kv.getString(0)) {
                    case "b": e.putBoolean(key, kv.getBoolean(1)); break;
                    case "i": e.putInt(key, kv.getInt(1)); break;
                    case "l": e.putLong(key, kv.getLong(1)); break;
                    case "f": e.putFloat(key, (float) kv.getDouble(1)); break;
                    case "s": if (kv.getString(1).length() <= 2000) e.putString(key, kv.getString(1)); break;
                    default: break;
                }
            }
            e.apply();
            return true;
        } catch (JSONException | RuntimeException ex) {
            return false;
        }
    }

    private static SharedPreferences slots(Context c) { return c.getSharedPreferences("saved_looks", Context.MODE_PRIVATE); }

    /** The look saved in this slot, from 0, or null if it's empty. */
    static String saved(Context c, int slot) { return slots(c).getString("look" + slot, null); }

    /** What was in it when it was saved, or null for one saved before that was kept. */
    static String words(Context c, int slot) { return slots(c).getString("words" + slot, null); }

    static long savedAt(Context c, int slot) { return slots(c).getLong("at" + slot, 0); }

    static void save(Context c, int slot) {
        slots(c).edit().putString("look" + slot, export(c)).putLong("at" + slot, System.currentTimeMillis())
                .putString("words" + slot, LookShot.words(c)).apply();
        LookShot.keep(c, slot);
    }

    static void clear(Context c, int slot) {
        slots(c).edit().remove("look" + slot).remove("at" + slot).remove("words" + slot).apply();
        LookShot.forget(c, slot);
    }

    static int count(Context c) {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (saved(c, i) != null) n++;
        return n;
    }

    /** A few words for a saved look: its style and theme, such as "Number and level, Meter". */
    static String describe(String look) {
        try {
            JSONObject values = new JSONObject(look).getJSONObject("settings");
            String style = values.has("style") ? Style.valueOf(values.getJSONArray("style").getString(1)).title : Style.FILL_NUMBER.title;
            String theme = values.has("theme") ? Theme.valueOf(values.getJSONArray("theme").getString(1)).title : Theme.FILL.title;
            return style + ", " + theme;
        } catch (JSONException | RuntimeException e) {
            return "Saved";
        }
    }
}
