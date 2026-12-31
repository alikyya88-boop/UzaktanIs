"""Bulut tarayıcı: her gün GitHub'da çalışır.
Bütün kaynakları + JSearch'ü (LinkedIn/Indeed/Glassdoor…) tarar, uygulamanın kurallarıyla süzer,
sonucu data dalına jobs.json + REPORT.md + report.json olarak yazar. Telefon sadece jobs.json'u indirir."""
import json, re, os, sys, time, hashlib, html, threading, urllib.request, urllib.parse, urllib.error, concurrent.futures as cf
import xml.etree.ElementTree as ET
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone
sys.path.insert(0, os.path.dirname(__file__))
from elig import classify, plain

OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
NOW = time.time()
CUT = NOW - 15 * 86400
INTERN = re.compile(r"(?i)\b(intern|interns|internship|internships|trainee|traineeship|apprentice|apprenticeship|working student|werkstudent|praktikum|praktikant|stagiaire|pasant[ií]a|becario|est[aá]gio|staj|stajyer|summer analyst|co-op)\b")
TRWORD = re.compile(r"(?i)turk|rkiye|istanbul|ankara|izmir")

def get(u, headers=None, timeout=40):
    h = {"User-Agent": UA, "Accept": "application/json, application/rss+xml, */*"}
    if headers: h.update(headers)
    with urllib.request.urlopen(urllib.request.Request(u, headers=h), timeout=timeout) as f:
        return f.read().decode("utf-8", "replace")

def iso(s):
    if not s: return 0
    s = str(s).strip().replace("Z", "+00:00")
    s = re.sub(r"(T\d\d:\d\d:\d\d)\.\d+", r"\1", s)
    try:
        if "T" not in s and " " in s and ":" in s: s = s.replace(" ", "T", 1)
        d = datetime.fromisoformat(s)
        if d.tzinfo is None: d = d.replace(tzinfo=timezone.utc)
        return d.timestamp()
    except Exception:
        return 0

def ep(v):
    try: v = float(v)
    except Exception: return 0
    return v / 1000 if v > 1e11 else v

def looks_remote(t):
    t = (t or "").lower()
    r = any(k in t for k in ["remote", "anywhere", "uzaktan", "work from home", "home based", "home-based", "homeoffice", "home office", "fully distributed", "evden çalış"])
    bad = any(k in t for k in ["hybrid", "hibrit", "on-site only", "onsite only", "no remote", "not remote"])
    return r and not bad

# Arama motorları (Jooble) aranan kelimeyi metnin herhangi bir yerinde bulunca ilanı getiriyor
# ("uzaktan erişim", "remote support"…). Bunlar için daha sıkı kontrol: başlıkta/konumda uzaktan geçmeli ya da metinde net ifade olmalı.
REMOTE_TITLE = re.compile(r"(?i)\b(remote|uzaktan|evden|home ?office|work from home|wfh|anywhere)\b")
REMOTE_STRONG = re.compile(r"(?i)(evden çalış|uzaktan çalış|tamamen uzaktan|%100 uzaktan|100% remote|fully remote|remote work|remote position"
                           r"|remote role|remote job|remote[- ]first|work from home|work remotely|home[- ]based|home office|çalışma modeli: uzaktan)")
# Uzaktan kelimesi geçse de işin kendisi uzaktan değil:
# ev işleri (bakıcı, dadı…): "home office çalışmaktayım" diyen ilanı veren kişidir, aranan kişi eve gelecektir
HOUSEHOLD = re.compile(r"(?i)\b(bakıcı\w*|oyun abla\w*|dadı(sı|lar|lık)?|ev yardımcı\w*|temizlikçi\w*|nanny|babysitter|housekeeper)\b")
# ilanı veren tek kişi kendinden söz ediyor ("çalışıyoruz" diyen şirketler elenmez)
OWNER_HOME = re.compile(r"(?i)\b(home ?office|evden|uzaktan)( olarak)? çalış(maktayım|ıyorum|an bir (anne|baba)yım)\b")
# açıkça "uzaktan değildir" diyenler ("uzaktan çalışma deneyimi şart değil" elenmez)
NOT_REMOTE = re.compile(r"(?i)\b(uzaktan|evden|remote|home ?office)( çalışma)?( bir)?( iş| ilan| pozisyon)?( imk[aâ]nı)? ?(değil|yoktur|mümkün değil|uygun değil|mevcut değil)"
                        r"|\bnot (a )?(fully )?remote\b(?!-)|\bno remote (work|option|position)s?\b(?! experience)|\bremote work(ing)? is not\b|\b(uzaktan|evden) çalışma\w* düşünm[üu]yor|\bremote: no\b")
# haftanın belli günleri ofis
OFFICE_DAYS = re.compile(r"(?i)\boffice\b[^.]{0,40}\b(\d|one|two|three|four) days?( per| a| each)? week|\b(\d|one|two|three|four) days?( per| a| each)? week[^.]{0,20}\b(in|at|from) (the|our) (\w+ )?office\b"
                         r"|haftada \d gün (ofis|uzaktan|evden|home ?office)|haftanın \d günü (ofis|uzaktan|evden|home ?office)"
                         r"|\d+ ?% of (their|your|the) (working )?time in[- ](the )?office|\b(on-?site|in[- ](the )?office|on site) on (mon|tues|wednes|thurs|fri)days?\b")
# yan hak ya da seçenek olarak geçen ifadeler; tek başına uzaktan iş olduğunu göstermez
PERK = re.compile(r"(?i)(home office|remote work(ing)?|work from home) (allowance|stipend|budget|support|setup|equipment|opportunit(y|ies)|desteği|yardımı)"
                  r"|(opportunity|flexibility|option|possibility) to work remotely|unless approved for [^.]{0,20}remote work|uzaktan çalışma (kiti|desteği|ekipmanı)"
                  r"|\bat [\w ]{1,30} or (from )?home office|möglichkeit zum mobilen arbeiten[^.]{0,30}home office")
# "uzaktan destek", "uzaktan izleme", "remote support": işin konusu, çalışma şekli değil
REMOTE_TASK = re.compile(r"(?i)\buzaktan (destek|denetim\w*|eğitim\w*|iletişim\w*|izleme\w*|erişim\w*|bağlantı\w*|müdahale\w*|yardım|kontrol|kumanda)\b"
                         r"|\bremote (support|monitoring|access|control|assistance|sensing|desktop|diagnostics?|troubleshooting)\b")
# yarı ofis/saha, yarı uzaktan
MIXED = re.compile(r"(?i)\b(remote|uzaktan)( çalışma)? ?(\+|ve|/) ?(saha|ofis)\b|\b(saha|ofis) ?(\+|ve|/) ?(remote|uzaktan)\b"
                   r"|\b(cumartesi|cuma|pazartesi|salı|çarşamba|perşembe)(leri|ları)?:? (günü )?(uzaktan|remote|home ?office)\b|\b(tasks|work|working) both on-?site and remotely\b")
