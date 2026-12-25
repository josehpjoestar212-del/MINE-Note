# Changelog

## 2.0.7 (versionCode 27)
- Prepared the full-featured V2 release line with versionName 2.0.7.
- Used versionCode 27 to keep Android upgrade ordering above the existing versionCode 26 installation.
- Retained media, PDF, reminder, backup/export, Material You, and four-language features from the current V2 source.
- Kept minSdk 23, targetSdk 36, the existing package identifier, and GPL-3.0 license.
- Build and signature checks are required before publication; Android 6–17 device compatibility is not fully verified.

## 2.6.0 (versionCode 25)
- Sistem/Açık/Koyu tema seçimi ve kalıcı `theme_mode` tercihi eklendi; sistem
  değişiminde `uiMode` callback ile tema yenileniyor.
- Material You diyalogları, tema uyumlu ham widget'lar, yuvarlak giriş alanları,
  blok kartları ve kontrast düzeltmeleri uygulandı.
- API 31+ dinamik renk ve tüm sürümlerde manuel vurgu renkleri korundu.
- Basit mod yalnızca temel blok seçimlerine izin verir; gelişmiş bloklar mevcut
  içerikleri koruyarak salt okunur gösterilir. Kapsamlı mod tüm blokları açar.
- Eski `file` medya anahtarları ve legacy yapılacak metinleri düzeltildi;
  yeni eklenen medyanın yetim temizlik yarışına karşı koruma süresi eklendi.
- Ayarlar renk seçimi kaydırıcısız ızgaraya alındı; bölüm başlıkları, mod düğmesi
  ve gelişmiş blok başlıkları tema paletine bağlandı.
- Uygulama simgesi paylaşılan Material You görselle değiştirildi; toolbar FAB’ları,
  giriş alanları, seçim kontrolleri ve liste metinleri MD3 standardına bağlandı.
- Bağımsız inceleme bulguları giderildi. Derleme, `aapt2` sürüm/SDK ve imza
  doğrulaması başarılı. Android 16 cihazda açık/koyu/sistem teması, diyalog
  temaları, manuel mavi vurgu, basit/kapsamlı geçişi, salt okunur PDF ve eski
  `file` medya anahtarlı ZIP içe aktarma, yeni simge ve MD3 toolbar/liste
  kontrolleri test edildi; FATAL/ANR yok. Android 6–15/17 test edilmedi.

## 2.5.0 (versionCode 24)
- JSON/ZIP içe aktarma arka plana alındı; büyük dosyalarda streaming ve sınırlı
  bellek kullanımı iyileştirildi.
- ZIP işleme sınırları, Base64 medya ekleri, transaction/rollback ve atomik ek
  yazımı eklendi (`BackupManager.java`).
- Bozuk/uyumsuz girdilerde mevcut veriyi koruyan hata yönetimi ve anlaşılır
  mesajlar güçlendirildi; path traversal ve yetkisiz yol yazımı engellendi.
- Veri kaybına yol açabilecek sessiz fallback kaldırıldı; atomik kayıt, ID/path
  güvenliği ve eski ek referanslarının korunması düzeltildi.
- Markdown/HTML/PDF dışa aktarma kodlaması ve büyük PDF bellek tahmini
  iyileştirildi; açıkça boş blok listesi korunuyor.
- Test: derleme/imza ve `aapt2` sürüm/SDK doğrulaması başarılı. Android 16
  cihazda geçerli JSON/ZIP içe aktarma, medya blokları, JSON dışa aktarma,
  bozuk JSON/ZIP, eksik ek, path traversal ve boş blok listesi doğrulandı.
  Hatalı girdilerde anlaşılır hata mesajı gösterildi; boş not açıldı.

