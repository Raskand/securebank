# Gün 05 ⭐ · Concurrency ve JVM (JOB-6)

> Jira: JOB-6 · 💻 Backend: JOB-35 · 🖥️ Önyüz: JOB-89 · Branch: `gun-05/JOB-6-concurrency` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)

| Doğrulama hatası | Onay | Dekont |
|---|---|---|
| ![](../onyuz/img/gun-05-transfer-dogrulama.png) | ![](../onyuz/img/gun-05-transfer-onay.png) | ![](../onyuz/img/gun-05-dekont.png) |

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | `ExecutorService` ile 100 thread aynı hesaptan çekiyor; kilitsizde yanlış bakiye | `ConcurrencyExperiment.withdrawConcurrently` + `main` (1a) |
| 2 | Hesap başına `ReentrantLock` ile düzeltildi | `AccountLocks` + `ConcurrentTransferService` |
| 3 | A→B ve B→A ile deadlock üretildi (jstack çıktısı / açıklaması) | `ConcurrencyExperiment.naiveDeadlock` + `DeadlockDetector` (ThreadMXBean) |
| 4 | Kilitler sıralı alınarak (küçük IBAN önce) çözüldü | `AccountLocks.withBothLocks` |
| 5 | README'de "Concurrency deneyi" bölümü | `README.md` → "Concurrency deneyi (Gün 5)" (gerçek çıktı ile) |
| FE-1 | RHF + Zod: TR IBAN, tutar > 0, tutar ≤ bakiye, FROZEN seçilemez | `features/transfer/transferFormSchema.ts`, `pages/TransferPage.tsx` |
| FE-2 | Onay dialog'u (özet) → Onayla | `TransferConfirmDialog.tsx` |
| FE-3 | Çift gönderim koruması: disabled + spinner; form başına `crypto.randomUUID()` key | `useCreateTransfer.ts` (`useIdempotencyKey`), `inFlight` ref |
| FE-4 | `COMPLETED` → dekont, `PENDING_OTP` → OTP | `TransferPage` `confirm()`; `TransferReceiptPage`, `TransferOtpPage` |
| FE-5 | Hata mesajları `ProblemDetail`'dan | `toTransferResult` + `FAILURE` eşlemesi + `transferErrorMessage` |

## 2. Backend

### 2.1 Deney çıktısı (bu makinede, 2 çekirdek)
```
1a) Kilitsiz  : beklenen 0.00 TRY, gerçek 28350.00 TRY
1b) Kilitli   : beklenen 0.00 TRY, gerçek 0.00 TRY
2)  from→to sırasıyla kilit, A→B + B→A:
    "transfer-A→B" WAITING bekliyor: ReentrantLock$NonfairSync@16b4a017 · sahibi: "transfer-B→A"
    "transfer-B→A" WAITING bekliyor: ReentrantLock$NonfairSync@424c0bc4 · sahibi: "transfer-A→B"
3)  IBAN sırasıyla kilit, 2×10.000 ters yönlü transfer bitti mi? true
```

### 2.2 Yarış durumu: neden 28.350 TL kayboldu?
`Account.withdraw` üç adımdır: bakiyeyi **oku**, yeterli mi **kontrol et**, yeni bakiyeyi **yaz**. İki thread aynı anda
1.000 TL okur, ikisi de 999 yazar: iki çekim yapıldı, bakiye bir kez düştü (*lost update*). `Money` immutable olsa da
`balance` alanına atama atomik bir "oku-değiştir-yaz" değildir. Ayrıca `balance` `volatile` değil: bir thread'in yazdığını
diğeri hiç görmeyebilir (görünürlük sorunu).

### 2.3 `AccountLocks` ve `ConcurrentTransferService`
- Hesap başına bir `ReentrantLock`, `ConcurrentHashMap.computeIfAbsent` ile (düz `HashMap` + "yoksa koy" iki thread'e iki
  ayrı kilit verebilirdi; kilit hiçbir şeyi korumazdı).
- **Kilit `Account` içinde değil:** Gün 10'da hesap her istekte DB'den yeni nesne olarak gelecek; nesnedeki kilit iki
  isteği korumaz. Bu ayrım, kilidin yerinin DB'ye taşınacağını da açıkça gösteriyor.
