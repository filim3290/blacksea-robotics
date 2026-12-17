# BLACKSEA ROBOTICS — GOOGLE PLAY YAYIN KURAL DOSYASI

**Kontrol tarihi:** 17 Aralık 2026  
**Amaç:** Google AI Studio içinde hâlihazırda geliştirilmekte olan Blacksea Robotics Android uygulamasını, mevcut proje ve kullanıcı verilerini koruyarak Google Play'e gönderim öncesinde teknik, güvenlik, gizlilik, içerik, kullanıcı deneyimi ve mağaza hazırlığı açısından denetlenebilir hâle getirmek.

> **Mevcut proje çalışma kuralı:** Bu şartname, Google AI Studio'da zaten açık olan Blacksea Robotics projesi içindir. Yeni proje oluşturulmayacak, mevcut proje sıfırlanmayacak ve kullanıcıdan kaynak kodu tekrar yüklemesi istenmeyecek. Bütün uygulanabilir işler mevcut çalışma alanında tek ve bütünleşik bir geliştirme çalışması olarak tamamlanacak. Mevcut uygulama/paket kimliği ve kalıcı yayın yapılandırması korunacak.

> **Önemli:** Bu dosya Google Play'in resmi politikalarının yerine geçmez ve uygulamanın otomatik olarak onaylanacağını garanti etmez. Google politikaları değişebilir. Yayın gününde Play Console'daki güncel uyarılar ve aşağıdaki resmî bağlantılar yeniden kontrol edilmelidir. Hukuki yükümlülükler, özellikle öğrencilerin/çocukların verileri, okul verileri ve Türkiye'deki kişisel veriler bakımından yetkili bir yetişkin/kurum tarafından ayrıca değerlendirilmelidir.

---

## 1. Proje için temel ürün kararı

Blacksea Robotics; robotik takımının üyeleri, öğretmenleri ve yetkili yöneticileri arasında görev, duyuru, takvim, envanter, robot/laboratuvar çalışmaları ve ekip koordinasyonunu sağlayan bir uygulamadır. Projede hâlihazırda bulunan özellikler önce incelenmeli; yalnızca gerçekten mevcut veya proje kapsamında açıkça gerekli olanlar korunmalı ya da geliştirilmelidir.

### 1.1 Navigasyon sadeleştirmesi — zorunlu

- Ana navigasyonda ayrı bir **“Takımlar” sekmesi/sayfası bulunmayacak**. Bu ayrı alanın kullanıcıyı karıştırdığı kabul edilerek kaldırılacak.
- Bu karar, çoklu takım desteğinin, takım verilerinin veya kullanıcıların silinmesi anlamına gelmez. Mevcut Firebase verileri ve çoklu takım/organizasyon izolasyonu korunacak.
- Kullanıcının aktif takımı, en doğal yerde küçük ve anlaşılır bir bağlam seçicisi olarak gösterilecek. Öncelik sırası: ana ekran üst alanı veya profil/ayarlar. Kullanıcı birden fazla takıma üyeyse takım değiştirme buradan yapılacak.
- Takım oluşturma, davet, üye yönetimi ve rol atama gibi yönetim işlemleri, mevcut uygulama yapısında en uygun olan **Profil/Ayarlar > Takım Yönetimi** veya mevcut bir **Yönetim** alanına taşınacak. Bu ekran yalnızca yetkili öğretmen/kaptan/yönetici rollerine gösterilecek.
- Takım yönetimi işlemleri rol bazlı yetkilendirilecek. Kullanıcı kendi rolünü, başka kullanıcının rolünü veya takım üyeliğini istemci tarafından doğrudan değiştiremeyecek.
- Eski “Takımlar” ekranının bağlantıları, alt navigasyon öğeleri, yönlendirmeleri ve yinelenen menü girişleri temizlenecek. Veri tabanı koleksiyonları ve kayıtları, ayrıca gerekmedikçe silinmeyecek.

### 1.2 Yinelenen özelliklerin tekilleştirilmesi — zorunlu

