# Uzaktan İş – Proje özeti (24 Aralık 2026)

## Sistem
- **Repo:** github.com/alikyya88-boop/UzaktanIs (herkese açık)
- **Uygulama:** Java Android, sürüm **3.10** (build-36). APK: GitHub Releases → build-N.
- **Bulut tarama:** GitHub Actions, 6 saatte bir (`tools/cloud_scan.py`, `tools/elig.py`, `.github/workflows/cloud.yml`). Sonuç `data` dalına yazılır (jobs.json, REPORT.md, report.json, state.json). Telefon jobs.json'u indirir.
- **Kaynak listesi:** `sources.json` (RSS + şirket kariyer sayfaları + `seed_companies` şirket listesi). Yeni APK gerekmeden düzenlenebilir.
- **Bakım:** claude.ai projesindeki görev her pazar ve perşembe 11:37'de (İstanbul) `docs/BAKIM_TALIMATI.md` talimatını uygular. Notlar ve **açık işler listesi** `docs/HAFTALIK.md` dosyasında.
- **Tanıtım sayfası:** alikyya88-boop.github.io/UzaktanIs (GitHub Pages, `docs/index.html`).

## Kullanıcının kriterleri
- Son 15 gün, **tamamen uzaktan**, staj yok.
- 🇹🇷 Türkiye sekmesi: ilanda Türkiye açıkça yazmalı.
- 🌍 Dünya sekmesi: ülke şartı olmayan ilanlar. "Avrupa", tek bir ülke ya da başlıkta başka ülke/bölge geçen ilanlar elenir; tanınmayan yer adı dünya geneli sayılmaz (v3.6); metindeki çıplak "global/worldwide" yetmez, işe alım sözü gerekir (v3.7); EMEA dünya geneli sayılır.
- Sekmeler: 🇹🇷 Türkiye · 🌍 Dünya · ⭐ Favori · ✅ Başvuru · ✖ Elendi.
- Arama kutusu her sekmede; 🇹🇷 sekmesinde "Türkiye'ye özel" düğmesi başka ülkelere de açık ilanları gizler (v3.8).
- Otomatik silme: Yeni 30 gün, Favori 30 gün, Elendi 7 gün; Başvuru silinmez. Bir ilan bir kez görünür.
- Çeviri: Gemini (telefonda, kullanıcının anahtarı).
- Kullanıcı **ücretsiz** kalmak istiyor. Açıklamalar Türkçe, kısa ve sade olmalı.

## Kaynaklar
- **Doğrudan:** Himalayas (en büyük), Remotive, We Work Remotely, Remote OK, Jobicy, Working Nomads, Arbeitnow, RemoteJobs.org (şartı: uygulamada görünür bağlantı), Hacker News, RSS siteleri (Jobspresso, NoDesk, Pangian, Real Work From Anywhere…), şirket kariyer sayfaları (Greenhouse/Lever/Ashby/Workable/SmartRecruiters/Recruitee). Jobgether da şirket sayfası üzerinden.
- **JSearch (LinkedIn/Indeed/Glassdoor, Google üzerinden):** Ücretsiz plan, ayda 200 istek. Günde en fazla 6 istek; arama sırası her gün dönüyor; bir arama en fazla 3 sayfa.
- **Jooble:** Çalışıyor (gizli ayar `JOOBLE_KEY`). Uzaktan olmayan ilanları elemek için sıkı filtre var.
- **Careerjet:** 24.12.2026'da kaldırıldı (yalnızca kayıtlı internet adreslerini kabul ediyor).
- **Şirket listesi (`seed_companies`, ~125 şirket):** Türk teknoloji şirketleri, Türkiye'den işe alan yabancı şirketler, çağrı merkezi ve yapay zekâ/dil şirketleri. Sistem bunların kariyer sayfalarını kendisi buluyor. Workday kullananlar (Concentrix, Foundever vb.) bulunamıyor.
- **Kullanılmayanlar:** Kariyer.net, Secretcv, İşin Olsun ve Glassdoor'un açık servisi yok (sadece JSearch ile dolaylı). FlexJobs ücretli. Wellfound, JustRemote ve Dynamite Jobs'ın açık servisi yok. Remote.co ve Drupal Jobs kapandı. Freelance siteleri (Upwork, Fiverr) bu uygulamanın konusu dışında.

## Yapılanlar (20–22 Aralık 2026)
- Ölü kaynaklar çıkarıldı (Remote.co, Drupal Jobs, Raycast). Bozuk RSS'ler artık okunabiliyor.
- JSearch hakkını gizlice harcayan rapor aracı sadece elle çalışır hale getirildi.
- **Bozulma uyarısı:** Türkiye ilanı yarıya düşerse, büyük bir kaynak sıfır getirirse ya da bir kaynak 3 taramadır hata verirse GitHub "issue" açar ve e-posta gelir.
- **İmza anahtarı yenilendi:** Eski anahtar repoda herkese açıktı. Yeni anahtar GitHub gizli ayarlarında: `SIGN_KS_B64`, `SIGN_KS_PASS`. Android'in anahtar devri özelliği kullanıldı, veri kaybı olmadı. **pass.txt ve SIGN_KS_B64.txt dosyalarının yedeği kullanıcıda; kaybolursa uygulamayı silip yeniden kurmak gerekir.**
- 🌍 Dünya sekmesi eklendi (v3.4). Ülke listesi genişletildi ve başlıkta başka ülke geçen ilanlar elendi (v3.5).
- Tekrar ayıklama: şirket ekleri (Inc., Ltd. Şti.), Türkçe harfler ve büyük/küçük harf farkı birleştiriliyor. Jobgether'in şirket adını gizlediği kopyalar birleştirilemiyor.

## Sayılar (31 Aralık 2026)
- 🇹🇷 595 ilan · 🌍 368 ilan
- En çok 🇹🇷 ilan getirenler: Himalayas 381 · LinkedIn 125 · Jooble 34 · Indeed 27 · RemoteJobs.org 7

## GitHub gizli ayarları (Settings → Secrets and variables → Actions)
`JSEARCH_KEY` · `SERPAPI_KEY` (kapalı) · `SIGN_KS_B64` · `SIGN_KS_PASS` · `JOOBLE_KEY` · `CAREERJET_KEY` (kullanılmıyor)

## Kullanıcının istemediği fikirler (tekrar önerme)
- Yeni ilan bildirimi
- Başvuru takibi aşamaları ve hatırlatma
