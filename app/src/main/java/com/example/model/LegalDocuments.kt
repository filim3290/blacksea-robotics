package com.example.model

const val LEGAL_BUNDLE_VERSION = "2026.12.2"
const val LEGAL_TERMS_VERSION = "2026.12.2"
const val LEGAL_PRIVACY_VERSION = "2026.12.2"
const val LEGAL_AI_NOTICE_VERSION = "2026.12.2"
const val LEGAL_COMMUNITY_VERSION = "2026.12.2"
const val LEGAL_EFFECTIVE_DATE = "2026-12-18"

enum class LegalDocumentType(
    val firestoreDocType: String,
    val title: String,
    val shortLabel: String,
    val version: String
) {
    TERMS_OF_USE(
        firestoreDocType = "terms_of_use",
        title = "Kullanım Koşulları",
        shortLabel = "Kullanım Koşulları",
        version = LEGAL_TERMS_VERSION
    ),
    PRIVACY_KVKK_NOTICE(
        firestoreDocType = "privacy_kvkk_notice",
        title = "Gizlilik Politikası ve KVKK Aydınlatma Metni",
        shortLabel = "Gizlilik / KVKK",
        version = LEGAL_PRIVACY_VERSION
    ),
    AI_NOTICE(
        firestoreDocType = "ai_notice",
        title = "Yapay Zeka (Gemini) Kullanım Bilgilendirmesi",
        shortLabel = "AI Bilgilendirmesi",
        version = LEGAL_AI_NOTICE_VERSION
    ),
    COMMUNITY_RULES(
        firestoreDocType = "community_rules",
        title = "Topluluk Kuralları ve Çocuk Güvenliği",
        shortLabel = "Topluluk Kuralları",
        version = LEGAL_COMMUNITY_VERSION
    ),
    ACCOUNT_DELETION_GUIDE(
        firestoreDocType = "account_deletion_guide",
        title = "Hesap ve Veri Silme Yönergesi",
        shortLabel = "Hesap Silme",
        version = LEGAL_BUNDLE_VERSION
    )
}

data class LegalSection(
    val heading: String,
    val body: String
)

data class LegalDocumentContent(
    val type: LegalDocumentType,
    val subtitle: String,
    val effectiveDate: String,
    val sections: List<LegalSection>
)

object LegalDocumentsRepository {

    val FIRST_USE_REQUIRED_DOCS = listOf(
        LegalDocumentType.TERMS_OF_USE,
        LegalDocumentType.PRIVACY_KVKK_NOTICE,
        LegalDocumentType.AI_NOTICE,
        LegalDocumentType.COMMUNITY_RULES
    )