- `lock()` → `try { ... } finally { unlock(); }`: iş kuralı exception fırlatsa da kilit bırakılır (test: yetersiz bakiye
  exception'ından sonra ikinci çekim beklemeden çalışıyor).
- `TransferService` (iş kuralları) değişmedi; `ConcurrentTransferService` onu kilitler altında çağırıyor (decorator).
  Okuma (`balanceOf`) da kilit altında: yarım yazmayı değil son tutarlı değeri görmek için.
- **Neden `synchronized` değil?** İkisi de çalışırdı. `ReentrantLock` kriterde istenen; ayrıca `tryLock(timeout)`,
  `lockInterruptibly()` ve adil (fair) kilit seçenekleri var. Deadlock deneyini temizleyebilmemiz `lockInterruptibly` sayesinde.

### 2.4 Deadlock ve sıralı kilit
- Yanlış sıra: "önce gönderen, sonra alıcı". A→B A'yı tutar B'yi bekler; B→A B'yi tutar A'yı bekler. Coffman'ın dört
  koşulunun dördü de var (karşılıklı dışlama, tut-ve-bekle, zorla alınamama, **döngüsel bekleme**).
- Deney deterministik: `CyclicBarrier` iki thread'in de ilk kilidi aldığından emin olur, deadlock her seferinde oluşur.
- Tespit: `ThreadMXBean.findDeadlockedThreads()` (`ReentrantLock` gibi ownable synchronizer'ları da kapsar;
  `findMonitorDeadlockedThreads` sadece `synchronized`'ı görür). jstack ile nasıl görüleceği README'de.
- Çözüm: kilitler her zaman **küçük IBAN önce**. Döngüsel bekleme koşulu ortadan kalkar. Aynı hesap → tek kilit
  (aksi halde iki kez `lock`/`unlock`).

### 2.5 Testler: 63 (+6)
- 100 thread kilitli çekim → bakiye tam 0.
- Exception sonrası kilit bırakılıyor.
- Yanlış sıra → ThreadMXBean iki thread'i raporluyor; deney sonrası JVM temiz.
- Sıralı kilit ters yönlü yükte bitiyor; **toplam para korunuyor** (A+B = 2.000).
- Aynı hesaba transfer → `SAME_ACCOUNT`, tek kilit.
- **Kasıtlı olarak test EDİLMEYEN:** "kilitsiz sürüm yanlış sonuç verir". Yarış olasılıksaldır; tek çekirdekli bir CI
  makinesinde şans eseri doğru çıkıp testi rastgele kırabilir (flaky). Onu deney gösteriyor.

### 2.6 Gün 10'a not
`ReentrantLock` sadece bu JVM içinde geçerli. 2 instance ya da DB'den gelen yeni nesneler → kilit işe yaramaz. Orada:
`SELECT ... FOR UPDATE` (pessimistic) / `@Version` (optimistic). **Sıralı kilit kuralı aynen geçerli:** `FOR UPDATE`
satırları da IBAN (ya da id) sırasıyla kilitlenmeli, yoksa DB deadlock'u alırsın.

## 3. Önyüz

### 3.1 Form (React Hook Form + Zod)
- Şema hesap listesine bağlı (`buildTransferFormSchema(accounts)`): "tutar ≤ bakiye" ve "bloke hesap" için gerekli.
  Bu kurallar **kullanıcı deneyimi** içindir; asıl kontrol backend'de (bakiye bu arada değişebilir, istemci atlatılabilir).
- **Tutar karşılaştırması BigInt kuruş ile** (`domain/decimal.ts`): `number` ile `0.1 + 0.2 !== 0.3` ve 2^53 üstü
  tutarlar kesinlik kaybeder. Sınır testi: bakiye 125.430,75 → 125.430,76 reddedilir, 125.430,75 kabul edilir.
- Kullanıcı Türkçe yazar: `1.250,50`, `1250,5`, `1250.50` hepsi `"1250.50"` olur. `12.345,6.7` gibi bozuk girdiler
  reddedilir (yazdığım ilk sürüm noktaları körlemesine silip bunu `12345.67` yapıyordu; birim testi yakaladı).
- IBAN: boşluk/küçük harf kabul, TR + 24 hane. FROZEN/CLOSED hesaplar listede **disabled** ("Bloke"), ayrıca şemada da reddediliyor.
- Varsayılan gönderen: `?hesap=<id>` (Hesaplarım ve hesap detayındaki "Para gönder" bunu gönderiyor; Gün 3 denetiminin
  önerisiyle URL'de IBAN değil **id**), yoksa ilk aktif hesap.
- `useWatch` (`form.watch` değil): React Compiler `watch`'ı memoize edemez, lint uyarıyordu.

### 3.2 Onay ve çift gönderim
- "Devam et" → doğrulama → **onay dialog'u** (maskeli IBAN'lar, formatlanmış tutar, açıklama) → "Onayla".
- Gönderim sürerken: "Onayla" disabled + spinner + "Gönderiliyor…", dialog kapatılamaz, "Devam et" de disabled.
- **İki katmanlı kilit:** `mutation.isPending` state'tir, React'in bir sonraki render'ında güncellenir. Aynı "tick"teki
  iki tıklama ikisi de `false` görebilir. Bu yüzden ayrıca senkron bir `useRef` kilidi (`inFlight`). Test: `dblClick` → tek POST.
- Üçüncü katman backend: aynı idempotency key ile ikinci istek para göndermez.

### 3.3 Idempotency key: içeriğe bağlı
- Kriter "form başına bir anahtar" diyor. Ama sabit anahtar şu senaryoda bozulur: kullanıcı tutarı yanlış girip hata alır,
  düzeltip tekrar gönderir → aynı anahtar + farklı gövde → backend 422 `IDEMPOTENCY_KEY_REUSED` (Gün 2'de biz öyle tasarladık).
- Çözüm (`useIdempotencyKey`): anahtar gönderilen içeriğin parmak iziyle eşleşir. **Aynı içerik** (ağ hatası sonrası
  tekrar, çift tıklama) → aynı anahtar; **içerik değişti** → yeni `crypto.randomUUID()`. İkisi de testli.
- `crypto.randomUUID()`: tahmin edilemez. Sıralı/tahmin edilebilir anahtar başkasının yanıtını almaya kapı açar
  (Gün 2 denetimindeki `(user_id, key)` notu).

### 3.4 Sonuç ve hatalar
- `toTransferResult` (Gün 2 adaptörü): `201` → `SUCCESS`; `4xx + code ∈ FailureReason` → `FAILED`; diğerleri fırlatılır.
- `SUCCESS` → `transfer.status`'a exhaustive switch: `COMPLETED` → dekont, `PENDING_OTP` → OTP, `FAILED` → mesaj.
- `FAILED` → `FAILURE[reason]` (`satisfies Record<FailureReason, …>`): ilgili alana `setError` (ProblemDetail `detail`'ı)
  + üstte özet. Ör. 409 `INSUFFICIENT_BALANCE` → tutar alanı.
- Teknik hatalar (`transferErrorMessage`): 422 `IDEMPOTENCY_KEY_REUSED`, 429, 403 için özel metin; diğerleri
  `ProblemDetail.detail/title`. 401 burada görünmez: interceptor refresh dener (Gün 2).
- Başarıda `invalidateQueries(accountKeys.all)`: bakiye, toplamlar, ekstre tazelenir.
- Mutation'larda otomatik retry yok (`retry: false`, Gün 1'den): para gönderen istek kendiliğinden tekrar edilmez.

### 3.5 Dekont ve OTP ekranları
`GET /transfers/{id}` ile özet (maskeli). OTP doğrulaması Gün 17'de; bugünkü ekran yönlendirmenin hedefi ve bilgi.

### 3.6 Testler: 123 (+38)
- `pages/TransferPage.test.tsx` (14): form **HTTP modunda** MSW'ye gidiyor (`createHttpTestContainer`), yani sözleşme
  (ProblemDetail, Idempotency-Key, 201/409/429/503) uçtan uca sınanıyor. Bloke hesap disabled, `?hesap=` ön seçimi,
  5 doğrulama senaryosu, sınır değer, dekont, OTP, çift tıklama, 409, 429, aynı içerik aynı anahtar, değişen içerik yeni anahtar.
- `domain/decimal.test.ts`: kuruş dönüşümü (2^53 üstü dahil), Türkçe tutar ayrıştırma.

### 3.7 Gün 2'den taşınan: 401 → refresh uçtan uca testi
Gün 2 ve 3 denetimleri bunu "Gün 5'teki çift gönderim testleriyle birlikte" yazmayı önerdi. Bugün yazılmadı: MSW'deki
`requireAuth` her `Bearer` token'ı kabul ediyor, "süresi dolmuş token" senaryosu için önce geçerli token kümesi gerekiyor.
Bu, Mockito ↔ MSW `server.use` stub karşılaştırmasının konusu olan **Gün 6**'ya taşındı.

## 4. Mülakat soruları (kendine sor)
1. `balance` alanını `volatile` yapsaydık 1a'daki kayıp para düzelir miydi? Neden? `AtomicReference<Money>` + `compareAndSet` ile kilitsiz bir çözüm nasıl olurdu?
2. `ReentrantLock` ile `synchronized` farkları? "Reentrant" ne demek; bu kodda nerede işimize yarıyor?
3. Deadlock'un dört koşulu nedir? Sıralı kilit hangisini kırıyor? `tryLock(timeout)` ile çözmek hangisini kırar ve yan etkisi ne?
4. Uygulama iki instance'a ölçeklenince `AccountLocks` neden işe yaramaz? Gün 10'da `FOR UPDATE` ile aynı deadlock nasıl oluşur ve nasıl önlenir?
5. (Full stack) Kullanıcı "Onayla"ya bastı, istek backend'e ulaştı ve para gitti ama yanıt ağda kayboldu. Önyüz ne gösterir, kullanıcı tekrar denediğinde ne olur? Idempotency key olmasaydı?

## 5. Denetim
PR merge edildikten sonra "SecureBank geçmiş gün denetimi (PR bazlı)" görevi çalıştırılır; sonuç Jira JOB-6'da ve bu belgenin sonunda.
