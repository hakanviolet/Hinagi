# Hinagi

*[English](README.md)*

Android için, Zen Browser'ın düzeninden esinlenen bir tarayıcı. Firefox for Android'in (Fenix) 162.0.2 sürümünün üzerine kurulu bağımsız bir fork'tur. Motor Mozilla'nın yayımladığı GeckoView'dur, arayüz ise bu depodaki koddur. Derleme, motorun arşivindeki Firefox adını ve logosunu Hinagi'ninkiyle değiştirir. [iPhone ve iPad](#iphone-ve-ipad) sürümü deneme aşamasındadır.

Mozilla'nın veya Zen Browser projesinin ürünü değildir ve onlarla bir bağı yoktur.

<p align="center">
  <img src="docs/screens/sidebar-peek.webp" width="400" alt="Solda sayfanın üzerinde kenar çubuğu: adres, Essentials, sabitlenmiş siteler, sekmeler ve alanlar. Sağda Peek ile sayfanın üzerindeki bir kartta açılan bağlantı.">
  <img src="docs/screens/split-editor.webp" width="400" alt="Solda bölünmüş görünümde alt alta iki sayfa. Sağda gece görünümünde alan düzenleyici: simgeler, renkler, derinlik ve doku.">
</p>
<p align="center"><sub>Kenar çubuğu, Peek, bölünmüş görünüm ve alan düzenleyici. Uygulamanın kendi kodundan, örnek sayfalarla çizildi. Arayüz Türkçe de kullanılabilir.</sub></p>

## Neler var

- **Kenar çubuğu.** Sekmeler dikey bir listede durur. Telefonda alttaki çubuktan yukarı kaydırınca açılır, aynı çubuğu yana kaydırınca alandaki bir sonraki sekmeye geçilir. Tablette sayfanın yanında sabit kalır. Kompakt mod onu tablette de gizler. Adres, düğmeler ve Essentials istenirse sekmelerin altına, başparmağın yetiştiği yere iner, çubuğun kendisi de sağa geçer.
- **Medya.** Başka bir sekmede çalan şey, kenar çubuğunda düğmeleriyle birlikte bir kartta durur. Sekmenin yanındaki hoparlöre dokununca sesi kapanır.
- **Alanlar (Spaces).** Her alanın kendi sekmeleri, sabitlenmiş siteleri, simgesi ve renkleri vardır. İstenirse oturumları da ayrıdır. Bir site, başka bir uygulamadaki bağlantıdan bile hep aynı alanda açılabilir.
- **Essentials.** Her alanda görünen siteler.
- **Klasörler.** Sabitlenmiş siteleri bir arada tutar. Kapalı bir klasör, ekrandaki sayfayı yine de gösterir.
- **Canlı klasörler.** Bir sitenin en yeni yazılarıyla ya da bir GitHub deposunun sürümleriyle kendiliğinden dolar. Hinagi, RSS veya Atom akışını adresten bulur. Yenilikleri en fazla yarım saatte bir, çerez göndermeden ve yalnızca kenar çubuğu açıkken sorar. Giriş isteyen akışlar çalışmaz.
- **Arşiv.** İsterseniz bir süredir açmadığınız sekmeler listeden kalkar: 12 saat, bir gün, bir hafta ya da 30 gün sonra. Dokununca sekme kendi alanına geri döner. Sabitlenmiş siteler ve Essentials hep yerinde kalır.
- **Göz at (Peek).** Bağlantıya uzun basınca sayfa, sekme açılmadan bir kartta görünür. Sayfada seçtiğiniz sözcükler için *Ara*'ya dokununca sonuçlar da aynı kartta açılır.
- **Bölünmüş görünüm.** İki sayfa aynı anda ekranda durur. Aradaki tutamaç boyutu değiştirir. Kenar çubuğunda sekmeleri tek bir çerçevede birlikte durur.
- **Pencereler.** Telefonda ve tablette yan yana, Samsung DeX gibi masaüstü modlarında serbestçe birden fazla pencere. Her birinin kendi sekmesi ve alanı vardır. Sekmeden, bağlantıdan, alanın menüsünden ya da uygulama simgesinden açılır.
- **Alan düzenleyici.** Renkler, derinlik, doku, ad ve simge.
- **Sayfa menüsü.** Kenarlardan ayrık bir kart: hızlı düğmeler, uzantıların simgeleri, kısa satırlar. Simgeye dokununca uzantının paneli de küçük bir kartta açılır.
- **Pencereler ve ayarlar.** Uzantı kurulumu, izinler, sitelerin açtığı pencereler, paylaşma, ayarlar, yer imleri, geçmiş, indirilenler ve hata sayfaları alanın renklerini alır ve aynı kartlarda durur.
- Firefox'tan gelenler: uzantılar, izlenme koruması, gizli sekmeler, parolalar, yer imleri, okuyucu görünümü, çeviri, eşitleme.

![Tablette sayfanın yanında duran kenar çubuğu](docs/screens/tablet.webp)

## Kurulum

`hinagi-<sürüm>-arm64-v8a.apk` dosyasını telefonda [Releases](../../releases) sayfasından indirip açın. Android, tarayıcıya veya dosya yöneticisine "bilinmeyen uygulama yükleme" izni vermenizi ister. Android 8.0 veya üstü gerekir.

Uygulama kendini güncellemez, ama yeni bir sürüm çıkınca kenar çubuğunda haber verir. Bunun için günde bir kez, çerez göndermeden GitHub'a sorar. GitHub, her ziyarette olduğu gibi IP adresinizi görür. *Ayarlar → Yeni sürümleri haber ver* ile kapatılır. Yeni bir sürümü eskisinin üzerine kurabilmek için ikisi de aynı anahtarla imzalanmış olmalıdır.

### Obtainium ile

[Obtainium](https://github.com/ImranR98/Obtainium), GitHub'daki sürümleri izleyen, yenilerini haber veren ve kuran ücretsiz bir uygulamadır. Böylece Firefox'un güvenlik düzeltmeleri, siz aramadan size ulaşır.

1. Obtainium'u kurun.
2. Telefonda [Hinagi'yi Obtainium'a ekle](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2Fhakanviolet%2FHinagi) bağlantısını açın. Ya da Obtainium'da uygulama ekleme sayfasına `https://github.com/hakanviolet/Hinagi` yazın.
3. Uygulamayı ekleyip oradan kurun.

Hinagi'yi daha önce Releases sayfasından kurduysanız da aynı şekilde ekleyebilirsiniz, sekmeleriniz ve alanlarınız kalır. Hinagi'nin kendi sürüm bildirimini bundan sonra kapatabilirsiniz.

### F-Droid ile

Hinagi'nin [F-Droid](https://f-droid.org) için kendi deposu var. F-Droid'in ana deposunda yer almıyor, çünkü Firefox, Google'ın özgür yazılım olmayan bazı kitaplıklarını kullanıyor.

1. Telefonda [deponun sayfasını](https://hakanviolet.github.io/Hinagi/fdroid/repo/) açıp adrese dokunun. Ya da F-Droid'de *Ayarlar → Depolar → +* yolunu izleyip `https://hakanviolet.github.io/Hinagi/fdroid/repo` yazın.
2. Depoyu ekleyip Hinagi'yi oradan kurun.

Paket, Releases sayfasındakiyle aynıdır, bu yüzden sekmeleriniz ve alanlarınız burada da kalır. F-Droid'in gösterdiği sürüm numarası Firefox'unkidir. Hinagi'ninki yeniliklerin başında yazar.

## iPhone ve iPad

iOS sürümü, Firefox for iOS'in bir fork'udur. Kenar çubuğu, alanlar, Essentials, klasörler, canlı klasörler, Göz at, bölünmüş görünüm, alan düzenleyici, sayfa menüsü ve başka bir sekmede çalanın düğmeleri onda da vardır, iPad'de birden fazla pencere de açılır. Şimdilik TestFlight ile deneniyor, herkese açık bir indirme henüz yok.

Android'den ayrıldığı yerler:

- Motor, iOS'in kendi motoru olan WebKit'tir. Firefox da orada onu kullanır.
- Uzantı yoktur, çünkü Firefox for iOS'te de yoktur.
- Bazı oyunlardaki gibi, sayfanın ses ya da video öğesi kullanmadan çıkardığı sesler ne gösterilir ne de kapatılabilir.
- iOS 15 gerekir, bir alanın oturumlarını ayırmak için ise iOS 17.
- Apple izin verene kadar Hinagi varsayılan tarayıcı yapılamaz.

## Derleme

Gerekenler: Linux veya macOS, JDK 25, Python 3, Git, yaklaşık 20 GB boş disk, 16 GB bellek ve `ANDROID_HOME` ile gösterilen bir Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`).

```sh
scripts/bootstrap.sh            # Firefox'un kaynağını indirir, yamaları uygular
scripts/build.sh                # build/hinagi-<sürüm>-arm64-v8a.apk
scripts/build.sh debug x86_64   # emülatör için
scripts/test.sh                 # Hinagi'nin kendi testleri
scripts/screenshots.sh          # bu sayfadaki görüntüleri yeniden çizer
```

iOS için Xcode 27 kurulu bir Mac, Python 3 ve Node gerekir:

```sh
ios/scripts/bootstrap.sh        # Firefox for iOS'i indirir, yamaları uygular
ios/scripts/build.sh            # ios/build/Hinagi.app, simülatör için
```

### İmza

Yayımlanan paketler `signing.properties` dosyasındaki anahtarla imzalanır. Dosya yoksa derleme durur. Bilgisayardaki hata ayıklama anahtarını kullanmak için `HINAGI_ALLOW_DEBUG_SIGNING=1` verin.

```properties
storeFile=hinagi.jks
storePassword=…
keyAlias=hinagi
keyPassword=…
```

Bu iki dosyayı kimseyle paylaşmayın ve yedekleyin. Anahtar kaybolursa kurulu uygulama güncellenemez, silinip yeniden kurulması gerekir.

## GitHub'da derleme

GitHub'ın makinelerinde şu iş akışları çalışır:

- **Tests**, kod `main` dalına ulaşınca ve çekme isteklerinde Hinagi'nin kendi testlerini çalıştırır.
- **Release**, `fork.json` içinde yazan sürümü derler, imzalar ve [Releases](../../releases) sayfasında yayımlar. Önce `version` değerini yükseltin ve `CHANGELOG.md` içinde o numarayı taşıyan bir başlığın altına yenilikleri yazın, sonra *Actions → Release → Run workflow* yolunu izleyin. Başlık yoksa sürüm notlarında commit'ler listelenir.
- **Website**, `docs` klasörünü değişince ve her sürümden sonra F-Droid deposuyla birlikte GitHub Pages'te yayımlar. Bunun için *Settings → Pages → Source* ayarı *GitHub Actions* olmalıdır.
- **Firefox**, her gün yeni bir Firefox sürümü olup olmadığına bakar. Varsa yamaları ona taşır, testleri çalıştırır ve bir çekme isteği açar. Bir engel çıkarsa onu adıyla bildiren bir issue açar.
- **iOS**, `ios` içinde bir şey değişince iPhone ve iPad sürümünü derler ve testlerini çalıştırır. Çekme isteklerinde ayrıca simülatörde ekran görüntüleri alır ve hareketleri iPad'de dener, bu da yaklaşık bir saat sürer. *Run workflow* hepsini istediğiniz dal için yapar.
- **TestFlight**, o sürümü gerçek cihazlar için derler, imzalar ve TestFlight'a gönderir. Yalnızca siz başlatınca çalışır. İstediği gizli değerler `.github/workflows/testflight.yml` dosyasının başında yazar.
- **Firefox for iOS**, *Firefox* iş akışının Android için yaptığını `ios` için yapar.

Çekme istekleri için *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* açık olmalıdır. Kapalıysa iş akışı onun yerine bağlantı içeren bir issue açar.

Release, imza anahtarını iki gizli değerden alır (*Settings → Secrets and variables → Actions → New repository secret*):

| Ad | Değer |
| --- | --- |
| `SIGNING_KEY` | `base64 -w0 hinagi.jks` komutunun çıktısı (macOS'ta `base64 -i hinagi.jks`) |
| `SIGNING_PASSWORD` | `signing.properties` içindeki `storePassword` |

GitHub bunları şifreli saklar ve yalnızca bu iş akışı okur. Anahtarın takma adı `hinagi`, parolası da dosyanın parolasıyla aynı olmalıdır.

F-Droid deposundaki uygulama listesi başka bir anahtarla imzalanır. Şu komut bir tane oluşturur ve yeni bir parola sorar:

```sh
keytool -genkeypair -keystore fdroid.jks -alias fdroid -keyalg RSA -keysize 4096 -validity 10000 -dname CN=Hinagi
```

*Website* onu iki gizli değerden daha alır. Bu anahtarı da yedekleyin. Değişirse herkesin depoyu yeniden eklemesi gerekir.

| Ad | Değer |
| --- | --- |
| `FDROID_KEY` | `base64 -w0 fdroid.jks` komutunun çıktısı (macOS'ta `base64 -i fdroid.jks`) |
| `FDROID_PASSWORD` | Parolası |

## Depo

| Yol | İçinde ne var |
| --- | --- |
| `src/main` | Hinagi'nin arayüzü (Kotlin, Compose) |
| `src/brand` | Ad, simgeler, renkler, hata sayfaları ve Firefox'un ekranlarının yerine geçen düzenler |
| `src/engine` | Firefox'un motorunun içinde çalışan betikler |
| `src/test` | Testler ve ekran görüntüsü alan sahneler |
| `patches` | Firefox'un dosyalarındaki değişiklikler, dosya başına bir yama |
| `scripts` | İndirme, derleme, test, bu sayfanın görüntülerini çizme |
| `CHANGELOG.md` | Her sürümdeki yenilikler (İngilizce) |
| `docs` | Web sitesi ve `docs/screens` içinde o görüntüler |
| `fdroid` | F-Droid'in Hinagi için gösterdikleri ve araçlarının sürümü |
| `ios` | iPhone ve iPad sürümü; kendi `src`, `brand`, `patches`, `scripts` ve `fork.json` dosyalarıyla |
| `.github` | Test ve yayımlama iş akışları |
| `fork.json` | Sürümler, diller, yeni sürümlerin sorulduğu depo ve kaynaktan çıkarılan dosyalar |
| `engine` | Firefox'un kaynağı. `bootstrap.sh` oluşturur, depoya girmez |

`engine` içindeki bir dosyayı değiştirdikten sonra `scripts/export-patches.py` değişikliği `patches` klasörüne yazar.

### Yeni bir Firefox sürümüne geçmek

Mozilla, Hinagi'nin değiştirdiği yerleri yeniden yazmadıysa bunu *Firefox* iş akışı kendisi yapar. Yazdıysa, ki yeni bir ana sürümde bu beklenir, bazı dosyalar elle düzeltilir:

1. `scripts/update-firefox.py` çalıştırın. Güncel sürümü `fork.json` dosyasına yazar. Bunu henüz commit etmeyin, çünkü sonraki adım son commit ile karşılaştırır.
2. `engine` klasörünü başka yere taşıyıp `scripts/bootstrap.sh` çalıştırın. Yamaları Mozilla'nın değişiklikleriyle birleştirir, uymayanları adlarıyla bildirir.
3. O dosyaları `engine` içinde düzeltin. İki tarafın da değiştirdiği yerler `<<<<<<<` ile işaretlidir.
4. `scripts/prepare.py` çalıştırın, `scripts/export-patches.py` ile yamaları yenileyin ve testleri çalıştırın.

Güvenlik düzeltmeleri de bu yolla gelir. Mozilla iki haftada bir yeni sürüm yayımlar; geride kalan bir tarayıcı günlük kullanım için güvenli değildir.

iOS sürümü de aynı yolla taşınır. Elle yapılacak adımlar `ios/scripts/update-firefox.py` dosyasının başında yazar.

### Dil eklemek

Firefox'un metinleri yüzden fazla dilde hazırdır, ama içlerinde Firefox'un adı geçer. Bu yüzden yalnızca denetlenen diller pakete girer: İngilizce ve Türkçe. Yeni bir dil için `fork.json` içindeki `languages` listesine kodunu, `src/main/res` ve `src/brand/res` altına çevirileri ekleyin.

## Firefox'tan farkları

Kapatılanlar: telemetri, çökme raporu gönderimi, Mozilla'nın deneyleri ve bildirimleri, sponsorlu içerik, tanıtım ekranları, sekme grupları (yerlerini alanlar alır) ve Mozilla'nın kendi anahtarlarını isteyen özellikler (VPN, e-posta maskeleri, sayfa özetleri). Mozilla'nın logoları, maskotları ve gizli tilki oyunu kaynaktan da çıkarılır.

Uygulama, araya ne kadar zaman girerse girsin, yeni sekme sayfasıyla değil son sekmeyle açılır. Ayarlar → Giriş sayfası bunu değiştirir.

Eşitleme Mozilla hesabıyla, uzantılar Mozilla'nın mağazasından çalışmaya devam eder.

## Web sitesi

Site, `docs` klasörünün kendisidir; İngilizce ve Türkçedir, derleme adımı yoktur. *Settings → Pages* altında *Deploy from a branch*, `main`, `/docs` seçilince GitHub onu yayımlar. Öncesinde bakmak için `python3 -m http.server -d docs` çalıştırın.

Renkleri, `src/main/java/app/hinagi/color` klasörünün çevirisi olan `docs/site/field.js` dosyasından gelir. İkisini birlikte değiştirin.

## Lisans

[Mozilla Public License 2.0](LICENSE). Firefox ve Mozilla, Mozilla Vakfı'nın markalarıdır.
