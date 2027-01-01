package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** A still picture of the whole pill as the settings have it now, for a saved look or one to copy. */
final class LookShot {
    private LookShot() { }

    /** The pill as it's set up now, at its real size, with a sample volume. */
    static Bitmap now(Context c) {
        PillView v = new PillView(c);
        Theme theme = Theme.load(c);
        v.setTheme(theme, Tint.load(c, theme));
        v.setNumberFont(NumberFont.load(c, theme));
        v.setTextMatches(NumberFont.matches(c));
        v.setTextTint(Tint.loadText(c));
        v.setNumberScale(NumberSize.load(c).scale);
        v.setBeside(Beside.load(c));
        v.setWater(Water.load(c));
        v.setIconFrom(c);
        v.setCircle(Icon.circled(c, false));
        v.setIconMatches(Icon.colored(c, false));
        v.setIconTint(Tint.loadIcon(c));
        v.setIconCut(Tint.iconCut(c));
        v.setLook(Icon.load(c), FormatStyle.load(c).apply(Format.decode(59), false), Modes.allowed(c)); // as if it's playing Atmos
        v.setSample(Style.load(c), false);
        float dp = c.getResources().getDisplayMetrics().density;
        int w = Math.round(PillView.WIDTH_DP * dp), h = Math.round(PillView.HEIGHT_DP * dp);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    private static File file(Context c, int slot) { return new File(c.getFilesDir(), "saved_look_" + slot + ".png"); }

    private static File pourFile(Context c, int slot) { return new File(c.getFilesDir(), "saved_pour_" + slot + ".png"); }

    /** The animation now, or none. */
    static Pour pour(Context c) {
        Rotation r = Rotation.load(c);
        return r == Rotation.OFF ? Pour.NONE : r.current(c);
    }

    /** A picture of the animation, as on its tile, or null if there's none. */
    static Bitmap pourNow(Context c) {
        Pour pour = pour(c);
        if (pour == Pour.NONE) return null;
        Theme theme = Theme.load(c);
        return PourPicture.draw(c, pour, Tint.load(c, theme).top);
    }

    /** What's in a look, in a few words: the style and theme, the animation, the icon and the sound label. */
    static String words(Context c) {
        Rotation r = Rotation.load(c);
        Pour pour = pour(c);
        String moving = r == Rotation.OFF || pour == Pour.NONE ? "No animation" : r == Rotation.SINGLE ? pour.title
                : r == Rotation.ORDER ? "Animations in turn" : "Animations shuffled";
        Icon icon = Icon.load(c);
        FormatStyle label = FormatStyle.load(c);
        return Style.load(c).title + ", " + Theme.load(c).title + "\n" + moving + "\n"
                + (icon == Icon.NONE ? "No icon" : icon.title + " icon") + "\n" + (label == FormatStyle.HIDE ? "No sound label" : label.title);
    }

    static void keep(Context c, int slot) {
        try (FileOutputStream out = new FileOutputStream(file(c, slot))) {
            now(c).compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException | RuntimeException e) {
            file(c, slot).delete(); // no picture is better than half of one
        }
        Bitmap pour = null;
        try {
            pour = pourNow(c);
        } catch (RuntimeException | OutOfMemoryError e) {
            pour = null;
        }
        if (pour == null) {
            pourFile(c, slot).delete();
            return;
        }
        try (FileOutputStream out = new FileOutputStream(pourFile(c, slot))) {
            pour.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException | RuntimeException e) {
            pourFile(c, slot).delete();
        }
    }

    /** The animation's picture kept with a saved look, or null if it has none. */
    static Bitmap pourOf(Context c, int slot) {
        File f = pourFile(c, slot);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** The picture kept with a saved look, or null if there isn't one. */
    static Bitmap of(Context c, int slot) {
        File f = file(c, slot);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    static void forget(Context c, int slot) {
        file(c, slot).delete();
        pourFile(c, slot).delete();
    }
}
