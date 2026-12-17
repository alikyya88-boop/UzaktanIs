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
        String xml = get("https://weworkremotely.com/remote-jobs.rss");
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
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
                if ("item".equals(name)) {
                    cur = new HashMap<>();
                } else if (cur != null) {
                    tag = name;
                    sb.setLength(0);
                }
            } else if (ev == XmlPullParser.TEXT) {
                if (cur != null && tag != null) sb.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String name = p.getName();
                if ("item".equals(name) && cur != null) {
                    long ts = Util.rfc822(cur.get("pubDate"));
                    if (ts >= cut) {
                        String full = nz(cur.get("title"));
                        String company = "", title = full;
                        int k = full.indexOf(": ");
                        if (k > 0) {
                            company = full.substring(0, k);
                            title = full.substring(k + 2);
                        }
                        String link = nz(cur.get("link"));
                        String guid = nz(cur.get("guid"));
                        out.add(Job.make("wwr", guid.isEmpty() ? link : guid, title, company,
                                nz(cur.get("region")), nz(cur.get("type")), "", link,
                                nz(cur.get("description")), ts));
                    }
                    cur = null;
                } else if (cur != null && name.equals(tag)) {
                    cur.put(tag, sb.toString().trim());
                    tag = null;
                }
            }
            ev = p.next();
        }
        return out;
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
        for (int page = 0; page < 10; page++) {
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
        for (int page = 0; page < 40; page++) {
            String u = cursor == null ? base : base + "&cursor=" + URLEncoder.encode(cursor, "UTF-8");
            JSONObject o = new JSONObject(get(u));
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
}
