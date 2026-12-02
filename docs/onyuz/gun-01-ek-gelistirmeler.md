# Gün 01 · Ek geliştirmeler: maistro-ui'den uyarlananlar ve eksik best practice'ler

> 2 Aralık 23:10–23:45, Claude. Önceki adımlar: [iskelet](gun-01-JOB-85-iskelet.md) →
> [ServiceContainer + Tailwind + TS](gun-01-service-container-tailwind.md) → **bu belge**.
>
> maistro-ui (Vue) `src/api` klasörü (`ServiceContainer.js`, `ServiceMethodWrapper.js`, `BaseService.js`,
> `ApiConstants.js`, `keycloakHolder.js`) **sadece okundu**; fikirler tipli yapımıza uyarlandı, hiçbir satır kopyalanmadı
> (SecureBank public repo, maistro-ui şirket kodu).

---

## 1. Karşılaştırma: ne alındı, ne alınmadı, neden?

| maistro-ui | Ne yapıyor | SecureBank'ta karar | Neden |
|---|---|---|---|
| `ServiceContainer.js` (IIFE singleton, `getInstance()`) | Tüm endpoint'leri `group → method → fonksiyon` nesnesinde toplar | **Yapı korunmadı**, kendi DI container'ımız kaldı | Service locator: bileşen global `getInstance()`'ı çağırır, testte modül mock'lamak gerekir. Bizde bağımlılık context ile **enjekte** ediliyor; test `createScope().registerValue(...)` ile servis değiştiriyor |
| `ServiceMethodWrapper.js` (`callGet`, `callPost`...) | Callback'li `BaseService` metotlarını Promise'e çevirir | **Alınmadı** | `FetchHttpClient` baştan Promise tabanlı; sarmalayıcının çözdüğü sorun bizde yok. Üstelik her şey aynı tipsiz `{status, data}` döner, tip kaybolur |
| `ApiConstants.js` (`serviceGroup`, `serviceMethod` string sabitleri) | Yazım hatasını önler, tüm API'yi tek dosyada gösterir | **Yarısı alındı** → `services/http/endpoints.ts` | String anahtarları TS arayüzleri zaten veriyor (otomatik tamamlama + derleme hatası). "Tüm yollar tek yerde" fikri değerli: tipli yol üreticileri |
| `BaseService.js` → axios interceptor'ları | 401 → Keycloak token yenile → isteği bir kez tekrarla (`config._retry`); 403 → snackbar; 503 → global "IAM erişilemez" bayrağı | **Alındı, genişletildi** → `services/http/interceptors.ts` | En değerli kısım. Ek olarak: eşzamanlı 401'lerde tek refresh (single-flight), UI'ı tanımayan olay yolu |
| `BaseService` → birden fazla `Service` örneği (`automationService`, `evaluationService`) | Her backend için ayrı base URL | **Hazır, şimdilik tek** | Container her backend için ayrı `HttpClient` token'ı kaydetmeye izin veriyor; 19. günde Gateway ile tek adrese ineceği için şimdilik tek |
| `getBlob` / `postBlob` | Dosya indirme | **Alındı** → `HttpClient.download()` | Dekont PDF'i (Gün 5) için gerekli |
| `postStream` | Akan yanıt (LLM) | **Alınmadı** | SecureBank'ta karşılığı yok |
| `envHelper.getEnvVariable` | (dosya görülmedi, `@/utils` dışarıda) Muhtemelen çalışma zamanı ortam değişkeni | **Best practice olarak eklendi** → `public/config.js` + `loadConfig` | "Build once, deploy many" |
| `keycloakHolder.js` | Bileşen dışından Keycloak örneğine erişim | **Gerek yok** | Bizde token `TokenStore` servisinde, container üzerinden erişiliyor |
| Pinia store'larına doğrudan yazma (`useSecurityStore`, `useAuthzStore`, `notify`) | HTTP katmanı UI state'ini doğrudan değiştirir | **Farklı yaklaşım** → tipli `EventBus` | HTTP katmanı UI'ı tanımaz, sadece olay yayar; React bileşenleri dinler. Test ve değişiklik kolaylığı |

