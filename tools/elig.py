"""Uygulamadaki Elig.java'nın Python karşılığı (aynı kurallar)."""
import re, html
C = (r"(?:the )?(?:u\.s\.a?\.?|usa|us|united states?(?: of america)?|america|north america|canada|mexico"
     r"|latam|latin america|south america|central america|brazil|argentina|chile|colombia|peru|uruguay|costa rica"
     r"|uk|u\.k\.|united kingdom|great britain|britain|england|scotland|ireland|germany|france|spain|portugal|italy"
     r"|netherlands|belgium|switzerland|austria|poland|romania|czech(?: republic)?|hungary|greece|sweden|norway|denmark"
     r"|finland|india|pakistan|bangladesh|philippines|indonesia|vietnam|malaysia|singapore|japan|korea|china|taiwan"
     r"|australia|new zealand|apac|asia|africa|nigeria|kenya|south africa|egypt|israel|uae|dubai|saudi arabia"
     r"|european union|eu|eea"
     r"|estonia|latvia|lithuania|bulgaria|croatia|serbia|slovenia|slovakia|czechia|bosnia(?: and herzegovina)?|albania|north macedonia|macedonia|montenegro|kosovo|moldova|ukraine|belarus|russia|armenia|azerbaijan|kazakhstan|uzbekistan|cyprus|malta|luxembourg|iceland|liechtenstein|monaco|andorra|united arab emirates|qatar|bahrain|kuwait|oman|jordan|lebanon|morocco|tunisia|algeria|ghana|ethiopia|uganda|rwanda|tanzania|senegal|cameroon|thailand|sri lanka|nepal|cambodia|hong kong|ecuador|bolivia|paraguay|venezuela|guatemala|honduras|el salvador|nicaragua|panama|dominican republic|puerto rico|jamaica|europe|european|nordics?|dach|benelux|baltics?|anz|uki"
     r"|americas|amer|oceania|ksa|scandinavia|caribbean|quebec|afghanistan|angola|bahamas|barbados|belize|benin|bhutan|botswana|burkina faso|burundi|congo|cuba|eritrea|fiji|gabon|gambia|guyana|haiti|iraq|ivory coast|kyrgyzstan|laos|lesotho|liberia|libya|madagascar|malawi|maldives|mali|mauritania|mauritius|mongolia|mozambique|myanmar|namibia|niger|papua new guinea|sierra leone|somalia|sudan|suriname|tajikistan|togo|trinidad|turkmenistan|yemen|zambia|zimbabwe)")
E = r"(?![a-z])"
TURKEY = re.compile(r"\b(turkey|türkiye|turkiye|istanbul|ankara|izmir|turkish)\b")
WORLD = re.compile(r"(worldwide|anywhere|global(ly)?\b|work from anywhere|any country|no location restriction|location[- ]independent|all countries|international|\bemea\b)")
# Metindeki çıplak "global/international/worldwide" çoğu zaman şirketi anlatır ("global leader", "customers worldwide");
# konum boşken ilanı dünya geneli saymak için işe alım/çalışma yeri sözü gerekir ("work from anywhere", "we hire globally", "remote (global)").
WORLD_DESC = re.compile(r"\b(work|working|works|live|based|located|hire|hires|hiring|remote|remotely|candidates|applicants|open to|join us|location:?)\b[^.\n]{0,40}\b(anywhere|worldwide|globally|any country|all countries|around the world|across the globe)\b(?! distributed)(?! (in|within) ((the|your) )?(country|" + C + r"))|\banywhere in the world\b|\bany country\b|no location restriction|location[- ]independent|\b(remote|remotely)[^\w.]{0,3}(global|worldwide|international|emea)\b|\b(global|globally|worldwide|emea)[- ,(]{1,3}remote\b|\bfully remote and global\b|\b(based|located|reside|live|candidates|applicants|remote|location:?)( \w+){0,3} (in|within|across|from) (the )?emea\b")
WORLD_TITLE = re.compile(r"\b(emea|worldwide|anywhere)\b")
LOCB = re.compile(r"\b" + C + E)
# "Anywhere in India" dünya geneli değildir ("Anywhere in the World" öyledir)
ANY_IN = re.compile(r"\banywhere (in|within) " + C + E)
# Konum alanından bu kelimeler çıkınca geriye bir şey kalıyorsa tanımadığımız bir yer adıdır ("Zug", "CRI"):
# metindeki "global/international" sözü onu dünya geneli yapmaz. Saat dilimi yazanlar ("CET +/- 3 hours") yer adı sayılmaz.
LOC_FILL = re.compile(r"(?<![^\W\d_])(remote|uzaktan|evden|çalış[^\W\d_]*|home|office|homeoffice|based|work(ing)?|from|jobs?|only|fully|flexible|distributed|virtual|various|multiple|locations?|any|or|and|the|werken op afstand|télétravail|teletrabajo)(?![^\W\d_])|[\W\d_]+")
LOC_TZ = re.compile(r"\b(time ?zones?|cet|cest|gmt|utc|eet|hours)\b")
STATE = re.compile(r"\b(california|new york|texas|florida|washington|illinois|massachusetts|colorado|georgia|virginia|ny|ca|tx|fl|wa|nyc|san francisco|los angeles|seattle|boston|chicago|austin|toronto|vancouver|london|berlin|paris|madrid|lisbon|amsterdam|dublin|warsaw|bangalore|manila|sydney|santiago|são paulo|sao paulo|buenos aires|bogota|bogotá"
    r"|alabama|alaska|arizona|arkansas|connecticut|delaware|district of columbia|hawaii|idaho|indiana|iowa|kansas|kentucky|louisiana|maine|maryland|michigan|minnesota|mississippi|missouri|montana|nebraska|nevada|new hampshire|new jersey|new mexico|north carolina|north dakota|ohio|oklahoma|oregon|pennsylvania|rhode island|south carolina|south dakota|tennessee|utah|vermont|west virginia|wisconsin|wyoming|ontario|alberta|british columbia|manitoba|saskatchewan|nova scotia|new brunswick|montreal|montréal|ottawa|calgary|edmonton|atlanta|denver|dallas|houston|phoenix|philadelphia|minneapolis|detroit|san diego|sf bay area|bay area|hamburg|munich|münchen|frankfurt|cologne|köln|vienna|innsbruck|zurich|zürich|geneva|barcelona|milan|rome|brussels|stockholm|copenhagen|oslo|helsinki|prague|budapest|bucharest|sofia|athens|krakow|bengaluru|mumbai|delhi|hyderabad|pune|chennai|melbourne|brisbane|tokyo|beijing|shanghai|shenzhen|bangkok|jakarta|kuala lumpur|abu dhabi|riyadh|doha|cairo|lagos|nairobi|cape town|johannesburg|tel aviv)\b")
