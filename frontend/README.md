# SecureBank önyüz

React 19 + TypeScript (strict) + Vite 8 + MUI 9 + Tailwind 4 + React Router 8 + TanStack Query 5 + zod 4.

## API modları (`VITE_API_MODE`)

| Mod                    | Ne olur                                                                                                                                                            | Ne zaman                           |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------- |
| `msw` (**varsayılan**) | Gerçek HTTP katmanı (FetchHttpClient, interceptor'lar, zod) çalışır; istekleri tarayıcıdaki Service Worker'da koşan **sahte backend** (MSW, `src/mocks/`) yanıtlar | Gün 2–8, backend yokken geliştirme |
| `mock`                 | HTTP hiç yok; `InMemory*` servisler                                                                                                                                | Hızlı birim testleri               |
| `http`                 | Gerçek Spring Boot backend'i (`/api` → `localhost:8080` proxy)                                                                                                     | Gün 9+                             |

Sahte backend'in verisi `src/mocks/data.ts`'te (MSW ve InMemory servisler aynı seed'i kullanır). Testlerde aynı handler'lar
`msw/node` ile çalışır; bir testte tek bir yanıtı değiştirmek için `server.use(...)`.

## Para: önyüzde `number` ile aritmetik YOK

Tutarlar backend'den **string** gelir (`"125430.75"`, Java'da `BigDecimal`) ve öyle kalır:

- `number` IEEE-754 ikili kayan noktadır: `0.1 + 0.2 === 0.30000000000000004`. Java'daki `double` ile aynı sorun.
- `Number.MAX_SAFE_INTEGER` (2^53−1) üstündeki tutarlar sessizce yuvarlanır; string'de bu risk yok (test: `money.test.ts`).
- Gösterim `formatMoney` → `Intl.NumberFormat('tr-TR', { style: 'currency' })`'a string'i **doğrudan** verir (ES2023, hassasiyet kaybı yok).
- Toplam, bakiye düşme gibi hesapları **backend** yapar; önyüz sadece gösterir. (Sahte backend'deki `mocks/decimal.ts` kuruş cinsinden
  `BigInt` kullanır; o kod "sunucuyu" taklit ediyor, bileşenler onu kullanmaz.)
- `DecimalString` branded tipi: doğrulanmamış bir string ya da number tutar alanına derleme zamanında konamaz.

## Oturum ve sekmeler

- Access token yalnızca bellekte (sekme başına); refresh token `HttpOnly` cookie'de (tüm sekmelerde **ortak**).
- Yenileme tek uçuşludur: aynı sekmede eşzamanlı 401'ler tek refresh yapar, sekmeler arası Web Locks ile sıraya girer.
- Bir sekmede çıkış ya da başka bir hesapla giriş, `BroadcastChannel('securebank-auth')` ile duyurulur; diğer sekmeler
  token'ı ve önbelleği temizleyip girişe döner ("Başka bir sekmede çıkış yapıldı..."). Aynı kullanıcının yeniden girişi etkilemez.
- Refresh başka bir kullanıcının token'ını getirirse (duyuruyu kaçıran uyuyan sekme) kabul edilmez, oturum biter.
- Bu önlemler istemci tarafı kolaylıktır; kesin koruma backend'de: çıkış oturum kimliğini (`sid`) iptal eder, o oturumun
  diğer sekmelerdeki access token'ları da sunucuda reddedilir.

## Transfer güvenliği (Gün 17)

- **Idempotency:** form başına bir `Idempotency-Key` (`crypto.randomUUID()`, ilk gönderimde). Sonucu belirsiz kalan istek (ağ hatası, 5xx) **aynı** anahtarla tekrar gider; kesin sonuçtan sonra yeni anahtar.
- **OTP:** 10.000 TL üstü transfer `202 PENDING_OTP` döner → `/transfer/:id/otp`. 6 kutulu kod girişi (yazınca odak ilerler, Backspace geri, yapıştırma dağıtılır, `autocomplete="one-time-code"`), sunucunun bildirdiği kalan süreden geri sayım, kalan deneme hakkı. Süre dolunca "Tekrar başlat" yeni kod ister. 3. hatalı kodda iptal mesajıyla transfer formuna dönülür. Mock modunda kod `123456`; MSW modunda tarayıcı konsoluna yazılır (`[MSW] SMS simülasyonu`).
- **Döviz:** alıcı kendi farklı para birimli hesabınsa formda kur ve karşı tutar önizlemesi (`GET /api/fx/quote`, backend SOAP kur servisi). Kurla çarpma önyüzde yapılmaz: gösterilen tutar hesaba geçecek tutarla aynı.
- **429:** dakikalık transfer sınırı aşılınca "Çok fazla işlem denemesi, lütfen bir dakika bekleyin." Anahtar 429'da ve 409 `IDEMPOTENCY_IN_PROGRESS`'te ATILMAZ (Gün 17 fix): önceki belirsiz isteğin tekrarı olabilir, yeni anahtar çift transfer demek.
- **Gün 17 fix:** döviz isteği önizlemedeki kuru (`expectedFxRate`) taşır; kur değiştiyse transfer yapılmaz, uyarı çıkar. OTP onayında ağ hatası/5xx "kod kullanılmadı" demez, transferin durumunu sorup tamamlandıysa dekonta gider. İptal metni backend'den (3 hatalı kod / onay süresi doldu). 410'da "Tekrar başlat" hemen görünür.

## Komutlar

| Komut                             | Ne yapar                                        |
| --------------------------------- | ----------------------------------------------- |
| `npm install`                     | Bağımlılıkları kurar (ilk sefer)                |
| `npm run dev`                     | Geliştirme sunucusu: http://localhost:3000      |
| `npm run lint`                    | ESLint                                          |
| `npm run format` / `format:check` | Prettier ile biçimlendir / kontrol et           |
| `npm run typecheck`               | TypeScript tip kontrolü                         |
| `npm test`                        | Vitest (izleme modu); CI'da `npm test -- --run` |
| `npm run test:coverage`           | Vitest + kapsam raporu (`coverage/`, eşik %60)  |
| `npm run e2e`                     | Playwright smoke testi (gerçek Chromium)        |
| `npm run build`                   | Üretim derlemesi (`dist/`)                      |

## Testler (Gün 16)

| Katman                    | Dosyalar                                                        | Ne sınar                                                                                                                      |
| ------------------------- | --------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Birim                     | `*.test.ts` (ör. `interceptors.test.ts`, `AuthService.test.ts`) | 401 → refresh → tekrar; eşzamanlı 3 istekte tek refresh; refresh hatasında `session:expired` yok                              |
| Bileşen                   | `RouteGuards.test.tsx`                                          | `ProtectedRoute` (checking / anonim → `/login` + `from` / unavailable → tekrar dene) ve `RoleRoute` (CUSTOMER → `/forbidden`) |
| Entegrasyon (jsdom + MSW) | `session.test.tsx`, `src/e2e/*.test.tsx`                        | gerçek HTTP katmanı ve sahte backend ile akışlar, iki sekme, erişilebilirlik (axe)                                            |
| Tarayıcı (Playwright)     | `playwright/smoke.spec.ts`                                      | giriş → hesap aç → transfer → ekstre, gerçek Chromium + MSW Service Worker                                                    |

```bash
npm test -- --run                 # Vitest: birim + bileşen + entegrasyon
npx playwright install chromium   # ilk sefer: Playwright'ın tarayıcısı
npm run e2e                       # smoke; dev sunucusunu (port 3100) kendisi açar/kapatır
PW_CHROMIUM_PATH=/usr/bin/google-chrome npm run e2e   # kendi Chrome'unla
```

## Klasör yapısı

```
src/
├── main.tsx                 # giriş: config → container → QueryClient → router
├── AppProviders.tsx         # container + QueryClient + MUI (CSS layer) + tema
├── routes.tsx               # route ağacı
├── theme.ts                 # banka teması (renklerin tek kaynağı, Tailwind de buradan okur)
├── styles/index.css         # Tailwind, @layer sırası, @theme renk köprüsü
├── config/env.ts            # ortam değişkenleri (zod ile doğrulanır)
├── domain/                  # zod şemaları = backend DTO sözleşmesi; tipler şemadan türetilir
├── services/
│   ├── container/           # tipli DI container, token, useService
│   ├── http/                # HttpClient, FetchHttpClient, interceptors, endpoints, hatalar
│   ├── events/              # tipli EventBus, useAppEvent
│   ├── auth/ accounts/ transfers/   # arayüz + Http* + InMemory* gerçekleştirmeler
│   ├── tokens.ts            # tüm servis token'ları
│   └── createAppContainer.ts  # composition root (mock | http)
├── features/accounts/       # query hook'ları, AccountCard
├── layouts/  pages/  components/  lib/
└── test/                    # Vitest kurulumu, renderRoute, createTestContainer
```

Ayrıntılı açıklamalar:

- [`docs/onyuz/gun-01-JOB-85-iskelet.md`](../docs/onyuz/gun-01-JOB-85-iskelet.md): iskelet, routing, layout
- [`docs/onyuz/gun-01-service-container-tailwind.md`](../docs/onyuz/gun-01-service-container-tailwind.md): ServiceContainer, Tailwind, TS kurgusu
- [`docs/onyuz/gun-01-ek-gelistirmeler.md`](../docs/onyuz/gun-01-ek-gelistirmeler.md): interceptor'lar (401 refresh, 403, 503), endpoint'ler, runtime config, zaman aşımı, dosya indirme
