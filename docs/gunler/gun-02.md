# Gün 02 · Modern Java ve nesne sözleşmeleri (JOB-3)

> Jira: JOB-3 · 💻 Backend: JOB-26 · 🖥️ Önyüz: JOB-86 · Branch: `gun-02/JOB-3-modern-java` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | `AccountStatus`: ACTIVE, FROZEN, CLOSED | `model/AccountStatus.java` (+ `allowsTransactions()`) |
| 2 | `TransactionStatus`: PENDING, COMPLETED, FAILED | `model/TransactionStatus.java` |
| 3 | `record Money(BigDecimal amount, Currency currency)`: compact constructor'da null/negatif kontrolü; `add`/`subtract` yeni nesne | `money/Money.java` |
| 4 | `sealed interface TransferResult permits Success, Failed`; `Failed` sebebi taşıyor | `transfer/TransferResult.java`, `transfer/FailureReason.java` |
| 5 | Sonuç switch pattern matching ile, `default` yok, exhaustive | `TransferService.describe()` (record pattern), `hint()` (enum) |
| 6 | `Account` `equals`/`hashCode` sadece IBAN | `model/Account.java` |
| FE-1 | `src/api/types.ts`: Money, Account, Transaction, TransferRequest, TransferResult (discriminated union), ProblemDetail | `src/api/types.ts` |
| FE-2 | Status union'ları backend enum'larıyla birebir | `domain/*.ts` + **sözleşme testi** `domain/contract.test.ts` |
| FE-3 | MSW: accounts, transactions, transfers handler'ları + seed | `src/mocks/` |
| FE-4 | `formatMoney`, `formatIban`, `maskIban` + unit testler | `domain/money.ts`, `lib/format.ts` |
| FE-5 | Önyüzde `number` ile para aritmetiği yok; nedeni README'de | `frontend/README.md` → "Para" |

## 2. Java 17 → 21 (bilinçli karar)

Kriter 5 "switch pattern matching, `default` yok" diyor. Bu özellik **Java 17'de sadece preview** (JEP 406), **21'de kalıcı** (JEP 441);
record pattern (`case Success(Transaction tx)`) da 21'de kalıcı (JEP 440). Preview özelliği kullanmak için `--enable-preview` gerekir ve bu,
derleyen JDK ile hedef sürüm aynı olmadıkça çalışmaz (JDK 21 ile `--release 17 --enable-preview` derlenemez). Seçenekler:

| Seçenek | Sonuç |
|---|---|
| 17'de kal, `instanceof` zinciri yaz | Kriter karşılanmaz, exhaustiveness kontrolü yok |
| 17 + preview | CI ve yerel JDK 17'ye kilitlenir, her `java` çağrısına `--enable-preview` |
| **21 (LTS)** ✅ | Kalıcı özellik, Spring Boot 3/4 destekliyor, kurulu JDK zaten 21 |

`pom.xml` → `maven.compiler.release 21`, CI → `java-version: '21'`. İlan Java 17 istiyor: 17'de geçerli olan her şey 21'de de geçerli;
mülakatta "17'de preview'dı, 21'de kalıcı oldu" demek artı puandır.

## 3. Backend ayrıntıları

### 3.1 `Money` record
```java
public record Money(BigDecimal amount, Currency currency) {
    public Money {                       // compact constructor: parametre listesi yok
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0) throw new IllegalArgumentException(...);
        int scale = scaleOf(currency);   // TRY 2, JPY 0, KWD 3
        if (amount.stripTrailingZeros().scale() > scale) throw ...;
        amount = amount.setScale(scale); // alan ataması derleyicide, EN SONDA
    }
}
```
- **record**: `private final` alanlar, constructor, accessor'lar (`amount()`), `equals`/`hashCode`/`toString` otomatik. TS'teki `readonly` tip + değer eşitliği.
- **Normalize neden şart?** Record `equals` alanların `equals`'ını kullanır; `BigDecimal.equals` scale'e duyarlı (`2.0 ≠ 2.00`).
  `setScale` olmadan `Money.of("2.0")` ile `Money.of("2.00")` farklı olur, `HashSet`'te iki kayıt olarak durur. Test: `scaleNormalizeEdildigiIcinEqualsTutarli`.
