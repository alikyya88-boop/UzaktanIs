# Haftalık bakım notları

Her hafta otomatik bakım görevi buraya bulguları, sayıları, düzeltmeleri ve sunulan fikirleri ekler.
(Daha önce sunulan fikirler tekrar önerilmez.)

---

## 2026-12-20 (1. hafta — ilk ölçüm)

### Sayılar (data dalı, tarama 2026-12-20 07:12 UTC)
- Telefona giden 🇹🇷 ilan (jobs.json): **272** (hepsi e=2; aday/belirsiz 0), tekrar ayıklanan 18
- Kaynak dağılımı (jobs.json, tekrar ayıklandıktan sonra): Himalayas 198 · LinkedIn 33 · Lever (çoğu Jobgether) 24 · Jobicy 6 · Indeed 5 · eleman.net 1 · yenibiris 1 · WWR 1 · Workable 1 · Recruitee 1 · SmartRecruiters 1
- JSearch üzerinden (LinkedIn/Indeed/diğer): 40 ilan listede (ham 47)
- JSearch aylık kullanım: 63 / 190 (aralık; günde ≤6 → ay sonu tahmini ~130, güvenli)
- Şirket keşfi: 145 şirket, 17 keşfedilmiş sayfa (Dataroid, Biomapas 🇹🇷 ilan getirdi; FP Markets yeni bulundu)

### İş akışları (son 7 gün)
- Bulut tarama: 20 çalışma, hepsi başarılı; zamanlanmış çalışma 6 saatte bir düzenli
- Build APK: 27 çalışma, yalnız ilk derleme (#1, 17.12) başarısız, sonrası hep başarılı. Son APK: build-27 (v3.2, versionCode 23)
- "Canlı tut" adımı cloud.yml'de mevcut

### jobs.json kontrolü
- Boş başlık/link: 0 · 15 günden eski: 0 · staj: 0 · aynı anahtar/link tekrarı: 0
- Aynı başlıklı 4 çift: 2'si Jobgether'in başka şirket ilanını yeniden yayınlaması (Welo Global, Fingerprint), 2'si farklı şirketler (normal)

### Kod incelemesi
- Java (javalang) ve Python (ast) sözdizimi temiz
- tools/elig.py ile Elig.java kuralları birebir aynı; staj (INTERN) kalıbı da aynı
- Saklama kuralları (Yeni 30 gün, Favori 30 gün, Elendi 7 gün, Başvuru silinmez, "seen" ile tek görünme) Db.java'da doğru

### Sorunlar ve yapılan düzeltmeler
- Sürekli ölü kaynaklar sources.json'dan çıkarıldı: **Remote.co** (404/zaman aşımı), **Drupal Jobs** (bozuk XML/429) — son 12 taramanın hepsinde hata
- Real Work From Anywhere RSS'i hep "bozuk XML" veriyordu → cloud_scan.py RSS okuyucusu artık kaçışsız `&` ve kontrol karakterlerini temizleyip bir kez daha deniyor
- report.yml ("Kaynak raporu") tools/jsearch_audit.py'ye her push'ta kendiliğinden çalışıp ~15 JSearch hakkını sayaca yazmadan harcayabiliyordu → artık sadece elle çalışır
- Doğrulama: düzeltme sonrası tarama başarılı; Real Work From Anywhere artık okunuyor (81 ilan, 2 Gemini adayı), 🇹🇷+aday 277. APK build-28 başarılı (uygulama kodu değişmedi, kurmak gerekmez)
- build.yml: docs/, sources.json, README.md değişince gereksiz yeni APK derlenmesin (paths-ignore)
- tools/__pycache__ repodan çıkarıldı, .gitignore'a eklendi

### İzlenecekler / riskler (düzeltilmedi)
- ashby:raycast bu taramada ilk kez 404 verdi; gelecek hafta da ölü ise çıkar
- İmza anahtarı (app/uzaktanis.jks) ve şifresi herkese açık repoda: başkası aynı imzayla "güncelleme" gibi görünen APK yapabilir. Değiştirmek telefondaki uygulamanın kaldırılıp yeniden kurulmasını (verinin silinmesini) gerektirir → kullanıcı kararı
- Workable ilanlarında tarih yoksa "şimdi" sayılıyor (eski ilan yeni görünebilir; şu an etkisi yok)
- Elendi'den "Geri al" ile Yeni'ye dönen ilan, ekleme tarihi 30 günü geçmişse hemen silinebilir (küçük)
- README hâlâ ML Kit çevirisini anlatıyor (artık Gemini)

### Sunulan fikirler
1. **Yeni ilan bildirimi**: telefon günde 1–2 kez arka planda jobs.json'u indirip yeni 🇹🇷 ilan varsa bildirim göstersin. Fayda: uygulamayı açmadan haberdar olma. Zorluk: orta (WorkManager).
2. **Başvuru takibi aşamaları**: Başvuru'daki ilana durum (Bekliyor / Görüşme / Ret / Teklif) + kısa not + 14 gün sonra "dönüş geldi mi?" hatırlatması. Fayda: başvurular kaybolmaz. Zorluk: orta-kolay.
3. **Türkiye'den işe alan şirket tohum listesi**: Türkiye'de ekip kuran/EOR ile işe alan şirketleri (ör. Insider, Jobgether benzeri platformlar, Türk kökenli girişimler) keşif sistemine elle ekle; mevcut otomatik keşif onların Greenhouse/Lever/Ashby/Workable sayfalarını bulsun. Fayda: Himalayas'a bağımlılık azalır (şu an ilanların %73'ü oradan). Zorluk: kolay.
4. **Otomatik sağlık uyarısı**: bulut tarama, 🇹🇷 ilan sayısı birden %50 düşerse veya bir kaynak 3 taramadır hata verirse GitHub'da "issue" açsın (GitHub e-posta gönderir). Fayda: bozulma haftalık kontrolü beklemeden fark edilir. Zorluk: kolay.

