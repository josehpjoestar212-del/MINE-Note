# MINE Note v1.0.8 (versionCode 9) — Teslimat Raporu

## Yapılan değişiklikler

### Çöp kutusu (yeni)
- `Store.java`: `moveToTrash`, `restoreFromTrash`, `purgeExpiredTrash`, `emptyTrash`,
  `listTrashedNotes`, `deleteNotePermanently`, `TRASH_RETENTION_MS = 5 gün`.
  Silinen not `meta.deletedAt` ile saklanır; tüm bloklar ve ekler korunur.
  Süresi dolan notlar uygulama açılışında temizlenir (`MainActivity.onCreate` → `purgeExpiredTrash`).
- `Models.java`: `NoteMeta.deletedAt` alanı (JSON'a yazılır, geriye dönük uyumlu).
- `MainActivity.java`: "Çöp Kutusu" ekranı — silinme tarihine kalan süre gösterimi,
  not başına "Geri yükle" (eski defter yoksa varsayılan deftere döner) ve "Kalıcı sil";
  "Çöp Kutusunu Temizle" onay penceresiyle. Defter silinince notları çöpe gider.
- `cleanupOrphanAttachments` güvenli hale getirildi: herhangi bir not JSON'u bozuksa
  temizlik tamamen iptal edilir (diğer notların ekleri asla silinmez). Ekler yalnızca
  ilgili not kalıcı silindiğinde temizlenir.

### Yazım ve arama düzeltmeleri
- `SpellCheck.java`: URL / e-posta / dosya adı / sürüm numaraları maskelenir;
  "www.google.com", "1,000", "v1.0.8" gibi ifadeler bozulmaz. Satır sonları korunur.
  Türkçe kontroller ("teşekkürler", "Türkiye/İstanbul") düzeltildi.
- `Store.java`: Türkçe duyarlı arama (`İ/ı` doğru katlanır; "istanbul" → "İstanbul" bulunur).

### Temizlik / uyumluluk
- Uygunsuz içerikli "Sürpriz" düğmesi ve `showCailuEgg` tamamen kaldırıldı.
- Ölü kod kaldırıldı (`addBlockBtn`, boş `scrollToBottomSoon`).
- `allowBackup=false` (yerel notlar sistem yedeklerine dahil edilmiyor — bilinçli karar).
- `READ_EXTERNAL_STORAGE` kaldırıldı (SAF kullanılıyor).
- ZIP/JSON yedekler çöpteki notları da içerir; içe aktarma idempotent (aynı ID iki kez yüklenmez).
- Tek-not JSON içe aktarmada tekrar yükleme kopya üretmez.
- ZIP içe aktarım sayımı yalnızca gerçekten kaydedilen notları sayar; ZIP yolu
  traversal koruması (mutlak yol dahil) var.

### Bu turda lider tarafından onarılan
- `MainActivity.java`: önceki düzenlemede başlığı silinen `addBlock` metodu onarıldı
  (derlemeyi tümüyle engelliyordu) ve izleme modu koruması eklendi.

## Test edilen (derleme/statik)
- Tüm proje `javac --release 8` + android-36 ile 0 hatayla derleniyor.
- APK paketlendi ve imza doğrulandı (`apksigner verify` → SIGNATURE_OK).
- Süslü parantez dengesi ve sınıf yapısı doğrulandı.

## Cihazda test edilmeyen (dürüst liste)
Bu ortamda gerçek cihaz çalıştırması yapılmadı; aşağıdakiler cihazda doğrulanmalı:
1. Çöpe taşıma → geri yükleme → kalıcı silme akışı.
2. 5 gün sonrasının otomatik silinmesi (tarih ileri alınarak test edilebilir).
3. Manuel "Çöp Kutusunu Temizle".
4. Fotoğraf/video eklerinin çöp kutusu işlemlerinde korunması.
5. ZIP yedek al → geri yükle döngüsü.
6. Türkçe arama ("istanbul" → "İstanbul" notu) ve yazım düzeltmenin
   URL/eposta/`1,000` bozmaması.
7. Android 15/16'da kenardan kenara ekran boşlukları ve geri davranışı.
8. Eski v1.0.7 verileriyle açılış (şema geriye dönük uyumlu; `deletedAt` opsiyonel).

## Bilinen sınırlamalar
- Kenardan kenara ekran (edge-to-edge) tam inset yönetimi yok (Android 15/16'da
  sistem çubukları içerikle örtüşebilir).
- `startActivityForResult` hâlâ kullanılıyor (targetSdk 36'da çalışır, deprecated).
- Tahmin edici geri hareket (predictive back) için `OnBackInvokedCallback` yok;
  `onBackPressed` klasik yolla çalışır.

## Derleme
`bash ~/.buddy/work/.claude/skills/android-app/build-apk.sh <proje-klasörü>`
APK: `notecraft/build/app.apk` (~95 KB), imzalı.
