# MINE Note

Bu proje tamamen benim keyfime göre yapılmış, keyfi giden bir hobi projesidir; AI desteğiyle yapılmıştır.

Android için hafif, çevrimdışı çalışan, blok tabanlı bir not uygulaması.
Metin, liste, tablo, çizim, grafik, karşılaştırma, fotoğraf/video, ses, PDF ve bağlantı
bloklarını aynı not içinde bir arada tutar. Saf Java + Android View framework
ile yazılmıştır; üçüncü taraf kütüphane bağımlılığı yoktur.

## Proje Hakkında

MINE Note, Android için geliştirilmiş hafif ve pratik bir not uygulamasıdır. Metin, liste, tablo, çizim, grafik, karşılaştırma ve fotoğraf/video gibi farklı içerikleri aynı not içinde bir araya getirebilir; hızlı ve kapsamlı kullanım seçenekleri sunar.

Veriler cihazda saklanır ve uygulama çevrimdışı çalışmaya odaklanır. Gereksiz bağımlılıklardan uzak, sade bir yapıda tasarlanmıştır; amacı, kullanıcının kendi notları üzerinde denetim sahibi olmasını kolaylaştırmaktır.

## Temel özellikler

- **Karma içerik blokları**: paragraf, başlık, madde/numaralı/yapılacak listesi,
  alıntı, tablo, karşılaştırma, bağlantı, ayırıcı, fotoğraf/video, çizim (SVG),
  grafik (çubuk/çizgi/pasta) — hepsi aynı notta sıralanabilir ve taşınabilir.
- **Ses özellikleri**: sistem konuşma tanıma ile sesli yazma, manuel ses kaydı,
  kompakt oynatıcı/seek ve SAF ile ses dosyası ekleme.
- **Medya seçimi**: SAF ile fotoğraf/video seçimi ve kalıcı ek kopyası.
- **Medya codec incelemesi**: Ses/video dosyalarında container, track ve cihaz decoder bilgisi; desteklenmeyen veya bozuk dosyalarda anlaşılır hata.
- **PDF**: SAF ile PDF ekleme, sayfa gezinme/zoom ve uygulama içi görüntüleyici.
- **PDF açıklamaları**: metin notu, vurgu, altını çizme ve serbest çizim; normalized
  koordinatlarla JSON'da kalıcı saklanır. Açıklamalı PDF dışa aktarma rasterize edilir.
- **Düzenleme / izleme modu**: not izleme modunda açılır; kaydedince izlemeye
  döner. İzleme modunda bloklar taşınamaz ve kendi renkleriyle gösterilmez.
- **Blok renkleri**: her blok için uygulama vurgu renginden bağımsız arka plan rengi.
- **Defterler**: notları defterlere ayırma, taşıma, yeniden adlandırma, favoriler,
  arama (Türkçe karakter duyarlı: "istanbul" → "İstanbul" notunu bulur).
- **Çöp kutusu**: silinen notlar 5 gün saklanır; süre dolunca otomatik kalıcı
  silinir. Not başına geri yükleme ve onaylı "Çöp Kutusunu Temizle" vardır.
- **Çizim**: parmakla çizim, renk/kalınlık/silgi, geri al/yinele, SVG olarak saklama.
- **Otomatik kayıt**: yazarken 800 ms debounce + uygulama arka plana geçince
  kayıt; `.bak` yedeğiyle atomik dosya yazımı.
- **Widget'lar**: seçili notları gösteren widget ve defter listesi widget'ı.
- **Koyu tema + dinamik/özel vurgu rengi**, Material 3 Expressive tarzı yüzeyler.
- **Yazım denetimi**: çevrimdışı, kural tabanlı; URL/e-posta/sürüm numaralarını
  bozmadan öneri üretir.

## Desteklenen Android sürümleri

- En düşük: Android 6 (API 23) — Hedef SDK: 36.
- Android 6–17 uyumluluğu hedeflenir; gerçek cihaz doğrulaması Android 16 ile sınırlıdır.

## Kurulum

1. [Releases](../../releases) sayfasından en son APK'yı indirin
   (örn. `MINE-Note-v2.2.0-beta.apk`).
2. APK'yı açın; Android "bilinmeyen kaynak" uyarısı verirse bu dosyaya özel
   olarak kurulum izni verin.

Kaynaktan derlemek için: bu proje telefonda çalışan hafif bir araç zinciriyle
(`aapt2` + `javac` + `d8` + `apksigner`, Gradle yok) derlenir. Ayrıntılar
`docs/` altındaki raporlardadır. Standart bir Android Studio projesi değildir;
kaynak `java/`, kaynaklar `res/` klasörlerindedir.

## Kullanım

- **Not oluşturma**: bir defter açın, alt bardaki büyük "＋" düğmesiyle not
  ekleyin. Düzenleme modunda "＋ İçerik ekle" ile blok ekleyin.
