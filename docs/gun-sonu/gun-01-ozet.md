# Gün 01 sonu özeti · 2 Aralık 2026 (Çarşamba)

> Bootcamp'in ilk günü. Konu: **Java 17'ye giriş ve OOP** (Jira JOB-2) + önyüz iskeleti (JOB-85).
> Bu belge gün içinde yapılan her şeyi, neden yapıldığını ve yarına kalanları anlatır. Ayrıntılı teknik belgelere linkler var.

---

## 1. Günün tablosu

| Alan | Durum | Özet |
|---|---|---|
| Geliştirme ortamı | ✅ | Homebrew, Temurin 21 (+11), Maven 3.10.2, IntelliJ IDEA, `gh` girişi, repo klonu |
| 📚 Öğrenme (JOB-22) | ✅ | Maven + dev.java Language Basics'in tamamı özetlendi (15 bölüm), sonra Jupyter notebook olarak ayrı repoya taşındı |
| 💻 Backend Gün 1 (JOB-23) | ❌ **Yapılmadı** | `pom.xml`, `User`, `Account`, `Transaction`, `main` transferi yok. Gece incelemesi bu yüzden 4/10 verdi |
| 🖥️ Önyüz Gün 1 (JOB-85) | ✅ Done (Claude yaptı) | İskelet + ServiceContainer + Tailwind + strict TS + interceptor'lar + UI iyileştirme, **56 test** yeşil |
| 🤖 Gece incelemesi | ✅ İki kez çalıştı (23:17, 23:31) | İkisi de 🔧 4/10 (sebep: backend yok); önyüz bulgularının hepsi aynı gece düzeltildi |
| PR'lar | #3–#14 merge edildi; **#15 açık** | #15 = UI iyileştirme + 2 bulgu düzeltmesi |

---

## 2. Zaman çizelgesi