## 2.4.0 (versionCode 23)
- Ses/video seçiminde container, track, codec ve cihaz decoder bilgisi incelemesi eklendi.
- `MediaExtractor` ve `MediaPlayer.prepareAsync()` ile desteklenmeyen/bozuk medya dosyalarında anlaşılır hata yönetimi sağlandı; uzantıya göre destek varsayılmıyor.
- Geçici ek kopyaları doğrulama ve commit akışına bağlandı; destroysonrası callback, yetim dosya ve stale `.tmp` temizliği güçlendirildi.
- Çoklu video bloklarında oynatma kaynaklarının sayfa geçişi/arka plan/destroy sırasında durdurulması eklendi.
- HTML video çıktısı ve HEIC/HEIF/AVIF uzantı koruma düzeltmeleri yapıldı.
- Test: derleme/imza; Android 16 cihazda OPUS oynatma/ilerleme/durdurma ve MP4/H.264/AAC blok/MediaController smoke testleri. Son derlemenin cihaz kurulumu ve Android 6–15/17, bozuk dosya, ZIP regresyonu doğrulanmadı.

## 2.3.0 (versionCode 22)
- SAF ile PDF seçme, kalıcı ek kopyası ve PDF blok türü eklendi.
- Uygulama içi sayfa görüntüleyici: gezinme, zoom/kaydırma ve kolay kapatma.
- Metin notu, vurgu, altını çizme ve serbest çizim açıklamaları normalized
  koordinatlarla not JSON'unda kalıcı saklanır.
- Açıklamalı PDF dışa aktarma eklendi; çıktılar rasterize sayfalardır. Büyük
  PDF'lerde bellek bütçesine göre sayfa çözünürlüğü küçültülür veya işlem reddedilir.
- PDF ekleri mevcut JSON/ZIP yedekleme ve yetim ek temizliği kayıtlarına bağlandı.
- Android 6–9 için `setTextCursorDrawable` API 29 kontrolü eklendi.
- Test: derleme/imza; Android 16 cihazda PDF seçme, iki sayfa render/zoom,
  dört açıklama türü, kalıcılık ve açıklamalı PDF dosya yapısı smoke testleri.
  ZIP/PDF içe-dışa aktarma akışı statik incelendi; ayrı cihaz testi yapılmadı.

## 2.2.0 (versionCode 21)
- Blok metadata ve Markdown/HTML kodlama merkezi `BlockRegistry` / `BlockCodec`
  üzerinden yönetiliyor; ses bloğu ve ek dosya işlemleri bu yapıya eklendi.
- Sistem konuşma tanıma ile sesli yazma, manuel ses kaydı, kompakt oynatıcı,
  duraklatma/seek ve SAF ile ses dosyası ekleme eklendi.
- Fotoğraf/video seçici gerçekten açılarak SAF ile kalıcı medya ekleme sağlandı;
  URI izni ve eski cihaz fallback'i düzeltildi.
- Genel içe aktarmada ZIP imza algılaması eklendi.
- `minSdk=23`, `targetSdk=36`; yalnızca `RECORD_AUDIO` izni kullanılır.
- Test: derleme/imza ve Android 16 cihaz smoke testleri; Android 6–15/17 ve
  farklı dosya yöneticileri tam doğrulanmadı.

## 2.0.0 (versionCode 13)
- `minSdk` 29'dan 23'e indirildi; Android 6+ uyumluluğu hedeflendi.
- Android 13+ geri navigasyon callback'i reflection ile güvenli hale getirildi.

## 1.0.11 (versionCode 12)
- Hakkında ekranındaki sürüm bilgisi artık PackageManager'dan okunuyor; kurulu
  sürümle birebir gösterilir (sabit "v1.0.9" metni kaldırıldı).
- Görünüm ayarı değişince (koyu tema, vurgu rengi) ekran artık sıfırlanmıyor:
  mevcut ekran, açık defter/not ve gezinme bağlamı korunur; `recreate()`
  yerine yerinde görünüm yenileme (`buildUi` + `restoreScreenState`) kullanılır.