- **Para birimine göre hane** (Gün 1 denetimi): sabit `SCALE = 2` JPY'de "0.50 yen"e izin verirdi. `currency.getDefaultFractionDigits()`.
- `add`/`subtract` yeni nesne döner; farklı para birimi → `IllegalArgumentException`; negatif sonuç → compact constructor reddeder.
  Sonuç: **negatif bakiye artık tip seviyesinde imkânsız**.

### 3.2 `Account` değişiklikleri
- Bakiye `Money`; para birimi bakiyeden gelir (iki ayrı kaynak yok: Gün 1'deki `currency` + `balance` ikiliği tutarsızlaşabilirdi).
- `AccountStatus status`: `freeze()`, `activate()`, `close()` (bakiyeli hesap kapatılamaz, kapalı hesap açılamaz). Bloke hesapta yatırma/çekme `IllegalStateException`.
- **`equals`/`hashCode` sadece IBAN**: kimlik IBAN'dır. Bakiye hashCode'a girseydi `HashSet`'e konduktan sonra bakiye değişince nesne yanlış
  bucket'ta kalır, `contains` false döner. Test: `bakiyeDegisinceHashSetteKaybolmaz`. `equals` içinde `instanceof` pattern (Java 16).
- Gün 1 düzeltmeleri korundu: `final class`, mesajlarda ve `toString`'de maskeli IBAN.

### 3.3 `Transaction` → record
Gün 1'de final class + getter'dı; değişmez veri taşıyıcısı olduğu için record oldu. `amount` artık `Money` (para birimi kayıtta; Gün 1 denetim önerisi),
`status` eklendi. Record'un otomatik `toString`'i tam IBAN yazacağı için **override** edildi (maskeli).

### 3.4 `sealed interface TransferResult`
```java
public sealed interface TransferResult permits TransferResult.Success, TransferResult.Failed {
    record Success(Transaction transaction) implements TransferResult {}
    record Failed(FailureReason reason, String message) implements TransferResult {}
}
```
`TransferService.describe`:
```java
return switch (result) {
    case TransferResult.Success(Transaction tx) -> "Başarılı: " + tx.amount() + ...;
    case TransferResult.Failed(FailureReason reason, String message) -> "Başarısız [" + reason + "]: " + ...;
};   // default YOK: derleyici iki durumun da ele alındığını biliyor
```
- Yeni bir sonuç (ör. Gün 17'de `PendingOtp`) eklenirse bu switch **derlenmez**: unutulan dal yakalanır.
- `hint(FailureReason)`: enum üzerinde exhaustive switch expression, `default` yok.
- **Neden exception değil sonuç nesnesi?** Yetersiz bakiye "istisnai" değil, olağan iş sonucu; çağıranı derleyici zoruyla ele almaya iter.
  Gün 4'te exception hiyerarşisi gelince ikisinin ne zaman tercih edileceği tartışılacak.
- TS karşılığı: `{ outcome: 'SUCCESS', ... } | { outcome: 'FAILED', ... }` + `switch` + `never` (önyüzde `TransferResultSchema`).

### 3.5 `TransferService`
`Main.transfer` statik metodu servis sınıfına taşındı. Kontroller sırası: aynı hesap → geçersiz tutar → para birimi → hesap durumu → bakiye.
Hepsi geçerse iki hesap değişir. (Çok thread: Gün 5.)

### 3.6 Testler: 31 (Gün 1: 22)
| Sınıf | Yeni |
|---|---|
| `MoneyTest` (6) | null/negatif/fazla hane, scale normalize + equals/hashCode, add/subtract yeni nesne ve orijinal değişmez, negatif sonuç ve farklı para birimi, **JPY/KWD haneleri**, karşılaştırma |
| `AccountTest` (11) | bloke hesap, kapatma kuralları, **IBAN'a göre eşitlik**, HashSet'te kaybolmama, maskeli mesaj |
| `TransferServiceTest` (5) | Success (record pattern ile assert), yetersiz bakiyede hiçbir hesap değişmez, bloke alıcı, aynı hesap/para birimi/sıfır tutar, `describe` her durumu işler |
| `TransactionTest` (5) | record'a göre yeniden yazıldı; `10.0` ve `10.00` aynı kayıt (Money normalize) |

## 4. Önyüz ayrıntıları

### 4.1 `src/api/types.ts`
Tek giriş noktası; tipler `src/domain/` altındaki **zod şemalarından türetiliyor** (elle interface yok). Dosyada önyüz ↔ backend eşleme tablosu var.
- `TransactionSchema`, `TransactionStatusSchema` (yeni, `domain/transaction.ts`)
- `FailureReasonSchema` (backend `FailureReason` ile birebir)
- `TransferResultSchema`: `z.discriminatedUnion('outcome', [SUCCESS, FAILED])`: backend'deki sealed interface'in karşılığı
- `TransferStatus` içindeki `PENDING_OTP` backend'de henüz yok (Gün 17); Gün 5'teki OTP yönlendirmesi için önyüz bugünden tanıyor. Belgelenmiş sapma.

### 4.2 Enum sözleşme testi (`domain/contract.test.ts`)
Test, backend'deki Java enum dosyalarını **okuyup** sabitleri ayrıştırıyor ve önyüzdeki zod enum'larıyla karşılaştırıyor:
`AccountStatus`, `TransactionStatus`, `FailureReason`. Backend'e yeni bir değer eklenip önyüz güncellenmezse CI kırılır. "Birebir" kriterini
elle kontrol yerine otomatik garanti eder (monorepo'nun avantajı).

### 4.3 MSW (sahte backend)
| Dosya | İçerik |
|---|---|
| `mocks/data.ts` | Seed: 3 hesap (TRY, USD, EUR-bloke), 12 işlem (maaş, market, kira…), 2 kullanıcı |
| `mocks/db.ts` | Bellek içi "veritabanı", seed şemalardan geçirilir, `resetDb()` |
| `mocks/handlers.ts` | `GET /accounts`, `GET /accounts/:iban`, `GET /accounts/:iban/transactions` (en yeni önce), `POST /transfers`, `GET /transfers/:id`, `/auth/*` |
| `mocks/decimal.ts` | Sahte backend için kuruş cinsinden `BigInt` aritmetiği |
| `mocks/browser.ts`, `mocks/node.ts` | Tarayıcı (Service Worker) ve test (Node) kurulumları |

`POST /transfers` gerçek backend kurallarını taklit ediyor:
- `Idempotency-Key` zorunlu (400); **aynı anahtarla ikinci istek işlemi tekrar yapmaz, ilk yanıtı döner**
- Hatalar ProblemDetail: geçersiz tutar 400, hesap yok 404, aynı hesap/para birimi 422, bloke 423, yetersiz bakiye 409; `errors` alanında form alanı
- `10.000` ve üstü → `PENDING_OTP` (Gün 17 kuralının taklidi), altı → `COMPLETED` ve iki hesabın bakiyesi + işlem listesi güncellenir

**Yeni API modu `msw` (varsayılan):** gerçek HTTP katmanı (FetchHttpClient, interceptor'lar, zod doğrulama) çalışır, istekleri Service Worker yanıtlar.
`mock` modu (InMemory servisler) birim testleri için kaldı. Neden? `mock` modunda HTTP kodunun hiçbiri çalışmıyordu; `msw` ile 401/403/503
interceptor'ları, ProblemDetail ayrıştırma ve sözleşme doğrulaması geliştirme sırasında da sınanıyor. `main.tsx` worker'ı render'dan önce
başlatır (dinamik import: `http` modunda bundle'a girmez). Tarayıcıda doğrulandı: `/api/accounts` isteği Service Worker'dan yanıtlandı, konsolda hata yok.

Testlerde `test/setup.ts`: `server.listen({ onUnhandledFrame: 'error' })` (handler'sız istek testi patlatır), her testten sonra
`server.resetHandlers()` + `resetDb()`. (MSW 3'te seçeneğin adı `onUnhandledRequest` → `onUnhandledFrame` oldu.)

`AccountService`'e `listTransactions(iban)` eklendi (Http + InMemory), `Endpoints.accounts.transactions`.

### 4.4 Formatlama
- `formatMoney` (Gün 1'den): string tutar `Intl.NumberFormat('tr-TR')`'a doğrudan
- `formatIban` (**yeni**): `TR33 0006 1005 1978 6457 8413 26`
- `maskIban`: `TR33 **** **** **** **** **** 1326`

### 4.5 Testler: 67 (önceki 57 + 10)
`contract.test.ts` (3 enum), `handlers.test.ts` (MSW ↔ gerçek HTTP katmanı: hesaplar, işlemler sıralı, 404 ProblemDetail, `server.use` stub),
`format.test.ts` (+2 `formatIban`).

### 4.6 Gün 1 denetimlerinden bu PR'a taşınanlar
| Madde | Çözüm |
|---|---|
| Sabit `SCALE = 2` (Gün 1, 00:51 ve 00:59 denetimleri) | `Money.scaleOf(currency)`; `MoneyTest.ondalikHaneParaBirimineGore` |
| `expiredAnnounced` login'de sıfırlanmıyor (00:59) | `refreshOn401Interceptor({ ..., tokens })`: token store'a yeni token yazılınca bayrak sıfırlanır; test: "expired → login → yine expired → olay 2. kez" |
| `Account` `final`, mesajlarda maskeli IBAN, `TransactionTest` (PR #17) | Gün 2'nin yeni `Account`/`Transaction` sürümüne de uygulandı (rebase); record `toString` override edildi |

## 5. JS/TS ↔ Java
| Java | TS |
|---|---|
| `record Money(...)` + compact constructor | zod `MoneySchema` + `z.infer` |
| `sealed interface ... permits` | discriminated union |
| `switch` pattern matching, `default` yok | `switch` + `satisfies` / `never` exhaustiveness |
| `enum` | `z.enum([...])` (sözleşme testiyle senkron) |
| `equals`/`hashCode` IBAN | `id`/`iban` üzerinden `key` (React listeleri) |

## 6. Mülakat soruları (kendine sor)
1. Record'un compact constructor'ında parametreye atama yapmak (`amount = amount.setScale(2)`) neden çalışır? Alanlar ne zaman atanır?
2. `BigDecimal` alanlı bir record'da `equals` neden tehlikeli olabilir? `Money` bunu nasıl çözüyor?
3. `sealed` olmasaydı `switch`'te `default` neden zorunlu olurdu? Yeni bir `PendingOtp` eklenince ne olur?
4. `equals`'ı override edip `hashCode`'u etmezsen `HashMap`'te ne olur? Değişken alan neden hashCode'a girmemeli?
5. (Full stack) Backend enum'a `PENDING_REVIEW` eklendi, önyüz güncellenmedi: CI'da hangi test kırılır, üretimde hangi hata (ContractError) görülür?

## 7. Denetim ve düzeltme

### 7.1 PR #18 denetimi (01:06): ✅ Merge'e hazır · 8/10
11 kriterin hepsi ✅; Java 21 ve `PENDING_OTP` sapmaları "makul". Puanı düşüren ve fix PR'ında kapatılanlar:

| Bulgu | Düzeltme | Neden |
|---|---|---|
| **Varsayılan mod `msw` = fail-open**: prod'da `API_MODE` unutulursa Service Worker sahte bakiye/transfer gösterir | `loadConfig(..., isDev)`: mod verilmezse **dev'de `msw`, üretimde `http`**; üretimde `msw`/`mock` açıkça istense bile `ConfigError` (3 yeni test) | Bankacılıkta varsayılan fail-closed olmalı |
| Sahte backend prod bundle'ına giriyor (demo şifresi) | `main.tsx`: MSW başlatma `import.meta.env.DEV` dalında (ölü kod → chunk üretilmez); `vite.config.ts`: `stripMockWorker` eklentisi `dist/mockServiceWorker.js`'i siler; **`mock` modu servisleri ayrı modül** (`services/mockServices.ts`), sadece dev'de dinamik import ve testlerde yüklenir | Build çıktısı tarandı: `Demo1234`, seed, `setupWorker` yok. (İlk denemede `createAppContainer`'ın InMemory servisleri statik import ettiği ve demo şifresinin bundle'a girdiği görüldü; ayrı modülle çözüldü) |
| **Sözleşme belirsiz**: `TransferResult` union'ı vs ProblemDetail | **Karar:** HTTP'de başarı `201 + Transfer`, iş hatası `4xx + ProblemDetail` (`code` = `FailureReason`). Backend `sealed TransferResult` servis katmanının iç tipi; controller `Failed`'ı ProblemDetail'e çevirir. Önyüzde union **API tipi değil**, `toTransferResult()` adaptörünün çıktısı (`services/transfers/transferResult.ts`) | HTTP semantiği (409/423) proxy, log, izleme ve TanStack Query `onError` tarafından anlaşılır; 200 + `{outcome:'FAILED'}` hatayı gövdeye gömer |
| Aynı `Idempotency-Key` + **farklı gövde** → ilk yanıt sessizce dönüyordu | Anahtarla birlikte gövde parmak izi saklanır; uyuşmazsa **422 `IDEMPOTENCY_KEY_REUSED`** (Stripe modeli); aynı gövde → ilk yanıt, para ikinci kez gitmez (testler) | Kullanıcı yanlış "başarılı" ekranı görmesin; Gün 5'in çift gönderim testleri bu ayrıma dayanacak |
| 404 `detail` tam IBAN yansıtıyordu | Sahte backend'de de maskeli (`maskIban`) + test | Backend kuralı (Gün 1) mock'ta da geçerli olmalı; Gün 9'da "mock'taki gibi" yazılan kod tam IBAN loglamasın |
| Handler'lar `Authorization`'a bakmıyor → `msw` modunda 401 akışı hiç sınanmıyor | `requireAuth` sarmalayıcı + `mockAuth.enforced` bayrağı; testler açar (401 testi), uygulamada **Gün 13'e (login ekranı) kadar kapalı** | Açık olsa login ekranı olmadan her sayfa login'e düşerdi; bayrak gerekçeyi gerçek yapar |
| `Account.close()` bloke hesabı kapatabiliyor | `FROZEN` → `IllegalStateException` + test | Bloke genelde hukuki karardır, önce kaldırılmalı |
| `assertTrue(!x.isBlank())` | `assertFalse(x.isBlank())`; `describe` testi bloke durumunu da doğruluyor | Okunurluk, kapsam |
| `contract.test.ts` regex sınırı belirsiz | Sınır yorumla yazıldı (constructor argümanlı enum'da test kırılır, fail-closed) | Kafa karıştırıcı hata mesajını önceden açıklamak |

**Bilerek bırakılan:** para birimi beyaz listesi. Önyüz bilinçli olarak TRY/USD/EUR ve 2 hane; backend `Money` her ISO para birimini kabul ediyor.
Desteklenen para birimleri Gün 9'da backend yapılandırmasında tek yerde tanımlanacak, önyüz `CurrencySchema` onun aynası olacak.
`record Iban` value object'i Gün 8–9 DTO'larından önce tekrar değerlendirilecek.
