package com.uzaktanis.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

/** Ayarlar: Gemini API anahtarı (hızlı ve kaliteli Türkçe çeviri için). */
public class SettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.column(this);
        int p = Ui.dp(this, 16);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        root.addView(Ui.text(this, "⚙ Ayarlar", 22, Ui.TEXT, true));

        Button report = Ui.button(this, "📊 Kaynak raporunu kopyala", Ui.ACCENT);
        report.setOnClickListener(v -> {
            String txt = Db.get(this).sourceReport() + "\nBulut: " + Engine.prefs(this).getString("cloudStatus", "-")
                    + "\nUlaşma kontrolü: " + Engine.prefs(this).getString("cloudCheck", "-");
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Kaynak raporu", txt));
            Toast.makeText(this, "Rapor kopyalandı – Claude sohbetine yapıştır", Toast.LENGTH_LONG).show();
        });
        root.addView(report, Ui.matchWrap(this, 12));
        String cs = Engine.prefs(this).getString("cloudStatus", "");
        root.addView(Ui.text(this, "☁ Bulut taraması (GitHub, 6 saatte bir): " + (cs.isEmpty() ? "henüz indirilmedi (⟳ Yenile)" : cs),
                13, cs.startsWith("❌") ? Ui.RED : Ui.MUTED, false), Ui.matchWrap(this, 4));
        String cc = Engine.prefs(this).getString("cloudCheck", "");
        if (!cc.isEmpty()) root.addView(Ui.text(this, "🔎 Ulaşma kontrolü: " + cc, 13,
                cc.contains("❌") || cc.contains("⚠") ? Ui.AMBER : Ui.GREEN, false), Ui.matchWrap(this, 4));

        root.addView(Ui.text(this, "İlan filtresi: sadece Türkiye'yi açıkça yazan (Türkiye'den başvuru kabul ettiğini belirten) uzaktan "
                + "ilanlar gösterilir. Diğerleri ve staj ilanları elenir.", 13, Ui.MUTED, false), Ui.matchWrap(this, 12));
        root.addView(Ui.text(this, "Çeviri için Gemini API anahtarı", 17, Ui.TEXT, true), Ui.matchWrap(this, 16));
        root.addView(Ui.text(this, "Anahtar girersen ilanlar Gemini ile çevrilir: birkaç saniyede, çok daha doğal Türkçe. "
                + "CallCoach'ta kullandığın anahtarın aynısını kullanabilirsin. Ücretsiz alınır: aşağıdaki düğmeye bas → "
                + "Google hesabınla gir → \"Create API key\" → anahtarı kopyala ve buraya yapıştır.\n\n"
                + "Anahtar boş kalırsa telefonun kendi çeviri modeli (ML Kit) kullanılır.", 14, Ui.MUTED, false),
                Ui.matchWrap(this, 6));

        Button get = Ui.button(this, "🔑 Anahtar al (Google AI Studio)", Ui.CARD);
        get.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")));
            } catch (Exception ignored) { }
        });
        root.addView(get, Ui.matchWrap(this, 12));

        final EditText key = new EditText(this);
        key.setText(Gemini.key(this));
        key.setHint("AIza…");
        key.setTextColor(Ui.TEXT);
        key.setHintTextColor(Ui.MUTED);
        key.setSingleLine(true);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        key.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 10)));
        key.setPadding(p, p / 2, p, p / 2);
        root.addView(key, Ui.matchWrap(this, 10));

        Button save = Ui.button(this, "💾 Kaydet", Ui.GREEN);
        save.setOnClickListener(v -> {
            String k = key.getText().toString().trim();
            Engine.prefs(this).edit().putString("geminiKey", k).apply();
            if (!k.isEmpty()) {
                // Daha önce çevrilemeyen başlıklar Gemini ile yeniden denensin
                Db.get(this).resetUntranslatedFallbacks();
                Engine.translateTitles(this);
            }
            Toast.makeText(this, k.isEmpty() ? "Anahtar silindi" : "Kaydedildi", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(save, Ui.matchWrap(this, 12));

        // ---- JSearch ----
        root.addView(Ui.text(this, "LinkedIn / Indeed / Glassdoor ilanları (JSearch)", 17, Ui.TEXT, true), Ui.matchWrap(this, 24));
        root.addView(Ui.text(this, "NOT: Tarama artık bulutta (GitHub) yapılıyor. JSearch anahtarı GitHub'daki gizli ayara "
                + "(JSEARCH_KEY) eklendiyse buradaki kutu kullanılmaz; sadece bulut çalışmazsa yedek olarak kullanılır.",
                13, Ui.AMBER, false), Ui.matchWrap(this, 6));
        root.addView(Ui.text(this, "Anahtar girersen uygulama günde bir kez LinkedIn, Indeed, Glassdoor ve Google'ın "
                + "topladığı diğer büyük sitelerdeki Türkiye uzaktan ilanlarını da getirir. Ücretsiz plan: ayda 200 istek "
                + "(uygulama günde ~4 kullanır, sınırı aşmaz). Kart istemez.\n\nAlmak için: aşağıdaki düğme → kayıt ol → "
                + "panelde API anahtarını (API key) kopyala → buraya yapıştır.", 14, Ui.MUTED, false), Ui.matchWrap(this, 6));
        Button getJs = Ui.button(this, "🔑 JSearch anahtarı al (OpenWebNinja)", Ui.CARD);
        getJs.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://app.openwebninja.com/signup")));
            } catch (Exception ignored) { }
        });
        root.addView(getJs, Ui.matchWrap(this, 12));
        final EditText jsKey = new EditText(this);
        jsKey.setText(Engine.prefs(this).getString("jsearchKey", ""));
        jsKey.setHint("JSearch API anahtarı");
        jsKey.setTextColor(Ui.TEXT);
        jsKey.setHintTextColor(Ui.MUTED);
        jsKey.setSingleLine(true);
        jsKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        jsKey.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 10)));
        jsKey.setPadding(p, p / 2, p, p / 2);
        root.addView(jsKey, Ui.matchWrap(this, 10));
        String month = new java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(new java.util.Date());
        int used = month.equals(Engine.prefs(this).getString("jsMonth", "")) ? Engine.prefs(this).getInt("jsUsed", 0) : 0;
        root.addView(Ui.text(this, "Bu ay kullanılan: " + used + " / 200", 13, Ui.MUTED, false), Ui.matchWrap(this, 6));
        root.addView(Ui.text(this, Db.get(this).jsearchSummary(), 13, Ui.MUTED, false), Ui.matchWrap(this, 4));
        String jsStatus = Engine.prefs(this).getString("jsStatus", "");
        root.addView(Ui.text(this, "Son JSearch durumu: " + (jsStatus.isEmpty() ? "henüz çalışmadı (⟳ Yenile'ye bas)" : jsStatus),
                13, jsStatus.startsWith("❌") ? Ui.RED : Ui.MUTED, false), Ui.matchWrap(this, 4));
        Button saveJs = Ui.button(this, "💾 JSearch anahtarını kaydet", Ui.GREEN);
        saveJs.setOnClickListener(v -> {
            String k = jsKey.getText().toString().trim();
            Engine.prefs(this).edit().putString("jsearchKey", k).putLong("lastJs", 0).putBoolean("jsFirstDone", false).apply();
            Toast.makeText(this, k.isEmpty() ? "Anahtar silindi" : "Kaydedildi · ⟳ Yenile'ye bas", Toast.LENGTH_LONG).show();
            finish();
        });
        root.addView(saveJs, Ui.matchWrap(this, 12));

        setContentView(sv);
    }
}
