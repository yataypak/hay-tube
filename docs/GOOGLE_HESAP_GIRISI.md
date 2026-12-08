# HayTube Google Hesap Girişi — Teknik Plan

## Mevcut durum

- YouTube cihaz koduyla giriş akışı korunur ve yedek yöntemdir.
- MediaServiceCore tarafında harici OAuth hesap modeli ve token sağlayıcı arayüzü vardır.
- Hesap ayarları, gerçek bir `ExternalOAuthTokenProvider` kaydedilmediği sürece GmsCore giriş düğmesini göstermez.
- Telefon/tablet ve TV uygulamalarında henüz çalışan bir Google sağlayıcısı kaydedilmemiştir. Doğrudan Google girişi tamamlanmış değildir.

## Google Identity mimarisi

Android tarafında iki ayrı işlem gerekir:

1. Hesap kimliği: Credential Manager / Sign in with Google üzerinden Google ID Token ve hesap profilini almak.
2. YouTube API yetkisi: AuthorizationClient ile `https://www.googleapis.com/auth/youtube` kapsamını istemek.

AuthorizationClient tek başına hesap e-posta/ad bilgisini sağlamaz. Google dokümanları oturum açma ve API yetkilendirmesini ayrı akışlar olarak tanımlar:
- Credential Manager / Sign in with Google: https://developer.android.com/identity/sign-in/credential-manager
- Sign in with Google: https://developer.android.com/identity/sign-in/credential-manager-siwg
- AuthorizationClient: https://developer.android.com/identity/authorization

Erişim anahtarları kısa ömürlüdür. Kalıcı depoya yazılmamalı; gerektiğinde sağlayıcıdan yeniden alınmalıdır. Sunucu tarafı uzun süreli erişim gerekiyorsa ayrıca OAuth sunucu istemcisi ve güvenli sunucu kodu değişimi gerekir.

## GmsCore / microG / ReVanced uyumluluğu

ReVanced'ın çalışma biçimi, uygulamaya yalnızca `play-services-auth` bağımlılığı eklemekten ibaret değildir. ReVanced, YouTube uygulamasına GmsCore destek yamaları uygular. HayTube kendi paket kimlikleriyle (`com.haytube.app`, `com.haytube.tv`) çalıştığından YouTube'a özel yamaların otomatik uygulanmış olduğu varsayılamaz.

Araştırma notları:
- microG kaynak kodunda Google ID Credential Manager sağlayıcı servisi bulunuyor: https://github.com/microg/GmsCore/blob/master/play-services-core/src/main/AndroidManifest.xml
- microG sürüm notları Android Credential Manager için FIDO/passkey desteğini belgeliyor; bu, Google ID Token akışının bütün sürümlerde sorunsuz olduğu anlamına gelmez: https://github.com/microg/GmsCore/releases
- 2026 tarihli bir uyumluluk raporu, bazı GmsCore/microG türevlerinde `GetGoogleIdOption` akışının açılıp hemen kapanabildiğini bildiriyor: https://github.com/MorpheApp/MicroG-RE/issues/346
- ReVanced GmsCore giriş duyurusu: https://dev.revanced.app/announcements?id=19-gmscore-updated-and-login-fixed

Bu nedenle Credential Manager çağrısı tek başına başarı kabul edilmeyecek. Google Play services bulunan telefon, microG/GmsCore bulunan telefon ve Xiaomi Mi Box üzerinde ayrı ayrı hesap seçimi, iptal ve token alma testi gerekir. Cihazda hangi sağlayıcının kurulu/etkin olduğu da test raporuna yazılmalıdır.

## Depoda doğrulanan entegrasyon noktaları ve eksikler

- Telefon/tablet uygulamasında `MobileApplication.onCreate()` ortak servis sağlayıcısını kaydetmek için uygun başlangıç noktasıdır.
- TV uygulamasında karşılığı `MainApplication.onCreate()` metodudur.
- Telefon/tablet giriş ekranı `CodeActivity` tabanlıdır. Mevcut yükleme yetkilendirmesi `ActivityResultLauncher` kullanıyor; yeni hesap seçimi akışı bu ekrandan ayrı tutulmalıdır.
- TV giriş ekranı `LeanbackActivity` tabanlıdır. TV akışı D-pad uyumlu ayrı bir başlatma/sonuç işleyicisi gerektirir.
- Telefon uygulamasındaki `play-services-auth:22.0.0` bağımlılığı yalnızca YouTube yükleme yetkilendirmesinde kullanılıyor. TV modülünde bu bağımlılık yok. Yalnızca bağımlılık eklemek Google hesabı girişini etkinleştirmez.
- Depoda `google-services.json`, OAuth istemci kimliği, `default_web_client_id` veya `client_id` yapılandırması bulunamadı. Gerçek Google kimlik doğrulaması için Google Cloud projesinde uygulama paketleri ve imza sertifikalarıyla eşleşen OAuth istemcileri gerekir.
- Uygulama kimlikleri: telefon/tablet `com.haytube.app`; TV `com.haytube.tv` (ayrıca beta/F-Droid varyantları vardır). Debug ve dağıtım imzalarının SHA-1 parmak izleri ayrıca tanımlanmalıdır. Gizli anahtarlar kaynak koduna yazılmamalı; gerekiyorsa CI değişkenleri kullanılmalıdır.
- Google Cloud projesi veya OAuth istemci kimliği uydurulmamalıdır. Bu yapılandırma mevcut değilse gerçek hesap sağlayıcısı güvenli biçimde tamamlanamaz.

## Uygulama sırası

1. Google Cloud / Google Auth Platform projesini ve uygulama OAuth istemcilerini yapılandır.
2. Google Play services ve microG/GmsCore sürümlerinde Credential Manager Google ID Token uyumluluğunu gerçek cihazda doğrula.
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