- Kod tabanı, tüm sekmeler ve ekranlar işlev bazında taranacak.
- Aynı işi yapan iki veya daha fazla ekran/aksiyon varsa, en anlaşılır, en kısa kullanıcı yoluna sahip ve bağlam olarak en uygun olan tek ana konum seçilecek.
- Diğer konumlardaki yinelenen ekranlar, formlar, kartlar, butonlar ve navigasyon girişleri kaldırılacak veya tek ana ekrana yönlendiren sade bağlantılar hâline getirilecek.
- Ayrı amaçları olan özellikler yalnızca benzer görünüyor diye birleştirilmeyecek. Örneğin görev oluşturma ile görev takibini birbirinden ayırmak gerekiyorsa, aynı veriyi yöneten tutarlı bir akış oluşturulacak.
- Hiçbir özelliğin yetkisi, veri kapsamı veya geçmiş kayıtları sırf arayüz sadeleşsin diye kaybolmayacak.
- Değişiklik öncesi ve sonrası ekran/özellik haritası hazırlanacak. Her işlevin tek bir “asıl sahibi” (canonical screen) bulunacak.

### 1.3 Tasarım ilkeleri

- Sade, modern, profesyonel, tutarlı Blacksea Robotics görünümü.
- Gereksiz kart, renk, ikon, menü ve sekme kalabalığı oluşturma.
- Metin ve arka plan arasında yeterli kontrast; renk tek başına durum göstergesi olmamalı.
- Türkçe arayüzde doğru karakterler, tutarlı terimler ve doğal dil.
- Küçük ekranlarda taşma, üst üste binme, kesilen metin veya erişilemeyen buton olmamalı.
- Dokunma alanları yeterince büyük; ekran okuyucu etiketleri, anlamlı içerik sırası ve erişilebilir kontrast sağlanmalı.
- Açık/koyu tema kullanılıyorsa her ikisi de ayrı ayrı test edilmeli.
- Boş durum, yükleniyor, başarı, çevrimdışı, izin reddedildi ve hata durumları tasarlanmalı.

---

## 2. Google Play'in temel teknik şartları

### 2.1 Android hedef API

- **17 Aralık 2026 itibarıyla Google Play'e gönderilecek yeni uygulamalar ve uygulama güncellemeleri için API 36 veya üzeri hedeflenmelidir.** Bu şart 31 Ağustos 2026'dan itibaren geçerlidir.
- `targetSdk` / `targetSdkVersion`, Android Gradle Plugin, Gradle, Kotlin/Java ve Firebase/Google kütüphaneleri birbiriyle uyumlu, bakımı sürdürülen ve desteklenen bileşen seviyelerinde olmalı.
- Yalnızca derleme hatasını gizlemek için SDK hedef API seviyesi düşürülmemeli.
- `minSdk` mümkün olduğunca geniş cihaz uyumluluğu sağlayacak şekilde, kullanılan kütüphaneler ve gerçek ihtiyaçlar dikkate alınarak seçilmeli; gereksiz yere yükseltilmemeli.
- Güncel Android API seviyelerindeki izin, bildirim, depolama, kenardan kenara (edge-to-edge) ve arka plan çalışma davranışları test edilmeli.

### 2.2 Paket kimliği ve dağıtım

- Uygulamaya kalıcı ve benzersiz bir `applicationId` / paket adı verilmeli. Paket adı yayın öncesi kesinleştirilmeli; sonradan değiştirilmesi ayrı uygulama olarak değerlendirilmesine yol açabilir.
- Mevcut uygulama ve Play Console kimliği korunmalı. Bu çalışma kapsamında yeni uygulama kimliği veya yeni yayın etiketi oluşturulmamalı; mevcut yayın tanımlayıcıları sebepsiz yere değiştirilmemeli.
- Google Play için tercihen imzalı **Android App Bundle (`.aab`)** üretilmeli.
- Yeni uygulama için Play App Signing süreci kullanılmalı; upload key güvenli saklanmalı. Keystore, özel anahtar, servis hesabı JSON'u, OAuth istemci sırları veya diğer gizli bilgiler kaynak koda ya da GitHub deposuna eklenmemeli.
- Debug/test yapılandırması üretim derlemesine taşınmamalı. Test menüsü, sabit test hesabı, örnek yönetici girişi veya gizli erişim kapısı bırakılmamalı.
- Release derlemesi temiz bir ortamda alınmalı ve gerçek cihazda kurulup test edilmeli.

