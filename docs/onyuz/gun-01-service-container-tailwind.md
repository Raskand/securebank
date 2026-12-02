# Gün 01 (ek) · ServiceContainer, Tailwind ve TS ağırlıklı kurgu

> JOB-85 iskeletinin üstüne, 2 Aralık 22:50–23:15 arasında Claude tarafından eklendi.
> İlk iskeletin açıklaması: [`gun-01-JOB-85-iskelet.md`](gun-01-JOB-85-iskelet.md). Bu belge onun devamı.
>
> **Güncelleme:** `FetchHttpClient` sonradan interceptor zinciriyle yeniden yazıldı (token artık `authHeaderInterceptor`'da),
> endpoint'ler `endpoints.ts`'e taşındı, runtime config eklendi. Ayrıntı: [`gun-01-ek-gelistirmeler.md`](gun-01-ek-gelistirmeler.md).

## 1. Özet

| İstek | Ne yapıldı |
|---|---|
| BE servisleri için ServiceContainer | Tipli, token tabanlı bir DI container (`services/container/`), her backend alanı için arayüz + HTTP gerçekleştirmesi + sahte (in-memory) gerçekleştirme, tek bir composition root (`createAppContainer`) |
| Tailwind kur ve kullan | Tailwind v4 (`@tailwindcss/vite`), MUI ile **CSS layer** üzerinden barışık; renkler MUI temasından tek kaynaktan; layout'lar ve Hesaplarım ekranı Tailwind ile |
| TS ağırlıklı önyüz | `strict` + `noUncheckedIndexedAccess` + `exactOptionalPropertyTypes`; tip bilgili ESLint (`strictTypeChecked`); zod ile **şemadan türetilen** DTO tipleri ve runtime doğrulama; branded tipler (`Iban`, `DecimalString`); discriminated union hata tipleri |

Doğrulama: `tsc` temiz, `eslint` (strictTypeChecked) temiz, Prettier temiz, **6 dosyada 24 test yeşil**, `npm run build` başarılı.

---

## 2. Mimari: katmanlar

```
Bileşen (AccountsPage)
   │ useAccounts()                       ← features/accounts/queries.ts (TanStack Query)
   ▼
useService(Tokens.accounts)             ← services/container/useService.ts
   │ AccountService (arayüz)
   ▼
ServiceContainer ── createAppContainer(config)
   ├─ mode = 'mock' → InMemoryAccountService   (Gün 1–8, backend yokken)
   └─ mode = 'http' → HttpAccountService ── HttpClient (FetchHttpClient) ── fetch → Spring Boot /api
                                              │
                                              ├─ Authorization: Bearer (TokenStore, bellekte)
                                              ├─ Idempotency-Key
                                              ├─ 2xx dışı → ProblemDetail → ApiError
                                              └─ yanıt → zod şeması → tipli veri (uymazsa ContractError)
```

**Kural:** bileşen `fetch` bilmez, URL bilmez, hangi servisin gerçek olduğunu bilmez. Sadece arayüzü bilir.

Spring karşılığıyla düşün:

| Önyüz | Spring |
|---|---|
| `createToken<AccountService>('AccountService')` | bean adı + tipi |
| `container.register(token, factory)` | `@Bean` metodu |
| `createAppContainer(config)` | `@Configuration` sınıfı (composition root) |
| `factory(r => new HttpAccountService(r.resolve(Tokens.http)))` | constructor injection |
| `lifetime: 'singleton' / 'transient'` | `@Scope("singleton")` / `@Scope("prototype")` |
| `mode: 'mock' / 'http'` | `@Profile("dev")` / `@Profile("prod")` |
| `container.createScope().registerValue(...)` | testte `@MockitoBean` ile tek bir bean'i değiştirmek |

---

## 3. ServiceContainer (`src/services/container/`)

### 3.1 Token: interface'ler runtime'da yok
TS interface'leri derlemeden sonra silinir; `resolve(AccountService)` yazamazsın. Çözüm: her servis için runtime'da var olan bir
anahtar (Symbol) ve ona iliştirilmiş **hayalet tip**:

```ts
declare const serviceType: unique symbol;
export interface Token<T> {
  readonly key: symbol;
  readonly description: string;
  readonly [serviceType]?: T;   // sadece tip taşır, hiç atanmaz
}
const AccountServiceToken = createToken<AccountService>('AccountService');
container.resolve(AccountServiceToken); // tipi: AccountService (cast yok)
```

### 3.2 `ServiceContainer`
- `register(token, factory, { lifetime })`: varsayılan `singleton` (ilk resolve'da üretilir, sonra önbellekten).
- `registerValue(token, value)`: hazır değer (config, testte sahte servis).
- `resolve(token)`: kayıt yoksa üst scope'a sorar, orada da yoksa `ServiceNotRegisteredError('Servis kayıtlı değil: X')`.
- **Döngüsel bağımlılık tespiti:** çözülmekte olan token'lar yığında tutulur; A → B → A olursa
  `CircularDependencyError('Döngüsel bağımlılık: A → B → A')`. (Spring de `BeanCurrentlyInCreationException` fırlatır.)
- `createScope()`: alt container. Kendi kayıtları öncelikli, yoksa üst container. Testte "her şey aynı, sadece AccountService bozuk" demek için.
- Alanlar `#private` (gerçek JS private, Java'daki `private` gibi runtime'da da gizli).

### 3.3 React bağlantısı
- `ServiceContainerProvider` container'ı context ile ağaca verir.
- `useService(token)` servisi döner; `useMemo` ile render başına tekrar çözülmez.
- Context, Provider ve hook ayrı dosyalarda: `react-refresh` kuralı (HMR) bir dosyada bileşen dışı export istemiyor.

### 3.4 Composition root: `createAppContainer(config)`
```ts
switch (config.apiMode) {
  case 'http': return container.register(Tokens.http, ...).register(Tokens.accounts, r => new HttpAccountService(r.resolve(Tokens.http)))...
  case 'mock': return container.register(Tokens.accounts, () => new InMemoryAccountService({ latencyMs }))...
}
```
- `switch` her `ApiMode` değerini kapsıyor; yeni bir mod eklenirse TS "fonksiyon her yolda değer döndürmüyor" hatası verir.
- Mod `.env` dosyasından gelir (`VITE_API_MODE`), varsayılan `mock`. Backend 9. günde hazır olunca `VITE_API_MODE=http`.

### 3.5 Servisler

| Token | Arayüz | HTTP | Sahte |
|---|---|---|---|
| `Tokens.http` | `HttpClient` | `FetchHttpClient` | – |
| `Tokens.tokenStore` | `TokenStore` | `InMemoryTokenStore` | aynı |
| `Tokens.auth` | `AuthService` (login, logout, currentUser) | `HttpAuthService` | `InMemoryAuthService` (aras/admin, şifre `Demo1234!`) |
| `Tokens.accounts` | `AccountService` (list, getByIban) | `HttpAccountService` | `InMemoryAccountService` (3 hesap: TRY, USD, EUR-bloke) |
| `Tokens.transfers` | `TransferService` (create, getById) | `HttpTransferService` | `InMemoryTransferService` (idempotency taklidi) |
| `Tokens.config` | `AppConfig` | – | – |

Önemli kararlar:
- **Token bellekte** (`InMemoryTokenStore`), localStorage'da değil: XSS ile çalınamasın. Sayfa yenilenince refresh cookie ile yenilenecek (Gün 15).
- **`TransferService.create(request, idempotencyKey)`**: anahtar zorunlu parametre. Form açılırken bir kez üretilir; çift tıklama
  ya da ağ hatası sonrası tekrar aynı anahtarla gider, backend ikinci kez para göndermez. Sahte servis de bunu taklit ediyor ve test ediliyor.
- **Logout:** `AppLayout`'ta `auth.logout()` → `queryClient.clear()` (önceki kullanıcının hesap verisi önbellekte kalmasın) → `/login`.
- Sahte servislerin seed verisi de şemadan geçiyor: sahte veri sözleşmeye uymazsa uygulama açılışta patlar.

### 3.6 `FetchHttpClient`: tek yerden HTTP
| Durum | Sonuç |
|---|---|
| 2xx + gövde şemaya uyuyor | Tipli veri (`T`, şemadan) |
| 2xx + gövde şemaya uymuyor | `ContractError` (backend DTO'su değişti, önyüz güncellenmedi) |
| 4xx/5xx | `ApiError(status, problemDetail)`: Spring'in `ProblemDetail` gövdesi zod ile ayrıştırılır |
| fetch reddedildi (ağ yok, CORS) | `NetworkError` |

- `credentials: 'include'`: HttpOnly refresh cookie'si gönderilsin diye.
- `vite.config.ts` → `server.proxy['/api'] = 'http://localhost:8080'`: geliştirmede CORS derdi yok.

---

## 4. TS ağırlıklı kurgu

### 4.1 tsconfig
| Seçenek | Ne yakalar |
|---|---|
| `strict` | null/undefined, implicit any, `this` hataları |
| `noUncheckedIndexedAccess` | `arr[0]` ve `record[key]` tipine `\| undefined` ekler: "var sandım yokmuş" hataları |
| `exactOptionalPropertyTypes` | `foo?: string` alanına açıkça `undefined` atamayı yasaklar (`?:` ile `\| undefined` farklı şeyler) |
| `noImplicitOverride` | Üst sınıftaki üyeyi ezerken `override` zorunlu (Java'daki `@Override` gibi) |
| `noImplicitReturns` | Her yol değer döndürmeli |

### 4.2 ESLint: tip bilgili katı kurallar
`tseslint.configs.strictTypeChecked` + `stylisticTypeChecked` (`projectService: true` ile TS derleyicisinden tip bilgisi alır). Öne çıkanlar:
- `no-floating-promises`: await edilmemiş promise (örn. `onClick={() => accounts.refetch()}` → `void` ile bilinçli yapılmalı)
- `no-unnecessary-condition`: tipine göre hep true/false olan koşullar
- `switch-exhaustiveness-check`: union üzerinde eksik `case`
- `consistent-type-imports`: tip importları `import type` ile
- `no-non-null-assertion`: `!` yasak (`main.tsx`'te `getElementById('root')!` yerine açık kontrol yazıldı)
- `no-deprecated`: zod'un eski `message` parametresi yakalandı, `error`'a çevrildi

### 4.3 zod: şema tek kaynak, tip şemadan türetilir (`src/domain/`)
```ts
export const AccountSchema = z.object({
  id: z.uuid(), iban: IbanSchema, ownerName: z.string().min(1),
  currency: CurrencySchema, balance: MoneySchema, status: AccountStatusSchema,
});
export type Account = z.infer<typeof AccountSchema>;   // elle yazılmış interface yok
```
Neden? TS tipleri **derleme zamanında** güvence verir; backend'den gelen JSON ise **çalışma zamanında** ne isterse olabilir.
`response.json() as Account` yazmak tipi "yalan söyletir". Şema hem tipi üretir hem runtime'da doğrular.

| Dosya | İçerik |
|---|---|
| `money.ts` | `CurrencySchema` (TRY/USD/EUR), `DecimalStringSchema` (en fazla 2 ondalık, **string**), `MoneySchema`, `formatMoney` |
| `iban.ts` | `IbanSchema`: boşluk sil → büyük harf → biçim kontrolü → `Iban` markası |
| `account.ts` | `AccountStatusSchema`, `AccountSchema`, `AccountListSchema` |
| `transfer.ts` | `CreateTransferRequestSchema` (gönderen ≠ alıcı kuralı), `TransferSchema`, `TransferStatusSchema` |
| `auth.ts` | `RoleSchema`, `UserSchema`, `LoginRequestSchema`, `LoginResponseSchema` |

### 4.4 Branded tipler
```ts
export const IbanSchema = z.string().transform(...).pipe(z.string().regex(...)).brand<'Iban'>();
type Iban = z.infer<typeof IbanSchema>;   // string & { [brand]: 'Iban' }

accounts.getByIban('TR33...');            // ❌ derleme hatası: string, Iban değil
accounts.getByIban(IbanSchema.parse(x));  // ✅ doğrulanmış
```
Aynı şekilde `DecimalString`: tutar alanına sıradan bir string ya da **number** konamaz.

### 4.5 Para: number yok
- Tutar backend'den string gelir (Java tarafında `BigDecimal` → JSON string).
- `formatMoney` string'i `Intl.NumberFormat`'a **doğrudan** verir (ES2023, Intl.NumberFormat v3): `'9007199254740993.10'` bile
  hassasiyet kaybı olmadan `₺9.007.199.254.740.993,10` olur. Test bunu doğruluyor; number'a çevrilseydi son haneler bozulurdu.

### 4.6 Hatalar: discriminated union
```ts
export type AppError = ApiError | NetworkError | ContractError;   // her birinde kind: 'api' | 'network' | 'contract'

switch (error.kind) {
  case 'api': return error.problem.detail ?? ...;   // burada error otomatik ApiError (cast yok)
  case 'network': ...
  case 'contract': ...
}
```
Java karşılığı: `sealed interface` + pattern matching `switch` (Gün 2 konusu).
TanStack Query'ye **module augmentation** ile tanıtıldı: `useQuery().error` tipi `unknown` değil `AppError`.

### 4.7 `satisfies` ile exhaustive eşleme
```ts
const STATUS_VIEW = {
  ACTIVE: { label: 'Aktif', color: 'success' },
  FROZEN: { label: 'Bloke', color: 'warning' },
  CLOSED: { label: 'Kapalı', color: 'default' },
} as const satisfies Record<AccountStatus, { label: string; color: ChipProps['color'] }>;
```
Backend'e `PENDING` durumu eklenip şemaya yazılırsa bu tablo **derlenmez**. Java'da enum üzerinde `default`'suz switch expression'ın yaptığı iş.

### 4.8 Ortam değişkenleri de doğrulanıyor
`config/env.ts`: `VITE_API_MODE`, `VITE_API_BASE_URL`, `VITE_MOCK_LATENCY_MS` zod ile ayrıştırılır, varsayılanları vardır;
`src/env.d.ts` `import.meta.env` tiplerini tanımlar. Örnek dosya: `frontend/.env.example`.

---

## 5. Tailwind + MUI birlikte

### 5.1 Kim neyi yapar?
| MUI | Tailwind |
|---|---|
| Etkileşimli, erişilebilir bileşenler: AppBar, Drawer, Menu, Button, Chip, Alert, Skeleton, ileride form alanları, Dialog | Yerleşim (flex/grid), boşluk, tipografi, kart görünümü, responsive ızgara |
| `theme.ts`: renklerin tek kaynağı | Renkleri MUI'nin CSS değişkenlerinden okur |

### 5.2 Çakışmayı önleyen iki ayar
1. **CSS katmanları** (`styles/index.css`):
   ```css
   @layer theme, base, mui, components, utilities;
   @import 'tailwindcss';
   ```
   `AppProviders`'ta `<StyledEngineProvider enableCssLayer>`: MUI stilleri `@layer mui` içine girer. Katmanlarda sonra gelen kazanır,
   yani Tailwind utility'leri MUI'yi gerektiğinde ezebilir; seçici özgüllüğü (specificity) savaşı olmaz. Build çıktısında sıra doğrulandı:
   `theme → base → mui → components → utilities`.
2. **Tek renk kaynağı:** `theme.ts`'te `cssVariables: true` → MUI `--mui-palette-primary-main` gibi değişkenler üretir.
   ```css
   @theme inline {
     --color-primary: var(--mui-palette-primary-main);
     --color-surface: var(--mui-palette-background-paper);
     --color-fg-muted: var(--mui-palette-text-secondary);
     ...
   }
   ```
   `className="text-primary"` ile `<Button color="primary">` hep aynı renk; temayı değiştirince ikisi birlikte değişir.
   Build çıktısında: `.text-primary{color:var(--mui-palette-primary-main)}`.

### 5.3 Ortak sınıf
```css
@layer components {
  .card { @apply rounded-lg border border-divider bg-surface p-4; }
}
```

### 5.4 Tailwind'e geçen yerler
- `AuthLayout`: `grid min-h-screen place-items-center` + `.card`
- `AppLayout`: içerik alanı `<main className="min-w-0 flex-1 p-4 md:p-6">`, logo yazısı (AppBar, Drawer, Menu MUI'de kaldı)
- `PagePlaceholder`, `NotFoundPage`: tamamen Tailwind (buton MUI)
- **Hesaplarım** (`AccountsPage` + `AccountCard`): responsive ızgara `grid gap-4 sm:grid-cols-2 xl:grid-cols-3`, kartlar `.card`,
  tutar `text-2xl font-semibold text-primary tabular-nums`, IBAN `font-mono`; durum rozeti MUI `Chip`, yükleniyor MUI `Skeleton`,
  hata MUI `Alert` + "Tekrar dene"

### 5.5 Prettier
`prettier-plugin-tailwindcss`: class listelerini Tailwind'in önerdiği sıraya dizer (`tailwindStylesheet` ile v4 temasını okur).

---

## 6. Hesaplarım ekranı artık container'dan besleniyor
```tsx
export function useAccounts() {
  const accounts = useService(Tokens.accounts);
  return useQuery({ queryKey: accountKeys.list(), queryFn: ({ signal }) => accounts.list(signal) });
}
```
- `accountKeys`: query key fabrikası (`['accounts', 'list']`, `['accounts', 'detail', iban]`), `as const` ile tuple tipinde.
- `signal`: sayfadan çıkılırsa istek iptal edilir (sahte servis de `AbortSignal`'ı dinliyor).
- `createQueryClient()`: 4xx ve `ContractError` tekrar denenmez (tekrar denemek sonucu değiştirmez); mutasyonlar hiç tekrar denenmez.
  Artık fabrika fonksiyonu: uygulamada bir kez, **testlerde her test için ayrı** (önbellek testler arasında sızmasın).
- 2. günün "hesap listesi" kriterinin bir kısmı böylece önden yapılmış oldu. 2. gün planındaki **MSW** hâlâ anlamlı:
  `mode: 'http'` + MSW ile `FetchHttpClient`'ın gerçek fetch yolunu da test edebilirsin.

---

## 7. Testler (6 dosya, 24 test)

| Dosya | Test |
|---|---|
| `ServiceContainer.test.ts` (6) | singleton aynı örnek, transient yeni örnek, factory bağımlılık çözer, kayıtsız servis hatası, döngü `A → B → A`, scope önceliği |
| `FetchHttpClient.test.ts` (4) | şema doğrulama + `Authorization` + `Idempotency-Key` + `Content-Type`; 409 ProblemDetail → `ApiError`; şemaya uymayan gövde → `ContractError`; ağ hatası → `NetworkError` |
| `InMemoryTransferService.test.ts` (2) | aynı idempotency key → aynı transfer; gönderen = alıcı şemadan geçmez |
| `money.test.ts` (3) | `₺1.234.567,89`; 2^53 üstü tutar hassasiyet kaybı olmadan; number ve 3 ondalık reddedilir |
| `format.test.ts` (2) | `maskIban` |
| `routes.test.tsx` (7) | önceki 5 + **hesaplar servisten listelenir (₺125.430,75, maskeli IBAN, "Bloke")** + **servis 503 verirse ProblemDetail mesajı Alert'te** |

Son test, container'ın test faydasını gösteriyor:
```ts
const failing: AccountService = { list: () => Promise.reject(new ApiError(503, { title: 'Hesap servisi geçici olarak kapalı' })), ... };
const container = createTestContainer().createScope().registerValue(Tokens.accounts, failing);
renderRoute('/accounts', { container });
```
Mock kütüphanesi, `vi.mock` ya da modül yamalama yok: sadece arayüzü uygulayan bir nesne. (Mockito'daki `mock` / `stub` farkını
hatırla: bu bir **stub**, davranışı sabit; çağrı doğrulamıyoruz.)

---

## 8. Kurulan paketler
| Paket | Neden |
|---|---|
| `zod` 4.6 | Şema → tip + runtime doğrulama |
| `tailwindcss` 4.3, `@tailwindcss/vite` | Tailwind v4 (config dosyası yok, tema CSS'te `@theme` ile) |
| `prettier-plugin-tailwindcss` | Class sıralama |

Bilinen not: bundle ~667 kB (gzip ~208 kB), zod ve MUI ile büyüdü. Ekranlar dolunca route bazlı `lazy()` ile bölünecek.

---

## 9. Kendi makinende
```bash
cd ~/workplace/securebank && git pull --rebase origin gun-01/JOB-2-java17-oop
cd frontend && npm install
cp .env.example .env.local      # isteğe bağlı; varsayılan zaten mock
npm run dev                     # /accounts: 300 ms skeleton, sonra 3 hesap kartı
npm test
```
Dene:
- `.env.local`'da `VITE_MOCK_LATENCY_MS=2000` → yükleniyor durumunu gör.
- `InMemoryAccountService` seed'inde bir tutarı `'12.345'` yap → uygulama açılışta zod hatasıyla patlar (sözleşme koruması).
- `AccountStatusSchema`'ya `'PENDING'` ekle → `AccountCard.tsx` derlenmez (`satisfies`).
- `createAppContainer`'da iki servisi birbirine bağla → `CircularDependencyError`.

## 10. Mülakat soruları (kendine sor)
1. DI container neden var? Bileşen içinde `new HttpAccountService()` demenin test ve değişiklik açısından maliyeti ne?
2. TS interface'leri runtime'da yoksa, container servisi neye göre buluyor? (token + phantom type)
3. `z.infer` ile tip türetmek ile elle `interface Account` yazıp `as Account` demek arasındaki fark nedir?
4. Branded type ne işe yarar? `Iban` ile `string` arasındaki fark derleme zamanında mı, çalışma zamanında mı?
5. Tutar neden string? `Intl.NumberFormat` string'i nasıl hassasiyet kaybetmeden biçimliyor?
6. CSS `@layer` olmadan MUI ve Tailwind birlikte kullanılırsa ne tür sorunlar çıkar?
7. (Full stack) Backend `AccountResponse`'a yeni bir alan eklerse ya da `balance`'ı number'a çevirirse önyüzde ne olur? Hangi hata tipini görürsün?
8. (Full stack) Idempotency key'i neden önyüz üretiyor, backend'de nerede saklanıyor ve ne kadar süre?