- **Mod değiştirme**: sağ üstteki "✓ Bitir" kaydedip izleme moduna geçirir;
  "✎ Düzenle" geri döndürür. Diğer işlemler (dışa aktar, widget, silme) "⋯" menüsünde.
- **Widget**: bir notu widget'a almak için notu açıp "⋯ > Widget'a ekle/çıkar" kullanın.

## Yedekleme ve içe/dışa aktarma

- Dışa aktarma: **JSON** (tek not + tüm yedek), **Markdown**, **HTML**, **ZIP**
  (ekler ve çizim SVG'leri dahil).
- İçe aktarma: **JSON** ve **ZIP** yedekleri. İçe aktarma tekildir; aynı yedek
  iki kez yüklenmez.
- Veriler uygulamanın özel depolama alanında (`getFilesDir()/notecraft/`) düz
  JSON dosyaları olarak tutulur; biçim belgeleri `docs/` altındadır.

## Gizlilik yaklaşımı

- Mikrofon kaydı ve sesli yazma için yalnızca `RECORD_AUDIO` runtime izni istenir;
  geniş depolama izni istenmez. Medya ve ses dosyaları SAF ile seçilir.
- Sesli yazma cihazın sistem konuşma hizmetini kullanır. Çevrimdışı dil paketi
  yoksa varsayılan servis çevrimiçi çalışabilir; bu durumda ağ kullanılır.
- Üçüncü taraf SDK, analiz/telemetri/reklam kütüphanesi içermez (projede hiç
  harici bağımlılık yoktur).
- Notlar ve ekler uygulamanın özel, cihaz içi depolama alanındadır;
  `allowBackup=false` ile sistem yedeklerine dahil edilmez.
- Kaynak kodda API anahtarı, parola veya kişisel bilgi bulunmadığı bağımsız
  taramayla doğrulanmıştır.

## Bilinen sınırlamalar

- Android 15/16'da kenardan kenara ekran (edge-to-edge) boşluk yönetimi tam değildir.
- Predictive back API 33+ reflection ile kayıtlıdır; API 23–32 klasik
  `onBackPressed()` akışı kullanılır.
- Sesli yazma çevrimdışı desteği cihazın konuşma servisine ve dil paketlerine bağlıdır.
- Android 6–15/17 ve farklı dosya yöneticilerinde tam test matrisi yoktur.
- Medya doğrulaması container + `MediaPlayer.prepareAsync()` seviyesindedir; tam kod çözme her stream için garanti edilmez. 20 sn hazırlık zaman aşımı yavaş dosyaları reddedebilir.
- Açıklamalı PDF dışa aktarma, framework'ün mevcut sayfaları doğrudan kopyalayamaması
  nedeniyle sayfaları rasterize eder. Çok sayfalık büyük PDF'lerde çıktı sayfaları
  bellek bütçesine göre küçültülür; çok büyük dosyalarda dışa aktarma reddedilebilir.
- Yazım denetimi kural tabanlıdır; sözlük/nöral model içermez.
- Proje Gradle/Android Studio proje yapısı değildir; kendi derleme betiğiyle üretilir.
- Dahili klasör/tanımlayıcı adları (veri klasörü `notecraft/`, yedek formatı
  `notecraft-backup-v1`) uyumluluk için eski adını korur; kullanıcıya görünmez.

## Projenin Hikâyesi

MINE Note, günlük hayatta ihtiyaç duyulan pratik, hafif ve kullanıcı odaklı bir
not uygulaması fikrinden doğdu. Proje sahibi ürün fikrini, özellik
gereksinimlerini ve geliştirme yönünü belirledi; kodlama, düzenleme, teknik
geliştirme ve inceleme süreçlerinde [Buddy](https://github.com/ghorbelhamdi/buddy-android)
uygulaması içinde çalışan **AI agent ekipleri** görev aldı.

Geliştirme, bir lider ajan ve uzmanlaşmış çalışan ajanlardan oluşan ekiplerle,
görev paylaşımına dayalı olarak yürütüldü: gereksinim analizi ve görev dağıtımı
lider ajanda, Android altyapısı ve editör bileşenleri farklı ajanlarda, denetim
ve test raporları ayrı bir ajandaydı. Her sürüm cihazda derlenip kuruldu;
özellikler yalnızca gerçekten çalıştığı ölçüde raporlandı.

Amaç; çevrimdışı çalışabilen, az kaynak tüketen, gereksiz bağımlılıklardan
uzak ve kullanıcının verisini kendi cihazında tutan bir Android uygulaması
oluşturmaktı. AI kullanımı projenin bir parçasıdır ve açıkça belirtilir.

## Lisans

Bu proje **GPL-3.0** ile lisanslanmıştır — bkz. [LICENSE](LICENSE).