### 2.3 Yeni kişisel geliştirici hesabı test şartı

- 13 Kasım 2023'ten sonra oluşturulan yeni kişisel Play Console hesapları için, üretime erişim başvurusu öncesi en az **12 test kullanıcısının 14 gün kesintisiz kapalı teste katılması** şartı uygulanabilir. Bu şart geliştirici hesabının türüne ve güncel Play Console durumuna göre kontrol edilmeli.
- Play Console'daki üretim erişimi başvurusunun soruları doğru cevaplanmalı; test süreci ve test geri bildirimleri belgelenmeli.

---

## 3. Google Play Console ve mağaza gönderim gereklilikleri

- Uygulama adı, kısa açıklama, uzun açıklama, ikon, ekran görüntüleri, tanıtım görselleri ve destek bilgileri gerçek uygulama işlevlerini doğru anlatmalı.
- Uygulamada bulunmayan özellikler mağaza açıklamasında varmış gibi gösterilmemeli.
- Ekran görüntüleri çalışan gerçek uygulamadan alınmalı; aldatıcı arayüz, sahte puan, sahte yorum veya gerçek dışı iddia kullanılmamalı.
- Mağaza görsellerinde yapay zekâ ile oluşturulmuş/düzenlenmiş içerik kullanılıyorsa, Play Console'da ilgili varlık için sunulan yapay zekâ içerik etiketleme/deklarasyon adımı güncel kurallara göre tamamlanmalı.
- Play Console **App content / Uygulama içeriği** alanındaki tüm zorunlu deklarasyonlar tamamlanmalı:
  - Gizlilik politikası
  - Reklam beyanı
  - Uygulamaya erişim ve inceleme talimatları
  - Hedef kitle ve içerik
  - İçerik derecelendirme anketi (IARC)
  - Data safety / Veri güvenliği beyanı
  - Gerekirse hassas izin deklarasyonları
  - Hesap silme ve veri silme alanları
- İçerik derecelendirme anketi gerçek içerik ve iletişim özellikleri üzerinden dürüstçe doldurulmalı. “Derecelendirilmemiş” durumda bırakılmamalı.
- Uygulamada giriş zorunluysa Google inceleme ekibine çalışan demo hesap, rol bilgisi, giriş talimatı ve gerekli erişim adımları sağlanmalı. İnceleme hesabı gerçek kullanıcıların özel verilerini içermemeli.
- Uygulama inceleme sırasında çalışır durumda olmalı; sunucu, Firebase, AI servisleri veya test hesapları erişilebilir olmalı.

---

## 4. Gizlilik politikası ve veri güvenliği

### 4.1 Gizlilik politikası

- Her uygulamada, kişisel/hassas veri toplanmasa dahi, uygulamaya özel gizlilik politikası bulunmalı.
- Gizlilik politikası hem uygulama içinde kolayca bulunmalı hem Play Console mağaza alanına eklenmeli.
- Politika URL'si HTTPS kullanmalı; dünya genelinden erişilebilir, oturum açma istemeyen, coğrafi engeli bulunmayan standart ve değiştirilemeyen bir web sayfası olmalı. PDF veya yalnızca indirilebilir dosya olarak sunulmamalı.
- Metin; uygulamanın adını ve geliştirici/işletmeci bilgisini, iletişim yolunu, veri türlerini, toplama amaçlarını, işleme/paylaşım taraflarını, güvenlik önlemlerini, saklama sürelerini ve silme yöntemlerini açıklamalı.
- Gerçekte toplanmayan veriler toplanıyormuş gibi yazılmamalı; toplanan hiçbir veri de gizlilik politikasından veya Data safety beyanından atlanmamalı.
- Geliştirici adı, destek e-postası, web alan adı, saklama süresi gibi bilinmeyen bilgiler uydurulmamalı. Eksik bilgiler açıkça `[TAMAMLANACAK]` olarak işaretlenmeli.

### 4.2 Veri envanteri ve Data safety

