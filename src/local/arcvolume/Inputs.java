package local.arcvolume;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The TV's HDMI inputs, and a good guess at which one is showing. Android doesn't tell apps that, but it does tell them
 * when a device wakes up, which is also when TVs switch to it. The names of the TV app's windows help too.
 */
final class Inputs {
    static final class Input {
        final String id, name;
        final boolean device; // whether the TV knows what's plugged in, and so whether it's awake
        final boolean on;

        Input(String id, String name, boolean device, boolean on) {
            this.id = id;
            this.name = name;
            this.device = device;
            this.on = on;
        }
    }

    // Hisense's TV software keeps these up to date: the source that's showing, or -1 for the home screen and apps, and the
    // number of the port the sound system is on.
    private static final String SOURCE = "current_source", ARC_PORT = "vt_hdmi_arc_location";
    private static final int FIRST_HDMI = 3; // the source number of HDMI 1

    interface Listener { void changed(); }

    private final Context context;
    private final TvInputManager manager;
    private final Listener listener;
    private final Set<String> homes = new HashSet<>();
    private List<Input> last = new ArrayList<>();
    private final List<String> order = new ArrayList<>(); // of waking up, with the latest at the end
    private String current;
    private boolean home; // the TV's own home screen, or an app opened from it
    private boolean told; // whether the TV says which one is showing, so there's nothing to guess
    private final ContentObserver sources;
    private final TvInputManager.TvInputCallback callback = new TvInputManager.TvInputCallback() {
        @Override public void onInputStateChanged(String id, int state) { look(); }
        @Override public void onInputAdded(String id) { look(); }
        @Override public void onInputRemoved(String id) { look(); }
    };

    Inputs(Context context, Handler handler, Listener listener) {
        this.context = context;
        this.listener = listener;
        manager = context.getSystemService(TvInputManager.class);
        sources = new ContentObserver(handler) {
            @Override public void onChange(boolean self) { source(global(Inputs.this.context, SOURCE)); }
        };
        try {
            context.getContentResolver().registerContentObserver(Settings.Global.getUriFor(SOURCE), false, sources);
        } catch (RuntimeException e) {
            Log.w("ArcVolume", "source: " + e);
        }
        last = all(context);
        for (Input i : last) Log.i("ArcVolume", "input " + i.id + " is " + i.name + (i.on ? ", awake" : ""));
        if (global(context, SOURCE) != null) {
            source(global(context, SOURCE));
            if (manager != null) manager.registerCallback(callback, handler);
            return;
        }
        String saved = saved().getString("current", null);
        for (Input i : last) if (i.on && i.id.equals(saved)) current = saved;
        if (current == null) current = only(last);
        if (current != null) order.add(current);
        if (manager != null) manager.registerCallback(callback, handler);
    }

    void close() {
        context.getContentResolver().unregisterContentObserver(sources);
        if (manager != null) manager.unregisterCallback(callback);
    }

    /** What the TV itself says is showing. */
    void source(Integer now) {
        if (now == null) return;
        told = true;
        home = false;
        Log.i("ArcVolume", "source " + now);
        set(port(now, ports(context)));
    }

    /** The port with this source number, or null for anything else, such as the tuner or an app. */
    static String port(int source, List<String> ports) {
        int i = source - FIRST_HDMI;
        return i >= 0 && i < ports.size() ? ports.get(i) : null;
    }

