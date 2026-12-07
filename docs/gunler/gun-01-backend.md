# Gün 01 · Backend (JOB-23): Java 17'ye giriş ve OOP

> Jira: JOB-2 (gün), JOB-23 (💻 Geliştirme) · Branch: `gun-01/JOB-2-backend` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)
>
> Gün 1'in önyüz kısmı (JOB-85) 2 Aralık'ta yapılmıştı; bu PR sadece eksik kalan **backend** kriterlerini kapatır.
> Neden ayrı branch adı? Eski `gun-01/JOB-2-java17-oop` branch'i PR #14 ile squash-merge edildiği için geçmişi `main`'den ayrıştı;
> üzerine yazmak (force push) yerine `main`'den temiz bir branch açıldı.

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | Maven projesi, `.gitignore` | `backend/pom.xml`; kök `.gitignore` zaten `target/`, `.idea/` içeriyor |
| 2 | `User` (id, username, passwordHash, role) | `model/User.java`, `model/Role.java` |
| 3 | `Account` (id, iban, owner, currency, `BigDecimal balance`), `deposit`/`withdraw`, negatif bakiye engeli | `model/Account.java` |
| 4 | `Transaction` (id, fromIban, toIban, amount, createdAt) | `model/Transaction.java` |
| 5 | `main` içinde iki hesap arası transfer | `Main.java` (`transfer`) |
| 6 | Alanlar `private`, kapsülleme | Tüm sınıflar; setter yok, bakiye sadece `deposit`/`withdraw` ile değişir |
| 7 | `new BigDecimal("0.1")` nedeni README'de | Kök `README.md` → "Tasarım kararları" |

## 2. Klasör yapısı ve neden `backend/`?

```
backend/
├── pom.xml
└── src/
    ├── main/java/com/securebank/core/
    │   ├── Main.java
    │   └── model/  Role, User, Account, Transaction
    └── test/java/com/securebank/core/
        ├── MainTest.java
        └── model/  AccountTest, UserTest
```
- Repo kökünde `frontend/` var; backend'i `backend/` altında tutmak monorepo düzenini simetrik yapar. CI (`ci.yml`) `*/pom.xml`'i
  zaten arıyor, değişiklik gerekmedi.
- `groupId com.securebank`, `artifactId bank-core`: 8. günde Spring Boot'a geçince aynı modül büyüyecek.

## 3. `pom.xml` kararları

| Satır | Neden |
|---|---|
| `maven.compiler.release=17` | Hem dil sürümü hem kullanılabilir JDK API'leri 17 ile sınırlanır (`source/target`'tan güvenli: JDK 21 ile derlesen bile 21 API'sini yanlışlıkla kullanamazsın) |
| `junit-bom` (`import` scope) | JUnit modüllerinin sürümleri tek yerden ve birbiriyle uyumlu; npm'deki "peer dependency" derdinin Maven çözümü |
| `junit-jupiter` (`test` scope) | Üretim jar'ına girmez. Gün 6'nın konusu Mockito + JaCoCo; ama testsiz kod yazmamak için JUnit bugünden eklendi |
| Plugin sürümleri sabit | Sürüm yazılmazsa Maven'ın varsayılan (eski) plugin'leri kullanılır, build makineden makineye değişir |
| `maven-jar-plugin` → `mainClass` | `java -jar target/bank-core-0.1.0-SNAPSHOT.jar` ile doğrudan çalışsın |

## 4. Sınıflar ve kararlar

### `User`
- `private final` alanlar, setter yok → **immutable**. Oluşturulduktan sonra değişmez; thread-safe ve tahmin edilebilir.
- `passwordHash`: düz şifre asla tutulmaz (BCrypt Gün 13). `toString()` hash'i **yazdırmaz**: log'lara hash bile sızmamalı (test var).
- Constructor'da doğrulama (`requireNonNull`, boş kullanıcı adı) → geçersiz nesne hiç oluşamaz ("fail fast").

### `Account`
- `balance` dışarıdan değiştirilemez; sadece `deposit`/`withdraw` ile, kurallar kontrol edilerek. Kapsüllemenin asıl anlamı bu:
  alanı gizlemek değil, **değişmezleri (invariant) korumak**: "bakiye asla negatif olmaz".
- `withdraw`: önce kontrol (`compareTo`), sonra değişiklik → yetersiz bakiyede `IllegalStateException` ve bakiye **aynı kalır**.
- Tutar kuralları (`requireValidAmount`): `null` → NPE, sıfır/negatif → `IllegalArgumentException`, 2'den fazla ondalık
  (kuruştan küçük, ör. `1.005`) → reddedilir; `1.500` gibi sondaki sıfırlar kabul edilip `1.50`'ye normalize edilir.
