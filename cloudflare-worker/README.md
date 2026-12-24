# BlackSea Robotics — Ücretsiz Anlık FCM Bildirim Servisi (Cloudflare Workers)

Kredi kartı veya Firebase Blaze planı **gerekmeden**, günde **100.000 isteğe kadar ücretsiz** ve uyku moduna geçmeden **< 1 saniyede** anlık FCM push bildirimi gönderen sunucu kodu.

## 5 Dakikada Kurulum (Bilgisayara hiçbir şey kurmadan!)

### 1. Ücretsiz Cloudflare hesabı aç
- https://dash.cloudflare.com/ adresine gidip ücretsiz hesap oluştur (kredi kartı sormaz).

### 2. Firebase Service Account JSON anahtarını indir
- https://console.firebase.google.com/project/gen-lang-client-0922417463/settings/serviceaccounts/adminsdk adresini aç.
- **Generate new private key** (Yeni özel anahtar oluştur) butonuna basıp `.json` dosyasını indir.
- *(Önemli: Bu JSON dosyasını GitHub'a, sohbete veya APK içine kesinlikle koyma!)*

### 3. Cloudflare Worker oluştur ve kodu yapıştır
- Cloudflare panelinde **Workers & Pages → Create → Create Worker** seç.
- İsim olarak `blacksea-fcm-worker` ver ve **Deploy** de.
- Açılan sayfada **Edit code** butonuna tıkla.
- İçerideki kodu tamamen sil ve bu klasördeki **`worker.js`** dosyasının tüm içeriğini yapıştır.
- Sağ üstten **Deploy** butonuna bas.

### 4. Gizli anahtarı (Secret) ekle
- Worker sayfasında **Settings → Variables and Secrets → Add** seç.
- Type: **Secret** (Encrypted)
- Variable name: `FIREBASE_SERVICE_ACCOUNT_JSON`
- Value: Adım 2'de indirdiğin `.json` dosyasının **tam metnini** yapıştır.
- **Deploy / Save** de.

### 5. Worker adresini test et
- Worker'ının adresi şuna benzer olur: `https://blacksea-fcm-worker.<kullanici>.workers.dev`
- Tarayıcıda `https://blacksea-fcm-worker.<kullanici>.workers.dev/health` adresini aç.
- Şunu görmelisin:
  ```json
  { "ok": true, "service": "blacksea-fcm-worker", "projectId": "gen-lang-client-0922417463", "configured": true }
  ```

### 6. Android uygulamasına bağla
- Worker URL'sini **AI Studio Secrets** paneline `FCM_WORKER_URL` adıyla ekle (ve GitHub Actions ile APK alıyorsan repo **Settings → Secrets and variables → Actions** altına da `FCM_WORKER_URL` olarak ekle).
- Örnek değer: `https://blacksea-fcm-worker.<kullanici>.workers.dev`
- *(Sonunda `/` olmasın; gizli anahtar değil sadece herkese açık HTTPS adresidir.)*

## Alternatif: Terminalden Deploy (`wrangler`)
```bash
cd cloudflare-worker
npm test
npx wrangler login
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON   # JSON içeriğini yapıştır
npx wrangler deploy
```
