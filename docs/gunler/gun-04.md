# Gün 04 · Exception'lar ve fonksiyonel Java (JOB-5)

> Jira: JOB-5 · 💻 Backend: JOB-32 · 🖥️ Önyüz: JOB-88 · Branch: `gun-04/JOB-5-exceptions-streams` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)

![Hesap detayı ve ekstre](../onyuz/img/gun-04-hesap-detay.png)

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | `BankingException extends RuntimeException` (taban sınıf) | `exception/BankingException.java` (abstract, `code()` ile) |
| 2 | `InsufficientBalanceException`, `AccountNotFoundException`, `AccountFrozenException`; IBAN maskeli | `exception/*` (+ `AccountClosedException`, `DuplicateAccountException`) |
| 3 | `StatementService.getStatement(iban, from, to)` tarih filtresi | `statement/StatementService.java` |
| 4 | Gelen/giden toplamları `partitioningBy` / `groupingBy` ile | `partitioningBy(..., reducing(zero, Transaction::amount, Money::add))` |
| 5 | En yüksek 5 işlem (`sorted` + `limit`) | `sorted(LARGEST_FIRST).limit(5)` |
| 6 | Ekstre kodunda `for` yok | `StatementService` + `InMemoryRepository.filter` artık stream |
| FE-1 | Hesap özeti başlığı | `AccountDetailPage` header: para birimi ikonu, maskeli IBAN + kopyala, bakiye, durum, "Para gönder" |
| FE-2 | MUI X `DataGrid`: gelen yeşil, giden kırmızı, karşı IBAN maskeli | `features/statement/TransactionsGrid.tsx` |
| FE-3 | Tarih filtresi URL query param'ında | `features/statement/useDateRange.ts` (`?from=&to=`) |
| FE-4 | Gelen/giden toplamları ve en yüksek 5 işlem | `features/statement/StatementTotals.tsx` (değerler backend'den) |
| FE-5 | Olmayan IBAN → 404 ekranı | `components/ResourceNotFound.tsx`; geçersiz IBAN için istek bile atılmaz |

## 2. Backend

### 2.1 Exception hiyerarşisi
```
RuntimeException
└── BankingException (abstract, code + mesaj)
    ├── InsufficientBalanceException   INSUFFICIENT_BALANCE
    ├── AccountNotFoundException       ACCOUNT_NOT_FOUND
    ├── AccountFrozenException         ACCOUNT_FROZEN
    ├── AccountClosedException         ACCOUNT_CLOSED
    └── DuplicateAccountException      DUPLICATE_ACCOUNT
```
- **Neden unchecked?** Checked exception her katmana `throws` yazdırır; ara katmanlar bu hatayla bir şey yapamaz, sadece iletir.
  Ayrıca Spring `@Transactional` varsayılan olarak **sadece unchecked** exception'da rollback yapar (Gün 10'da önemli).
