# 🏦 SecureBank

[![CI](https://github.com/Raskand/securebank/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Raskand/securebank/actions/workflows/ci.yml)

Hesaptan hesaba para transferi yapan, güvenliği ön planda tutan full stack bir bankacılık uygulaması.
**Java 21 + Spring Boot 4** backend ve **React + TypeScript + MUI** önyüz, 20 günlük bir bootcamp boyunca adım adım geliştiriliyor.

> Her gün ayrı bir branch'te geliştirilir, Pull Request ile `main`'e alınır ve her PR bir
> yapay zekâ mentor ajanı tarafından o günün hedeflerine göre incelenir.

---

## Özellikler

| Alan | Özellik |
|---|---|
| Kimlik doğrulama | Kayıt/giriş, BCrypt, JWT access + refresh token, Redis ile logout blacklist |
| Hesap | Hesap açma (TRY/USD/EUR), listeleme, bakiye, sayfalı ekstre, aylık özet |
| Transfer | IBAN ile hesaptan hesaba transfer, günlük limit, döviz çevirimi |
| Güvenlik | Brute-force kilidi, IDOR koruması, idempotency key, OTP onayı, rate limiting, audit log |
| Tutarlılık | `@Transactional`, sıralı pessimistic locking (deadlock önleme), `@Version` |
| Entegrasyon | SOAP kur servisi, Kafka ile `TransferCompleted` event'i |
| Mimari | API Gateway, notification-service, circuit breaker |
| Önyüz | Giriş/kayıt, hesaplarım, ekstre, para transferi, OTP onayı, dekont (yazdır), yönetici ekranı, koyu tema, mobil |
| Çalıştırma | Tek komut `docker compose up --build` (7 konteyner), CI: build/test/Testcontainers, imajlar, uçtan uca compose testi |

## Teknolojiler

**Önyüz:** React · TypeScript · Vite · MUI + MUI X DataGrid · React Router · TanStack Query ·
React Hook Form + Zod · MSW · Vitest + React Testing Library · Playwright · nginx

**Backend:** Java 21 · Spring Boot 4 · Spring Security · Spring Data JPA / Hibernate · PostgreSQL · Flyway ·
Redis · Kafka · Spring-WS (SOAP) · Spring Cloud Gateway · Resilience4j ·
JUnit 5 · Mockito · Testcontainers · Docker Compose · GitHub Actions

## Ekran görüntüleri (Gün 20)

Masaüstü (1280 px) ve mobil (375 px). Yeniden üretmek: `cd frontend && SCREENSHOTS=1 npx playwright test playwright/screenshots.spec.ts`.

| Giriş | Hesaplarım | Ekstre |
|---|---|---|
| ![Giriş](docs/ekran-goruntuleri/01-giris.png) | ![Hesaplarım](docs/ekran-goruntuleri/02-hesaplarim.png) | ![Ekstre](docs/ekran-goruntuleri/03-ekstre.png) |
| **Transfer onayı** | **OTP** | **Dekont** |
| ![Transfer](docs/ekran-goruntuleri/04-transfer.png) | ![OTP](docs/ekran-goruntuleri/05-otp.png) | ![Dekont](docs/ekran-goruntuleri/06-dekont.png) |
| **Yönetici** | **Koyu tema** | **Mobil (ekstre)** |
| ![Yönetici](docs/ekran-goruntuleri/07-yonetici.png) | ![Koyu tema](docs/ekran-goruntuleri/08-koyu-tema.png) | ![Mobil](docs/ekran-goruntuleri/03-ekstre-mobil.png) |

Mobil görünümün tamamı `docs/ekran-goruntuleri/*-mobil.png`. 375 px'te yatay taşma CI'da test ediliyor
(`playwright/responsive.spec.ts`); demo senaryosu: [docs/demo-senaryosu.md](docs/demo-senaryosu.md).

## Mimari

```
  ┌───────────────────────┐
  │ frontend (React+MUI)  │  nginx: SPA + /api proxy
  └──────────┬────────────┘
             ▼
                ┌──────────────┐
                │ api-gateway  │── JWT doğrulama, Redis rate limit
                └──────┬───────┘
                       ▼
                ┌──────────────┐      ┌────────────┐
                │ bank-service │─────▶│ PostgreSQL │  (Flyway, function/procedure)
                │              │─────▶│   Redis    │  (lock, blacklist, idempotency, OTP, cache)
                │              │─SOAP▶│ kur servisi│  (circuit breaker)
                └──────┬───────┘      └────────────┘
                       │ TransferCompleted (Kafka)
                       ▼
              ┌─────────────────────┐
              │ notification-service│
              └─────────────────────┘
```

## Mikroservisler ve olaylar (Gün 18)

Repo bir **mono-repo**: her servis kendi Maven projesi, kendi `pom.xml`'i, kendi süreci. Aralarında kod paylaşımı yok;
tek ortak şey Kafka'daki olayın sözleşmesi ([`contract/events/transfer-completed.json`](contract/events/transfer-completed.json)).

| Klasör | Servis (`spring.application.name`) | Bounded context | Verisi |
|---|---|---|---|
| `backend/` | `bank-service` | Hesap, transfer, kimlik, kur | PostgreSQL + Redis (yalnızca bu servis) |
| `notification-service/` | `notification-service` | Bildirim | Yok (Gün 18: log; kalıcı tekrar tanıma için kendi DB'si gelecek) |

> Kabul kriteri `bank-service/` klasörünü istiyordu. `backend/` klasörü **taşınmadı**: CI, kurulum betiği, korunan dosya
> listesi ve 17 günlük git geçmişi bu yola bağlı; taşımak hiçbir davranış kazandırmadan hepsini kırardı. Servisin adı
> (`bank-service`) uygulama adında, log'larda ve Kafka client-id'sinde.

```mermaid
flowchart LR
  subgraph BankCtx["Bounded context: Bankacılık (bank-service)"]
    API["REST /api/transfers"] --> TX["TransferExecutor<br/>@Transactional, satır kilitleri"]
    TX --> DB[("PostgreSQL")]
    TX -. "publishEvent<br/>(transaction içinde)" .-> L["@TransactionalEventListener<br/>AFTER_COMMIT"]
  end
  L -- "TransferCompleted<br/>key = transferId, IBAN maskeli" --> K[["Kafka topic: transfers<br/>3 partition, KRaft"]]
  subgraph NotifCtx["Bounded context: Bildirim (notification-service)"]
    C["@KafkaListener<br/>group: notification-service"] --> S["NotificationSender<br/>(Gün 18: log)"]
  end
  K --> C
```

- **Commit'ten sonra:** olay transaction içinde yayınlanır ama Kafka'ya `AFTER_COMMIT` dinleyicisi gönderir. Rollback olan
  (ör. yetersiz bakiye) transferin olayı hiç gitmez; "para gönderildi" bildirimi gerçekleşmemiş bir transfer için çıkmaz.
- **Bildirim servisi kapalıysa:** transfer etkilenmez (servisler arası senkron çağrı yok). Olaylar Kafka'da bekler;
  servis açılınca tüketici grubu kaldığı offset'ten devam eder. CI'daki `kurulum` işi bunu uçtan uca dener: servis
  kapalıyken transfer → servis açılır → bekleyen olay işlenir, log'da tam IBAN yok.
- **Kafka kapalıysa:** transfer yine başarılı (`max.block.ms` 3 sn, hata log'lanır, `TransferWithoutKafkaTest`).
  Gün 19 (Gün 18 denetimi): gönderim istek thread'inden ayrıldı (2 thread'lik, 1000'lik kuyruklu `transferEventExecutor`);
  AFTER_COMMIT dinleyicisi DB bağlantısını 3 sn tutmuyor. Topic'i uygulama değil compose'daki `kafka-init` oluşturuyor
  (Kafka geç açılsa da topic oluşur).
- **En az bir kez teslim:** offset, dinleyici başarıyla döndükten sonra commit edilir; tekrar gelen olay `eventId` ile tanınır.
- **Bozuk mesaj:** log'lanıp atlanır (partition'ı tıkamaz); gönderim hatası ise tekrar denenir.

**Bilinen sınırlar (bilinçli):**
1. Kafka'nın kendisi erişilemezken tamamlanan transferin olayı **kaybolur** (commit oldu, gönderim başarısız). Çözüm
   **transactional outbox**: olay aynı DB transaction'ında bir `outbox` tablosuna yazılır, ayrı bir yayıncı (ya da CDC,
   Debezium) Kafka'ya taşır. Para ile olay arasında "ikisi de ya da hiçbiri" garantisi böyle sağlanır.
2. Tekrar tanıma bellekte (son 10.000 olay): servis yeniden başlarsa, commit edilmemiş son olay iki kez bildirilebilir.
   Kalıcı çözüm: bildirim servisinin kendi DB'sinde `eventId` UNIQUE.

Yerelde: `docker compose up -d --wait postgres redis kafka` → bank-service → `cd notification-service && mvn spring-boot:run`.

## API Gateway (Gün 19)

`api-gateway/` (Spring Cloud Gateway, WebFlux, port 8081): dışarıya açık tek kapı. `/api/**` → bank-service.

- **JWT gateway'de de doğrulanır** (HS256 imza, süre, issuer, `sub`, `jti`; `alg: none` reddedilir). Geçersiz token
  bank-service'e hiç ulaşmaz, 401 gövdesi bank-service'inkiyle aynı (önyüz iki kaynağı ayırt etmeden refresh akışına girer).
  **Neden token yine de bank-service'e geçiyor (ve orada yeniden doğrulanıyor)?** Gateway'in yapamadıkları: çıkış yapılmış
  token'ın kara listesi (Redis'te oturum), kullanıcının hâlâ var/aktif olması, rol bazlı yetki (`@PreAuthorize`). Gateway
  bunları da yapsaydı bank-service'in verisine bağımlı, ikinci bir güvenlik merkezi olurdu. Ayrıca derinlemesine savunma:
  gateway yanlış yapılandırılsa ya da atlatılsa servis yine korunur. Bedeli: imza iki kez doğrulanır (HMAC, mikrosaniyeler).
  Açık uçlar: `POST /api/auth/{register,login,refresh,logout}` (bank-service'teki `SecurityConfig` ile aynı liste).
- **Hız sınırı:** `POST /api/transfers` kullanıcı başına Redis `RequestRateLimiter` (token bucket, Lua ile atomik):
  saniyede 1 jeton, kova 60, istek başı 6 jeton → sürekli hızda dakikada 10, art arda en fazla 10; aşılınca **429**.
  Anahtar doğrulanmış `sub` (IP değil: NAT arkasındaki kullanıcılar birbirini kısıtlamaz, IP değiştiren sınırı aşamaz).
  bank-service'teki Gün 17 sınırı yerinde kalır (gateway'siz erişimde de geçerli).

Yerelde: `cd api-gateway && SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run` → `http://localhost:8081/api/...`.

## Docker ve CI/CD (Gün 19)

**Tek komut:** `docker compose up --build` → PostgreSQL, Redis, Kafka, bank-service, notification-service, api-gateway.
API `http://localhost:8081/api` (gateway; demo kullanıcı `aras`, şifre `DEV_DEMO_PASSWORD`). bank-service'in portu
dışarıya **yayınlanmaz**: JWT ve hız sınırı atlatılamaz. Başlatma sırası healthcheck'lerle (`depends_on: service_healthy`):
altyapı → bank-service (`/actuator/health` UP) → gateway.

**Dockerfile'lar (her serviste, multi-stage):** 1) `maven:3.9-eclipse-temurin-21` ile derleme; önce sadece `pom.xml`
kopyalanır (bağımlılık katmanı kod değişince yeniden indirilmez), BuildKit Maven önbelleği. Spring Boot jar'ı katmanlarına
ayrılır (`-Djarmode=tools extract --layers`). 2) `eclipse-temurin:21-jre-alpine`: sadece JRE ve katmanlar (az değişenden çok
değişene: bağımlılıklar → loader → uygulama; kod değişince yalnız son katman değişir), root olmayan kullanıcı,
`MaxRAMPercentage` (heap konteyner belleğine göre).

