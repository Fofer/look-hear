package local.arcvolume;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Looks for a newer Look Hear on GitHub and installs it, only when asked to. GitHub gives each file's checksum, and Android
 * itself refuses an update that isn't signed with the same key as the one installed.
 */
final class Update {
    private static final String RELEASES = "https://api.github.com/repos/Fofer/look-hear/releases?per_page=20",
            FILES = "https://github.com/Fofer/look-hear/releases/download/", NAME = "look-hear.apk";
    private static final int MOST = 50_000_000; // far more than it is, so a wrong answer can't fill the TV

    final String version, address, checksum;
    final int size;
    private final java.util.List<String[]> notes = new java.util.ArrayList<>(); // each recent version and what's new in it, newest first

    private Update(String version, String address, String checksum, int size) {
        this.version = version;
        this.address = address;
        this.checksum = checksum;
        this.size = size;
    }

    interface Progress { void percent(int done); }

    /** How an install went: null for done, or why not. */
    interface Result { void failed(String why); }

    /** The newest release. Not on the main thread. */
    static Update newest() throws IOException {
        HttpURLConnection c = open(RELEASES);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > 1_000_000) throw new IOException("too long");
            }
            JSONArray all = new JSONArray(out.toString("UTF-8"));
            java.util.List<String[]> notes = new java.util.ArrayList<>();
            JSONObject newest = null;
            for (int i = 0; i < all.length(); i++) {
                JSONObject release = all.getJSONObject(i);
                String version = number(release);
                if (release.optBoolean("draft") || release.optBoolean("prerelease") || !version.matches("\\d+(\\.\\d+)?")) continue;
                notes.add(new String[] {version, release.isNull("body") ? "" : release.optString("body")});
                if (newest == null || newer(version, number(newest))) newest = release;
            }
            if (newest == null) throw new IOException("no release");
            java.util.Collections.sort(notes, new java.util.Comparator<String[]>() {
                @Override public int compare(String[] x, String[] y) { return new BigDecimal(y[0]).compareTo(new BigDecimal(x[0])); }
            });
            JSONArray files = newest.getJSONArray("assets");
            for (int i = 0; i < files.length(); i++) {
                JSONObject f = files.getJSONObject(i);
                String address = f.getString("browser_download_url"), sum = f.optString("digest");
                if (!f.getString("name").equals(NAME)) continue;
                if (!address.startsWith(FILES) || !sum.matches("sha256:[0-9a-f]{64}")) throw new IOException("not as expected");
                Update u = new Update(number(newest), address, sum.substring(7), f.getInt("size"));
                u.notes.addAll(notes);
                return u;
            }
            throw new IOException("no file");
        } catch (JSONException e) {
            throw new IOException(e);
        } finally {
            c.disconnect();
        }
    }

    private static String number(JSONObject release) { return release.optString("tag_name").replaceFirst("^v", ""); }

    boolean newerThan(String installed) { return newer(version, installed); }

    /** Versions count up like decimals: 2.8, 2.9, 2.91, 3.0. */
    private static boolean newer(String one, String other) {
        try {
            return new BigDecimal(one).compareTo(new BigDecimal(other)) > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** What's new since the version installed, newest first, each under its number if there are several. */
    CharSequence news(String installed) {
        java.util.List<String[]> said = new java.util.ArrayList<>();
        for (String[] n : notes) {
            String text = plain(n[1]);
            if (newer(n[0], installed) && !text.isEmpty()) said.add(new String[] {n[0], text});
        }
        android.text.SpannableStringBuilder all = new android.text.SpannableStringBuilder();
        for (String[] n : said) {
            if (all.length() > 0) all.append("\n\n");
            if (said.size() > 1 || !n[0].equals(version)) bold(all, "Version " + n[0]).append("\n\n");
            int at = 0;
            java.util.regex.Matcher m = BOLD.matcher(n[1]);
            while (m.find()) {
                bold(all.append(n[1], at, m.start()), m.group(1));
                at = m.end();
            }
            all.append(n[1], at, n[1].length());
        }
        return all;
    }

    private static final java.util.regex.Pattern BOLD = java.util.regex.Pattern.compile("\\*\\*(.+?)\\*\\*");

    private static android.text.SpannableStringBuilder bold(android.text.SpannableStringBuilder to, String text) {
        int from = to.length();
        to.append(text);
        to.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), from, to.length(), 0);
        return to;
    }

    /** GitHub's notes without their markup, other than bold. */
    private static String plain(String notes) {
        return notes.replace("\r", "")
                .replaceAll("(?m)^\\*\\*(Full Changelog|New in this version)\\*\\*.*$", "")
                .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "") // pictures
                .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1") // links, by their words
                .replaceAll("(?m)^#+ +(.+)$", "**$1**")
                .replaceAll("(?m)^[-*] +", "\u2022 ")
                .replace("`", "")
                .replaceAll("\\n{3,}", "\n\n").trim();
    }

    /** Downloads it and makes sure it's what GitHub said it is. Not on the main thread. */
    File download(Context context, Progress progress) throws IOException {
        if (size <= 0 || size > MOST) throw new IOException("wrong size");
        File to = new File(context.getCacheDir(), "update.apk");
        HttpURLConnection c = open(address);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            MessageDigest sum = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[16384];
            int all = 0, said = -1;
            for (int n; (n = in.read(b)) > 0; ) {
                all += n;
                if (all > size) throw new IOException("longer than it should be");
                out.write(b, 0, n);
                sum.update(b, 0, n);
                int percent = (int) (all * 100L / size);
                if (percent != said) progress.percent(said = percent);
            }
            StringBuilder hex = new StringBuilder();
            for (byte d : sum.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", d));
            if (!hex.toString().equals(checksum)) throw new IOException("not what GitHub has");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            c.disconnect();
        }
        PackageInfo p = context.getPackageManager().getPackageArchiveInfo(to.getPath(), 0);
        if (p == null || !context.getPackageName().equals(p.packageName)) throw new IOException("not Look Hear");
        return to;
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Look-Hear"); // the usual one names the TV
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("answered " + code);
        }
        return c;
    }

    private static volatile Result waiting;

    static void forget() { waiting = null; }

    /** Hands it to Android, which asks before installing it. Not on the main thread. */
    static void install(Context context, File apk, Result result) throws IOException {
        waiting = result;
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setInstallReason(PackageManager.INSTALL_REASON_USER);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite(NAME, 0, apk.length())) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                session.fsync(out);
            }
            // Android adds its answer to this, so it has to be changeable. It only ever goes to the receiver below.
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(context, id, new Intent(context, Answer.class), flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            try { installer.abandonSession(id); } catch (RuntimeException gone) { /* it's over already */ }
            throw e;
        } finally {
            apk.delete();
        }
    }

    /** What Android says about the install: that it has to ask first, or why it didn't happen. When it does, the app restarts. */
    public static final class Answer extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            Result r = waiting;
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask == null || r == null) return; // the page was closed
                try {
                    context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    r.failed("This TV wouldn't open its installer.");
                }
                return;
            }
            if (r == null) return;
            r.failed(status == PackageInstaller.STATUS_SUCCESS ? null
                    : status == PackageInstaller.STATUS_FAILURE_ABORTED ? "It wasn't installed."
                    : status == PackageInstaller.STATUS_FAILURE_STORAGE ? "There isn't enough room on the TV."
                    : status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                    ? "This copy wasn't installed from GitHub, so it can't be updated from there." : "The TV wouldn't install it.");
        }
    }
}