- **Neden `abstract`?** "Genel bir bankacılık hatası" fırlatılmasın; her hata somut bir türdür.
- **Neden `code()`?** Mesaj insan için, değişebilir. `code` makine için ve sabittir; Gün 9'da `@RestControllerAdvice`
  bunu `ProblemDetail.code` alanına yazacak, önyüz de (Gün 2'deki `toTransferResult`) bu koda göre davranacak.
- **Maskeleme:** Mesajlar log'a düşer. Tam IBAN loglanırsa KVKK / PCI açısından sızıntıdır; bu yüzden mesajda her zaman `IbanMask.mask`.
  `InsufficientBalanceException` bakiye miktarını da yazmaz.
- **`serialVersionUID`:** `Throwable` `Serializable` olduğu için `-Xlint:all` uyarı verir; açıkça yazıldı.
- `Account` içindeki `IllegalStateException`'lar alan exception'larına çevrildi. Durum kontrolü artık `default`'suz bir
  **switch**: yeni bir `AccountStatus` eklenirse derleyici burayı kırar (sessizce "izin ver" olmaz).
  > **Düzeltme (Gün 7 fix denetimi):** bu iddia YANLIŞTI. Kod bir switch *statement*'tı; Java 21'de enum üzerindeki
  > pattern'sız switch statement için exhaustiveness zorunlu değil (JLS 14.11.2). Gün 7 fix'te switch *expression*'a
  > çevrildi (`Account.inactivity()`), artık iddia doğru.
  Bakiyesi olan hesabı kapatma `IllegalStateException` olarak kaldı: bu bir iş kuralı ihlali değil, programcı hatası (önce bakiye sıfırlanmalı).

### 2.2 `StatementService`
- **Tarih aralığı gün bazında ve iki ucu dahil.** İşlem zamanı `Instant` (UTC). Gün, bankanın saat diliminde (Europe/Istanbul)
  hesaplanır: 30 Kasım 23:30 TSİ = 20:30 UTC. UTC ile gün hesaplasaydık gece yarısına yakın işlemler yanlış güne düşerdi.
  `ZoneId` constructor'dan verilebilir: testte sabit bölge kullanmak için.
- `from > to` → `IllegalArgumentException` (girdi hatası). Hesap yoksa → `AccountNotFoundException` (`orElseThrow`, `Optional.get()` değil).
- **Toplamlar:** `partitioningBy(gelen mi?, reducing(Money.zero(cur), Transaction::amount, Money::add))`.
  `partitioningBy` her zaman **iki anahtarı da** döndürür (işlem olmasa bile `true`/`false` → sıfır), `groupingBy` döndürmez;
  bu yüzden `totals.get(true)` null olamaz. Toplama `BigDecimal` üzerinden `Money::add` ile: `double` yok.
- **En yüksek 5:** `LARGEST_FIRST = comparing(amount).reversed().thenComparing(NEWEST_FIRST)`. Eşit tutarlarda sıra
  deterministik olsun diye ikincil anahtar var (aksi halde test bazen geçer bazen kalır).
- `InMemoryRepository.filter` da `for`/`forEach+if` yerine `stream().filter().toList()` oldu.

### 2.3 Testler: 57 (Gün 3 denetiminden gelen 6 repository testi dahil)
`BankingExceptionTest` (kodlar, maskeleme, unchecked olduğu), `StatementServiceTest` (aralık sınırları dahil mi, TSİ gün
sınırı, boş aralık → sıfır toplam, top 5 sırası ve eşitlik, `from > to`, olmayan hesap), `AccountTest` ve
`InMemoryAccountRepositoryTest` yeni exception türleriyle güncellendi.

## 3. Önyüz

### 3.1 Sözleşme
- `GET /api/accounts/{iban}/statement?from=YYYY-MM-DD&to=YYYY-MM-DD` → `Statement` (zod: `domain/statement.ts`).
  Alanlar backend record'u ile birebir: `transactions`, `totalIncoming`, `totalOutgoing`, `topTransactions`.
- Toplamları ve top 5'i **backend hesaplar**, önyüz sadece formatlar (para aritmetiği önyüzde yok, Gün 3 ile aynı ilke).
- MSW handler: `from > to` → 400 `INVALID_DATE_RANGE` (ProblemDetail), olmayan hesap → 404. Gün hesabı MSW'de de
  Europe/Istanbul (`mocks/statement.ts`, `istanbulDay`): mock ile backend aynı sonucu vermeli.

### 3.2 Tarih filtresi URL'de (`useDateRange`)
- Neden URL? Link paylaşılabilir, sayfa yenilenince filtre kalır, geri tuşu çalışır. State'te tutsaydık hepsi kaybolurdu.
- Varsayılan: son 30 gün (Türkiye saatine göre bugün). `setParams(..., { replace: true })`: her tarih değişikliği
  geçmişe yeni kayıt eklemesin.
- `from > to` veya bozuk tarih → alan kırmızı, açıklama görünür ve **sorgu hiç atılmaz** (`skipToken`).

### 3.3 Sorgular
- `useAccount` ve `useStatement` `skipToken` kullanıyor: IBAN yoksa / aralık geçersizse `queryFn` yerine `skipToken`.
  `enabled: false` + `iban as Iban` yerine bu yol tipi zorlamadan güvenli (lint de `as` için uyarıyordu).
- `placeholderData: keepPreviousData`: tarih değişince eski tablo yenisi gelene kadar ekranda kalır, tablo "zıplamaz".
- Query key aralığı içerir (`accountKeys.statement(iban, range)`): her aralık ayrı cache.

### 3.4 `TransactionsGrid` (MUI X DataGrid)
- Yön, hesabın alıcı mı gönderen mi olduğuna göre. İşaret (`+` / `−`) **metin olarak** eklenir; tutar negatife çevrilmez.
  Renk tek başına anlam taşımasın diye ok ikonu ve `aria-label="Gelen ₺85.000,00"` da var (erişilebilirlik).
- Karşı hesap maskeli (`maskIban`), tarih `Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul' })`.
- Türkçe metinler: `trTR` locale. `disableVirtualization`: sayfa 10–50 satır, sanallaştırmaya gerek yok ve jsdom
  testlerinde tüm satırlar render olur.
- Tutar sütununda sıralama kapalı: `amount` string (DecimalString); string sıralaması `"9.00" > "10.00"` hatası yapar.
  Gerekirse sıralama backend'e taşınmalı (sunucu tarafı sayfalama ile Gün 9+).

### 3.5 404
- IBAN parametresi önce `IbanSchema.safeParse` ile doğrulanır: `/accounts/abc` için ağ isteği bile atılmaz.
- Geçerli ama olmayan IBAN → API 404 → `ResourceNotFound` (layout ve menü korunur, "Hesaplarıma dön").

### 3.6 Bundle: route seviyesinde lazy
DataGrid büyük (~580 kB). Hesap detayı route'u `lazy` ile ayrı chunk'a alındı: ana bundle 1.3 MB → 281 kB.
Kullanıcı sadece detay sayfasına girince DataGrid'i indirir.

### 3.7 Testler: 85 (6 ekstre ekran testi + 1 toplam hatası testi)
`routes.test.tsx` → "hesap detayı ve ekstre (Gün 4)": aralıktaki toplamlar ve satırlar, dar aralık, `from > to` (sorgu yok),
tarih değişince URL güncellenir, olmayan hesap 404, geçersiz IBAN 404.

### 3.8 CI'da düşen test (PR #21 ilk koşu)
İlk CI koşusunda `hesap detayında IBAN maskelenmiş görünür` düştü: ekran boş (`<body><div /></body>`). Neden: detay route'u
artık **lazy**; ilk test DataGrid chunk'ını yüklüyor ve yavaş CI makinesinde bu Testing Library'nin varsayılan 1 sn
`findBy*` süresini aşıyor. Yerelde chunk önbellekte olduğu için görünmedi. Çözüm: `test/setup.ts` içinde
`configure({ asyncUtilTimeout: 5000 })`. Test mantığı değişmedi, sadece bekleme üst sınırı (geçen test 5 sn beklemez).

## 4. Gün 3 denetiminden taşınanlar (JOB-4, ✅ 9/10)
| Bulgu | Ne yapıldı | Neden |
|---|---|---|
| Toplamlar sorgusu hata verince bölüm sessizce boş (FE-3 🟡) | `BalanceSummary` `error` + `onRetry`: uyarı ve "Tekrar dene". Test: ilk çağrı hata → uyarı, tekrar dene → toplamlar | Bankacılıkta "toplam yok" ile "toplam alınamadı" aynı şey değil |
| Sorgu girdisi normalize edilmiyor | `Account.canonicalIban` (tek normalizasyon noktası, biçim doğrulamaz); `InMemoryRepository.canonicalId` kancası; hesap ve işlem deposu kullanıyor | Gün 6'da path değişkeninden "tr33 0006 ..." gelirse sessiz "bulunamadı" olmasın |
| `protected store` alt sınıfa açık | `store` artık `private`; alt sınıflar `findById` / `filter` / `super.findAll` kullanıyor | Alt sınıf `store.put` ile `beforeSave` kuralını (aynı IBAN engeli) atlayamasın |
| Test eksikleri | `findByOwner(null)` NPE, hesabı olmayan kullanıcı → boş liste, `findAll` zaman sırası, boşluklu IBAN ile bul/sil, `findByIban(null)` | Sözleşmeyi testle sabitlemek |
| `navigator.clipboard` test sonunda geri yüklenmiyor | `try/finally` ile eski tanım geri konuyor | Sahte pano sonraki testlere sızmasın |
| Stil: tam nitelikli `Predicate` | Gün 4'teki stream dönüşümünde import edildi | |

Öneriler (zorunlu değil) Gün 6'ya not edildi: detay URL'sinde tam IBAN yerine `id` (URL geçmişe/log'a/Referer'a gider) ve
`/accounts/summary`'nin oturumdaki kullanıcıya göre filtrelenmesi.

## 5. Mülakat soruları (kendine sor)
1. Checked ve unchecked exception farkı? `BankingException` neden `RuntimeException`'dan türüyor? Spring `@Transactional` hangi exception'da rollback yapar, nasıl değiştirilir?
2. `partitioningBy` ile `groupingBy(Boolean)` arasındaki fark nedir? Boş listede `totals.get(true)` ne döner?
3. `reducing(zero, Transaction::amount, Money::add)` yerine `map(...).reduce(...)` ya da `mapToDouble(...).sum()` yazsaydın ne olurdu?
4. `LocalDate.ofInstant(tx.createdAt(), zone)`: neden `ZoneId` gerekli? Sunucu UTC'de çalışıyorsa ne değişir?
5. (Full stack) Önyüzde tarih filtresini neden URL'de tuttun? Kullanıcı Türkiye dışındaysa "bugün" ve gün sınırları önyüzde ve backend'de tutarlı mı?

## 6. Denetim
PR merge edildikten sonra "SecureBank geçmiş gün denetimi (PR bazlı)" görevi çalıştırılır; sonuç Jira JOB-5'te ve bu belgenin sonunda.

### 6.1 İlk denetim (PR #21, `29ea792`): 🔧 Düzeltme gerekli · 8/10
Kriterlerin hepsi ✅. Karar tek bir para/tutarlılık bulgusu yüzünden 🔧. Düzeltme PR'ı: `gun-04/JOB-5-fix`.

| Bulgu | Ne yapıldı | Neden |
|---|---|---|
| **(Para)** Ekstre toplamları ve top 5 işlem durumuna bakmıyor: FAILED transfer "Giden"e giriyordu | `StatementService`: `posted = inRange.filter(COMPLETED)`; toplamlar ve top 5 `posted`'dan, liste `inRange` (hepsi, durumuyla). Mock `buildStatement` aynı kural. Testler: backend `failedVePendingIslemler…`, mock `statement.test.ts` | Müşteri hesabından çıkmamış parayı çıkmış sanmasın. Mock ile backend aynı sonucu vermeli |
| **(Bug, önyüz)** Geçersiz aralığa geçince `keepPreviousData` önceki aralığın rakamlarını gösteriyordu | Aralık hatasında toplamlar ve grid satırları gösterilmez; yeni aralık yüklenirken toplamlar soluk + `aria-busy`. Test: geçerli → geçersiz aralık, `total-incoming` kayboluyor | Kırmızı tarih alanının altında başka bir aralığın rakamları yanıltıcı |
| **(Test)** `makineIcinSabitKod` 5 koddan 3'ünü doğruluyordu | `ACCOUNT_CLOSED`, `DUPLICATE_ACCOUNT` eklendi | Kodlar önyüzle sözleşme (Gün 9 `ProblemDetail.code`) |
| Öneri: `AccountNotFoundException` ham girdiyi maskeliyor | `Account.canonicalIban(iban)` ile maskeleniyor + test | Log'larda tutarlı maske |
| Öneri: regex `2026-02-31`'i geçiriyor | `useDateRange` artık `IsoDateSchema` (`z.iso.date()`) + test | Backend `LocalDate.parse` ile aynı kural |
| Öneri: DataGrid `columns` her render'da yeni | `useMemo(…, [iban])` | MUI X önerisi |

Testler: backend 59, önyüz 88.

### 6.2 Düzeltme denetimi (PR #23, `201f485`): ✅ Merge'e hazır · 9.5/10
Üç bulgu ve üç öneri kapandı. Yeni öneriler Gün 5 fix PR'ında (`gun-05/JOB-6-fix`) uygulandı: toplam kartlarında
"Sadece tamamlanan işlemler" alt yazısı, geçersiz aralıkta grid'in hiç çizilmemesi ("Satır yok" ile hata yan yana
görünmesin), `Statement` record Javadoc'unda alanların farklı kümelerden geldiği. Yükleme sırasındaki `aria-busy`
testi eklenmedi (görsel durum; davranış testleri yeterli görüldü). **Gün 4 kapandı.**
