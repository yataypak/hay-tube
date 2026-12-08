# HayTube Google Hesap Girişi — Teknik Plan

## Mevcut durum

- YouTube cihaz koduyla giriş akışı korunur ve yedek yöntemdir.
- MediaServiceCore tarafında harici OAuth hesap modeli ve token sağlayıcı arayüzü vardır.
- Her iki uygulama da `AndroidAccountManagerOAuthProvider` sağlayıcısını kaydeder. Sağlayıcı Android sistem Google hesap seçicisini açar, `com.google` hesabı üzerinden YouTube OAuth kapsamı için GmsCore/microG kimlik doğrulayıcısına başvurur ve erişim anahtarını yalnızca AccountManager önbelleğinde tutar. Uygulama tarafında token kalıcı depolanmaz. Hesap kimliği e-posta yerine SHA-256 özetiyle temsil edilir. Sağlayıcı henüz gerçek GMS/microG cihazlarında doğrulanmamıştır; Google hesabı görünürlüğü ve OAuth istemci kaydı cihaz/uygulama imzasına bağlı olabilir.
- Telefon/tablet ve TV uygulamalarında Android AccountManager tabanlı Google sağlayıcısı kaydedilmiştir. Sistem hesap seçimi ve YouTube kapsamı izni kodlanmıştır; gerçek GMS/microG cihaz doğrulaması ve derleme hâlâ beklenmektedir.
- Telefon/tablet ve TV uygulamalarında ortak `ExternalOAuthActivityHost` yaşam döngüsü köprüsü eklenmiş ve her iki `Application.onCreate()` metodundan kaydedilmiştir. Bu yalnızca öndeki Activity'yi zayıf referansla sunar; Google kimlik doğrulaması yapmaz.

## Google Identity mimarisi

Android tarafında iki ayrı işlem gerekir:

1. Hesap kimliği: Credential Manager / Sign in with Google üzerinden Google ID Token ve hesap profilini almak.
2. YouTube API yetkisi: AuthorizationClient ile `https://www.googleapis.com/auth/youtube` kapsamını istemek.

AuthorizationClient tek başına hesap e-posta/ad bilgisini sağlamaz. Google dokümanları oturum açma ve API yetkilendirmesini ayrı akışlar olarak tanımlar:
- Credential Manager / Sign in with Google: https://developer.android.com/identity/sign-in/credential-manager
- Sign in with Google: https://developer.android.com/identity/sign-in/credential-manager-siwg
- AuthorizationClient: https://developer.android.com/identity/authorization

