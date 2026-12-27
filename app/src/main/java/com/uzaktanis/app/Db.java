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
    /** Sekmeler için: Yeni ilanların iki alt grubu */
    public static final int NEW_TR = 10, NEW_WORLD = 11;

    public static boolean isNewTab(int st) {
        return st == NEW || st == NEW_TR || st == NEW_WORLD;
    }
    public static final long DAY = 86400000L;

    private static Db inst;

    public static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }

    private Db(Context c) {
        super(c, "jobs.db", null, 6);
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
                + "applied_ts INTEGER DEFAULT 0, title_tr TEXT, loc_tr TEXT, desc_tr TEXT, lang TEXT, "
                + "elig INTEGER DEFAULT -1, elig_note TEXT, checked INTEGER DEFAULT 0)");
        d.execSQL("CREATE UNIQUE INDEX idx_dup ON jobs(dupkey)");
        d.execSQL("CREATE INDEX idx_status ON jobs(status, pub_ts)");
        createSeen(d);
    }

    /** Silinen ilanların izi: aynı ilan bir daha "yeni" olarak gelmesin. */
    private static void createSeen(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE IF NOT EXISTS seen (key TEXT PRIMARY KEY, dupkey TEXT, ts INTEGER)");
        d.execSQL("CREATE INDEX IF NOT EXISTS idx_seen_dup ON seen(dupkey)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase d, int o, int n) {
        if (o < 2) createSeen(d);
        if (o < 3) {
            d.execSQL("ALTER TABLE jobs ADD COLUMN elig INTEGER DEFAULT -1");
            d.execSQL("ALTER TABLE jobs ADD COLUMN elig_note TEXT");
            d.execSQL("ALTER TABLE jobs ADD COLUMN checked INTEGER DEFAULT 0");
        }
        if (o < 6) {
            // v3.5-v3.7: konum kuralları sıkılaştı (ülke, eyalet, şehir, tanınmayan yer adı, metindeki çıplak "global"). 🌍 Dünya'daki ilanlar yeniden kontrol edilsin.
            d.execSQL("UPDATE jobs SET elig=-1 WHERE status=0 AND elig=1");
            // Konumunda yüzlerce ülke sayılan eski kayıtlar ekranı kaplıyordu
            d.execSQL("UPDATE jobs SET location='Türkiye ve başka ülkeler', loc_tr=NULL WHERE length(location)>200"
                    + " AND (location LIKE '%turkey%' OR location LIKE '%rkiye%')");
        }
    }

    /** Favori: 1 ay, Elendi: 7 gün sonra silinir. */
    public static long favExpiry() {
        return System.currentTimeMillis() - 30 * DAY;
    }

    public static long rejectedExpiry() {
        return System.currentTimeMillis() - 7 * DAY;
    }

    /** Yeni ilanları ekler; daha önce görülenleri (aynı anahtar ya da aynı şirket+başlık) atlar. */
    public int insertAll(List<Job> jobs, long now) {
        SQLiteDatabase d = getWritableDatabase();
        long before = DatabaseUtils.queryNumEntries(d, "jobs");
        android.database.sqlite.SQLiteStatement seenQ =
                d.compileStatement("SELECT COUNT(*) FROM seen WHERE key=? OR dupkey=?");
        d.beginTransaction();
        try {
            for (Job j : jobs) {
                if (j.title.isEmpty() || j.url.isEmpty()) continue;
                seenQ.bindString(1, j.key);
                seenQ.bindString(2, j.dupKey);
                if (seenQ.simpleQueryForLong() > 0) continue;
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
                v.put("elig", j.elig);
                v.put("elig_note", j.eligNote);
                v.put("checked", j.checked);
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
     * Otomatik silme: Yeni 1 ay (eklendiği günden), Favori 1 ay (favoriye alındığı günden),
     * Elendi 7 gün (elendiği günden). Başvurular hiç silinmez.
     * Silinen ilanın anahtarı "seen" tablosunda kalır, böylece tekrar gelmez.
     */
    public int cleanup() {
        SQLiteDatabase d = getWritableDatabase();
        String where = "(status=0 AND added_ts<?) OR (status=1 AND status_ts<?) OR (status=2 AND status_ts<?)";
        String[] args = {String.valueOf(newExpiry()), String.valueOf(favExpiry()), String.valueOf(rejectedExpiry())};
        int n;
        d.beginTransaction();
        try {
            d.execSQL("INSERT OR IGNORE INTO seen(key, dupkey, ts) SELECT key, dupkey, " + System.currentTimeMillis()
                    + " FROM jobs WHERE " + where, args);
            n = d.delete("jobs", where, args);
            // 2 aydan eski izler gereksiz: o ilanlar zaten 15 gün sınırına takılıyor
            d.delete("seen", "ts<?", new String[]{String.valueOf(System.currentTimeMillis() - 60 * DAY)});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return n;
    }

    private static final String[] LIGHT = {"key", "source", "title", "company", "location", "jobtype",
            "salary", "url", "apply_url", "pub_ts", "added_ts", "status", "status_ts", "applied_ts", "title_tr", "loc_tr", "lang", "elig", "elig_note"};

    public List<Job> list(int status, boolean hideBlocked) {
        String where;
        String[] args = null;
        String order;
        String limit = null;
        switch (status) {
            case NEW_TR:
                where = "status=0 AND added_ts>=? AND elig=2";
                args = new String[]{String.valueOf(newExpiry())};
                order = "pub_ts DESC";
                break;
            case NEW_WORLD:
                where = "status=0 AND added_ts>=? AND elig=1";
                args = new String[]{String.valueOf(newExpiry())};
                order = "pub_ts DESC";
                break;
            case NEW:
                where = "status=0 AND added_ts>=? AND elig IN (1,2)";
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

    public int[] counts(boolean hideBlocked) {
        SQLiteDatabase d = getReadableDatabase();
        String cut = String.valueOf(newExpiry());
        return new int[]{
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=0 AND added_ts>=? AND elig=2", new String[]{cut}),
                (int) DatabaseUtils.queryNumEntries(d, "jobs", "status=0 AND added_ts>=? AND elig=1", new String[]{cut}),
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

    private static String untrWhere(boolean gemini, boolean hideBlocked) {
        // Gemini belirsizleri (0) de kontrol eder, belki uygun çıkarlar; telefon çevirisi sadece uygunları çevirir
        return "status!=2 AND added_ts>=?"
                + (gemini
                ? " AND (title_tr IS NULL OR checked=0) AND (status!=0 OR elig IN (1,2) OR (elig=0 AND (location LIKE '%turk%'"
                  + " OR location LIKE '%rkiye%' OR desc_html LIKE '%turk%' OR desc_html LIKE '%rkiye%')))"
                : " AND (elig IN (1,2) OR status!=0) AND title_tr IS NULL");
    }

    public int countUntranslated(boolean gemini, boolean hideBlocked) {
        return (int) DatabaseUtils.queryNumEntries(getReadableDatabase(), "jobs", untrWhere(gemini, hideBlocked),
                new String[]{String.valueOf(newExpiry())});
    }

    public List<Job> untranslated(int n, boolean gemini, boolean hideBlocked) {
        List<Job> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("jobs",
                new String[]{"key", "title", "location", "desc_html", "title_tr", "loc_tr", "elig", "elig_note", "checked"},
                untrWhere(gemini, hideBlocked), new String[]{String.valueOf(newExpiry())}, null, null, "pub_ts DESC",
                String.valueOf(n));
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    /** Eski sürümden kalan, ön kontrolü yapılmamış ilanlar. */
    public List<Job> pendingElig(int n) {
        List<Job> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("jobs", new String[]{"key", "title", "location", "desc_html"},
                "elig=-1", null, null, null, null, String.valueOf(n));
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    /** Listede kalmış staj ilanlarını siler (izleri "seen"de kalır, tekrar gelmez). */
    public int deleteInternships() {
        SQLiteDatabase d = getWritableDatabase();
        List<String> keys = new ArrayList<>();
        Cursor c = d.query("jobs", new String[]{"key", "title", "jobtype"}, "status=0", null, null, null, null);
        try {
            while (c.moveToNext()) {
                if (Job.isInternship(c.getString(1), c.getString(2))) keys.add(c.getString(0));
            }
        } finally {
            c.close();
        }
        if (keys.isEmpty()) return 0;
        d.beginTransaction();
        try {
            for (String k : keys) {
                d.execSQL("INSERT OR IGNORE INTO seen(key, dupkey, ts) SELECT key, dupkey, ? FROM jobs WHERE key=?",
                        new Object[]{System.currentTimeMillis(), k});
                d.delete("jobs", "key=?", new String[]{k});
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return keys.size();
    }

    /**
     * Bulut ilanlarını telefondaki kayıtla eşler:
     *  - Daha önce başka sınıfla (gizli) kaydedilmiş ama bulutun Türkiye dediği ilanları 🇹🇷'ye yükseltir.
     *  - Her bulut ilanının telefonda nerede olduğunu sayar (ulaşma kontrolü).
     */
    public String reconcileCloud(List<Job> cloud) {
        SQLiteDatabase d = getWritableDatabase();
        long exp = newExpiry();
        int inTab = 0, handled = 0, deleted = 0, hidden = 0, missing = 0, upgraded = 0;
        android.database.sqlite.SQLiteStatement up = d.compileStatement(
                "UPDATE jobs SET elig=2, elig_note=NULL, checked=1 WHERE (key=? OR dupkey=?) AND status=0 AND elig!=2");
        d.beginTransaction();
        try {
            for (Job j : cloud) {
                if (j.elig != Elig.TURKEY) continue;
                up.bindString(1, j.key);
                up.bindString(2, j.dupKey == null ? "" : j.dupKey);
                upgraded += up.executeUpdateDelete();
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        for (Job j : cloud) {
            if (j.elig != Elig.TURKEY) continue;
            Cursor c = d.rawQuery("SELECT status, elig, added_ts FROM jobs WHERE key=? OR dupkey=? LIMIT 1",
                    new String[]{j.key, j.dupKey == null ? "" : j.dupKey});
            try {
                if (c.moveToFirst()) {
                    int st = c.getInt(0), el = c.getInt(1);
                    long added = c.getLong(2);
                    if (st != 0) handled++;
                    else if (el == 2 && added >= exp) inTab++;
                    else hidden++;
                } else {
                    long n = DatabaseUtils.queryNumEntries(d, "seen", "key=? OR dupkey=?",
                            new String[]{j.key, j.dupKey == null ? "" : j.dupKey});
                    if (n > 0) deleted++; else missing++;
                }
            } finally {
                c.close();
            }
        }
        int total = inTab + handled + deleted + hidden + missing;
        String r = "Buluttaki " + total + " 🇹🇷 ilan → sekmede " + inTab + " · favori/başvuru/elendi " + handled
                + " · daha önce silinmiş " + deleted + (hidden > 0 ? " · ⚠ gizli " + hidden : "")
                + (missing > 0 ? " · ❌ eksik " + missing : " · eksik yok ✅");
        if (upgraded > 0) r += " · " + upgraded + " ilan düzeltilip sekmeye alındı";
        return r;
    }

    /** Kaynak raporu: her kaynak için toplam / Türkiye sekmesi / gizli / favori / başvuru / elendi */
    public String sourceReport() {
        SQLiteDatabase d = getReadableDatabase();
        String cut = String.valueOf(newExpiry());
        Cursor c = d.rawQuery("SELECT CASE WHEN key LIKE 'jsearch:%' THEN 'JSearch→' || source ELSE source END AS src, "
                + "COUNT(*), "
                + "SUM(CASE WHEN status=0 AND elig=2 AND added_ts>=? THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN status=0 AND elig!=2 THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN status=1 THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN status=3 THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN status=2 THEN 1 ELSE 0 END) "
                + "FROM jobs GROUP BY src ORDER BY 3 DESC, 2 DESC", new String[]{cut});
        StringBuilder b = new StringBuilder();
        b.append("UZAKTAN İŞ – KAYNAK RAPORU (").append(Util.date(System.currentTimeMillis())).append(")\n");
        b.append("kaynak | toplam | 🇹🇷 | gizli | fav | başvuru | elendi\n");
        long[] t = new long[6];
        int n = 0;
        try {
            while (c.moveToNext()) {
                n++;
                b.append(c.getString(0)).append(" | ");
                for (int i = 1; i <= 6; i++) {
                    long v = c.getLong(i);
                    t[i - 1] += v;
                    b.append(v).append(i < 6 ? " | " : "\n");
                }
            }
        } finally {
            c.close();
        }
        b.append("TOPLAM (").append(n).append(" kaynak) | ");
        for (int i = 0; i < 6; i++) b.append(t[i]).append(i < 5 ? " | " : "\n");
        return b.toString();
    }

    /** JSearch ilanlarının durumu (teşhis): Türkiye sekmesinde / elenen / favori-başvuru-elendi */
    public String jsearchSummary() {
        SQLiteDatabase d = getReadableDatabase();
        String cut = String.valueOf(newExpiry());
        long inTr = DatabaseUtils.queryNumEntries(d, "jobs", "key LIKE 'jsearch:%' AND status=0 AND elig=2 AND added_ts>=?", new String[]{cut});
        long hidden = DatabaseUtils.queryNumEntries(d, "jobs", "key LIKE 'jsearch:%' AND status=0 AND elig!=2", null);
        long other = DatabaseUtils.queryNumEntries(d, "jobs", "key LIKE 'jsearch:%' AND status!=0", null);
        return "Listede: 🇹🇷 sekmesinde " + inTr + " · Türkiye şartı tutmadığı için gizli " + hidden
                + " · Favori/Başvuru/Elendi'de " + other;
    }

    public void saveElig(String key, int elig, String note) {
        ContentValues v = new ContentValues();
        v.put("checked", 1);
        v.put("elig", elig);
        v.put("elig_note", note);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{key});
    }

    public int countBlockedSince(long ts) {
        return (int) DatabaseUtils.queryNumEntries(getReadableDatabase(), "jobs",
                "status=0 AND elig NOT IN (1,2) AND added_ts>=?", new String[]{String.valueOf(ts)});
    }

    public void saveHeader(Job j) {
        ContentValues v = new ContentValues();
        v.put("title_tr", j.titleTr == null ? j.title : j.titleTr);
        v.put("loc_tr", j.locTr);
        v.put("lang", j.lang);
        v.put("elig", j.elig);
        v.put("elig_note", j.eligNote);
        v.put("checked", j.checked);
        getWritableDatabase().update("jobs", v, "key=?", new String[]{j.key});
    }

    /** ML Kit çeviremediği için orijinal kalan başlıkları (title_tr = title) yeniden çeviri sırasına koy. */
    public void resetUntranslatedFallbacks() {
        getWritableDatabase().execSQL("UPDATE jobs SET title_tr=NULL, loc_tr=NULL WHERE title_tr=title AND status!=2");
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
        j.statusTs = l(c, "status_ts");
        j.titleTr = s(c, "title_tr");
        j.locTr = s(c, "loc_tr");
        j.descTr = s(c, "desc_tr");
        j.lang = s(c, "lang");
        int ei = c.getColumnIndex("elig");
        j.elig = (ei < 0 || c.isNull(ei)) ? Elig.PENDING : c.getInt(ei);
        j.eligNote = s(c, "elig_note");
        j.checked = (int) l(c, "checked");
        return j;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
