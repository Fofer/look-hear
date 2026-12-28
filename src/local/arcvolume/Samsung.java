package local.arcvolume;

import android.content.Context;
import java.io.IOException;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Samsung soundbars from about 2022 on, with IP control switched on in the SmartThings app. Only
 * reads, apart from asking for the token each reader needs. Not tried on a real one yet: it
 * follows what other projects found.
 */
class Samsung extends Neighbor {
    private static final int BAD_TOKEN = -32700;
    private static final Set<String> MUSIC = new HashSet<>(Arrays.asList("BT", "BLUETOOTH", "WIFI", "WI-FI", "USB"));

    int port = 1516;

    Samsung(Context context) { super(context); }

    @Override boolean makes(Nearby.Device d) { // the brand's TVs answer too
        return d.model.toUpperCase(Locale.ROOT).startsWith("HW-");
    }

    @Override Answer ask(Nearby.Device d) throws IOException, JSONException, GeneralSecurityException {
        if (!"powerOn".equals(call(d.address, "powerControl").optString("power"))) return null;
        String input = call(d.address, "inputSelectControl").optString("inputSource");
        if (MUSIC.contains(input.toUpperCase(Locale.ROOT))) return null;
        int volume = call(d.address, "getVolume").optInt("volume", -1);
        String codec = "";
        try {
            codec = call(d.address, "getCodec").optString("codec").trim();
        } catch (IOException unknown) {
            // Not every model can say.
        }
        return new Answer(new Sound("Samsung " + d.model, Format.named(codec, ""), Modes.NONE, codec), volume);
    }

    /** Calls one of the soundbar's methods without a value, which only reads. */
    private JSONObject call(String address, String method) throws IOException, JSONException, GeneralSecurityException {
        String key = "token " + address;
        String token = Style.prefs(context).getString(key, null);
        for (int i = 0; ; i++) {
            if (token == null) {
                JSONObject made = post(address, "createAccessToken", null).optJSONObject("result");
                token = made == null ? "" : made.optString("AccessToken");
                if (token.isEmpty()) throw new IOException("no token");
                Style.prefs(context).edit().putString(key, token).apply(); // it only keeps a few, so don't ask for more
            }
            JSONObject answer = post(address, method, token), result = answer.optJSONObject("result");
            if (result != null) return result;
            JSONObject error = answer.optJSONObject("error");
            if (i > 0 || (error != null ? error : answer).optInt("code") != BAD_TOKEN) throw new IOException(method + ": " + answer);
            token = null; // others asked for tokens since, and this one was dropped
        }
    }

    private JSONObject post(String address, String method, String token) throws IOException, JSONException, GeneralSecurityException {
        JSONObject ask = new JSONObject().put("jsonrpc", "2.0").put("method", method).put("id", 1);
        if (token != null) ask.put("params", new JSONObject().put("AccessToken", token));
        HttpsURLConnection c = (HttpsURLConnection) new URL("https://" + address + ":" + port + "/").openConnection();
        try {
            // It signs its own certificate, so there's nothing to check it against. Nothing private is sent.
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(null, new TrustManager[] {ANY}, new SecureRandom());
            c.setSSLSocketFactory(tls.getSocketFactory());
            c.setHostnameVerifier(new HostnameVerifier() {
                @Override public boolean verify(String host, SSLSession session) { return true; }
            });
            c.setConnectTimeout(700);
            c.setReadTimeout(1500);
            c.setInstanceFollowRedirects(false);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            c.getOutputStream().write(ask.toString().getBytes("UTF-8"));
            return new JSONObject(Nearby.text(c.getInputStream()));
        } finally {
            c.disconnect();
        }
    }

    private static final X509TrustManager ANY = new X509TrustManager() {
        @Override public void checkClientTrusted(X509Certificate[] chain, String type) { }
        @Override public void checkServerTrusted(X509Certificate[] chain, String type) { }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    };
}