    private static Integer global(Context c, String name) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), name);
        } catch (Settings.SettingNotFoundException | RuntimeException e) { // most TVs don't have it
            return null;
        }
    }

    /** The input that's probably showing, or null for the TV's own apps, or if there's no telling. */
    String current() { return home ? null : current; }

    /** The only device that's awake, or null. */
    private static String only(List<Input> all) {
        String found = null;
        for (Input i : all) {
            if (!i.on || !i.device) continue;
            if (found != null) return null;
            found = i.id;
        }
        return found;
    }

    private void look() { update(all(context)); }

    /** Compares what's awake now with before. */
    void update(List<Input> now) {
        String woke = null;
        Set<String> ids = new HashSet<>();
        for (Input i : now) ids.add(i.id);
        order.retainAll(ids); // forgets any the TV no longer has
        for (Input i : now) {
            if (!i.on) {
                order.remove(i.id);
                continue;
            }
            boolean was = false;
            for (Input b : last) was |= b.id.equals(i.id) && b.on;
            if (was) continue;
            woke = i.id;
            order.remove(i.id);
            order.add(i.id);
        }
        last = now;
        if (told) return;
        if (woke != null) {
            home = false; // the TV switches to it
            set(woke);
        } else if (current != null && !order.contains(current)) {
            set(order.isEmpty() ? only(now) : order.get(order.size() - 1));
        }
    }

    /** A window of the TV app or the home screen opened. Its words may name the input. */
    void window(String from, CharSequence type, List<CharSequence> words) {
        if (told) return;
        if (homes.contains(from)) {
            home(true);
            return;
        }
        String named = named(last, words);
        Log.i("ArcVolume", "TV window " + type + ", input " + (named == null ? "not named" : named));
        if (type != null && type.toString().toLowerCase(java.util.Locale.ROOT).contains("select")) return; // only the list of them
        home(false);
        if (named != null) set(named);
    }

    /** The one input whose name is among these, or null if there isn't one or there are several. */
    static String named(List<Input> all, List<CharSequence> words) {
        String found = null;
        for (Input i : all) {
            for (CharSequence w : words) {
                if (w == null || i.name.isEmpty() || !w.toString().contains(i.name)) continue;
                if (found != null && !found.equals(i.id)) return null;
                found = i.id;
            }
        }
        return found;
    }

    private void home(boolean now) {
        if (home == now) return;
        home = now;
        listener.changed();
    }

    private void set(String id) {
        if (id == null ? current == null : id.equals(current)) return;
        current = id;
        saved().edit().putString("current", id).apply();
        Log.i("ArcVolume", "input " + id);
        listener.changed();
    }

    private SharedPreferences saved() { return context.getSharedPreferences("inputs", Context.MODE_PRIVATE); }

    /** The apps whose windows say something about the input: the home screen, and what shows the inputs. */
    Set<String> packages() {
        Set<String> all = new HashSet<>();
        Intent start = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : context.getPackageManager().queryIntentActivities(start, 0)) {
            if (!r.activityInfo.packageName.contains("settings")) homes.add(r.activityInfo.packageName); // which has a spare one
        }
        for (Input i : last) {
            Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(TvContract.buildChannelUriForPassthroughInput(i.id), TvContract.Channels.CONTENT_ITEM_TYPE);
            for (ResolveInfo r : context.getPackageManager().queryIntentActivities(view, 0)) all.add(r.activityInfo.packageName);
        }
        if (all.isEmpty()) homes.clear(); // there'd be no telling when it leaves the home screen
        homes.removeAll(all);
        all.addAll(homes);
        return all;
    }

    private static List<TvInputInfo> hdmi(TvInputManager manager) {
        List<TvInputInfo> hdmi = new ArrayList<>();
        for (TvInputInfo i : manager.getTvInputList()) {
            if (i.isPassthroughInput() && i.getType() == TvInputInfo.TYPE_HDMI) hdmi.add(i);
        }
        Collections.sort(hdmi, new Comparator<TvInputInfo>() { // the TV gives them in any order
            @Override public int compare(TvInputInfo a, TvInputInfo b) { return a.getId().compareTo(b.getId()); }
        });
        return hdmi;
    }

    /** All the ports, from HDMI 1 up. */
    private static List<String> ports(Context c) {
        List<String> ids = new ArrayList<>();
        TvInputManager manager = c.getSystemService(TvInputManager.class);
        if (manager == null) return ids;
        try {
            List<TvInputInfo> hdmi = hdmi(manager);
            for (TvInputInfo i : hdmi) if (parent(i, hdmi) == null) ids.add(i.getId());
        } catch (RuntimeException e) {
            Log.w("ArcVolume", "ports: " + e);
        }
        return ids;
    }

    /** Every HDMI input the user hasn't hidden, with the name they gave it or its device's. */
    static List<Input> all(Context c) {
        List<Input> found = new ArrayList<>();
        TvInputManager manager = c.getSystemService(TvInputManager.class);
        if (manager == null) return found;
        try {
            List<TvInputInfo> hdmi = hdmi(manager);
            Integer arc = global(c, ARC_PORT);
            int number = 0;
            for (TvInputInfo port : hdmi) {
                if (parent(port, hdmi) != null) continue;
                number++;
                if (hidden(port, c)) continue;
                String name = custom(port, c);
                CharSequence device = null;
                boolean known = false, on = false;
                for (TvInputInfo i : hdmi) { // what's plugged into it
                    if (!port.getId().equals(i.getParentId())) continue;
                    known = true;
                    on |= awake(manager, i);
                    if (name == null) name = custom(i, c);
                    if (device == null) device = i.loadLabel(c);
                }
                // The sound system's own port. Nothing plays from there, unless there are devices behind a receiver.
                if (!known && String.valueOf(port.loadLabel(c)).contains("ARC")) continue;
                if (!known && arc != null && arc == number) continue;
                if (!known) on = awake(manager, port);
                if (name == null) name = String.valueOf(device != null && device.length() > 0 ? device : port.loadLabel(c));
                found.add(new Input(port.getId(), name, known, on));
            }
        } catch (RuntimeException e) { // every maker has its own version of this
            Log.w("ArcVolume", "inputs: " + e);
        }
        return found;
    }

    private static TvInputInfo parent(TvInputInfo of, List<TvInputInfo> all) {
        for (TvInputInfo i : all) if (i.getId().equals(of.getParentId())) return i;
        return null;
    }

    private static boolean awake(TvInputManager manager, TvInputInfo i) {
        return manager.getInputState(i.getId()) == TvInputManager.INPUT_STATE_CONNECTED;
    }

    private static boolean hidden(TvInputInfo i, Context c) {
        try {
            return i.isHidden(c);
        } catch (RuntimeException e) { // it's a setting that not every app may read
            return false;
        }
    }

    private static String custom(TvInputInfo i, Context c) {
        try {
            CharSequence name = i.loadCustomLabel(c);
            return name == null || name.toString().trim().isEmpty() ? null : name.toString().trim();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