### Redux?
Eklenmedi. Uygulamanın tuttuğu verinin neredeyse tamamı **sunucu durumu** (hesaplar, transferler) ve onu TanStack Query yönetiyor.
Global istemci durumu şu an: oturum token'ı (`TokenStore`), bildirimler ve servis durumu (`EventBus`). Redux'a koyacak bir şey yok.
Mülakat için Redux Toolkit bilmek değerli; plana ayrı bir gün/dilim olarak eklemek istersen söyle (RTK Query ile TanStack Query karşılaştırması iyi bir konu).

---

## 2. Eklenenler

### 2.1 Tipli endpoint'ler: `services/http/endpoints.ts`
```ts
export const Endpoints = {
  auth: { login: '/auth/login', logout: '/auth/logout', refresh: '/auth/refresh', me: '/auth/me' },
  accounts: { list: '/accounts', detail: (iban: Iban) => `/accounts/${seg(iban)}` },
  transfers: {
    create: '/transfers',
    detail: (id: string) => `/transfers/${seg(id)}`,
    verifyOtp: (id: string) => `/transfers/${seg(id)}/otp`,
    receiptPdf: (id: string) => `/transfers/${seg(id)}/receipt.pdf`,
  },
} as const;
```
- Bütün servisler (`HttpAuthService`, `HttpAccountService`, `HttpTransferService`) artık yolları buradan alıyor.
- Parametreler `encodeURIComponent` ile kodlanıyor; `accounts.detail` doğrulanmamış string kabul etmiyor (`Iban` markası).
- `AUTH_PATH_PREFIX = '/auth/'`: bu ön ekli isteklerde 401 → refresh denenmez (login'in 401'i "şifre yanlış" demek; refresh'in 401'i sonsuz döngü olurdu).

### 2.2 Interceptor zinciri: `HttpClient.ts` + `FetchHttpClient.ts` + `interceptors.ts`

