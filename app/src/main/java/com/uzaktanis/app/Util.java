package com.uzaktanis.app;

import android.text.Html;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class Util {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    /** ISO tarih ("2026-12-16T02:51:56-05:00", "...Z", "2026-12-16T02:51:56") -> milisaniye. */
    public static long iso(String s) {
        if (s == null) return 0;
        s = s.trim();
        if (s.isEmpty() || "null".equals(s)) return 0;
        s = s.replaceFirst("(T\\d{2}:\\d{2}:\\d{2})\\.\\d+", "$1");
        if (s.endsWith("Z")) s = s.substring(0, s.length() - 1) + "+00:00";
        return parse(s, new String[]{"yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd HH:mm:ssXXX", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd"});
    }

    /** RSS tarihi ("Tue, 16 Dec 2026 10:00:00 +0000"). */
    public static long rfc822(String s) {
        if (s == null) return 0;
        s = s.trim();
        return parse(s, new String[]{"EEE, dd MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm:ss zzz"});
    }

    private static long parse(String s, String[] pats) {
        for (String p : pats) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                f.setTimeZone(UTC);
                f.setLenient(false);
                ParsePosition pp = new ParsePosition(0);
                Date d = f.parse(s, pp);
                if (d != null && pp.getIndex() == s.length()) return d.getTime();
            } catch (Exception ignored) { }
        }
        return 0;
    }

    /** Saniye ya da milisaniye gelen sayıyı milisaniyeye çevirir. */
    public static long epoch(long v) {
        if (v <= 0) return 0;
        return v < 100000000000L ? v * 1000 : v;
    }

    public static String ago(long ts) {
        if (ts <= 0) return "";
        long days = (System.currentTimeMillis() - ts) / Db.DAY;
        if (days <= 0) return "bugün";
        if (days == 1) return "dün";
        return days + " gün önce";
    }

    public static String date(long ts) {
        if (ts <= 0) return "";
        return new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(ts));
    }

    public static String salary(double min, double max, String cur, String period) {
        if (min <= 0 && max <= 0) return "";
        StringBuilder b = new StringBuilder();
        if (min > 0) b.append(num(min));
        if (max > 0 && max != min) b.append(b.length() > 0 ? "–" : "").append(num(max));
        if (cur != null && !cur.isEmpty() && !"null".equals(cur)) b.append(' ').append(cur);
        if (period != null && !period.isEmpty() && !"null".equals(period)) {
            String p = period.toLowerCase(Locale.ROOT);
            if (p.startsWith("hour")) p = "saatlik";
            else if (p.startsWith("year") || p.startsWith("annual")) p = "yıllık";
            else if (p.startsWith("month")) p = "aylık";
            else if (p.startsWith("week")) p = "haftalık";
            b.append(" (").append(p).append(')');
        }
        return b.toString();
    }

    private static String num(double v) {
        if (v == Math.rint(v)) return String.format(Locale.US, "%,d", (long) v);
        return String.format(Locale.US, "%,.2f", v);
    }

    /** HTML açıklamayı düz metne çevirir. */
    public static String plain(String html) {
        if (html == null) return "";
        String s = html;
        if (s.contains("&lt;") && !s.contains("<p") && !s.contains("<br") && !s.contains("<li")) {
            s = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
        }
        s = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
        s = s.replace('\u00A0', ' ').replace("\uFFFC", "")
                .replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
        return s;
    }

    /** İlan metnindeki bağlantıları (şirket sitesi, başvuru formu, e-posta) bulur. */
    public static java.util.List<String> links(String html, String skipHost) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (html == null) return new java.util.ArrayList<>(out);
        String s = html.replace("&amp;", "&").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?i)(https?://[^\\s\"'<>()]+|mailto:[^\\s\"'<>()]+|[\\w.+-]+@[\\w-]+\\.[\\w.]+)")
                .matcher(s);
        while (m.find() && out.size() < 8) {
            String u = m.group(1).replaceAll("[.,;:]+$", "");
            String low = u.toLowerCase(Locale.ROOT);
            if (low.matches(".*\\.(png|jpe?g|gif|webp|svg)(\\?.*)?$")) continue;
            if (low.contains("facebook.com") || low.contains("twitter.com") || low.contains("x.com/")
                    || low.contains("instagram.com") || low.contains("utm_source=remoteok")) continue;
            if (skipHost != null && !skipHost.isEmpty() && low.contains(skipHost)) continue;
            if (low.startsWith("mailto:")) u = u.substring(7);
            out.add(u);
        }
        return new java.util.ArrayList<>(out);
    }

    public static String host(String url) {
        try {
            String h = android.net.Uri.parse(url).getHost();
            if (h == null) return "";
            h = h.toLowerCase(Locale.ROOT);
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean isWeb(String url) {
        return url != null && url.matches("(?i)https?://.+");
    }

    public static String sourceName(String src) {
        if (src == null) return "";
        switch (src) {
            case "remotive": return "Remotive";
            case "remoteok": return "RemoteOK";
            case "wwr": return "We Work Remotely";
            case "jobicy": return "Jobicy";
            case "himalayas": return "Himalayas";
            case "arbeitnow": return "Arbeitnow";
            case "wn": return "Working Nomads";
            case "muse": return "The Muse";
            case "hn": return "Hacker News";
            case "greenhouse": return "Şirket sitesi (Greenhouse)";
            case "lever": return "Şirket sitesi (Lever)";
            case "ashby": return "Şirket sitesi (Ashby)";
            default: return src;
        }
    }
}
