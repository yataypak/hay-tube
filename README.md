# HayTube

![HayTube logosu](haytube-mobile/src/main/res/drawable-nodpi/haytube_logo.webp)

**HayTube**, Android telefon, tablet ve Android TV için geliştirilen yerel, özelleştirilebilir video deneyimidir. Telefon/tablet ve TV için ayrı arayüzler kullanır; tarayıcı veya WebView kabuğu değildir.

## HayTube deneyimi

HayTube; Vanced döneminin sevilen koyu, sade ve içerik odaklı video arayüzü yaklaşımından esinlenir. Kendine ait HayTube marka kimliği, kırmızı vurgu rengi ve cihaz türüne uyarlanan gezinme düzeniyle geliştirilir. Herhangi bir resmî YouTube/Vanced uygulaması değildir.

- **Telefon ve tablet:** Dokunmatik kullanım, alt gezinme, uyarlanabilir ızgara/liste/kompakt/karusel akışları ve mini oynatıcı.
- **Android TV:** Büyük ekran, uzaktan kumanda ve D-pad odaklı gezinme.
- **Oynatma:** Arka planda ses, resim içinde resim, oynatma hızı, kalite, kodek, altyazı, ses ve görüntü seçenekleri.
- **İçerik:** Arama, ana akış, abonelikler, geçmiş, oynatma listeleri, favoriler ve kanal grupları.
- **Ek araçlar:** SponsorBlock, DeArrow, indirme yöneticisi, çevrimdışı oynatıcı ve yedekleme.
- **Güncellemeler:** Uygulama içi sürüm denetimi ve GitLab sürüm paketleri.

## Marka ve tasarım ilkeleri

- Uygulama adı ve kullanıcıya görünen marka: **HayTube**.
- Uygulama simgesi, açılış/karşılama görselleri, Hakkında ekranı ve mağaza varlıkları HayTube kimliğini kullanır.
- Koyu görünümde derin siyah arka planlar, okunaklı yüzey katmanları ve HayTube kırmızısı vurgu rengi kullanılır.
- Telefon, tablet ve TV düzenleri kendi kullanım biçimlerine göre uyarlanır.

## Derleme

Gereksinimler: JDK 17, Android SDK ve alt modüller.

```bash
git clone --recurse-submodules https://gitlab.com/paketlemesistemleri/hay-tube.git
cd hay-tube

# Telefon ve tablet
./gradlew :haytube-mobile:assembleStbetaDebug

# Android TV
./gradlew :smarttubetv:assembleStstableDebug
```

GitLab CI, telefon/tablet ve Android TV APK'larını ayrı işler olarak derler.

## Paket kimlikleri

- Telefon/tablet: `com.haytube.app`
- Android TV: `com.haytube.tv`

## Lisans ve kaynak katkıları

HayTube, açık kaynak projeler ve üçüncü taraf bileşenler üzerine kuruludur. Temel kod tabanına, katkı sahiplerine ve bağımlılıklara ait telif bildirimleri ile lisans koşulları korunur. Ayrıntılar için `LICENSE`, `.reuse/dep5` ve ilgili bileşenlerin lisans dosyalarına bakın.

YouTube, Google ve Android ilgili hak sahiplerinin ticari markalarıdır. HayTube, Google veya YouTube tarafından desteklenmez ya da yayımlanmaz.