**CI (`.github/workflows/ci.yml`, her push ve PR):** `hygiene` (conflict işareti, üretilen dosya) · `guard` (korunan
düzeltmeler, migration'lar) · `build` (her servis `mvn verify`: birim + Spring Boot + Testcontainers'lı `*IT`) · `kurulum`
(README'deki yerel kurulum + Kafka olayı) · `docker` (üç imaj + `scripts/compose-smoke.sh`: tüm sistem konteynerde, gateway
üzerinden giriş, tokensiz 401, transfer → bildirim, 11. transfer 429, bank-service dışarıya kapalı) · `frontend`.

**Sıfır kesintiyle deploy (tasarım notu):** rolling (örnekler tek tek yenilenir; readiness probe geçmeden trafik almaz;
Flyway migration'ları geriye uyumlu: önce sütun ekle, kod geçince eskisini sil) ya da blue-green (yeni sürüm yanında
ayağa kalkar, gateway/yük dengeleyici tek seferde çevrilir, sorun olursa geri çevrilir).

## Transfer akışı

1. `Idempotency-Key` Redis'te kontrol edilir (aynı istek iki kez işlenmez).
2. Gönderen hesabın oturumdaki kullanıcıya ait olduğu doğrulanır (IDOR).
3. Hesap durumları ve para birimi kontrol edilir.
4. Günlük limit bir DB function'ı ile kontrol edilir.
5. Tek bir `@Transactional` içinde iki hesap **ID sırasına göre** `PESSIMISTIC_WRITE` ile kilitlenir.
6. Borç/alacak yazılır, `Transaction` ve `AuditLog` kaydedilir.
7. Commit'ten sonra `TransferCompleted` event'i yayınlanır.

## Ekranlar

| Ekran | Route | Gün |
|---|---|---|
| Giriş / Kayıt | `/login`, `/register` | 13 |
| Hesaplarım | `/accounts` | 3 (mock) → 9 (gerçek API) |
| Hesap detayı ve ekstre | `/accounts/:iban` | 4 → 11 (server-side sayfalama) |
| Para transferi | `/transfer` | 5 → 9 |
| OTP onayı | `/transfer/:id/otp` | 17 |
| Dekont | `/transfer/:id/receipt` | 18 |
| Admin: hesap yönetimi | `/admin` | 18 |
| Hata sayfaları (404/403/5xx) | `*` | 10 |

Önyüz, backend'in **bir adım gerisinden** gelir: 1–8. günlerde planlanan API sözleşmesine göre
MSW (sahte API) ile geliştirilir, 9. günden itibaren her akşam o gün yazılan gerçek API'ye bağlanır.

## Kurulum

> Gün 8'den itibaren backend bir Spring Boot 4.0 uygulaması; PostgreSQL 16 ve Redis 7 Docker'da çalışır.

```bash
# 0. (İsteğe bağlı) Sıfırdan başlamak: konteynerler VE veriler (volume) silinir
docker compose down -v

# 1. Altyapı: PostgreSQL + Redis + Kafka (Gün 18). --wait: hepsi "healthy" olana kadar bekler
cp .env.example .env
docker compose up -d --wait postgres redis kafka   # Gün 19: sadece altyapı (tüm sistem: aşağıda)

# 2. Backend (dev profili: şifre ve JWT anahtarı varsayılanları sadece yerel). Bu terminal meşgul kalır.
cd backend
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run
# başka bir terminalde:
curl localhost:8080/actuator/health         # {"status":"UP", ...}
(cd backend && mvn test)                    # birim + slice + Spring Boot testleri (PostgreSQL ve Redis açık olmalı)
(cd backend && mvn verify)                  # + *IT: Testcontainers kendi PostgreSQL/Redis'ini açar (Docker gerekli)

# 2b. (Gün 18) Bildirim servisi: YENİ bir terminalde. Transfer olaylarını Kafka'dan okuyup log'a "Bildirim gönderildi" yazar
cd notification-service && mvn spring-boot:run

# 3. Önyüz: YENİ bir terminalde, repo kökünden
cd frontend
npm install
npm run dev                                 # http://localhost:3000, sahte backend (MSW)
VITE_USE_MOCKS=false npm run dev            # gerçek backend: /api → localhost:8080 (Vite proxy)
npm run test
```