    fun getDocument(type: LegalDocumentType): LegalDocumentContent = when (type) {
        LegalDocumentType.TERMS_OF_USE -> LegalDocumentContent(
            type = type,
            subtitle = "BlackSea Robotics Çoklu Takım & Proje Platformu Kullanım Şartları",
            effectiveDate = LEGAL_EFFECTIVE_DATE,
            sections = listOf(
                LegalSection(
                    "Madde 1 — Taraflar ve Kapsam",
                    "Bu Kullanım Koşulları, BlackSea Robotics Android uygulaması ('Uygulama') üzerinden sunulan çoklu takım çalışma alanları, görev yönetimi, robot laboratuvarı, envanter, takvim, sohbet, dosya paylaşımı ve yapay zeka asistanı hizmetlerinin kullanım şartlarını düzenler."
                ),
                LegalSection(
                    "Madde 2 — Geliştirici ve İletişim Bilgisi",
                    "Platform Adı: BlackSea Robotics\nResmi Geliştirici / Veri Sorumlusu Unvanı: [TAMAMLANACAK: resmi geliştirici / kurum unvanı]\nAdres: [TAMAMLANACAK: resmi tebligat adresi]\nDestek E-postası: [TAMAMLANACAK: resmi geliştirici destek e-posta adresi]\nWeb Alanı: [TAMAMLANACAK: resmi HTTPS alan adı]"
                ),
                LegalSection(
                    "Madde 3 — Hizmetin Amacı",
                    "Uygulama; lise, üniversite ve bağımsız robotik, yazılım, elektronik ve mühendislik takımlarının (TEKNOFEST, FRC vb.) ekip içi koordinasyonunu güvenli, izole edilmiş çalışma alanları içinde yürütmesi için tasarlanmıştır."
                ),
                LegalSection(
                    "Madde 4 — Google ile Giriş ve Hesap Güvenliği",
                    "Uygulamaya erişim Android Credential Manager üzerinden Google ile Giriş (Firebase Authentication) kullanılarak sağlanır. Kullanıcılar hesap güvenliğinden ve yalnızca kendi adlarına kayıtlı Google hesaplarını kullanmaktan sorumludur."
                ),
                LegalSection(
                    "Madde 5 — Doğru Bilgi Beyanı",
                    "Kullanıcılar profil bilgilerini, takım oluşturma başvurularını ve katılma taleplerini doğru ve gerçeğe uygun bilgilerle doldurmakla yükümlüdür."
                ),
                LegalSection(
                    "Madde 6 — 18 Yaş Altı Öğrenci Kullanıcılar ve Eğitim Ortamı",
                    "Uygulama eğitim ve yarışma takımlarıyla kullanılabilir. 18 yaşından küçük öğrencilerin uygulamayı öğretmen, mentor veya veli gözetiminde kullanması önerilir; uygulama içinde kişisel kimlik, ev adresi, TCKN veya telefon numarası paylaşılmamalıdır."
                ),
                LegalSection(
                    "Madde 7 — Çoklu Takım Mimarisi ve Veri İzolasyonu",
                    "Her onaylı takım bağımsız bir çalışma alanına (teamId) sahiptir. Bir takımın sohbet, fikir, dosya, görev, robot projesi, envanter ve takvim verilerine yalnızca o takımın aktif onaylı üyeleri erişebilir."
                ),
                LegalSection(
                    "Madde 8 — Takım Kurma ve Üyelik Onay Süreci",
                    "Yeni takım başvuruları platform yöneticisi onayına tabidir. Bir takıma katılma talepleri ilgili takımın yetkili öğretmen veya kaptanları tarafından onaylanmadıkça üye özel alanlara erişemez."
                ),
                LegalSection(
                    "Madde 9 — Takım Yöneticilerinin Sorumlulukları",
                    "Yetkili öğretmenler ve takım kaptanları; kendi takımlarındaki üyeleri onaylamak, rolleri yönetmek, içerik bildirimlerini incelemek ve ekip içi güvenliği gözetmekle yükümlüdür."
                ),
                LegalSection(
                    "Madde 10 — Kullanıcı Tarafından Oluşturulan İçerik (UGC)",
                    "Sohbet mesajları, fikir panosu girdileri, yorumlar, görev notları, test günlükleri ve yüklenen dosyalar kullanıcı tarafından oluşturulan içerik kapsamındadır ve bunların hukuki/etik sorumluluğu içeriği paylaşan kullanıcıya aittir."
                ),
                LegalSection(
                    "Madde 11 — Yasaklı İçerikler (Sıfır Tolerans)",
                    "Hakaret, siber zorbalık, tehdit, taciz, nefret söylemi, müstehcen içerik, zararlı bağlantı/kimlik avı, spam, telif hakkı ihlali ve üçüncü kişilere ait kişisel verilerin izinsiz paylaşımı kesinlikle yasaktır."
                ),
                LegalSection(
                    "Madde 12 — Gizli İçerik Bildirimi",
                    "Kullanıcılar uygunsuz gördükleri mesaj, fikir, yorum ve dosyaları 'İçeriği Bildir' aracıyla bildirebilir. Bildiren kullanıcının kimliği bildirilen kullanıcıya gösterilmez."
                ),
                LegalSection(
                    "Madde 13 — Kullanıcı Engelleme Hakkı",
                    "Her kullanıcı rahatsız olduğu başka bir kullanıcının tüm içeriklerini kendi görünümünden anında gizlemek için engelleme aracını kullanabilir ve Profil ekranından engeli kaldırabilir."
                ),
                LegalSection(
                    "Madde 14 — İçerik ve Takım Askıya Alma / İtiraz",
                    "Kural ihlali veya güvenlik riski durumunda yönetici kararıyla içerikler kaldırılabilir, üyelik veya takım çalışma alanı askıya alınabilir. Kullanıcılar ve takım yetkilileri uygulama içinden itiraz gönderebilir."
                ),
                LegalSection(
                    "Madde 15 — Dosya Yükleme Kuralları",
                    "Firebase Storage alanına yalnızca izin verilen türlerde (görsel, ses, video, PDF, kod, CAD, arşiv, belge) ve belirlenen boyut sınırları dahilinde dosya yüklenebilir. Çalıştırılabilir zararlı dosyalar (.apk, .exe, .dex, .so vb.) engellenir."
                ),
                LegalSection(
                    "Madde 16 — Fikri Mülkiyet Hakları",
                    "Takımların paylaştığı robotik tasarımlar, CAD dosyaları ve kaynak kodlar ilgili takımın sorumluluğundadır. Uygulama arayüzü ve platform bileşenleri ilgili hak sahiplerine aittir."
                ),
                LegalSection(
                    "Madde 17 — Yapay Zeka Asistanı Kullanımı",
                    "Uygulamadaki Yapay Zeka Asistanı Firebase AI Logic (Gemini) üzerinden mühendislik ve proje planlama desteği sunar. Ayrıntılar 'Yapay Zeka Kullanım Bilgilendirmesi' metninde yer alır."
                ),
                LegalSection(
                    "Madde 18 — Yapay Zeka Sorumluluk Sınırı",
                    "Yapay zeka çıktıları otomatik üretilir ve kesin mühendislik veya yarışma kuralı garantisi vermez. LiPo pil, güç elektroniği, motor sürücüsü, CNC/mekanik güvenlik ve yarışma uygunluğu kararları her zaman yetkili danışman ve takım üyeleri tarafından doğrulanmalıdır."
                ),
                LegalSection(
                    "Madde 19 — Yapay Zeka Yanıt Bildirimi",
                    "Hatalı, güvensiz veya uygunsuz görülen AI yanıtları sohbet balonunun üzerindeki bildirim düğmesiyle moderasyona iletilebilir."
                ),
                LegalSection(
                    "Madde 20 — Bildirim Sistemi (FCM)",
                    "Uygulama görev, takvim, envanter, destek ve moderasyon bilgilendirmeleri için Firebase Cloud Messaging kullanır. Bildirim kategorileri Profil / Bildirim Ayarlarından yönetilebilir."
                ),
                LegalSection(
                    "Madde 21 — Uygulama Bütünlüğü (App Check)",
                    "Sunucu kaynaklarını ve AI hizmetlerini kötüye kullanıma karşı korumak için Firebase App Check cihaz/uygulama bütünlük doğrulaması uygulanır."
                ),
                LegalSection(
                    "Madde 22 — Uygulama Güncellemeleri",
                    "Profil ekranındaki güncelleme denetimi kamuya açık GitHub Releases meta verisini kontrol edebilir. Resmi dağıtım Google Play Store kurallarına tabidir."
                ),
                LegalSection(
                    "Madde 23 — Hizmet Sürekliliği ve Değişiklikler",
                    "Platform teknik bakım, güvenlik iyileştirmesi veya altyapı güncellemeleri nedeniyle geçici kesintiler yaşayabilir; veri kaybına karşı kritik proje dosyalarının yedeklenmesi takımların sorumluluğundadır."
                ),
                LegalSection(
                    "Madde 24 — Üçüncü Taraf Altyapı Hizmetleri",
                    "Uygulama kimlik doğrulama, veritabanı, dosya depolama ve yapay zeka işleme için Google Firebase ve Google Cloud altyapısını kullanır."
                ),
                LegalSection(
                    "Madde 25 — Hesap Askıya Alma ve Fesih",
                    "Ağır veya tekrarlanan kural ihlallerinde hesap erişimi kalıcı veya geçici olarak kısıtlanabilir."
                ),
                LegalSection(
                    "Madde 26 — Kullanıcı Tarafından Hesap Silme",
                    "Kullanıcılar diledikleri zaman Profil > Hesabımı Kalıcı Olarak Sil adımından veya web silme yönergesini izleyerek hesaplarını ve ilişkili verilerini kalıcı olarak silebilirler."
                ),
                LegalSection(
                    "Madde 27 — Hukuki Kayıtların Saklanması",
                    "İlk kullanım onay kayıtları (legal_consents) yalnızca kullanıcının kendi hesabı ve hukuki uyum ispatı için saklanır; hesap silindiğinde bu kayıtlar da temizlenir."
                ),
                LegalSection(
                    "Madde 28 — Gizlilik Politikası ile Bütünlük",
                    "Kişisel verilerin işlenmesine ilişkin tüm esaslar bu koşulların ayrılmaz parçası olan Gizlilik Politikası ve KVKK Aydınlatma Metni ile birlikte değerlendirilir."
                ),
                LegalSection(
                    "Madde 29 — Koşullarda Güncelleme",
                    "Kullanım Koşulları veya mevzuat gerekleri değiştiğinde sürüm numarası yükseltilir ve kullanıcıya yeniden onay ekranı sunulabilir."
                ),
                LegalSection(
                    "Madde 30 — Mücbir Sebepler",
                    "Doğal afet, internet omurga kesintisi, bulut sağlayıcı kesintisi veya yasal düzenlemeler gibi kontrol dışı hallerde hizmet aksamalarından sorumluluk doğmaz."
                ),
                LegalSection(
                    "Madde 31 — Bölünebilirlik",
                    "Bu metnin herhangi bir hükmünün geçersiz sayılması diğer hükümlerin geçerliliğini etkilemez."
                ),
                LegalSection(
                    "Madde 32 — Uygulanacak Hukuk ve Uyuşmazlık Çözümü",
                    "Bu Kullanım Koşulları Türkiye Cumhuriyeti hukukuna tabidir. Uyuşmazlıklarda yetkili merci: [TAMAMLANACAK: yetkili mahkeme ve icra daireleri]."
                ),
                LegalSection(
                    "Madde 33 — Yürürlük",
                    "Kullanıcı 'Kabul Ediyorum ve Devam Et' düğmesine bastığında bu Kullanım Koşulları yürürlüğe girer. Sürüm: $LEGAL_TERMS_VERSION • Yürürlük Tarihi: $LEGAL_EFFECTIVE_DATE."
                )
            )
        )

        LegalDocumentType.PRIVACY_KVKK_NOTICE -> LegalDocumentContent(
            type = type,
            subtitle = "6698 Sayılı KVKK ve Google Play Veri Güvenliği Aydınlatma Metni",
            effectiveDate = LEGAL_EFFECTIVE_DATE,
            sections = listOf(
                LegalSection(
                    "Madde 1 — Veri Sorumlusu Kimliği",
                    "6698 sayılı Kişisel Verilerin Korunması Kanunu ('KVKK') uyarınca veri sorumlusu:\nUnvan: [TAMAMLANACAK: resmi geliştirici / kurum unvanı]\nAdres: [TAMAMLANACAK: resmi tebligat adresi]\nİletişim / Başvuru E-postası: [TAMAMLANACAK: resmi geliştirici destek e-posta adresi]"
                ),
                LegalSection(
                    "Madde 2 — İşlenen Kimlik ve Hesap Verileri",
                    "Google ile Giriş (Firebase Authentication) sırasında Google hesabınızdan ad, soyad, e-posta adresi, profil fotoğrafı bağlantısı (isteğe bağlı) ve benzersiz kullanıcı kimliği (UID) alınır."
                ),
                LegalSection(
                    "Madde 3 — Takım Üyeliği ve Çalışma Alanı Verileri",
                    "Cloud Firestore üzerinde takım başvurularınız, rol/alt ekip bilgileriniz, mesajlarınız, fikirleriniz, görevleriniz, robot projeleriniz, envanter hareketleriniz, takvim kayıtlarınız ve destek talepleriniz teamId bazında izole olarak işlenir."
                ),
                LegalSection(
                    "Madde 4 — Yüklenen Dosyalar ve Medya Verileri",
                    "Sohbet, görev, robot laboratuvarı, envanter veya dosya paylaşım alanlarına yüklediğiniz belgeler, görseller ve ses kayıtları Firebase Storage üzerinde yalnızca ilgili aktif takım üyelerinin erişimine açık tutulur."
                ),
                LegalSection(
                    "Madde 5 — Bildirim Belirteçleri (FCM)",
                    "Uygulama içi bildirimleri cihazınıza ulaştırmak için Firebase Cloud Messaging (FCM) kayıt belirteci ve uygulama sürüm bilgisi users/{uid}/fcm_tokens altında tutulur; çıkış yaptığınızda veya hesabınızı sildiğinizde kaldırılır."
                ),
                LegalSection(
                    "Madde 6 — Güvenlik ve Bütünlük Verileri (App Check)",
                    "Yetkisiz istemci erişimlerini ve bot saldırılarını önlemek amacıyla Firebase App Check (Play Integrity / reCAPTCHA / geliştirme modunda debug sağlayıcısı) kullanılır."
                ),
                LegalSection(
                    "Madde 7 — Yapay Zeka Veri İşleme İlkeleri",
                    "Yapay Zeka Asistanı kullanıldığında, yalnızca sizin yazdığınız teknik istem ve opsiyonel görsel ile kimlikten arındırılmış takım özeti (e-posta, UID ve kişisel iletişim bilgileri hariç) yanıt üretmek için Firebase AI Logic (Gemini) servisine iletilir. Bu ekranda TCKN, telefon, ev adresi gibi kişisel veriler paylaşılmamalıdır."
                ),
                LegalSection(
                    "Madde 8 — Hukuki Onay ve Aydınlatma Kayıtları",
                    "Kullanım Koşulları kabulü ve Aydınlatma Metni okundu onayı, yalnızca ilgili belge sürümü, tarih damgası, uygulama sürümü ve isteğe bağlı tercih durumu olarak legal_consents koleksiyonunda saklanır. IP adresi, IMEI, MAC adresi veya cihaz parmak izi toplanmaz."
                ),
                LegalSection(
                    "Madde 9 — İsteğe Bağlı Tercih ve Zorunlu Olmayan Rıza İlkesi",
                    "Aydınlatma Metninin okunması ve hizmetin temel çalışması için zorunlu olmayan isteğe bağlı tercih kutucuğu birbirinden ayrılmıştır. İsteğe bağlı tercihi işaretlemeden de uygulamayı kullanabilirsiniz."
                ),
                LegalSection(
                    "Madde 10 — İşleme Amaçları",
                    "Verileriniz yalnızca kimlik doğrulama, takım içi iş birliği, güvenlik moderasyonu, push bildirim iletimi, yapay zeka teknik destek yanıtı oluşturma ve yasal yükümlülüklerin yerine getirilmesi amaçlarıyla işlenir. Reklam veya profilleme amacıyla veri satışı yapılmaz."
                ),
                LegalSection(
                    "Madde 11 — KVKK m.5 ve m.6 Kapsamında Hukuki Sebepler",
                    "Veriler; bir sözleşmenin/hizmet ilişkisinin kurulması ve ifası (KVKK m.5/2-c), veri sorumlusunun hukuki yükümlülüğü (m.5/2-ç), bir hakkın tesisi/kullanılması (m.5/2-e), temel hak ve özgürlüklere zarar vermemek kaydıyla meşru menfaat (m.5/2-f) ve açık rıza gerektiren hallerde açık rızaya (m.5/1) dayanılarak işlenir."
                ),
                LegalSection(
                    "Madde 12 — Toplama Yöntemi",
                    "Verileriniz uygulama arayüzündeki formlar, Google ile Giriş OAuth/OIDC akışı, seçtiğiniz dosyalar (Android Photo Picker / dosya seçici) ve Firebase istemci SDK'ları aracılığıyla elektronik ortamda toplanır."
                ),
                LegalSection(
                    "Madde 13 — Verilerin Aktarılması ve Yurt Dışı Altyapı",
                    "Altyapı hizmet sağlayıcısı Google Firebase / Google Cloud sunucuları Türkiye dışında bulunabileceğinden, KVKK m.9 çerçevesinde teknik hizmet sunumu için bulut aktarımı söz konusudur. Yalnızca aktif takım üyeleriniz kendi takım alanınızdaki ekip içi paylaşımları görebilir; platform reklam ortaklarıyla veri paylaşılmaz."
                ),
                LegalSection(
                    "Madde 14 — Uygulama İçi İzinler",
                    "Uygulama yalnızca gerekli en az izinle çalışır (Ağ/İnternet, Bildirim izni — yalnızca kullanıcı onaylarsa, Ses kaydı — yalnızca sesli mesaj kaydında izin istenirse). Medya seçiminde izin gerektirmeyen Android Photo Picker kullanılır."
                ),
                LegalSection(
                    "Madde 15 — 18 Yaş Altı Öğrencilerin Verilerinin Korunması",
                    "Öğrenci kullanıcıların yalnızca eğitim/yarışma takım iletişimi için gereken asgari bilgileri işlemeye özen gösterilir; okul takımlarında yetkili öğretmen/yönetici moderasyonu uygulanır."
                ),
                LegalSection(
                    "Madde 16 — Saklama Süreleri",
                    "Veriler üyeliğiniz ve aktif hesabınız devam ettiği sürece veya yasal yükümlülüklerin gerektirdiği azami süre boyunca saklanır. Hesap silme işlemi uygulandığında kişisel hesap kayıtları temizlenir."
                ),
                LegalSection(
                    "Madde 17 — Kendi Kendine Hesap Silme Hakkı",
                    "Profil > Hesabımı Kalıcı Olarak Sil seçeneği ile Authentication hesabınız, profil belgeniz, takım üyelikleriniz, FCM belirteçleriniz, bildirimleriniz, destek kayıtlarınız, legal_consents kayıtlarınız ve Storage üzerindeki size ait dosyalar silinir."
                ),
                LegalSection(
                    "Madde 18 — KVKK Madde 11 Kapsamındaki Haklarınız",
                    "KVKK m.11 uyarınca kişisel verilerinizin işlenip işlenmediğini öğrenme, bilgi talep etme, işlenme amacını öğrenme, yurt içi/yurt dışı aktarılan üçüncü kişileri bilme, düzeltilmesini/silinmesini/yok edilmesini isteme ve kanuna aykırı işleme nedeniyle zararın giderilmesini talep etme haklarına sahipsiniz."
                ),
                LegalSection(
                    "Madde 19 — Başvuru Yöntemi",
                    "KVKK kapsamındaki taleplerinizi uygulama içi Destek Merkezinden veya kayıtlı e-posta adresinizden [TAMAMLANACAK: resmi geliştirici destek e-posta adresi] adresine iletebilirsiniz."
                ),
                LegalSection(
                    "Madde 20 — Yürürlük ve Değişiklikler",
                    "Bu aydınlatma metni güncellendiğinde yeni sürüm numarası ve tarihi ile yayınlanır. Sürüm: $LEGAL_PRIVACY_VERSION • Tarih: $LEGAL_EFFECTIVE_DATE."
                )
            )
        )

        LegalDocumentType.AI_NOTICE -> LegalDocumentContent(
            type = type,
            subtitle = "Firebase AI Logic (Gemini) Şeffaflık ve Güvenli Kullanım Bildirimi",
            effectiveDate = LEGAL_EFFECTIVE_DATE,
            sections = listOf(
                LegalSection(
                    "1. Nasıl Çalışır?",
                    "Yapay Zeka Asistanı Firebase AI Logic ve Firebase App Check üzerinden Google Gemini modellerini (birincil: gemini-4-hydrogen, geçici yoğunluk/zaman aşımında otomatik yedek: gemini-3.5-flash-lite) kullanır. Uygulama içinde sabit veya sahte AI yanıtı üretilmez."
                ),
                LegalSection(
                    "2. Hangi Bağlam Gönderilir?",
                    "Sorunuzla birlikte yalnızca aktif takımınızın adı, yarışma alanı ve görev/proje/takvim/envanter özetini içeren kimliksiz bir teknik özet gönderilir. E-posta adresleri, telefon numaraları veya kullanıcı UID'leri AI bağlamına kesinlikle eklenmez."
                ),
                LegalSection(
                    "3. Kişisel Veri Paylaşmama Uyarısı",
                    "Lütfen yapay zeka sohbet alanına T.C. Kimlik Numarası, telefon numarası, ev adresi, okul numarası, şifre veya başkalarına ait özel veriler yazmayın ve kişisel fotoğraf yüklemeyin."
                ),
                LegalSection(
                    "4. Mühendislik ve Güvenlik Sorumluluğu",
                    "Üretilen kod, PID ayarı, elektronik devre önerisi veya mekanik hesaplamalar bilgilendirme amaçlıdır. Fiziksel test, LiPo batarya/güç güvenliği ve yarışma kuralları uygunluğu her zaman sorumlu takım ve mentor tarafından kontrol edilmelidir."
                ),
                LegalSection(
                    "5. Yanlış veya Uygunsuz Yanıtları Bildirme",
                    "Her AI yanıt balonunun üzerindeki 'AI Yanıtını Bildir' düğmesini kullanarak hatalı veya güvensiz çıktıları platform moderatörlerine bildirebilirsiniz."
                )
            )
        )

        LegalDocumentType.COMMUNITY_RULES -> LegalDocumentContent(
            type = type,
            subtitle = "Saygılı İletişim, Sıfır Tolerans ve Öğrenci Güvenliği İlkeleri",
            effectiveDate = LEGAL_EFFECTIVE_DATE,
            sections = listOf(
                LegalSection(
                    "1. Sıfır Tolerans Politikası",
                    "BlackSea Robotics bünyesindeki tüm sohbet odalarında, fikir panolarında, görev yorumlarında ve dosya paylaşımlarında hakaret, tehdit, siber zorbalık, nefret söylemi, spam ve uygunsuz görsel/dosya paylaşımına sıfır tolerans uygulanır."
                ),
                LegalSection(
                    "2. Kişisel Verilerin Gizliliği",
                    "Takım arkadaşlarınıza veya kendinize ait telefon numarası, açık adres, TCKN, kimlik fotoğrafı veya okul numarası gibi kişisel verileri açık sohbet veya dosyalarda paylaşmayın."
                ),
                LegalSection(
                    "3. Gizli Bildirim ve Engelleme",
                    "Rahatsız edici herhangi bir mesajı, fikri, yorumu veya dosyayı gizlice yöneticilere bildirebilir ve ilgili kullanıcıyı tek dokunuşla engelleyebilirsiniz."
                ),
                LegalSection(
                    "4. Moderasyon ve İtiraz Hakkı",
                    "Takım yöneticileri ve platform moderatörleri bildirilen içerikleri inceler, gerekli gördüğünde içeriği kaldırır veya üye erişimini askıya alır. Askıya alınan üyeler uygulama içinden gerekçeli itiraz gönderebilir."
                )
            )
        )

        LegalDocumentType.ACCOUNT_DELETION_GUIDE -> LegalDocumentContent(
            type = type,
            subtitle = "Uygulama İçi ve Çevrimdışı Kalıcı Hesap Silme Adımları",
            effectiveDate = LEGAL_EFFECTIVE_DATE,
            sections = listOf(
                LegalSection(
                    "1. Uygulama İçinden Kalıcı Silme",
                    "1) Hesabınızla giriş yapın.\n2) Profil sekmesine gidin.\n3) Sayfa altındaki 'Hesabımı Kalıcı Olarak Sil' düğmesine dokunun.\n4) Güvenlik gereği son 4 dakika içinde oturum açılmadıysa Google ile yeniden doğrulama istenir ve ardından silme tamamlanır."
                ),
                LegalSection(
                    "2. Silinen Verilerin Kapsamı",
                    "Firebase Authentication kaydınız, users/{uid} belgeniz, cihaz FCM belirteçleriniz, takım üyelikleriniz, yeniden açılış takip abonelikleriniz, kişisel bildirimleriniz, destek talepleriniz, legal_consents kayıtlarınız ve Storage üzerindeki size ait dosyalar silinir."
                ),
                LegalSection(
                    "3. Cihaza Erişemiyorsanız",
                    "Uygulamaya erişemiyorsanız kayıtlı Google e-posta adresinizle [TAMAMLANACAK: resmi geliştirici destek e-posta adresi] adresine 'BlackSea Robotics Hesap Silme Talebi' konusuyla başvurabilirsiniz."
                )
            )
        )
    }
}
