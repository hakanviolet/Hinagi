# Hinagi

Android için, Zen Browser'ın düzeninden esinlenen bir tarayıcı. Firefox for Android'in (Fenix) 162.0.2 sürümünün üzerine kurulu bağımsız bir fork'tur. Motor Mozilla'nın yayımladığı GeckoView'dur, arayüz ise bu depodaki koddur. Derleme, motorun arşivindeki Firefox adını ve logosunu Hinagi'ninkiyle değiştirir.

Mozilla'nın veya Zen Browser projesinin ürünü değildir ve onlarla bir bağı yoktur.

## Neler var

- **Kenar çubuğu.** Sekmeler dikey bir listede durur. Telefonda alttaki çubuktan yukarı kaydırınca açılır, tablette sayfanın yanında sabit kalır. Kompakt mod onu tablette de gizler.
- **Alanlar (Spaces).** Her alanın kendi sekmeleri, sabitlenmiş siteleri, simgesi ve renkleri vardır. İstenirse oturumları da ayrıdır.
- **Essentials.** Her alanda görünen siteler.
- **Göz at (Peek).** Bağlantıya uzun basınca sayfa, sekme açılmadan bir kartta görünür.
- **Bölünmüş görünüm.** İki sayfa aynı anda ekranda durur. Aradaki tutamaç boyutu değiştirir.
- **Alan düzenleyici.** Renkler, derinlik, doku, ad ve simge.
- **Sayfa menüsü.** Kenarlardan ayrık bir kart: hızlı düğmeler, uzantıların simgeleri, kısa satırlar.
- **Pencereler ve ayarlar.** Uzantı kurulumu, izinler, sitelerin açtığı pencereler, paylaşma, ayarlar, yer imleri, geçmiş, indirilenler ve hata sayfaları alanın renklerini alır ve aynı kartlarda durur.
- Firefox'tan gelenler: uzantılar, izlenme koruması, gizli sekmeler, parolalar, yer imleri, okuyucu görünümü, çeviri, eşitleme.

## Kurulum

`hinagi-<sürüm>-arm64-v8a.apk` dosyasını telefona kopyalayıp açın. Android, tarayıcıya veya dosya yöneticisine "bilinmeyen uygulama yükleme" izni vermenizi ister. Android 8.0 veya üstü gerekir.

Uygulama kendini güncellemez. Yeni bir sürümü eskisinin üzerine kurabilmek için ikisi de aynı anahtarla imzalanmış olmalıdır.

## Derleme

Gerekenler: Linux veya macOS, JDK 25, Python 3, Git, yaklaşık 20 GB boş disk, 16 GB bellek ve `ANDROID_HOME` ile gösterilen bir Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`).

```sh
scripts/bootstrap.sh            # Firefox'un kaynağını indirir, yamaları uygular
scripts/build.sh                # build/hinagi-<sürüm>-arm64-v8a.apk
scripts/build.sh debug x86_64   # emülatör için
scripts/test.sh                 # Hinagi'nin kendi testleri
```

### İmza

Yayımlanan paketler `signing.properties` dosyasındaki anahtarla imzalanır. Dosya yoksa bilgisayardaki hata ayıklama anahtarı kullanılır.

```properties
storeFile=hinagi.jks
storePassword=…
keyAlias=hinagi
keyPassword=…
```

Bu iki dosyayı kimseyle paylaşmayın ve yedekleyin. Anahtar kaybolursa kurulu uygulama güncellenemez, silinip yeniden kurulması gerekir.

## Depo

| Yol | İçinde ne var |
| --- | --- |
| `src/main` | Hinagi'nin arayüzü (Kotlin, Compose) |
| `src/brand` | Ad, simgeler, renkler, hata sayfaları ve Firefox'un ekranlarının yerine geçen düzenler |
| `src/test` | Testler ve ekran görüntüsü alan sahneler |
| `patches` | Firefox'un dosyalarındaki değişiklikler, dosya başına bir yama |
| `scripts` | İndirme, derleme, test |
| `fork.json` | Sürümler, diller ve kaynaktan çıkarılan dosyalar |
| `engine` | Firefox'un kaynağı. `bootstrap.sh` oluşturur, depoya girmez |

`engine` içindeki bir dosyayı değiştirdikten sonra `scripts/export-patches.py` değişikliği `patches` klasörüne yazar.

### Yeni bir Firefox sürümüne geçmek

1. `fork.json` içindeki `version`, `buildId`, `source` ve `sha256` değerlerini güncelleyin.
2. `engine` klasörünü kaldırıp `scripts/bootstrap.sh` çalıştırın. Artık uymayan yamalar adlarıyla bildirilir.
3. O dosyaları elle düzeltin, `scripts/export-patches.py` ile yamaları yenileyin ve testleri çalıştırın.

Güvenlik düzeltmeleri de bu yolla gelir. Mozilla dört haftada bir yeni sürüm yayımlar; geride kalan bir tarayıcı günlük kullanım için güvenli değildir.

### Dil eklemek

Firefox'un metinleri yüzden fazla dilde hazırdır, ama içlerinde Firefox'un adı geçer. Bu yüzden yalnızca denetlenen diller pakete girer: İngilizce ve Türkçe. Yeni bir dil için `fork.json` içindeki `languages` listesine kodunu, `src/main/res` ve `src/brand/res` altına çevirileri ekleyin.

## Firefox'tan farkları

Kapatılanlar: telemetri, çökme raporu gönderimi, Mozilla'nın deneyleri ve bildirimleri, sponsorlu içerik, tanıtım ekranları, sekme grupları (yerlerini alanlar alır) ve Mozilla'nın kendi anahtarlarını isteyen özellikler (VPN, e-posta maskeleri, sayfa özetleri). Mozilla'nın logoları, maskotları ve gizli tilki oyunu kaynaktan da çıkarılır.

Uygulama, araya ne kadar zaman girerse girsin, yeni sekme sayfasıyla değil son sekmeyle açılır. Ayarlar → Giriş sayfası bunu değiştirir.

Eşitleme Mozilla hesabıyla, uzantılar Mozilla'nın mağazasından çalışmaya devam eder.

## Lisans

[Mozilla Public License 2.0](LICENSE). Firefox ve Mozilla, Mozilla Vakfı'nın markalarıdır.
