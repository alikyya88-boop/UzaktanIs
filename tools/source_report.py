"""Derin kaynak analizi: her kaynaktan son 15 günde gelen uzaktan ilanlar, uygulamanın filtreleriyle.
Ayrıca aday şirket listesini Greenhouse / Lever / Ashby'de dener (yeni kaynak keşfi)."""
import json, re, time, sys, os, urllib.request, urllib.parse, concurrent.futures as cf
import xml.etree.ElementTree as ET
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone
sys.path.insert(0, os.path.dirname(__file__))
from elig import classify

UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
CUT = time.time() - 15 * 86400
INTERN = re.compile(r"(?i)\b(intern|interns|internship|internships|trainee|traineeship|apprentice|apprenticeship|working student|werkstudent|praktikum|praktikant|stagiaire|pasant[ií]a|becario|est[aá]gio|staj|stajyer|summer analyst|co-op)\b")

def get(u, timeout=40):
    r = urllib.request.Request(u, headers={"User-Agent": UA, "Accept": "application/json, application/rss+xml, */*"})
    with urllib.request.urlopen(r, timeout=timeout) as f:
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
    t = t.lower()
    r = any(k in t for k in ["remote","anywhere","uzaktan","work from home","home based","home-based","homeoffice","home office","fully distributed"])
    bad = any(k in t for k in ["hybrid","hibrit","on-site only","onsite only","no remote","not remote"])
    return r and not bad

def J(title, company, loc, desc, jt=""):
    return {"t": title or "", "c": company or "", "l": loc or "", "d": desc or "", "jt": jt or ""}

def remotive():
    a = json.loads(get("https://remotive.com/api/remote-jobs"))["jobs"]
    return [J(x["title"], x["company_name"], x.get("candidate_required_location"), x.get("description"), x.get("job_type")) for x in a if iso(x.get("publication_date")) >= CUT]
def remoteok():
    a = json.loads(get("https://remoteok.com/api"))
    return [J(x.get("position"), x.get("company"), x.get("location"), x.get("description")) for x in a if isinstance(x, dict) and "position" in x and ep(x.get("epoch")) >= CUT]
def jobicy(maxp):
    out, cur = [], None
    for _ in range(maxp):
        u = "https://jobicy.com/api/v2/remote-jobs?count=100" + (f"&cursor={urllib.parse.quote(cur)}" if cur else "")
        o = json.loads(get(u)); a = o.get("jobs") or []
        if not a: break
        old = min(iso(x.get("pubDate")) for x in a)
        out += [J(x.get("jobTitle"), x.get("companyName"), x.get("jobGeo"), x.get("jobDescription"), " ".join(x.get("jobType") or [])) for x in a if iso(x.get("pubDate")) >= CUT]
        cur = o.get("nextCursor")
        if not cur or not o.get("hasMore") or old < CUT: break
    return out
def himalayas(maxp):
    out, cur, prev = [], None, None
    for _ in range(maxp):
        u = "https://himalayas.app/jobs/api?limit=20" + (f"&cursor={urllib.parse.quote(str(cur))}" if cur else "")
        for attempt in range(4):
            try:
                o = json.loads(get(u)); break
            except Exception as e:
                if "429" in str(e) and attempt < 3: time.sleep(10 * (attempt + 1)); continue
                raise
        time.sleep(1.0)
        a = o.get("jobs") or []
        if not a or a[0].get("guid") == prev: break
        prev = a[0].get("guid")
        old = min(ep(x.get("pubDate")) for x in a)
        for x in a:
            if ep(x.get("pubDate")) < CUT: continue
            loc = ", ".join(x.get("locationRestrictions") or []) or "Worldwide"
            out.append(J(x.get("title"), x.get("companyName"), loc, x.get("description"), x.get("employmentType")))
        cur = o.get("nextCursor")
        if not cur or old < CUT: break
    return out
def arbeitnow():
    out = []
    for p in range(1, 9):
        a = json.loads(get(f"https://www.arbeitnow.com/api/job-board-api?page={p}")).get("data") or []
        if not a: break
        old = min(ep(x.get("created_at")) for x in a)
        out += [J(x["title"], x.get("company_name"), x.get("location"), x.get("description"), " ".join(x.get("job_types") or [])) for x in a if ep(x.get("created_at")) >= CUT and x.get("remote")]
        if old < CUT: break
    return out
def wn():
    a = json.loads(get("https://www.workingnomads.com/api/exposed_jobs/"))
    return [J(x["title"], x.get("company_name"), x.get("location"), x.get("description"), x.get("category_name")) for x in a if iso(x.get("pub_date")) >= CUT]
def muse():
    errs = []
    for base in ["https://www.themuse.com/api/public/jobs", "https://www.themuse.com/api/public/v2/jobs", "https://api.themuse.com/api/public/jobs"]:
        try:
            out = []
            for p in range(60):
                o = json.loads(get(base + "?location=" + urllib.parse.quote("Flexible / Remote") + f"&descending=true&page={p}"))
                a = o.get("results") or []
                fresh = [J(x["name"], (x.get("company") or {}).get("name"), ", ".join(l.get("name","") for l in x.get("locations") or []), x.get("contents")) for x in a if iso(x.get("publication_date")) >= CUT]
                out += fresh
                if not a or not fresh or p + 1 >= o.get("page_count", 0): break
            print("MUSE_OK", base); return out
        except Exception as e:
            errs.append(f"{base}: {e}")
    raise Exception(" | ".join(errs)[:150])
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
            if looks_remote(first): out.append(J(first[:120], first.split("|")[0], "Remote", txt))
    return out