**Arayüz** (axios interceptor'larının tipli, sıralı karşılığı):
```ts
interface HttpInterceptor {
  name: string;
  beforeRequest?(request: OutgoingRequest): void;                       // header ekle
  afterResponse?(response: { status; ok }, request): void;              // her yanıttan sonra
  onError?(error: ApiError, request): 'retry' | 'continue' | Promise<…>; // 2xx dışı
}
interface OutgoingRequest { id; method; path; url; headers: Headers; attempt: 0 | 1 }
```

**`FetchHttpClient.#send` akışı:**
```
for attempt = 0, 1:
   headers = Accept (+ Idempotency-Key, + Content-Type)
   her interceptor.beforeRequest(outgoing)        ← token HER denemede yeniden okunur
   fetch (zaman aşımlı)
   her interceptor.afterResponse(...)
   2xx → dön
   ApiError oluştur (ProblemDetail)
   her interceptor.onError(...) → biri 'retry' derse ve attempt == 0 → tekrar
   değilse → throw ApiError
```
En fazla **1 tekrar** (`MAX_ATTEMPTS = 2`): maistro-ui'deki `config._retry` bayrağının karşılığı `request.attempt`.

**Zincir (sıra önemli):** `createAppContainer` içinde, sadece `http` modunda:

| # | Interceptor | Ne yapar |
|---|---|---|
| 1 | `authHeaderInterceptor(tokens)` | `Authorization: Bearer <token>` (token bellekte) |
| 2 | `requestMetaInterceptor()` | `X-Request-Id: <uuid>` (tekrar denemede **aynı** kalır) + `Accept-Language: tr-TR` |
| 3 | `refreshOn401Interceptor({ refresh, events })` | 401 → refresh → `'retry'`; refresh başarısızsa `session:expired` olayı |
| 4 | `forbiddenInterceptor(events)` | 403 → `api:forbidden` olayı (snackbar) |
| 5 | `availabilityInterceptor(events)` | 503 → `api:availability {available:false}`; ilk başarılı yanıtta `true` (band kalkar) |

#### 401 → refresh: single-flight
Sorun: Hesaplarım ekranı açılırken 3 istek aynı anda gider, token süresi dolmuşsa üçü de 401 alır. Her biri ayrı refresh çağırırsa
ve backend **refresh token rotation** yapıyorsa (her refresh eski refresh token'ı geçersiz kılar), ikinci ve üçüncü refresh başarısız olur
ve kullanıcı yersiz yere login'e atılır.

Çözüm: devam eden refresh'in Promise'i paylaşılır.
```ts
let inFlight: Promise<boolean> | null = null;
const refreshOnce = () => (inFlight ??= options.refresh().catch(() => false).finally(() => { inFlight = null; }));
```
Test: 3 eşzamanlı istek → `refresh` **1 kez** çağrılıyor, üç istek de yeni token ile başarılı.

#### Container'da döngüsel bağımlılık ve tembel çözüm
`HttpAuthService` → `HttpClient`'a bağımlı. `HttpClient`'ın 401 interceptor'u → `AuthService.refresh()`'e ihtiyaç duyuyor. Döngü!
```ts
refreshOn401Interceptor({ refresh: () => r.resolve(Tokens.auth).refresh(), events })
```
`r.resolve(Tokens.auth)` container kurulurken değil, **ilk 401 geldiğinde** çağrılıyor; o anda `HttpClient` zaten üretilmiş.
Spring'deki karşılığı: `@Lazy` ya da `ObjectProvider<AuthService>`. (Hemen çağırsaydık container `CircularDependencyError` verirdi.
Bu tam da container'ın döngü tespitinin işe yaradığı yer.)

#### AuthService.refresh()
- `HttpAuthService.refresh()`: `POST /auth/refresh` (refresh token HttpOnly cookie ile gider, `credentials: 'include'`),
  yanıt `RefreshResponseSchema` (`accessToken`, `expiresIn`) ile doğrulanır, token `TokenStore`'a yazılır. Hata → token silinir, `false`.
- `InMemoryAuthService.refresh()`: oturum açıksa yeni sahte token, değilse `false`.

### 2.3 Zaman aşımı
- Varsayılan 15 sn (`REQUEST_TIMEOUT_MS`), istek bazında `timeoutMs` ile değiştirilebilir.
- `AbortController` + `setTimeout`; dışarıdan gelen `signal` (TanStack Query iptali) de bağlanıyor.
- Zaman aşımı → `NetworkError { timedOut: true }` → kullanıcıya "Sunucu zamanında yanıt vermedi" mesajı.
- Kullanıcı/TanStack Query iptal ettiyse hata **sarılmadan** iletilir (iptal bir hata mesajı göstermemeli).
- Neden önemli? Bankacılıkta asılı kalan istek, kullanıcının sayfayı yenileyip **tekrar göndermesine** yol açar. Zaman aşımı + idempotency key birlikte çift transferi önler.

### 2.4 Dosya indirme: `HttpClient.download()`
```ts
const { blob, fileName, contentType } = await http.download('GET', Endpoints.transfers.receiptPdf(id));
```
- `Content-Disposition`'dan dosya adı (`filename="..."` ve UTF-8 `filename*=UTF-8''dekont-%C3%BC.pdf` biçimleri).
- `TransferService.downloadReceipt(id)` eklendi (Http + InMemory; sahte servis düz metin "dekont" üretir). Gün 5'te dekont ekranı bunu kullanacak.

### 2.5 Olay yolu (EventBus) ve sistem bileşenleri
```ts
type AppEventMap = {
  'session:expired': { reason: 'refresh-failed' };
  'api:forbidden': { message: string; path: string };
  'api:availability': { available: boolean };
  notify: { severity: 'success' | 'info' | 'warning' | 'error'; message: string };
};
```
- `EventBus<M>`: tipli `on(type, listener)` / `emit(type, payload)`. Olay adı ya da veri tipi yanlışsa derleme hatası.
- `useAppEvent(type, handler)`: bileşenden abonelik; handler `ref`'te tutulur, her render'da yeniden abone olunmaz.
- **`NotificationCenter`** (AppProviders'ta): `notify` ve `api:forbidden` olaylarını MUI Snackbar + Alert ile **kuyrukla** gösterir.
- **`AvailabilityBanner`** (AppProviders'ta): 503'te üstte sabit kırmızı band (Tailwind ile konumlandırma), servis düzelince kalkar.
- **`SessionWatcher`** (AppLayout'ta, çünkü `useNavigate` router içinde olmalı): `session:expired` → `queryClient.clear()` → bildirim → `/login`.

maistro-ui'de `BaseService` doğrudan store'lara ve `notify()`'a yazıyordu. Burada HTTP katmanı React'i, MUI'yi, router'ı bilmiyor.
Sonuç: interceptor'lar saf birim testleriyle, UI tepkileri de olay yayarak ayrı ayrı test edilebiliyor.

### 2.6 Runtime config: "build once, deploy many"
**Sorun:** `VITE_*` değişkenleri `npm run build` sırasında koda gömülür. Test, UAT ve prod için ayrı build gerekir; prod'a
test edilmemiş bir build gider.

**Çözüm:**
1. `public/config.js` (build'e olduğu gibi kopyalanır):
   ```js
   window.__APP_CONFIG__ = { API_MODE: '', API_BASE_URL: '', REQUEST_TIMEOUT_MS: '' };
   ```
2. `index.html`, uygulama kodundan **önce** `<script src="/config.js"></script>` yükler.
3. `loadConfig(buildEnv, runtime)`: önce `VITE_*` (build zamanı), sonra `window.__APP_CONFIG__` (çalışma zamanı) birleştirilir,
   **boş değerler ezmez**, sonuç zod ile doğrulanır. Geçersiz değer → açılışta anlaşılır hata.
4. Docker'da konteyner açılırken `config.js` ortam değişkenlerinden üretilir (19. gün CI/CD'de kullanılacak örnek):
   ```sh
   # docker-entrypoint.d/40-runtime-config.sh (nginx imajı)
   cat > /usr/share/nginx/html/config.js <<EOF
   window.__APP_CONFIG__ = { API_MODE: "${API_MODE:-http}", API_BASE_URL: "${API_BASE_URL:-/api}" };
   EOF
   ```
   Aynı imaj: `docker run -e API_BASE_URL=https://uat.securebank.local/api ...`
   > Not: `config.js` önbelleğe alınmamalı (`Cache-Control: no-store`), yoksa ortam değişikliği tarayıcıya geç yansır.

Yeni ayar: `VITE_REQUEST_TIMEOUT_MS` / `REQUEST_TIMEOUT_MS` (`.env.example`'a eklendi). `src/env.d.ts`'e `window.__APP_CONFIG__` tipi eklendi.

### 2.7 Gece mentor incelemesinden (23:17) gelen önyüz düzeltmeleri
İnceleme (JOB-2 yorumu) önyüzde 3 gerçek sorun buldu; üçü de düzeltildi ve test edildi:

| Bulgu | Düzeltme | Test |
|---|---|---|
| `transfer.ts`: `amount: MoneySchema` negatif ve sıfır tutarı kabul ediyordu (`'-50.00'`, `'0.00'` geçerli transfer) | `PositiveMoneySchema` (`money.ts`): negatif ve sıfır reddedilir; transfer isteği bunu kullanıyor. Bakiye için `MoneySchema` (negatif olabilir) kaldı | `money.test.ts`: `0`, `0.00`, `-50.00` reddedilir, `0.01` kabul |
| `account.ts`: `currency` ile `balance.currency` iki ayrı kaynak; farklı gelirse kart "USD hesabı" yazıp `₺` gösterir | `AccountSchema.refine(a => a.currency === a.balance.currency)`: uyuşmazlık `ContractError` olur | `account.test.ts` (yeni) |
| `AppLayout.tsx`: `logout` sunucu hatasında hatayı yeniden fırlatıyor, `try/finally` yakalamadığı için `void handleLogout()` unhandled rejection üretiyordu | `catch {}` eklendi: istemcide oturum zaten kapandı, kullanıcı yine login'e gider | `AuthService.test.ts` (yeni): sunucu 500 verse de token silinir |

İncelemenin diğer iki notu **bilerek bırakıldı**: URL'de tam IBAN (route kriteri `:iban` diyor; backend yazılırken `id` ile adreslemeye geçmek değerlendirilecek) ve `adminOnly` menü filtresi (rol bilgisi Gün 13–15'te gelecek; asıl kontrol backend'de 403).

---

## 3. Değişen / eklenen dosyalar

| Dosya | Değişiklik |
|---|---|
| `src/services/http/endpoints.ts` | **Yeni**: tipli endpoint'ler |
| `src/services/http/interceptors.ts` | **Yeni**: 5 interceptor |
| `src/services/http/HttpClient.ts` | `download`, `HttpInterceptor`, `OutgoingRequest`, `timeoutMs` |
| `src/services/http/FetchHttpClient.ts` | Yeniden yazıldı: interceptor zinciri, tek tekrar, zaman aşımı, `download`, `parseFileName`. Artık `tokenStore` almıyor (token işi interceptor'da) |
| `src/services/http/errors.ts` | `NetworkError.timedOut`, kullanıcı mesajı |
| `src/services/events/EventBus.ts`, `useAppEvent.ts` | **Yeni** |
| `src/components/system/NotificationCenter.tsx`, `AvailabilityBanner.tsx`, `SessionWatcher.tsx` | **Yeni** |
| `src/services/auth/*` | `refresh()`; `RefreshResponseSchema` (`domain/auth.ts`) |
| `src/services/accounts/AccountService.ts`, `transfers/*` | `Endpoints` kullanımı; `downloadReceipt` |
| `src/services/tokens.ts` | `Tokens.events` |
| `src/services/createAppContainer.ts` | EventBus kaydı, interceptor zinciri, tembel refresh |
| `src/config/env.ts` | Build + runtime config birleşimi, `requestTimeoutMs` |
| `public/config.js`, `index.html`, `src/env.d.ts`, `.env.example` | Runtime config |
| `src/AppProviders.tsx`, `src/layouts/AppLayout.tsx` | Sistem bileşenleri bağlandı; logout hatası yakalanıyor |
| `src/domain/money.ts`, `account.ts`, `transfer.ts` | `PositiveMoneySchema`, para birimi tutarlılığı (inceleme düzeltmeleri) |

---

## 4. Testler: 11 dosya, 50 test (önceki 24 + 26 yeni)

| Dosya | Yeni testler |
|---|---|
| `FetchHttpClient.test.ts` | request-id + dil header'ları; query parametreleri; **zaman aşımı → `timedOut: true`**; **download + UTF-8 dosya adı**; `parseFileName` (3 durum) |
| `interceptors.test.ts` (**yeni**) | 401 → refresh → yeni token ile tekrar; **3 eşzamanlı 401 → tek refresh**; refresh başarısız → `session:expired` + 401 iletilir; `/auth/` isteklerinde refresh yok; 403 → `api:forbidden`; 503 → band açılır, sonraki 200 → kapanır |
| `env.test.ts` (**yeni**) | varsayılanlar; runtime config build değerini ezer, boş değer ezmez; geçersiz mod → hata |
| `EventBus.test.ts` (**yeni**) | tipli yayın, abonelikten çıkma |
| `routes.test.tsx` | 403 olayı → snackbar; `session:expired` → `/login` + bilgi mesajı; 503 olayı → band açılır/kapanır |
| `money.test.ts`, `account.test.ts` (**yeni**), `AuthService.test.ts` (**yeni**) | İnceleme düzeltmeleri (2.7) |

Doğrulama: `tsc` temiz, `eslint` (strictTypeChecked) temiz, Prettier temiz, `npm ci` + `npm run build` başarılı (`dist/config.js` build'de).

---

## 5. Mülakat soruları (kendine sor)
1. Service locator ile dependency injection arasındaki fark nedir? maistro-ui'deki `getInstance()` hangisi, SecureBank'taki container hangisi? Test açısından farkı ne?
2. Aynı anda 5 istek 401 alırsa ne olur? Single-flight olmadan refresh token rotation ile neden kullanıcı çıkışa atılabilir?
3. 401 interceptor'u neden `/auth/` isteklerinde devre dışı? Olmasaydı ne olurdu?
4. `AuthService` ↔ `HttpClient` döngüsünü nasıl kırdık? Spring'de aynı sorunu nasıl çözersin? (`@Lazy`, `ObjectProvider`, setter injection, tasarımı değiştirmek)
5. `X-Request-Id` backend'de nereye yazılmalı? (İpucu: `OncePerRequestFilter` + SLF4J `MDC`, yanıta da aynı header)
6. Zaman aşımı ile idempotency key birlikte çift transferi nasıl önler?
7. "Build once, deploy many" neden önemli? `VITE_*` değişkenleri neden yeterli değil?
8. HTTP katmanı neden doğrudan snackbar açmıyor da olay yayıyor?

---

## 6. UI iyileştirmeleri ve ikinci inceleme düzeltmeleri (23:40–00:00)

Branch: `gun-01/JOB-85-ui-iyilestirme` (PR #14 `main`'e merge edildikten sonra `main`'den açıldı).

### 6.1 Asıl sorun: MUI'nin iç boşlukları hiç uygulanmıyordu
Senin gördüğün "logo sola yapışık, hesap ikonu sağa yapışık, menü ikonları sola yapışık, rozet yazıları okunmuyor" sorunlarının
**ortak kökü** buydu:

| Ne bekleniyordu | Ne oluyordu |
|---|---|
| CSS katman sırası `theme → base → mui → components → utilities` (sonra gelen kazanır) | Emotion (MUI'nin stil motoru) `@layer mui;` bildirimini `<head>`'in **en başına** ekliyordu; bizim CSS dosyasındaki sıralama satırını da build (lightningcss) sıkıştırıp atmıştı |
| `mui` katmanı Tailwind'in reset'ini (`base`) ezer | `mui` ilk bildirilen = **en zayıf** katman oldu; Tailwind preflight'ı (`* { padding: 0; margin: 0 }`) MUI'nin Toolbar, ListItem, Button, Chip, MenuItem padding'lerini sildi |

Tarayıcıda doğrulandı: Toolbar `padding-left: 0px`; sayfadaki ilk katman bildirimi `@layer mui;`.

**Çözüm** (MUI'nin Tailwind v4 için önerdiği yol): `AppProviders`'ta `StyledEngineProvider`'ın **ilk çocuğu** olarak
```tsx
<GlobalStyles styles="@layer theme, base, mui, components, utilities;" />
```
Emotion bunu kendi global stillerinin ilkine yazar, yani `@layer mui;`'den önce. Sonrasında sayfadaki ilk bildirim
`@layer theme, base, mui, components, utilities;`, Toolbar `padding-left: 24px`. (İlk denemede aynı satırı `index.html`'e koydum;
emotion stillerini ondan da önceye eklediği için işe yaramadı, kaldırıldı.)

> Ders: "Tailwind + MUI" kurulumunda katman sırası **görsel olarak** doğrulanmalı. Testler (jsdom) CSS uygulamadığı için yakalayamadı;
> bu yüzden ekran görüntüsüyle kontrol bundan sonra her UI işinin son adımı.

### 6.2 Görsel değişiklikler
| İstek | Yapılan |
|---|---|
| Logo sola yapışık | Katman düzeltmesi + Toolbar `px: { xs: 2, md: 3 }`; yeni `BrandLogo`: yuvarlatılmış kare içinde `Landmark` ikonu + "SecureBank" kelime işareti (AppBar, login, 404'te ortak) |
| Hesap ikonu sağa yapışık | Yuvarlak avatar (`UserRound`) + "Hesabım" + `ChevronDown`, hover zemini; menüde `UserRound` / `LogOut` ikonları |
| İkonlar için lucide | `lucide-react` kuruldu, `@mui/icons-material` **kaldırıldı**. Menü: `WalletCards`, `ArrowLeftRight`, `ShieldCheck`; para birimleri: `TurkishLira`, `DollarSign`, `Euro`; ayrıca `Send`, `ArrowUpRight`, `Check`, `ChevronDown`, `Menu`, `LogOut` |
| Sol menü ikonları sola yapışık | Liste `px: 1.5`, öğeler `px: 1.5, py: 1`, yuvarlatılmış köşe, ikon alanı 36px, "BANKACILIK" bölüm başlığı; aktif öğe: açık lacivert zemin + lacivert yazı + kalın |
| Fontlar çok sade | **Inter Variable** (`@fontsource-variable/inter`, uygulamayla birlikte paketlenir, harici CDN yok); başlıklarda sıkı harf aralığı, rakamlarda `tabular-nums` |
| Aktif/Bloke yazıları rozette okunmuyor | MUI Chip yerine `StatusBadge`: açık zemin + koyu yazı + ince çerçeve + renkli nokta (Aktif: zümrüt, Bloke: kehribar, Kapalı: gri). Kontrast WCAG AA'nın üstünde |
| Hesaplar yan yana sıradan | **Hesap seçici** (`AccountSwitcher`), aşağıda |
| `localhost:3000` | `vite.config.ts`: `server.port: 3000`, `strictPort: true` (port doluysa sessizce başka porta kaymaz); `preview` da 3000 |

Ek olarak: içerik alanı `max-w-5xl` ile ortalandı; açılır menülere kenarlık yerine gölge (`MuiPopover` varsayılanı).

### 6.3 Hesap seçici
- Varsayılan **TRY hesabı** (URL'de seçim yoksa TRY, o da yoksa ilk hesap).
- Kartın üst kısmı bir düğme: para birimi ikonu, "TRY hesabı · Türk Lirası", maskeli IBAN, durum rozeti, `ChevronDown` (açıkken döner).
- Tıklayınca hemen altında **tüm hesaplar** açılır (MUI `Menu`: ok tuşları, Esc, odak yönetimi ve ARIA hazır). Her satırda ikon,
  maskeli IBAN, bakiye, aktif değilse rozet; seçili olanda `Check`.
- Seçilen hesap kartta kalır: büyük bakiye, **Para gönder** (hesap aktif değilse pasif) ve **Hesap detayı** düğmeleri.
- Seçim URL'de: `?hesap=<id>`. Sayfa yenilense ya da link paylaşılsa da seçim korunur. **IBAN değil id** taşınır (incelemedeki URL'de IBAN notuyla uyumlu).
- Mobilde "Türk Lirası" etiketi gizlenir, IBAN kısaltılır.
- Kart alanında ayrı ayrı dizilmiş 3 kart (`AccountCard.tsx`) kaldırıldı.

Ekran görüntüleri (`docs/onyuz/img/`):

| Önce | Hesap seçici açık | USD seçili | Mobil |
|---|---|---|---|
| ![önce](img/gun-01-once.png) | ![seçici](img/gun-01-hesap-secici.png) | ![usd](img/gun-01-usd-secili.png) | ![mobil](img/gun-01-mobil.png) |

### 6.4 İkinci gece incelemesinin (23:31) önyüz bulguları
| Bulgu | Düzeltme | Test |
|---|---|---|
| **F5'te login'e atılma:** `/auth/` ön ekinin tamamı refresh'ten muaftı, `/auth/me` de dahil. Token bellekte olduğu için F5 sonrası `/auth/me` 401 → refresh denenmiyor → login | `AUTH_PATH_PREFIX` yerine `NO_REFRESH_PATHS = { login, refresh, logout }` (`endpoints.ts`) | `/auth/me` 401 → refresh → başarılı; login/refresh/logout için refresh denenmez (3 test) |
| Refresh başarılı ama tekrar yine 401 → `session:expired` yayınlanmıyor, kullanıcı asılı kalıyor | `attempt > 0` ve 401 → `session:expired` | yeni test |
| (Stil) Tutar regex'i `007.50` kabul ediyordu | `^-?(0\|[1-9]\d*)(\.\d{1,2})?$` | `007.50` reddedilir, `0.50` kabul |

### 6.5 Testler: 11 dosya, **56 test**
Yeni/değişen: `interceptors.test.ts` (+4), `money.test.ts` (+1), `routes.test.tsx`: "varsayılan TRY gösterilir" ve
"seçiciden USD seçilince kartta USD kalır, menüde USD/EUR/Bloke görünür, URL'de `?hesap=`".
