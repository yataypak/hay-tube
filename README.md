# HayTube

HayTube, Android telefon, tablet ve Android TV için geliştirilen yerel bir video oynatma uygulamasıdır. Tarayıcı veya WebView kabuğu değildir.

## Sürümler

- **Telefon ve tablet:** Dokunmatik kullanım için Jetpack Compose arayüzü.
- **Android TV:** Kumanda, D-pad ve büyük ekran odaklı arayüz.

## Özellikler

- Video arama, ana akış, abonelikler, geçmiş ve oynatma listeleri.
- SponsorBlock ve DeArrow desteği.
- Arka planda ses, resim içinde resim ve medya bildirim kontrolleri.
- Favoriler, klasörler, kanal grupları ve ana ekran favori bileşeni.
- İndirme yöneticisi ve çevrimdışı oynatıcı.
- Video kalitesi, kodek, altyazı ve oynatıcı seçenekleri.
- TV kumandasıyla odak ve gezinme desteği.
- Uygulama içinden sürüm denetimi.

YouTube servisindeki değişiklikler bazı özelliklerin çalışmasını etkileyebilir. HayTube, Google veya YouTube'un resmî uygulaması değildir ve bu şirketlerle bağlantılı değildir.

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

HayTube, açık kaynak bileşenlerden yararlanır. Üçüncü taraf lisansları ve zorunlu telif bildirimleri depodaki lisans dosyalarında korunur. YouTube, Google ve Android ilgili hak sahiplerinin ticari markalarıdır.
