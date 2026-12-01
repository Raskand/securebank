# Günlük geliştirme hedefleri

Mentor ajanı her PR'ı buradaki **kabul kriterlerine** göre inceler.
Kaynak: Jira `JOB` projesindeki günlük "💻 Geliştirme" sub-task'ları.

Her gün iki bölümden oluşur: **backend** (14:00–16:00) ve **🖥️ Önyüz** (19:30–21:30).
İkisi de aynı günlük branch'te geliştirilir ve aynı PR'da incelenir.
Commit mesajlarında ilgili bölümün **Commit anahtarı**nı kullan (önyüz için `feat(fe):` scope'u).

---

## Hafta 1 · Saf Java (Spring yok)

## Gün 01
**Konu:** Java 17'ye giriş ve OOP · **Jira:** JOB-2 · **Commit anahtarı:** JOB-23
**Branch:** `gun-01/JOB-2-java17-oop`

- [ ] Maven projesi, `.gitignore`
- [ ] `User` (id, username, passwordHash, role)
- [ ] `Account` (id, iban, owner, currency, `BigDecimal balance`), `deposit`/`withdraw`; negatif bakiye engelleniyor
- [ ] `Transaction` (id, fromIban, toIban, amount, createdAt)
- [ ] `main` içinde iki hesap arasında basit transfer çalışıyor
- [ ] Alanlar `private`, kapsülleme doğru
- [ ] `new BigDecimal("0.1")` kullanımı ve nedeni README'de bir cümleyle açıklandı

### 🖥️ Önyüz (19:30–21:30): Vite + React + TS + MUI iskeleti · Commit anahtarı: JOB-85

- [ ] `frontend/`: Vite react-ts projesi; MUI, React Router, TanStack Query kurulu
- [ ] Banka teması (`createTheme`), Türkçe locale
- [ ] Layout: AppBar + sol menü (Hesaplarım, Para Transferi, Admin)
- [ ] Boş route'lar: `/login`, `/register`, `/accounts`, `/accounts/:iban`, `/transfer`, `/transfer/:id/otp`, `/transfer/:id/receipt`, `/admin`, 404
- [ ] ESLint + Prettier temiz, Vitest kurulu ve 1 test yeşil

## Gün 02
**Konu:** Modern Java ve nesne sözleşmeleri · **Jira:** JOB-3 · **Commit anahtarı:** JOB-26
**Branch:** `gun-02/JOB-3-modern-java`

- [ ] `AccountStatus` enum: ACTIVE, FROZEN, CLOSED
- [ ] `TransactionStatus` enum: PENDING, COMPLETED, FAILED
- [ ] `record Money(BigDecimal amount, Currency currency)`: compact constructor'da negatif/null kontrolü; `add`/`subtract` yeni nesne döndürüyor
- [ ] `sealed interface TransferResult permits Success, Failed`; `Failed` hata sebebini taşıyor
- [ ] Sonuç switch pattern matching ile işleniyor (default yok, exhaustive)
- [ ] `Account` için `equals`/`hashCode` sadece `iban` üzerinden

### 🖥️ Önyüz (19:30–21:30): API tipleri, MSW, formatlama · Commit anahtarı: JOB-86

- [ ] `src/api/types.ts`: `Money`, `Account`, `Transaction`, `TransferRequest`, `TransferResult` (discriminated union), `ProblemDetail`
- [ ] Status union'ları backend enum'larıyla birebir
- [ ] MSW: accounts, transactions, transfers handler'ları + seed veri
- [ ] `formatMoney` (`Intl.NumberFormat tr-TR`), `formatIban`, `maskIban` + unit testler
- [ ] Önyüzde para aritmetiği `number` ile yapılmıyor; nedeni README'de

## Gün 03
**Konu:** Collections ve Generics · **Jira:** JOB-4 · **Commit anahtarı:** JOB-29
**Branch:** `gun-03/JOB-4-collections-generics`

- [ ] `interface Repository<T, ID>`: `save`, `findById` (`Optional<T>`), `findAll`, `deleteById`
- [ ] `InMemoryAccountRepository`: `Map<String, Account>`, key = IBAN
- [ ] `findByOwner(userId)`
- [ ] İşlemler en yeniden eskiye `Comparator` ile sıralanıyor
- [ ] Aynı IBAN ile ikinci kayıt engelleniyor

### 🖥️ Önyüz (19:30–21:30): Hesaplarım ekranı · Commit anahtarı: JOB-87

- [ ] Hesap kartları: maskeli IBAN, bakiye, para birimi, durum chip'i
- [ ] Para birimi bazında toplam bakiye
- [ ] `useQuery`; loading (Skeleton), boş ve hata durumları
- [ ] IBAN kopyalama (tam IBAN panoya, ekranda maskeli)
- [ ] Responsive grid; karttan detaya geçiş

## Gün 04
**Konu:** Exception'lar ve fonksiyonel Java · **Jira:** JOB-5 · **Commit anahtarı:** JOB-32
**Branch:** `gun-04/JOB-5-exceptions-streams`

- [ ] `BankingException extends RuntimeException` (taban sınıf)
- [ ] `InsufficientBalanceException`, `AccountNotFoundException`, `AccountFrozenException`; mesajlarda IBAN maskeli (`TR12****5678`)
- [ ] `StatementService.getStatement(iban, from, to)` tarih filtresi
- [ ] Gelen/giden toplamları `partitioningBy` veya `groupingBy` ile
- [ ] En yüksek 5 işlem (`sorted` + `limit`)
- [ ] Ekstre kodunda `for` döngüsü yok, tamamen Stream

### 🖥️ Önyüz (19:30–21:30): Hesap detayı ve ekstre · Commit anahtarı: JOB-88

- [ ] Hesap özeti başlığı
- [ ] MUI X `DataGrid` işlem listesi (gelen yeşil, giden kırmızı, karşı IBAN maskeli)
- [ ] Tarih filtresi URL query param'ında
- [ ] Gelen/giden toplamları ve en yüksek 5 işlem
- [ ] Olmayan IBAN → 404 ekranı

## Gün 05 ⭐
**Konu:** Concurrency ve JVM · **Jira:** JOB-6 · **Commit anahtarı:** JOB-35
**Branch:** `gun-05/JOB-6-concurrency`

- [ ] `ExecutorService` ile 100 thread aynı hesaptan çekiyor; senkronizasyonsuz versiyonda yanlış bakiye gösteriliyor
- [ ] Hesap başına `ReentrantLock` ile düzeltildi
- [ ] A→B ve B→A eşzamanlı transferle deadlock üretildi (`jstack` çıktısı veya açıklaması)
- [ ] Kilitler sıralı alınarak (küçük ID/IBAN önce) deadlock çözüldü
- [ ] README'de "Concurrency deneyi" bölümü

### 🖥️ Önyüz (19:30–21:30): Para transferi formu · Commit anahtarı: JOB-89

- [ ] React Hook Form + Zod: TR IBAN, tutar > 0, tutar ≤ bakiye, FROZEN hesap seçilemez
- [ ] Onay dialog'u (özet) → Onayla
- [ ] Çift gönderim koruması: disabled + spinner; form başına `crypto.randomUUID()` idempotency key
- [ ] `COMPLETED` → dekont, `PENDING_OTP` → OTP ekranı yönlendirmesi
- [ ] Hata mesajları `ProblemDetail`'dan

## Gün 06 ⭐
**Konu:** Unit test: mock, spy, stub · **Jira:** JOB-7 · **Commit anahtarı:** JOB-38
**Branch:** `gun-06/JOB-7-unit-test`

- [ ] `pom.xml`: JUnit 5, Mockito, JaCoCo
- [ ] **Mock:** `AccountRepository` mock'lanıp `verify(repo, times(2)).save(any())`
- [ ] **Stub:** `when(repo.findById(...)).thenReturn(Optional.of(...))`
- [ ] **Spy:** `AuditService` spy; gerçek metot çalışıyor ve çağrı doğrulanıyor
- [ ] **ArgumentCaptor** ile kaydedilen `Transaction` doğrulanıyor
- [ ] Yetersiz bakiye, dondurulmuş hesap, olmayan hesap → `assertThrows`
- [ ] `@ParameterizedTest` ile geçersiz tutarlar
- [ ] Servis katmanı coverage %70+

### 🖥️ Önyüz (19:30–21:30): Önyüz testleri (Vitest + RTL + MSW) · Commit anahtarı: JOB-90

- [ ] Hesaplarım: loading/veri/boş/hata testleri (`server.use` ile **stub**)
- [ ] Transfer validasyon testleri
- [ ] Çift tıklamada tek istek (`vi.fn()` **mock**)
- [ ] `vi.spyOn` ile en az 1 **spy** testi
- [ ] Bileşen coverage %60+; README'de Mockito ↔ Vitest tablosu

## Gün 07 🎯
**Konu:** Değerlendirme #1 + refactor · **Jira:** JOB-8 · **Commit anahtarı:** JOB-42
**Branch:** `gun-07/JOB-8-hafta1-review`

- [ ] En az 2 anlamlı refactor (ör. `TransferValidator` çıkarımı)
- [ ] Tüm testler yeşil
- [ ] README'de "1. Hafta: Neler yapıldı"

### 🖥️ Önyüz (19:30–21:30): 1. hafta önyüz review'ı · Commit anahtarı: JOB-91

- [ ] Ortak bileşenler: `MoneyText`, `IbanText`, `StatusChip`, `PageHeader`, `ErrorState`, `EmptyState`
- [ ] Feature-based klasör yapısı
- [ ] `lint` ve `tsc --noEmit` temiz
- [ ] Temel a11y: label'lar, buton isimleri, klavye ile transfer
- [ ] README'de "Önyüz" bölümü

---

## Hafta 2 · Spring, veritabanı, güvenlik

## Gün 08
**Konu:** Spring Core ve Docker · **Jira:** JOB-9 · **Commit anahtarı:** JOB-45
**Branch:** `gun-08/JOB-9-spring-boot-docker`

- [ ] Spring Boot projesi (Java 17, Web, JPA, Validation, PostgreSQL, Redis, Security, Actuator, Flyway)
- [ ] `docker-compose.yml`: `postgres:16`, `redis:7`, volume, healthcheck
- [ ] `application.yml` + `dev` profili; DB bilgileri environment variable'dan
- [ ] Domain ve servisler bean olarak, **constructor injection** ile
- [ ] `GET /actuator/health` UP
- [ ] 1. haftanın testleri hâlâ yeşil
- [ ] Geçici `permitAll()` (13. günde kaldırılacak)

### 🖥️ Önyüz (19:30–21:30): API client, proxy, hata eşleme · Commit anahtarı: JOB-92

- [ ] Merkezi API client (`/api`, timeout)
- [ ] Vite proxy `/api` → `localhost:8080`
- [ ] `VITE_USE_MOCKS` ile MSW aç/kapa
- [ ] `ProblemDetail` → form alanı hataları (400) ve Snackbar (404/409/423/429/5xx)
- [ ] Hesap aç modalı + `invalidateQueries`

## Gün 09
**Konu:** REST API · **Jira:** JOB-10 · **Commit anahtarı:** JOB-48
**Branch:** `gun-09/JOB-10-rest-api`

- [ ] `POST /api/accounts` → 201 + `Location`
- [ ] `GET /api/accounts`, `GET /api/accounts/{iban}`
- [ ] `GET /api/accounts/{iban}/transactions?from=&to=`
- [ ] `POST /api/transfers`
- [ ] Record DTO'lar; entity dışarı çıkmıyor
- [ ] Validation: IBAN `@Pattern`, `@Positive`, `@NotNull`
- [ ] `@RestControllerAdvice` + `ProblemDetail`
- [ ] Swagger UI çalışıyor

### 🖥️ Önyüz (19:30–21:30): Gerçek API entegrasyonu · Commit anahtarı: JOB-93

- [ ] `VITE_USE_MOCKS=false` ile hesaplar, hesap aç, ekstre, transfer gerçek backend'le çalışıyor
- [ ] Tipler backend DTO'larıyla birebir (bonus: `openapi-typescript` ile üretim)
- [ ] 400 validation hataları ilgili alanlarda
- [ ] Transfer sonrası liste ve ekstre otomatik yenileniyor

## Gün 10
**Konu:** JPA/Hibernate (1) · **Jira:** JOB-11 · **Commit anahtarı:** JOB-51
**Branch:** `gun-10/JOB-11-jpa-entities`

- [ ] Flyway `V1__init.sql`: `users`, `accounts`, `transactions`, `audit_logs`
- [ ] `accounts.iban` ve `transactions.idempotency_key` UNIQUE, foreign key'ler
- [ ] Para alanları `NUMERIC(19,2)`
- [ ] Entity ilişkileri; tüm `@ManyToOne` → `LAZY`
- [ ] Spring Data: `findByIban`, `findByOwnerId`
- [ ] `ddl-auto=validate`

### 🖥️ Önyüz (19:30–21:30): Hata sayfaları ve dayanıklılık · Commit anahtarı: JOB-94

- [ ] Global `ErrorBoundary`
- [ ] 404, 403 ve servis kullanılamıyor sayfaları
- [ ] Query ayarları: 4xx'te retry yok; bakiye `staleTime: 0`
- [ ] Ağ hatası banner'ı
- [ ] Route bazlı code splitting

## Gün 11 ⭐
**Konu:** Transaction ve locking · **Jira:** JOB-12 · **Commit anahtarı:** JOB-54
**Branch:** `gun-11/JOB-12-transaction-locking`

- [ ] `TransferService.transfer()` tek `@Transactional`
- [ ] `@Lock(PESSIMISTIC_WRITE)` ile `findByIdForUpdate`
- [ ] İki hesap ID sırasına göre kilitleniyor
- [ ] `Account`'ta `@Version`
- [ ] Ekstre `Pageable` / `Page<TransactionDto>`
- [ ] Bir N+1 bulunup `JOIN FETCH`/`@EntityGraph` ile düzeltildi; önce/sonra sorgu sayısı README'de
- [ ] Okuma metotları `@Transactional(readOnly = true)`

### 🖥️ Önyüz (19:30–21:30): Server-side sayfalama, 409 · Commit anahtarı: JOB-95

- [ ] Ekstre `paginationMode="server"`; `page/size/sort` → `Pageable`
- [ ] `keepPreviousData` ile akıcı sayfa geçişi
- [ ] 409 Conflict → çakışma mesajı ve "Tekrar dene"
- [ ] Bakiyede optimistic update yok; nedeni README'de

## Gün 12
**Konu:** SQL, function/procedure · **Jira:** JOB-13 · **Commit anahtarı:** JOB-57
**Branch:** `gun-12/JOB-13-sql-procedure`

- [ ] `fn_daily_transfer_total(account_id, date)` function (Flyway V2)
- [ ] Günlük limit kontrolü transferde kullanılıyor → `DailyLimitExceededException`
- [ ] `sp_monthly_statement(account_id, month)` procedure (Flyway V3)
- [ ] Java'dan native query / `@Procedure` ile çağrılıyor
- [ ] `transactions(from_account_id, created_at)` composite index; `EXPLAIN` README'de

### 🖥️ Önyüz (19:30–21:30): Günlük limit, aylık özet · Commit anahtarı: JOB-96

- [ ] Backend: `GET /api/accounts/{iban}/limits`
- [ ] Transfer formunda kalan limit `LinearProgress` + aşım uyarısı
- [ ] `DailyLimitExceededException` mesajı
- [ ] Hesap detayında aylık özet sekmesi (procedure çıktısı)

## Gün 13 ⭐
**Konu:** Spring Security (1): login · **Jira:** JOB-14 · **Commit anahtarı:** JOB-60
**Branch:** `gun-13/JOB-14-auth-login`

- [ ] `POST /api/auth/register`: BCrypt + şifre politikası
- [ ] `POST /api/auth/login`: `AuthenticationManager`
- [ ] Kendi `UserDetailsService`
- [ ] Redis brute-force: `INCR` + 15 dk TTL, 5 denemede `423`, başarıda sıfırlama
- [ ] Her login denemesi `AuditLog`'da
- [ ] Hata mesajı kullanıcı varlığını sızdırmıyor
- [ ] Geçici `permitAll()` kaldırıldı

### 🖥️ Önyüz (19:30–21:30): Kayıt ve giriş ekranları · Commit anahtarı: JOB-97

- [ ] `/register`: canlı şifre politikası kontrol listesi
- [ ] `/login`: genel hata mesajı (kullanıcı varlığı sızmıyor)
- [ ] 423 → kilit mesajı + geri sayım
- [ ] Doğru `autocomplete` öznitelikleri, şifre göster/gizle
- [ ] Kayıt sonrası login'e yönlendirme

## Gün 14 🎯
**Konu:** Değerlendirme #2 + refactor · **Jira:** JOB-15 · **Commit anahtarı:** JOB-64
**Branch:** `gun-14/JOB-15-hafta2-review`

- [ ] Servis katmanında refactor
- [ ] `docker compose down -v && up` ile sıfırdan kurulum çalışıyor
- [ ] README: "2. Hafta" ve kurulum adımları

### 🖥️ Önyüz (19:30–21:30): 2. hafta önyüz review'ı · Commit anahtarı: JOB-98

- [ ] Uçtan uca manuel senaryo: kayıt → giriş → hesap aç → transfer → ekstre
- [ ] Yeni ekranlar için RTL testleri
- [ ] Lighthouse a11y 90+ (login, hesaplarım)
- [ ] README güncel

---

## Hafta 3 · Güvenlik, test, mikroservis, DevOps

## Gün 15 ⭐
**Konu:** JWT authentication filter · **Jira:** JOB-16 · **Commit anahtarı:** JOB-67
**Branch:** `gun-15/JOB-16-jwt-filter`

- [ ] Login → access (15 dk) + refresh (7 gün) token
- [ ] `JwtAuthenticationFilter extends OncePerRequestFilter`; geçersiz token'da zinciri bozmadan devam
- [ ] Stateless `SecurityFilterChain`; `/api/auth/**` açık
- [ ] Roller CUSTOMER/ADMIN; admin freeze endpoint'i `@PreAuthorize`
- [ ] IDOR: sadece kendi hesabından transfer/ekstre, aksi halde 403
- [ ] Logout: `jti` Redis blacklist'e kalan ömür kadar TTL ile
- [ ] `POST /api/auth/refresh`
- [ ] CORS: React dev sunucusu

### 🖥️ Önyüz (19:30–21:30): JWT oturum yönetimi ⭐ · Commit anahtarı: JOB-99

- [ ] `AuthProvider` (Context)
- [ ] Access token bellekte; refresh stratejisi README'de gerekçeli
- [ ] Interceptor: Bearer header; 401'de **tek** refresh + bekleyen istek kuyruğu
- [ ] Refresh başarısız → "Oturumunuz sona erdi" + login
- [ ] `ProtectedRoute`, `RoleRoute` (ADMIN)
- [ ] 403 sayfası; logout'ta backend çağrısı + cache temizliği

## Gün 16
**Konu:** Spring test katmanları · **Jira:** JOB-17 · **Commit anahtarı:** JOB-70
**Branch:** `gun-16/JOB-17-spring-test`

- [ ] `@WebMvcTest` + `@MockitoBean`: 400 ve 201 senaryoları
- [ ] Security testleri: 401 (token yok), 403 (başkasının hesabı), 403 (CUSTOMER → admin)
- [ ] `@DataJpaTest` + Testcontainers PostgreSQL
- [ ] `@SpringBootTest` + Testcontainers (PostgreSQL + Redis) uçtan uca
- [ ] 50 thread eşzamanlı A↔B transfer: toplam bakiye korunuyor, deadlock yok
- [ ] Brute-force testi (6. deneme 423)
- [ ] `mvn verify` tüm testleri çalıştırıyor

### 🖥️ Önyüz (19:30–21:30): Auth testleri, Playwright · Commit anahtarı: JOB-100

- [ ] `ProtectedRoute` ve `RoleRoute` testleri
- [ ] Interceptor: 401 → refresh → tekrar; 3 eşzamanlı istekte tek refresh
- [ ] Playwright smoke: giriş → hesap aç → transfer → ekstre
- [ ] Test komutları README'de

## Gün 17
**Konu:** SOAP ve Redis ileri kullanım · **Jira:** JOB-18 · **Commit anahtarı:** JOB-73
**Branch:** `gun-17/JOB-18-soap-idempotency`

- [ ] Zorunlu `Idempotency-Key` header; Redis `SET NX EX`; tekrar gelen istek ilk sonucu döndürüyor
- [ ] DB unique constraint ikinci savunma hattı
- [ ] 10.000 TL üstü → `PENDING_OTP`; 6 haneli OTP, 3 dk TTL; `/confirm`; 3 hatada iptal
- [ ] SOAP `GetExchangeRate` endpoint'i, WSDL erişilebilir
- [ ] Döviz transferinde kur SOAP'tan, `@Cacheable` ile 5 dk Redis'te

### 🖥️ Önyüz (19:30–21:30): OTP, idempotency, döviz, 429 · Commit anahtarı: JOB-101

- [ ] `Idempotency-Key` header'ı; yeniden denemede aynı key
- [ ] OTP ekranı: 6 hane, otomatik odak, yapıştırma, 3 dk geri sayım, kalan hak
- [ ] 3 hatada iptal ve forma dönüş
- [ ] Döviz transferinde kur ve karşı tutar önizlemesi
- [ ] 429 mesajı; OTP için RTL testi

## Gün 18 ⭐
**Konu:** Mikroservis (1): Kafka ve notification · **Jira:** JOB-19 · **Commit anahtarı:** JOB-76
**Branch:** `gun-18/JOB-19-kafka-notification`

- [ ] Mono-repo: `bank-service/`, `notification-service/`
- [ ] docker-compose'da Kafka (KRaft)
- [ ] `TransferCompleted` event'i commit **sonrası** gönderiliyor (`@TransactionalEventListener(AFTER_COMMIT)`)
- [ ] `notification-service` `@KafkaListener` ile dinliyor
- [ ] Notification kapalıyken transfer başarılı; açılınca event'leri işliyor
- [ ] README'de bounded context diyagramı

### 🖥️ Önyüz (19:30–21:30): Dekont ve admin ekranı · Commit anahtarı: JOB-102

- [ ] Dekont ekranı + yazdırma (print CSS)
- [ ] `/admin` (sadece ADMIN): hesap arama
- [ ] Dondur/aç: onay dialog'u + gerekçe
- [ ] Dondurulan hesap müşteri tarafında FROZEN ve transferde seçilemez

## Gün 19
**Konu:** Mikroservis (2) ve CI/CD · **Jira:** JOB-20 · **Commit anahtarı:** JOB-79
**Branch:** `gun-19/JOB-20-gateway-cicd`

- [ ] `api-gateway/`: `/api/**` → bank-service
- [ ] Gateway'de JWT stratejisi uygulandı ve README'de gerekçelendirildi
- [ ] Transfer endpoint'ine Redis `RequestRateLimiter` → 429
- [ ] Kur servisine Resilience4j circuit breaker + fallback
- [ ] Her servis için multi-stage Dockerfile
- [ ] `docker compose up --build` ile tüm sistem ayakta
- [ ] CI: build + test + image; README'de badge

### 🖥️ Önyüz (19:30–21:30): Önyüz Docker, compose, CI · Commit anahtarı: JOB-103

- [ ] Multi-stage `frontend/Dockerfile` (node → nginx)
- [ ] `nginx.conf`: SPA fallback, `/api` → gateway, cache header'ları
- [ ] Güvenlik header'ları (CSP, X-Frame-Options, X-Content-Type-Options)
- [ ] Compose'da `frontend`; `http://localhost`'ta tüm uygulama
- [ ] CI `frontend` job'u: lint, type-check, test, build

## Gün 20 🎯
**Konu:** Final · **Jira:** JOB-21 · **Commit anahtarı:** JOB-81
**Branch:** `gun-20/JOB-21-final-review`

- [ ] README son hali: amaç, mimari, kurulum, API örnekleri, "Tasarım kararları"
- [ ] Demo senaryosu README'de (login, kilit, transfer, idempotency, OTP, eşzamanlılık testi)
- [ ] Tüm testler ve CI yeşil

### 🖥️ Önyüz (19:30–21:30): Final cilası · Commit anahtarı: JOB-104

- [ ] Tüm ekranlar 375px ve masaüstünde düzgün
- [ ] README'de ekran görüntüleri
- [ ] UI üzerinden demo provası (kilit → transfer → idempotency → OTP → dekont)
- [ ] Önyüz + backend testleri ve CI yeşil
