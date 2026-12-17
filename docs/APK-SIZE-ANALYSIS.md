# MINE Note — APK Boyut Analizi (~95 KB)

Kapsam: `notecraft/build/app.apk` (95.053 bayt, versionCode 9, v1.0.8).
Yöntem: kaynak kod, derleme betiği ve APK içeriği doğrudan incelendi.
Her madde "doğrulanmış" ya da "varsayım" olarak ayrıştırılmıştır.

## APK içinde ne var? (doğrulanmış)

| Bileşen | Sıkıştırılmış boyut | Oran |
|---|---|---|
| classes.dex (tüm uygulama kodu) | 79,5 KB (172 KB ham) | ~%84 |
| Kaynaklar (7 dosya) + manifest + resources.arsc | ~9 KB | ~%10 |
| İmza (META-INF) | ~3 KB | ~%3 |
| assets / lib/ (.so) / font / medya | **yok** | %0 |

## 1. Dil ve mimari (doğrulanmış)

- Saf **Java**, Android **View/Activity** framework'ü: 13 `.java` dosyası,
  ~254 KB kaynak, ~5.000 satır. Manifest teması `Theme.DeviceDefault.NoActionBar`.
- **Kotlin, Jetpack Compose, AndroidX/AppCompat yok** (import taraması: sıfır eşleşme).
- Tüm arayüz Java koduyla kuruluyor (LinearLayout, TextView, özel DrawingView/ChartView);
  yalnızca 3 widget layout XML'i var. Material 3 Expressive görünümü
  GradientDrawable/RippleDrawable ile elle inşa edilmiş — yani kütüphane değil, kod.

Küçük olmasının ana nedeni budur: Compose/Kotlin/AndroidX tabanlı bir uygulama,
 hiçbir iş yapmasa bile runtime + derleme bağımlılıkları nedeniyle genelde 3–10 MB
 tabanla başlar. Burada taban = 0.

## 2. Harici kütüphaneler ve bağımlılıklar (doğrulanmış)

- Projede **tek bir `.jar`/`.aar` bile yok** (`find` sonucu boş).
- Derleme sınıf yolu yalnızca `android-36/android.jar` (platform API'si).
- Bunun anlamı: dependency tree, transitive kütüphaneler, metadata dosyaları,
  duplicate-class optimizasyonu gibi MB'lar getiren katmanların tamamı mevcut değil.

## 3. Kullanılan Android yerleşik API'leri (doğrulanmış)

Uygulamanın "kapsamlı" özellikleri platformun hazır parçalarıyla kurulmuş:

- Veri: `org.json` (platformda gömülü), `SharedPreferences`, `java.util.zip` (ZIP yedek)
- Depolama: `getFilesDir()` içinde düz JSON dosyaları (Room/SQLite yok — bilinçli mimari karar)
- Widget'lar: `AppWidgetProvider` + `RemoteViews`
- Çizim: `android.graphics` (Bitmap, Canvas, Path), `LruCache`
- Video: `MediaPlayer` (platform oynatıcı)
- Dosya seçimi: SAF (`Intent` + `startActivityForResult` — deprecated ama kütüphanesiz)
- Animasyon: `android.view.animation` (Alpha/Translate/Scale)
- Şekil/tema: `GradientDrawable`, `RippleDrawable`, `ColorStateList`, `WindowInsetsController`

## 4. Derleme ayarları (doğrulanmış)

`build-apk.sh`: `javac --release 8` → `d8 --release` → aapt2 paketleme → imzalama.

- **R8/ProGuard/minify yok** — yani boyut küçük olduğu için değil, kod gerçekten
  küçük olduğu için küçük (~5.000 satır → 172 KB ham dex normal bir orandır).
- Sıkıştırma: dex ZIP_DEFLATED ile %54 sıkışıyor (172→79,5 KB).
- Simgeler: vector XML (2,3 KB) + metin/emoji tabanlı ikonlar; **font dosyası yok**.
- Tek evrensel APK; App Bundle split'leri yok (bu boyutta anlamsız olurdu).

## 5. Veri saklama/işleme (doğrulanmış)

- Tüm veri `getFilesDir()/notecraft/` altında düz JSON metni: `notebooks.json`,
  `notes/<id>.json`, `attachments/`. Atomik yazım (tmp+bak) kodda var.
- Veritabanı motoru, ORM, şema dosyası, varlık paketi yok → APK'ya katkı: 0 bayt.
- Not ekleri (foto/video) kullanıcının dosyalarından kopyalanır, APK'ya gömülmez.

## 6. WebView / çapraz platform (doğrulanmış)

- `WebView`, React Native, Flutter, Xamarin/Kotlin taraması: **sıfır eşleşme**.
- Uygulama gerçek native Java; HTML/JS çalışma zamanı taşımıyor.

## 7. Küçük olmasının olası dezavantajları

Doğrulanmış olanlar:
- **AndroidX/Compose yok**: modern bileşenler (ActivityResult API, predictive back
  callback, Material bileşen seti) kullanılamıyor; `startActivityForResult` ve
  klasik `onBackPressed` kullanılıyor (kodda mevcut, v1.0.8 raporunda da notlu).
- **Erişilebilirlik/ikon kalitesi**: ikonlar metin/emoji; sistem fontuna ve emoji
  setine bağımlı (cihazdan cihaza görünüm değişir).
- **Yazım denetimi kural tabanlı**: çevrimdışı sözlük/nöral model paketlenmediği
  için öneriler sınırlı (SpellCheck.java kural listesiyle çalışır).
- **Minify yok**: ölü kod olsa APK'ya girer (mevcut kodda ölü sınıf tespit edilmedi).

Değerlendirme (varsayım değil, sonuç): 90 KB, bu mimari için **normal ve sağlıklı**
bir değerdir; "özellik eksikliği" işareti değildir. Boyut, özellik sayısıyla değil
bağımlılık sayısıyla ölçeklenir — bu projede bağımlılık sıfır.
Karşılaştırma noktası: aynı özellikler Compose + Room + kamera/graph kütüphaneleriyle
yazılsaydı taban boyut 3–6 MB civarı olurdu (bu kısım sektör deneyimi, ölçüm değil).