REMOTE_ANY = re.compile(r"(?i)remote|anywhere|uzaktan|evden|home[- ]?(office|based)|work from home|wfh|mobil(es|em)? arbeiten")
def flat(s): return " ".join((s or "").split())
def only_remote_task(title, text):
    """Uzaktan kelimesi yalnızca iş konusu olarak mı geçiyor? (hiç geçmiyorsa False: kaynağın kendi bilgisi geçerli)"""
    t = flat(f"{title or ''} {text or ''}")
    return bool(REMOTE_TASK.search(t)) and not REMOTE_ANY.search(REMOTE_TASK.sub(" ", t))
def not_remote(title, text):
    if only_remote_task(title, text): return True
    if HOUSEHOLD.search(title or "") and not re.search(r"(?i)\b(remote|uzaktan)\b", title): return True
    return any(p.search(flat(text)) for p in (OWNER_HOME, NOT_REMOTE, MIXED))
def strict_remote(title, loc, text):
    t = f"{title} {loc}"
    # Jooble aranan kelimeyi <b> içine alıyor, "remote  position" gibi çift boşluk kalıyor; birleştirilmezse gerçek uzaktan ilan kaçıyor
    text = flat(text)
    if re.search(r"(?i)hybrid|hibri[td]|on-?site|ofisten|yerinde çalış", t) or not_remote(title, text): return False
    if re.search(r"(?i)\bhybrid\b|hibrit", text): return False
    if REMOTE_TITLE.search(t): return True
    return bool(REMOTE_STRONG.search(PERK.sub(" ", text))) and not OFFICE_DAYS.search(text)

def sal(mn, mx, cur="", per=""):
    try: mn = float(mn or 0); mx = float(mx or 0)
    except Exception: return ""
    if mn <= 0 and mx <= 0: return ""
    s = f"{int(mn):,}" if mn > 0 else ""
    if mx > 0 and mx != mn: s += ("–" if s else "") + f"{int(mx):,}"
    return (s + (" " + cur if cur else "") + (f" ({per})" if per else "")).strip()

import unicodedata
_TRMAP = str.maketrans("çğıöşüÇĞİIÖŞÜâîû", "cgiosucgiiosuaiu")
def norm(s):
    # Türkçe harf/büyük-küçük farkı tekrar oluşturmasın: "DOĞA İNSAN" = "Doğa İnsan" = "doga insan"
    s = (s or "").translate(_TRMAP)
    s = "".join(ch for ch in unicodedata.normalize("NFKD", s) if not unicodedata.combining(ch))
    return re.sub(r"[^\w]", "", s.lower())
# Şirket adı: "Cerby, Inc." = "Cerby" (aynı ilan farklı sitelerde farklı yazılabiliyor)
CO_SUFFIX = re.compile(r"\b(inc|llc|ltd|limited|gmbh|corp|corporation|co|plc|s\.?a|b\.?v|ag|oy|ab|srl|pty|a\.?ş|holdings?"
                       r"|şti|sti|tic|san|ve)\b\.?")
def normc(s):
    s = (s or "").translate(_TRMAP).lower()
    return norm(CO_SUFFIX.sub(" ", s))[:40] or norm(s)

def line(s):
    # Bazı siteler başlığı "Privacy &amp; Security" diye kaçışlı veriyor; ekranda ve tekrar ayıklamada düzgün olsun
    return html.unescape(s or "").strip()

def J(src, jid, title, company, loc, jt, salary, url, desc, ts, apply="", trhint=False):
    return {"s": src, "id": str(jid or url), "t": line(title), "c": line(company),
            "l": line(loc), "jt": (jt or "").strip(), "sal": salary or "", "u": url or "",
            "au": apply or "", "d": desc or "", "ts": int(ts * 1000), "tr": trhint}

# ---------------- kaynaklar ----------------
def remotive():
    a = json.loads(get("https://remotive.com/api/remote-jobs"))["jobs"]
    return [J("remotive", x["id"], x["title"], x["company_name"], x.get("candidate_required_location"), (x.get("job_type") or "").replace("_", " "),
              x.get("salary"), x["url"], x.get("description"), iso(x.get("publication_date"))) for x in a if iso(x.get("publication_date")) >= CUT]
def remoteok():
    a = json.loads(get("https://remoteok.com/api"))
    return [J("remoteok", x["id"], x.get("position"), x.get("company"), x.get("location"), "", sal(x.get("salary_min"), x.get("salary_max"), "USD", "yıllık"),
              x.get("url"), x.get("description"), ep(x.get("epoch")), x.get("apply_url", "")) for x in a if isinstance(x, dict) and "position" in x and ep(x.get("epoch")) >= CUT]
def jobicy():
    out, cur = [], None
    for _ in range(40):
        u = "https://jobicy.com/api/v2/remote-jobs?count=100" + (f"&cursor={urllib.parse.quote(cur)}" if cur else "")
        o = json.loads(get(u)); a = o.get("jobs") or []
        if not a: break
        old = min(iso(x.get("pubDate")) for x in a)
        out += [J("jobicy", x["id"], x.get("jobTitle"), x.get("companyName"), x.get("jobGeo"), ", ".join(x.get("jobType") or []),
                  sal(x.get("salaryMin"), x.get("salaryMax"), x.get("salaryCurrency"), x.get("salaryPeriod")), x.get("url"), x.get("jobDescription"),
                  iso(x.get("pubDate"))) for x in a if iso(x.get("pubDate")) >= CUT]
        cur = o.get("nextCursor")
        if not cur or not o.get("hasMore") or old < CUT: break
    return out
# Üç Himalayas taraması aynı anda çalışıyor; birlikte hızlı gidince site 429 verip taramayı yarıda kesiyor.
# Hepsi aynı sıradan geçer: toplamda saniyede en fazla bir istek.
_HIM_LOCK, _him_next = threading.Lock(), 0.0
def himalayas_get(u):
    global _him_next
    with _HIM_LOCK:
        wait = _him_next - time.time()
        if wait > 0: time.sleep(wait)
        _him_next = time.time() + 1.0
    return get(u)
def himalayas():
    out, cur, prev = [], None, None
    for _ in range(150):
        u = "https://himalayas.app/jobs/api?limit=20" + (f"&cursor={urllib.parse.quote(str(cur))}" if cur else "")
        o = None
        for att in range(5):
            try: o = json.loads(himalayas_get(u)); break
            except Exception as e:
                if "429" in str(e) and att < 4: time.sleep(15 * (att + 1)); continue
                if out: print(f"Himalayas yarıda kesildi ({len(out)} ilan): {e} {u[:90]}"); return out
                raise
        a = o.get("jobs") or []
        if not a or a[0].get("guid") == prev: break
        prev = a[0].get("guid")
        old = min(ep(x.get("pubDate")) for x in a)
        for x in a:
            ts = ep(x.get("pubDate"))
            if ts < CUT: continue
            loc = ", ".join(x.get("locationRestrictions") or []) or "Worldwide"
            out.append(J("himalayas", x.get("guid"), x.get("title"), x.get("companyName"), loc, x.get("employmentType"),
                         sal(x.get("minSalary"), x.get("maxSalary"), x.get("currency"), x.get("salaryPeriod")), x.get("guid"), x.get("description"), ts,
                         x.get("applicationLink", "")))
        cur = o.get("nextCursor")
        if not cur or old < CUT: break
    return out