### 2026-12-20 (aynı gün, kullanıcı onayıyla)
- Kullanıcı fikir 3 ve 4'ü onayladı, 1 ve 2'yi istemedi (bildirim ve başvuru takibi tekrar önerilmeyecek)
- Fikir 3 yapıldı: sources.json → `seed_companies` (~65 şirket). Bulut keşfi bunların kariyer sayfalarını arar; REPORT.md'de "tohum / tohumdan_bulunan" sayıları
- Fikir 4 yapıldı: cloud_scan.py `health()` + cloud.yml issue adımı. Uyarılar: Türkiye ilanı son taramaların ortancasının yarısının altına düşerse; ortanca ≥10 🇹🇷 getiren kaynak 0 getirirse; bir kaynak 3 taramadır hata verirse. Aynı sorun düzelene kadar tekrar uyarmaz. Elle "test_uyari" ile denenebilir
- İmza anahtarı riski kullanıcıya anlatıldı; karar bekleniyor
- İmza anahtarı devri yapıldı (kullanıcı onayıyla): yeni 4096-bit anahtar (SHA-256 107db828…), sadece GitHub gizli ayarlarında (SIGN_KS_B64 + SIGN_KS_PASS). build.yml apksigner rotate ile eski anahtardan (02b4843d…) yeniye devir belgesi ekliyor; Android 9+ yeni anahtarı kullanıyor. build-29 (v3.3) doğrulandı. Eski anahtar artık telefona güncelleme yükleyemez (cihaz devri kurduktan sonra)
- Kullanıcı isteğiyle (Himalayas bağımlılığı): (1) 🌍 Dünya sekmesi geri geldi — bulut artık ülke şartı olmayan (e=1) ilanları da gönderiyor (açıklama 6000 karakterle sınırlı), uygulama v3.4'te ayrı sekme; Gemini bunları da çevirip kontrol ediyor. (2) Jooble + Careerjet kaynakları eklendi (JOOBLE_KEY / CAREERJET_KEY gizli ayarları yoksa atlanır). (3) JSearch'e "remote via glassdoor" araması eklendi (günlük 6 istek sınırı aynı)
- ashby:raycast 3 taramadır 404 (sağlık uyarısı #2 açtı) → sources.json'dan çıkarıldı

### 2026-12-22 — kullanıcı: "bazı ilanlar birden fazla kez görünüyor"
- Sebep 1: Şirketler aynı işi ülke ülke ayrı ilan açıyor ("AE - Spain / - Netherlands", "(Texas)/(Arizona)"); Jobgether aynı ilanı Estonya/Bulgaristan/BAE… için tekrar yayınlıyor
- Sebep 2 (filtre açığı): ülke listesi eksikti (Estonya, Bulgaristan, Hong Kong, Tayland, Avrupa…) → bu ülkelere bağlı ~240 ilan yanlışlıkla 🌍 Dünya'ya düşüyordu (Dünya 605 → ~352)
- Düzeltme: elig.py + Elig.java'da ülke listesi genişletildi; başlıkta başka ülke/bölge/eyalet → elenir; başlıkta Türkiye → 🇹🇷. "Europe/Europe Only" artık ülke şartı sayılıyor; EMEA dünya geneli kalıyor. Python–Java 884 ilanda birebir aynı sonuç (javac ile test)
- Şirket adı birleştirme: "Cerby, Inc." = "Cerby" (dk için normc)
- Uygulama v3.5: DB sürüm 4 → telefondaki 🌍 ilanlar yeni kurallarla yeniden kontrol edilir
- 2026-12-22: Kullanıcının listesi incelendi. Şirket tohum listesine çağrı merkezi (Foundever, Concentrix, Teleperformance, Transcom, TTEC, SupportYourApp, ModSquad, 5CA, TaskUs, Majorel/Webhelp, Konecta, Alorica…) ve yapay zekâ/dil şirketleri (Welocalize, OneForma, Clickworker, CrowdGen, micro1…) eklendi. Workday kullananlar bulunamayabilir → haftalık raporda kontrol et
- JSearch: arama sırası her gün dönüyor, bir arama en fazla 3 sayfa (Glassdoor araması da sıra alsın; 21.12'de 'via glassdoor' 1 ilan getirdi, o da LinkedIn yayıncılı)

### Gelecek hafta kontrol et (kullanıcıya söz verildi)
- JSearch "remote via glassdoor" gerçekten Glassdoor yayıncılı ilan getirdi mi? Getirmediyse kaldırmayı ve yerine daha verimli bir arama koymayı öner
- Yeni bulunan şirket sayfaları (Teleperformance, TTEC, SupportYourApp, Alorica, Sutherland) 🇹🇷 ilan getirdi mi? Bulunamayan 22 şirket (çoğu Workday olabilir) → gerekirse Workday desteği öner
- JOOBLE_KEY gizli ayarı taramaya ulaştı mı (log'da *** görünmeli)? Jooble ilan getiriyor mu?
- Careerjet: (güncellendi 22.12) kullanıcı devam etti; yayıncı sitesi alikyya88-boop.github.io kabul edildi, GitHub Pages (docs/index.html) yayında, CAREERJET_KEY eklendi. 22.12'de API 403 veriyordu (muhtemelen hesap onayı bekleniyor)
- ashby:deel 404 sürüyor mu (sağlık uyarısı 3. hatada açılır) → ölü ise çıkar
- 🌍 Dünya sekmesi sayısı ve yanlış eleme var mı (Europe/EMEA kararları)
- 2026-12-22: Jooble çalışıyor (anahtar eklendi, ilk taramada 92 ilan) ama uzaktan olmayan ilanlar geliyordu (metinde 'remote support' vb.) → Jooble/Careerjet için strict_remote: başlık/konumda uzaktan ya da metinde net ifade. Örnekte 92→39. Bazı '... - Turkey' başlıklı muhtemel uzaktan ilanlar da eleniyor (bilinçli tercih: yanlış ilan yerine eksik ilan). Careerjet 403: yayıncı hesabı onay bekliyor olabilir → haftalık kontrol
- 2026-12-22: Tekrar kontrolü: aynı anahtar/link/şirket+başlık 0. Bulunan tek gerçek tekrar Türkçe harf farkıydı ('DOĞA İNSAN' vs 'Doğa İnsan', Jooble + yenibiriş) → norm() Türkçe harfleri ve büyük/küçük farkını birleştiriyor, şirket ekleri (Ltd. Şti. vb.) atılıyor. Jobgether'in şirket adını gizlediği kopyalar birleştirilemiyor (bilinen sınır)

### 2026-12-23 — kullanıcı: "bu ilan kriterlere uyuyor mu" (Jooble, Esenyurt bebek bakıcısı)
- Sebep: metindeki "Home office çalışmaktayım" (ilanı veren kişi) strict_remote'taki "home office" kalıbına uyuyordu
- Düzeltme (cloud_scan.py): ev işleri (bakıcı, dadı…), ilan sahibinin kendisinin evden çalışması, "uzaktan değildir", haftanın belli günleri ofis ve yan hak olarak geçen home office artık uzaktan sayılmıyor. Eldeki 40 Jooble ilanından 9'u elendi (hepsi uzaktan değil), 31'i kaldı. Ev işi / ilan sahibi / "uzaktan değildir" kuralları JSearch'te de geçerli
- Aynı yerde kaçırma hatası: Jooble aranan kelimeyi <b> içine aldığı için "remote  position" çift boşluklu geliyor ve kalıba uymuyordu → boşluklar birleştiriliyor. Sonraki taramada Jooble sayısına ve yeni gelenlerin gerçekten uzaktan olup olmadığına bak (açık iş 6)

- Yayın sonrası tarama (23:12 UTC): bakıcı ilanı gitti; Jooble 42 ilan. Boşluk düzeltmesi 14 yeni ilan getirdi, 5'i tam uzaktan değildi (Uber, Hasbro, 2 Carrier, Vodafone) → ofis günü/oranı, "uzaktan çalışma kiti" ve "flexibility/opportunity to work remotely" kalıpları da eklendi

### 2026-12-23 — kullanıcı: "iş ilanı metinleri eksik gibi"
- Sebep: cloud_scan.py metinleri kesiyordu (🌍 6000, 🇹🇷 12000 karakter); 336 Dünya ilanının 208'i kesikti → sınır kaldırıldı (60000 sadece güvenlik için)
- Aynı ilanın kısa (Jooble) ve tam metinli kopyası varsa artık tam metinli olan gösteriliyor
- Jooble servisi sadece ~280 karakterlik parça veriyor, sayfasını otomatik okumak kullanım şartlarına aykırı → bilinen sınır
- Telefonda kayıtlı eski ilanların metni yenilenmez (kullanıcı uygulama güncellemesi istemedi)

### 2026-12-22 — Bakım düzeni değişti
- Kullanıcı her şeyin claude.ai projesinde olmasını istedi. Zamanlanmış görev (trig_01Rjd38a2WdAnkNBjb5BYe4d) projeye taşınamıyor ve her hafta ayrı oturum açıyordu → KAPATILDI (silinmedi).
- (GEÇERSİZ, 22.12 aynı gün değişti) send_later zinciri iptal edildi. GÜNCEL DÜZEN: projedeki "Uzaktan İş bakımı (pazar ve perşembe)" zamanlanmış görevi, her pazar ve perşembe 11:37 İstanbul, kendiliğinden tekrarlar. Yeni hatırlatma/görev KURMA. Talimat: docs/BAKIM_TALIMATI.md
- Kullanıcıya önerildi: tüm repoyu projeye GitHub ile bağlamak (Sync elle)

## 2026-12-24 (perşembe bakımı)

### Sayılar (düzeltme sonrası tarama, 08:48 UTC)
- 🇹🇷 **317** (22.12'de ~300) · 🌍 **256** (22.12'de ~370; bu bakımdan hemen önce 322) · aday 4 · tekrar ayıklanan 54
- 🇹🇷 kaynakları: Himalayas 168 · LinkedIn 84 · Jooble 35 · Indeed 12 · Jobgether/Lever 10 · Jobicy 5
- JSearch bu ay 87/190; denetim için ek istek harcanmadı (bu hafta 0/8)
- Son 7 gün: Bulut tarama ve Build APK çalışmalarının hepsi başarılı, 6 saatlik düzen aksamamış

### Bulunan ve düzeltilenler
- **🌍 Dünya'nın %22'si (322'nin 72'si) aslında tek ülkeye/bölgeye bağlıydı** (Ohio, Atlanta, "Remote-United-States", Americas, Montréal, Zürih, "Anywhere in India"…). Sebep: yer adı listede yoksa metindeki "global/international" sözü ilanı dünya geneli yapıyordu. Yer listesi genişledi; tanınmayan yer adı artık dünya geneli sayılmıyor (belirsiz olur). elig.py = Elig.java, 664 örnekte fark 0
- Siteler arası tekrar: RSS başlığı "İş at Şirket" ayrılmıyordu → 7 gerçek tekrar. "&amp;" yazan başlıklar düzeldi
- JSearch'te uzaktan olmayan 4 ilan ("uzaktan destek/iletişim/izleme", "hibrid") elendi; saklanan eski ilanlara da yeni kural uygulanıyor
- Kopyalar birleşirken Türkiye olan kopyanın konumu/linki korunuyor (Türkiye etiketi Atlanta konumuyla görünebiliyordu)
- "İzmir/İstanbul" büyük İ ile yazılınca tanınmıyordu → düzeldi
- Ölü kaynaklar çıkarıldı: greenhouse:coursera (3 tarama 404), ashby:deel (19 tarama 404). Uyarı #3 ve #8 kapatıldı
- Uygulama **v3.6 (build-32)**, imza yeni anahtarla doğrulandı: Ayarlar'da sürüm numarası (söz verilen iş), 15.000 karakterden uzun ilanların sonu da çevriliyor, telefondaki 🌍 ilanlar yeni kuralla yeniden kontrol ediliyor. Telefonda denenmedi (yalnızca derleme ve imza doğrulandı)

### Açık işlerin cevapları
- **Careerjet:** 403'ün sebebi belli: "Unauthorized access from IP …". Servis kayıtlı olmayan internet adreslerini reddediyor; GitHub'ın adresi her taramada değişiyor. Onay beklemek çözmez. Kullanıcı onayıyla kapatıldı
- **Glassdoor araması:** 23.12'de 16 yeni ilan getirdi ama hiçbiri Glassdoor yayıncılı değil (LinkedIn 36, eleman.net 1; o günün tüm aramaları). Arama işe yarıyor, Glassdoor kaynağı gelmiyor → kalsın
- **Yeni şirket sayfaları:** Teleperformance, TTEC, SupportYourApp, Alorica, Sutherland 🇹🇷 ilan getirmedi. Keşiften 🇹🇷 getirenler: EverAI 2, Dataroid 1
- **Jooble:** 35 ilan, 23.12 sıkılaştırmasından sonra listede açık bir yanlış görülmedi (metinler kısa parça, kesin değil)

### Sunulan fikirler (24.12 kullanıcı ikisini de ve Careerjet'in kapatılmasını onayladı → YAPILDI)
1. **Himalayas'ın dünya geneli araması:** genel liste 3000 ilanda kesiliyor, 🌍 için sadece son ~1,2 günü görüyoruz. API'nin `worldwide=true` filtresiyle 15 günün tamamı taranabilir. Kolay (himalayas_tr benzeri), ücretsiz
2. **Türkiye'den işe alan ~35 yabancı şirketi keşif listesine ekle:** github.com/dpdev69/turkiye-remote-sirketler (veri CC BY 4.0, atıf: Göçmeden). Bizde olmayanlar: Metabase, DuckDuckGo, n8n, ClickHouse, Paddle, Sticker Mule, Time Doctor, Udacity… Kolay

### Onay sonrası yapılanlar (aynı gün, tarama 09:44 UTC: 🇹🇷 312 · 🌍 607)
- Himalayas 🌍 araması eklendi: 15 günün tamamı, 397 ilan. Üç Himalayas taraması artık tek sıradan geçiyor (saniyede 1 istek); önceki denemelerde sayı 185 ile 395 arasında oynuyordu
- 35 şirket eklendi, 21'inin kariyer sayfası bulundu. İlk sonuç: EWOR 6 🇹🇷 (hepsi "kurucu ortak" programı, klasik iş değil), Growe Talents 9 🌍, ClickHouse, Udacity, Enveritas 1'er 🌍
- Careerjet kodu, iş akışı ayarı ve tanıtım sayfasındaki adı kaldırıldı; uyarı #4 kapatıldı. CAREERJET_KEY gizli ayarı duruyor (dokunulmadı, kullanılmıyor)

### Sonraki bakımda kontrol et
- Jooble sayısı aynı gün 42 → 26 → 25 → 30 oynadı (kod değişmedi, servis farklı sonuç veriyor). Düşük kalırsa incele
- 🌍 sayısı ~600 civarında mı; Himalayas 🌍 ilanlarında tek şirket (micro1) çok mu yer kaplıyor; yeni kural gerçek dünya geneli ilanı eliyor mu ("Belirsiz" sütunu)
- Konumu boş RSS ilanları (63 adet) sadece metindeki "global/international" ile 🌍 sayılıyor; WWR her ilana "Anywhere in the World" yazıyor (ör. ABD'ye özel satış işleri) → en zayıf nokta

## 2026-12-27 (pazar bakımı)

### Sayılar (düzeltme sonrası tarama, 08:46 UTC)
- 🇹🇷 **603** (24.12: 312) · 🌍 **450** (24.12: 607; bugün düzeltmeden önce 491) · aday 4 · tekrar ayıklanan 96
- 🇹🇷 kaynakları: Himalayas 428 (24.12: 168) · LinkedIn 104 · Jooble 26 · Indeed 22 · Jobgether/Lever 9 · Jobicy 4
- JSearch bu ay 105/190; ek istek harcanmadı (bu hafta 0/8). 24.12'den beri 12 zamanlı taramanın hepsi başarılı, ulaşılamayan kaynak ve açık uyarı yok
- **🇹🇷 neden ikiye katlandı:** Himalayas'ın Türkiye araması 24.12 sabahına kadar 14 sayfada bitiyordu, aynı gün öğleden beri 85 sayfa geliyor (kod değişmedi, servis tarafı; sebebi bilinmiyor). Yeni gelenlerin çoğu Türkiye'nin de adı geçen, onlarca-yüzlerce ülkeye açık ilanlar (Mercor 40, Canonical 23)

### Bulunan ve düzeltilenler
- **Yanlış 🌍 ilanlar:** konumu boş/"Remote" olan ilan, metinde "global leader", "customers worldwide" gibi şirket tanıtımı geçince dünya geneli sayılıyordu. Artık işe alım/çalışma yeri sözü gerekiyor ("work from anywhere", "we hire globally", "remote (global)"); başlıkta EMEA/worldwide da yeter. ~50 ilan 🌍'dan çıktı. "Real Work From Anywhere" sitesi yalnızca yer şartsız ilan topladığı için boş konumu "Anywhere" sayılıyor. elig.py = Elig.java, 1166 örnekte fark 0
- **Uzun konumlar:** 351 🇹🇷 ilanın konumunda ülkeler tek tek yazıyordu (2500 harfe kadar) → "Türkiye ve 150 ülke daha"
- Uzaktan olmayan 2 ilan elendi ("Remote: No", "uzaktan çalışmayı düşünmüyoruz")
- Uygulama **v3.7 (build-33)**, imza doğrulandı: yeni 🌍 kuralı + telefondaki eski uzun konumlar kısalıyor. Telefonda denenmedi

### Sunulan fikirler (27.12 kullanıcı ikisini de onayladı → YAPILDI, v3.8)
1. **RemoteJobs.org kaynağı:** ücretsiz, anahtarsız servis; `https://remotejobs.org/api/v1/jobs?country=TR&limit=50` Türkiye'ye açık ilanları veriyor (denendi, çalışıyor). Şart: uygulamada siteye görünür link. Bazı ilanlar bizde zaten var; ilanlar en az 72 saat gecikmeli. Kolay
2. **Uygulamada arama kutusu + "Türkiye'ye özel" süzgeci:** 600 ilan içinde kelimeyle arama ve onlarca ülkeye açık ilanları gizleyebilme. Orta

### Onay sonrası yapılanlar (aynı gün, v3.8 / build-34)
- **RemoteJobs.org** eklendi (`remotejobs_org()`). 15 günde 57 kayıt; "Türkiye" yazan 5, çoğu WWR ile aynı ilanlar. "Anywhere in the World" etiketini ABD'ye özel ilanlara da koyuyor (Dropbox, Okta TS/SCI) → o etiket tek başına yetmiyor, metinde de yazmalı. Ücretsiz kullanım şartı: ilan ekranında "Powered by RemoteJobs.org" bağlantısı (kaldırma)
- **Arama kutusu** her sekmede: başlık (çeviri + orijinal), şirket, konum; Türkçe harf ve büyük/küçük harf farkı yok. **"Türkiye'ye özel"** düğmesi 🇹🇷 sekmesinde: konumunda başka ülke de yazan ilanları gizler (603 → 234), seçim hatırlanır. Kod: `Filter.java`
- Dar ekranda "Uzaktan İş" başlığı üç satıra bölünüyordu → düzeldi
- Ekranlar gerçek ilanlarla bilgisayarda denendi (Robolectric, yalnızca `claude/project-thread-igbxpd` dalında); telefonda denenmedi

### Sonraki bakımda kontrol et
- RemoteJobs.org kaç yeni ilan getiriyor (WWR kopyaları dışında); çok azsa kullanıcıya kaldırmayı sor
- WWR'nin "Anywhere in the World" etiketi de aynı sebeple zayıf
- Himalayas 🇹🇷 ~430'da kalıyor mu, yine 14 sayfaya düşer mi (günlükte "farklı kayıt" ve "son sayfalar eski/tekrar" yazıyor)
- Yeni 🌍 kuralı gerçek dünya geneli ilan kaçırıyor mu ("Belirsiz" sütunu); Invisible Technologies 106 ilanla 🌍'nın dörtte biri
- İşverenin yanlışlıkla "uzaktan" işaretlediği işler var (temizlik, özel güvenlik; 3 ilan); çoğalırsa kural eklenebilir

## 2026-12-31 (perşembe bakımı)

### Sayılar (düzeltme sonrası tarama, 08:44 UTC)
- 🇹🇷 **595** (27.12: 603; bugün düzeltmeden önce 370) · 🌍 **368** (27.12: 450; düzeltmeden önce 278) · aday 9 · tekrar ayıklanan 116
- 🇹🇷 kaynakları: Himalayas 381 · LinkedIn 125 · Jooble 34 · Indeed 27 · RemoteJobs.org 7 · Jobgether/Lever 6 · Jobicy 4
- JSearch bu ay 129/190; ek istek harcanmadı (bu hafta 0/8). 27.12'den beri 16 zamanlı taramanın hepsi başarılı

### Bulunan ve düzeltilenler
- **Himalayas taraması yarıda duruyordu (27.12'deki "14 sayfa / 85 sayfa" sorusunun cevabı):** sonuçlar tam tarih sıralı değil; kod üst üste 3 eski sayfa görünce duruyordu. Sayı bir taramadan diğerine 601 ↔ 340 oynuyordu. Artık liste bitene kadar okunuyor (🇹🇷 79 sayfa/391 ilan, 🌍 51 sayfa/262 ilan). 🌍'nın 27.12'ye göre kalan düşüşü Himalayas'ta ilanların 15 günü doldurmasından (Invisible Technologies 106 → 42)
- Yarı ofis/saha işi 6 ilan elendi ("saha ve uzaktan", "Cumartesi: Uzaktan", "uzaktan denetim/eğitim" sözü işin konusu)
- FOSS Jobs 5 taramadır cevap vermiyordu → çıkarıldı, uyarı #9 kapatıldı. Recruitee sayfaları bir kez 503 verdi, sonraki taramada düzeldi
- Uygulama **v3.9 (build-35)**, imza doğrulandı: yalnızca http/https bağlantı açılıyor (denetim kuralı 10), FOSS Jobs yedek listeden de çıktı. Telefonda denenmedi; geri alma: build-34
- `tools/test_scan.py`: iki hatanın geri gelmesini yakalayan test (düzeltmeden önce kalıyor, sonra geçiyor). cloud_scan.py değişince çalıştır
- Gizli anahtar taraması: repoda açık API anahtarı bulunmadı

### Sunulan fikirler (31.12 kullanıcı istemedi: 1 yapılmayacak, 2 "şimdilik" eklenmeyecek)
1. **Dil etiketi ve süzgeci:** Almanca, Fransızca, Hollandaca gibi dil isteyen ilanlarda kartta "🗣 Almanca gerekli" yazsın, istenirse gizlensin. Bugün 370 🇹🇷 ilanın 48'inin yalnızca başlığında başka dil adı geçiyordu. Orta
2. **"Bu şirketi gizle":** ilan ekranında tek dokunuşla o şirketin bütün ilanları gizlensin, Ayarlar'dan geri alınsın. Canonical 53, Mercor 37 🇹🇷 ilanla listeyi dolduruyor. Kolay-orta

### Sonraki bakımda kontrol et
- 🇹🇷 sayısı artık taramadan taramaya oynamıyor mu (~600)
- Ocak'ta JSearch sayacı sıfırlandı mı
- RemoteJobs.org: tek başına 7 🇹🇷 + 6 🌍 getiriyor, kalsın

## AÇIK İŞLER LİSTESİ (22.12.2026 itibarıyla — bakım sohbeti kapatıldı, her şey buraya devredildi)
Bakım: Eski zamanlanmış görev KAPALI; send_later hatırlatması İPTAL. Projedeki görev her pazar ve perşembe 11:37'de çalışır (docs/BAKIM_TALIMATI.md). İlk çalışma 24.12.2026'da yapıldı.

Kontrol edilecekler:
1. (BİTTİ 24.12) Careerjet kullanıcı onayıyla kaldırıldı. Tekrar önerme.
2. (BİTTİ 24.12) "remote via glassdoor": Glassdoor yayıncısı yok ama yeni ilan getiriyor, kaldı.
3. Yeni bulunan şirket sayfaları (Teleperformance, TTEC, SupportYourApp, Alorica, Sutherland + Toptal, Appen, RWS, TELUS Digital, Insider, Trendyol…) 🇹🇷 ilan getiriyor mu? Bulunamayan ~22 şirket (Foundever, Concentrix, Transcom, 5CA, TaskUs, Welocalize, OneForma, Clickworker…) için Workday desteği gerekebilir → öner.
4. (BİTTİ 24.12) ashby:deel ve greenhouse:coursera çıkarıldı.
5. (24.12 ve 27.12'de kurallar değişti) 🌍 Dünya sekmesi: yeni ülke/başlık kuralı yanlış ilan eliyor mu (Europe ve EMEA kararları; "AI Technical Mentor (US, Canada, Europe, MENA, APAC)" gibi çok bölgeli ilanlar başlık kuralıyla eleniyor — gerekirse düzelt).
6. Jooble sıkı filtresi: "... - Turkey" başlıklı, muhtemelen uzaktan ama metinde açıkça yazmayan ilanlar eleniyor. Kayıp çoksa filtreyi gevşetmeyi değerlendir.
7. (BİTTİ 24.12) Ayarlar ekranında sürüm numarası var (v3.6).
8. Jobgether, şirket adını gizleyerek yeniden yayınladığı ilanlar yüzünden ara sıra aynı iş iki kez görünebilir (bilinen sınır, çözüm yok).
9. Kullanıcı 3.9'u (build-35) kurdu mu bilinmiyor; kurunca sürüm ⚙ Ayarlar ekranının altında yazar.

Reddedilen / tekrar önerme: yeni ilan bildirimi; başvuru takibi aşamaları ve hatırlatma; dil etiketi/süzgeci (31.12); "Bu şirketi gizle" düğmesi (31.12, "şimdilik" istemedi: kendisi sormadıkça açma).

## 31.12.2026 — Sanal telefon testi eklendi
- Çökme yok (6 durum). Ulaşılan ekranlar: ana ekran ve Ayarlar. İlan ayrıntısı ekranı DENENMEDİ. İlk denemede uygulama açılmadı görünüyordu; bekleme eklenince açıldı (sebep kesinleşmedi, büyük olasılıkla yavaş sanal telefon).
- Bulgu (v3.10'da düzeltildi): internet yokken "Şu an Türkiye'yi açıkça yazan yeni ilan yok" yazıyor; internet olmadığı söylenmiyor.
- Bulgu (küçük, v3.10'da düzeltildi): %200 yazı boyunda başlık "Uzaktar" diye kesiliyor, "Türkiye" ve "Başvuru" sekmeleri harften bölünüyor.

## 31.12.2026 — v3.10 (versionCode 31), kullanıcı onayıyla
- İnternet yokken durum satırı ve boş liste bunu açıkça söylüyor (Engine.noNet, isOffline).
- Aynı yerde bulunan hata: internetsiz deneme "son yenileme" sayılıyordu; internet gelince uygulama 3 saat kendiliğinden yenilemiyordu. Artık başarısız deneme sayılmıyor (lastRefresh ve lastAts yazılmaz).
- Üst satır ve sekme yazıları telefonun yazı boyuyla en çok 1,3 kat büyüyor (Ui.capSize); ilan yazıları tam büyür.
- Yayından önce sanal telefonda 6 durumda denendi, çökme yok.