def rss(url, remote_only):
    root = ET.fromstring(get(url).encode("utf-8"))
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
        loc = f.get("region") or f.get("location") or f.get("country") or ""
        desc = f.get("encoded") or f.get("description") or f.get("content") or f.get("summary") or ""
        if not remote_only:
            blob = " ".join([title, loc, f.get("category","")])
            if not looks_remote(blob) and not any(k in desc[:3000].lower() for k in ["fully remote","100% remote","remote position","this is a remote","remote-first"]):
                continue
        out.append(J(title, comp, loc, desc, f.get("type","")))
    return out

def greenhouse(s):
    a = json.loads(get(f"https://boards-api.greenhouse.io/v1/boards/{s}/jobs?content=true")).get("jobs") or []
    out = []
    for x in a:
        if (iso(x.get("first_published")) or iso(x.get("updated_at"))) < CUT: continue
        loc = (x.get("location") or {}).get("name") or ""
        if looks_remote(loc + " " + x["title"]): out.append(J(x["title"], x.get("company_name") or s, loc, x.get("content")))
    return out
def lever(s):
    a = json.loads(get(f"https://api.lever.co/v0/postings/{s}?mode=json"))
    out = []
    for x in a:
        if ep(x.get("createdAt")) < CUT: continue
        wt = (x.get("workplaceType") or "").lower(); cat = x.get("categories") or {}; loc = cat.get("location") or ""
        if wt == "remote" or (wt not in ("hybrid", "onsite") and looks_remote(loc)):
            desc = (x.get("description") or "") + " ".join((l.get("text","") + " " + l.get("content","")) for l in x.get("lists") or []) + (x.get("additional") or "")
            out.append(J(x.get("text"), s, loc, desc, cat.get("commitment")))
    return out
def ashby(s):
    a = json.loads(get(f"https://api.ashbyhq.com/posting-api/job-board/{s}")).get("jobs") or []
    out = []
    for x in a:
        if iso(x.get("publishedAt")) < CUT or x.get("isListed") is False: continue
        wt = (x.get("workplaceType") or "").lower()
        if wt == "remote" or (x.get("isRemote") and wt != "hybrid"):
            out.append(J(x.get("title"), s, x.get("location"), x.get("descriptionHtml"), x.get("employmentType")))
    return out

def norm(s): return re.sub(r"[^\w]", "", (s or "").lower())

def evaluate(jobs):
    r = {"raw": len(jobs), "intern": 0, "tr": 0, "ok": 0, "unknown": 0, "blocked": 0, "trmention": 0, "keys": [], "trkeys": []}
    for j in jobs:
        if INTERN.search(j["t"] + " " + j["jt"]): r["intern"] += 1; continue
        e = classify(j["l"], j["d"])
        r[{0: "unknown", 1: "ok", 2: "tr", 3: "blocked"}[e]] += 1
        if e != 3: r["keys"].append(norm(j["c"]) + "|" + norm(j["t"]))
        if e == 2: r["trkeys"].append(norm(j["c"]) + "|" + norm(j["t"]))
        elif e in (0, 1) and re.search(r"(?i)turk|rkiye", j["l"] + " " + (j["d"] or "")): r["trmention"] += 1
    return r

def run(tasks, threads):
    out = {}
    with cf.ThreadPoolExecutor(threads) as ex:
        fut = {ex.submit(fn): name for name, fn in tasks.items()}
        for f in cf.as_completed(fut):
            n = fut[f]
            try: out[n] = evaluate(f.result())
            except Exception as e: out[n] = {"err": str(e)[:120]}
    return out

def main():
    cfg = json.load(open("sources.json"))
    tasks = {"Remotive": remotive, "RemoteOK": remoteok, "Jobicy": lambda: jobicy(100), "Himalayas": lambda: himalayas(200),
             "Arbeitnow": arbeitnow, "Working Nomads": wn, "The Muse": muse, "Hacker News": hn,
             "We Work Remotely": lambda: rss("https://weworkremotely.com/remote-jobs.rss", True)}
    for r in cfg["rss"]:
        tasks["RSS: " + r["name"]] = (lambda u=r["url"], ro=r["remoteOnly"]: rss(u, ro))
    fns = {"greenhouse": greenhouse, "lever": lever, "ashby": ashby}
    for k, fn in fns.items():
        for s in cfg[k]:
            tasks[f"{k}:{s}"] = (lambda s=s, fn=fn: fn(s))
    known = set(tasks)
    # Keşif: aday şirketler her üç sistemde denenir
    cands = [c.strip() for c in open(os.path.join(os.path.dirname(__file__), "candidates.txt")) if c.strip()]
    variants = set()
    for c in cands:
        variants.add(c); variants.add(c.replace("-", ""))
    disc = {}
    for c in (sorted(variants) if os.environ.get("DISCOVER") else []):
        for k, fn in fns.items():
            name = f"{k}:{c}"
            if name not in known: disc[name] = (lambda s=c, fn=fn: fn(s))
    res = run(tasks, 12)
    dres = run(disc, 24)
    found = {k: v for k, v in dres.items() if "err" not in v}
    cur_keys = set(); all_keys = set()
    tr_keys = set()
    for v in res.values():
        cur_keys.update(v.get("keys", []))
        tr_keys.update(v.get("trkeys", []))
    all_keys.update(cur_keys)
    for v in found.values():
        all_keys.update(v.get("keys", []))
    for d in (res, found):
        for v in d.values(): v.pop("keys", None); v.pop("trkeys", None)
    print("REPORT_JSON_START")
    print(json.dumps({"sources": res, "discovered": found, "tried": len(disc),
                      "unique_current": len(cur_keys), "unique_tr": len(tr_keys), "unique_with_discovered": len(all_keys)}, ensure_ascii=False))
    print("REPORT_JSON_END")

main()