def himalayas_tr():
    """Doğrudan Türkiye'ye açık ilanlar (dünya geneli hariç)."""
    return himalayas_search("country=TR&exclude_worldwide=true", "Türkiye", True)
def himalayas_world():
    """Dünya geneli ilanlar: genel liste 3000 ilanda kesildiği için 15 günün tamamını göremiyor."""
    return himalayas_search("worldwide=true", "Worldwide", False)
def himalayas_search(params, default_loc, trhint):
    """Himalayas arama API'si (himalayas.app/api): son 15 günün ilanları."""
    out, seen, repeat = [], set(), 0
    for page in range(1, 151):
        u = f"https://himalayas.app/jobs/api/search?{params}&sort=recent&page={page}"
        o = None
        for att in range(5):
            try: o = json.loads(himalayas_get(u)); break
            except Exception as e:
                if "429" in str(e) and att < 4: time.sleep(15 * (att + 1)); continue
                if out: print(f"Himalayas yarıda kesildi ({len(out)} ilan): {e} {u[:90]}"); return out
                raise
        a = o.get("jobs") or []
        if not a: break
        before = len(seen)
        for x in a:
            g = x.get("guid")
            if not g or g in seen: continue
            seen.add(g)
            ts = ep(x.get("pubDate"))
            if ts < CUT: continue
            loc = ", ".join(x.get("locationRestrictions") or []) or default_loc
            out.append(J("himalayas", g, x.get("title"), x.get("companyName"), loc, x.get("employmentType"),
                         sal(x.get("minSalary"), x.get("maxSalary"), x.get("currency"), x.get("salaryPeriod")), g, x.get("description"), ts,
                         x.get("applicationLink", ""), trhint=trhint))
        # Sonuçlar tam tarih sıralı değil: arada sayfalarca eski ilan geliyor. Orada durmak listenin üçte ikisini kaybettiriyordu;
        # yalnızca sayfa boşsa ya da hep aynı ilanlar dönüyorsa dur.
        repeat = repeat + 1 if len(seen) == before else 0
        if repeat >= 3: break
    print(f"Himalayas {params}: {page} sayfa, {len(seen)} farklı kayıt, {len(out)} ilan")
    return out

def remotejobs_org():
    """RemoteJobs.org: Türkiye'den başvurulabilen ilanlar (dünya geneli dahil). Ücretsiz, anahtarsız; saatte en fazla 200 istek.
    Şartı: uygulamada siteye görünür bağlantı (DetailActivity) ve başvuru bağlantısının değiştirilmemesi."""
    out, off = [], 0
    for _ in range(40):
        o = json.loads(get(f"https://remotejobs.org/api/v1/jobs?country=TR&sort=recent&limit=50&offset={off}"))
        a = o.get("data") or []
        if not a: break
        for x in a:
            ts = iso(x.get("posted_at"))
            if ts < CUT: continue
            n = x.get("location_normalization") or {}
            allowed = [str(k).upper() for k in n.get("allowed_countries") or []]
            loc, tr = x.get("location") or "", "TR" in allowed
            if tr and not TRWORD.search(loc): loc = "Türkiye" + (f" ve {len(allowed) - 1} ülke daha" if len(allowed) > 1 else "")
            elif n.get("scope") == "worldwide" and not loc.strip(" -").lower().startswith(("anywhere", "worldwide", "global")): loc = "Worldwide"
            # Bu etiketi ABD'ye özel ilanlara da koyuyor (Dropbox, Okta…): dünya geneli sayılması için metinde de yazmalı
            if loc.strip().lower() == "anywhere in the world": loc = ""
            out.append(J("RemoteJobs.org", x.get("id"), x.get("title"), (x.get("company") or {}).get("name"), loc, x.get("type"),
                         x.get("salary_text") or sal(x.get("salary_min"), x.get("salary_max"), x.get("salary_currency") or "", x.get("salary_period") or ""),
                         x.get("url"), x.get("description"), ts, x.get("apply_url") or "", trhint=tr))
        if iso(a[-1].get("posted_at")) < CUT or not (o.get("pagination") or {}).get("has_more"): break
        off += len(a); time.sleep(0.5)
    return out
def arbeitnow():
    out = []
    for p in range(1, 9):
        a = json.loads(get(f"https://www.arbeitnow.com/api/job-board-api?page={p}")).get("data") or []
        if not a: break
        old = min(ep(x.get("created_at")) for x in a)
        out += [J("arbeitnow", x["slug"], x["title"], x.get("company_name"), x.get("location"), ", ".join(x.get("job_types") or []), "", x["url"],
                  x.get("description"), ep(x.get("created_at"))) for x in a if ep(x.get("created_at")) >= CUT and x.get("remote")]
        if old < CUT: break
    return out
def wn():
    a = json.loads(get("https://www.workingnomads.com/api/exposed_jobs/"))
    return [J("wn", x["url"], x["title"], x.get("company_name"), x.get("location"), x.get("category_name"), "", x["url"], x.get("description"),
              iso(x.get("pub_date"))) for x in a if iso(x.get("pub_date")) >= CUT]
def hn():
    hits = json.loads(get("https://hn.algolia.com/api/v1/search_by_date?tags=story,author_whoishiring&hitsPerPage=6"))["hits"]
    out, th = [], 0
    for h in hits:
        if "who is hiring" not in h["title"].lower() or th >= 2: continue
        th += 1
        it = json.loads(get("https://hn.algolia.com/api/v1/items/" + h["objectID"]))
        for c in it.get("children") or []:
            txt = c.get("text") or ""; ts = iso(c.get("created_at"))
            if ts < CUT or not txt: continue
            first = plain(txt.split("<p>")[0]).replace("\n", " ").strip()
            if looks_remote(first):
                out.append(J("hn", c["id"], first[:160], first.split("|")[0][:60], "Remote", "", "", f"https://news.ycombinator.com/item?id={c['id']}", txt, ts))
    return out
