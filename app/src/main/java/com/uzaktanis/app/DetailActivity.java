package com.uzaktanis.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DetailActivity extends Activity {
    private static final ExecutorService BG = Executors.newCachedThreadPool();

    Job j;
    TextView desc;
    Button toggle, retry;
    TextView eligTv;
    String plain = "";
    String translated;
    boolean showTr = true;
    volatile boolean alive = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Engine.detailOpen++;
        getWindow().setStatusBarColor(Ui.BG);
        String key = getIntent().getStringExtra("key");
        j = key == null ? null : Db.get(this).get(key);
        if (j == null) {
            finish();
            return;
        }
        Context c = this;
        ScrollView sv = new ScrollView(c);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout col = Ui.column(c);
        int p = Ui.dp(c, 16);
        col.setPadding(p, p, p, p * 2);
        sv.addView(col);

        col.addView(Ui.text(c, Util.sourceName(j.source) + " · " + Util.ago(j.pubTs) + " (" + Util.date(j.pubTs) + ")",
                13, Ui.MUTED, false));
        if ("RemoteJobs.org".equals(j.source)) {
            // Servisin ücretsiz kullanım şartı: siteye görünür bağlantı
            TextView by = Ui.text(c, "Powered by RemoteJobs.org", 13, Ui.ACCENT, false);
            by.setOnClickListener(v -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://remotejobs.org"))); } catch (Exception ignored) { }
            });
            col.addView(by, Ui.matchWrap(c, 2));
        }
        col.addView(Ui.text(c, j.shownTitle(), 22, Ui.TEXT, true), Ui.matchWrap(c, 6));
        if (j.titleTr != null && !j.titleTr.equals(j.title)) {
            col.addView(Ui.text(c, j.title, 14, Ui.MUTED, false), Ui.matchWrap(c, 2));
        }
        StringBuilder m = new StringBuilder();
        if (!j.company.isEmpty()) m.append("🏢 ").append(j.company).append('\n');
        if (!j.shownLocation().isEmpty()) {
            m.append("📍 ").append(j.shownLocation());
            if (j.locTr != null && !j.locTr.equals(j.location)) m.append("  (").append(j.location).append(')');
            m.append('\n');
        }
        if (!j.jobType.isEmpty()) m.append("💼 ").append(j.jobType).append('\n');
        if (!j.salary.isEmpty()) m.append("💰 ").append(j.salary).append('\n');
        String st;
        switch (j.status) {
            case Db.FAV: st = "⭐ Favorilerde"; break;
            case Db.APPLIED: st = "✅ Başvuruldu: " + Util.date(j.appliedTs); break;
            case Db.REJECTED: st = "✖ Elendi"; break;
            default: st = "Yeni ilan";
        }
        m.append("Durum: ").append(st);
        col.addView(Ui.text(c, m.toString(), 15, Ui.TEXT, false), Ui.matchWrap(c, 12));
        eligTv = Ui.text(c, Elig.label(j.elig, j.eligNote), 15, Elig.color(j.elig), true);
        col.addView(eligTv, Ui.matchWrap(c, 8));
        if (j.elig == Elig.PENDING) {
            final Context app0 = getApplicationContext();
            BG.execute(() -> {
                try {
                    Elig.classify(j);
                } catch (Exception ex) {
                    j.elig = Elig.UNKNOWN;
                }
                Db.get(app0).saveElig(j.key, j.elig, j.eligNote);
                runOnUiThread(() -> {
                    if (!alive) return;
                    eligTv.setText(Elig.label(j.elig, j.eligNote));
                    eligTv.setTextColor(Elig.color(j.elig));
                });
            });
        }

        // Durum butonları
        LinearLayout row = Ui.row(c);
        switch (j.status) {
            case Db.NEW:
                addAction(row, "⭐ Favori", Ui.AMBER, Db.FAV);
                addAction(row, "✖ Ele", Ui.RED, Db.REJECTED);
                break;
            case Db.FAV:
                addAction(row, "✅ Başvurdum", Ui.GREEN, Db.APPLIED);
                addAction(row, "✖ Ele", Ui.RED, Db.REJECTED);
                break;
            case Db.APPLIED:
                addAction(row, "↩ Favorilere geri al", Ui.MUTED, Db.FAV);
                break;
            default:
                addAction(row, "↩ Geri al", Ui.MUTED, Db.NEW);
        }
        col.addView(row, Ui.matchWrap(c, 14));

        // Başvuru bağlantıları
        col.addView(Ui.text(c, "Başvuru", 17, Ui.TEXT, true), Ui.matchWrap(c, 18));
        addLink(col, "🔗 İlanı aç (" + Util.sourceName(j.source) + ")", Ui.ACCENT, j.url);
        if (!j.applyUrl.isEmpty() && !j.applyUrl.equals(j.url)) {
            addLink(col, "📝 Başvuru sayfasına git", Ui.GREEN, j.applyUrl);
        }
        if (!j.company.isEmpty()) {
            addLink(col, "🏢 " + j.company + " kariyer sayfasını ara", Ui.CARD,
                    "https://www.google.com/search?q=" + Uri.encode(j.company + " careers jobs"));
        }
        java.util.List<String> found = Util.links(j.descHtml, Util.host(j.url));
        if (!found.isEmpty()) {
            col.addView(Ui.text(c, "İlan içindeki bağlantılar (şirket sitesi / başvuru e-postası):", 13, Ui.MUTED, false),
                    Ui.matchWrap(c, 12));
            TextView lt = Ui.text(c, android.text.TextUtils.join("\n\n", found), 14, Ui.ACCENT, false);
            lt.setAutoLinkMask(android.text.util.Linkify.WEB_URLS | android.text.util.Linkify.EMAIL_ADDRESSES);
            lt.setLinkTextColor(Ui.ACCENT);
            lt.setText(android.text.TextUtils.join("\n\n", found));
            lt.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            col.addView(lt, Ui.matchWrap(c, 6));
        }

        toggle = Ui.button(c, "Orijinal metni göster", Ui.CARD);
        toggle.setOnClickListener(v -> {
            showTr = !showTr;
            showDesc();
        });
        col.addView(Ui.text(c, "İlan açıklaması", 17, Ui.TEXT, true), Ui.matchWrap(c, 18));
        col.addView(toggle, Ui.matchWrap(c, 8));
        retry = Ui.button(c, "⟳ Çeviriyi tekrar dene", Ui.AMBER);
        retry.setVisibility(android.view.View.GONE);
        retry.setOnClickListener(v -> {
            retry.setVisibility(android.view.View.GONE);
            desc.setText("Açıklama Türkçeye çevriliyor…\n\n" + plain);
            translateDesc();
        });
        col.addView(retry, Ui.matchWrap(c, 8));
        desc = Ui.text(c, "", 15, Ui.TEXT, false);
        desc.setTextIsSelectable(true);
        col.addView(desc, Ui.matchWrap(c, 8));

        setContentView(sv);

        plain = Util.plain(j.descHtml);
        translated = j.descTr;
        if (translated != null && !"tr".equals(j.lang) && !"x".equals(j.lang)
                && (translated.equals(plain) || !looksTurkish(translated))) {
            translated = null; // önceki sürümde yanlışlıkla İngilizce kaydedilmiş
        }
        if (plain.isEmpty() && "greenhouse".equals(j.source)) {
            desc.setText("Açıklama şirket sitesinden indiriliyor…");
            final String gKey = j.key;
            final Context app = getApplicationContext();
            BG.execute(() -> {
                try {
                    String html = Sources.greenhouseDesc(gKey);
                    Db.get(app).saveDescHtml(gKey, html);
                    final String pl = Util.plain(html);
                    runOnUiThread(() -> {
                        if (!alive) return;
                        plain = pl;
                        if (plain.isEmpty()) {
                            desc.setText("Açıklama alınamadı. \"İlanı aç\" ile şirket sitesinde oku.");
                        } else {
                            desc.setText("Açıklama Türkçeye çevriliyor…\n\n" + plain);
                            translateDesc();
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> { if (alive) desc.setText("Açıklama indirilemedi. \"İlanı aç\" ile şirket sitesinde oku."); });
                }
            });
        } else if (plain.isEmpty()) {
            desc.setText("Bu kaynak açıklama vermemiş. Ayrıntılar için \"İlanı aç\" butonuna bas.");
            toggle.setVisibility(android.view.View.GONE);
        } else if (translated != null) {
            showDesc();
        } else {
            desc.setText("Açıklama Türkçeye çevriliyor…\n\n" + plain);
            translateDesc();
        }
    }

    void addAction(LinearLayout row, String text, int color, int to) {
        Button b = Ui.button(this, text, color);
        b.setOnClickListener(v -> {
            Db.get(this).setStatus(j.key, to);
            String m;
            switch (to) {
                case Db.FAV: m = "⭐ Favorilere eklendi"; break;
                case Db.APPLIED: m = "✅ Başvurulara taşındı"; break;
                case Db.REJECTED: m = "✖ Elendi"; break;
                default: m = "↩ Geri alındı";
            }
            Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
            finish();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) lp.leftMargin = Ui.dp(this, 8);
        row.addView(b, lp);
    }

    /** Metinde Türkçe harf var mı? (uzun metinde hiç yoksa çeviri olmamıştır) */
    static boolean looksTurkish(String s) {
        if (s == null) return false;
        if (s.length() < 150) return true;
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if ("çğışöüÇĞİŞÖÜ".indexOf(s.charAt(i)) >= 0 && ++n >= 3) return true;
        }
        return false;
    }

    void addLink(LinearLayout col, String text, int color, String url) {
        // İlan verisi dışarıdan geliyor: yalnızca web adresi açılır
        if (!Util.isWeb(url)) return;
        Button b = Ui.button(this, text, color);
        b.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                Toast.makeText(this, "Bağlantı açılamadı", Toast.LENGTH_SHORT).show();
            }
        });
        col.addView(b, Ui.matchWrap(this, 8));
    }

    void showDesc() {
        if (showTr && translated != null) {
            desc.setText(translated);
            toggle.setText("Orijinal metni göster");
        } else {
            desc.setText(plain);
            toggle.setText(translated != null ? "Türkçesini göster" : "Orijinal metin gösteriliyor");
        }
    }

    /** Uzun ilan satır sonlarından bölünüp parça parça çevrilir; metnin sonu çevrilmeden kalmaz. */
    static String translateAll(Gemini g, String text) throws Exception {
        final int max = 15000;
        StringBuilder out = new StringBuilder();
        int from = 0;
        while (from < text.length()) {
            int to = Math.min(text.length(), from + max);
            if (to < text.length()) {
                int nl = text.lastIndexOf('\n', to);
                if (nl > from) to = nl;
            }
            String part = text.substring(from, to).trim();
            from = to;
            if (part.isEmpty()) continue;
            String tr = g.translateJob(part);
            if (tr == null || tr.trim().isEmpty()) throw new Exception("Gemini boş çeviri döndürdü");
            if (out.length() > 0) out.append("\n\n");
            out.append(tr);
        }
        return out.toString();
    }

    void translateDesc() {
        final String key = j.key;
        final String text = plain;
        final String known = j.lang;
        final Context app = getApplicationContext();
        BG.execute(() -> {
            try {
                if (Gemini.has(app)) {
                    runOnUiThread(() -> {
                        if (alive && translated == null) desc.setText("⏳ Gemini ile çevriliyor (birkaç saniye)…\n\n" + text);
                    });
                    Gemini g = new Gemini(app);
                    String trRaw = translateAll(g, text);
                    if (trRaw == null || trRaw.trim().isEmpty() || !looksTurkish(trRaw)) {
                        throw new Exception("Gemini boş/İngilizce çeviri döndürdü");
                    }
                    final String tr = trRaw;
                    Db.get(app).saveDesc(key, tr, "gem");
                    runOnUiThread(() -> {
                        if (!alive) return;
                        translated = tr;
                        showDesc();
                    });
                    if (j.checked == 1 && j.elig != Elig.PENDING) return;
                    int eTmp = j.elig;
                    String nTmp = j.eligNote;
                    try {
                        org.json.JSONObject res = g.checkElig(j.title, j.location, Elig.snippet(text, 1500));
                        eTmp = Elig.fromGemini(res.optString("e", "?"), j.elig);
                        nTmp = eTmp == Elig.BLOCKED ? res.optString("n", j.eligNote) : null;
                    } catch (Exception ignored) { }
                    final int e = eTmp;
                    final String n = nTmp;
                    Db.get(app).saveElig(key, e, n);
                    runOnUiThread(() -> {
                        if (!alive) return;
                        j.elig = e;
                        j.eligNote = n;
                        eligTv.setText(Elig.label(e, n));
                        eligTv.setTextColor(Elig.color(e));
                    });
                    return;
                }
                String lang = "gem".equals(known) ? null : known;
                if (lang == null) {
                    String sample = text.length() > 600 ? text.substring(0, 600) : text;
                    lang = Tr.detect(j.title + ". " + sample);
                }
                final String fl = lang;
                if ("x".equals(lang) || "tr".equals(lang)) {
                    Db.get(app).saveDesc(key, text, fl);
                    runOnUiThread(() -> {
                        if (!alive) return;
                        translated = text;
                        showDesc();
                    });
                    return;
                }
                if (!Tr.isReady(lang)) {
                    runOnUiThread(() -> {
                        if (alive && translated == null)
                            desc.setText("Çeviri modeli indiriliyor (~30 MB, sadece bir kez)…\n\n" + text);
                    });
                    Tr.ensure(lang, 60);
                }
                String tr = Tr.longText(text, lang, (done, total, partial) -> runOnUiThread(() -> {
                    if (alive && translated == null && done < total)
                        desc.setText(partial + "\n\n⏳ Çeviri sürüyor (" + done + "/" + total + ")…");
                }));
                Db.get(app).saveDesc(key, tr, fl);
                runOnUiThread(() -> {
                    if (!alive) return;
                    translated = tr;
                    showDesc();
                });
            } catch (Exception e) {
                final String msg = e.getMessage();
                runOnUiThread(() -> {
                    if (!alive) return;
                    desc.setText("Çeviri yapılamadı: " + msg + "\n\nOrijinal metin:\n\n" + text);
                    retry.setVisibility(android.view.View.VISIBLE);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (alive) Engine.detailOpen = Math.max(0, Engine.detailOpen - 1);
        alive = false;
        super.onDestroy();
    }
}