Ortam değişkenleri (`.env.example`): `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `KAFKA_BOOTSTRAP_SERVERS` (Gün 18, varsayılan `localhost:9092`),
`MARKET_SYNC_ENABLED` (piyasa verisi toplama, varsayılan açık). Varsayılan profilde `DB_PASSWORD` zorunludur (şifrenin
kodda varsayılanı yok); `dev` profili yerel Docker şifresini kullanır.

**Sıfırdan kurulum testi (Gün 14):** yukarıdaki adımlar `scripts/kurulum-smoke.sh --evet` ile (yerel verileri siler; onaysız çalışmaz) uçtan uca denenir: `down -v` →
`up --wait` → uygulama (dev) → health `UP` → demo kullanıcıyla (`aras`) giriş → hesap listesi. CI'daki `kurulum` işi
her PR'da bunu çalıştırır; böylece "bende çalışıyordu" kurulum hataları (eksik migration, profil ayarı) merge'den önce
yakalanır. Dev profilinde Flyway `db/demo` klasörünü de yükler, `DevDataSeeder` demo kullanıcıların şifresini
`DEV_DEMO_PASSWORD`'tan BCrypt'leyip yazar.

---

## Test katmanları (Gün 16)

| Katman | Örnek | Ne kurulur | Ne kanıtlar |
|---|---|---|---|
| Birim (JUnit + Mockito) | `AuthServiceTest`, `JwtServiceTest` | hiçbir şey (Spring yok) | tek sınıfın mantığı, milisaniyeler |
| Web slice `@WebMvcTest` | `AccountControllerWebMvcTest` | MVC + gerçek `SecurityConfig`; servisler `@MockitoBean` | 400/201, JSON sözleşmesi (tutar string), 401 / 403 kuralları |
| JPA slice `@DataJpaTest` | `AccountPersistenceDataJpaIT` | JPA + Flyway, Testcontainers PostgreSQL; test sonunda rollback | `numeric` tutar gidiş-dönüşü, UNIQUE/FK kısıtları |
| Uçtan uca `@SpringBootTest` | `BankingEndToEndIT` | tüm uygulama, Testcontainers PostgreSQL + Redis, gerçek HTTP | kayıt → giriş → hesap → transfer (idempotent) → ekstre → IDOR 404 → çıkış; 6. hatalı girişte 423 |
| Eşzamanlılık | `ConcurrentTransferIT` | tüm uygulama, Testcontainers | 50 thread A↔B: bakiyeler kuruşu kuruşuna doğru, deadlock yok |

- `mvn test` (surefire): `*Test` sınıfları. `mvn verify` (failsafe): ek olarak `*IT` sınıfları; biri kırılırsa build kırılır.
- Testcontainers konteynerleri `@ServiceConnection` ile bağlanır; `DB_URL` vb. ortam değişkenleri IT'leri etkilemez.
- `*IT` sınıfları Docker ister. CI'da (GitHub Actions, ubuntu) Docker hazır.

## Idempotency ve transfer sınırı (Gün 17)

- `Idempotency-Key` Redis'te: `SET idem:<kullanıcı>:<anahtar> "PENDING|<istek özeti>" NX EX 60`. NX'i kazanan istek transferi yapar, değer `DONE|<özet>|<işlem id>` olur. Aynı anahtarla tekrar → ilk işlem döner (ikinci transfer yok); farklı gövde → 422; ilk istek sürerken gelen tekrar kısa süre bekler (çift tıklama), uzarsa 409 `IDEMPOTENCY_IN_PROGRESS`.
- İş hatası (yetersiz bakiye vb.) anahtarı tutmaz: para hareket etmedi, aynı anahtarla tekrar deneme kuralları yeniden değerlendirir.
- **İkinci savunma hattı:** `transactions.idempotency_key` UNIQUE. Idempotency Redis'e ulaşamazsa DB'ye düşer (aynı anahtarla eşzamanlı iki istekten ikincisinin commit'i UNIQUE'e takılıp geri alınır, kazananın sonucu döner). Not: oturum kontrolü (kara liste) ve OTP Redis'siz çalışmaz; Redis kesintisinde istekler zaten 503 alır, bu yol Redis yazımının tek tek başarısız olduğu durumlar için.
- `PENDING` 60 sn, `DONE` 24 saat (Gün 17 fix): süreç commit'ten sonra çökse de anahtar en geç bir dakikada serbest kalır; tekrar gelen istek önce DB'deki kayda bakar, ikinci transfer olmaz.
- Dakikalık sınır: kullanıcı başına 10 transfer denemesi (sabit pencere, `INCR rl:transfer:<kullanıcı>:<dakika>` + 60 sn `EXPIRE`). Aşılırsa 429 + `Retry-After` (pencerenin bitimine kalan saniye). Redis yoksa sınır uygulanmaz (fail-open).

## OTP onayı (Gün 17)

- TL karşılığı **10.000 TL'nin üstündeki** transfer `202 Accepted` + `status: PENDING_OTP` döner; para HENÜZ hareket etmez (kurallar ve günlük limit yine de hemen kontrol edilir). Döviz hesabında tutar TL'ye kur servisinden çevrilir; kur alınamazsa OTP istenir.
- 6 haneli kod `SecureRandom` ile üretilir, Redis'te **özeti** saklanır (`otp:<işlem>`, 3 dk). Gönderim SMS simülasyonu: `securebank.sms` logger'ı (gerçek sistemde kod asla log'a yazılmaz).
- `POST /api/transfers/{id}/confirm {"code":"123456"}`: doğru → 200 `COMPLETED` (kurallar yeniden kontrol, para hareketi ve koşullu `PENDING_OTP → COMPLETED` tek transaction'da). Yanlış → 422 `OTP_INVALID` + `remainingAttempts`. **3. hatalı deneme → 409 `TRANSFER_CANCELLED`**, işlem `CANCELLED`. Süre doldu → 410 `OTP_EXPIRED`. Kod biçimi hatalı → 400 (hak düşmez).
- Doğrulama Lua ile atomik: aynı kodla gelen iki istekten yalnızca biri geçer.
- `POST /api/transfers/{id}/otp`: yeni kod (en çok 3 gönderim, sonra 429 `OTP_RESEND_LIMIT`); hatalı deneme sayısı sıfırlanmaz.
- **İşlemin ömrü 10 dk** (Gün 17 fix): kodun 3 dk'sı değil, işlemin kendisi. Süresi geçen işlem onaylanamaz, yeni kod istenemez; iptal edilir (409, `cancelReason: EXPIRED`). Günlük limit tamamlanma gününe göre sayılır (V7 `completed_at`).
- Alıcı onay bekleyen/iptal edilen transferi hareketlerinde ve detayda görmez.
- Yalnızca gönderen onaylar (alıcı bile 404 alır). `GET /api/transfers/{id}` onay bekleyen işlemde `otpExpiresInSeconds` ve `otpRemainingAttempts` döner.

## SOAP kur servisi ve döviz transferi (Gün 17)

- **Contract-first:** sözleşme `backend/src/main/resources/xsd/exchange-rates.xsd`. Java sınıfları derlemede üretilir (`jaxb2-maven-plugin`, xjc → `target/generated-sources/jaxb`), WSDL de aynı XSD'den: `GET /ws/exchangeRates.wsdl`.
- Uç: `POST /ws`, gövde `<GetExchangeRateRequest><from>USD</from><to>TRY</to></GetExchangeRateRequest>` → kur (8 hane), tarih, kaynak. Kur yoksa ya da 5 günden eskiyse `<soap:Fault>` (Client). İstek XSD'ye göre doğrulanır (`PayloadValidatingInterceptor`); beklenmeyen hata genel metinli Server fault olur. Kaynak saatlik toplanan `fx_rates` tablosu; ters yön (TRY→USD) 1 ÷ kur.
- İstemci: `ExchangeRateClient` (`WebServiceTemplate` + JAXB), bağlantı 2 sn / okuma 5 sn zaman aşımı. Adres `FX_SOAP_URL`; boşsa uygulamanın kendi `/ws`'i.
- Önbellek: `FxRateService.rate` `@Cacheable("fxRates")`, Redis'te `fxRates::USD-TRY`, 5 dk. Hata önbelleğe yazılmaz.
- **Döviz transferi:** kendi hesaplarım arasında farklı para birimi (USD → TRY). Tutar gönderenin para biriminde; kur DB kilitlerinden önce alınır, karşı tutar alıcının kuruşuna AŞAĞI yuvarlanır (müşteriye kesirli kuruş ödenmez; HALF_EVEN gidiş-dönüşte arbitraj açıyordu). Kur 5 günden eskiyse kullanılmaz (503). İstek önizlemedeki kuru (`expectedFxRate`) taşıyabilir; işlem anındaki kur farklıysa 409 `FX_RATE_CHANGED` + `currentRate`. İşlem kaydında `credited_amount`, `credited_currency`, `fx_rate` (V5); alıcının ekstresinde gelen tutar karşı tutar. Başkasının farklı para birimli hesabına transfer 422 `CURRENCY_MISMATCH`; kur alınamazsa 503 `FX_RATE_UNAVAILABLE` (para hareket etmez).
- Önizleme: `GET /api/fx/quote?from=USD&to=TRY&amount=100.00` → kur + karşı tutar.

```bash
curl -s localhost:8080/ws/exchangeRates.wsdl | head
curl -s -H 'Content-Type: text/xml' localhost:8080/ws -d '<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:fx="http://securebank.com/ws/fx"><soapenv:Body><fx:GetExchangeRateRequest><fx:from>USD</fx:from><fx:to>TRY</fx:to></fx:GetExchangeRateRequest></soapenv:Body></soapenv:Envelope>'
```

## Devre kesici ve son bilinen kur (Gün 19)

Kur servisi çağrısı (`FxRateService` → SOAP) bir **Resilience4j devre kesicisinden** geçer (`FxCircuitBreakerConfig`):
son 10 çağrının en az 5'i yapıldıysa ve yarısı teknik hataysa (bağlantı, zaman aşımı) devre **OPEN** olur; 30 sn
boyunca servis hiç çağrılmaz. Sonra **HALF_OPEN**: 2 deneme çağrısı başarılıysa **CLOSED**, değilse yine OPEN.
"Bu çiftin kuru yok" (SOAP Fault) iş sonucudur, hata sayılmaz.

Fallback: Redis'teki **son başarılı kur** (`fx:last:USD-TRY`, en fazla 1 saatlik). Yanıtta `"stale": true`; fallback
önbelleğe yazılmaz (servis düzelince hemen taze kura dönülür). Kayıt yoksa (ya da 1 saatten eskiyse) önizleme de 503.
**Son bilinen kur yalnızca gösterim içindir:** onunla para çevrilmez, dövizli transfer 503 `FX_RATE_UNAVAILABLE` alır
(Gün 20; kur riski bankada kalmasın). Testler: `FxCircuitBreakerTest`.

## REST API (Gün 9)

Swagger UI: http://localhost:8080/swagger-ui.html · OpenAPI: `/v3/api-docs`

| Uç nokta | Başarı | İş hataları (ProblemDetail `code`) |
|---|---|---|
| `POST /api/accounts` `{currency}` | 201 + `Location` | 400 `VALIDATION_FAILED` |
| `GET /api/accounts` · `/summary` · `/{iban}` | 200 | 404 `ACCOUNT_NOT_FOUND` (başkasının hesabı da 404) |
| `GET /api/accounts/{iban}/transactions?from=&to=` | 200 | 400 `INVALID_DATE_RANGE` |
| `GET /api/accounts/{iban}/statement?from=&to=` | 200 | 400, 404 |
| `GET /api/accounts/{iban}/limits` · `/monthly-summary?month=` (Gün 12) | 200 | 404 |
| `GET /api/markets/fx` · `/stocks` (ui-refactors-2) | 200 | 401 |
| `POST /api/auth/register` · `/login` · `/refresh` · `/logout`, `GET /api/auth/me` (Gün 13, 15) | 201 / 200 / 204 | 400 `WEAK_PASSWORD`, 409 `USERNAME_TAKEN`, 401 `INVALID_CREDENTIALS` / `REFRESH_INVALID`, 423 `LOGIN_LOCKED`, 503 `AUTH_UNAVAILABLE` |
| `GET /api/admin/accounts?query=` (Gün 18, ADMIN) | 200 (en çok 20; terim 3 karakterden kısaysa `[]`; bakiye yok; arama denetimde) | 403 `FORBIDDEN` |
| `POST /api/admin/accounts/{iban}/freeze` · `/unfreeze` (Gün 15, ADMIN) + `{"reason": "…"}` (Gün 18, 5–200, kırpılmış) | 200 | 400 gerekçe, 403 `FORBIDDEN`, 404 |
| `POST /api/transfers` + `Idempotency-Key` | 201 + `Location` | 400 `VALIDATION_FAILED` / `IDEMPOTENCY_KEY_REQUIRED`, 404, 409 `INSUFFICIENT_BALANCE` / `IDEMPOTENCY_IN_PROGRESS`, 422 `SAME_ACCOUNT` / `CURRENCY_MISMATCH` / `IDEMPOTENCY_KEY_REUSED` / `DAILY_LIMIT_EXCEEDED`, 423 `ACCOUNT_NOT_ACTIVE`, 429 `TOO_MANY_REQUESTS` (+ `Retry-After`) |
| `GET /api/transfers/{id}` | 200 | 404 `TRANSFER_NOT_FOUND` |

- **DTO'lar record**, entity dışarı çıkmıyor. Tutarlar JSON'da **string** (`"125430.75"`), tarihler ISO-8601.
- **Hatalar** tek yerde (`ApiExceptionHandler`) RFC 9457 `application/problem+json`'a çevrilir; 5xx'te iç ayrıntı gövdeye yazılmaz.
- **Sözleşme testi:** `contract/examples/*.json` hem backend'de (gerçek yanıt aynı şekilde mi) hem önyüzde (zod şeması kabul ediyor mu) sınanır.

## Veritabanı (Gün 10)

- **Şema Flyway'de** (`backend/src/main/resources/db/migration`), Hibernate sadece doğrular (`ddl-auto: validate`). Bir kez main'e giren migration değiştirilmez.
- Tablolar: `users`, `accounts` (`iban` UNIQUE), `transactions` (`idempotency_key` UNIQUE, iki hesaba FK, `amount > 0`), `audit_logs`. Para `NUMERIC(19,2)`.
- **Hexagonal:** `core` paketi JPA'yı bilmiyor. Entity'ler ve Spring Data arayüzleri `persistence` paketinde; çekirdeğin `AccountRepository` / `TransactionRepository` / `UserRepository` portlarını adaptörler gerçekleştiriyor. Tüm `@ManyToOne`'lar `LAZY`.
- **Transfer tek transaction'da** (iki bakiye + işlem + idempotency anahtarı + audit). Kilit transaction'ı kapsar (commit kilit bırakılmadan önce).

## Transaction ve kilitleme (Gün 11)

- **Transfer tek `@Transactional`** (`TransferExecutor`): iki hesap satırı **hesap ID sırasıyla** `SELECT … FOR UPDATE` (PESSIMISTIC_WRITE) ile kilitlenir, kurallar kontrol edilir, bakiyeler + işlem + idempotency anahtarı + audit yazılır, commit'te kilitler bırakılır. ID sırası: A→B ve B→A aynı anda geldiğinde deadlock olmaz (`karsilikliEszamanliTransferlerdeDeadlockYok`).
- **`@Version`** (`accounts.version`): kilitsiz yazan yollarda "son yazan kazanır" kaybı yerine `409 CONCURRENT_MODIFICATION`.
- Okuma servisleri `@Transactional(readOnly = true)`.
- **Sayfalama:** `GET /api/accounts/{iban}/transactions?page=&size=&sort=` → `PageResponse` (size ≤ 100, sıralama alanları beyaz listede, ikincil sıralama `id`).

**N+1 (ölçüm: `NPlusOneTest`, Hibernate istatistikleri, 5 farklı karşı hesap):**

| | Sorgu sayısı | Neden |
|---|---|---|
| Önce (Gün 10, fetch'siz) | **7** = 1 işlemler + 1 hesabın kendisi + 5 karşı hesap | Her işlem alan nesnesine çevrilirken `fromAccount.getIban()` / `toAccount.getIban()` lazy proxy'yi ayrı SELECT ile yüklüyor; karşı hesap sayısıyla doğrusal artar |
| Sonra (`join fetch` / `@EntityGraph`) | **1** (+1 hesabın kimliği) | İşlemler ve iki hesabı tek sorguda; karşı hesap sayısından bağımsız |

**Önyüzde bakiye için optimistic update YOK.** Bakiye, sunucunun kilit altında hesapladığı bir sonuç; önyüz aynı anda gelen diğer işlemleri (maaş, otomatik ödeme, başka sekmedeki transfer), komisyonu ya da reddi bilemez. "Önce göster, sonra düzelt" para ekranında yanlış bir rakamı bir an da olsa doğru gibi gösterir ve kullanıcı ona göre karar verebilir (ikinci transfer). Bunun yerine: transfer bitince `invalidateQueries` ile sunucudan yeniden okunur; bakiye sorguları `staleTime: 0`.

## SQL: function, procedure, index (Gün 12)

- **`fn_daily_transfer_total(account_id, date)`** (Flyway V2, `LANGUAGE sql STABLE`): hesaptan o gün (Türkiye saati) giden `COMPLETED` toplam. Java'dan Spring Data **native query** ile. Transferde **günlük limit** buna göre, satır kilidi altında (`DailyLimitPolicy`; limitler `application.yml`: TRY 50.000, USD/EUR 5.000) → aşımda `422 DAILY_LIMIT_EXCEEDED`.
- **`sp_monthly_statement(account_id, month, INOUT …)`** (Flyway V3, PL/pgSQL): aylık gelen/giden/adet. Java'dan `CALL` ile (INOUT değerleri tek satır döner). `GET /api/accounts/{iban}/monthly-summary?month=YYYY-MM`.
- **Bileşik index `(from_account_id, created_at)`**: önce eşitlik sütunu, sonra aralık sütunu. Gün sınırı `created_at >= … AND created_at < …` (sütun üzerinde fonksiyon yok → index kullanılabilir).
- Ekstre toplamları da DB'de (`SUM … FILTER`), en yüksek 5 işlem `LIMIT`'li sorgu; ekstre yanıtı artık tüm işlem listesini taşımıyor.

`EXPLAIN` (CI'da `SqlRoutinesTest`, gerçek PostgreSQL 16; test tablosu küçük olduğu için `SET LOCAL enable_seqscan = off`: küçük tabloda sıralı tarama daha ucuzdur ve planlayıcı onu seçer, bu doğru bir karardır):

```
Aggregate  (cost=8.17..8.18 rows=1 width=32)
  ->  Index Scan using ix_transactions_daily_total on transactions t  (cost=0.14..8.16 rows=1 width=20)
        Index Cond: ((from_account_id = '…'::uuid)
                     AND (COALESCE(completed_at, created_at) >= '2026-12-09 21:00:00+00'::timestamp with time zone)
                     AND (COALESCE(completed_at, created_at) < '2026-12-10 21:00:00+00'::timestamp with time zone))
```

(Gün 19: CI log'undaki gerçek çıktı; V8 index'i ile.) Okuma: hesap eşitliği ve gün aralığı **index koşulu** (Index
Cond), yani sadece o hesabın o günkü satırları okunur. Aralık sütunu bir **ifade** (`COALESCE(completed_at, created_at)`,
V7: OTP'li transfer onaylandığı güne sayılır); index de aynı ifade üzerinde kurulu olduğu için kullanılabiliyor. **Filter
satırı yok:** index kısmi (`WHERE status = 'COMPLETED'`), tamamlanmamış satırlar index'te hiç bulunmuyor. İstanbul günü 10 Aralık = UTC 9 Aralık 21:00 → 10 Aralık 21:00. Index olmasaydı tüm tablo taranırdı (Seq Scan + Filter); milyonlarca işlemde her transferin limit kontrolü tüm tabloyu okurdu.

## Kimlik doğrulama (Gün 13)

- `POST /api/auth/register` (BCrypt + şifre politikası: 10–64 karakter ve en fazla 72 bayt, küçük/büyük harf, rakam, özel karakter, kullanıcı adını içermez), `POST /api/auth/login` (`AuthenticationManager` + kendi `UserDetailsService`'imiz), `GET /api/auth/me`, `POST /api/auth/logout`.
- **Geçici `permitAll()` kalktı:** açık olanlar sadece kayıt, giriş, `/actuator/health`, Swagger. Gerisi `Authorization: Bearer <token>` ister; yoksa `401` ProblemDetail.
- **Token (Gün 13):** Redis'te opak referans token. Gün 15'te JWT'ye geçti (aşağıda); önyüz sözleşmesi (`accessToken`, `expiresIn`, `user`) değişmedi.
- **Brute-force:** Redis `login:fail:<ad>`. Her deneme şifre kontrolünden (BCrypt) **önce** bir Lua betiğiyle atomik `INCR` (+ ilk denemede `EXPIRE 900`) yaparak hak ayırır; 5'i aşan deneme şifreye bakılmadan `423` + `Retry-After` alır. 5. hatada TTL 15 dk'ya yenilenir (kilit her zaman tam 15 dk). Başarıda sıfırlanır. Olmayan kullanıcı adı da kilitlenir. *Gün 13 fix:* ilk sürüm önce okuyup sonra artırıyordu (check-then-act); 20 paralel istek hepsi şifre deneyebiliyordu (`paralelDenemelerSinirAsamaz`).
- **Şifre 72 bayt:** BCrypt yalnızca ilk 72 baytı kullanır; 64 karakter sınırı Türkçe harflerle bunu aşabilir (`ş` = 2 bayt). `MAX_BYTES` kuralı backend ve önyüzde (`TextEncoder`); iki taraf `contract/examples/password-policy.json` tablosunu çalıştırır.
- **Sızıntı yok:** kullanıcı yok / şifre yanlış aynı yanıt (durum, kod, metin); `DaoAuthenticationProvider` kullanıcı yokken de sahte karşılaştırma yapar (zamanlama farkı yok).
- Her giriş denemesi `audit_logs`'ta (`LOGIN_SUCCESS` / `LOGIN_FAILURE` / `LOGIN_LOCKED` / `LOGIN_ERROR`, `REQUIRES_NEW`); şifre asla.
- **Altyapı hatası (Gün 14):** deneme hakkı ayrılırken Redis kapalıysa ya da şifre kontrolünde DB'ye ulaşılamazsa "şifre hatalı" sayılmaz: `503 AUTH_UNAVAILABLE`, ayrılan hak geri verilir; bu daldaki audit yazılamasa bile yanıt 503 kalır. Sınır: başarılı giriş adımlarının (sayaç sıfırlama, `LOGIN_SUCCESS` audit'i, token üretimi) ortasında başlayan bir kesinti 500 dönebilir; kaydı olmayan başarılı giriş bankada istenmediği için bilinçli olarak yutulmuyor.
- Dev: `aras` (CUSTOMER) ve `admin` (ADMIN) kullanıcıları, şifre `securebank.dev.demo-password` (varsayılan `Demo.Sifre.2026`).

### JWT oturumu (Gün 15)

| | Access token | Refresh token |
|---|---|---|
| Biçim | JWT (HS256): `sub`=kullanıcı, `roles`, `jti`, `iss`, `exp` | Opak, 32 rastgele bayt |
| Ömür | 15 dk | 7 gün |
| Nerede | Yanıt gövdesinde → önyüzde **bellekte** | `sb_refresh` cookie: `HttpOnly; SameSite=Strict; Path=/api/auth; Secure` |
| Doğrulama | İmza + `exp` + `iss` yerelde; `jti` ya da oturum (`sid`) kara listede mi (Redis) | Redis'te SHA-256 özeti; **tek kullanımlık** (Lua: oku + kalan ömür + sil, rotasyon); oturumu (`sid`) iptal edilmişse reddedilir |
| Çıkış | `jti` kalan ömrü kadar, `sid` refresh ömrü (7 gün) kadar kara listeye | Redis'ten silinir, cookie temizlenir; aynı `sid`'in başka refresh token'ı da artık 401 |

- **`JwtAuthenticationFilter extends OncePerRequestFilter`:** geçersiz/süresi dolmuş/kara listedeki token'da hiçbir şey yapmaz ve zinciri bozmadan devam eder; korumalı uçta `ExceptionTranslationFilter` 401 ProblemDetail döner, açık uçlar (login, refresh) çalışır. Algoritma sabit HS256: başlıktaki `alg`'a güvenilmez (`alg: none` testi var).
- **`POST /api/auth/refresh`:** cookie + `X-SecureBank-Refresh` başlığı. Yeni access token ve yeni refresh cookie'si; eski refresh artık geçersiz (çalınan token'ın tekrar kullanımı da reddedilir). Geçersizse `401 REFRESH_INVALID` ve cookie silinir.
- **CSRF:** refresh cookie'si (a) `SameSite=Strict` ile başka siteden gelen istekte gönderilmez, (b) `Path=/api/auth` ile para hareketi yapan uçlara hiç gitmez, (c) özel başlık şartı: HTML formu ekleyemez, başka origin'den `fetch` CORS ön kontrolüne takılır.
- **Roller:** CUSTOMER / ADMIN. `POST /api/admin/accounts/{iban}/freeze` ve `/unfreeze`: `@PreAuthorize("hasRole('ADMIN')")` + URL kuralı (`/api/admin/**`); müşteri `403`. Kayıt her zaman CUSTOMER verir.
- **IDOR:** transfer, hesap, hareket, limit, ekstre: sadece kendi hesabın. Başkasının hesabı **404** (403 değil, bilinçli): 403 "böyle bir hesap var ama senin değil" demek olur ve IBAN taramasına izin verir (OWASP önerisi). Testler: `baskasininHesabindanGonderilemez404`, `baskaKullanicininHesabiGorulmez`.
- **CORS:** `securebank.auth.allowed-origins` (dev: `http://localhost:3000`), `allowCredentials` (cookie için; bu yüzden `*` kullanılamaz). Vite proxy'siyle (aynı origin) CORS'a gerek kalmaz.
- **Anahtar:** `JWT_SECRET` ortam değişkeni, en az 32 bayt; yoksa uygulama açılmaz. Sadece `dev` profilinde yerel bir varsayılan var.
- **Kesintide davranış (Gün 15 fix):** refresh token tüketildikten sonra DB/Redis hatası olursa token geri konur (kalan ömrüyle) ve yanıt `503`: geçerli oturum bir kesinti yüzünden yanmaz. Çıkışta iki iptal (oturum/kara liste, refresh) birbirinden bağımsız denenir; biri başarısızsa `503` ve önyüz "çıkış tamamlanamadı" der. Cookie **sadece refresh iptal edildiyse** silinir: edilemediyse tarayıcıda kalır ki tekrar deneme onu gerçekten iptal etsin. Çıkış JWT filtresinden muaf (token'ı controller çözer): Redis kapalıyken bile istek controller'a ulaşır. Kara liste ya da kullanıcı okunamıyorsa (Redis/DB) diğer istekler `503` ile reddedilir: çıkış yapılmış bir token'a güvenilmez.
- **Oturum kimliği `sid` (Gün 15 fix-2):** girişte üretilir, JWT'de ve refresh token'da taşınır, rotasyonda korunur. Aynı tarayıcının sekmeleri aynı cookie'yi, dolayısıyla aynı `sid`'i paylaşır. Çıkış `sid`'i iptal eder: **bütün sekmelerin** access token'ları anında geçersiz (önceden yalnızca çıkışı yapan sekmeninki). Filtre `jti` ve `sid`'i tek Redis çağrısıyla (`EXISTS k1 k2`) kontrol eder. **Gün 15 fix-3:** `sid` iptali refresh token ömrü kadar yaşar ve refresh de ona bakar: çıkış yalnızca cookie'deki token'ı siler; çalınıp önce kullanılmış ya da çıkışla yarışan bir refresh'in yazdığı token aynı `sid`'le kalırsa yine reddedilir.

## Piyasa verisi (ui-refactors-2, JOB-107)

Hesaplarım ekranının altında döviz kurları (USD/TRY, EUR/TRY, USD/EUR, CNY/TRY, CNY/EUR) ve BIST 100 tablosu var.

- **Toplama:** `MarketDataCollector`, her saatin 5. dakikasında (İstanbul saati) ve uygulama açılırken bir kez çalışır.
  - Kurlar: [Frankfurter](https://frankfurter.dev) (ECB referans kurları). Tek istekte son 30 gün çekilir, çapraz kurlar `BigDecimal` ile hesaplanır. ECB günde bir yayınlar, bu yüzden grafik günlük noktalardan oluşur.
  - Hisseler: Yahoo Finance chart API (`THYAO.IS`). Anahtarsız ama resmi değil. Bir sembolün hatası diğerlerini durdurmaz.
- **Saklama:** `V4__market_data.sql` (`fx_rates`, `stock_quotes`, `stock_daily_closes`, `market_sync_status`). Yazmalar upsert: aynı veriyi tekrar toplamak satır çoğaltmaz.
- **Okuma:** `GET /api/markets/fx` ve `/api/markets/stocks` sadece DB'den okur. Kaynak çökse de son veri görünür; son başarılı toplama 3 saatten eskiyse ekranda uyarı çıkar.
- **BIST 100 listesi:** `stock_symbols` tablosunda (2026 4. çeyrek). Endeks üç ayda bir değişir; güncelleme yeni bir migration ile yapılır.
- **Ayarlar:** `securebank.market.*` (`application.yml`). Kapatmak için `MARKET_SYNC_ENABLED=false`. Testlerde kapalı (`src/test/resources/config/application.yml`), testler internete çıkmaz.

## 🌿 Branch akışı

Detaylar için: [CONTRIBUTING.md](CONTRIBUTING.md)

```
main ──●────────●────────●────────●──▶  (korumalı, sadece PR ile)
        \      / \      / \      /
         gun-01   gun-02   gun-03   ...
```

1. `./scripts/yeni-gun.sh 1` → `main`'den günün branch'ini açar
2. Gün boyunca commit'le: backend 14:00–16:00 (`JOB-23 feat: ...`), önyüz 19:30–21:30 (`JOB-85 feat(fe): ...`)
3. 21:30'da push et ve PR aç
4. **23:00** mentor ajanı inceler → Jira yorumu + e-posta
5. Ertesi sabah geri bildirimleri düzelt → push
6. CI yeşil + "merge'e hazır" → **Squash and merge**

### Günlük branch'ler

| Gün | Tarih | Jira | Branch | Konu |
|---|---|---|---|---|
| 01 | 2 Ara | JOB-2 | `gun-01/JOB-2-java17-oop` | Java 17'ye giriş ve OOP |
| 02 | 3 Ara | JOB-3 | `gun-02/JOB-3-modern-java` | Modern Java ve nesne sözleşmeleri |
| 03 | 4 Ara | JOB-4 | `gun-03/JOB-4-collections-generics` | Collections ve Generics |
| 04 | 5 Ara | JOB-5 | `gun-04/JOB-5-exceptions-streams` | Exception'lar ve fonksiyonel Java |
| 05 | 6 Ara | JOB-6 | `gun-05/JOB-6-concurrency` | Concurrency ve JVM ⭐ |
| 06 | 7 Ara | JOB-7 | `gun-06/JOB-7-unit-test` | Unit test: mock, spy, stub ⭐ |
| 07 | 8 Ara | JOB-8 | `gun-07/JOB-8-hafta1-review` | 🎯 Değerlendirme #1 + refactor |
| 08 | 9 Ara | JOB-9 | `gun-08/JOB-9-spring-boot-docker` | Spring Core ve Docker |
| 09 | 10 Ara | JOB-10 | `gun-09/JOB-10-rest-api` | REST API |
| 10 | 11 Ara | JOB-11 | `gun-10/JOB-11-jpa-entities` | JPA/Hibernate (1) |
| 11 | 12 Ara | JOB-12 | `gun-11/JOB-12-transaction-locking` | JPA (2): transaction ve locking ⭐ |
| 12 | 13 Ara | JOB-13 | `gun-12/JOB-13-sql-procedure` | SQL, function/procedure, Redis |
| 13 | 14 Ara | JOB-14 | `gun-13/JOB-14-auth-login` | Spring Security (1): filter chain ⭐ |
| 14 | 15 Ara | JOB-15 | `gun-14/JOB-15-hafta2-review` | 🎯 Değerlendirme #2 + refactor |
| 15 | 16 Ara | JOB-16 | `gun-15/JOB-16-jwt-filter` | JWT authentication filter ⭐ |
| 16 | 17 Ara | JOB-17 | `gun-16/JOB-17-spring-test` | Spring test katmanları |
| 17 | 18 Ara | JOB-18 | `gun-17/JOB-18-soap-idempotency` | SOAP ve Redis ileri kullanım |
| 18 | 19 Ara | JOB-19 | `gun-18/JOB-19-kafka-notification` | Mikroservis mimarisi (1) ⭐ |
| 19 | 20 Ara | JOB-20 | `gun-19/JOB-20-gateway-cicd` | Mikroservis (2) ve CI/CD |
| 20 | 21 Ara | JOB-21 | `gun-20/JOB-21-final-review` | 🎯 Final: README, demo, refactor |

Her günün kabul kriterleri: [docs/gunluk-hedefler.md](docs/gunluk-hedefler.md)

---

### Koruma kontrolleri

`main` için önerilen GitHub branch koruması (Settings → Branches): PR zorunlu, `hygiene`, `build`, `kurulum`, `frontend` ve `guard` geçmeden ve branch `main`'in son halini içermeden merge yok, force push ve silme kapalı. `guard` (`scripts/guard.sh`) ayrıca çalışmış Flyway migration'larının değişmesini ve `.github/korunan-dosyalar.txt`'teki dosyaların silinmesini engeller. Yerelde: `scripts/guard.sh origin/main`.

## 🤖 Mentor ajanı (her gece 23:00)

Her gece **23:00'te** Claude'da zamanlanmış bir mentor görevi çalışır ve:

- O günün branch'ini (`gun-<GG>/...`) GitHub'dan çeker, `main` ile farkını inceler
- `docs/gunluk-hedefler.md`'deki o günün **backend ve önyüz kabul kriterlerini** tek tek ✅/🟡/❌ olarak değerlendirir
- Para/tutarlılık, güvenlik, bug, test ve Java/Spring/React sorunlarını **dosya:satır** referansıyla listeler
- Koda özel **3 mülakat sorusu** sorar
- 10 üzerinden puan ve "merge'e hazır / düzeltme gerekli" kararı verir
- Sonucu **Jira'da o günün Task'ına yorum** olarak yazar ve **e-posta + bildirim** olarak gönderir

Ertesi sabah 09:00'da ilk iş incelemeyi oku; "düzeltme gerekli" ise düzeltmeleri aynı branch'e
push'la, ardından PR'ı **Squash and merge** yap.

İnceleme kuralları: [CLAUDE.md](CLAUDE.md)

> **Opsiyonel:** Repoya `ANTHROPIC_API_KEY` (API kredisi) veya `CLAUDE_CODE_OAUTH_TOKEN`
> (Pro/Max aboneliği, `claude setup-token`) secret'ı eklenirse, PR'larda GitHub üzerinde
> satır yorumlu ek bir inceleme ve `@claude` ile soru sorma da devreye girer. Secret yoksa bu adımlar atlanır.

## Tasarım kararları

Mülakatta en çok sorulanlar; ayrıntı ilgili bölümlerde.

1. **Pessimistic lock, hesap id sırasıyla** (Gün 11). Transferde iki hesap `SELECT … FOR UPDATE` ile kilitlenir. Sıra,
   çağıranın verdiği sıra değil, hesabın UUID id'sidir: A→B ve B→A aynı anda gelse de ikisi önce aynı satırı ister,
   döngüsel bekleme (deadlock) olmaz. Optimistic (`@Version`) ise eşzamanlı yazmada kullanıcıya 409 döndürürdü; banka
   transferinde beklemek tekrar denemekten iyidir. Kilit metodu `MANDATORY` propagation: transaction dışında çağrılırsa hata.
2. **Bakiye önbelleğe alınmaz.** Doğruluk kaynağı DB satırı ve kilit; önbellekteki bakiye iki örnek arasında tutarsız
   olabilir. Önbellek sadece değişmez/yavaş değişen veride: kur (5 dk, Redis).
3. **Olay commit'ten sonra** (Gün 18). `TransferCompleted` transaction içinde yayınlanır, Kafka'ya `AFTER_COMMIT`
   dinleyicisi ayrı bir havuzdan gönderir: rollback olan transferin olayı gitmez, Kafka yavaşken DB bağlantısı tutulmaz.
   Kafka'nın kendisi düşükken olay kaybolabilir; çözümü transactional outbox (bilinen sınır).
4. **Token bellekte, refresh HttpOnly cookie'de** (Gün 15). XSS'te `localStorage`'daki token çalınırdı; bellekteki token
   sayfa kapanınca gider, refresh cookie'yi JS okuyamaz (`HttpOnly`, `SameSite=Strict`, yalnız `/api/auth`). Tema tercihi
   `localStorage`'da: sır değil.
5. **JWT hem gateway'de hem bank-service'te** (Gün 19). Gateway çöp token'ı içeri almaz ve hız sınırı anahtarını imzalı
   `sub`'dan üretir; kara liste, aktif kullanıcı ve rol bank-service'in verisiyle orada kontrol edilir. Gateway atlatılsa da
   servis korunur. Gateway'in Redis hız sınırı Redis erişilemezse isteği geçirir (fail-open); bank-service'in kendi
   sınırı (dakikada 10) yedektir. Giriş kilidi ise bilinçli olarak fail-closed (Gün 14).
6. **Eski kurla para çevrilmez** (Gün 19–20). Devre kesici açıkken önizleme son bilinen kuru `stale` olarak gösterir,
   dövizli transfer 503 alır: kur riski bankada kalmasın.
7. **CSP ile tema** (Gün 20). `script-src 'self'`: satır içi betik yok; MUI'nin tema yanıp sönmesini önleyen betiği de
   bu yüzden yok. Güvenlik başlığı bir görsel kusurdan önemli.

### Para: `BigDecimal`, ve her zaman `String` ile oluşturulur (Gün 1)
`double` ikili kayan noktadır, 0.1'i tam tutamaz; bu yüzden tutarlar `BigDecimal`'dır ve **`new BigDecimal("0.1")`** ile
oluşturulur, çünkü `new BigDecimal(0.1)` double'ın hatalı ikili yaklaşığını (`0.1000000000000000055511151231257827…`) aynen taşır.
Karşılaştırmada `equals` değil `compareTo` kullanılır (`2.0` ile `2.00` `equals`'a göre farklıdır). Ayrıntı: [`docs/gunler/gun-01-backend.md`](docs/gunler/gun-01-backend.md).

## Concurrency deneyi (Gün 5)

Kod: [`backend/.../concurrency/`](backend/src/main/java/com/securebank/core/concurrency) · Ayrıntı: [`docs/gunler/gun-05.md`](docs/gunler/gun-05.md)

```bash
cd backend && mvn -q compile
java -Dstdout.encoding=UTF-8 -cp target/classes com.securebank.core.concurrency.ConcurrencyExperiment
```

Örnek çıktı (2 çekirdekli makine; 1a her çalıştırmada farklı çıkar):
```
1a) Kilitsiz  : beklenen 0.00 TRY, gerçek 28350.00 TRY
1b) Kilitli   : beklenen 0.00 TRY, gerçek 0.00 TRY
2)  from→to sırasıyla kilit, A→B + B→A:
    "transfer-A→B" WAITING bekliyor: ReentrantLock$NonfairSync@16b4a017 · sahibi: "transfer-B→A"
    "transfer-B→A" WAITING bekliyor: ReentrantLock$NonfairSync@424c0bc4 · sahibi: "transfer-A→B"
3)  IBAN sırasıyla kilit, 2×10.000 ters yönlü transfer bitti mi? true
```

| Adım | Ne oldu | Neden |
|---|---|---|
| 1a. Kilitsiz | 100 thread × 1.000 kez 1 TL çekildi, bakiye 0 olmalıyken **28.350 TL kaldı** | `withdraw` "oku → kontrol et → yaz" üç adım. İki thread aynı eski bakiyeyi okuyup üstüne yazınca bir çekim kayboluyor (*lost update*). Banka bu parayı müşteriye verdi ama bakiyeden düşmedi. |
| 1b. `ReentrantLock` | Bakiye tam 0 | Hesap başına kilit (`AccountLocks`) üç adımı atomik yapar. Kilit bırakma → alma ayrıca *happens-before* kurar: bir thread'in yazdığı bakiyeyi sonraki görür. |
| 2. Deadlock | İki thread sonsuza kadar bekliyor | Kilitler "önce gönderen, sonra alıcı" sırasıyla. A→B: A'yı tuttu, B'yi bekliyor. B→A: B'yi tuttu, A'yı bekliyor. Döngüsel bekleme. `ThreadMXBean.findDeadlockedThreads()` (jstack'in "Found one Java-level deadlock" bölümünün aynısı) ikisini de buluyor. |
| 3. Sıralı kilit | 20.000 ters yönlü transfer bitti | Kilitler her zaman **küçük IBAN önce** alınır (`AccountLocks.withBothLocks`). A→B de B→A da önce A'yı ister; döngü oluşamaz. |

**jstack ile görmek:** Deney 2. adımda beklerken başka terminalde `jps` ile PID'i bul, `jstack <PID>` çalıştır. Çıktının sonunda
`Found one Java-level deadlock:` ve her thread için `waiting for ownable synchronizer ... which is held by "transfer-B→A"` görünür.

**Bu kilitler neden Gün 10'da yetmeyecek?** `ReentrantLock` sadece **bu JVM** içinde çalışır. Uygulama 2 instance'a ölçeklenince
ya da hesap her istekte veritabanından yeni nesne olarak gelince kilit hiçbir şeyi korumaz. Orada kilidin yeri veritabanı:
`SELECT ... FOR UPDATE` (pessimistic) veya `@Version` (optimistic). Sıralı kilit kuralı ise aynen geçerli: `FOR UPDATE` da IBAN sırasıyla alınmalı.

## Test: mock, stub, spy (Gün 6)

```bash
cd backend && mvn verify          # JUnit + Mockito; JaCoCo raporu target/site/jacoco/index.html, servis paketi %70 altıysa build kırılır
cd frontend && npm run test:coverage   # Vitest + RTL + MSW; coverage/index.html, bileşenler %60 altıysa komut kırılır
```

| Kavram | Backend (JUnit 5 + Mockito) | Önyüz (Vitest + RTL + MSW) | Bu projede örnek |
|---|---|---|---|
| Test çerçevesi | `@Test`, `@Nested`, `@BeforeEach` | `it`, `describe`, `beforeEach` | |
| **Mock** (sahte nesne, çağrılar doğrulanır) | `@Mock AccountRepository` + `verify(repo, times(2)).save(any())` | `vi.fn()` + `expect(fn).toHaveBeenCalledTimes(1)` | `AccountTransferServiceTest` · "çift tıklamada create TEK kez çağrılır" |
| **Stub** (bu çağrıya şu yanıtı ver) | `when(repo.findById(iban)).thenReturn(Optional.of(acc))` | `server.use(http.get('*/api/accounts', () => HttpResponse.json([])))` | `stubBothAccounts()` · `AccountsPage.test.tsx` (yükleniyor/boş/hata) |
| **Spy** (gerçek nesne, çağrılar kaydedilir) | `@Spy AuditService` + `verify(audit).record(...)` | `vi.spyOn(crypto, 'randomUUID')` | audit kaydı gerçekten yazılıyor · aynı içerikle tekrar denemede yeni anahtar üretilmiyor |
| Argüman yakalama | `ArgumentCaptor<Transaction>` + `captor.getValue()` | `fn.mock.calls[0]`, `expect.objectContaining(...)` | kaydedilen `Transaction` · `create(request, key)` argümanları |
| Hiç çağrılmadı | `verifyNoInteractions(repo)` / `verify(repo, never())` | `expect(fn).not.toHaveBeenCalled()` | geçersiz tutarda depoya gidilmiyor |
| Çağrı sırası | `InOrder` | `fn.mock.invocationCallOrder` | önce hesaplar, sonra işlem, en son audit |
| Parametreli test | `@ParameterizedTest` + `@ValueSource` | `it.each([...])` | geçersiz tutarlar · form doğrulama senaryoları |
| Exception / hata | `assertThrows(InsufficientBalanceException.class, ...)` | `await expect(p).rejects.toMatchObject({ status: 401 })` | yetersiz bakiye, bloke, olmayan hesap · refresh başarısız |
| Temizlik | `MockitoExtension` her testte yeni mock'lar | `server.resetHandlers()`, `vi.restoreAllMocks()` | `test/setup.ts` |
| Kullanılmayan kurulum | strict stubs: `UnnecessaryStubbingException` | MSW `onUnhandledFrame: 'error'` (handler'sız istek testi kırar) | |
| Coverage | JaCoCo `check` (%70, servis paketi) | `@vitest/coverage-v8` `thresholds` (%60, bileşenler) | |

**Ne zaman mock, ne zaman gerçek?** Depolar ve dış servisler mock'lanır (test onların durumuna bağlı olmasın). Değer
nesneleri (`Money`, `Account`) asla mock'lanmaz: gerçek davranışları test edilen kuralın parçası. Önyüzde de ağ katmanı
MSW ile stub'lanır, ama `FetchHttpClient`, zod şemaları ve interceptor'lar gerçek çalışır: sözleşme uçtan uca sınanır.

## 1. Hafta: Neler yapıldı (Gün 1–7)

| Gün | Backend (Java 21) | Önyüz (React 19 + TS) | PR'lar · son denetim |
|---|---|---|---|
| 1 | `Money` (BigDecimal, para birimine göre ölçek), `Account`, `User`, `IbanMask` | İskelet: Vite, MUI + Tailwind, ServiceContainer (DI), TanStack Query | #16, #17 · ✅ 9/10 |
| 2 | Record, sealed `TransferResult`, switch pattern matching (Java 21) | zod sözleşmeleri, MSW sahte backend, idempotency, fail-closed API modu | #18, #19 · ✅ 9/10 |
| 3 | `Repository<T, ID>`, generics + PECS, Comparator | Hesaplarım, hesap seçici, IBAN kopyalama | #20 · ✅ 9/10 |
| 4 | `BankingException` hiyerarşisi, Stream ile ekstre (`partitioningBy`) | Hesap detayı, MUI X DataGrid, URL'de tarih filtresi, 404 | #21, #23 · ✅ 9,5/10 |
| 5 | 100 thread deneyi, `ReentrantLock`, deadlock + sıralı kilit | Transfer formu (RHF + zod), onay, çift gönderim koruması, idempotency key | #22, #25 · ✅ 9/10 |
| 6 | Mockito (mock/stub/spy/captor), JaCoCo %70 | Vitest + MSW `server.use`, `vi.fn`, `vi.spyOn`, coverage %60, 401 → refresh uçtan uca | #24, #26 · ✅ 9/10 |
| 7 | Refactor: `TransferValidator`, `Account.requireActive` | Ortak bileşenler, `shared/` klasör yapısı, klavye ile transfer testi, belirsiz sonuçta anahtarın korunması | #29, #30 · ✅ 9/10 |

**Sayılar:** backend 76 test (+ CI'da 13 Mockito testi; servis paketi coverage ≥ %70), önyüz 160 test (bileşen
coverage ~%91). Her günün ayrıntısı ve denetim sonuçları: [`docs/gunler/`](docs/gunler/), genel özet:
[`docs/gunler/eksik-gunler-ozet.md`](docs/gunler/eksik-gunler-ozet.md).

**Bu haftanın 5 önemli dersi** (denetimlerde yakalananlar):
1. Ekstre toplamları sadece `COMPLETED` işlemlerden hesaplanır; FAILED bir transfer "Giden"e girmemeli (Gün 4).
2. Idempotency key içeriğe değil **sonuca** bağlıdır: belirsiz sonuçta (timeout, 5xx) anahtar korunur (Gün 5).
3. Alıcı, gönderenden para çekilmeden ÖNCE kontrol edilir; yoksa para "havada kalır" (Gün 6).
4. String sayılar alfabetik sıralanır: sayısal sıralama için BigInt karşılaştırma (UI refactor).
5. Elle dikkat yerine makine kontrolü: conflict işareti ve üretilen dosyalar için CI `hygiene` işi (Gün 6).

## 2. Hafta: Neler yapıldı (Gün 8–14)

| Gün | Backend (Spring Boot 4) | Önyüz | PR'lar · son denetim |
|---|---|---|---|
| 8 | Spring Boot 4.0.9, Docker (PostgreSQL 16 + Redis 7), `CoreConfig` ile çekirdek bean'ler | Hesap açma modalı, `MutationErrorNotifier`, alan hatası eşleme | #32 · ✅ 8,5/10 |
| 9 | REST controller'lar, `ProblemDetail` + `code`, idempotency, sözleşme testleri | zod ↔ `contract/examples` iki taraflı test | #33 · ✅ 9/10 |
| 10 | Flyway + JPA, port/adapter, kalıcı idempotency (SHA-256 gövde özeti) | Hata sayfaları (403/404/503), error boundary, çevrimdışı bandı | #34 · ✅ 9/10 |
| 11 | `@Transactional` ayrı bean, ID sıralı `PESSIMISTIC_WRITE`, `@Version`, N+1 (7 → 2 sorgu) | Sunucu tarafı DataGrid, 409 → tekrar dene | #35 · ✅ 9/10 |
| 12 | `fn_daily_transfer_total`, `sp_monthly_statement`, bileşik index (EXPLAIN), kilit altında limit | Kalan limit çubuğu, aylık özet | #36, #38 · ✅ 9/10 |
| 13 | Kayıt/giriş, BCrypt, Redis brute-force (Lua ile atomik), audit (`REQUIRES_NEW`) | Login/Register, canlı şifre kuralları, kilit geri sayımı | #37, #39 · ✅ 9/10 |
| — | Saatlik kur + BIST 100 toplayıcı, `/api/markets/*` (ui-refactors-2) | Kur slider'ı, grafik, BIST 100 tablosu | #40, #41 |
| 14 | Refactor (`BankCalendar`, `Amounts`), giriş altyapı hatası → 503, sıfırdan kurulum testi | Uçtan uca senaryo, a11y | bu hafta |

**Bu haftanın 5 önemli dersi** (denetimlerde yakalananlar):
1. **Check-then-act** her yerde: günlük limit kilit altında kontrol edilir (Gün 12); brute-force hakkı BCrypt'ten
   ÖNCE atomik ayrılır, yoksa 20 paralel istek 20 şifre dener (Gün 13).
2. `@Transactional` proxy ile çalışır: aynı sınıftan çağrı transaction açmaz, bu yüzden `TransferExecutor` ayrı bean (Gün 11).
3. Sayfalamada N+1 sessizce gelir: sorgu sayısını test eden bir test (`NPlusOneTest`) olmadan fark edilmez (Gün 11–12).
4. 64 karakter ≠ 72 bayt: BCrypt sınırı baytla; Türkçe harfler UTF-8'de 2 bayt (Gün 13).
5. Saat dilimi: "bugün" ve "bu ay" Türkiye saatine göre, `Clock` üzerinden (testte sabitlenir) (Gün 12, 14).

## Önyüz

```bash
cd frontend
npm install          # package.json değiştiyse (git pull sonrası) tekrar
npm run dev          # http://localhost:3000, MSW sahte backend ile (API_MODE=msw, sadece geliştirmede)
npm run test         # Vitest (izleme modu); tek sefer: npx vitest run
npm run test:coverage
npm run lint && npm run typecheck
npm run build        # üretim: API_MODE=http; msw/mock modları üretimde reddedilir (fail-closed)
```

**Final cilası (Gün 20):** açık/koyu tema (MUI `colorSchemes`, `<html class="dark">`; Tailwind renkleri aynı CSS
değişkenlerinden geldiği için birlikte döner; tercih `localStorage`'da). Açılışta kısa bir açık tema anı olabilir: MUI'nin
bunu önleyen satır içi betiği CSP'deki `script-src 'self'` ile çalışmaz, satır içi betiğe izin vermek yerine kabul
edildi. Mobil (375 px): hesap detayı başlığı alt alta, maskeli IBAN tek satır ve sığmazsa ORTADAKİ yıldızlar kısalır
(son 4 hane hep görünür). Playwright: `smoke` (akış), `responsive` (375 px'te taşma yok), `demo` (kilit → transfer →
dekont → OTP), `screenshots` (README görselleri, yalnız `SCREENSHOTS=1`).

**Docker (Gün 19):** `frontend/Dockerfile` çok aşamalı (Node 22 ile `npm ci` + `npm run build` → root olmayan
`nginx-unprivileged`). `nginx/default.conf.template`: SPA fallback (`try_files … /index.html`), `/api/` → `api-gateway`
(aynı origin: CORS yok, refresh cookie aynı sitede), `/assets/` bir yıl `immutable` (dosya adında içerik hash'i),
`index.html` ve `config.js` önbelleğe alınmaz. Güvenlik başlıkları (`nginx/security-headers.conf`, her location include
eder çünkü nginx'te alt bloktaki `add_header` üsttekileri miras almaz): CSP (`script-src 'self'`, inline script yok;
`style-src` için `'unsafe-inline'` MUI/emotion gereği), `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`.
`config.js` konteyner açılırken ortam değişkenlerinden üretilir (aynı imaj her ortamda). `docker compose up --build` →
`http://localhost`.

**Dekont ve yönetici ekranı (Gün 18):** `/transfer/:id/receipt` işlem no, tarih, maskeli IBAN'lar, tutar ve durumla;
"Yazdır" `window.print()` + print CSS (üst bar, menü ve düğmeler basılmaz; MUI bileşenlerinde `displayPrint`, çünkü
katmansız emotion stili Tailwind'in `print:hidden`'ını ezebiliyor). `/admin` (yalnızca ADMIN): IBAN ya da kullanıcı
adıyla arama (`GET /api/admin/accounts?query=`, 300 ms debounce, 3 karakterden kısa terimde istek yok), sonuç tablosu
(maskeli IBAN, bakiye yok), onay penceresi + zorunlu gerekçeyle dondurma/açma. Dondurulan hesap müşteri tarafında
"Bloke" görünür ve transferde seçilemez.

**Klasör yapısı (feature-based, Gün 7):**
```
src/
  domain/          zod şemaları = API sözleşmesi (Money, Account, Transfer, Statement…), saf yardımcılar (decimal)
  services/        ServiceContainer (DI), HttpClient + interceptor'lar (auth, refresh), servis arayüzleri
                   ve Http / InMemory uygulamaları
  mocks/           MSW handler'ları ve seed verisi (sadece geliştirme ve test; prod bundle'ına girmez)
  features/
    accounts/      hesap seçici, para birimi ikonu, hesap sorguları
    statement/     ekstre: DataGrid, toplamlar, URL'de tarih filtresi
    transfer/      form şeması, onay dialog'u, idempotency key yaşam döngüsü, dekont özeti
  shared/
    ui/            MoneyText, IbanText, StatusChip, PageHeader, ErrorState, EmptyState, ResourceNotFound…
    lib/           format (maskIban), queryClient, clearClientSession, useCopyIban, status etiketleri
    system/        oturum izleyici, bildirim merkezi, erişilebilirlik banner'ı
  layouts/         AppLayout (menü, kullanıcı menüsü), navItems
  pages/           route seviyesindeki ekranlar (ince: veri + düzen, mantık features/'ta)
```
Kural: `pages` → `features` → `shared` / `domain` / `services` yönünde import edilir; `shared` hiçbir feature'ı bilmez.

**Ekranlar:**

| Yol | Ekran | Durum |
|---|---|---|
| `/login`, `/register` | Giriş / kayıt | İskelet (Gün 13) |
| `/accounts` | Hesaplarım: hesap seçici, bakiye, para birimi toplamları | ✅ |
| `/accounts/:iban` | Hesap detayı: ekstre (DataGrid), tarih filtresi, gelen/giden, en yüksek 5 | ✅ |
| `/transfer` | Para transferi: form, onay, çift gönderim koruması | ✅ |
| `/transfer/:id/receipt` | Dekont | ✅ |
| `/transfer/:id/otp` | OTP onayı | Bilgi ekranı (Gün 17) |
| `/admin` | Yönetim | İskelet |
| `*` | 404 | ✅ |

**Erişilebilirlik:** her sayfada tek `h1`, form alanlarında görünür label, ikon düğmelerde
`aria-label`, renk tek başına anlam taşımaz (`StatusChip` etiketi, `MoneyText` yön adı), transfer formu sadece
klavyeyle tamamlanabilir (testli: `TransferPage.test.tsx` → "sadece klavye").

### Oturum stratejisi (Gün 15)

**Access token bellekte, refresh token HttpOnly cookie'de.** Neden?

| Seçenek | XSS ile çalınır mı? | Sayfa yenilenince | CSRF riski |
|---|---|---|---|
| Access token `localStorage`'da | **Evet** (her script okur) | Kalır | Yok |
| Access token bellekte, refresh yok | Hayır | Oturum gider, yeniden giriş | Yok |
| **Access bellekte + refresh HttpOnly cookie (seçilen)** | Hayır (JS cookie'yi göremez) | `/auth/refresh` ile geri gelir | `SameSite=Strict` + `Path=/api/auth` + özel başlık ile kapalı |

- **`AuthProvider` (Context):** açılışta bir kez `/auth/refresh` → `/auth/me`; durum `checking` → `authenticated` / `anonymous`. `useAuth()` ile `user`, `login`, `logout`, `hasRole`.
- **401 → tek refresh + kuyruk:** HTTP katmanında (`refreshOn401Interceptor`): aynı anda düşen istekler tek bir refresh'i bekler (single-flight; refresh token rotasyonunda ikinci refresh ilkinin token'ını geçersiz kılardı), sonra her biri yeni token'la BİR kez tekrarlanır.
- **Refresh başarısız →** `session:expired` → `AuthProvider` `anonymous` (sebep: süre doldu) → `ProtectedRoute` girişe; giriş ekranında "Oturumunuz sona erdi", girişten sonra aynı sayfaya dönülür.
- **`ProtectedRoute`, `RoleRoute` (ADMIN):** yetkisiz → 403 sayfası. Menü ve route'ta gizlemek kullanıcı deneyimi; asıl kontrol backend'de (`@PreAuthorize`), testte müşterinin yönetici ucunu doğrudan çağırıp 403 aldığı da doğrulanır.
- **Çıkış:** backend'e `POST /auth/logout` (jti kara listeye, refresh cookie silinir) + önbellek ve oturuma bağlı istemci verisi temizliği.
- **Sahte modda** (MSW) refresh cookie'sini `sessionStorage` taklit eder (`mocks/session.ts`); gerçek modda tarayıcı deposuna hiçbir token yazılmaz. MSW, backend'deki tek kullanımlık refresh'i de taklit eder: aynı anda gelen ikinci refresh kaybeder ve oturumu düşürür.
- **Refresh yarışı (Gün 15 fix):** refresh token tek kullanımlık olduğu için aynı anda iki refresh oturumu düşürürdü (dev'de `StrictMode` açılış effect'ini iki kez çalıştırır; iki sekme aynı anda yenilenebilir). Tek uçuş artık `AuthService.refresh`'te (açılış ve 401 aynı Promise'i bekler), sekmeler arası Web Locks (`navigator.locks`, yoksa kilitsiz). Test `StrictMode` altında koşuyor.
- **Kesinti ≠ oturum bitti:** refresh yalnızca `401`'de "oturum bitti" sayılır; ağ hatası, zaman aşımı ve `5xx`'te giriş ekranına atılmaz (açılışta "Sunucuya ulaşılamıyor · Tekrar dene").
- **Çıkış başarısızsa** çıkılmış gibi yapılmaz: "Çıkış tamamlanamadı" bildirimi, oturum açık kalır (HttpOnly cookie'yi JavaScript silemez).

### Uçtan uca manuel senaryo (Gün 14)

Gerçek backend'le (`docker compose up -d --wait postgres redis kafka`, `SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run`,
`VITE_USE_MOCKS=false npm run dev`), her sürümden önce:

1. **Kayıt** `/register`: zayıf şifrede kurallar kırmızı, gönderilmez; geçerli şifreyle kayıt → giriş ekranı, ad dolu.
2. **Giriş**: yanlış şifrede genel mesaj; 5 yanlıştan sonra kilit ve geri sayım; doğru şifreyle Hesaplarım.
3. **Hesap aç**: "Hesap aç" → EUR → yeni hesap seçili, bakiye €0,00; IBAN maskeli.
4. **Transfer**: TRY hesabından başka bir IBAN'a tutar → onay özeti (maskeli IBAN) → Onayla → dekont. "Onayla"ya iki
   kez hızlı basınca tek transfer.
5. **Ekstre**: hesap detayında yeni işlem en üstte; tarih filtresi ve sıralama; "Aylık özet" sekmesinde toplamlar.

Aynı akış MSW ile otomatik olarak `src/e2e/uctanUca.test.tsx`'te koşar (her PR'da CI).

### Erişilebilirlik (Gün 14)

- **Her PR'da:** `src/e2e/erisilebilirlik.test.tsx`, Giriş, Kayıt, Hesaplarım ve Transfer ekranlarını axe-core ile
  denetler (Lighthouse'un erişilebilirlik puanının motoru); hedef 0 ihlal. jsdom'da çizim olmadığı için renk kontrastı
  orada ölçülmez.
- **Lighthouse (gerçek Chrome, 16.12.2026):** Giriş **100**, Hesaplarım **100**. İlk ölçümde Hesaplarım 97'ydi: kur
  slider'ının konum noktaları 8px'ti (`target-size`); dokunma alanı 24px'e çıkarıldı. axe ayrıca menüde `<nav>` içinde
  sahipsiz bir `<li>` (MUI `ListSubheader`) buldu, düzeltildi.