def rss(name, url, remote_only):
    txt = get(url)
    try:
        root = ET.fromstring(txt.encode("utf-8"))
    except ET.ParseError:
        # Bazı siteler bozuk XML veriyor (kaçışsız & veya kontrol karakteri): temizleyip bir kez daha dene
        txt = re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", txt)
        txt = re.sub(r"&(?!(?:#\d+|#x[0-9a-fA-F]+|[A-Za-z][A-Za-z0-9]*);)", "&amp;", txt)
        root = ET.fromstring(txt.encode("utf-8"))
    out = []
    for el in root.iter():
        if el.tag.split("}")[-1] not in ("item", "entry"): continue
        f = {}
        for c in el:
            k = c.tag.split("}")[-1]
            if k not in f or not f[k]: f[k] = c.text or c.get("href") or ""
        d = f.get("pubDate") or f.get("published") or f.get("updated") or f.get("date") or ""
        try: ts = parsedate_to_datetime(d).timestamp()
        except Exception: ts = iso(d)
        if ts < CUT: continue
        title = f.get("title", ""); comp = f.get("company", "")
        if not comp and ": " in title[:60]: comp, title = title.split(": ", 1)
        elif not comp and " at " in title:
            # "API Engineer at Supabase": şirket ayrılmazsa aynı ilanın diğer sitedeki kopyasıyla eşleşmez (Sources.java ile aynı)
            title, comp = title.rsplit(" at ", 1)
        loc = f.get("region") or f.get("location") or f.get("country") or ""
        # Bu site yalnızca yer şartı olmayan ilanları topluyor ama konum alanı boş geliyor
        if not loc and name == "Real Work From Anywhere": loc = "Anywhere"
        desc = f.get("encoded") or f.get("description") or f.get("content") or f.get("summary") or ""
        if not remote_only and not looks_remote(" ".join([title, loc, f.get("category", "")])) and not any(
                k in desc[:3000].lower() for k in ["fully remote", "100% remote", "remote position", "this is a remote", "remote-first"]):
            continue
        link = f.get("link") or f.get("guid") or ""
        out.append(J(name, f.get("guid") or f.get("id") or link, title, comp, loc, f.get("type", ""), "", link, desc, ts))
    return out
def greenhouse(s):
    a = json.loads(get(f"https://boards-api.greenhouse.io/v1/boards/{s}/jobs?content=true")).get("jobs") or []
    out = []
    for x in a:
        ts = iso(x.get("first_published")) or iso(x.get("updated_at"))
        loc = (x.get("location") or {}).get("name") or ""
        if ts >= CUT and looks_remote(loc + " " + x["title"]):
            out.append(J("greenhouse", f"{s}/{x['id']}", x["title"], x.get("company_name") or s, loc, "", "", x.get("absolute_url"), x.get("content"), ts, x.get("absolute_url")))
    return out
def lever(s):
    a = json.loads(get(f"https://api.lever.co/v0/postings/{s}?mode=json"))
    out = []
    for x in a:
        ts = ep(x.get("createdAt"))
        if ts < CUT: continue
        wt = (x.get("workplaceType") or "").lower(); cat = x.get("categories") or {}; loc = cat.get("location") or ""
        if wt == "remote" or (wt not in ("hybrid", "onsite") and looks_remote(loc)):
            desc = (x.get("description") or "") + "".join(f"<p><b>{l.get('text','')}</b></p><ul>{l.get('content','')}</ul>" for l in x.get("lists") or []) + (x.get("additional") or "")
            out.append(J("lever", f"{s}/{x['id']}", x.get("text"), s.replace("-", " ").title(), loc or "Remote", cat.get("commitment"), "",
                         x.get("hostedUrl"), desc, ts, x.get("applyUrl", "")))
    return out
def ashby(s):
    a = json.loads(get(f"https://api.ashbyhq.com/posting-api/job-board/{s}?includeCompensation=true")).get("jobs") or []
    out = []
    for x in a:
        ts = iso(x.get("publishedAt"))
        if ts < CUT or x.get("isListed") is False: continue
        wt = (x.get("workplaceType") or "").lower()
        if wt == "remote" or (x.get("isRemote") and wt != "hybrid"):
            out.append(J("ashby", f"{s}/{x['id']}", x.get("title"), s.replace("-", " ").replace(".com", "").title(), x.get("location"),
                         x.get("employmentType"), (x.get("compensation") or {}).get("compensationTierSummary", ""), x.get("jobUrl"),
                         x.get("descriptionHtml"), ts, x.get("applyUrl", "")))
    return out

# ---------------- Ek kariyer sistemleri (resmî, herkese açık ilan API'leri) ----------------
TR_COUNTRY = re.compile(r"(?i)^(tr|tur|turkey|türkiye|turkiye)$")

def workable(s):
    o = json.loads(get(f"https://apply.workable.com/api/v1/widget/accounts/{s}"))
    out = []
    for x in o.get("jobs") or []:
        ts = iso(x.get("published_on") or x.get("created_at"))
        if ts and ts < CUT: continue
        ts = ts or NOW
        loc = ", ".join(filter(None, [x.get("city"), x.get("state"), x.get("country")]))
        remote = bool(x.get("telecommuting")) or looks_remote(loc + " " + (x.get("title") or "") + " " + (x.get("workplace") or ""))
        if not remote: continue
        tr = bool(TR_COUNTRY.match((x.get("country") or "").strip())) or bool(TRWORD.search(loc))
        out.append(J("workable", f"{s}/{x.get('shortcode')}", x.get("title"), o.get("name") or s, loc or "Remote", x.get("employment_type"), "",
                     x.get("url") or x.get("shortlink"), x.get("description") or "", ts, x.get("application_url", ""), trhint=tr))
    return out

def smartrecruiters(s):
    o = json.loads(get(f"https://api.smartrecruiters.com/v1/companies/{s}/postings?limit=100"))
    out = []
    for x in o.get("content") or []:
        ts = iso(x.get("releasedDate"))
        if ts < CUT: continue
        L = x.get("location") or {}
        loc = L.get("fullLocation") or ", ".join(filter(None, [L.get("city"), L.get("country")]))
        if not (L.get("remote") or looks_remote(loc + " " + (x.get("name") or ""))): continue
        tr = bool(TR_COUNTRY.match((L.get("country") or "").strip())) or bool(TRWORD.search(loc))
        url = f"https://jobs.smartrecruiters.com/{s}/{x.get('id')}"
        out.append(J("smartrecruiters", f"{s}/{x.get('id')}", x.get("name"), (x.get("company") or {}).get("name") or s, loc,
                     (x.get("typeOfEmployment") or {}).get("label", ""), "", url, "", ts, url, trhint=tr))
    return out

def recruitee(s):
    o = json.loads(get(f"https://{s}.recruitee.com/api/offers/"))
    out = []
    for x in o.get("offers") or []:
        ts = iso(x.get("published_at") or x.get("created_at"))
        if ts < CUT: continue
        loc = x.get("location") or ", ".join(filter(None, [x.get("city"), x.get("country")]))
        if not (x.get("remote") or looks_remote(loc + " " + (x.get("title") or ""))): continue
        tr = bool(TR_COUNTRY.match((x.get("country_code") or "").strip())) or bool(TRWORD.search(loc + " " + (x.get("country") or "")))
        out.append(J("recruitee", f"{s}/{x.get('id')}", x.get("title"), x.get("company_name") or s, loc, x.get("employment_type_code"), "",
                     x.get("careers_url"), (x.get("description") or "") + (x.get("requirements") or ""), ts, x.get("careers_apply_url", ""), trhint=tr))
    return out

# ---------------- Jooble (resmî, ücretsiz ilan servisi; Türkiye dahil) ----------------
# Anahtar GitHub gizli ayarlarında: JOOBLE_KEY. Yoksa bu kaynak atlanır.
# Careerjet 24.12.2026'da kaldırıldı: sadece kayıtlı IP adreslerini kabul ediyor, GitHub'ın adresi her taramada değişiyor.
TR_LOC = re.compile(r"(?i)türkiye|turkey|turkiye|istanbul|i̇stanbul|ankara|izmir|i̇zmir|bursa|antalya|kocaeli|adana|konya|eskişehir|gaziantep|mersin|kayseri")

