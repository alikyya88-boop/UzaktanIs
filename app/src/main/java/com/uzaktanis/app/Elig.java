package com.uzaktanis.app;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Türkiye'den başvurulabilir mi? (telefon içinde hızlı ön kontrol; Gemini varsa o da ayrıca bakar)
 * Kodlar: -1 bakılmadı, 0 belirsiz, 1 ülke şartı yok, 2 Türkiye açıkça dahil, 3 başka ülkede ikamet/çalışma izni şartı.
 */
public class Elig {
    public static final int PENDING = -1, UNKNOWN = 0, OK = 1, TURKEY = 2, BLOCKED = 3;

    // Türkiye dışı ülke/bölge adları (İngilizce, ilanlarda geçtiği haliyle)
    static final String C = "(?:the )?(?:u\\.s\\.a?\\.?|usa|us|united states?(?: of america)?|america|north america|canada|mexico"
            + "|latam|latin america|south america|central america|brazil|argentina|chile|colombia|peru|uruguay|costa rica"
            + "|uk|u\\.k\\.|united kingdom|great britain|britain|england|scotland|ireland|germany|france|spain|portugal|italy"
            + "|netherlands|belgium|switzerland|austria|poland|romania|czech(?: republic)?|hungary|greece|sweden|norway|denmark"
            + "|finland|india|pakistan|bangladesh|philippines|indonesia|vietnam|malaysia|singapore|japan|korea|china|taiwan"
            + "|australia|new zealand|apac|asia|africa|nigeria|kenya|south africa|egypt|israel|uae|dubai|saudi arabia"
            + "|european union|eu|eea"
            + "|estonia|latvia|lithuania|bulgaria|croatia|serbia|slovenia|slovakia|czechia|bosnia(?: and herzegovina)?|albania|north macedonia|macedonia|montenegro|kosovo|moldova|ukraine|belarus|russia|armenia|azerbaijan|kazakhstan|uzbekistan|cyprus|malta|luxembourg|iceland|liechtenstein|monaco|andorra|united arab emirates|qatar|bahrain|k"
            + "uwait|oman|jordan|lebanon|morocco|tunisia|algeria|ghana|ethiopia|uganda|rwanda|tanzania|senegal|cameroon|thailand|sri lanka|nepal|cambodia|hong kong|ecuador|bolivia|paraguay|venezuela|guatemala|honduras|el salvador|nicaragua|panama|dominican republic|puerto rico|jamaica|europe|european|nordics?|dach|benelux|baltics?|anz|uki"
            + "|americas|amer|oceania|ksa|scandinavia|caribbean|quebec|afghanistan|angola|bahamas|barbados|belize|benin|bhutan|botswana|burkina faso|burundi|congo|cuba|eritrea|fiji|gabon|gambia|guyana|haiti|iraq|ivory coast|kyrgyzstan|laos|lesotho|liberia|libya|madagascar|malawi|maldives|mali|mauritania|mauritius|mongolia|mozambique|myanmar|namibia|niger|papua new guinea|sierra leone|somalia|sudan|suriname|tajikistan|togo|trinidad|turkmenistan|yemen|zambia|zimbabwe)";

