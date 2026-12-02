# Gün 01 · JOB-85: Önyüz iskeleti (ne yapıldı, neden, nasıl)

> **Not:** Bu iş, zaman kalmadığı için 2 Aralık 22:40'ta Claude tarafından yapıldı.
> Kodu ben yazmadım; bu belge kodu **okuyup anlayabilmem** ve mülakatta anlatabilmem için.
> **Güncelleme:** ServiceContainer, Tailwind ve strict TS sonradan eklendi; `queryClient` artık `createQueryClient()` fabrikası,
> `AppProviders` container ve QueryClient'ı dışarıdan alıyor. Ayrıntı: [`gun-01-service-container-tailwind.md`](gun-01-service-container-tailwind.md).
>
> Yarın önyüz bloğunun ilk 30 dakikası: bu belgeyi oku, `npm run dev` ile çalıştır, testleri kır ve onar.

---

## 1. Özet

| Kabul kriteri (JOB-85) | Durum | Nerede |
|---|---|---|
| `npm create vite@latest frontend -- --template react-ts` | ✅ | `frontend/` |
| MUI (`@mui/material`, `@emotion/*`, `@mui/icons-material`), React Router, TanStack Query | ✅ | `package.json` |
| Banka teması: `createTheme` + kurumsal renkler + Türkçe locale | ✅ | `src/theme.ts` |
| Layout: AppBar (logo, kullanıcı menüsü) + sol menü (Hesaplarım, Para Transferi, Admin) | ✅ | `src/layouts/AppLayout.tsx` |
| Boş route'lar: `/login`, `/register`, `/accounts`, `/accounts/:iban`, `/transfer`, `/transfer/:id/otp`, `/transfer/:id/receipt`, `/admin`, `*` | ✅ | `src/routes.tsx` |
| ESLint + Prettier, `npm run lint` temiz | ✅ | `eslint.config.js`, `.prettierrc.json` |
| Vitest kurulu, en az 1 test yeşil | ✅ 7 test | `src/routes.test.tsx`, `src/lib/format.test.ts` |

Ek olarak: `npm run build` ve `tsc --noEmit` temiz, `npm ci` ile temiz kurulum doğrulandı (CI'daki `frontend` job'ı aynı adımları çalıştırır).

---

## 2. Kurulan sürümler

| Paket | Sürüm | Not |
|---|---|---|
| react / react-dom | 19.3 | |
| vite | 8.4 | Bundler artık Rolldown (Rust); build ~0,5 sn |
| typescript | **6.0** | Şablon TS 7 getiriyor, ama `typescript-eslint` henüz TS 7'yi desteklemiyor (`<6.1`). ESLint için 6.0'a indirildi |
| @mui/material, @mui/icons-material | 9.6 | `@emotion/react` + `@emotion/styled` MUI'nin stil motoru |
| react-router | 8.5 | Tek paket: `react-router` (eski `react-router-dom` ayrımı yok) |
| @tanstack/react-query | 5.108 | Sunucu durumu (server state) yönetimi |
| eslint | 10.16 | Flat config (`eslint.config.js`) |
| prettier | 3.10 | |
| vitest + jsdom + Testing Library | 5.1 / 31 / 16 | |

### Şablondan sapmalar (bilinçli)
1. **oxlint → ESLint:** Yeni Vite şablonu lint için `oxlint` getiriyor. Kabul kriteri ESLint + Prettier dediği ve kurumsal projelerde
   ESLint standart olduğu için oxlint kaldırılıp ESLint kuruldu.
2. **TypeScript 7 → 6.0:** Yukarıdaki uyumluluk nedeniyle. typescript-eslint TS 7'yi desteklediğinde yükseltilebilir.
3. Şablonun demo dosyaları (`App.tsx`, `App.css`, `index.css`, `assets/`, `icons.svg`) silindi; global CSS yerine MUI `CssBaseline` kullanılıyor.
4. `index.html`: `lang="tr"` (ekran okuyucular Türkçe okusun), başlık `SecureBank`.

---

## 3. Dosya dosya ne var?

