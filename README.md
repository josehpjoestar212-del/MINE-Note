# MINE Note

Bu proje tamamen benim keyfime göre yapılmış, keyfi giden bir hobi projesidir; AI desteğiyle yapılmıştır.

Android için hafif, çevrimdışı çalışan, blok tabanlı bir not uygulaması.
Metin, liste, tablo, çizim, grafik, karşılaştırma, fotoğraf/video ve bağlantı
bloklarını aynı not içinde bir arada tutar. Saf Java + Android View framework
ile yazılmıştır; üçüncü taraf kütüphane bağımlılığı yoktur (APK ~95 KB).

## Proje Hakkında

MINE Note, Android için geliştirilmiş hafif ve pratik bir not uygulamasıdır. Metin, liste, tablo, çizim, grafik, karşılaştırma ve fotoğraf/video gibi farklı içerikleri aynı not içinde bir araya getirebilir; hızlı ve kapsamlı kullanım seçenekleri sunar.

Veriler cihazda saklanır ve uygulama çevrimdışı çalışmaya odaklanır. Gereksiz bağımlılıklardan uzak, sade bir yapıda tasarlanmıştır; amacı, kullanıcının kendi notları üzerinde denetim sahibi olmasını kolaylaştırmaktır.

## Temel özellikler

- **Karma içerik blokları**: paragraf, başlık, madde/numaralı/yapılacak listesi,
  alıntı, tablo, karşılaştırma, bağlantı, ayırıcı, fotoğraf/video, çizim (SVG),
  grafik (çubuk/çizgi/pasta) — hepsi aynı notta sıralanabilir ve taşınabilir.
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

- En düşük: Android 10 (API 29) — Hedef SDK: 36.

## Kurulum

1. [Releases](../../releases) sayfasından en son APK'yı indirin
   (örn. `MINE-Note-v1.0.10.apk`).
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

- Uygulama Android izinlerinden **hiçbirini istemez** (INTERNET dahil); ağ
  bağlantısı kuran kod yoktur. Bağlantı blokları yalnızca kullanıcının tarayıcısını
  açar (`ACTION_VIEW`).
- Üçüncü taraf SDK, analiz/telemetri/reklam kütüphanesi içermez (projede hiç
  harici bağımlılık yoktur).
- Tüm veriler uygulamanın özel, cihaz içi depolama alanındadır; `allowBackup=false`
  ile sistem yedeklerine dahil edilmez.
- Kaynak kodda API anahtarı, parola veya kişisel bilgi bulunmadığı bağımsız
  taramayla doğrulanmıştır.

## Bilinen sınırlamalar

- Android 15/16'da kenardan kenara ekran (edge-to-edge) boşluk yönetimi tam değildir.
- Tahmin edici geri hareket (predictive back) için modern callback kullanılmaz;
  klasik `onBackPressed` çalışır.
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