OAuth izin penceresi UI gerektirebileceğinden, `selectAccount(scopes)` hesap seçimiyle birlikte istenen YouTube kapsamı için gerekli kullanıcı onayını tamamlamalıdır. `requestToken()` etkileşimsiz olmalı; medya katmanı token isteğini IO iş parçacığında yapar. Bu ayrım, arka plan iş parçacığından izin ekranı açma hatasını önler.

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
- Her iki uygulama da `ExternalOAuthActivityHost.register(this)` çağırır. Köprünün Activity resume/pause davranışını denetleyen Robolectric birim testi eklendi (`ExternalOAuthActivityHostTest`). Test henüz CI kotası nedeniyle çalıştırılamadı. Köprü `Application.ActivityLifecycleCallbacks` ile öndeki Activity'yi izler, yalnızca `WeakReference` tutar ve Activity duraklatıldığında/yok edildiğinde referansı temizler. Sağlayıcı, Activity'yi yalnızca kullanıcı arayüzü açan çağrıyı başlatırken almalı; statik/güçlü referansla saklamamalıdır.
- Her iki uygulamanın Activity tabanı `common/.../MotherActivity.java` sınıfından gelir; bu sınıf `FragmentActivity` türevidir.
- `MotherActivity`, eski `onActivityResult` akışı için `addOnResult()` geri çağırım köprüsü sunar. Credential Manager akışında bu eski köprüye ihtiyaç olduğu varsayılmamalı; kullanılan API'nin kendi çağrı/iptal modeline uyulmalıdır.
- Telefon/tablet giriş ekranı `CodeActivity` tabanlıdır ve yalnızca mevcut YouTube cihaz kodu akışını gösterir. Google hesabı seçimi bu ekrana eklenmiş değildir.
- Telefon uygulamasındaki `YouTubeUploadAuthorization`, yalnızca kullanıcı video yüklemeyi başlattığında `AuthorizationClient` ile `youtube.upload` izni ister. Bu, Google hesabı ile HayTube oturumu açma özelliği değildir. İzin çözümlemesi için çağıran ekrandan `ActivityResultLauncher` verilir.
- TV giriş ekranı `LeanbackActivity` tabanlıdır. TV akışı D-pad ile kullanılabilen ayrı bir hesap seçimi ve yetkilendirme ekranı gerektirir.
- Telefon uygulamasında `play-services-auth:22.0.0` bağımlılığı vardır. TV modülünde bu bağımlılık yoktur. Yalnızca bağımlılık eklemek Google hesabı girişini etkinleştirmez.
- Depoda `google-services.json`, OAuth istemci kimliği, `default_web_client_id` veya `client_id` yapılandırması bulunamadı. Gerçek Google kimlik doğrulaması için Google Cloud projesinde uygulama paketleri ve imza sertifikalarıyla eşleşen OAuth istemcileri gerekir.
- Uygulama kimlikleri: telefon/tablet `com.haytube.app`; TV `com.haytube.tv` (ayrıca beta/F-Droid varyantları vardır). Debug ve dağıtım imzalarının SHA-1 parmak izleri ayrıca tanımlanmalıdır. Gizli anahtarlar kaynak koduna yazılmamalı; gerekiyorsa CI değişkenleri kullanılmalıdır.
- Google Cloud projesi veya OAuth istemci kimliği uydurulmamalıdır. Bu yapılandırma mevcut değilse gerçek hesap sağlayıcısı güvenli biçimde tamamlanamaz.

## Uygulama sırası

1. Google Cloud / Google Auth Platform projesini ve uygulama OAuth istemcilerini yapılandır.
2. Google Play services ve microG/GmsCore sürümlerinde Credential Manager Google ID Token uyumluluğunu gerçek cihazda doğrula.
3. Ortak Activity yaşam döngüsü köprüsünü her iki uygulamada kaydet. **Tamamlandı:** `ExternalOAuthActivityHost` iki Application sınıfında da kayıtlı.
4. **Tamamlandı (kod düzeyinde):** Ortak AccountManager sağlayıcısını oluştur; hesap seçimi, iptal ve hata durumlarını bağla.
5. **Tamamlandı (kod düzeyinde):** Sağlayıcıyı telefon/tablet ve TV uygulamalarına kaydet.
6. **Bekliyor:** Google Play services ve microG/GmsCore cihazlarında hesap seçimi ve token alma testleri.
7. **Bekliyor:** Token yenileme, hesap değiştirme ve kaldırma senaryolarını gerçek cihazlarda doğrula.
8. **Bekliyor:** YouTube kanal listesini, abonelikleri ve kullanıcı verilerini gerçek hesapla doğrula.
9. Cihaz kodu akışını Google sağlayıcısı bulunmadığında yedek olarak koru.

## Kabul ölçütleri

- Hesap seçilmeden oturum açılmış görünmemeli.
- Token veya kimlik belirteci günlük kaydına yazılmamalı.
- Kısa ömürlü erişim anahtarı hesap verisi olarak kalıcı depolanmamalı.
- Kullanıcı iptal ederse mevcut cihaz kodu oturumu bozulmamalı.
- Hesap değiştirildiğinde önceki hesaba ait veriler yeni hesaba karışmamalı.
- Xiaomi Mi Box ve en az bir telefon üzerinde gerçek test yapılmadan özellik tamamlandı sayılmamalı.


## Sağlayıcı uygulama durumu (2026-12-08)