```
frontend/
├── index.html                 # lang="tr", <title>SecureBank</title>
├── package.json               # script'ler: dev, build, lint, format, typecheck, test
├── vite.config.ts             # Vite + Vitest ayarı tek dosyada
├── eslint.config.js           # ESLint flat config
├── .prettierrc.json           # Prettier kuralları
└── src/
    ├── main.tsx               # giriş noktası
    ├── AppProviders.tsx       # tema + QueryClient sağlayıcıları
    ├── routes.tsx             # route ağacı
    ├── theme.ts               # banka teması
    ├── layouts/
    │   ├── AppLayout.tsx      # AppBar + sol menü + <Outlet/>
    │   └── AuthLayout.tsx     # login/register için menüsüz kart
    ├── pages/                 # 9 ekran (şimdilik iskelet)
    ├── components/
    │   ├── navItems.tsx       # menü tanımı (tek kaynak)
    │   └── PagePlaceholder.tsx
    ├── lib/
    │   ├── queryClient.ts     # TanStack Query ayarları
    │   ├── format.ts          # maskIban()
    │   └── format.test.ts
    ├── routes.test.tsx        # route ve layout testleri
    └── test/
        ├── setup.ts           # jest-dom eşleştiricileri + cleanup
        └── renderRoute.tsx    # testte gerçek route ağacını render eden yardımcı
```

### 3.1 `main.tsx`: uygulama nasıl başlıyor?
```tsx
const router = createBrowserRouter(routes);

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>
  </StrictMode>,
);
```
- **`createBrowserRouter` (data router)** kullanıldı, `<BrowserRouter>` değil. Data router ileride `loader`, `action`,
  `errorElement` gibi özellikleri açar (ör. 401'de login'e yönlendirme, route bazlı hata ekranı).
- Router, sağlayıcıların **içinde**: böylece her ekran temaya ve QueryClient'a erişir.

### 3.2 `AppProviders.tsx`: neden ayrı bir bileşen?
Tema + QueryClient + CssBaseline'ı tek yerde toplar. **Testler de aynı bileşeni kullanır**, böylece test ortamı gerçek uygulamayla
aynı sağlayıcılarla çalışır ("testte geçti, prod'da tema yok" türü sürprizler olmaz).

### 3.3 `theme.ts`: banka teması
```ts
export const theme = createTheme({ palette: { primary: { main: '#0B3D63' }, secondary: { main: '#00897B' }, ... } }, trTR);
```

| Karar | Neden |
|---|---|
| Lacivert `primary` | Bankacılıkta güven/kurumsallık rengi; beyaz metinle kontrast oranı yüksek (erişilebilirlik) |
| Petrol yeşili `secondary` | Onay/başarı vurguları için; kırmızı sadece `error`'a ayrıldı |
| `createTheme(..., trTR)` | 2. argüman MUI bileşenlerinin iç metinlerini Türkçeleştirir (TablePagination "Sayfa başına satır", Autocomplete "Seçenek yok" vb.) |
| `textTransform: 'none'` | MUI butonları varsayılan BÜYÜK HARF yazar; Türkçede "ı/i" dönüşümü sorunlu olabilir ve kurumsal arayüzde daha sakin durur |
| `MuiPaper` → `variant: 'outlined'` | Gölgesiz, kenarlıklı kartlar: tablo/form ağırlıklı bankacılık ekranlarında daha temiz |

> Para formatı (`Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' })`) temanın işi değil; hesap listesi geldiğinde
> `lib/format.ts`'e eklenecek. **Kural:** tutarlar backend'den string gelir, önyüzde `number` ile aritmetik yapılmaz.

### 3.4 `lib/queryClient.ts`: TanStack Query ayarları
```ts
queries:   { retry: 1, staleTime: 30_000, refetchOnWindowFocus: false },
mutations: { retry: 0 },
```
- **`mutations.retry: 0` en önemli satır.** Para transferi bir mutasyon; ağ hatasında otomatik tekrar denenirse **çift transfer**
  riski doğar. Tekrar deneme ancak idempotency key ile (17. gün) güvenli hale gelir.
- `staleTime: 30 sn`: veri 30 sn "taze" sayılır, ekranlar arası geçişte gereksiz istek atılmaz.

### 3.5 `routes.tsx`: route ağacı
```tsx
export const routes: RouteObject[] = [
  { element: <AuthLayout />, children: [ { path: '/login', ... }, { path: '/register', ... } ] },
  { element: <AppLayout />,  children: [
      { path: '/', element: <Navigate to="/accounts" replace /> },
      { path: '/accounts' }, { path: '/accounts/:iban' },
      { path: '/transfer' }, { path: '/transfer/:id/otp' }, { path: '/transfer/:id/receipt' },
      { path: '/admin' },
  ] },
  { path: '*', element: <NotFoundPage /> },
];
```
- **Pathless layout route:** `element` var ama `path` yok. Çocuk route'lar layout'un `<Outlet />`'una render edilir.
  Böylece login/register menüsüz, diğer ekranlar menülü olur, URL'de ekstra parça oluşmaz.
- **Ağaç ayrı bir dizi olarak export ediliyor:** `main.tsx` onu `createBrowserRouter`'a, testler `createMemoryRouter`'a veriyor.
  Tek kaynak, iki kullanım.
