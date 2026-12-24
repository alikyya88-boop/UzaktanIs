package com.uzaktanis.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Ayarlar: üstte durum, ortada çeviri anahtarı, altta (kapalı) yedek ayarlar. */
public class SettingsActivity extends Activity {
    int p;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.column(this);
        p = Ui.dp(this, 16);
        root.setPadding(p, p, p, p);
        sv.addView(root);
        android.content.SharedPreferences pr = Engine.prefs(this);

        root.addView(Ui.text(this, "⚙ Ayarlar", 22, Ui.TEXT, true));

        // ---------- 1) DURUM ----------
        LinearLayout st = card(root, "Durum");
        String cs = pr.getString("cloudStatus", "");
        line(st, cs.isEmpty() ? "☁ Bulut taraması: henüz indirilmedi (ana ekranda ⟳ Yenile)" : "☁ " + cs.replace("✅ ", ""),
                cs.startsWith("❌") ? Ui.RED : Ui.TEXT);
        String cc = pr.getString("cloudCheck", "");
        if (!cc.isEmpty()) line(st, "🔎 " + cc, cc.contains("❌") || cc.contains("⚠") ? Ui.AMBER : Ui.GREEN);
        line(st, pr.getBoolean("cloudEverOk", false)
                ? "🔵 LinkedIn / Indeed ilanları bulutta otomatik aranıyor. Senin bir şey yapmana gerek yok."
                : "🔵 LinkedIn / Indeed: bulut henüz bağlanmadı.", Ui.MUTED);
        line(st, "Filtre: 🇹🇷 Türkiye'yi açıkça yazan, 🌍 ülke şartı olmayan uzaktan ilanlar. Staj ilanları elenir.", Ui.MUTED);
        Button report = Ui.button(this, "📊 Raporu kopyala (Claude'a göndermek için)", Ui.CARD);
        report.setTextSize(14);
        report.setOnClickListener(v -> {
            String txt = Db.get(this).sourceReport() + "\nBulut: " + pr.getString("cloudStatus", "-")
                    + "\nUlaşma kontrolü: " + pr.getString("cloudCheck", "-");
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Kaynak raporu", txt));
            Toast.makeText(this, "Rapor kopyalandı", Toast.LENGTH_SHORT).show();
        });
        st.addView(report, Ui.matchWrap(this, 10));

        // ---------- 2) ÇEVİRİ ----------
        LinearLayout tr = card(root, "Türkçe çeviri (Gemini)");
        line(tr, Gemini.has(this) ? "✅ Anahtar kayıtlı. İlanlar Gemini ile çevriliyor." : "Anahtar yok: telefonun kendi çevirisi denenir.",
                Gemini.has(this) ? Ui.GREEN : Ui.AMBER);
        final EditText key = keyField(tr, Gemini.key(this), "Gemini API anahtarı");
        LinearLayout row = Ui.row(this);
        Button save = Ui.button(this, "💾 Kaydet", Ui.GREEN);
        save.setOnClickListener(v -> {
            String k = key.getText().toString().trim();
            pr.edit().putString("geminiKey", k).apply();
            if (!k.isEmpty()) {
                Db.get(this).resetUntranslatedFallbacks();
                Engine.translateTitles(this);
            }
            Toast.makeText(this, k.isEmpty() ? "Anahtar silindi" : "Kaydedildi", Toast.LENGTH_SHORT).show();
            finish();
        });
        Button get = Ui.button(this, "🔑 Yeni anahtar al", Ui.CARD);
        get.setOnClickListener(v -> open("https://aistudio.google.com/app/apikey"));
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1);
        l2.leftMargin = Ui.dp(this, 8);
        row.addView(save, l1);
        row.addView(get, l2);
        tr.addView(row, Ui.matchWrap(this, 10));

        // ---------- 3) YEDEK AYARLAR (kapalı) ----------
        final Button more = Ui.button(this, "▸ Yedek ayarlar (normalde gerekmez)", Ui.BG);
        more.setTextSize(13);
        more.setTextColor(Ui.MUTED);
        root.addView(more, Ui.matchWrap(this, 18));
        final LinearLayout backup = card(root, "Yedek: telefondan LinkedIn/Indeed araması");
        backup.setVisibility(View.GONE);
        more.setOnClickListener(v -> {
            boolean show = backup.getVisibility() != View.VISIBLE;
            backup.setVisibility(show ? View.VISIBLE : View.GONE);
            more.setText((show ? "▾" : "▸") + " Yedek ayarlar (normalde gerekmez)");
        });
        line(backup, "Bu anahtar sadece bulut taraması çalışmazsa kullanılır. Asıl anahtar GitHub'da (JSEARCH_KEY).", Ui.MUTED);
        final EditText jsKey = keyField(backup, pr.getString("jsearchKey", ""), "JSearch API anahtarı");
        Button saveJs = Ui.button(this, "💾 Yedek anahtarı kaydet", Ui.CARD);
        saveJs.setOnClickListener(v -> {
            String k = jsKey.getText().toString().trim();
            pr.edit().putString("jsearchKey", k).putLong("lastJs", 0).putBoolean("jsFirstDone", false).apply();
            Toast.makeText(this, k.isEmpty() ? "Anahtar silindi" : "Kaydedildi", Toast.LENGTH_SHORT).show();
            finish();
        });
        backup.addView(saveJs, Ui.matchWrap(this, 10));

        TextView ver = Ui.text(this, "Uzaktan İş · sürüm " + version(), 13, Ui.MUTED, false);
        ver.setGravity(android.view.Gravity.CENTER);
        root.addView(ver, Ui.matchWrap(this, 18));

        setContentView(sv);
    }

    String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = Ui.column(this);
        c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));
        c.setPadding(p, p, p, p);
        c.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        root.addView(c, Ui.matchWrap(this, 14));
        return c;
    }

    TextView line(LinearLayout c, String text, int color) {
        TextView t = Ui.text(this, text, 14, color, false);
        c.addView(t, Ui.matchWrap(this, 8));
        return t;
    }

    EditText keyField(LinearLayout c, String value, String hint) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        e.setSingleLine(true);
        // Anahtar gizli gösterilir (ekran görüntüsünde görünmesin)
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setBackground(Ui.round(Ui.BG, Ui.dp(this, 10)));
        e.setPadding(p, p / 2, p, p / 2);
        c.addView(e, Ui.matchWrap(this, 10));
        return e;
    }

    void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) { }
    }
}