- `AndroidAccountManagerOAuthProvider` ortak modüle eklendi ve hem mobil hem TV `Application.onCreate()` içinde kaydediliyor.
- Hesap seçimi Android `AccountManager` sistem seçicisiyle yapılıyor; YouTube kapsamı için izin isteği hesap seçiminin parçası.
- Erişim anahtarı uygulama tercihine yazılmıyor. Token, GmsCore/microG AccountManager önbelleğinden sessiz şekilde isteniyor.
- Süreç yeniden başlatıldığında hesabı bulabilmek için yalnızca hesap adı ile SHA-256 kimlik eşlemesi uygulamanın özel tercihlerinde tutuluyor; bu bir OAuth token veya parola değil.
- Kullanıcı bir Google hesabına bağlı son YouTube kanalını kaldırdığında yerel hesap adı eşlemesi de siliniyor; başka kanallar aynı Google hesabını kullanıyorsa eşleme korunuyor.
- Seçim penceresi iptal edilirse Activity geri çağrısı ve bekleyen token isteği temizleniyor. Activity sonuç dağıtımı callback listesinin değişmesinden etkilenmeyecek şekilde düzenlendi.
- Android TV'de sistem hesap seçici Activity'si yoksa kullanıcıya açık hata veriliyor; TV cihazlarında gerçek GmsCore/microG testi henüz yapılmadı.
- Derleme doğrulaması GitLab CI kota engeli nedeniyle yapılamadı. Bu entegrasyon henüz üretime hazır/cihazda doğrulanmış kabul edilmemelidir.


## Hesap değiştirme güvenliği (2026-12-08)

- MediaServiceCore `YouTubeSignInService.invalidateCache()` artık önbellek temizlenirken Retrofit ortak başlıklarından önceki hesaba ait `Authorization` ve `X-Goog-Pageid` değerlerini de kaldırır. Böylece hesap değişimi sonrasında yeni token alınana kadar eski hesaba ait başlıkların isteklerde kalması engellenir.
- Bu düzeltme MediaServiceCore `haytube-google-auth` dalına `39399de0f90f23c283ff3ce40ecb38ec66236d0e` commit'iyle işlendi. HayTube CI alt modülü bu dalın güncel ucundan çekiyor; yine de derleme ve cihaz testi yapılmadan doğrulanmış kabul edilmemelidir.

- Uygulama başlangıcında seçili hesap harici OAuth hesabıysa ilk token yenileme artık `Schedulers.io()` üzerinde başlatılır; GmsCore/AccountManager beklemesi ana iş parçacığında yapılmaz. Diğer çalışma zamanı `checkAuth()` çağrılarının tüm UI yolları ayrıca denetlenmelidir.

- `YouTubeSignInService.isSigned()` artık harici OAuth sağlayıcısının kayıtlı olmasını tek başına yeterli saymaz; seçili Google hesabı için gerçek Authorization başlığı kurulmuş ve Retrofit başlığıyla eşleşiyor olmalıdır. Böylece başlangıç token yenilemesi sürerken veya yenileme başarısızken arayüzün hesabı yanlışlıkla oturum açık göstermesi önlenir.
- Abonelik (`getSubscriptions`) ve izleme geçmişi (`getHistory`) gözlemlenebilir metotları ortak `checkSigned()` yolundan geçer; kontrol gerçek API isteğinden hemen önce yetkilendirme başlıklarını günceller. Ancak uygulama tarafındaki gözlemci zamanlayıcısı ve cihaz üstü API yanıtları henüz test edilmedi.

- Beğeni/beğeniyi kaldırma, beğenmeme, abonelikten çıkma/abone olma ve izleme/arama geçmişi işlemlerinin tamamı `ActionsService` içinde de işlem öncesi `checkAuth()` çağırır. Yetkilendirme başlığı kurulamamışsa istek gönderilmez; böylece hesap değişiminden sonra eski/boş Authorization başlığıyla sessizce işlem yapılması önlenir.
- Bu işlemler Retrofit'in senkron `execute()` çağrısını kullandığından uygulamadaki gözlemlenebilir işlem yolları üzerinden arka plan iş parçacığında çalıştırılmalıdır. Kaynakta beğeni ve abonelik gözlemleri `RxHelper.fromRunnable(...)` ile sarılmış; gerçek cihazda thread ve sunucu yanıtı doğrulaması hâlâ bekliyor.


