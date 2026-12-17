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
    public static final AtomicBoolean refreshing = new AtomicBoolean(false);
    private static final AtomicBoolean translating = new AtomicBoolean(false);

    static void post(String m, boolean reload, boolean done) {
        Listener l = listener;
        if (l != null) l.status(m, reload, done);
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
            translateTitles(app);
        });
        return true;
    }

    private static String runRefresh(Context app) throws Exception {
        SharedPreferences p = prefs(app);
        long now = System.currentTimeMillis();
        List<Src> srcs = new ArrayList<>();
        // Remotive en fazla günde birkaç istek istiyor: 6 saatte bir sor
        if (now - p.getLong("lastRemotive", 0) > 6 * 3600000L) srcs.add(new Src("Remotive", Sources::remotive));
        srcs.add(new Src("RemoteOK", Sources::remoteok));
        srcs.add(new Src("We Work Remotely", Sources::wwr));
        srcs.add(new Src("Jobicy", Sources::jobicy));
        srcs.add(new Src("Himalayas", Sources::himalayas));
        srcs.add(new Src("Arbeitnow", Sources::arbeitnow));
        srcs.add(new Src("Working Nomads", Sources::workingNomads));

        post("İlanlar " + srcs.size() + " kaynaktan toplanıyor…", false, false);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<List<Job>>> fs = new ArrayList<>();
        for (Src s : srcs) fs.add(pool.submit(s.call));
        List<Job> all = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        long deadline = System.currentTimeMillis() + 4 * 60000L;
        for (int i = 0; i < srcs.size(); i++) {
            try {
                long left = Math.max(1000, deadline - System.currentTimeMillis());
                List<Job> r = fs.get(i).get(left, TimeUnit.MILLISECONDS);
                all.addAll(r);
                if ("Remotive".equals(srcs.get(i).name)) p.edit().putLong("lastRemotive", now).apply();
            } catch (Exception e) {
                failed.add(srcs.get(i).name);
                fs.get(i).cancel(true);
            }
        }
        pool.shutdownNow();

        Db db = Db.get(app);
        int removed = db.cleanup();
        int added = db.insertAll(all, now);
        p.edit().putLong("lastRefresh", now).putLong("batchStart", added > 0 ? now : p.getLong("batchStart", 0)).apply();
        String m = added + " yeni ilan eklendi";
        if (removed > 0) m += " · 1 aydır bekleyen " + removed + " ilan silindi";
        if (!failed.isEmpty()) m += " · Ulaşılamadı: " + android.text.TextUtils.join(", ", failed);
        return m;
    }

    public static void translateTitles(Context ctx) {
        final Context app = ctx.getApplicationContext();
        if (!translating.compareAndSet(false, true)) return;
        TRANSLATE.execute(() -> {
            Db db = Db.get(app);
            int done = 0;
            try {
                int total = db.countUntranslated();
                if (total == 0) return;
                post("Başlıklar Türkçeye çevriliyor… (ilk seferde dil modeli iner, ~30 MB)", false, false);
                while (true) {
                    List<Job> batch = db.untranslated(25);
                    if (batch.isEmpty()) break;
                    for (Job j : batch) {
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
