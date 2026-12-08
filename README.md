# HayTube

<p align="center">
  <img src="images/haytube_logo.webp" width="150" alt="HayTube logosu">
</p>

<h1 align="center">HayTube</h1>
<p align="center"><strong>Android telefon, tablet ve Android TV için yerel video uygulaması.</strong></p>

HayTube; dokunmatik cihazlar ve televizyonlar için ayrı, yerel Android arayüzleri sunan bağımsız bir video deneyimidir. Tarayıcı, web uygulaması veya WebView kabuğu değildir.

## Proje

- **Telefon ve tablet:** Compose tabanlı dokunmatik arayüz, uyarlanabilir akış, arama, abonelikler, kitaplık ve mini oynatıcı.
- **Android TV:** Uzaktan kumanda ve D-pad odaklı büyük ekran arayüzü.
- **Oynatıcı:** Kalite, oynatma hızı, altyazı, ses seçenekleri, arka plan oynatma ve resim içinde resim.
- **İçerik özellikleri:** Ana sayfa akışı, Shorts, abonelikler, geçmiş, oynatma listeleri ve kanal sayfaları.
- **Ek özellikler:** SponsorBlock, DeArrow, indirme ve çevrimdışı oynatma gibi desteklenen araçlar.
- **Marka:** Uygulama adı, simgeler, görseller ve kullanıcıya görünen metinlerde HayTube kimliği kullanılır.

## Kaynak kodu

Aktif HayTube geliştirme çalışmaları `haytube-adaptation` dalındadır:

- [HayTube geliştirme dalını görüntüle](https://gitlab.com/paketlemesistemleri/hay-tube/-/tree/haytube-adaptation)
- [Değişiklikleri ve geliştirme geçmişini görüntüle](https://gitlab.com/paketlemesistemleri/hay-tube/-/commits/haytube-adaptation)

> Not: GitLab deposunun varsayılan dalı henüz `main` olarak ayarlı. Güncel HayTube uygulama kaynakları için yukarıdaki geliştirme dalını seçin.

## Uygulama paketleri

| Platform | Paket kimliği |
| --- | --- |
| Android telefon / tablet | `com.haytube.app` |
| Android TV | `com.haytube.tv` |

## Derleme

Gereksinimler: JDK 17, Android SDK ve alt modüller.

```bash
git clone --recurse-submodules https://gitlab.com/paketlemesistemleri/hay-tube.git
cd hay-tube
git checkout haytube-adaptation
# Google hesabı entegrasyonunun güncel alt modül kodunu da al
git submodule update --init --remote MediaServiceCore

# Telefon ve tablet
./gradlew :haytube-mobile:assembleStbetaDebug

# Android TV
./gradlew :smarttubetv:assembleStstableDebug
```

## Lisans ve katkılar

HayTube, açık kaynak bileşenler ve üçüncü taraf projeler üzerine kuruludur. Orijinal geliştiricilerin telif bildirimleri, lisans dosyaları ve katkı koşulları korunur. Ayrıntılar için `LICENSE`, `.reuse/dep5` ve alt modüllerdeki lisans bildirimlerini inceleyin.

HayTube, Google veya YouTube tarafından yayımlanan ya da desteklenen resmî bir uygulama değildir. YouTube, Google ve Android ilgili hak sahiplerinin ticari markalarıdır.
