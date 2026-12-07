# HayTube Gizlilik Politikası

Son güncelleme: 7 Aralık 2026

HayTube, Android telefon, tablet ve Android TV için bağımsız bir istemci uygulamasıdır. YouTube veya Google'ın resmî uygulaması değildir.

## Cihazda tutulan bilgiler

Uygulama ayarları, favorileri, klasörleri, arama geçmişini, oynatma konumlarını ve indirilen dosyaları cihazda saklar. Yedekleme dosyaları yalnızca kullanıcı tarafından dışa aktarılır. Google Drive yedeklemesi seçilirse dosya kullanıcının kendi Drive hesabına gönderilir.

## Bağlanılan hizmetler

- **YouTube ve Google:** Video, arama, küçük resim, yorum ve isteğe bağlı oturum açma özellikleri için cihazınız doğrudan bu hizmetlerle iletişim kurar.
- **SponsorBlock ve DeArrow:** Etkinleştirildiğinde video kimliği, sponsor bölümleri ve topluluk başlık/küçük resim bilgilerini almak için gönderilir.
- **Return YouTube Dislike:** Etkinleştirildiğinde video kimliği beğeni/beğenmeme istatistiklerini almak için kullanılır.
- **GitLab:** Uygulama sürüm denetimi ve güncelleme bağlantıları için GitLab API'sine bağlanır. GitLab, bağlantı isteği sırasında IP adresi ve teknik istek bilgilerini alabilir.

Bu hizmetler kendi gizlilik politikalarına göre veri işleyebilir. HayTube geliştiricileri bu üçüncü taraf hizmetlerin kayıtlarını yönetmez.

## Hesap, analiz ve hata raporları

HayTube kendi kullanıcı hesabı sunucusunu işletmez. Projede Firebase Analytics veya Crashlytics tabanlı izleme kullanılmaz. Google hesabıyla oturum açma isteğe bağlıdır ve Google/YouTube hizmetleri üzerinden yürütülür.

## İzinler ve güncellemeler

İnternet erişimi video ve güncelleme denetimi için; bildirim izni medya kontrolleri ve indirme bildirimleri için kullanılır. Uygulama güncellemeleri indirildikten sonra Android'in sistem yükleyicisi açılır ve kurulum kullanıcı onayı gerektirir.

## İletişim

Gizlilik soruları ve veri talepleri için [HayTube GitLab proje sayfasını](https://gitlab.com/paketlemesistemleri/hay-tube) veya [sorun bildirimlerini](https://gitlab.com/paketlemesistemleri/hay-tube/-/issues) kullanın.