    static final Pattern TURKEY_P = Pattern.compile("\\b(turkey|türkiye|turkiye|istanbul|ankara|izmir|turkish)\\b");
    static final Pattern WORLD_P = Pattern.compile("(worldwide|anywhere|global(ly)?\\b|work from anywhere|any country"
            + "|no location restriction|location[- ]independent|all countries|international|\\bemea\\b)");
    // Metindeki çıplak "global/international/worldwide" çoğu zaman şirketi anlatır ("global leader", "customers worldwide");
    // konum boşken ilanı dünya geneli saymak için işe alım/çalışma yeri sözü gerekir ("work from anywhere", "we hire globally", "remote (global)").
    static final Pattern WORLD_DESC = Pattern.compile("\\b(work|working|works|live|based|located|hire|hires|hiring|remote|remotely|candidates|applicants|open to|join us|location:?)\\b[^.\\n]{0,40}\\b(anywhere|worldwide|globally|any country|all countries|around the world|across the globe)\\b(?! distributed)(?! (in|within) ((the|your) )?(country|" + C + "))|\\banywhere in the world\\b|\\bany country\\b|no location restriction|location[- ]independent|\\b(remote|remotely)[^\\p{L}\\p{N}.]{0,3}(global|worldwide|international|emea)\\b|\\b(global|globally|worldwide|emea)[- ,(]{1,3}remote\\b|\\bfully remote and global\\b|\\b(based|located|reside|live|candidates|applicants|remote|location:?)( \\w+){0,3} (in|within|across|from) (the )?emea\\b");
    static final Pattern WORLD_TITLE = Pattern.compile("\\b(emea|worldwide|anywhere)\\b");
    static final Pattern LOC_BLOCK = Pattern.compile("\\b" + C + "(?![a-z])");
    // "Anywhere in India" dünya geneli değildir ("Anywhere in the World" öyledir)
    static final Pattern ANY_IN = Pattern.compile("\\banywhere (in|within) " + C + "(?![a-z])");
    // Konum alanından bu kelimeler çıkınca geriye bir şey kalıyorsa tanımadığımız bir yer adıdır ("Zug", "CRI"):
    // metindeki "global/international" sözü onu dünya geneli yapmaz. Saat dilimi yazanlar ("CET +/- 3 hours") yer adı sayılmaz.
    static final Pattern LOC_FILL = Pattern.compile("(?<!\\p{L})(remote|uzaktan|evden|çalış\\p{L}*|home|office|homeoffice|based|work(ing)?|from|jobs?|only|fully|flexible|distributed|virtual|various|multiple|locations?|any|or|and|the|werken op afstand|télétravail|teletrabajo)(?!\\p{L})|[^\\p{L}]+");
    static final Pattern LOC_TZ = Pattern.compile("\\b(time ?zones?|cet|cest|gmt|utc|eet|hours)\\b");
    static final Pattern US_STATE = Pattern.compile("\\b(california|new york|texas|florida|washington|illinois|massachusetts"
            + "|colorado|georgia|virginia|ny|ca|tx|fl|wa|nyc|san francisco|los angeles|seattle|boston|chicago|austin"
            + "|toronto|vancouver|london|berlin|paris|madrid|lisbon|amsterdam|dublin|warsaw|bangalore|manila|sydney"
            + "|santiago|são paulo|sao paulo|buenos aires|bogota|bogotá"
            + "|alabama|alaska|arizona|arkansas|connecticut|delaware|district of columbia|hawaii|idaho|indiana|iowa|kansas|kentucky|louisiana|maine|maryland|michigan|minnesota|mississippi|missouri|montana|nebraska|nevada|new hampshire|new jersey|new mexico|north carolina|north dakota|ohio|oklahoma|oregon|pennsylvania|rhode island|south carolina|south dakota|tennessee|utah|vermont|west virginia|wisconsin|wyoming|ontario|alberta|british columbia|manitoba|saskatchewan|nova scotia|new brunswick|montreal|montréal|ottawa|calgary|edmonton|atlanta|denver|dallas|houston|phoenix|philadelphia|minneapolis|detroit|san diego|sf bay area|bay area|hamburg|munich|münchen|frankfurt|cologne|köln|vienna|innsbruck|zurich|zürich|geneva|barcelona|milan|rome|brussels|stockholm|copenhagen|oslo|helsinki|prague|budapest|bucharest|sofia|athens|krakow|bengaluru|mumbai|delhi|hyderabad|pune|chennai|melbourne|brisbane|tokyo|beijing|shanghai|shenzhen|bangkok|jakarta|kuala lumpur|abu dhabi|riyadh|doha|cairo|lagos|nairobi|cape town|johannesburg|tel aviv)\\b");

    // Başlıkta Türkiye geçiyorsa Türkiye ilanıdır; başlıkta başka ülke/bölge/eyalet geçiyorsa (ör. "AE - Spain", "(Texas)") o yere bağlıdır
    static final Pattern TITLE_TR = Pattern.compile("\\b(turkey|türkiye|turkiye|istanbul|ankara|izmir)\\b");
    static final Pattern TITLE_PLACE = Pattern.compile("(\\s[-–|,/]\\s*|\\(|\\[|,\\s*|\\s(?:in|for)\\s)" + C + "(?![a-z])"
            + "|(\\s[-–|,/]\\s*|\\(|\\[|,\\s*)" + US_STATE.pattern().substring(2));

    static final Pattern DESC_BLOCK = Pattern.compile(
            "((must|should|need to|required to|have to)( currently)? (be )?(reside|resident|located|based|live|living|physically located)"
                    + "( in| within| out of)? " + C + "(?![a-z]))"
                    + "|((reside|resident|residing|located|based|living) (in|within) " + C + "(?![a-z])[^.]{0,40}(required|only|must))"
                    + "|((legally )?(authori[sz]ed|eligible|permitted) to work (in|within|for) " + C + "(?![a-z]))"
                    + "|(\\b" + C + " (citizens?|residents?|work authori[sz]ation)( only)?\\b[^.]{0,30}(required|only|must))"
                    + "|(only (accepting|considering|hiring|open to)[^.]{0,30}(candidates|applicants|residents|people)? ?(from|in|located in|based in) " + C + "(?![a-z]))"
                    + "|(open (only )?to (candidates|applicants|residents)[^.]{0,20}(in|of|from) " + C + "(?![a-z]))"
                    + "|(\\b" + C + "[- ]based (candidates|applicants|only)\\b)"
                    + "|(this (role|position|job) is (only )?(open|available) (only )?(to|in|for)[^.]{0,30}" + C + "(?![a-z]))");

