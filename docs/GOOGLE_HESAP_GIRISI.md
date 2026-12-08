# HayTube Google Hesap Girişi — Teknik Plan

## Mevcut durum

- YouTube cihaz koduyla giriş akışı korunur ve yedek yöntemdir.
- MediaServiceCore tarafında harici OAuth hesap modeli ve token sağlayıcı arayüzü vardır.
- Hesap ayarları, gerçek bir `ExternalOAuthTokenProvider` kaydedilmediği sürece GmsCore giriş düğmesini göstermez.
- Telefon/tablet ve TV uygulamalarında henüz çalışan bir Google sağlayıcısı kaydedilmemiştir. Doğrudan Google girişi tamamlanmış değildir.

## Google Identity neden tek başına yeterli değil?

Android `AuthorizationClient`, istenen kapsam için erişim anahtarı döndürür; seçilen hesabın e-posta/ad gibi kimlik bilgilerini döndürmez. Android dokümantasyonu hesap kimliği için Credential Manager ile ayrıca oturum açılmasını önerir.

- Yetkilendirme: https://developer.android.com/identity/authorization
- AuthorizationClient: https://developers.google.com/android/reference/com/google/android/gms/auth/api/identity/AuthorizationClient

Bu nedenle sağlayıcı iki işlemi birlikte yönetmelidir:

1. Hesap seçimi ve kimlik doğrulama: Credential Manager / Google kimlik bilgisi.
2. YouTube Data API yetkisi: AuthorizationClient ile `https://www.googleapis.com/auth/youtube` kapsamı.

Erişim anahtarları kısa ömürlüdür. Kalıcı depoya yazılmamalı; gerektiğinde sağlayıcıdan yeniden alınmalıdır. Sunucu tarafı uzun süreli erişim gerekiyorsa ayrıca OAuth sunucu istemcisi ve güvenli sunucu kodu değişimi gerekir.

## GmsCore / ReVanced uyumluluğu

ReVanced'ın çalışma biçimi, uygulamaya yalnızca `play-services-auth` bağımlılığı eklemekten ibaret değildir. ReVanced, YouTube uygulamasına GmsCore destek yamaları uygular. GmsCore hesap doğrulama desteği de kısmi olabilir.

- ReVanced GmsCore giriş duyurusu: https://dev.revanced.app/announcements?id=19-gmscore-updated-and-login-fixed
- microG API uyumluluk durumu: https://github.com/microg/GmsCore/wiki/Implementation-Status

HayTube kendi paket kimlikleriyle (`com.haytube.app`, `com.haytube.tv`) çalıştığından ReVanced'ın YouTube'a özel yamalarının otomatik olarak HayTube'ya uygulanmış olduğu varsayılamaz. Her iki uygulama kimliği ve imza için gerçek cihaz testi gerekir.

## Uygulama tarafında doğrulanan entegrasyon noktaları

- Telefon/tablet uygulamasında `MobileApplication.onCreate()` ortak servis sağlayıcısını kaydetmek için uygun başlangıç noktasıdır.
- TV uygulamasında karşılığı `MainApplication.onCreate()` metodudur.
- Telefon/tablet giriş ekranı `CodeActivity` tabanlıdır. Mevcut yükleme yetkilendirmesi `ActivityResultLauncher` kullanıyor; ancak bazı ekranlar eski `onActivityResult` düzenini koruyor. Yeni sağlayıcı bağlanmadan önce gerçek Activity taban sınıfının sonuç yönlendirmesi kontrol edilmelidir.
- TV giriş ekranı `LeanbackActivity` tabanlıdır. Bu sınıfta Activity Result API için özel bir yönlendirme görünmüyor; TV akışı D-pad uyumlu ayrı bir başlatma/sonuç işleyicisi gerektirir.
- Telefon uygulamasındaki `play-services-auth:22.0.0` bağımlılığı yalnızca yükleme yetkilendirmesinde kullanılıyor. TV modülünde bu bağımlılık yok. Yalnızca bağımlılık eklemek Google hesabı girişini etkinleştirmez.
- Depoda OAuth istemci kimliği ve uygulama imza yapılandırması doğrulanmamıştır. Gerçek Google kimlik doğrulaması için paket kimlikleriyle eşleşen OAuth yapılandırması gerekir; istemci kimliği veya gizli anahtar uydurulmamalıdır.

## Uygulama sırası

1. Google OAuth / Credential Manager yapılandırmasını (uygulama kimlikleri ve imza parmak izleri dahil) tanımla.
2. Credential Manager ve GmsCore/microG uyumluluğunu gerçek cihazda doğrula; desteklenmeyen akışa göre sahte giriş ekranı oluşturma.
3. Ortak arayüzün gerçek hesap seçimi, iptal ve hata durumlarını karşılayan sağlayıcısını oluştur.
4. Sağlayıcıyı telefon/tablet uygulamasına kaydet ve test et.
5. Aynı arayüzü TV uygulamasına kaydet; hesap seçimini D-pad ile test et.
6. Token süresi dolduğunda yeniden yetkilendirme, hesap değiştirme ve kaldırma senaryolarını test et.
7. YouTube kanal listesini, abonelikleri ve kullanıcı verilerini gerçek hesapla doğrula.
8. Google sağlayıcısı bulunmadığında cihaz kodu akışını yedek olarak tut.

## Kabul ölçütleri

- Hesap seçilmeden oturum açılmış görünmemeli.
- Token veya kimlik belirteci günlük kaydına yazılmamalı.
- Kısa ömürlü erişim anahtarı hesap verisi olarak kalıcı depolanmamalı.
- Kullanıcı iptal ederse mevcut cihaz kodu oturumu bozulmamalı.
- Hesap değiştirildiğinde önceki hesaba ait veriler yeni hesaba karışmamalı.
- Xiaomi Mi Box ve en az bir telefon üzerinde gerçek test yapılmadan özellik tamamlandı sayılmamalı.
