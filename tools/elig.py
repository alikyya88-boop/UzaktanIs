"""Uygulamadaki Elig.java'nın Python karşılığı (aynı kurallar)."""
import re, html
C = (r"(?:the )?(?:u\.s\.a?\.?|usa|us|united states(?: of america)?|america|north america|canada|mexico"
     r"|latam|latin america|south america|central america|brazil|argentina|chile|colombia|peru|uruguay|costa rica"
     r"|uk|u\.k\.|united kingdom|great britain|britain|england|scotland|ireland|germany|france|spain|portugal|italy"
     r"|netherlands|belgium|switzerland|austria|poland|romania|czech(?: republic)?|hungary|greece|sweden|norway|denmark"
     r"|finland|india|pakistan|bangladesh|philippines|indonesia|vietnam|malaysia|singapore|japan|korea|china|taiwan"
     r"|australia|new zealand|apac|asia|africa|nigeria|kenya|south africa|egypt|israel|uae|dubai|saudi arabia"
     r"|european union|eu|eea"
     r"|estonia|latvia|lithuania|bulgaria|croatia|serbia|slovenia|slovakia|czechia|bosnia(?: and herzegovina)?|albania|north macedonia|macedonia|montenegro|kosovo|moldova|ukraine|belarus|russia|armenia|azerbaijan|kazakhstan|uzbekistan|cyprus|malta|luxembourg|iceland|liechtenstein|monaco|andorra|united arab emirates|qatar|bahrain|kuwait|oman|jordan|lebanon|morocco|tunisia|algeria|ghana|ethiopia|uganda|rwanda|tanzania|senegal|cameroon|thailand|sri lanka|nepal|cambodia|hong kong|ecuador|bolivia|paraguay|venezuela|guatemala|honduras|el salvador|nicaragua|panama|dominican republic|puerto rico|jamaica|europe|european|nordics?|dach|benelux|baltics?|anz|uki)")
E = r"(?![a-z])"
TURKEY = re.compile(r"\b(turkey|türkiye|turkiye|istanbul|ankara|izmir|turkish)\b")
WORLD = re.compile(r"(worldwide|anywhere|global(ly)?\b|work from anywhere|any country|no location restriction|location[- ]independent|all countries|international|\bemea\b)")
LOCB = re.compile(r"\b" + C + E)
STATE = re.compile(r"\b(california|new york|texas|florida|washington|illinois|massachusetts|colorado|georgia|virginia|ny|ca|tx|fl|wa|nyc|san francisco|los angeles|seattle|boston|chicago|austin|toronto|vancouver|london|berlin|paris|madrid|lisbon|amsterdam|dublin|warsaw|bangalore|manila|sydney|santiago|são paulo|sao paulo|buenos aires|bogota|bogotá)\b")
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
    loc = (loc or "").lower(); desc = plain(desc_html).lower(); title = (title or "").lower()
    if TURKEY.search(loc) or TITLE_TR.search(title): return 2
    world = bool(WORLD.search(loc))
    lnr = re.sub(r"(?i)remote|uzaktan|\(|\)|-|,|/|only|\s+", " ", loc).strip()
    named = bool(LOCB.search(loc) or STATE.search(loc))
    if TURKEY.search(desc) and TRPOS.match(desc): return 2
    if TITLE_PLACE.search(title): return 3
    if DESCB.search(desc): return 3
    if world: return 1
    if named and lnr: return 3
    if WORLD.search(desc): return 1
    return 0
