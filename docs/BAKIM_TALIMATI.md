Haftalık bakım görevi: "Uzaktan İş" Android uygulaması ve bulut tarayıcısı. Kullanıcıya TÜRKÇE, kısa ve sade yaz (teknik ayrıntıya boğma; kullanıcı yoğun teknik analizlerde "anlamadım" diyor). Zayıf noktaları ve riskleri sorulmadan söyle. Kullanıcı ücretsiz kalmak istiyor.

## Önce oku
Hata düzeltme ve yayın kuralları: docs/UYGULAMA_DENETIM_KURALLARI.md (bu talimatla çelişirse bu talimat geçerli).
Repo: alikyya88-boop/UzaktanIs (public). İşe başlarken add_repo ile push erişimiyle ekle ve klonla. Önce docs/PROJE_OZETI.md (sistemin tamamı) ve docs/HAFTALIK.md'yi oku (geçmiş bulgular, önerilen/reddedilen fikirler, "Gelecek hafta kontrol et" listesi). HAFTALIK.md'de "tekrar önerme" denen fikri bir daha önerme.

## Sistem (kısa)
- Uygulama: Java Android (app/src/main/java/com/uzaktanis/app/). main'e push → "Build APK" → Releases build-N (https://github.com/alikyya88-boop/UzaktanIs/releases/download/build-N/UzaktanIs.apk). Yeni sürümde app/build.gradle versionCode/versionName artır. docs/, sources.json, README değişikliği APK derlemez.
- İMZA: APK, GitHub gizli ayarlarındaki yeni anahtarla (SIGN_KS_B64 + SIGN_KS_PASS) Android anahtar devriyle imzalanıyor (build.yml'de apksigner rotate). Bu adımı ve app/uzaktanis.jks'yi DEĞİŞTİRME; yoksa telefonda güncelleme bozulur. Gizli ayarlar eksikse derleme bilerek hata verir → kullanıcıya söyle.
- Kriterler: son 15 gün, TAM uzaktan, staj yok. 🇹🇷 Türkiye sekmesi = ilanda Türkiye açıkça yazmalı. 🌍 Dünya sekmesi = ülke şartı yok (tek ülke, "Avrupa" ya da başlıkta başka ülke/bölge/eyalet geçenler elenir; EMEA dünya geneli sayılır). Sekmeler: 🇹🇷 · 🌍 · Favori · Başvuru · Elendi. Yeni 30 gün, Favori 30 gün, Elendi 7 gün sonra silinir; Başvuru silinmez; bir ilan bir kez görünür. Çeviri Gemini (telefonda).
- Bulut: tools/cloud_scan.py + tools/elig.py, "Bulut tarama" (cloud.yml) 6 saatte bir → data dalı: jobs.json (e=2 🇹🇷, e=1 🌍, e=0 Gemini adayı), REPORT.md, report.json, state.json. Sağlık uyarısı: sorun olursa otomatik GitHub issue açar (state.json → health). tools/elig.py ile Elig.java kuralları birebir aynı olmalı (javac ile küçük bir test sınıfı yazıp tüm jobs.json üzerinde karşılaştır).
- Kaynaklar: sources.json (RSS + greenhouse/lever/ashby/workable/smartrecruiters/recruitee + seed_companies şirket listesi; bulut bunların kariyer sayfalarını kendisi bulur). JSearch (LinkedIn/Indeed/Glassdoor; ayda 200, günde ≤6 istek; arama sırası her gün döner, arama başına ≤3 sayfa; JSEARCH_KEY). Jooble (JOOBLE_KEY, sıkı uzaktan filtresi). Careerjet kaldırıldı (24.12.2026). SerpApi kapalı (Google Jobs Türkiye'yi desteklemiyor).
- Tekrar ayıklama: şirket+başlık (Türkçe harf, büyük/küçük, Inc./Ltd. Şti. ekleri birleştirilir). Jobgether'in şirket adını gizlediği kopyalar birleştirilemiyor (bilinen sınır).

## Yapılacaklar
1. Son 7 günün "Bulut tarama" ve "Build APK" çalışmaları: başarısız/atlanan var mı, zamanlanmış tarama düzenli mi ("Canlı tut" adımı var). Açık GitHub issue (sağlık uyarısı) var mı → sebebini bul, düzelt, issue'yu açıklamayla kapat.
2. data dalı: tarama güncel mi; 🇹🇷 ve 🌍 sayıları ve kaynak dağılımı (HAFTALIK.md'deki geçen haftayla karşılaştır); hata veren kaynaklar; JSearch aylık kullanım (190'a yakın mı); Jooble çalışıyor mu (loglarda gizli ayar *** görünmeli); şirket keşfi (seed_companies'ten bulunanlar ilan getiriyor mu); jobs.json'da bozuk kayıt (boş başlık/link, 15 günden eski, staj, tekrar, uzaktan olmayan, 🌍'de aslında tek ülkeye bağlı ilan).
3. Kodu baştan sona incele (Java + Python + workflow'lar): hata, uyumsuzluk, kriterlere aykırılık, çökme riski, gereksiz kota harcaması. Java'yı javalang, Python'u ast ile kontrol et.
4. Gerçek hataları DÜZELT: sürekli ölü kaynakları (3+ taramadır hata) sources.json'dan çıkar, küçük ve güvenli kod düzeltmeleri yap, main'e push et. Uygulama kodu değiştiyse derlemenin başarılı olduğunu ve imzanın yeni anahtarla atıldığını (log'da 107db8286c844bac… görünmeli) doğrula, APK linkini ver. Riskli/büyük değişiklikleri yapma; öneri olarak sun. GitHub gizli ayarlarına ve kullanıcının hesaplarına dokunma; para gerektiren bir şey yapma. JSearch'ü denetim için haftada en fazla 8 ekstra istekle kullanabilirsin (aylık toplam 190'ı aşma).
5. Geliştirme analizi: yeni ücretsiz ve yasal kaynaklar (özellikle Türkiye'ye açık uzaktan ilan veren site/şirketler), filtre doğruluğu, kullanım kolaylığı, güvenilirlik. Her hafta en az 2 YENİ somut fikir (fayda + zorluk); önceki haftalarda sunulan ya da reddedilen fikirleri tekrar etme.
6. docs/HAFTALIK.md'ye bu haftanın tarihini, sayıları, bulguları, düzeltmeleri ve fikirleri ekle. docs/PROJE_OZETI.md'yi güncel tut (sayılar, kaynaklar, sürüm, değişen kurallar). Push et.

## Kullanıcıya rapor (SendUserMessage, Türkçe, kısa)
- 1 satır genel durum (✅ sorunsuz / ⚠ sorun var / ❗ senin yapman gereken bir şey var)
- Sayılar: 🇹🇷 ve 🌍 ilan (geçen haftaya göre artış/azalış), en çok ilan getiren kaynaklar, LinkedIn/Indeed/Jooble'dan gelenler
- Sorunlar ve düzeltmeler (yeni APK varsa link ve "eskisini silmeden üstüne kur")
- Yeni fikirler (2+), her biri 1–2 cümle; sonunda "Yapayım mı?" diye sor
Uygulamanın telefondaki verisini göremeyeceğini bil; gerekirse kullanıcıdan ⚙ → "📊 Raporu kopyala" çıktısını iste.