DESCB = re.compile(
    r"((must|should|need to|required to|have to)( currently)? (be )?(reside|resident|located|based|live|living|physically located)( in| within| out of)? " + C + E + ")"
    r"|((reside|resident|residing|located|based|living) (in|within) " + C + E + r"[^.]{0,40}(required|only|must))"
    r"|((legally )?(authori[sz]ed|eligible|permitted) to work (in|within|for) " + C + E + ")"
    r"|(\b" + C + r" (citizens?|residents?|work authori[sz]ation)( only)?\b[^.]{0,30}(required|only|must))"
    r"|(only (accepting|considering|hiring|open to)[^.]{0,30}(candidates|applicants|residents|people)? ?(from|in|located in|based in) " + C + E + ")"
    r"|(open (only )?to (candidates|applicants|residents)[^.]{0,20}(in|of|from) " + C + E + ")"
    r"|(\b" + C + r"[- ]based (candidates|applicants|only)\b)"
    r"|(this (role|position|job) is (only )?(open|available) (only )?(to|in|for)[^.]{0,30}" + C + E + ")")
# Başlıkta Türkiye geçiyorsa Türkiye ilanıdır; başlıkta başka ülke/bölge/eyalet geçiyorsa (ör. "AE - Spain", "(Texas)") o yere bağlıdır
TITLE_TR = re.compile(r"\b(turkey|türkiye|turkiye|istanbul|ankara|izmir)\b")
TITLE_PLACE = re.compile(r"(\s[-–|,/]\s*|\(|\[|,\s*|\s(?:in|for)\s)" + C + E + "|" + r"(\s[-–|,/]\s*|\(|\[|,\s*)" + STATE.pattern[2:])
TRPOS = re.compile(r"(?s).*(turkey|türkiye|turkiye)[^.]{0,80}(eligible|welcome|open|hire|hiring|candidates|applicants|countries|based).*")

def plain(h):
    if not h: return ""
    s = h
    if "&lt;" in s and "<p" not in s: s = html.unescape(s)
    s = re.sub(r"<br\s*/?>|</p>|</li>|</h\d>", "\n", s, flags=re.I)
    s = re.sub(r"<[^>]+>", " ", s)
    return html.unescape(s)

def classify(loc, desc_html, title=""):
    # "İzmir".lower() → "i" + ayrı nokta işareti; nokta atılmazsa "izmir" ile eşleşmez
    loc, desc, title = ((s or "").lower().replace("\u0307", "") for s in (loc, plain(desc_html), title))
    if TURKEY.search(loc) or TITLE_TR.search(title): return 2
    world = bool(WORLD.search(loc))
    lnr = re.sub(r"(?i)remote|uzaktan|\(|\)|-|,|/|only|\s+", " ", loc).strip()
    locs = loc.replace("-", " ")
    named = bool(LOCB.search(locs) or STATE.search(locs))
    unknown_place = bool(LOC_FILL.sub("", loc)) and not LOC_TZ.search(loc)
    if TURKEY.search(desc) and TRPOS.match(desc): return 2
    if TITLE_PLACE.search(title): return 3
    if DESCB.search(desc): return 3
    if ANY_IN.search(locs): return 3
    if world: return 1
    if named and lnr: return 3
    if (WORLD_DESC.search(desc) or WORLD_TITLE.search(title)) and not unknown_place: return 1
    return 0