- `compareTo` vs `equals`: `new BigDecimal("2.0").equals(new BigDecimal("2.00"))` **false** (scale farklı). Tutar karşılaştırması hep `compareTo`.
- `balance = balance.add(...)`: `BigDecimal` immutable; `balance.add(x);` yazıp sonucu atamamak klasik bir bug'dır.
- IBAN normalize: boşluk silinir, `toUpperCase(Locale.ROOT)`. (Türkçe locale'de `"i".toUpperCase()` → `"İ"`; IBAN'da harf olmasa da alışkanlık.)
  Biçim kontrolü `TR\d{24}`; mod-97 kontrol hanesi doğrulaması ileride (Gün 5 önyüz formunda ve backend validasyonunda).
- `getBalance()` referansı doğrudan döner: `BigDecimal` immutable olduğu için dışarıdan bozulamaz (defensive copy gerekmez).
- `Currency` için `java.util.Currency` (ISO 4217): `"TRY"` yazım hatası derleme değil ama oluşturma anında yakalanır. (Gün 2'de `Money` record'u gelecek.)

### `Transaction`
- Immutable; muhasebe kaydı sonradan değiştirilmez (düzeltme = ters kayıt).
- `createdAt` `Instant` (UTC). Saat dilimi sadece gösterimde uygulanır; sunucular farklı bölgelerde olsa da sıralama doğru kalır.

### `Main.transfer`
Kurallar **önce** kontrol edilir (aynı hesap, para birimi, yeterli bakiye), sonra iki hesap değiştirilir. Böylece "gönderenden düştü
ama alıcıya geçmedi" ara durumu oluşmaz. Bu tek thread'de yeterli; çok thread'de değil:
- Gün 5: iki thread aynı anda kontrol edip ikisi de çekebilir (race condition) → `ReentrantLock` + sıralı kilit.
- Gün 10: veritabanında `@Transactional` + pessimistic lock.

## 5. Testler (15 test)

| Test | Neyi kanıtlıyor |
|---|---|
| `AccountTest` (10) | yatırma/çekme, yetersiz bakiyede bakiye değişmez, tamamı çekilebilir, sıfır/negatif/null, kuruştan küçük tutar, IBAN normalize/biçim, `new BigDecimal(0.1) ≠ new BigDecimal("0.1")`, `equals` vs `compareTo` |
| `UserTest` (2) | `toString` hash içermez, boş kullanıcı adı reddedilir |
| `MainTest` (3) | transfer iki hesabı günceller; yetersiz bakiyede **iki hesap da değişmez**; farklı para birimi ve aynı hesap reddedilir |

Testler CI'da (`build` job: `mvn -B verify`) koşar. (Bu ortamda Maven Central'a erişim olmadığı için yerelde `javac` + JUnit API taklidiyle
derlenip çalıştırıldı; gerçek doğrulama CI'dır.)

`Main` çıktısı:
```
Önce  : Account{iban=TR330006100519786457841326, currency=TRY, balance=1000.00} | Account{..., balance=0.00}
İşlem : Transaction{id=…, TR33… -> TR56…, amount=250.75, createdAt=2026-12-07T21:46:21Z}
Sonra : Account{…, balance=749.25} | Account{…, balance=250.75}
Reddedildi: Yetersiz bakiye: TR330006100519786457841326 | bakiyeler değişmedi: 749.25 / 250.75
new BigDecimal(0.1)   = 0.1000000000000000055511151231257827021181583404541015625
new BigDecimal("0.1") = 0.1
```

## 6. JS/TS karşılaştırması
| Java | TS |
|---|---|
| `private final` + constructor doğrulama | `readonly` alanlar + `#private` + factory'de zod doğrulama |
| `BigDecimal` | önyüzde tutar string + `Intl.NumberFormat` (aritmetik yok) |
| `Instant` | ISO-8601 string (`2026-12-07T21:46:21Z`), gösterimde `Intl.DateTimeFormat` |
| `IllegalArgumentException` / `IllegalStateException` | `RangeError` / özel `Error` sınıfları; Java'da "argüman hatalı" ile "nesnenin durumu buna izin vermiyor" ayrımı yaygındır |

## 7. Mülakat soruları (kendine sor)
1. `new BigDecimal(0.1)`, `new BigDecimal("0.1")` ve `BigDecimal.valueOf(0.1)` farkı?
2. `balance.subtract(amount);` yazıp sonucu atamazsan ne olur? Immutable nesne ile `final` referans farkı?
3. `IllegalArgumentException` ile `IllegalStateException` ne zaman hangisi?
4. `transfer`'de `withdraw` başarılı, `deposit` exception fırlatsaydı sistem hangi durumda kalırdı? Bunu bugün nasıl, Gün 10'da nasıl önlersin?
5. `toString`'e neden `passwordHash` yazılmaz? Log'larda başka neler maskelenmeli (IBAN, TCKN)?

