# Bekleyen teknik notlar

## Son uygulamalar ekranında çift kart

**Belirti:** Bir video açıldıktan sonra Android Son Uygulamalar ekranında iki HayTube kartı görünebilir.

**İnceleme noktası:** Oynatıcı etkinliğinin görev yığını ve `haytube-mobile/src/main/AndroidManifest.xml` içindeki `launchMode` / `taskAffinity` ayarları. Mini oynatıcı akışında gezinme görevinin öne gelmesi gerektiğinden, değişiklik yapmadan önce gerçek cihazda test edilmelidir.

**Durum:** Doğrulanmış çözüm henüz kaydedilmedi.
