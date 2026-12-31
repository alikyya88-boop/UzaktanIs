package com.uzaktanis.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** İlan toplama ve başlık çevirisi arka plan işleri. */
public class Engine {
    public interface Listener {
        void status(String msg, boolean reloadList, boolean refreshDone);
    }

    public static volatile Listener listener;
    private static final ExecutorService FETCH = Executors.newSingleThreadExecutor();
    private static final ExecutorService TRANSLATE = Executors.newSingleThreadExecutor();
    /** İlan detayı açıkken arka plan başlık çevirisi durur: önce senin açtığın ilan çevrilir. */
    public static volatile int detailOpen = 0;
    public static final AtomicBoolean refreshing = new AtomicBoolean(false);
    private static final AtomicBoolean translating = new AtomicBoolean(false);

    /** Son yenileme internet olmadığı için yapılamadı mı? */
    public static volatile boolean noNet;

    static void post(String m, boolean reload, boolean done) {
        Listener l = listener;
        if (l != null) l.status(m, reload, done);
    }

    /** Ayar: sadece Türkiye'den başvurulabilen / ülke şartı olmayan ilanları göster (varsayılan açık). */
    public static boolean onlyTR(Context c) {
        return true; // artık her zaman: sadece Türkiye + ülke şartı olmayan ilanlar
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    private static class Src {
        final String name;
        final Callable<List<Job>> call;
        Src(String n, Callable<List<Job>> c) { name = n; call = c; }
    }

    public static boolean refresh(Context ctx) {
        final Context app = ctx.getApplicationContext();
        if (!refreshing.compareAndSet(false, true)) return false;
        FETCH.execute(() -> {
            String msg;
            try {
                msg = runRefresh(app);
            } catch (Throwable t) {
                msg = "Hata: " + t.getMessage();
            }
            refreshing.set(false);
            post(msg, true, true);
            if (!noNet) translateTitles(app);
        });
        return true;
    }

    static final String CLOUD_URL = "https://raw.githubusercontent.com/alikyya88-boop/UzaktanIs/data/jobs.json";

    /** Bulut taraması (GitHub, 6 saatte bir) sonucunu indirir. Olmazsa null döner, telefon kendisi tarar. */
    private static String runCloud(Context app) throws Exception {
        SharedPreferences p = prefs(app);
        long now = System.currentTimeMillis();
        post("Buluttaki hazır tarama indiriliyor…", false, false);
        org.json.JSONObject o = new org.json.JSONObject(Sources.get(CLOUD_URL + "?t=" + (now / 600000)));
        long gen = o.optLong("generated", 0);
        if (now - gen > 2 * Db.DAY) {
            p.edit().putString("cloudStatus", "⚠ Bulut taraması eski (" + Util.date(gen) + "), telefon tarıyor").apply();
            return null;
        }
        org.json.JSONArray a = o.optJSONArray("jobs");
        List<Job> all = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            org.json.JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            Job j = new Job();
            j.key = x.optString("k");
            j.dupKey = x.optString("dk");
            j.source = x.optString("s");
            j.title = x.optString("t");
            j.company = x.optString("c");
            j.location = x.optString("l");
            j.jobType = x.optString("jt");
            j.salary = x.optString("sal");
            j.url = x.optString("u");
            j.applyUrl = x.optString("au");
            j.descHtml = x.optString("d");
            j.pubTs = x.optLong("ts", now);
            j.elig = x.optInt("e", Elig.UNKNOWN);
            j.checked = j.elig == Elig.TURKEY ? 1 : 0; // bulut doğruladı: Gemini sadece çevirsin
            if (j.key.isEmpty() || j.title.isEmpty() || j.url.isEmpty()) continue;
            if (Job.isInternship(j.title, j.jobType)) continue;
            if (j.pubTs < Db.cutoff()) continue;
            all.add(j);
        }
        Db db = Db.get(app);
        int removed = db.cleanup();
        int added = db.insertAll(all, now);
        String check = db.reconcileCloud(all);
        p.edit().putString("cloudCheck", check).apply();
        int tr = 0, world = 0;
        for (Job j : all) {
            if (j.elig == Elig.TURKEY) tr++;
            else if (j.elig == Elig.OK) world++;
        }
        String hhmm = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US).format(new java.util.Date(gen));
        p.edit().putLong("lastRefresh", now).putLong("batchStart", added > 0 ? now : p.getLong("batchStart", 0))
                .putBoolean("cloudEverOk", true)
                .putString("cloudStatus", "✅ Son bulut taraması: " + hhmm + " · " + tr + " Türkiye + " + world + " dünya geneli ilan (+"
                        + (all.size() - tr - world) + " Gemini'ye aday)").apply();
        String m = added + " yeni ilan eklendi (bulut taraması: " + hhmm + ")";
        if (removed > 0) m += " · " + removed + " eski ilan otomatik silindi";
        return m;
    }

    private static String runRefresh(Context app) throws Exception {
        SharedPreferences p = prefs(app);
        long now = System.currentTimeMillis();
        // İnternet yoksa "lastRefresh" yazılmaz: uygulama bir sonraki açılışta kendiliğinden yeniden dener
        noNet = isOffline(app);
        if (noNet) return NO_NET_MSG;
        try {
            String m = runCloud(app);
            if (m != null) return m;
        } catch (Exception e) {
            p.edit().putString("cloudStatus", "❌ Bulut verisi alınamadı: " + e.getMessage() + " · telefon tarıyor").apply();
        }
        List<Src> srcs = new ArrayList<>();
        // Remotive en fazla günde birkaç istek istiyor: 6 saatte bir sor
        if (now - p.getLong("lastRemotive", 0) > 6 * 3600000L) srcs.add(new Src("Remotive", Sources::remotive));
        srcs.add(new Src("RemoteOK", Sources::remoteok));
        srcs.add(new Src("We Work Remotely", Sources::wwr));
        srcs.add(new Src("Jobicy", Sources::jobicy));
        srcs.add(new Src("Himalayas", Sources::himalayas));
        srcs.add(new Src("Arbeitnow", Sources::arbeitnow));
        srcs.add(new Src("Working Nomads", Sources::workingNomads));
        // Bulut bir kez çalıştıysa JSearch'ü telefon çağırmaz (aylık hak bulutta harcanır)
        if (!p.getBoolean("cloudEverOk", false) && !p.getString("jsearchKey", "").trim().isEmpty()
                && now - p.getLong("lastJs", 0) > 20 * 3600000L) {
            srcs.add(new Src("JSearch (LinkedIn/Indeed/Glassdoor)", () -> {
                try {
                    List<Job> r = Sources.jsearch(app);
                    prefs(app).edit().putString("jsStatus", "✅ " + Util.date(System.currentTimeMillis())
                            + " · " + r.size() + " ilan geldi (" + prefs(app).getString("jsDebug", "") + ")").apply();
                    return r;
                } catch (Exception e) {
                    prefs(app).edit().putString("jsStatus", "❌ " + Util.date(System.currentTimeMillis())
                            + " · Hata: " + e.getMessage()).apply();
                    throw e;
                }
            }));
        }
        if (now - p.getLong("lastHn", 0) > 6 * 3600000L) srcs.add(new Src("Hacker News", Sources::hackerNews));

        org.json.JSONObject cfg = Config.load(app);
        org.json.JSONArray rss = cfg.optJSONArray("rss");
        for (int i = 0; rss != null && i < rss.length(); i++) {
            org.json.JSONObject r = rss.optJSONObject(i);
            if (r == null) continue;
            final String name = r.optString("name", "RSS");
            final String url = r.optString("url", "");
            final boolean ro = r.optBoolean("remoteOnly", true);
            if (!url.isEmpty()) srcs.add(new Src(name, () -> Sources.rss(name, url, ro)));
        }
        // Şirketlerin kendi kariyer sayfaları: çok veri harcar, Wi-Fi'da (ya da 2 günde bir) taranır
        int companies = 0;
        boolean wifi = !isMetered(app);
        if (wifi || now - p.getLong("lastAts", 0) > 48 * 3600000L) {
            String[] kinds = {"greenhouse", "lever", "ashby"};
            for (String kind : kinds) {
                org.json.JSONArray arr = cfg.optJSONArray(kind);
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    final String slug = arr.optString(i, "").trim();
                    if (slug.isEmpty()) continue;
                    companies++;
                    Callable<List<Job>> call;
                    if ("greenhouse".equals(kind)) call = () -> Sources.greenhouse(slug);
                    else if ("lever".equals(kind)) call = () -> Sources.lever(slug);
                    else call = () -> Sources.ashby(slug);
                    srcs.add(new Src("@" + slug, call));
                }
            }
        }

        post("İlanlar " + (srcs.size() - companies) + " siteden ve " + companies + " şirket kariyer sayfasından toplanıyor…", false, false);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<List<Job>>> fs = new ArrayList<>();
        for (Src s : srcs) fs.add(pool.submit(s.call));
        List<Job> all = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        int okSites = 0, okCompanies = 0;
        long deadline = System.currentTimeMillis() + 10 * 60000L;
        for (int i = 0; i < srcs.size(); i++) {
            String name = srcs.get(i).name;
            try {
                long left = Math.max(500, deadline - System.currentTimeMillis());
                List<Job> r = fs.get(i).get(left, TimeUnit.MILLISECONDS);
                all.addAll(r);
                if (name.startsWith("@")) okCompanies++; else okSites++;
                if ("Remotive".equals(name)) p.edit().putLong("lastRemotive", now).apply();
                if ("Hacker News".equals(name)) p.edit().putLong("lastHn", now).apply();
                if (name.startsWith("JSearch")) p.edit().putLong("lastJs", now).apply();
            } catch (Exception e) {
                if (!name.startsWith("@")) failed.add(name);
                fs.get(i).cancel(true);
            }
            if (i % 10 == 9) post("Taranıyor: " + (i + 1) + "/" + srcs.size() + " kaynak · " + all.size() + " güncel ilan bulundu", false, false);
        }
        pool.shutdownNow();
        if (okSites + okCompanies == 0) { // bağlantı görünüyor ama hiçbir yere ulaşılamıyor
            noNet = true;
            return NO_NET_MSG;
        }
        if (okCompanies > 0) p.edit().putLong("lastAts", now).apply();

        Db db = Db.get(app);
        int removed = db.cleanup();
        int interns = 0;
        for (java.util.Iterator<Job> it = all.iterator(); it.hasNext(); ) {
            Job j = it.next();
            if (Job.isInternship(j.title, j.jobType)) {
                it.remove();
                interns++;
            }
        }
        post("Konum/ikamet şartları kontrol ediliyor…", false, false);
        for (Job j : all) {
            try {
                Elig.classify(j);
            } catch (Exception e) {
                j.elig = Elig.UNKNOWN;
            }
        }
        int added = db.insertAll(all, now);
        int blocked = db.countBlockedSince(now);
        p.edit().putLong("lastRefresh", now).putLong("batchStart", added > 0 ? now : p.getLong("batchStart", 0)).apply();
        String m = added + " yeni ilan eklendi";
        if (added - blocked > 0 || blocked > 0)
            m = (added - blocked) + " yeni ilan (🇹🇷 + 🌍) · " + blocked + " ilan konum şartı yüzünden elendi";
        if (interns > 0) m += " · " + interns + " staj ilanı elendi";
        m += " · " + okSites + " site";
        if (companies > 0) m += " + " + okCompanies + " şirket tarandı";
        else m += " (şirket sayfaları Wi-Fi'da taranır)";
        if (removed > 0) m += " · " + removed + " eski ilan otomatik silindi";
        for (String f : failed) if (f.startsWith("JSearch")) m += " · ⚠ JSearch çalışmadı (ayrıntı: ⚙)";
        if (failed.size() > 4) m += " · " + failed.size() + " siteye şu an ulaşılamadı";
        else if (!failed.isEmpty()) m += " · Ulaşılamadı: " + android.text.TextUtils.join(", ", failed);
        return m;
    }

    /** Gemini ile 40'ar başlık toplu çeviri. */
    private static int geminiTitles(Context app, Db db, int total) throws Exception {
        Gemini g = new Gemini(app);
        int done = 0;
        post("Başlıklar Gemini ile Türkçeye çevriliyor…", false, false);
        while (true) {
            List<Job> batch = db.untranslated(40, true, onlyTR(app));
            if (batch.isEmpty()) break;
            int waited = 0;
            while (detailOpen > 0 && waited < 600) {
                Thread.sleep(500);
                waited++;
            }
            org.json.JSONArray in = new org.json.JSONArray();
            for (int i = 0; i < batch.size(); i++) {
                Job j = batch.get(i);
                in.put(new org.json.JSONObject().put("i", i).put("t", j.title)
                        .put("l", j.location == null ? "" : j.location)
                        .put("r", Elig.snippet(Util.plain(j.descHtml), 600)));
            }
            org.json.JSONArray out;
            try {
                out = g.translateHeaders(in);
            } catch (Exception e) {
                post("Başlık çevirisi durdu: " + e.getMessage() + " (sonraki yenilemede devam eder)", true, false);
                return done;
            }
            java.util.Map<Integer, org.json.JSONObject> byI = new java.util.HashMap<>();
            for (int k = 0; k < out.length(); k++) {
                org.json.JSONObject o = out.optJSONObject(k);
                if (o != null) byI.put(o.optInt("i", -1), o);
            }
            for (int i = 0; i < batch.size(); i++) {
                Job j = batch.get(i);
                org.json.JSONObject o = byI.get(i);
                String t = o == null ? "" : o.optString("t", "");
                if (j.titleTr == null || j.titleTr.equals(j.title)) j.titleTr = t.isEmpty() ? j.title : t;
                if (j.locTr == null || j.locTr.isEmpty()) j.locTr = o == null ? null : o.optString("l", null);
                j.lang = "gem";
                if (o != null && !(j.elig == Elig.TURKEY && j.checked == 1)) { // bulutun doğruladığını Gemini düşürmez
                    int e = Elig.fromGemini(o.optString("e", "?"), j.elig);
                    String n = o.optString("n", "");
                    j.eligNote = e == Elig.BLOCKED ? (n.isEmpty() ? j.eligNote : n) : null;
                    j.elig = e;
                }
                j.checked = 1;
                db.saveHeader(j);
                done++;
            }
            post("Başlıklar Türkçeye çevriliyor: " + done + "/" + total, true, false);
            Thread.sleep(4000); // ücretsiz kotayı aşmamak için
        }
        post("Hazır · " + done + " ilan çevrildi ve konum şartı kontrol edildi", true, false);
        return done;
    }

    static final String NO_NET_MSG = "📡 İnternet bağlantısı yok · kayıtlı ilanlar gösteriliyor";

    static boolean isOffline(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm != null && cm.getActiveNetwork() == null;
        } catch (Exception e) {
            return false; // emin değilse taramayı denesin
        }
    }

    static boolean isMetered(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm != null && cm.isActiveNetworkMetered();
        } catch (Exception e) {
            return true;
        }
    }

    private static final ExecutorService CLASSIFY = Executors.newSingleThreadExecutor();

    /** Kontrol edilmemiş ilanlara konum ön kontrolü (hızlı, internetsiz). Uygulama açılır açılmaz çalışır. */
    public static void classifyPending(Context ctx) {
        final Context app = ctx.getApplicationContext();
        CLASSIFY.execute(() -> {
            try {
                classifyPendingNow(Db.get(app));
            } catch (Throwable ignored) { }
        });
    }

    static synchronized void classifyPendingNow(Db db) {
        boolean any = db.deleteInternships() > 0;
        while (true) {
            List<Job> pend = db.pendingElig(200);
            if (pend.isEmpty()) break;
            any = true;
            for (Job j : pend) {
                try {
                    Elig.classify(j);
                } catch (Exception e) {
                    j.elig = Elig.UNKNOWN;
                }
                db.saveElig(j.key, j.elig, j.eligNote);
            }
        }
        if (any) post(null, true, false);
    }

    public static void translateTitles(Context ctx) {
        final Context app = ctx.getApplicationContext();
        if (!translating.compareAndSet(false, true)) return;
        TRANSLATE.execute(() -> {
            Db db = Db.get(app);
            int done = 0;
            try {
                classifyPendingNow(db);
                boolean gem = Gemini.has(app);
                int total = db.countUntranslated(gem, onlyTR(app));
                if (total == 0) return;
                if (gem) {
                    done = geminiTitles(app, db, total);
                    return;
                }
                post("Başlıklar Türkçeye çevriliyor… (ilk seferde dil modeli iner, ~30 MB)", false, false);
                while (true) {
                    List<Job> batch = db.untranslated(25, false, onlyTR(app));
                    if (batch.isEmpty()) break;
                    for (Job j : batch) {
                        int waited = 0;
                        while (detailOpen > 0 && waited < 600) {
                            Thread.sleep(500);
                            waited++;
                        }
                        try {
                            Tr.header(j);
                        } catch (Tr.ModelUnavailable mu) {
                            throw mu;
                        } catch (Exception e) {
                            j.titleTr = j.title; // bu ilan çevrilemedi, orijinal kalsın
                        }
                        db.saveHeader(j);
                        done++;
                    }
                    post("Başlıklar Türkçeye çevriliyor: " + done + "/" + total, true, false);
                }
                post("Hazır · " + done + " ilan başlığı çevrildi", true, false);
            } catch (Tr.ModelUnavailable mu) {
                post(mu.getMessage(), true, false);
            } catch (Throwable t) {
                post("Çeviri hatası: " + t.getMessage(), true, false);
            } finally {
                translating.set(false);
            }
        });
    }
}
