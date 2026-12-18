"""Her kaynaktan son 15 günde kaç uzaktan ilan geldiğini ölçer (uygulamanın mantığıyla)."""
import json, re, time, sys, urllib.request, urllib.parse, concurrent.futures as cf
import xml.etree.ElementTree as ET
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone

UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
CUT = time.time() - 15 * 86400
INTERN = re.compile(r"(?i)\b(intern|interns|internship|internships|trainee|traineeship|apprentice|apprenticeship|working student|werkstudent|praktikum|praktikant|stagiaire|pasant[ií]a|becario|est[aá]gio|staj|stajyer|summer analyst|co-op)\b")

def get(u):
    r = urllib.request.Request(u, headers={"User-Agent": UA, "Accept": "application/json, application/rss+xml, */*"})
    with urllib.request.urlopen(r, timeout=40) as f:
        return f.read().decode("utf-8", "replace")

def iso(s):
    if not s: return 0
    s = str(s).strip().replace("Z", "+00:00")
    s = re.sub(r"(T\d\d:\d\d:\d\d)\.\d+", r"\1", s)
    for fmt in (None,):
        try:
            d = datetime.fromisoformat(s.replace(" ", "T") if "T" not in s and ":" in s else s)
            if d.tzinfo is None: d = d.replace(tzinfo=timezone.utc)
            return d.timestamp()
        except Exception: pass
    return 0

def ep(v):
    try: v = float(v)
    except Exception: return 0
    return v / 1000 if v > 1e11 else v

def looks_remote(t):
    t = t.lower()
    r = any(k in t for k in ["remote","anywhere","uzaktan","work from home","home based","home-based","homeoffice","home office","fully distributed"])
    bad = any(k in t for k in ["hybrid","hibrit","on-site only","onsite only","no remote","not remote"])
    return r and not bad

def res(items):  # items: list of (title, jobtype)
    n = len(items); i = sum(1 for t, jt in items if INTERN.search(f"{t} {jt}"))
    return n, i

def remotive():
    a = json.loads(get("https://remotive.com/api/remote-jobs"))["jobs"]
    return [(x["title"], x.get("job_type") or "") for x in a if iso(x.get("publication_date")) >= CUT]
def remoteok():
    a = json.loads(get("https://remoteok.com/api"))
    return [(x.get("position",""), "") for x in a if isinstance(x, dict) and "position" in x and ep(x.get("epoch")) >= CUT]
def jobicy():
    out, cur = [], None
    for _ in range(10):
        u = "https://jobicy.com/api/v2/remote-jobs?count=100" + (f"&cursor={urllib.parse.quote(cur)}" if cur else "")
        o = json.loads(get(u)); a = o.get("jobs") or []
        if not a: break
        old = min(iso(x.get("pubDate")) for x in a)
        out += [(x.get("jobTitle",""), " ".join(x.get("jobType") or [])) for x in a if iso(x.get("pubDate")) >= CUT]
        cur = o.get("nextCursor")
        if not cur or not o.get("hasMore") or old < CUT: break
    return out
def himalayas():
    out, cur, prev = [], None, None
    for _ in range(40):
        u = "https://himalayas.app/jobs/api?limit=20" + (f"&cursor={urllib.parse.quote(str(cur))}" if cur else "")
        o = json.loads(get(u)); a = o.get("jobs") or []
        if not a or a[0].get("guid") == prev: break
        prev = a[0].get("guid")
        old = min(ep(x.get("pubDate")) for x in a)
        out += [(x.get("title",""), x.get("employmentType") or "") for x in a if ep(x.get("pubDate")) >= CUT]
        cur = o.get("nextCursor")
        if not cur or old < CUT: break
    return out
def arbeitnow():
    out = []
    for p in range(1, 9):
        a = json.loads(get(f"https://www.arbeitnow.com/api/job-board-api?page={p}")).get("data") or []
        if not a: break
        old = min(ep(x.get("created_at")) for x in a)
        out += [(x["title"], " ".join(x.get("job_types") or [])) for x in a if ep(x.get("created_at")) >= CUT and x.get("remote")]
        if old < CUT: break
    return out
def wn():
    a = json.loads(get("https://www.workingnomads.com/api/exposed_jobs/"))
    return [(x["title"], x.get("category_name") or "") for x in a if iso(x.get("pub_date")) >= CUT]
