package com.uzaktanis.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Listedeki arama kutusu ve "Türkiye'ye özel" süzgeci. */
public class Filter {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    /** Bulut taraması uzun ülke listelerini böyle kısaltıyor (cloud_scan.py short_loc, Db.onUpgrade). */
    private static final Pattern MANY = Pattern.compile("ulke daha|baska ulkeler");

    /** Büyük/küçük harf ve Türkçe harf farkı aramayı etkilemesin: "Müşteri" = "musteri". */
    static String fold(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı', 'i'), Normalizer.Form.NFD);
        return MARKS.matcher(n).replaceAll("");
    }

    /** Yazılan bütün kelimeler başlıkta (çeviri ya da orijinal), şirkette veya konumda geçmeli. */
    static boolean matches(String query, String... fields) {
        StringBuilder b = new StringBuilder();
        for (String f : fields) b.append(fold(f)).append('\n');
        String text = b.toString();
        for (String w : fold(query).trim().split("\\s+")) if (!text.contains(w)) return false;
        return true;
    }

    /** Konumda Türkiye'den başka ülke ya da bölge yazmıyor mu? */
    static boolean turkeyOnly(String location) {
        if (location == null) return true;
        if (MANY.matcher(fold(location)).find()) return false;
        String loc = Elig.low(location);
        return !Elig.LOC_BLOCK.matcher(loc.replace('-', ' ')).find() && !Elig.WORLD_P.matcher(loc).find();
    }

    static List<Job> apply(List<Job> all, String query, boolean turkeyOnly) {
        boolean search = !query.trim().isEmpty();
        if (!search && !turkeyOnly) return all;
        List<Job> out = new ArrayList<>();
        for (Job j : all) {
            if (turkeyOnly && !turkeyOnly(j.location)) continue;
            if (search && !matches(query, j.title, j.titleTr, j.company, j.location, j.locTr)) continue;
            out.add(j);
        }
        return out;
    }
}