def jooble():
    key = os.environ.get("JOOBLE_KEY", "").strip()
    if not key: raise RuntimeError("SKIP: JOOBLE_KEY gizli ayarı yok")
    bases = ["https://tr.jooble.org/api/", "https://jooble.org/api/"]
    out, seen, base = [], set(), None
    for kw in ["uzaktan", "remote", "evden çalışma", "home office"]:
        for page in range(1, 4):
            body = json.dumps({"keywords": kw, "location": "Türkiye", "page": page, "ResultOnPage": 50}).encode()
            o, err = None, None
            for b in ([base] if base else bases):
                try:
                    req = urllib.request.Request(b + key, data=body, headers={"Content-Type": "application/json", "User-Agent": UA})
                    with urllib.request.urlopen(req, timeout=40) as f: o = json.loads(f.read().decode("utf-8", "replace"))
                    base = b; break
                except Exception as e: err = e
            if o is None: raise err
            a = o.get("jobs") or []
            fresh = 0
            for x in a:
                jid = str(x.get("id") or x.get("link"))
                if jid in seen: continue
                seen.add(jid)
                ts = iso(x.get("updated"))
                if ts and ts < CUT: continue
                fresh += 1
                if not strict_remote(plain(x.get("title")), x.get("location") or "", plain(x.get("snippet"))): continue
                loc = x.get("location") or "Türkiye"
                out.append(J("Jooble", jid, " ".join(plain(x.get("title")).split()), x.get("company"), loc, x.get("type"), x.get("salary") or "",
                             x.get("link"), x.get("snippet") or "", ts or NOW, x.get("link", ""), trhint=bool(TR_LOC.search(loc))))
            if len(a) < 50 or fresh == 0: break
    return out

ATS = {"greenhouse": greenhouse, "lever": lever, "ashby": ashby, "workable": workable,
       "smartrecruiters": smartrecruiters, "recruitee": recruitee}

def slug_variants(name):
    n = (name or "").lower()
    n = re.sub(r"\b(inc|llc|ltd|gmbh|bv|b\.v|sa|s\.a|corp|corporation|co|limited|a\.ş|aş|teknoloji|technologies|technology|labs|group|holding)\b\.?", "", n)
    words = re.findall(r"[a-z0-9çğıöşü]+", n)
    tr = str.maketrans("çğıöşü", "cgiosu")
    words = [w.translate(tr) for w in words]
    if not words: return []
    v = ["".join(words), "-".join(words)]
    return list(dict.fromkeys(x for x in v if len(x) >= 3))

def board_size(kind, slug):
    """Sayfadaki toplam ilan sayısı (keşifte 'var mı' kontrolü; boş sayfa = yok)."""
    if kind == "greenhouse": return len(json.loads(get(f"https://boards-api.greenhouse.io/v1/boards/{slug}/jobs")).get("jobs") or [])
    if kind == "lever": return len(json.loads(get(f"https://api.lever.co/v0/postings/{slug}?mode=json&limit=5")))
    if kind == "ashby": return len(json.loads(get(f"https://api.ashbyhq.com/posting-api/job-board/{slug}")).get("jobs") or [])
    if kind == "workable": return len(json.loads(get(f"https://apply.workable.com/api/v1/widget/accounts/{slug}")).get("jobs") or [])
    if kind == "smartrecruiters":
        o = json.loads(get(f"https://api.smartrecruiters.com/v1/companies/{slug}/postings?limit=1"))
        return int(o.get("totalFound") or len(o.get("content") or []))
    if kind == "recruitee": return len(json.loads(get(f"https://{slug}.recruitee.com/api/offers/")).get("offers") or [])
    return 0

def discover(companies, state, known):
    """Türkiye ilanı olan şirketlerin kendi kariyer sistemlerini bulur (haftada bir yeniden dener)."""
    if state.get("ats_v") != 2:  # eski (hatalı) keşif sonuçlarını sıfırla
        state["ats"], state["ats_miss"], state["ats_v"] = {}, {}, 2
    disc = state.setdefault("ats", {})
    miss = state.setdefault("ats_miss", {})
    week = NOW - 7 * 86400
    probes = []
    for comp in companies:
        if comp in disc or miss.get(comp, 0) > week: continue
        for slug in slug_variants(comp):
            for kind in ATS:
                if (kind, slug) in known: continue
                probes.append((comp, kind, slug))
    found = {}
    def probe(t):
        comp, kind, slug = t
        try:
            return t if board_size(kind, slug) > 0 else None
        except Exception:
            return None
    with cf.ThreadPoolExecutor(24) as ex:
        for r in ex.map(probe, probes):
            if r: found.setdefault(r[0], []).append([r[1], r[2]])
    for comp in companies:
        if comp in disc: continue
        if comp in found: disc[comp] = found[comp]
        else: miss[comp] = NOW
    return len(probes), sum(len(v) for v in found.values())

# ---------------- JSearch (LinkedIn, Indeed, Glassdoor, Kariyer.net… Google for Jobs üzerinden) ----------------
# Akıllı kullanım: daha önce görülen ilanlar hatırlanır; bir aramada yeni ilan çıktıkça sonraki sayfaya geçilir,
# yeni çıkmayınca bırakılır. Böylece günlük sınırlı hak sadece YENİ ilanlara harcanır. Bulunan ilanlar 15 gün saklanır.
JS_QUERIES = [["uzaktan", "tr", "tr"], ["remote", "tr", ""], ["remote via linkedin", "tr", ""],
              ["remote via glassdoor", "tr", ""], ["remote via indeed", "tr", ""], ["evden çalışma", "tr", "tr"], ["work from home", "tr", ""]]
JS_DAILY, JS_MONTHLY = 6, 190

def _keep_recent(store):
    for k in [k for k, v in store.items() if v.get("ts", 0) / 1000 < CUT]:
        del store[k]

def _smart_pages(fetch_page, queries, budget, seen, add, per_query_max=99):
    """Her arama için sayfa sayfa ilerler; bir sayfadaki ilanların en az %30'u yeniyse devam eder."""
    used, per_q = 0, {}
    for q in queries:
        token, n_new, pages = None, 0, 0
        while used < budget and pages < per_query_max:
            pages += 1
            items, token = fetch_page(q, token)
            used += 1
            fresh = 0
            for jid, job in items:
                if jid in seen: continue
                seen[jid] = int(NOW)
                fresh += 1
                if job: add(jid, job); n_new += 1
            if not items or not token or fresh < max(3, len(items) * 0.3): break
        per_q[q[0]] = n_new
        if used >= budget: break
    return used, per_q

def js_remote(title, text):
    return not re.search(r"(?i)hybrid|hibri[td]", f"{title or ''} {text or ''}") and not not_remote(title, text)

