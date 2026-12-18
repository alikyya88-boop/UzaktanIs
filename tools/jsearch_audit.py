"""Bir kerelik JSearch denetimi: günlük taramanın kaçırdığı Türkiye uzaktan ilanı var mı?
Bulut sonucu (data dalı jobs.json) ile karşılaştırır."""
import json, os, re, sys, urllib.request, urllib.parse
from collections import Counter
sys.path.insert(0, os.path.dirname(__file__))
key = os.environ["JSEARCH_KEY"]
have = json.load(urllib.request.urlopen("https://raw.githubusercontent.com/alikyya88-boop/UzaktanIs/data/jobs.json", timeout=60))
have_keys = {j["k"] for j in have["jobs"]}
have_dk = {j["dk"] for j in have["jobs"]}
def norm(s): return re.sub(r"[^\w]", "", (s or "").lower())
def looks_remote(t):
    t = (t or "").lower()
    return any(k in t for k in ["remote", "uzaktan", "work from home", "evden çalış", "home office"]) and not any(k in t for k in ["hybrid", "hibrit"])
# [sorgu, ülke, dil, sayfa sayısı] — search-v2 + cursor (bulutun kullandığı, çalıştığı doğrulanan adres)
Q = [("remote", "tr", "", 3), ("uzaktan", "tr", "tr", 4), ("work from home", "tr", "", 2),
     ("remote via indeed", "tr", "", 3), ("remote via linkedin", "tr", "", 3)]
seen, new, pubs_new, pubs_all, used = set(), [], Counter(), Counter(), 0
for q, c, lang, pages in Q:
    cursor = None
    for page in range(1, pages + 1):
        params = {"query": q, "country": c, "date_posted": "month"}
        if lang: params["language"] = lang
        if cursor: params["cursor"] = cursor
        u = "https://api.openwebninja.com/jsearch/search-v2?" + urllib.parse.urlencode(params)
        try:
            raw = urllib.request.urlopen(urllib.request.Request(u, headers={"x-api-key": key}), timeout=60).read().decode()
            o = json.loads(raw); used += 1
        except Exception as e:
            print("HATA", q, page, str(e)[:100]); used += 1; break
        data = o.get("data") or {}
        jobs = (data.get("jobs") if isinstance(data, dict) else data) or []
        cursor = data.get("cursor") if isinstance(data, dict) else None
        print(f"{q} s{page}: {len(jobs)} ilan" + ("" if jobs else " | " + raw[:200]))
        for x in jobs:
            jid = x.get("job_id")
            if not jid or jid in seen: continue
            seen.add(jid)
            blob = f"{x.get('job_title','')} {x.get('job_description','')[:3000]}"
            if not (x.get("job_is_remote") or looks_remote(blob)): continue
            pub = x.get("job_publisher") or "?"
            pubs_all[pub] += 1
            dk = norm(x.get("employer_name")) + "|" + norm(x.get("job_title"))
            if ("jsearch:" + jid) in have_keys or dk in have_dk: continue
            new.append((pub, x.get("job_title"), x.get("employer_name"), x.get("job_posted_at_datetime_utc")))
            pubs_new[pub] += 1
        if not cursor or not jobs: break
print("AUDIT_JSON", json.dumps({"used": used, "unique_seen": len(seen), "remote_tr": sum(pubs_all.values()),
      "publishers_all": pubs_all.most_common(), "missing_from_app": len(new), "missing_by_publisher": pubs_new.most_common(),
      "missing_examples": new[:25]}, ensure_ascii=False))
