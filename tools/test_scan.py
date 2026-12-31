"""Küçük geri gelme testleri: python3 tools/test_scan.py"""
import json, os, sys, tempfile, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.argv = [sys.argv[0], tempfile.mkdtemp()]
import cloud_scan as cs

def himalayas_eski_sayfalar():
    """31.12.2026: arada 3 sayfa eski ilan gelince tarama duruyor, arkadaki yeni ilanlar kayboluyordu."""
    now = int(time.time())
    def page(n, ts): return {"jobs": [{"guid": f"https://x/{n}-{i}", "title": "T", "companyName": "C", "pubDate": ts,
                                       "locationRestrictions": ["Turkey"], "description": ""} for i in range(20)]}
    pages = {1: page(1, now), 2: page(2, 1), 3: page(3, 1), 4: page(4, 1), 5: page(5, 1), 6: page(6, now)}
    cs.himalayas_get = lambda u: json.dumps(pages.get(int(u.rsplit("=", 1)[1]), {"jobs": []}))
    assert len(cs.himalayas_search("country=TR", "Türkiye", True)) == 40
    cs.himalayas_get = lambda u: json.dumps(pages[1])  # servis hep aynı sayfayı dönerse sonsuza dek sürmesin
    assert len(cs.himalayas_search("country=TR", "Türkiye", True)) == 20

def yari_uzaktan():
    for t in ["remote + saha çalışma düzenine", "Bağımsız / Saha ve uzaktan çalışma", "Hafta içi ofisimizde • Cumartesi: Uzaktan",
              "performing tasks both on-site and remotely", "uzaktan denetim metodolojileri", "uzaktan eğitim programlarının tanıtımı"]:
        assert cs.not_remote("X", t), t
    for t in ["%100 uzaktan çalışma", "This is a fully remote role", "uzaktan eğitim verilir, tamamen uzaktan çalışma",
              "Remote / İstanbul", "we support both on-site and remote customers, fully remote role"]:
        assert not cs.not_remote("X", t), t

himalayas_eski_sayfalar(); yari_uzaktan(); print("tamam")