def jsearch(state, stats):
    key = os.environ.get("JSEARCH_KEY", "").strip()
    js = state.setdefault("jsearch", {})
    store = js.setdefault("jobs", {})
    _keep_recent(store)
    # Kurallar sonradan sıkılaşınca saklanan eski ilanlar da yeni kurala uysun
    for k in [k for k, v in store.items() if not js_remote(v["t"], plain(v["d"]))]: del store[k]
    seen = js.setdefault("seen", {})
    for k in [k for k, t in seen.items() if t < NOW - 40 * 86400]: del seen[k]
    if not key:
        stats["JSearch"] = {"err": "JSEARCH_KEY GitHub gizli ayarı yok"}; return list(store.values())
    month = datetime.now(timezone.utc).strftime("%Y-%m"); today = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    if js.get("month") != month: js.update({"month": month, "used": 0})
    if month == "2026-12" and not js.get("adj"):  # bu ay telefondan ve denetimlerden harcanan ~45 istek
        js["used"] += 45; js["adj"] = True
    if js.get("last_day") == today:
        stats["JSearch"] = {"skip": "bugün çalıştı (günde 1 kez)", "saklanan": len(store), "used_this_month": js["used"]}
        return list(store.values())
    rng = "3days" if js.get("first_done") else "month"
    budget = max(0, min(JS_DAILY, JS_MONTHLY - js["used"]))
    pubs = {}

    def fetch_page(q, token):
        query, country, lang = q
        params = {"query": query, "date_posted": rng}
        if country: params["country"] = country
        if lang: params["language"] = lang
        if token: params["cursor"] = token
        u = "https://api.openwebninja.com/jsearch/search-v2?" + urllib.parse.urlencode(params)
        try:
            body = json.loads(get(u, {"x-api-key": key}, timeout=60))
        except Exception as e:
            print("JSearch hata", query, e); return [], None
        data = body.get("data") or {}
        jobs = (data.get("jobs") if isinstance(data, dict) else data) or []
        out = []
        for x in jobs:
            jid = x.get("job_id")
            if not jid: continue
            ts = ep(x.get("job_posted_at_timestamp")) or iso(x.get("job_posted_at_datetime_utc")) or NOW
            desc_txt = x.get("job_description") or ""
            blob = f"{x.get('job_title','')} {x.get('work_arrangement','')} {desc_txt}"
            ok = ts >= CUT and (x.get("job_is_remote") or looks_remote(blob)) and js_remote(f"{x.get('job_title') or ''} {x.get('work_arrangement') or ''}", desc_txt)
            job = None
            if ok:
                pub = x.get("job_publisher") or "JSearch"
                pubs[pub] = pubs.get(pub, 0) + 1
                loc = x.get("job_location") or ", ".join(filter(None, [x.get("job_city"), x.get("job_country")]))
                desc = desc_txt.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>")
                s_ = x.get("job_salary_string") or sal(x.get("job_min_salary"), x.get("job_max_salary"), "", x.get("job_salary_period") or "")
                job = J(pub, "jsearch:" + jid, x.get("job_title"), x.get("employer_name"), loc, x.get("job_employment_type"), s_,
                        x.get("job_google_link") or x.get("job_apply_link"), desc, ts, x.get("job_apply_link", ""),
                        trhint=((x.get("job_country") or "").lower() == "tr" or bool(TRWORD.search(loc or ""))))
            out.append(("jsearch:" + jid, job))
        return out, (data.get("cursor") if isinstance(data, dict) else None)

    def add(jid, job): store[jid] = job
    # Arama sırası her gün döner (Glassdoor dahil her arama birkaç günde bir ilk sıraya gelir);
    # bir arama en fazla 3 sayfa alır, böylece her gün en az 2 farklı arama çalışır.
    k = datetime.now(timezone.utc).toordinal() % len(JS_QUERIES)
    order = JS_QUERIES[k:] + JS_QUERIES[:k]
    used, per_q = _smart_pages(fetch_page, order, budget, seen, add, per_query_max=3)
    js["used"] += used
    js.update({"last_day": today, "first_done": True})
    js.pop("cache", None)
    stats["JSearch"] = {"queries_new": per_q, "publishers_today": pubs, "range": rng, "used_today": used,
                        "used_this_month": js["used"], "saklanan_15gun": len(store)}
    return list(store.values())

# ---------------- SerpApi (Google Jobs; ücretsiz ayda 250 arama) ----------------
# Google Jobs Türkiye'de (gl=tr) desteklenmiyor → uluslararası aramada Türkiye geçen sorgular
SERP_QUERIES = [["remote jobs Turkey"], ["remote Türkiye"], ["work from home Istanbul"], ["remote jobs Istanbul"],
                ["uzaktan iş ilanı"], ["remote Turkey linkedin"], ["remote Turkey indeed"]]
SERP_DAILY, SERP_MONTHLY = 8, 240
TR_CITY = re.compile(r"(?i)türkiye|turkey|istanbul|i̇stanbul|ankara|izmir|i̇zmir|bursa|antalya|kocaeli|adana|konya|gaziantep|mersin|kayseri|eskişehir|samsun|denizli|sakarya|tekirdağ|muğla|trabzon|manisa|balıkesir|aydın|hatay")

def _ago(txt):
    t = (txt or "").lower()
    m = re.search(r"(\d+)\s*(minute|dakika|hour|saat|day|gün|week|hafta|month|ay)", t)
    if not m: return NOW if any(w in t for w in ["just", "today", "bugün", "yeni"]) else 0
    n, u = int(m.group(1)), m.group(2)
    mult = {"minute": 60, "dakika": 60, "hour": 3600, "saat": 3600, "day": 86400, "gün": 86400,
            "week": 7 * 86400, "hafta": 7 * 86400, "month": 30 * 86400, "ay": 30 * 86400}[u]
    return NOW - n * mult