def muse():
    out = []
    for p in range(30):
        o = json.loads(get("https://www.themuse.com/api/public/jobs?location=" + urllib.parse.quote("Flexible / Remote") + f"&descending=true&page={p}"))
        a = o.get("results") or []
        fresh = [(x["name"], "") for x in a if iso(x.get("publication_date")) >= CUT]
        out += fresh
        if not a or not fresh or p + 1 >= o.get("page_count", 0): break
    return out
def hn():
    hits = json.loads(get("https://hn.algolia.com/api/v1/search_by_date?tags=story,author_whoishiring&hitsPerPage=6"))["hits"]
    out, th = [], 0
    for h in hits:
        if "who is hiring" not in h["title"].lower() or th >= 2: continue
        th += 1
        it = json.loads(get("https://hn.algolia.com/api/v1/items/" + h["objectID"]))
        for c in it.get("children") or []:
            txt = c.get("text") or ""
            if iso(c.get("created_at")) < CUT or not txt: continue
            first = re.sub("<[^>]+>", " ", txt.split("<p>")[0])
            if looks_remote(first): out.append((first[:120], ""))
    return out

def rss(url, remote_only):
    root = ET.fromstring(get(url).encode("utf-8"))
    out = []
    items = root.iter()
    for el in items:
        tag = el.tag.split("}")[-1]
        if tag not in ("item", "entry"): continue
        f = {c.tag.split("}")[-1]: (c.text or "") for c in el}
        d = f.get("pubDate") or f.get("published") or f.get("updated") or f.get("date") or ""
        try: ts = parsedate_to_datetime(d).timestamp()
        except Exception: ts = iso(d)
        if ts < CUT: continue
        title = f.get("title", "")
        if not remote_only:
            blob = " ".join([title, f.get("location",""), f.get("region",""), f.get("category","")])
            desc = (f.get("description","") + f.get("encoded",""))[:3000].lower()
            if not looks_remote(blob) and not any(k in desc for k in ["fully remote","100% remote","remote position","this is a remote","remote-first"]):
                continue
        out.append((title, f.get("type","")))
    return out

def greenhouse(s):
    a = json.loads(get(f"https://boards-api.greenhouse.io/v1/boards/{s}/jobs")).get("jobs") or []
    return [(x["title"], "") for x in a if (iso(x.get("first_published")) or iso(x.get("updated_at"))) >= CUT
            and looks_remote(((x.get("location") or {}).get("name") or "") + " " + x["title"])]
def lever(s):
    a = json.loads(get(f"https://api.lever.co/v0/postings/{s}?mode=json"))
    out = []
    for x in a:
        if ep(x.get("createdAt")) < CUT: continue
        wt = (x.get("workplaceType") or "").lower(); loc = (x.get("categories") or {}).get("location") or ""
        if wt == "remote" or (wt not in ("hybrid", "onsite") and looks_remote(loc)):
            out.append((x.get("text",""), (x.get("categories") or {}).get("commitment") or ""))
    return out
def ashby(s):
    a = json.loads(get(f"https://api.ashbyhq.com/posting-api/job-board/{s}")).get("jobs") or []
    out = []
    for x in a:
        if iso(x.get("publishedAt")) < CUT or x.get("isListed") is False: continue
        wt = (x.get("workplaceType") or "").lower()
        if wt == "remote" or (x.get("isRemote") and wt != "hybrid"):
            out.append((x.get("title",""), x.get("employmentType") or ""))
    return out

def main():
    cfg = json.load(open("sources.json"))
    tasks = {"Remotive": remotive, "RemoteOK": remoteok, "Jobicy": jobicy, "Himalayas": himalayas,
             "Arbeitnow": arbeitnow, "Working Nomads": wn, "The Muse": muse, "Hacker News": hn,
             "We Work Remotely": lambda: rss("https://weworkremotely.com/remote-jobs.rss", True)}
    for r in cfg["rss"]:
        tasks["RSS: " + r["name"]] = (lambda u=r["url"], ro=r["remoteOnly"]: rss(u, ro))
    for k, fn in (("greenhouse", greenhouse), ("lever", lever), ("ashby", ashby)):
        for s in cfg[k]:
            tasks[f"{k}:{s}"] = (lambda s=s, fn=fn: fn(s))
    results = {}
    with cf.ThreadPoolExecutor(10) as ex:
        fut = {ex.submit(fn): name for name, fn in tasks.items()}
        for f in cf.as_completed(fut):
            n = fut[f]
            try: results[n] = ("ok",) + res(f.result())
            except Exception as e: results[n] = ("ERR", str(e)[:60])
    print("REPORT_JSON_START")
    print(json.dumps(results, ensure_ascii=False))
    print("REPORT_JSON_END")

main()