Önce uygulama kodu ve bütün üçüncü taraf SDK'ları incelenerek aşağıdaki tablo gerçek duruma göre doldurulmalı:

| Veri grubu | Olası örnek | Kontrol edilmesi gereken |
|---|---|---|
| Hesap/kimlik | Firebase UID, Google hesap e-postası, görünen ad, profil fotoğrafı | Hangi alanlar gerçekten kaydediliyor? |
| Takım/rol | takım üyeliği, görev, rol, yetki | Hangi kullanıcılar görebiliyor? |
| Kullanıcı içeriği | mesaj, yorum, rapor, duyuruya katkı | Başka kullanıcılara görünür mü? |
| Dosyalar | profil fotoğrafı, robot/çalışma fotoğrafı, ekler | Nerede saklanıyor, kim erişebiliyor? |
| Kullanım/teknik | çökme raporu, tanılama, analiz, cihaz bilgisi | Hangi SDK otomatik topluyor? |
| AI istekleri | kullanıcının yazdığı soru, gönderilen bağlam | Dış AI sağlayıcısına gidiyor mu, saklanıyor mu? |

- Firebase Authentication, Firestore, Storage, Cloud Functions, Crashlytics, Analytics ve diğer tüm SDK'lar tek tek kontrol edilmeli. Yalnızca projede gerçekten kullanılanlar beyan edilmeli.
- Data safety formundaki cevaplar, uygulama davranışı, SDK dokümantasyonu ve gizlilik politikasıyla birebir tutarlı olmalı.
- Veri aktarımı ve depolama HTTPS/TLS ile yapılmalı. Gizli anahtarlar, kimlik doğrulama belirteçleri ve kişisel veriler loglara yazılmamalı.
- Gereksiz veri toplanmamalı. Özellik için gerekli olmayan doğum tarihi, telefon numarası, konum, rehber, reklam kimliği veya başka hassas veriler istenmemeli.
- Kullanıcıya ait veriler amaç için gerekli süre kadar saklanmalı. Saklama süresi ve silme işlemi açıkça belgelenmeli.

### 4.3 Hesap silme — uygulama içi ve dış web yolu

Uygulama hesap oluşturmayı destekliyorsa:

- Kullanıcı, uygulama içinde kolayca bulabileceği **Profil/Ayarlar > Hesabımı Sil** yoluyla silme isteği başlatabilmeli.
- Ayrıca uygulamayı kaldırmış veya açamayan kullanıcıların erişebileceği dış bir web sayfası/istek yolu sağlanmalı ve URL Play Console'daki ilgili alana girilmeli.
- Dış web sayfası herkese açık, çalışır, Blacksea Robotics uygulamasını açıkça tanımlayan ve kullanıcıyı yeniden uygulamayı indirmeye zorlamayan bir yol olmalı.
- Hesap silme yalnızca oturumu kapatmak, hesabı askıya almak veya profil görünürlüğünü kapatmak olmamalı.
- Firebase Authentication hesabı ile birlikte ilgili Firestore belgeleri, Storage dosyaları, kişisel profil bilgileri, bildirim tokenları ve kullanıcıya bağlı diğer veriler de silinmeli veya geçerli bir saklama gerekçesi varsa politika içinde açıklanmalı.
- Ortak takım kayıtları (ör. bir görevin geçmiş kaydı) başka üyelerin işleyişini bozmayacak şekilde ele alınmalı. Kullanıcıya bağlı kişisel alanlar silinmeli; ortak kayıtların tutulması gerekiyorsa kişisel tanımlayıcılar uygun biçimde kaldırılmalı ve bu istisna açıkça açıklanmalı.
- Kritik silme işlemleri sunucu tarafında güvenli yapılmalı. Firebase Admin SDK servis hesabı anahtarı mobil istemciye konmamalı. Gerekirse doğrulanmış kullanıcının yetkisi denetlenen Cloud Function/HTTPS endpoint kullanılmalı.
- Yetkisiz silmeyi önlemek için gerektiğinde yeniden kimlik doğrulama istenmeli; bu işlem kullanıcıyı gereksiz yere zorlaştırmamalı.
- Silme başarısız olursa kullanıcıya dürüst ve anlaşılır durum bilgisi verilmeli; arka planda silinmemiş veriye “silindi” denmemeli.
- Dış silme sayfası/endpoint henüz gerçek bir alan adına dağıtılmadıysa sahte URL oluşturma. Uygulama içi kodu ve dağıtılacak web kaynağını hazırla; canlı URL'yi `[CANLI HESAP SİLME URL'Sİ]` olarak işaretle.

---

## 5. Firebase, kimlik doğrulama ve yetkilendirme güvenliği

- Google ile giriş, Firebase Authentication üzerinden doğru yapılandırılmalı. Başarılı giriş, iptal, yanlış yapılandırma, bağlantı yokluğu, token süresi dolması ve tekrar oturum açma durumları ele alınmalı.
- `google-services.json` gibi yapılandırma dosyaları kaynak kod deposuna eklenmeden önce içeriği incelenmeli. Firebase API anahtarının tek başına servis hesabı anahtarı olmadığı unutulmamalı; ancak API anahtarları uygun API/kısıtlamalarla korunmalı.
- Firebase Admin SDK anahtarları, service account JSON, özel imza anahtarları ve OAuth client secret mobil uygulama içine asla konmamalı.
- Firestore ve Storage güvenlik kuralları **varsayılan olarak reddet** yaklaşımıyla yazılmalı. `allow read, write: if true` gibi açık erişim kuralları kesinlikle kullanılmamalı.
- Bir kullanıcı yalnızca üyesi olduğu takımın verisine erişebilmeli. Her okuma/yazma işleminde `teamId`/organizasyon bağlamı ve üyelik doğrulanmalı.
- Kullanıcı rolü istemciden gelen bir alan olarak güvenilir kabul edilmemeli. Öğretmen, kaptan, yazılım, mekanik, PR veya normal üye yetkileri güvenilir sunucu kaynağından doğrulanmalı.
- Kullanıcı kendisini öğretmen/kaptan/yönetici yapamamalı; rol atama ve üyelik değişikliği yetkisi yalnızca yetkili rollerle sınırlandırılmalı.
- Çoklu takım verileri birbirine karışmamalı. Bir takımın yöneticisi başka takımın üyelerini/verilerini görememeli veya değiştirememeli.
- Firebase Emulator Suite veya mevcut uygun test altyapısıyla olumlu ve olumsuz güvenlik testleri yazılmalı. Testlerde yetkisiz takım okuması, rol yükseltme, başka kullanıcının profilini değiştirme, Storage yolunu tahmin ederek dosya okuma/yazma ve hesap silme yetkisizliği denenmeli.
- Firebase App Check ve Play Integrity, uygulama/arka uç için uygun şekilde değerlendirilmeli. Önce izleme/test modu, ardından gerçek trafik doğrulandıktan sonra enforcement açılmalı; yanlış yapılandırmayla tüm kullanıcılar kilitlenmemeli.
- Hatalar kullanıcıya anlaşılır gösterilmeli, fakat veritabanı yolu, güvenlik kuralı, token veya iç sunucu ayrıntıları açığa çıkarılmamalı.

---

## 6. Kullanıcı içeriği ve moderasyon (UGC)

Takım odaları, sohbet, yorum, fotoğraf, dosya, duyuru katkısı veya başka kullanıcıların görebildiği içerik varsa bunlar kullanıcı tarafından oluşturulan içerik (UGC) olarak değerlendirilmelidir.

- Kullanıcı içerik oluşturmadan önce açık ve erişilebilir Kullanım Koşulları/Topluluk Kuralları'nı görmeli ve kabul etmeli. Bu kabul atlanamamalı; kabul zamanı ve kabul edilen belgeyi tanımlayan belge kimliği kaydedilmeli. Metin değişirse yeniden kabul alınmalı.
- Kurallar; taciz, zorbalık, tehdit, nefret, cinsel içerik, kişisel bilgilerin izinsiz paylaşılması, spam, yasa dışı içerik ve uygunsuz davranışları yasaklamalı.
- Uygulama içinde içerik ve kullanıcı bildirme yolu bulunmalı. Bildirimler moderatör/öğretmen/yetkili kişiye ulaşmalı; raporlanan içeriğin kim tarafından bildirildiği raporlanan kişiye gösterilmemeli.
- Bire bir etkileşim/mesajlaşma varsa kullanıcı engelleme özelliği bulunmalı.
- Okul/takım gibi üyeleri doğrulanmış sınırlı bir grupta kullanılsa bile kullanıcı ve içerik bildirme özelliği sağlanmalı.
- Moderasyon süreci tanımlanmalı: bildirim inceleme, içerik kaldırma, kullanıcıyı uyarma, geçici kısıtlama, kalıcı erişim kaldırma ve itiraz/iletişim adımları.
- Raporlar ve moderasyon kayıtları yalnızca yetkili kişilerce görülebilmeli.
- Uygulama, kullanıcıları uygunsuz içerik üretmeye teşvik eden ödül, rozet veya sıralama mekanizmaları içermemeli.
- UGC özelliği gerçekte yoksa sırf politika listesinde yer alıyor diye sahte sohbet veya paylaşım özelliği eklenmemeli.

---

## 7. Yapay zekâ özelliği varsa

Blacksea'de AI asistanı gerçekten bulunuyorsa:

- AI özelliğinin amacı (ör. robotik/proje desteği) açıkça belirtilmeli; yanıtların hata içerebileceği uygun yerde ifade edilmeli.
- Zararlı, istismar edici, çocukları hedef alan, aldatıcı veya Google Play politikalarına aykırı içerik üretimini azaltacak güvenlik filtreleri uygulanmalı.
- AI tarafından üretilen uygunsuz yanıtı uygulama dışına çıkmadan bildirecek **Yanıtı Bildir** özelliği bulunmalı.
- AI sağlayıcısına gönderilen veri, hangi amaçla gönderildiği ve saklama/paylaşım koşulları gizlilik politikasına yansıtılmalı. Gizli API anahtarı uygulama içine gömülmemeli; güvenli sunucu tarafı üzerinden çağrı yapılmalı.
- Öğrencilerin ad, e-posta, telefon, okul kimliği veya özel takım bilgileri gereksiz yere AI servisine aktarılmamalı. İstekler mümkün olduğunda kişisel verilerden arındırılmalı.
- AI özelliği çalışmıyorsa sahte yanıt veya yanıltıcı “başarılı” durumu gösterilmemeli.
- AI sohbeti/üretimi uygulamada yoksa bu bölüm uygulanabilir değil olarak işaretlenmeli.

---

## 8. İzinler ve cihaz verilerine erişim

- Manifest ve çalışma zamanı izinleri denetlenmeli. Yalnızca uygulamanın temel işlevi için zorunlu izinler istenmeli.
- Fotoğraf seçimi için mümkün olduğunda Android Photo Picker / sistem seçicisi kullanılmalı. Geniş `READ_MEDIA_IMAGES` veya `READ_MEDIA_VIDEO` izinleri, sistem seçicisi yeterliyse istenmemeli.
- Kullanılmayan kamera, mikrofon, konum, arka plan konumu, rehber, SMS, arama kaydı, Bluetooth, tüm dosyalara erişim ve benzeri izinler kaldırılmalı.
- Bildirim izni gerekiyorsa API 33 ve üzerindeki cihazlarda, kullanıcıya değerini açıklayan bağlamlı bir istemle istenmeli; uygulama temel işlevi bildirim izni olmadan da çalışmalı.
- Hassas izin isteniyorsa, izin penceresinden önce uygulama içinde neden gerektiği açıklanmalı. İzin reddedilince uygulama çökmemeli.
- Arka planda veri toplama varsa Google Play'in belirgin açıklama ve onay gereklilikleri kontrol edilmeli.

---

## 9. Çocuklar, gençler ve hedef kitle

- Hedef kitle Play Console'da gerçek kullanıcı kitlesine ve uygulamanın tasarımına göre seçilmeli. Daha fazla kullanıcıya ulaşmak için yanlış yaş grubu seçilmemeli.
- Uygulama okul/takım bağlamında kullanılabileceğinden, reşit olmayan kullanıcıların verileri, iletişimi, görünür profilleri ve içerik güvenliği ayrıca değerlendirilmelidir.
- Hedef kitleye çocuklar dâhilse Google Play Families Policy ve ilgili reklam/SDK kısıtlamaları uygulanabilir. Yalnızca uygulamayı “eğitim uygulaması” olarak tanımlamak bu yükümlülükleri ortadan kaldırmaz.
- Uygulama çocuklara yönelik değilse bile gerçek yaş kitlesi ve yerel hukuk dikkate alınmalı; yaş grubu beyanı gerçeğe uygun olmalı.
- Çocuklara/öğrencilere ait kişisel bilgiler herkese açık profillerde, takım dizinlerinde veya bildirimlerde gereksiz yere gösterilmemeli.
- Reklam eklemek zorunlu değil; mevcut projede reklam yoksa reklam SDK'sı ekleme ve Play Console'da “reklam içeriyor” beyanını gerçeğe uygun yap.

---

## 10. Ödemeler, reklamlar ve üçüncü taraf SDK'ları

- Uygulama içinde dijital özellik/ürün/abonelik satılmıyorsa ödeme altyapısı ekleme.
- Google Play üzerinden dağıtılan dijital özellikler için ödeme alınacaksa güncel Google Play Billing kuralları ve ülke/ürün istisnaları kontrol edilmeli. Harici ödeme ile Play kuralları dolanılmamalı.
- Reklam yoksa reklam ağı/SDK ekleme. Reklam varsa reklam beyanı, hedef kitle, çocuklara yönelik reklam sınırları ve reklam içeriğinin derecelendirmeye uygunluğu kontrol edilmeli.
- Her kütüphane ve SDK'nın güncel destek durumu, izinleri, veri toplaması, güvenlik geçmişi ve Play uyumluluğu incelenmeli.
- Kullanılmayan bağımlılıklar kaldırılmalı. SDK'nın otomatik veri toplaması Data safety ve gizlilik politikasına yansıtılmalı.

---

## 11. Test, kalite ve kararlılık

Aşağıdaki kontroller tamamlanmadan “yayına hazır” denmemeli:

- Temiz kurulum, mevcut kullanıcı verilerini koruyan güncelleme kurulumu ve uygulama kaldırma/yeniden kurma.
- Google ile giriş, çıkış, oturumun korunması, token yenileme, iptal ve bağlantı hatası.
- Her rol için izin matrisi: öğretmen, kaptan, yazılım, mekanik, PR ve normal üye gibi mevcut roller.
- Çoklu takım: takım değiştirme, takım verisinin karışmaması, üyelikten çıkarılma, yetki değişikliği.
- Görev, duyuru, takvim, envanter, robot/laboratuvar özellikleri: oluşturma, okuma, güncelleme, silme ve erişim kontrolü.
- Bildirim izni reddedildiğinde uygulamanın çalışması.
- Dosya/fotoğraf seçimi, yükleme, hata, boyut ve tür sınırları.
- Hesap silme: uygulama içi başlangıç, dış web isteği, ilişkili verilerin silinmesi, tekrar girişin engellenmesi.
- UGC varsa kabul, raporlama, engelleme, moderasyon ve rapor sonrası durum.
- AI varsa güvenlik filtreleri ve AI yanıtını bildirme.
- Zayıf/olmayan internet, yavaş yanıt, boş veri, tekrar deneme ve zaman aşımı.
- Farklı ekran boyutları ve uygulamanın desteklediği Android API seviyeleri.
- Koyu/açık tema, metin ölçeklendirme, yatay/dikey kullanım gerekiyorsa bu durumlar.
- Çökme, ANR, bellek sızıntısı, gereksiz pil/veri tüketimi.
- Release APK/AAB gerçek cihazda test edilmeli; debug yapılandırmasına bağlı kalmamalı.
- Kritik kullanıcı akışları için otomatik testler ve Firebase güvenlik kuralı testleri eklenmeli.

---

## 12. Yayın öncesi Play Console kontrol listesi

- [ ] Play Console hesap sahibi en az 18 yaşında ve doğrulanmış.
- [ ] Uygulama paket adı kesinleştirilmiş ve gerekli geliştirici/paket adı doğrulamaları tamamlanmış.
- [ ] Android hedef API en az 36.
- [ ] İmzalı AAB hazır ve Play App Signing yapılandırılmış.
- [ ] Uygulama gerçek cihazlarda test edilmiş; kritik hata/çökme yok.
- [ ] Gizlilik politikası canlı, HTTPS, herkese açık ve uygulama içinden erişilebilir.
- [ ] Hesap oluşturuluyorsa uygulama içi ve dış hesap silme yolları canlı ve test edilmiş.
- [ ] Data safety cevapları kod ve tüm SDK'larla eşleşiyor.
- [ ] Reklam beyanı doğru.
- [ ] Hedef kitle/çocuklar beyanı doğru.
- [ ] IARC içerik derecelendirmesi tamamlanmış.
- [ ] Giriş gerekiyorsa inceleme için çalışan erişim bilgileri ve açıklamalar hazır.
- [ ] UGC varsa koşul kabulü, içerik/kullanıcı bildirme ve gerektiğinde engelleme çalışıyor.
- [ ] AI üretimi varsa uygulama içi AI yanıt bildirme özelliği çalışıyor.
- [ ] Hassas izinler minimumda ve gerekli deklarasyonlar tamamlanmış.
- [ ] Mağaza açıklaması ve görselleri gerçek uygulamayla uyumlu.
- [ ] Yeni kişisel hesap için gerekiyorsa 12 kullanıcı / 14 gün kapalı test tamamlanmış ve üretim erişimi alınmış.
- [ ] Destek e-postası, geliştirici iletişim bilgileri ve gerekli web sayfaları gerçek ve erişilebilir.

---

## 13. Yayın sorumluluğu ve yaş koşulu

Google Play Console geliştirici hesabı açmak için hesap sahibinin en az 18 yaşında olması gerekir. Hesap sahibinin kimliği ve bilgileri doğru olmalı; başka bir kişinin kimliğiyle hesap açılmamalı veya yaş sınırı aşılmaya çalışılmamalı. 18 yaşından küçük geliştirici, yayın sürecini veli/vasisi, öğretmeni veya okul gibi yetkili bir yetişkin/kurumla birlikte yürütmelidir. Hesap sahipliği ve yasal sorumluluk, gerçek hesap sahibinde kalmalıdır.

---

## 14. Resmî kaynaklar — yayın günü yeniden kontrol et

Aşağıdaki bağlantılar Google/Firebase'in resmî yardım ve geliştirici belgeleridir. Politika metni değişirse resmî metin önceliklidir.

1. Target API level requirements: https://support.google.com/googleplay/android-developer/answer/11926878
2. Android target SDK guide: https://developer.android.com/google/play/requirements/target-sdk
3. Prepare your app for review / App content: https://support.google.com/googleplay/android-developer/answer/9859455
4. User Data policy / Privacy and account deletion: https://support.google.com/googleplay/android-developer/answer/10144311
5. Account deletion details: https://support.google.com/googleplay/android-developer/answer/13327111
6. Developer Program Policy (UGC, AI, permissions, functionality): https://support.google.com/googleplay/android-developer/answer/18977446
7. UGC moderation guidance: https://support.google.com/googleplay/android-developer/answer/12923286
8. AI-generated content policy: https://support.google.com/googleplay/android-developer/answer/13985936
9. Sensitive permissions: https://support.google.com/googleplay/android-developer/answer/16558241
10. Target audience and content: https://support.google.com/googleplay/android-developer/answer/9867159
11. Content ratings: https://support.google.com/googleplay/android-developer/answer/9859655
12. New personal developer account testing requirements: https://support.google.com/googleplay/android-developer/answer/14151465
13. Play App Signing: https://support.google.com/googleplay/android-developer/answer/9842756
14. Play Console account age requirement: https://support.google.com/googleplay/android-developer/answer/6112435
15. Firebase Auth user management: https://firebase.google.com/docs/auth/android/manage-users
16. Firebase Admin user management: https://firebase.google.com/docs/auth/admin/manage-users

**Bu dosyanın son kontrol tarihi 17 Aralık 2026'dır.** Yayın kararı vermeden önce Google Play Console'daki güncel politika uyarılarını ve resmî sayfaları yeniden incele.