def serpapi(state, stats):
    key = os.environ.get("SERPAPI_KEY", "").strip()
    sp = state.setdefault("serpapi", {})
    store = sp.setdefault("jobs", {})
    _keep_recent(store)
    seen = sp.setdefault("seen", {})
    for k in [k for k, t in seen.items() if t < NOW - 40 * 86400]: del seen[k]
    if not key or not os.environ.get("SERPAPI_ENABLE"):
        # 19.12.2026 testi: Google Jobs Türkiye'yi desteklemiyor (gl=tr hata; uluslararası aramada TR ilanı yok) → kapalı
        stats["SerpApi (Google Jobs)"] = {"skip": "kapalı: Google Jobs Türkiye ilanlarını vermiyor (test edildi)"}; return list(store.values())
    month = datetime.now(timezone.utc).strftime("%Y-%m"); today = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    if sp.get("month") != month: sp.update({"month": month, "used": 0})
    if sp.get("v") != 3: sp.update({"v": 3, "last_day": None, "used": 0})  # ilk (hatalı) denemeyi sıfırla
    if sp.get("last_day") == today:
        stats["SerpApi (Google Jobs)"] = {"skip": "bugün çalıştı", "saklanan": len(store), "used_this_month": sp["used"]}
        return list(store.values())
    budget = max(0, min(SERP_DAILY, SERP_MONTHLY - sp["used"]))
    vias = {}

    def fetch_page(q, token):
        params = {"engine": "google_jobs", "q": q[0], "gl": "us", "hl": "en", "api_key": key}
        if token: params["next_page_token"] = token
        try:
            body = json.loads(get("https://serpapi.com/search.json?" + urllib.parse.urlencode(params), timeout=60))
        except urllib.error.HTTPError as e:
            msg = e.read().decode("utf-8", "replace")[:300]
            print("SerpApi hata", q[0], e.code, msg)
            if e.code == 400 and "location" in params and "location" in msg.lower():
                sp["loc_ok"] = False  # konum kabul edilmedi: sadece gl=tr ile dene
            sp.setdefault("errors", []).append(f"{e.code} {msg[:120]}")
            return [], None
        except Exception as e:
            print("SerpApi hata", q[0], str(e)[:120]); return [], None
        if body.get("error"):
            print("SerpApi cevap hatası", q[0], body.get("error")); sp.setdefault("errors", []).append(str(body.get("error"))[:120])
            if "hasn't returned any results" in str(body.get("error")): return [], None
        out = []
        for x in body.get("jobs_results") or []:
            raw_id = x.get("job_id") or (x.get("title", "") + x.get("company_name", ""))
            jid = "serp:" + hashlib.md5(raw_id.encode()).hexdigest()[:16]
            ext = x.get("detected_extensions") or {}
            ts = _ago(ext.get("posted_at")) or NOW
            desc_txt = x.get("description") or ""
            blob = f"{x.get('title','')} {desc_txt}"
            ok = ts >= CUT and (ext.get("work_from_home") or looks_remote(blob)) and not re.search(r"(?i)hybrid|hibri[td]", blob)
            job = None
            if ok:
                via = re.sub(r"(?i)^via\s+|\s+aracılığıyla$", "", x.get("via") or "Google Jobs").strip()
                vias[via] = vias.get(via, 0) + 1
                ap = x.get("apply_options") or []
                apply = ap[0].get("link", "") if ap else ""
                loc = x.get("location") or ""
                job = J(via, jid, x.get("title"), x.get("company_name"), loc, ext.get("schedule_type", ""), ext.get("salary", ""),
                        apply or x.get("share_link"), desc_txt.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>"), ts, apply,
                        trhint=bool(TR_CITY.search(loc + " " + (x.get("title") or ""))))
            out.append((jid, job))
        return out, (body.get("serpapi_pagination") or {}).get("next_page_token")

    def add(jid, job): store[jid] = job
    sp["errors"] = []
    used, per_q = _smart_pages(fetch_page, SERP_QUERIES, budget, seen, add)
    failed = len(sp["errors"])
    sp["used"] += max(0, used - failed)   # SerpApi başarısız aramaları saymaz
    if failed < used: sp["last_day"] = today  # hepsi başarısızsa bir sonraki taramada tekrar dene
    stats["SerpApi (Google Jobs)"] = {"queries_new": per_q, "sites_today": vias, "used_today": used, "errors": sp["errors"][:3],
                                      "used_this_month": sp["used"], "saklanan_15gun": len(store)}
    return list(store.values())

# ---------------- sağlık kontrolü (bozulma uyarısı) ----------------
# Uyarı çıkarsa ALERT_FILE'a yazılır; iş akışı bunu GitHub "issue" olarak açar (GitHub sana e-posta atar).
# Aynı sorun için tekrar tekrar uyarı gelmez: sorun düzelince yeniden kurulur.
ALERT_FILE = os.environ.get("ALERT_FILE", "alert.md")

