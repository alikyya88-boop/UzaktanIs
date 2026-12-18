package com.uzaktanis.app;

import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Açık uzaktan çalışma ilan kaynakları. Hepsi sadece "remote" ilan yayınlar (Arbeitnow'da süzülür). */
public class Sources {
    static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";

    static String get(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(45000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json, application/rss+xml, application/xml, */*");
        try {
            int code = c.getResponseCode();
            if (code >= 400) throw new IOException("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            in.close();
            return b.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    static String s(JSONObject o, String k) {
        if (o == null || !o.has(k) || o.isNull(k)) return "";
        return o.optString(k, "");
    }

    static String join(JSONArray a, int max) {
        if (a == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length() && i < max; i++) {
            String v = a.optString(i, "");
            if (v.isEmpty() || "null".equals(v)) continue;
            if (b.length() > 0) b.append(", ");
            b.append(v);
        }
        return b.toString();
    }

    // ---------------- Remotive ----------------
    public static List<Job> remotive() throws Exception {
        JSONArray a = new JSONObject(get("https://remotive.com/api/remote-jobs")).getJSONArray("jobs");
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            long ts = Util.iso(s(x, "publication_date"));
            if (ts < cut) continue;
            out.add(Job.make("remotive", s(x, "id"), s(x, "title"), s(x, "company_name"),
                    s(x, "candidate_required_location"), s(x, "job_type").replace('_', ' '),
                    s(x, "salary"), s(x, "url"), s(x, "description"), ts));
        }
        return out;
    }

    // ---------------- RemoteOK ----------------
    public static List<Job> remoteok() throws Exception {
        JSONArray a = new JSONArray(get("https://remoteok.com/api"));
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !x.has("id") || !x.has("position")) continue;
            long ts = Util.epoch(x.optLong("epoch", 0));
            if (ts == 0) ts = Util.iso(s(x, "date"));
            if (ts < cut) continue;
            String sal = Util.salary(x.optDouble("salary_min", 0), x.optDouble("salary_max", 0), "USD", "year");
            Job j = Job.make("remoteok", s(x, "id"), s(x, "position"), s(x, "company"),
                    s(x, "location"), "", sal, s(x, "url"), s(x, "description"), ts);
            j.applyUrl = s(x, "apply_url");
            out.add(j);
        }
        return out;
    }

    // ---------------- We Work Remotely (RSS) ----------------
    public static List<Job> wwr() throws Exception {
        return rss("wwr", "https://weworkremotely.com/remote-jobs.rss", true);
    }

    /** "remote" geçiyor ve "hybrid/onsite" geçmiyor mu? (karışık sitelerde süzmek için) */
    public static boolean looksRemote(String text) {
        String t = text.toLowerCase(java.util.Locale.ROOT);
        boolean r = t.contains("remote") || t.contains("anywhere") || t.contains("uzaktan")
                || t.contains("work from home") || t.contains("home based") || t.contains("home-based")
                || t.contains("homeoffice") || t.contains("home office") || t.contains("fully distributed");
        boolean bad = t.contains("hybrid") || t.contains("hibrit") || t.contains("on-site only")
                || t.contains("onsite only") || t.contains("no remote") || t.contains("not remote");
        return r && !bad;
    }

    /** Genel RSS/Atom okuyucu. remoteOnly=false ise sadece "remote" geçen ilanları alır. */
    public static List<Job> rss(String source, String url, boolean remoteOnly) throws Exception {
        String xml = get(url);
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        try {
            p.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true);
        } catch (Exception ignored) { }
        p.setInput(new StringReader(xml));
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        Map<String, String> cur = null;
        String tag = null;
        StringBuilder sb = new StringBuilder();
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String name = p.getName();
                if ("item".equals(name) || "entry".equals(name)) {
                    cur = new HashMap<>();
                } else if (cur != null) {
                    tag = name;
                    sb.setLength(0);
                    if ("link".equals(name)) {
                        String href = p.getAttributeValue(null, "href");
                        if (href != null && !cur.containsKey("link")) cur.put("link", href);
                    }
                }
            } else if (ev == XmlPullParser.TEXT) {
                if (cur != null && tag != null) sb.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String name = p.getName();
                if (("item".equals(name) || "entry".equals(name)) && cur != null) {
                    Job j = rssJob(source, cur, remoteOnly, cut);
                    if (j != null) out.add(j);
                    cur = null;
                } else if (cur != null && name.equals(tag)) {
                    String v = sb.toString().trim();
                    if (!v.isEmpty() && (!cur.containsKey(tag) || cur.get(tag).isEmpty())) cur.put(tag, v);
                    tag = null;
                }
            }
            ev = p.next();
        }
        return out;
    }

    private static String first(Map<String, String> m, String... keys) {
        for (String k : keys) {
            String v = m.get(k);
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static Job rssJob(String source, Map<String, String> cur, boolean remoteOnly, long cut) {
        String d = first(cur, "pubDate", "published", "updated", "dc:date");
        long ts = Util.rfc822(d);
        if (ts == 0) ts = Util.iso(d);
        if (ts < cut) return null;
        String full = first(cur, "title");
        String company = first(cur, "company", "job_listing:company", "jobs:company", "job:company");
        String title = full;
        if (company.isEmpty()) {
            int k = full.indexOf(": ");
            if (k > 0 && k < 60) {
                company = full.substring(0, k);
                title = full.substring(k + 2);
            } else {
                int at = full.lastIndexOf(" at ");
                if (at > 0) {
                    company = full.substring(at + 4);
                    title = full.substring(0, at);
                }
            }
        }
        String loc = first(cur, "region", "location", "job_listing:location", "jobs:location", "job:location", "country");
        String desc = first(cur, "content:encoded", "description", "content", "summary");
        String type = first(cur, "type", "job_listing:job_type", "category");
        if (!remoteOnly && !looksRemote(full + " " + loc + " " + type + " " + first(cur, "category"))) {
            String dPlain = desc.length() > 3000 ? desc.substring(0, 3000) : desc;
            String low = dPlain.toLowerCase(java.util.Locale.ROOT);
            if (!(low.contains("fully remote") || low.contains("100% remote") || low.contains("remote position")
                    || low.contains("this is a remote") || low.contains("remote-first"))) return null;
        }
        String link = first(cur, "link", "guid");
        String guid = first(cur, "guid", "id", "link");
        return Job.make(source, guid, title, company, loc, type, "", link, desc, ts);
    }

    static String nz(String s) {
        return s == null ? "" : s;
    }

    // ---------------- Jobicy ----------------
    public static List<Job> jobicy() throws Exception {
        String base = "https://jobicy.com/api/v2/remote-jobs?count=100";
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        String cursor = null, prevFirst = null;
        for (int page = 0; page < 25; page++) {
            String u = cursor == null ? base : base + "&cursor=" + URLEncoder.encode(cursor, "UTF-8");
            JSONObject o = new JSONObject(get(u));
            JSONArray a = o.optJSONArray("jobs");
            if (a == null || a.length() == 0) break;
            String first = s(a.optJSONObject(0), "id");
            if (first.equals(prevFirst)) break;
            prevFirst = first;
            long oldest = Long.MAX_VALUE;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                long ts = Util.iso(s(x, "pubDate"));
                oldest = Math.min(oldest, ts);
                if (ts < cut) continue;
                String sal = Util.salary(x.optDouble("salaryMin", 0), x.optDouble("salaryMax", 0),
                        s(x, "salaryCurrency"), s(x, "salaryPeriod"));
                out.add(Job.make("jobicy", s(x, "id"), s(x, "jobTitle"), s(x, "companyName"),
                        s(x, "jobGeo"), join(x.optJSONArray("jobType"), 3), sal, s(x, "url"),
                        s(x, "jobDescription"), ts));
            }
            cursor = s(o, "nextCursor");
            if (cursor.isEmpty() || !o.optBoolean("hasMore", false) || oldest < cut) break;
        }
        return out;
    }

    // ---------------- Himalayas ----------------
    public static List<Job> himalayas() throws Exception {
        String base = "https://himalayas.app/jobs/api?limit=20";
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        String cursor = null, prevFirst = null;
        for (int page = 0; page < 220; page++) {
            String u = cursor == null ? base : base + "&cursor=" + URLEncoder.encode(cursor, "UTF-8");
            JSONObject o = null;
            for (int attempt = 0; attempt < 4 && o == null; attempt++) {
                try {
                    o = new JSONObject(get(u));
                } catch (IOException e) {
                    // Çok hızlı istek: site kısa süre bekletir (HTTP 429)
                    if (!String.valueOf(e.getMessage()).contains("429") || attempt == 3) {
                        if (out.isEmpty()) throw e;
                        return out; // o ana kadar gelenler kalsın
                    }
                    Thread.sleep(10000L * (attempt + 1));
                }
            }
            Thread.sleep(800);
            JSONArray a = o.optJSONArray("jobs");
            if (a == null || a.length() == 0) break;
            String first = s(a.optJSONObject(0), "guid");
            if (first.equals(prevFirst)) break;
            prevFirst = first;
            long oldest = Long.MAX_VALUE;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                long ts = Util.epoch(x.optLong("pubDate", 0));
                oldest = Math.min(oldest, ts);
                if (ts < cut) continue;
                String loc = join(x.optJSONArray("locationRestrictions"), 6);
                if (loc.isEmpty()) loc = "Worldwide";
                String sal = Util.salary(x.optDouble("minSalary", 0), x.optDouble("maxSalary", 0),
                        s(x, "currency"), s(x, "salaryPeriod"));
                String url = s(x, "guid");
                if (url.isEmpty()) url = s(x, "applicationLink");
                Job j = Job.make("himalayas", s(x, "guid"), s(x, "title"), s(x, "companyName"),
                        loc, s(x, "employmentType"), sal, url, s(x, "description"), ts);
                j.applyUrl = s(x, "applicationLink");
                out.add(j);
            }
            cursor = s(o, "nextCursor");
            if (cursor.isEmpty() || oldest < cut) break;
        }
        return out;
    }

    // ---------------- Arbeitnow (sadece remote=true) ----------------
    public static List<Job> arbeitnow() throws Exception {
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int page = 1; page <= 8; page++) {
            JSONObject o = new JSONObject(get("https://www.arbeitnow.com/api/job-board-api?page=" + page));
            JSONArray a = o.optJSONArray("data");
            if (a == null || a.length() == 0) break;
            long oldest = Long.MAX_VALUE;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                long ts = Util.epoch(x.optLong("created_at", 0));
                oldest = Math.min(oldest, ts);
                if (ts < cut || !x.optBoolean("remote", false)) continue;
                out.add(Job.make("arbeitnow", s(x, "slug"), s(x, "title"), s(x, "company_name"),
                        s(x, "location"), join(x.optJSONArray("job_types"), 3), "", s(x, "url"),
                        s(x, "description"), ts));
            }
            if (oldest < cut) break;
        }
        return out;
    }

    // ---------------- Working Nomads ----------------
    public static List<Job> workingNomads() throws Exception {
        JSONArray a = new JSONArray(get("https://www.workingnomads.com/api/exposed_jobs/"));
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            long ts = Util.iso(s(x, "pub_date"));
            if (ts < cut) continue;
            out.add(Job.make("wn", s(x, "url"), s(x, "title"), s(x, "company_name"),
                    s(x, "location"), s(x, "category_name"), "", s(x, "url"),
                    s(x, "description"), ts));
        }
        return out;
    }

    // ---------------- The Muse (Esnek / Uzaktan) ----------------
    public static List<Job> muse() throws Exception {
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int page = 0; page < 30; page++) {
            JSONObject o = new JSONObject(get("https://www.themuse.com/api/public/jobs?location="
                    + URLEncoder.encode("Flexible / Remote", "UTF-8") + "&descending=true&page=" + page));
            JSONArray a = o.optJSONArray("results");
            if (a == null || a.length() == 0) break;
            int fresh = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                long ts = Util.iso(s(x, "publication_date"));
                if (ts < cut) continue;
                fresh++;
                JSONObject comp = x.optJSONObject("company");
                JSONObject refs = x.optJSONObject("refs");
                StringBuilder loc = new StringBuilder();
                JSONArray ls = x.optJSONArray("locations");
                for (int k = 0; ls != null && k < ls.length() && k < 5; k++) {
                    String n = s(ls.optJSONObject(k), "name");
                    if (n.isEmpty()) continue;
                    if (loc.length() > 0) loc.append(", ");
                    loc.append(n);
                }
                StringBuilder lv = new StringBuilder();
                JSONArray lvs = x.optJSONArray("levels");
                for (int k = 0; lvs != null && k < lvs.length() && k < 2; k++) {
                    if (lv.length() > 0) lv.append(", ");
                    lv.append(s(lvs.optJSONObject(k), "name"));
                }
                out.add(Job.make("muse", s(x, "id"), s(x, "name"), s(comp, "name"), loc.toString(),
                        lv.toString(), "", s(refs, "landing_page"), s(x, "contents"), ts));
            }
            int pc = o.optInt("page_count", 0);
            if (fresh == 0 || page + 1 >= pc) break;
        }
        return out;
    }

    // ---------------- Hacker News "Who is hiring?" ----------------
    public static List<Job> hackerNews() throws Exception {
        JSONObject q = new JSONObject(get("https://hn.algolia.com/api/v1/search_by_date?tags=story,author_whoishiring&hitsPerPage=6"));
        JSONArray hits = q.getJSONArray("hits");
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        int threads = 0;
        for (int h = 0; h < hits.length() && threads < 2; h++) {
            JSONObject st = hits.getJSONObject(h);
            if (!s(st, "title").toLowerCase(java.util.Locale.ROOT).contains("who is hiring")) continue;
            if (Util.iso(s(st, "created_at")) < cut - 31 * Db.DAY) break;
            threads++;
            JSONObject item = new JSONObject(get("https://hn.algolia.com/api/v1/items/" + s(st, "objectID")));
            JSONArray ch = item.optJSONArray("children");
            for (int i = 0; ch != null && i < ch.length(); i++) {
                JSONObject c = ch.optJSONObject(i);
                if (c == null) continue;
                long ts = Util.iso(s(c, "created_at"));
                String html = s(c, "text");
                if (ts < cut || html.isEmpty()) continue;
                String firstLine = html;
                int pIdx = firstLine.indexOf("<p>");
                if (pIdx > 0) firstLine = firstLine.substring(0, pIdx);
                firstLine = Util.plain(firstLine).replace('\n', ' ').trim();
                if (!looksRemote(firstLine)) continue;
                String company = firstLine;
                int bar = company.indexOf('|');
                if (bar > 0) company = company.substring(0, bar).trim();
                if (company.length() > 60) company = company.substring(0, 60);
                String title = firstLine.length() > 160 ? firstLine.substring(0, 160) + "…" : firstLine;
                String id = s(c, "id");
                out.add(Job.make("hn", id, title, company, "Remote", "", "",
                        "https://news.ycombinator.com/item?id=" + id, html, ts));
            }
        }
        return out;
    }

    // ---------------- Şirket kariyer sistemleri ----------------
    /** Greenhouse: hafif liste (açıklama ilan açılınca indirilir). */
    public static List<Job> greenhouse(String slug) throws Exception {
        JSONObject o = new JSONObject(get("https://boards-api.greenhouse.io/v1/boards/" + slug + "/jobs"));
        JSONArray a = o.optJSONArray("jobs");
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            long ts = Util.iso(s(x, "first_published"));
            if (ts == 0) ts = Util.iso(s(x, "updated_at"));
            if (ts < cut) continue;
            String loc = s(x.optJSONObject("location"), "name");
            if (!looksRemote(loc + " " + s(x, "title"))) continue;
            String company = s(x, "company_name");
            if (company.isEmpty()) company = slug;
            Job j = Job.make("greenhouse", slug + "/" + s(x, "id"), s(x, "title"), company, loc, "", "",
                    s(x, "absolute_url"), "", ts);
            j.applyUrl = s(x, "absolute_url");
            out.add(j);
        }
        return out;
    }

    /** Greenhouse ilan açıklaması (ilan açılınca). key = "greenhouse:slug/id" */
    public static String greenhouseDesc(String key) throws Exception {
        String k = key.substring(key.indexOf(':') + 1);
        int sl = k.indexOf('/');
        JSONObject o = new JSONObject(get("https://boards-api.greenhouse.io/v1/boards/" + k.substring(0, sl)
                + "/jobs/" + k.substring(sl + 1)));
        return s(o, "content");
    }

    public static List<Job> lever(String slug) throws Exception {
        JSONArray a = new JSONArray(get("https://api.lever.co/v0/postings/" + slug + "?mode=json"));
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            long ts = Util.epoch(x.optLong("createdAt", 0));
            if (ts < cut) continue;
            JSONObject cat = x.optJSONObject("categories");
            String loc = s(cat, "location");
            String wt = s(x, "workplaceType");
            boolean remote = "remote".equalsIgnoreCase(wt) || (!"hybrid".equalsIgnoreCase(wt)
                    && !"onsite".equalsIgnoreCase(wt) && looksRemote(loc));
            if (!remote) continue;
            String desc = s(x, "description") + s(x, "descriptionBody") + listsHtml(x.optJSONArray("lists")) + s(x, "additional");
            if (desc.isEmpty()) desc = s(x, "descriptionPlain");
            Job j = Job.make("lever", slug + "/" + s(x, "id"), s(x, "text"), pretty(slug), loc.isEmpty() ? "Remote" : loc,
                    s(cat, "commitment"), "", s(x, "hostedUrl"), desc, ts);
            j.applyUrl = s(x, "applyUrl");
            out.add(j);
        }
        return out;
    }

    static String pretty(String slug) {
        String t = slug.replaceAll("(-\\d+)$", "").replace('-', ' ').replace(".com", "");
        return t.isEmpty() ? slug : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static String listsHtml(JSONArray lists) {
        if (lists == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < lists.length(); i++) {
            JSONObject l = lists.optJSONObject(i);
            if (l == null) continue;
            b.append("<p><b>").append(s(l, "text")).append("</b></p><ul>").append(s(l, "content")).append("</ul>");
        }
        return b.toString();
    }

    public static List<Job> ashby(String slug) throws Exception {
        JSONObject o = new JSONObject(get("https://api.ashbyhq.com/posting-api/job-board/" + slug + "?includeCompensation=true"));
        JSONArray a = o.optJSONArray("jobs");
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || (x.has("isListed") && !x.optBoolean("isListed", true))) continue;
            long ts = Util.iso(s(x, "publishedAt"));
            if (ts < cut) continue;
            String wt = s(x, "workplaceType");
            boolean remote = "remote".equalsIgnoreCase(wt) || (x.optBoolean("isRemote", false) && !"hybrid".equalsIgnoreCase(wt));
            if (!remote) continue;
            JSONObject comp = x.optJSONObject("compensation");
            String sal = s(comp, "compensationTierSummary");
            Job j = Job.make("ashby", slug + "/" + s(x, "id"), s(x, "title"), pretty(slug), s(x, "location"),
                    s(x, "employmentType"), sal, s(x, "jobUrl"), s(x, "descriptionHtml"), ts);
            j.applyUrl = s(x, "applyUrl");
            out.add(j);
        }
        return out;
    }

    // ---------------- JSearch (Google for Jobs: LinkedIn, Indeed, Glassdoor, Kariyer.net…) ----------------
    /** Ücretsiz plan: ayda 200 istek. Her çağrı sayılır; 190'a gelince durur. */
    public static List<Job> jsearch(android.content.Context ctx) throws Exception {
        android.content.SharedPreferences p = Engine.prefs(ctx);
        String key = p.getString("jsearchKey", "").trim();
        if (key.isEmpty()) return new ArrayList<>();
        String month = new java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(new java.util.Date());
        if (!month.equals(p.getString("jsMonth", ""))) p.edit().putString("jsMonth", month).putInt("jsUsed", 0).apply();

        // [arama, ülke, dil, sayfa, sadece-uzaktan filtresi]
        // Not: country=tr + work_from_home + 3 gün çok dar kaldı (0 sonuç); aramalar genişletildi.
        String[][] queries = {
                // Test (18.12): "remote"+tr+work_from_home = 0 sonuç → JSearch'ün uzaktan filtresi TR'de çalışmıyor,
                // uzaktan kontrolü uygulama yapıyor. Günde 5 istek ≈ ayda 150 (sınır 200).
                {"remote", "tr", "", "1", "0"},
                {"uzaktan", "tr", "tr", "2", "0"},
                {"evden çalışma", "tr", "tr", "1", "0"},
                {"remote jobs Turkey", "", "", "1", "1"},
        };
        StringBuilder debug = new StringBuilder();
        // İlk çalışmada bir kerelik "son 1 ay" (15 günden eskiler zaten atılır), sonra her gün "son 1 hafta"
        final boolean first = !p.getBoolean("jsFirstDone", false);
        final String range = first ? "month" : "week";
        if (first) debug.append("[ilk tarama: 1 ay] ");
        List<Job> out = new ArrayList<>();
        long cut = Db.cutoff();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] q : queries) {
            String cursor = null;
            int pages = Integer.parseInt(q[3]);
            for (int pg = 0; pg < pages; pg++) {
                if (p.getInt("jsUsed", 0) >= 190) return out; // aylık hak bitmek üzere
                StringBuilder u = new StringBuilder("https://api.openwebninja.com/jsearch/search-v2?query=")
                        .append(URLEncoder.encode(q[0], "UTF-8"))
                        .append("&date_posted=").append(range);
                if (!q[1].isEmpty()) u.append("&country=").append(q[1]);
                if ("1".equals(q[4])) u.append("&work_from_home=true");
                if (!q[2].isEmpty()) u.append("&language=").append(q[2]);
                if (cursor != null) u.append("&cursor=").append(URLEncoder.encode(cursor, "UTF-8"));
                String body = null;
                for (int attempt = 0; body == null; attempt++) {
                    try {
                        body = getWithKey(u.toString(), key, p);
                    } catch (java.net.UnknownHostException | java.net.SocketTimeoutException | java.net.ConnectException e) {
                        // Telefon sunucuya ulaşamadı (DNS/bağlantı): bu hak saymaz, biraz bekleyip tekrar dene
                        if (attempt >= 2) throw new IOException("JSearch sunucusuna ulaşılamadı (internet/DNS): " + e.getMessage());
                        Thread.sleep(5000L * (attempt + 1));
                    }
                }
                Object root = new org.json.JSONTokener(body).nextValue();
                List<JSONObject> jobs = new ArrayList<>();
                collectJobs(root, jobs, 0);
                if (debug.length() > 0) debug.append(" | ");
                debug.append(q[0]).append(':').append(jobs.size());
                if (jobs.isEmpty() && body.length() > 0 && !debug.toString().contains("{"))
                    debug.append(" ").append(body.length() > 120 ? body.substring(0, 120) : body);
                for (JSONObject x : jobs) {
                    String id = s(x, "job_id");
                    if (id.isEmpty() || !seen.add(id)) continue;
                    if (!"1".equals(q[4])) {
                        // uzaktan filtresi olmadan arandı: ilan gerçekten uzaktan mı?
                        String blob = (s(x, "job_title") + " " + s(x, "work_arrangement") + " "
                                + s(x, "job_description")).toLowerCase(java.util.Locale.ROOT);
                        boolean remote = x.optBoolean("job_is_remote", false) || blob.contains("remote")
                                || blob.contains("uzaktan") || blob.contains("evden çalış") || blob.contains("home office")
                                || blob.contains("work from home");
                        if (!remote || blob.contains("hybrid") || blob.contains("hibrit")) continue;
                    }
                    long ts = Util.epoch(x.optLong("job_posted_at_timestamp", 0));
                    if (ts == 0) ts = Util.iso(s(x, "job_posted_at_datetime_utc"));
                    if (ts == 0) ts = System.currentTimeMillis(); // tarih yoksa: son 3 günlük aramadan geldi
                    if (ts < cut) continue;
                    String country = s(x, "job_country");
                    String loc = s(x, "job_location");
                    if (loc.isEmpty()) loc = join(new JSONArray().put(s(x, "job_city")).put(country), 2);
                    String publisher = s(x, "job_publisher");
                    String desc = s(x, "job_description").replace("&", "&amp;").replace("<", "&lt;")
                            .replace("\n", "<br>");
                    String sal = s(x, "job_salary_string");
                    if (sal.isEmpty()) sal = Util.salary(x.optDouble("job_min_salary", 0), x.optDouble("job_max_salary", 0),
                            "", s(x, "job_salary_period"));
                    String url = s(x, "job_google_link");
                    String apply = s(x, "job_apply_link");
                    if (url.isEmpty()) url = apply;
                    Job j = Job.make(publisher.isEmpty() ? "JSearch" : publisher, id, s(x, "job_title"),
                            s(x, "employer_name"), loc, s(x, "job_employment_type"), sal, url, desc, ts);
                    j.key = "jsearch:" + id;
                    j.applyUrl = apply;
                    j.trHint = "tr".equalsIgnoreCase(country) || loc.toLowerCase(java.util.Locale.ROOT).matches(".*(turkey|türkiye|turkiye|istanbul|ankara|izmir).*");
                    out.add(j);
                }
                cursor = findString(root, "cursor", 0);
                if (cursor == null || cursor.isEmpty() || jobs.isEmpty()) break;
            }
        }
        p.edit().putString("jsDebug", debug.toString()).putBoolean("jsFirstDone", true).apply();
        return out;
    }

    private static okhttp3.OkHttpClient jsClient;

    /**
     * Önce telefonun normal adres bulucusu (DNS) denenir; bulamazsa (bazı mobil operatörler / reklam
     * engelleyiciler) Cloudflare ve Google güvenli DNS'i (DNS-over-HTTPS) kullanılır.
     */
    static synchronized okhttp3.OkHttpClient jsClient() throws IOException {
        if (jsClient != null) return jsClient;
        okhttp3.OkHttpClient boot = new okhttp3.OkHttpClient.Builder()
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build();
        final okhttp3.dnsoverhttps.DnsOverHttps cf = new okhttp3.dnsoverhttps.DnsOverHttps.Builder().client(boot)
                .url(okhttp3.HttpUrl.get("https://cloudflare-dns.com/dns-query"))
                .bootstrapDnsHosts(java.net.InetAddress.getByName("1.1.1.1"), java.net.InetAddress.getByName("1.0.0.1"))
                .build();
        final okhttp3.dnsoverhttps.DnsOverHttps gg = new okhttp3.dnsoverhttps.DnsOverHttps.Builder().client(boot)
                .url(okhttp3.HttpUrl.get("https://dns.google/dns-query"))
                .bootstrapDnsHosts(java.net.InetAddress.getByName("8.8.8.8"), java.net.InetAddress.getByName("8.8.4.4"))
                .build();
        okhttp3.Dns dns = new okhttp3.Dns() {
            @Override
            public List<java.net.InetAddress> lookup(String hostname) throws java.net.UnknownHostException {
                try {
                    return okhttp3.Dns.SYSTEM.lookup(hostname);
                } catch (java.net.UnknownHostException e) {
                    try {
                        return cf.lookup(hostname);
                    } catch (java.net.UnknownHostException e2) {
                        return gg.lookup(hostname);
                    }
                }
            }
        };
        jsClient = new okhttp3.OkHttpClient.Builder()
                .dns(dns)
                .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build();
        return jsClient;
    }

    static String getWithKey(String u, String key, android.content.SharedPreferences p) throws IOException {
        okhttp3.Request req = new okhttp3.Request.Builder().url(u)
                .header("x-api-key", key).header("Accept", "application/json").build();
        okhttp3.Response r = jsClient().newCall(req).execute();
        try {
            int code = r.code();
            // Sunucu cevap verdi: bu istek aylık haktan sayılır
            p.edit().putInt("jsUsed", p.getInt("jsUsed", 0) + 1).apply();
            String body = r.body() != null ? r.body().string() : "";
            if (code == 401 || code == 403) throw new IOException("JSearch anahtarı/aboneliği geçersiz (" + code + ")");
            if (code == 429) throw new IOException("JSearch aylık/saatlik hakkı doldu (429)");
            if (code >= 400) {
                String msg = body.length() > 160 ? body.substring(0, 160) : body;
                throw new IOException("JSearch HTTP " + code + " " + msg);
            }
            return body;
        } finally {
            r.close();
        }
    }

    /** Cevabın neresinde olursa olsun "job_id" içeren nesneleri toplar (API biçimi değişse de çalışsın). */
    static void collectJobs(Object o, List<JSONObject> out, int depth) {
        if (depth > 6 || o == null) return;
        if (o instanceof JSONObject) {
            JSONObject jo = (JSONObject) o;
            if (jo.has("job_id") && jo.has("job_title")) {
                out.add(jo);
                return;
            }
            JSONArray names = jo.names();
            for (int i = 0; names != null && i < names.length(); i++) collectJobs(jo.opt(names.optString(i)), out, depth + 1);
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) collectJobs(a.opt(i), out, depth + 1);
        }
    }

    static String findString(Object o, String key, int depth) {
        if (depth > 4 || o == null) return null;
        if (o instanceof JSONObject) {
            JSONObject jo = (JSONObject) o;
            if (jo.has(key) && !jo.isNull(key) && jo.opt(key) instanceof String) return jo.optString(key);
            JSONArray names = jo.names();
            for (int i = 0; names != null && i < names.length(); i++) {
                Object v = jo.opt(names.optString(i));
                if (v instanceof JSONObject) {
                    String r = findString(v, key, depth + 1);
                    if (r != null) return r;
                }
            }
        }
        return null;
    }
}
