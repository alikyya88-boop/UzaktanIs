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

        root.addView(Ui.text(this, "İlan filtresi", 17, Ui.TEXT, true), Ui.matchWrap(this, 16));
        final android.widget.CheckBox only = new android.widget.CheckBox(this);
        only.setText("Sadece Türkiye'den başvurulabilen veya ülke/ikamet şartı olmayan ilanları göster");
        only.setTextColor(Ui.TEXT);
        only.setTextSize(15);
        only.setChecked(Engine.onlyTR(this));
        only.setOnCheckedChangeListener((v, on) -> Engine.prefs(this).edit().putBoolean("onlyTR", on).apply());
        root.addView(only, Ui.matchWrap(this, 6));
        root.addView(Ui.text(this, "Açıkken ABD, Şili, Kanada, AB çalışma izni gibi başka ülkede ikamet şartı olan ilanlar "
                + "Yeni bölümünde gösterilmez. Şartı belirsiz ilanlar ⚠ işaretiyle gösterilir. Kontrolü Gemini anahtarı varsa "
                + "Gemini, yoksa telefon yapar (telefonun kontrolü daha kaba).", 13, Ui.MUTED, false), Ui.matchWrap(this, 4));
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

        setContentView(sv);
    }
}