def health(state, stats, jobs):
    h = state.setdefault("health", {})
    tot_hist, src_hist = h.setdefault("tot", []), h.setdefault("src", {})
    fails, opened = h.setdefault("fail", {}), h.setdefault("open", {})
    tr_now = sum(1 for j in jobs.values() if j["e"] == 2)
    alerts, active = [], set()

    def med(a): a = sorted(a); return a[len(a) // 2]

    if len(tot_hist) >= 4 and tr_now < 0.5 * med(tot_hist):
        active.add("tot")
        if "tot" not in opened:
            alerts.append(f"Türkiye ilanı sayısı birden düştü: şimdi {tr_now}, son taramalarda genelde {med(tot_hist)}.")
    for name, st in stats.items():
        if name.startswith("_"): continue
        if "err" in st:
            fails[name] = fails.get(name, 0) + 1
            if fails[name] == 3:
                alerts.append(f"'{name}' kaynağı 3 taramadır hata veriyor: {st['err'][:100]}")
        else:
            fails.pop(name, None)
        hist = src_hist.setdefault(name, [])
        now = st.get("tr", 0) if "err" not in st else 0
        key = "src:" + name
        if len(hist) >= 4 and med(hist) >= 10 and now == 0:
            active.add(key)
            if key not in opened:
                alerts.append(f"'{name}' normalde ~{med(hist)} Türkiye ilanı getirirken bu taramada 0 getirdi.")
        hist.append(now); del hist[:-8]
    for k in list(fails):
        if k not in stats: del fails[k]
    for k in list(src_hist):
        if k not in stats: del src_hist[k]
    tot_hist.append(tr_now); del tot_hist[:-12]
    h["open"] = {k: True for k in active}
    if os.environ.get("TEST_ALERT"):
        alerts.append("(Deneme) Bu bir deneme uyarısıdır: uyarı sistemi çalışıyor. Bir şey yapmana gerek yok.")
    if alerts:
        body = ["Bulut taramasında dikkat isteyen bir durum var:", ""] + [f"- {a}" for a in alerts] + [
            "", f"Şu anki Türkiye ilanı: {tr_now}. Ayrıntı: data dalındaki REPORT.md",
            "", "_Bu uyarıyı otomatik bulut tarama açtı. Sorun düzelince bu issue'yu kapatabilirsin._"]
        open(ALERT_FILE, "w").write("\n".join(body) + "\n")
    return alerts

# ---------------- ilan metni ----------------
# Metinler kesilmeden gönderilir; bu sınır sadece bozuk/aşırı büyük veriye karşı (normal ilan 5–15 bin karakter)
MAX_DESC = 60000

def entry(j, e, dk):
    return {"k": (j["id"] if j["id"].startswith(("jsearch:", "serp:")) else f"{j['s']}:{j['id']}"), "dk": dk, "s": j["s"],
            "t": j["t"], "c": j["c"], "l": short_loc(j["l"]), "jt": j["jt"], "sal": j["sal"], "u": j["u"], "au": j["au"],
            "d": (j["d"] or "")[:MAX_DESC], "ts": j["ts"], "e": e}

def short_loc(loc):
    """Himalayas bazı ilanlarda 195 ülkeyi tek tek yazıyor; telefonda ekranı kaplamasın."""
    a = [x.strip() for x in (loc or "").split(",") if x.strip()]
    if len(a) <= 8 or not re.search(r"(?i)turkey|t[üu]rkiye", loc): return loc
    return f"Türkiye ve {len(a) - 1} ülke daha"

def merge(old, new):
    """Aynı ilanın iki kopyası: Türkiye bilgisi güçlü olan kazanır (konumu ve linkiyle);
    kazananın metni kısa parçaysa (Jooble) diğerinin tam metni alınır."""
    rank = {2: 3, 1: 2, 0: 1}
    a, b = len(flat(plain(old["d"]))), len(flat(plain(new["d"])))
    if rank[new["e"]] > rank[old["e"]]:
        return {**new, "d": old["d"]} if b < 600 and a > 2 * b else new
    if a < 600 and b > 2 * a:
        return new if new["e"] == old["e"] else {**old, "d": new["d"]}
    return old

# ---------------- çalıştır ----------------
def main():
    cfg = json.load(open("sources.json"))
    state_path = os.path.join(OUT, "state.json")
    state = json.load(open(state_path)) if os.path.exists(state_path) else {}
    tasks = {"Remotive": remotive, "RemoteOK": remoteok, "Jobicy": jobicy, "Himalayas": himalayas, "Himalayas 🇹🇷": himalayas_tr, "Himalayas 🌍": himalayas_world, "RemoteJobs.org": remotejobs_org, "Arbeitnow": arbeitnow,
             "Working Nomads": wn, "Hacker News": hn, "Jooble": jooble,
             "We Work Remotely": lambda: rss("wwr", "https://weworkremotely.com/remote-jobs.rss", True)}
    for r in cfg["rss"]:
        tasks["RSS: " + r["name"]] = (lambda n=r["name"], u=r["url"], ro=r["remoteOnly"]: rss(n, u, ro))
    known = set()
    for k in ("greenhouse", "lever", "ashby", "workable", "smartrecruiters", "recruitee"):
        for s in cfg.get(k, []):
            known.add((k, s))
            tasks[f"{k}:{s}"] = (lambda s=s, fn=ATS[k]: fn(s))
    for comp, boards in state.get("ats", {}).items():
        for k, s in boards:
            if (k, s) in known: continue
            known.add((k, s))
            tasks[f"{k}:{s} (keşif)"] = (lambda s=s, fn=ATS[k]: fn(s))
    stats, results = {}, {}
    with cf.ThreadPoolExecutor(12) as ex:
        fut = {ex.submit(fn): n for n, fn in tasks.items()}
        for f in cf.as_completed(fut):
            n = fut[f]
            try: results[n] = f.result()
            except Exception as e:
                m = str(e)
                if m.startswith("SKIP: "): stats[n] = {"skip": m[6:]}; results[n] = []
                else: stats[n] = {"err": m[:120]}
    results["JSearch"] = jsearch(state, stats)
    results["SerpApi (Google Jobs)"] = serpapi(state, stats)

    jobs, dups = {}, 0
    for name, lst in results.items():
        st = stats.setdefault(name, {})
        if "err" in st: continue
        c = {"raw": len(lst), "intern": 0, "tr": 0, "candidate": 0, "ok": 0, "unknown": 0, "blocked": 0}
        for j in lst:
            if not j["t"] or not j["u"]: continue
            if INTERN.search(j["t"] + " " + j["jt"]): c["intern"] += 1; continue
            e = classify(j["l"], j["d"], j["t"])
            if j["tr"] and e != 3: e = 2
            c[{0: "unknown", 1: "ok", 2: "tr", 3: "blocked"}[e]] += 1
            mention = bool(TRWORD.search(j["l"] + " " + (j["d"] or "")))
            # 2 = Türkiye açıkça yazıyor; 1 = ülke şartı yok (🌍 Dünya sekmesi); 0 + Türkiye geçiyor = Gemini'ye aday
            if e in (1, 2) or (e == 0 and mention):
                if e == 0: c["candidate"] += 1
                dk = normc(j["c"]) + "|" + norm(j["t"])
                if dk in jobs:
                    dups += 1
                    jobs[dk] = merge(jobs[dk], entry(j, e, dk))
                    continue
                jobs[dk] = entry(j, e, dk)
        st.update(c)

    # Keşif: Türkiye ilanı veren şirketlerin kendi kariyer sayfaları (bir sonraki taramada taranır)
    # + tohum listesi (sources.json → seed_companies): Türkiye'den uzaktan işe alan bilinen şirketler
    seeds = [s for s in cfg.get("seed_companies", []) if s]
    tr_companies = sorted({j["c"] for j in jobs.values() if j["e"] == 2 and j["c"]} | set(seeds))
    tried, hits = discover(tr_companies, state, known)
    disc = state.get("ats", {})
    stats["_keşif"] = {"şirket": len(tr_companies), "deneme": tried, "yeni_bulunan_sayfa": hits,
                       "toplam_keşfedilen": sum(len(v) for v in disc.values()),
                       "tohum": len(seeds), "tohumdan_bulunan": sum(1 for s in seeds if s in disc)}
    gen = int(NOW * 1000)
    json.dump({"generated": gen, "count": len(jobs), "jobs": list(jobs.values())}, open(os.path.join(OUT, "jobs.json"), "w"), ensure_ascii=False)
    json.dump({"generated": gen, "sources": stats, "dups": dups}, open(os.path.join(OUT, "report.json"), "w"), ensure_ascii=False, indent=1)
    state.get("jsearch", {}).pop("cache_unused", None)
    alerts = health(state, stats, jobs)
    json.dump(state, open(state_path, "w"), ensure_ascii=False)

    # İnsan okunur rapor
    ok = {k: v for k, v in stats.items() if "raw" in v}
    kesif = stats.get("_keşif", {})
    err = {k: v for k, v in stats.items() if "err" in v and not k.startswith("_")}
    L = [f"# Uzaktan İş – Bulut tarama raporu", f"Tarih: {datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M')} UTC", "",
         f"**Telefona giden ilan: {len(jobs)}** (🇹🇷 {sum(1 for j in jobs.values() if j['e'] == 2)} · 🌍 dünya geneli "
         f"{sum(1 for j in jobs.values() if j['e'] == 1)} · Gemini'ye aday {sum(1 for j in jobs.values() if j['e'] == 0)}) · tekrar ayıklanan: {dups}", "",
         f"Şirket keşfi: {kesif}", "",
         "| Kaynak | Toplam (15 gün, uzaktan) | 🇹🇷 Türkiye | Aday | Ülke şartı yok | Belirsiz | Başka ülke | Staj |", "|---|---|---|---|---|---|---|---|"]
    for k, v in sorted(ok.items(), key=lambda x: (-x[1]["tr"], -x[1]["raw"])):
        L.append(f"| {k} | {v['raw']} | {v['tr']} | {v['candidate']} | {v['ok']} | {v['unknown']} | {v['blocked']} | {v['intern']} |")
    L += ["", "## LinkedIn / Indeed / Google Jobs (JSearch + SerpApi)", "```",
          json.dumps({"JSearch": stats.get("JSearch", {}), "SerpApi": stats.get("SerpApi (Google Jobs)", {})}, ensure_ascii=False, indent=1), "```",
          "", "## Ulaşılamayan kaynaklar"]
    L += [f"- {k}: {v['err']}" for k, v in sorted(err.items())] or ["- yok"]
    L += ["", "## Sağlık uyarıları"] + ([f"- {a}" for a in alerts] or ["- yok"])
    open(os.path.join(OUT, "REPORT.md"), "w").write("\n".join(L) + "\n")
    print("\n".join(L))

if __name__ == "__main__":
    main()
