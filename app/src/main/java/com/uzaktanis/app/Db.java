package com.uzaktanis.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Telefon içindeki ilan veritabanı.
 * Satırlar hiç silinmez: böylece bir ilan (elenen dahil) bir daha "yeni" olarak gelmez.
 */
public class Db extends SQLiteOpenHelper {
    public static final int NEW = 0, FAV = 1, REJECTED = 2, APPLIED = 3;
    public static final long DAY = 86400000L;

    private static Db inst;

    public static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }

    private Db(Context c) {
        super(c, "jobs.db", null, 1);
    }

    /** İlan yayın tarihi sınırı: son 15 gün. */
    public static long cutoff() {
        return System.currentTimeMillis() - 15 * DAY;
    }

    /** "Yeni" bölümünde işlem yapılmayan ilan 1 ay sonra silinir. */
    public static long newExpiry() {
        return System.currentTimeMillis() - 30 * DAY;
    }

    @Override
    public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE jobs (key TEXT PRIMARY KEY, dupkey TEXT, source TEXT, title TEXT, "
                + "company TEXT, location TEXT, jobtype TEXT, salary TEXT, url TEXT, apply_url TEXT, desc_html TEXT, "
                + "pub_ts INTEGER, added_ts INTEGER, status INTEGER DEFAULT 0, status_ts INTEGER DEFAULT 0, "
                + "applied_ts INTEGER DEFAULT 0, title_tr TEXT, loc_tr TEXT, desc_tr TEXT, lang TEXT)");
        d.execSQL("CREATE UNIQUE INDEX idx_dup ON jobs(dupkey)");
        d.execSQL("CREATE INDEX idx_status ON jobs(status, pub_ts)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase d, int o, int n) { }

    /** Yeni ilanları ekler; daha önce görülenleri (aynı anahtar ya da aynı şirket+başlık) atlar. */
    public int insertAll(List<Job> jobs, long now) {
        SQLiteDatabase d = getWritableDatabase();
        long before = DatabaseUtils.queryNumEntries(d, "jobs");
        d.beginTransaction();
        try {
            for (Job j : jobs) {
                if (j.title.isEmpty() || j.url.isEmpty()) continue;
                ContentValues v = new ContentValues();
                v.put("key", j.key);
                v.put("dupkey", j.dupKey);
                v.put("source", j.source);
                v.put("title", j.title);
                v.put("company", j.company);
                v.put("location", j.location);
                v.put("jobtype", j.jobType);
                v.put("salary", j.salary);
                v.put("url", j.url);
                v.put("apply_url", j.applyUrl);
                v.put("desc_html", j.descHtml);
                v.put("pub_ts", j.pubTs);
                v.put("added_ts", now);
                v.put("status", NEW);
                d.insertWithOnConflict("jobs", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return (int) (DatabaseUtils.queryNumEntries(d, "jobs") - before);
    }

    /**
     * "Yeni" bölümünde 1 aydır duran (favori/elendi/başvuru yapılmamış) ilanları siler.
     * Silinen ilan tekrar gelmez: yayın tarihi artık 15 günden eski olduğu için toplanmaz.
     * Elenenlerin uzun metni de yer kaplamasın diye temizlenir.
     */
    public int cleanup() {
        SQLiteDatabase d = getWritableDatabase();
        int n = d.delete("jobs", "status=0 AND added_ts<?", new String[]{String.valueOf(newExpiry())});
        d.execSQL("UPDATE jobs SET desc_html=NULL, desc_tr=NULL WHERE status=2 AND status_ts<? AND desc_html IS NOT NULL",
                new Object[]{newExpiry()});
        return n;
    }

    private static final String[] LIGHT = {"key", "source", "title", "company", "location", "jobtype",
            "salary", "url", "apply_url", "pub_ts", "added_ts", "status", "applied_ts", "title_tr", "loc_tr", "lang"};

    public List<Job> list(int status) {
        String where;
        String[] args = null;
        String order;
        String limit = null;
        switch (status) {
            case NEW:
                where = "status=0 AND added_ts>=?";
                args = new String[]{String.valueOf(newExpiry())};
                order = "pub_ts DESC";
                break;
            case FAV:
                where = "status=1";
                order = "status_ts DESC";
                break;
            case APPLIED:
                where = "status=3";
                order = "applied_ts DESC";
                break;
            default:
                where = "status=2";
                order = "status_ts DESC";
                limit = "1000";
        }
        List<Job> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("jobs", LIGHT, where, args, null, null, order, limit);
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    public int[] counts() {
        SQLiteDatabase d = getReadableDatabase();
        String cut = String.valueOf(newExpiry());
        return new int[]{
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=0 AND added_ts>=?", new String[]{cut}),
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=1"),
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=3"),
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=2")};
    }

    public Job get(String key) {
        Cursor c = getReadableDatabase().query("jobs", null, "key=?", new String[]{key}, null, null, null);
        try {
            return c.moveToFirst() ? read(c) : null;
        } finally {
            c.close();
        }
    }

    private static final String UNTR = "title_tr IS NULL AND status!=2 AND added_ts>=?";

    public int countUntranslated() {
        return (int) DatabaseUtils.queryNumEntries(getReadableDatabase(), "jobs", UNTR,
                new String[]{String.valueOf(newExpiry())});
    }

    public List<Job> untranslated(int n) {
        List<Job> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("jobs",
                new String[]{"key", "title", "location", "desc_html"}, UNTR,
                new String[]{String.valueOf(newExpiry())}, null, null, "pub_ts DESC", String.valueOf(n));
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    public void saveHeader(Job j) {
        ContentValues v = new ContentValues();
        v.put("title_tr", j.titleTr == null ? j.title : j.titleTr);
        v.put("loc_tr", j.locTr);
        v.put("lang", j.lang);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{j.key});
    }

    public void saveDesc(String key, String tr, String lang) {
        ContentValues v = new ContentValues();
        v.put("desc_tr", tr);
        v.put("lang", lang);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{key});
    }

    public void saveDescHtml(String key, String html) {
        ContentValues v = new ContentValues();
        v.put("desc_html", html);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{key});
    }

    public void setStatus(String key, int to) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("status", to);
        v.put("status_ts", now);
        if (to == APPLIED) v.put("applied_ts", now);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{key});
    }

    private static String s(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return (i < 0 || c.isNull(i)) ? null : c.getString(i);
    }

    private static long l(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return (i < 0 || c.isNull(i)) ? 0 : c.getLong(i);
    }

    private static Job read(Cursor c) {
        Job j = new Job();
        j.key = s(c, "key");
        j.source = s(c, "source");
        j.title = nz(s(c, "title"));
        j.company = nz(s(c, "company"));
        j.location = nz(s(c, "location"));
        j.jobType = nz(s(c, "jobtype"));
        j.salary = nz(s(c, "salary"));
        j.url = nz(s(c, "url"));
        j.applyUrl = nz(s(c, "apply_url"));
        j.descHtml = s(c, "desc_html");
        j.pubTs = l(c, "pub_ts");
        j.addedTs = l(c, "added_ts");
        j.status = (int) l(c, "status");
        j.appliedTs = l(c, "applied_ts");
        j.titleTr = s(c, "title_tr");
        j.locTr = s(c, "loc_tr");
        j.descTr = s(c, "desc_tr");
        j.lang = s(c, "lang");
        return j;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