## Video yüklemede hesap eşleştirme (2026-12-08)

- Harici Google/GmsCore oturumuyla giriş yapılmışsa yükleme işi, seçili YouTube kanalının harici Google hesap kimliğini (token veya parola olmayan sabit hesap tanıtıcısı) WorkManager verisine ekler.
- Arka plan işçisi erişim token'ını Android AccountManager/GmsCore üzerinden tam bu hesap için yeniden alır. Böylece yükleme sırasında cihazdaki varsayılan veya başka bir Google hesabına sessizce geçilmez.
- Eski YouTube cihaz kodu oturumları için mevcut AuthorizationClient yükleme yolu korunmuştur.
- Bu değişiklik kaynak kodunda doğrulandı; GitLab CI kotası dolu olduğu için derleme işi başlatılamadı. Gerçek cihazda Google hesabı/kanal eşleşmesi ve yükleme testi henüz yapılmadı.


## Kanal seçimi ve video yükleme güvenliği (2026-12-08)

- Harici Google hesabı bağlanırken YouTube'un hesap listesinde işaretlediği `isSelected` kanal artık korunuyor; listenin ilk kanalını gelişigüzel seçmiyor. Sunucu seçili kanal işaretini göndermeyen eski/eksik yanıtlarda yeni bağlanan hesabın ilk kanalı seçiliyor. MediaServiceCore commit'i: `6eebdd79cec93024d194335f79ac53c8fe777d86`; eksik işaret durumundaki yeni hesap seçimi de `c439a207e4e8a8a9f6b29c5e6343f0b8b8b5f98c` ile güvenceye alındı.
- Video yükleme, Google hesabının OAuth token'ı ile YouTube Data API v3 `videos.insert` uç noktasını kullanıyor. HayTube'un iç YouTube kanal profiline ait `pageIdToken` bu Data API uç noktasında kanal seçici olarak desteklenmiyor. Dolayısıyla bir Google hesabında birden fazla kanal varsa, seçili kanalın hedef olacağını varsaymak güvenli değil.
- Mobil yükleme artık seçili HayTube kanalının `pageIdToken` değerini yükleme işine taşır. İşçi, `videos.insert` çağrısında kullanacağı aynı taze OAuth token ile önce `channels.list?part=id&mine=true` isteği yapar.
- API tam olarak tek bir kanal döndürmeli ve dönen kanal kimliği HayTube'da seçili kanal kimliğiyle birebir eşleşmelidir. Sıfır/çoklu kanal, eksik kimlik, yetki hatası veya uyuşmazlıkta yükleme başlamadan durdurulur. Token yenilenerek devam edilen yüklemelerde ilk kontrolün ardından aynı hesap için token yenileme yapılır; hesap kimliği WorkManager işine sabitlenmiştir.
- Bu kontrol, standart Data API'nin genel bir kanal hedefleme parametresi sunmamasını telafi etmek için güvenli bir ön kontroldür; Brand Account ve GmsCore/microG cihazlarında gerçek API yanıtı henüz doğrulanmadığından her durumda kesin başarı garantisi vermez. Eşleşme doğrulanamıyorsa sistem kapalı kalır, yanlış kanala yüklemeyi denemez.
- `onBehalfOfContentOwnerChannel` seçeneği yalnızca YouTube CMS içerik ortaklarına yöneliktir; normal kullanıcılar için çözüm olarak kullanılmaz: https://developers.google.com/youtube/data/reference/rest/v3/videos/insert
- Bu değişiklikler kaynak koduna işlendi. GitLab CI kotası nedeniyle Android derlemesi ve gerçek cihaz testi doğrulanmış değildir.
