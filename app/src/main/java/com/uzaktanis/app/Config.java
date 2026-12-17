package com.uzaktanis.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Kaynak listesi (RSS siteleri + şirket kariyer sayfaları).
 * GitHub'daki sources.json'dan güncellenir: yeni site eklemek için yeni APK gerekmez.
 */
public class Config {
    static final String URL = "https://raw.githubusercontent.com/alikyya88-boop/UzaktanIs/main/sources.json";

    public static JSONObject load(Context c) {
        SharedPreferences p = Engine.prefs(c);
        try {
            String txt = Sources.get(URL);
            JSONObject o = new JSONObject(txt);
            p.edit().putString("cfg", txt).apply();
            return o;
        } catch (Exception ignored) { }
        try {
            String cached = p.getString("cfg", null);
            if (cached != null) return new JSONObject(cached);
        } catch (Exception ignored) { }
        try (InputStream in = c.getAssets().open("sources.json")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return new JSONObject(b.toString("UTF-8"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}