- `/` → `/accounts`: `replace` ile, geri tuşu tekrar `/`'a dönüp döngüye girmesin.
- **Henüz yetki kontrolü yok.** 13–15. günlerde `RequireAuth` / `RequireRole('ADMIN')` sarmalayıcıları eklenecek.
  Önemli: önyüzdeki kontrol sadece kullanıcı deneyimi içindir, **asıl yetki kontrolü backend'de** (`@PreAuthorize`) yapılır.

| Route | Ekran | Dolacağı gün |
|---|---|---|
| `/login` | Giriş | 13 |
| `/register` | Kayıt | 13 |
| `/accounts` | Hesaplarım | 2 (MSW mock) |
| `/accounts/:iban` | Hesap detayı (IBAN maskeli) | 3 |
| `/transfer` | Para transferi formu | 4–5 |
| `/transfer/:id/otp` | OTP onayı | 17 |
| `/transfer/:id/receipt` | Dekont | 5 |
| `/admin` | Admin | 15 |
| `*` | 404 | ✅ hazır |

### 3.6 `layouts/AppLayout.tsx`: AppBar + sol menü
- **Responsive Drawer:** masaüstünde (`md` ve üstü) `permanent` (sabit), mobilde `temporary` (hamburger ile açılır).
  İki Drawer aynı içeriği (`drawerContent`) kullanır; `display: { xs, md }` ile biri gizlenir.
- **Aktif menü:** `ListItemButton component={NavLink}`. NavLink aktif route'ta otomatik `aria-current="page"` verir;
  stil bu attribute'a bağlandı (`'&[aria-current="page"]'`). Ekstra state tutmaya gerek yok, ekran okuyucular da aktif sayfayı duyurur.
- **Kullanıcı menüsü:** sağ üstte ikon → MUI `Menu` (Profil / Çıkış yap). Çıkış şimdilik sadece `/login`'e `replace` ile gider;
  13–15. günlerde token ve query cache temizliği eklenecek.
- **Erişilebilirlik:** `<nav aria-label="Ana menü">`, ikon butonlarda `aria-label`, `<main>` ve `<aside>` landmark'ları,
  dekoratif ikonlarda `aria-hidden`.
- `AppBar` `position="fixed"`; içerik alanının başındaki boş `<Toolbar />` AppBar'ın altında kalmasını önleyen standart MUI hilesi.

### 3.7 `components/navItems.tsx`: menü tek kaynakta
```tsx
{ label: 'Admin', to: '/admin', icon: <AdminPanelSettingsIcon />, adminOnly: true }
```
`adminOnly` şimdilik kullanılmıyor; JWT'deki rol geldiğinde menü filtrelenecek. Menüyü dizi olarak tutmak, testte ve
ileride breadcrumb gibi yerlerde aynı tanımı kullanmayı sağlar.

