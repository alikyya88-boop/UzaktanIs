package com.uzaktanis.app;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Telefonda çalışan ücretsiz çeviri (Google ML Kit). İlanın dilini kendisi tanır. */
public class Tr {
    public static class ModelUnavailable extends Exception {
        ModelUnavailable(String m, Throwable c) { super(m, c); }
    }

    public interface Progress { void on(int done, int total, String partial); }

    private static final Map<String, Translator> clients = new HashMap<>();
    private static final Set<String> ready = java.util.Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, Object> locks = new HashMap<>();
    private static final Map<String, String> locCache = new HashMap<>();
    private static final Object LID_LOCK = new Object();
    private static LanguageIdentifier lid;

    private static Translator client(String src) {
        synchronized (clients) {
            Translator t = clients.get(src);
            if (t == null) {
                t = Translation.getClient(new TranslatorOptions.Builder()
                        .setSourceLanguage(src).setTargetLanguage(TranslateLanguage.TURKISH).build());
                clients.put(src, t);
            }
            return t;
        }
    }

    private static Object lockFor(String src) {
        synchronized (locks) {
            Object o = locks.get(src);
            if (o == null) {
                o = new Object();
                locks.put(src, o);
            }
            return o;
        }
    }

    public static boolean isReady(String src) {
        return src == null || "tr".equals(src) || "x".equals(src) || ready.contains(src);
    }

    /** Dil modelini indirir. Her dilin kendi kilidi var: bir dilin indirmesi diğerlerini bekletmez. */
    public static void ensure(String src) throws ModelUnavailable {
        ensure(src, 300);
    }

    public static void ensure(String src, int seconds) throws ModelUnavailable {
        if (ready.contains(src)) return;
        synchronized (lockFor(src)) {
            if (ready.contains(src)) return;
            try {
                Tasks.await(client(src).downloadModelIfNeeded(new DownloadConditions.Builder().build()),
                        seconds, TimeUnit.SECONDS);
                ready.add(src);
            } catch (Exception e) {
                throw new ModelUnavailable("Telefon çeviri modelini indiremedi (" + src + "). En kolay çözüm: ⚙ Ayarlar'dan Gemini anahtarı ekle.", e);
            }
        }
    }

    /** Dil kodu döner ("en", "de"...); Türkçe ise "tr"; ML Kit desteklemiyorsa "x". */
    public static String detect(String text) {
        String code = "en";
        try {
            LanguageIdentifier l;
            synchronized (LID_LOCK) {
                if (lid == null) lid = LanguageIdentification.getClient();
                l = lid;
            }
            String c = Tasks.await(l.identifyLanguage(text), 30, TimeUnit.SECONDS);
            if (c != null && !"und".equals(c)) code = c;
        } catch (Exception ignored) { }
        if ("tr".equals(code)) return "tr";
        String s = TranslateLanguage.fromLanguageTag(code);
        return s == null ? "x" : s;
    }

    public static String translate(String text, String src) throws Exception {
        if (text == null || text.trim().isEmpty() || src == null || "tr".equals(src) || "x".equals(src)) return text;
        ensure(src);
        return Tasks.await(client(src).translate(text), 60, TimeUnit.SECONDS);
    }

    /** Başlık + konum çevirisi (liste için). */
    public static void header(Job j) throws Exception {
        String sample = Util.plain(j.descHtml);
        if (sample.length() > 400) sample = sample.substring(0, 400);
        j.lang = detect(j.title + ". " + sample);
        j.titleTr = translate(j.title, j.lang);
        String loc = j.location;
        if (loc != null && !loc.isEmpty()) {
            String cached;
            synchronized (locCache) { cached = locCache.get(loc); }
            if (cached == null) {
                cached = translate(loc, "en");
                synchronized (locCache) { locCache.put(loc, cached); }
            }
            j.locTr = cached;
        }
    }

    /** Uzun metni paragraf paragraf çevirir. */
    public static String longText(String text, String src, Progress pr) throws Exception {
        if ("tr".equals(src) || "x".equals(src)) return text;
        String[] paras = text.split("\n");
        java.util.List<String> chunks = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String p : paras) {
            if (cur.length() + p.length() > 700 && cur.length() > 0) {
                chunks.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append('\n');
            cur.append(p);
        }
        if (cur.length() > 0) chunks.add(cur.toString());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            if (out.length() > 0) out.append('\n');
            out.append(translateKeepBlank(chunks.get(i), src));
            if (pr != null) pr.on(i + 1, chunks.size(), out.toString());
        }
        return out.toString();
    }

    private static String translateKeepBlank(String chunk, String src) throws Exception {
        // Boş satırları koru: satırları tek tek değil, blok halinde çevir
        String r = translate(chunk, src);
        return r == null ? chunk : r;
    }
}