- Yedek dosya adları marka standardına alındı: `mine-notes-backup.json` /
  `mine-notes-backup.zip`; eski `notecraft-*` adlı yedeklerin içe aktarma
  desteği korundu.
- Gerçek cihazda doğrulandı: sürüm gösterimi, tema değişiminde ekranın
  Ayarlar'da kalması ve dışa aktarma varsayılan adı.

## 1.0.10 (versionCode 11)
- Marka: "MINE Notes" → "MINE Note" (görünen ad, uygulama içi metinler, dokümanlar).
- Paket kimliği `com.buddyapps.minenotes` olarak korundu (karar: mevcut kurulum
  uyumluluğu için). Dahili tanımlayıcılar (`notecraft` veri klasörü, yedek formatı)
  uyumluluk için korundu.
- Açık kaynak hazırlığı: README.md, LICENSE (GPL-3.0), .gitignore, CHANGELOG.md.

## 1.0.9 (versionCode 10)
- Marka geçişi: "YOU NOTE" → "MINE Notes"; paket kimliği
  `com.buddyapps.notecraft` → `com.buddyapps.minenotes`.
- İkon dosyası `ic_mine_notes.xml` olarak yeniden adlandırıldı; açılış ekranı yoktur.

## 1.0.8 (versionCode 9)
- Çöp kutusu: silinen notlar 5 gün saklanır; not başına geri yükleme, onaylı
  manuel temizleme, süre dolunca otomatik silme (uygulama açılışında).
- Güvenli yetim ek temizliği: herhangi bir not JSON'u bozuksa temizlik iptal olur.
- Türkçe duyarlı arama (`İ/ı`); yazım denetimi URL/e-posta/"1,000" bozmaz.
- Uygunsuz içerikli sürpriz düğmesi ve ölü kod kaldırıldı.
- `allowBackup=false`; `READ_EXTERNAL_STORAGE` kaldırıldı; ZIP içe aktarım
  sayımı ve yol traversal koruması düzeltildi.

## 1.0.7 (versionCode 8)
- Metin/karşılaştırma bloklarının beyaz zemin sorunu düzeltildi (koyu temada okunur).

## 1.0.6 (versionCode 7)
- Minimum sürüm Android 10 (API 29).
- Foto/video: "Görsel ekle" seçeneği fotoğraf ve video alıyor; video blokları
  oynatıcıyla görüntülenir ve dışa aktarımda korunur.

## 1.0.5 (versionCode 6)
- Sayfa geçişleri ve listelere animasyon; üç easter egg; görsel cilalar.

## 1.0.4 (versionCode 5)
- Editör üst çubuğu sadeleştirildi (Bitir/Düzenle + "⋯" menüsü); metin alanı
  doğrudan başlık altından başlar.

## 1.0.3 (versionCode 4)
- Editöre tek büyük "＋ İçerik ekle" düğmesi (4 büyük seçenek); metin bloğu alanı
  büyütüldü; blok renkleri düzenleme modunda kart arka planına uygulanıyor.

## 1.0.2 (versionCode 3)
- Uygulama adı/simgesi "YOU NOTE" (bölmeli defter ikonu).
- İki widget (seçili notlar / defterler); bloklara özel renk seçici;
  düzenleme/izleme modu (açılış izlemede).

## 1.0.1 (versionCode 2)
- Kritik derleme ve içe aktarma hataları düzeltildi; atomik kayıt (tmp+rename),
  kayıt hatası uyarısı, stream kapatma, büyük görsellerde örnekleme (OOM azaltma).
- Material You 3 Expressive görünüm, dinamik/özel vurgu rengi, yazım denetimi,
  ZIP yedek içe/dışa aktarma.

## 1.0.0 (versionCode 1)
- İlk sürüm: defter/not CRUD, blok tabanlı editör (metin, liste, tablo, çizim SVG,
  grafik, karşılaştırma, bağlantı, görsel), JSON/MD/HTML/ZIP dışa aktarma,
  JSON içe aktarma, koyu tema, otomatik kayıt.