    /** Job'un elig ve eligNote alanlarını doldurur. */
    public static void classify(Job j) {
        String loc = low(j.location);
        String desc = low(Util.plain(j.descHtml));
        String title = low(j.title);
        int[] r = classify(loc, desc, title);
        j.elig = r[0];
        j.eligNote = r[0] == BLOCKED ? (r.length > 1 ? "Başlıkta başka ülke/bölge var: " + j.title : note(loc)) : null;
        if (j.trHint && j.elig != BLOCKED) {
            j.elig = TURKEY;
            j.eligNote = null;
        }
    }

    /** Küçük harf; "İzmir" → "i" + ayrı nokta işareti olur, nokta atılmazsa "izmir" ile eşleşmez. */
    static String low(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("\u0307", "");
    }

    static int[] classify(String loc, String desc, String title) {
        // 1) Konum alanı / başlık
        if (TURKEY_P.matcher(loc).find() || TITLE_TR.matcher(title).find()) return new int[]{TURKEY};
        boolean world = WORLD_P.matcher(loc).find();
        String locNoRemote = loc.replaceAll("(?i)remote|uzaktan|\\(|\\)|-|,|/|only|\\s+", " ").trim();
        String locs = loc.replace('-', ' ');
        boolean locNamesPlace = LOC_BLOCK.matcher(locs).find() || US_STATE.matcher(locs).find();
        boolean unknownPlace = !LOC_FILL.matcher(loc).replaceAll("").isEmpty() && !LOC_TZ.matcher(loc).find();
        // 2) Açıklama
        if (TURKEY_P.matcher(desc).find() && desc.matches("(?s).*(turkey|türkiye|turkiye)[^.]{0,80}(eligible|welcome|open|hire|hiring|candidates|applicants|countries|based).*")) {
            return new int[]{TURKEY};
        }
        if (TITLE_PLACE.matcher(title).find()) return new int[]{BLOCKED, 1};
        if (DESC_BLOCK.matcher(desc).find()) return new int[]{BLOCKED};
        if (ANY_IN.matcher(locs).find()) return new int[]{BLOCKED};
        if (world) return new int[]{OK};
        if (locNamesPlace && !locNoRemote.isEmpty()) return new int[]{BLOCKED};
        if ((WORLD_DESC.matcher(desc).find() || WORLD_TITLE.matcher(title).find()) && !unknownPlace) return new int[]{OK};
        return new int[]{UNKNOWN};
    }

    static String note(String loc) {
        if (loc == null || loc.trim().isEmpty()) return "Başka ülkede ikamet/çalışma izni şartı var";
        return "Konum şartı: " + loc;
    }

    /** Gemini'ye gönderilecek, ikamet/konum şartı geçen cümleler (kota tasarrufu için sadece bunlar). */
    public static String snippet(String plain, int max) {
        if (plain == null || plain.isEmpty()) return "";
        Pattern kw = Pattern.compile("(?i)(reside|resident|residence|located|location|based in|based out|live in|living in"
                + "|authori[sz]|eligible to work|work permit|visa|citizen|time ?zone|overlap|countries|country|region"
                + "|worldwide|anywhere|hiring in|open to|candidates from|applicants from|latam|emea|europe|u\\.s\\.|united states"
                + "|turkey|türkiye)");
        StringBuilder b = new StringBuilder();
        for (String s : plain.split("(?<=[.!?])\\s+|\\n+")) {
            String t = s.trim();
            if (t.length() < 8 || !kw.matcher(t).find()) continue;
            if (t.length() > 300) t = t.substring(0, 300);
            if (b.length() + t.length() > max) break;
            if (b.length() > 0) b.append(" | ");
            b.append(t);
        }
        return b.toString();
    }

    /** Kart/detay için kısa etiket. */
    public static String label(int e, String note) {
        switch (e) {
            case TURKEY: return "🇹🇷 Türkiye'den başvurulabilir";
            case OK: return "🌍 Ülke şartı yok";
            case BLOCKED: return "⛔ " + (note == null || note.isEmpty() ? "Başka ülkede ikamet şartı" : note);
            case PENDING: return "⏳ Konum şartı kontrol ediliyor…";
            default: return "⚠ Konum şartı belirsiz – ilanı kontrol et";
        }
    }

    public static int color(int e) {
        switch (e) {
            case TURKEY:
            case OK: return Ui.GREEN;
            case BLOCKED: return Ui.RED;
            case PENDING: return Ui.MUTED;
            default: return Ui.AMBER;
        }
    }

    /** Gemini cevabı ("tr" / "ok" / "no" / "?") -> kod. "?" ise yerel sonuç kalır. */
    public static int fromGemini(String e, int local) {
        if (e == null) return local;
        switch (e.trim().toLowerCase(Locale.ROOT)) {
            case "tr": return TURKEY;
            case "ok": return OK;
            case "no": return BLOCKED;
            default: return local == PENDING ? UNKNOWN : local;
        }
    }

}