## 8. Denetim ve düzeltme

### 8.1 Neden yeni bir denetim görevi?
Mevcut gece görevi ("SecureBank gece mentor incelemesi") incelenecek günü **tarihten** hesaplıyor: 8 Aralık'ta Gün 07'yi arar,
Gün 1'i denetlemez. Bu yüzden günü tetikleme mesajından alan ayrı bir görev kuruldu: **"SecureBank geçmiş gün denetimi (PR bazlı)"**.
Mesajda gün no, PR, `main` üzerindeki squash-merge SHA'sı ve Jira anahtarı veriliyor; görev değerlendirmeyi o commit'teki koda göre yapıyor.

### 8.2 PR #16 denetimi (00:51): ✅ Merge'e hazır · 8/10
Bütün kriterler ✅. Puanı düşüren ve "Gün 2'ye geçmeden" düzeltilmesi istenenler:

| Bulgu | Düzeltme (fix PR) | Neden |
|---|---|---|
| Exception mesajlarında ve `toString`'de tam IBAN | `IbanMask.mask()` (`TR33****1326`); mesajlar ve `toString` maskeli | IBAN kişisel veri (KVKK); Gün 8+'da bu mesajlar log'a ve `ProblemDetail.detail`'e gidecek |
| `Account` `final` değil | `public final class Account` | Alt sınıf `withdraw`'ı override edip "negatif bakiye olmaz" değişmezini kıramasın |
| Normalizasyon testi normalizasyonu test etmiyordu (girdi zaten temizdi) | `tr33 0006 …` girişiyle gerçek test | Test adı neyi iddia ediyorsa onu kanıtlamalı |
| `TransactionTest` yok | 4 test: geçerli kayıt + normalize tutar, sıfır/negatif, 5 `null` alan, `toString`'de tam IBAN yok | Muhasebe kaydında geçersiz nesne oluşmadığı kanıtlanmalı |
| `SCALE = 2` her para birimi için sabit | **Gün 2'ye bırakıldı**: `Money` record'unda `currency.getDefaultFractionDigits()` | Denetimin önerisi de bu; doğru yeri value object |

Önceki incelemelerden açık kalan iki önyüz maddesi de bu fix'te kapandı:

| Bulgu | Düzeltme |
|---|---|
| Eşzamanlı 401'lerde `session:expired` birden fazla kez yayınlanıyordu | `refreshOn401Interceptor` içinde `expiredAnnounced` bayrağı: bir "patlamada" tek olay; başarılı refresh bayrağı sıfırlar |
| "Refresh de başarısız → `session:expired` tam 1 kez" testi yoktu | 3 eşzamanlı istek → `refresh` 1 kez, olay 1 kez |
| `reason` sadece `'refresh-failed'` | `'refresh-failed' \| 'retry-unauthorized'` (yeni token ile tekrar da 401) |

Bilerek bırakılanlar: "Hesap detayı" linkinde tam IBAN (route kriteri `:iban`; backend hesabı `id` ile adresleyince birleşecek) ve
`adminOnly` filtresi (rol Gün 13–15'te).

Öneriler (zorunlu değil) ve nasıl ele alındığı: `Transaction`'a para birimi ve `record`'a geçiş Gün 2'de `Money` ile yapılıyor;
tutar kuralının `Account`'tan `Money`'ye taşınması da Gün 2'de.

Denetimdeki mentor notu: bu kod Claude tarafından yazıldı. **`Account`'u boş bir dosyaya kendi elinle yazıp testleri yeşile çek**;
özellikle `stripTrailingZeros().scale()` mantığını anlatabilecek hale gel.

### 8.3 PR #17 (fix) denetimi (00:59): ✅ Merge'e hazır · 9/10
00:51'deki dört madde kapandı; sabit `SCALE` gerekçesi "makul" bulundu. Yeni tek bulgu: `expiredAnnounced` bayrağı tekrar login'de
sıfırlanmıyordu (oturum düştü → login → yine düştü → olay yayınlanmaz, kullanıcı login'e gönderilmez). Denetimin önerisiyle iki madde
**Gün 2 PR'ında** kapatıldı:

| Madde | Gün 2'de |
|---|---|
| Sabit `SCALE` | `Money.scaleOf(currency)` = `getDefaultFractionDigits()` (JPY 0, KWD 3) + test |
| `expiredAnnounced` login'de sıfırlanmıyor | Interceptor token store'a abone; yeni token yazılınca (login/refresh) bayrak sıfırlanır + "ikinci kez de yayınlanır" testi |

Öneriler: `record Iban` value object'i (maskeleme `toString`'de, normalizasyon compact constructor'da) Gün 3'te değerlendirilecek.
