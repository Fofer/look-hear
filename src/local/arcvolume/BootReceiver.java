package local.arcvolume;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Hisense's firmware can refuse to start the accessibility service during boot
 * and never retries. Android finishes connecting it as soon as anything else
 * starts this process, so merely receiving this broadcast is enough.
 *
 * The TV disables this receiver until the app is allowed to start by itself in
 * Device Assistant > Self-launched applications.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Log.i("ArcVolume", "woken by " + intent.getAction());
        WakeJob.ensureScheduled(context);
    }
}
