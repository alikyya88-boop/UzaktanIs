package com.uzaktanis.app;

import java.util.Locale;

/** Tek bir iş ilanı. */
public class Job {
    public String key, dupKey, source, title, company, location, jobType, salary, url, applyUrl = "", descHtml;
    public long pubTs, addedTs, appliedTs, statusTs;
    public int status;
    public String titleTr, locTr, descTr, lang, eligNote;
    public int elig = Elig.PENDING;
    public int checked;
    /** Kaynak, ilanın Türkiye için olduğunu söylüyor (ör. JSearch country=tr) */
    public boolean trHint;

    public static Job make(String source, String id, String title, String company, String location,
                           String jobType, String salary, String url, String desc, long pubTs) {
        Job j = new Job();
        j.source = source;
        j.title = clean(title);
        j.company = clean(company);
        j.location = clean(location);
        j.jobType = clean(jobType);
        j.salary = clean(salary);
        j.url = url == null ? "" : url.trim();
        j.descHtml = desc == null ? "" : desc;
        j.pubTs = pubTs;
        String k = (id == null || id.trim().isEmpty() || "null".equals(id)) ? j.url : id.trim();
        j.key = source + ":" + k;
        // Aynı ilan farklı sitelerde de olabilir: şirket + başlık ile tekilleştir
        j.dupKey = norm(j.company) + "|" + norm(j.title);
        return j;
    }

    static String clean(String s) {
        if (s == null || "null".equals(s)) return "";
        return s.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
    }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static final java.util.regex.Pattern INTERN = java.util.regex.Pattern.compile(
            "(?i)\\b(intern|interns|internship|internships|trainee|traineeship|apprentice|apprenticeship"
                    + "|working student|werkstudent|praktikum|praktikant|stagiaire|pasant[ií]a|becario|est[aá]gio"
                    + "|staj|stajyer|summer analyst|co-op)\\b");

    /** Staj / çıraklık / öğrenci işi mi? (bu ilanlar hiç gösterilmez) */
    public static boolean isInternship(String title, String jobType) {
        String t = (title == null ? "" : title) + " " + (jobType == null ? "" : jobType);
        return INTERN.matcher(t).find();
    }

    public String shownTitle() {
        return (titleTr != null && !titleTr.isEmpty()) ? titleTr : title;
    }

    public String shownLocation() {
        return (locTr != null && !locTr.isEmpty()) ? locTr : location;
    }
}