### 3.8 `lib/format.ts`: `maskIban`
```ts
maskIban('TR330006100519786457841326') // → 'TR33 **** **** **** **** **** 1326'
```
- İlk 4 (ülke kodu + kontrol hanesi) ve son 4 karakter görünür, arası 4'lü `****` gruplarıyla maskelenir.
- Boşlukları siler, büyük harfe çevirir (kullanıcı `tr33 0006 ...` yazsa da çalışır).
- Hesap detay ekranında URL'deki IBAN bu fonksiyondan geçirilerek gösteriliyor ve test bunu doğruluyor.
- **Dikkat:** maskeleme sadece ekran içindir. URL'de tam IBAN durduğu için ileride route'u `/accounts/:accountId`'ye çevirmek
  daha güvenli olabilir (tarayıcı geçmişi ve log'larda IBAN kalmaz). Bunu 3. günde tartışmaya değer.

### 3.9 Lint ve biçim
- `eslint.config.js` (flat config): `@eslint/js` önerilenleri + `typescript-eslint` + `react-hooks` (hook kuralları) +
  `react-refresh` (HMR uyumu) + **`eslint-config-prettier` en sonda** (biçimle ilgili kuralları kapatır; ESLint kod kalitesine,
  Prettier biçime bakar, çakışmazlar).
- **Ek kural:** `dangerouslySetInnerHTML` kullanımı lint hatası (XSS riski). Bankacılık arayüzünde HTML enjekte etmeye gerek yok.
- `.prettierrc.json`: tek tırnak, noktalı virgül, sonda virgül, satır genişliği 100.

### 3.10 Testler (7 test, hepsi yeşil)

| Test | Neyi kanıtlıyor |
|---|---|
| `/` → `/accounts` yönlenir, menüde Para Transferi ve Admin var | Yönlendirme + layout |
| Menüden "Para Transferi"ne tıklanınca `/transfer` açılır | NavLink + routing (userEvent ile gerçek tıklama) |
| Hesap detayında IBAN maskeli görünür, tam IBAN DOM'da yok | Güvenlik gereksinimi |
| `/login` menüsüz açılır | AuthLayout ayrımı |
| Bilinmeyen adres 404 gösterir | `*` route'u |
| `maskIban` (2 test) | Saf fonksiyon birim testi |

- **`renderRoute(path)`:** `createMemoryRouter(routes, { initialEntries: [path] })` ile gerçek route ağacını tarayıcısız render eder.
  Testler `getByRole('heading', { name })` ve `getByRole('navigation', { name: 'Ana menü' })` gibi **erişilebilir sorgular**
  kullanıyor; bu hem kullanıcı gibi test etmek hem de erişilebilirliği dolaylı doğrulamak demek.
- Vitest ayarı `vite.config.ts` içinde (`environment: 'jsdom'`, `setupFiles`). Ayrı Jest konfigürasyonu gerekmez; Vite'ın
  dönüştürücüsünü kullandığı için TS/JSX ayarı tekrar yazılmaz.
- Yazarken bir hatayı test yakaladı: ilk beklentim 4 maske grubuydu, ama TR IBAN'ı 26 karakter olduğu için ortada 18 karakter,
  yani 5 grup var. Fonksiyon doğruydu, test beklentisi yanlıştı.

---

## 4. Doğrulama (CI'daki `frontend` job'ıyla aynı adımlar)

```bash
cd frontend
npm ci                     # temiz kurulum, 0 vulnerability
npm run lint               # temiz
npx tsc --noEmit -p tsconfig.app.json   # temiz
npm test -- --run          # 2 dosya, 7 test geçti
npm run build              # derlendi
npm run format:check       # tüm dosyalar Prettier uyumlu
```

Bilinen uyarı: build tek parça ~545 kB (gzip ~173 kB) olduğu için Vite "500 kB üstü chunk" uyarısı veriyor. Ekranlar dolunca
route bazlı `lazy()` ile code splitting yapılacak; şimdilik iskelette sorun değil.

---

## 5. Kendi makinende çalıştırma

```bash
cd ~/workplace/securebank
git fetch origin
git checkout gun-01/JOB-2-java17-oop     # yerelde bu branch varsa: git pull --rebase origin gun-01/JOB-2-java17-oop
cd frontend
npm install
npm run dev                              # http://localhost:3000 → /accounts'a yönlenir
npm test                                 # izleme modunda testler
```

> Branch'i ben açtım ve yalnızca `frontend/` ile bu belgeyi içeriyor. Backend (Gün 1 Java) işini **aynı branch'e** ekleyeceksin;
> yerelde aynı isimde branch'in varsa push'tan önce `git pull --rebase` yap, dosyalar çakışmaz.

Kontrol listesi (tarayıcıda):
- [ ] `/` → Hesaplarım'a gidiyor, sol menüde aktif öğe vurgulu
- [ ] Pencereyi daralt: menü gizleniyor, hamburger ile açılıyor
- [ ] Sağ üst kullanıcı menüsü → "Çıkış yap" → login ekranı (menüsüz)
- [ ] `/accounts/TR330006100519786457841326` → IBAN maskeli
- [ ] `/xyz` → 404

---

## 6. Mülakatta sorulabilecekler (kendine sor)

1. `createBrowserRouter` ile `<BrowserRouter>` arasındaki fark nedir? Data router neyi mümkün kılar?
2. Pathless layout route nedir? `/login` neden menüsüz, `/accounts` neden menülü açılıyor?
3. TanStack Query'de mutasyonlarda `retry: 0` neden önemli? Bir para transferi isteği ağ hatası verirse ne yapmalısın?
   (İpucu: idempotency key, backend'de `Idempotency-Key` header'ı ve Redis.)
4. Önyüzde `adminOnly` menü filtresi güvenlik sağlar mı? Gerçek yetki kontrolü nerede yapılmalı?
5. IBAN'ı URL'de taşımanın riski nedir? Neyle değiştirirdin?
6. `eslint-config-prettier` neden config dizisinin sonunda olmalı?
7. Testlerde `getByText` yerine neden `getByRole` tercih edildi?
8. (Full stack) 401 dönen bir istekten sonra kullanıcıyı login'e göndermek ve refresh token denemek için bu iskelette nereye
   kod eklerdin? (İpucu: fetch wrapper + QueryClient `onError` veya route `loader`.)