| Saat | Ne oldu |
|---|---|
| Sabah | Dünkü e-posta sorusu: gece incelemesi 1 Aralık'ta "bootcamp günü değil" diye bir şey yapmadan bitti, e-posta sadece kayda değer sonuçta gider |
| Sabah | Ortam kurulumu: Homebrew nedir/neden, Maven nedir/neden, JDK 21 + Java 17 hedefi, IntelliJ (Eclipse yerine) ayarları, `~/workplace/securebank` klonu, `gh auth login` (device code), Docker 8. güne bırakıldı |
| 11:06 | PR #3: **Maven notları** (Soru-Cevap, Maven in 5 Minutes, standart klasör yapısı, `pom.xml` anatomisi ve scope'lar) |
| 11:28–13:50 | PR #4–#11: dev.java Language Basics özetleri: değişkenler, primitive tipler, diziler, `var`, operatörler, operatör özeti, ifadeler/komutlar/bloklar, **akış kontrolü**, **switch**, **switch expression ve `yield`** |
| Öğleden sonra | IntelliJ'de Claude Code eklentisi önerisi; notların güncel görünmemesi (`git pull` gerekiyordu) |
| 18:49 | PR #13: notlar `java-backend-learning-path` reposuna Jupyter notebook olarak taşındı (başka oturumda), securebank'tan `public/docs` kaldırıldı |
| 22:40–22:57 | **JOB-85**: Vite + React + MUI iskeleti (PR #14), Jira Done |
| 22:50–23:00 | ServiceContainer, Tailwind (MUI ile), TS ağırlıklı kurgu |
| 23:10–23:45 | maistro-ui karşılaştırması → interceptor zinciri, endpoint'ler, runtime config, zaman aşımı, dosya indirme |
| 23:17 | Gece mentor incelemesi JOB-2'ye yazıldı (4/10) → önyüz bulguları düzeltildi |
| 23:30 | Gece incelemesi elle yeniden çalıştırıldı: yine 4/10 (backend yok), 2 yeni önyüz bulgusu (F5'te login'e atılma, tekrar sonrası 401) |
| ~23:30 | PR #14 `main`'e squash-merge edildi (Claude değil; sen ya da başka bir oturum) |
| 23:40–00:00 | `gun-01/JOB-85-ui-iyilestirme`: MUI boşluklarını silen CSS katman hatası, lucide ikonlar, Inter font, okunur rozetler, hesap seçici, port 3000, 2 bulgu düzeltmesi (**PR #15**) |

---

## 3. Öğrenme (JOB-22)

### 3.1 Maven notları
- **Maven nedir:** Java'nın build aracı + bağımlılık yöneticisi (npm + webpack karışımı gibi). `pom.xml` = `package.json`.
- **Lifecycle:** `validate → compile → test → package → verify → install → deploy`; bir phase'i çağırınca öncekiler de çalışır.
- **Phase / plugin / goal:** phase bir aşama, goal bir plugin'in işi (`compiler:compile`), phase'lere goal'ler bağlıdır.
- **Scope'lar:** `compile` (varsayılan), `provided`, `runtime` (ör. PostgreSQL driver), `test` (JUnit).
- Standart klasör yapısı (`src/main/java`, `src/test/java`, `src/main/resources`), `~/.m2`, Maven Wrapper (8. gün).

### 3.2 dev.java Language Basics (bölüm 5–14)
| Bölüm | Konu | En önemli çıkarım |
|---|---|---|
| 5 | Değişkenler | instance / static / local / parametre; isimlendirme kuralları |
| 6 | Primitive tipler | 8 tip, varsayılan değerler; **para için `double` değil `BigDecimal`** |
| 7 | Diziler | sabit boyut, `Arrays` yardımcıları, `System.arraycopy` |
| 8 | `var` | sadece yerel değişkende, tip derleme zamanında belli |
| 9–10 | Operatörler | öncelik tablosu, `==` vs `equals`, integer bölme, `++i` vs `i++` |
| 11 | İfade / komut / blok | ifade değer üretir, komut iş yapar, blok kapsam açar |
| 12 | Akış kontrolü | `if`, `while`/`do-while`, `for`/enhanced for, etiketli `break`/`continue`, `return`, `yield` |
| 13 | `switch` | izin verilen selector tipleri, fall-through, String switch (`equals`), `null` → NPE, Türkçe locale için `toLowerCase(Locale.ROOT)` |
| 14 | Switch expression + `yield` | arrow syntax, exhaustiveness (enum'da `default` gereksiz), `yield` vs `return` vs `break`, Java 12–13'teki `break value` |

dev.java sayfalarının kod blokları okunamadığı için örnekler Oracle Java Tutorials'tan uyarlandı; sayfadaki iki hatalı ifade not edildi
(`yield` sadece switch **expression**'da; derleyicinin eklediği görünmez `default` switch expression'lar için).

### 3.3 Notların yeri
- Önce securebank'ta `public/docs/gun_1_notlar.md` olarak tutuldu (PR #3–#11).
- Sonra **`Raskand/java-backend-learning-path`** reposuna Jupyter notebook olarak taşındı: `language_basics.ipynb` (15 bölüm), `oop_basics.ipynb`.
- securebank'tan kaldırıldı (PR #13); taşınan notebook'ta bütün bölümlerin olduğu kontrol edildi.
- ⚠️ Learning-path reposunun README tablosunda switch expression/`yield` henüz yazmıyor (küçük güncelleme).

---

## 4. Önyüz (JOB-85 + ekler)

Üç aşamada yapıldı; her biri için ayrıntılı belge:

| Aşama | Belge |
|---|---|
| 1. İskelet: Vite, MUI, router, layout, route'lar, lint, test | [`docs/onyuz/gun-01-JOB-85-iskelet.md`](../onyuz/gun-01-JOB-85-iskelet.md) |
| 2. ServiceContainer, Tailwind, TS ağırlıklı kurgu | [`docs/onyuz/gun-01-service-container-tailwind.md`](../onyuz/gun-01-service-container-tailwind.md) |
| 3. maistro-ui'den uyarlananlar + eksik best practice'ler + inceleme düzeltmeleri | [`docs/onyuz/gun-01-ek-gelistirmeler.md`](../onyuz/gun-01-ek-gelistirmeler.md) |

### 4.1 Aşama 1: iskelet
- **Stack:** React 19, Vite 8, TypeScript 6 (şablon TS 7 getiriyor, typescript-eslint desteklemediği için inildi), MUI 9, React Router 8, TanStack Query 5.
- **Tema:** lacivert/petrol yeşili kurumsal palet, `trTR` locale, gölgesiz kartlar.
- **Layout:** AppBar (logo + kullanıcı menüsü) + responsive sol menü (masaüstünde sabit, mobilde hamburger), `aria-current` ile aktif menü; login/register menüsüz `AuthLayout`.
- **Route'lar:** `/login`, `/register`, `/accounts`, `/accounts/:iban`, `/transfer`, `/transfer/:id/otp`, `/transfer/:id/receipt`, `/admin`, 404; `/` → `/accounts`.
- **Güvenlik:** IBAN maskeleme (`TR33 **** … 1326`), `dangerouslySetInnerHTML` lint ile yasak, mutasyonlar otomatik tekrar denenmez.
- Şablon oxlint getiriyordu; kriter ESLint dediği için ESLint + Prettier kuruldu.

### 4.2 Aşama 2: ServiceContainer, Tailwind, TS
- **ServiceContainer:** tipli DI container. TS interface'leri runtime'da olmadığı için her servis bir **token** (Symbol + hayalet tip) ile kaydedilir.
  `singleton`/`transient`, alt scope, döngüsel bağımlılık tespiti. React'te `ServiceContainerProvider` + `useService(token)`.
- **Servisler:** Auth, Account, Transfer; her biri arayüz + `Http*` (gerçek backend) + `InMemory*` (sahte veri).
  `createAppContainer(config)` = composition root (Spring `@Configuration`); `API_MODE=mock|http`.
- **Tailwind 4 + MUI:** CSS `@layer theme, base, mui, components, utilities` sırası ve `StyledEngineProvider enableCssLayer`;
  renkler MUI temasının CSS değişkenlerinden (`text-primary` = `--mui-palette-primary-main`). Layout'lar ve Hesaplarım ekranı Tailwind ile.
- **TS:** `strict` + `noUncheckedIndexedAccess` + `exactOptionalPropertyTypes`; `strictTypeChecked` ESLint; **zod** şemaları backend DTO
  sözleşmesi, tipler şemadan türetilir; branded `Iban` ve `DecimalString`; tutar string, `Intl.NumberFormat`'a string verilir (hassasiyet kaybı yok);
  hatalar `ApiError | NetworkError | ContractError` discriminated union.
- **Hesaplarım** ekranı container'dan besleniyor: skeleton, hata + tekrar dene, kartlar (bakiye, maskeli IBAN, durum rozeti).

### 4.3 Aşama 3: maistro-ui karşılaştırması ve ek geliştirmeler
maistro-ui (Vue) `src/api` klasörü okundu (kopyalanmadı). Kararlar:

| maistro-ui | Karar |
|---|---|
| `ServiceContainer.js` (service locator, `getInstance()`) | Kendi DI container'ımız kaldı (enjeksiyon, test kolaylığı) |
| `ServiceMethodWrapper.js` | Alınmadı: callback → Promise dönüşümüne gerek yok, tip kaybettirir |
| `ApiConstants.js` | Faydalı kısmı alındı: tipli `endpoints.ts` |
| `BaseService.js` interceptor'ları (401 refresh, 403, 503) | **Alındı ve genişletildi** |
| `getBlob`/`postBlob` | `HttpClient.download()` |
| `envHelper` | Best practice olarak runtime config (`public/config.js`) |
| Redux | Eklenmedi: sunucu durumu TanStack Query'de, global istemci durumu yok denecek kadar az |

Eklenenler:
- **Interceptor zinciri:** auth header → `X-Request-Id` + `Accept-Language` → **401 → refresh → bir kez tekrar** (eşzamanlı 401'lerde
  **tek** refresh: single-flight) → 403 bildirimi → 503 servis bandı.
- `AuthService` ↔ `HttpClient` döngüsü **tembel çözümle** kırıldı (Spring `@Lazy` karşılığı).
- **EventBus** (tipli olaylar) + `NotificationCenter` (snackbar kuyruğu), `AvailabilityBanner`, `SessionWatcher` (oturum düşünce önbelleği temizle + login).
- **Zaman aşımı** (varsayılan 15 sn, `NetworkError.timedOut`), **dosya indirme** (dekont PDF için, `Content-Disposition` ayrıştırma).
- **Runtime config:** aynı imaj her ortama ("build once, deploy many"); `window.__APP_CONFIG__` build değerlerini ezer, zod ile doğrulanır.

### 4.4 Gece incelemesi bulgularının düzeltilmesi
| Bulgu | Düzeltme |
|---|---|
| Transfer tutarı negatif/sıfır olabiliyordu | `PositiveMoneySchema` |
| Hesap ve bakiye para birimi ayrı kaynak | `AccountSchema.refine(...)` |
| Logout hatası unhandled rejection | `catch` eklendi |

Bilerek bırakılanlar: URL'de tam IBAN (backend tasarlanırken `id` ile adreslemek değerlendirilecek), `adminOnly` menü filtresi (rol bilgisi Gün 13–15'te).

### 4.5 UI iyileştirmeleri (PR #15)
- **Kök neden:** Emotion `@layer mui;`'yi `<head>`'in başına ekliyordu, MUI en zayıf CSS katmanı oluyordu ve Tailwind reset'i
  MUI'nin tüm iç boşluklarını siliyordu (logo/ikonlar kenara yapışık, rozet yazıları kırpık). `GlobalStyles` ile katman sırası emotion'ın ilk stiline yazıldı.
- **lucide-react** ikonlar (`@mui/icons-material` kaldırıldı), **Inter Variable** font, `BrandLogo`, avatar + "Hesabım" menüsü, boşluklu sol menü.
- **StatusBadge:** açık zemin + koyu yazı (okunur Aktif/Bloke/Kapalı).
- **Hesap seçici:** varsayılan TRY, `ChevronDown` ile açılan listede USD/EUR, seçilen kartta kalır, seçim URL'de `?hesap=<id>`.
- **Port 3000** (`strictPort`).
- İkinci incelemenin 2 hatası: `/auth/me` refresh muafiyetinden çıkarıldı (F5'te login'e atılma), tekrar sonrası 401 → `session:expired`; tutar regex'i.
- Ekran görüntüleri: `docs/onyuz/img/` · Ayrıntı: `gun-01-ek-gelistirmeler.md` bölüm 6.

### 4.6 Kalite durumu
| Kontrol | Sonuç |
|---|---|
| Testler | **11 dosya, 56 test** yeşil |
| `tsc` (strict) | temiz |
| ESLint (`strictTypeChecked`) | temiz |
| Prettier | temiz |
| `npm ci` + `npm run build` | başarılı (bundle ~679 kB / gzip ~213 kB; ekranlar dolunca `lazy()` ile bölünecek) |
| GitHub CI (PR #14) | `build` + `frontend` job'ları yeşil |

---

## 5. Repo, PR ve Jira durumu

| Repo | Durum |
|---|---|
| `Raskand/securebank` (public) | `main`: PR #3–#14 merge (#14 = önyüz iskeleti + ekler, squash). **PR #15 açık** (`gun-01/JOB-85-ui-iyilestirme`) |
| `Raskand/java-backend-learning-path` (private) | `language_basics.ipynb`, `oop_basics.ipynb` |

| Jira | Durum |
|---|---|
| JOB-85 (🖥️ Önyüz) | **Done**, iki özet yorumu |
| JOB-22 (📚 Öğrenme) | notlar tamamlandı (durumunu sen güncelle) |
| JOB-23 (💻 Geliştirme) | **Açık**: backend yapılmadı |
| JOB-2 (Gün 1) | Gece incelemesi yorumu: 🔧 4/10 |

---

## 6. Yarına kalanlar

### Senin yapman gerekenler (öncelik sırasıyla)
1. **Gün 1 backend'i (JOB-23), aynı branch'e.** Gece incelemesinin önerisi: 09:00'da ilk 20 dakikada `pom.xml` (Java 17) + `Account`.
   - `pom.xml` (`groupId com.securebank`, `artifactId bank-core`, `maven.compiler.release 17`)
   - `User` (id, username, passwordHash, role), `Account` (`private` alanlar, `BigDecimal balance`, `deposit`/`withdraw`,
     negatif bakiyede `IllegalArgumentException`, karşılaştırmada **`compareTo`**), `Transaction`, `main` içinde iki hesap arası transfer
   - README'ye bir cümle: neden `new BigDecimal("0.1")` (`new BigDecimal(0.1)` değil)
   - PR #14 squash-merge edildiği için eski `gun-01/JOB-2-java17-oop` branch'inin geçmişi `main`'den ayrıştı. Yerelde
     commit'lenmemiş Java işin yoksa: `git checkout main && git pull && git branch -D gun-01/JOB-2-java17-oop && git checkout -b gun-01/JOB-2-java17-oop`,
     ilk push'ta `git push --force-with-lease -u origin gun-01/JOB-2-java17-oop`.
2. Önyüzü kendi makinende çalıştır ve belgeleri oku (yaklaşık 30 dk): PR #15'i merge et ya da branch'ini çek, `cd frontend && npm install && npm run dev` → **http://localhost:3000**, sonra `npm test`.
   Belgelerdeki "kır ve onar" denemelerinden en az ikisini yap.
3. PR #15'i (UI) incele ve merge et; backend PR'ını ayrıca aç.
4. Jira: JOB-22 ve JOB-23 durumlarını güncelle.
5. Gün 2 (JOB-3, modern Java): records, sealed interface, pattern matching. Önyüzdeki `AppError` union'ı ve `satisfies` tablosu bunların TS karşılığı.

### Açık sorular / öneriler
- Redux Toolkit'i plana ayrı bir dilim olarak eklemek ister misin? (Mülakat için değerli.)
- Learning-path README güncellemesi.
- Boş Claude Doc "Gün 1 Notları: Maven" hâlâ duruyor; silinsin mi?

---

## 7. Günün mülakat soruları (tek listede)

**Java / backend**
1. `new BigDecimal(0.1)`, `new BigDecimal("0.1")` ve `BigDecimal.valueOf(0.1)` farkı? Bakiye kontrolünde neden `equals` değil `compareTo`?
2. Maven lifecycle'da `mvn package` hangi phase'leri çalıştırır? `install` ile farkı?
3. Switch expression'dan bir bloktan değer döndürmek için neden `return` değil `yield`?
4. Enum switch expression'da `default` yazmamak neden bazen daha güvenli?
5. Spring'de singleton bir bean'e prototype scope'lu bean inject edersen her çağrıda yeni örnek alır mısın? (gece incelemesinden)

**Full stack**
6. Spring Boot `BigDecimal`'ı JSON'a string mi number mı yazar? Önyüz string bekliyorsa backend'de ne yaparsın, yapmazsan önyüzde hangi hata çıkar? (gece incelemesinden)
7. Aynı anda 5 istek 401 alırsa ne olur? Single-flight refresh neden gerekli?
8. Idempotency key'i kim üretir, backend'de nerede ve ne kadar saklanır?
9. `X-Request-Id`'yi backend'de nereye yazarsın? (`OncePerRequestFilter` + MDC)
10. Service locator ile dependency injection arasındaki fark? (maistro-ui vs SecureBank)

**Önyüz**
11. `z.infer` ile tip türetmek ile `as Account` demek arasındaki fark?
12. CSS `@layer` olmadan MUI + Tailwind'de ne tür sorunlar çıkar?
13. "Build once, deploy many" neden önemli?
