# Gün 07 🎯 · Değerlendirme #1: 1. hafta review ve refactor (JOB-8)

> Jira: JOB-8 · 💻 Backend: JOB-42 · 🖥️ Önyüz: JOB-91 · Branch: `gun-07/JOB-8-hafta1-review` · Yazan: Claude (8 Aralık akşamı)
>
> Değerlendirme günü: **yeni özellik yok**, kalite ve tutarlılık (CLAUDE.md: "refactor ve README odaklı incele").

## 0. Bugünün Jira taskları ve kim yaptı

| Task | İçerik | Durum |
|---|---|---|
| JOB-40 🔁 Tekrar (09:00–13:00) | 1–6. gün soruları | **Senin işin.** Jira'da sonuç yok; aşağıdaki §1 listesi tekrar için kullanılabilir |
| JOB-41 🎤 Yapay mülakat #1 (14:00–15:30) | Core Java, concurrency, test | **Senin işin.** Sonuç JOB-41/JOB-106'ya henüz yazılmamış |
| **JOB-42 💻 Proje review ve refactor** | Zayıf konular listesi, 2+ refactor, testler yeşil, README "1. Hafta" | ✅ bu PR (§1, §2) |
| JOB-43 ⚛️ React kursu | Udemy | **Senin işin** |
| **JOB-91 🖥️ Önyüz review ve refactor** | Ortak bileşenler, klasör yapısı, lint/tsc, a11y, README "Önyüz" | ✅ bu PR (§3) |

## 1. Zayıf konular listesi (JOB-42, 1. adım)
Mülakat #1 sonucu Jira'ya yazılmadığı için liste, **1–6. gün denetimlerinin yakaladığı hatalardan** çıkarıldı.
Kodu Claude yazdı; bunlar "kodda yapılan hata" değil, **mülakatta anlatabilmen gereken** konular. Mülakat sonucu
JOB-41'e yazılınca bu listeye eklenmeli.

| # | Konu | Neden zayıf nokta | Nerede öğrenilir |
|---|---|---|---|
| 1 | **Durum ile toplam ilişkisi** | FAILED/PENDING işlem toplama girdi (Gün 4 🔧) | `StatementService`, `gun-04.md` §6.1 |
| 2 | **Idempotency key yaşam döngüsü** | Anahtar içeriğe bağlıydı → belirsiz sonuçta çift transfer riski (Gün 5 🔧) | `useCreateTransfer.ts`, `gun-05.md` §5.2 |
| 3 | **Belirsiz sonuç (timeout/5xx) ne demek** | "Hata = işlem olmadı" varsayımı yanlış | `isUncertain`, `gun-05.md` |
| 4 | **İşlem sırası ve atomiklik** | Alıcı kontrolü para çekildikten sonraydı (Gün 6) | `AccountTransferService`, `TransferValidator` |
| 5 | **happens-before, `volatile`, lost update** | Kilitsiz deneyde 28.350 TL kayboldu | `gun-05.md` §2.2, README "Concurrency deneyi" |
| 6 | **Deadlock'un 4 koşulu, sıralı kilit** | Gün 10'da `FOR UPDATE` ile aynı sorun DB'de çıkacak | `AccountLocks` |
| 7 | **Mock / stub / spy farkı; strict stubs** | Test adı ile sınadığı şey örtüşmüyordu (Gün 6 parametreli test) | `AccountTransferServiceTest`, README tablosu |
| 8 | **`Optional` idiomları** | `get()` yerine `orElseThrow`, `map`, `ifPresent` | `TransferService` (bu PR) |
| 9 | **String sayıların sıralanması** | Alfabetik sıralama "9 > 14" der | `compareDecimal` |
| 10 | **Tarayıcı deposunda gizlilik** | sessionStorage'da düz metin IBAN, çıkışta temizlenmiyordu (Gün 6) | `pendingTransferStore.ts` |

## 2. Backend refactor (JOB-42)

### 2.1 `TransferValidator`: transfer kuralları tek yerde
**Sorun:** Aynı kurallar iki serviste ayrı ayrı yazılmıştı. `TransferService` (Gün 2) ihlalde `TransferResult.Failed`
döndürüyor, `AccountTransferService` (Gün 6) exception fırlatıyordu. Sıraları da farklılaşmaya başlamıştı (biri önce
"aynı hesap", diğeri önce "tutar"). Yarın "günlük limit" kuralı gelse iki yere yazılacaktı.

**Çözüm:** `transfer/TransferValidator` (durumsuz, thread-safe) + `TransferViolation(reason, message)`.
- `validateRequest(fromIban, toIban, amount)`: sadece istek verisi (aynı hesap kanonik IBAN ile, tutar > 0). Depo gerekmez.
- `validate(from, to, amount)`: önce `validateRequest`, sonra para birimi → hesap durumu → bakiye. **İlk ihlal döner.**
- Servisler sadece ihlali kendi diline çevirir: `TransferService` → `Failed`; `AccountTransferService.toException` →
  `IllegalArgumentException` / `InsufficientBalanceException` / bloke-kapalı exception'ı.
- `Optional.get()` yerine `orElseThrow()` / `ifPresent` (CLAUDE.md idiom listesi).

**Davranış değişmedi, kanıtı:** `TransferServiceTest` ve `AccountTransferServiceTest` (12 Mockito testi) **hiç
değiştirilmeden** geçiyor. Yeni `TransferValidatorTest` (8 test): her kural, kuralların sırası (tutar sıfır + alıcı
bloke → INVALID_AMOUNT; bloke + bakiye aşımı → ACCOUNT_NOT_ACTIVE), doğrulamanın hesapları değiştirmediği.

### 2.2 `Account.requireActive()`: durum `switch`'i tek yerde
Aynı "ACTIVE → geç, FROZEN → `AccountFrozenException`, CLOSED → `AccountClosedException`" `switch`'i hem
`Account.requireValid` hem `AccountTransferService.requireCanReceive` içinde vardı. Artık `Account.requireActive()`
public ve ikisi de onu kullanıyor. ~~`default` yok: yeni bir `AccountStatus` eklenirse derleyici burayı kırar.~~
**Yanlış iddia, §8.1'de düzeltildi:** switch *statement* enum'da exhaustive kontrol edilmez.
"Hangi hesap neden kapalı" bilgisini `Account` biliyor; servis artık bunu tekrar yazmıyor.

### 2.3 Testler: backend 74 (+8), CI'da +12 Mockito

## 3. Önyüz review ve refactor (JOB-91)

### 3.1 Ortak bileşenler (`shared/ui/`)
| Bileşen | Neyin yerine | Kural (tek yerde) |
|---|---|---|
| `MoneyText` | 13 yerde `formatMoney` + elle `tabular-nums`, `+`/`−`, renk | İşaret METİN (tutar negatife çevrilmez); yönde ekran okuyucuya "Gelen ₺…"; number aritmetiği yok |
| `IbanText` | 11 yerde `maskIban` + `font-mono` + kopyala düğmesi | Ekranda HER ZAMAN maskeli, kopyalanınca tam (güvenlik kuralı tek yerde) |
| `StatusChip` | `StatusBadge` (sadece hesap), grid'de düz metin, dekontta ham enum | Hesap + işlem + transfer durumlarının hepsi; `satisfies Record<Status, …>` ile yeni durum derlemeyi kırar; renk + yazılı etiket |
| `PageHeader` | Hesaplarım, Para Transferi ve iskelet sayfalarında (Giriş, Kayıt, Yönetim) elle `h1` | Tek `h1`, opsiyonel açıklama, eylemler, geri linki. Dekont, OTP ve hesap detayında başlık kartın içinde (tasarım gereği) kaldı; orada da tek `h1` var |
| `ErrorState` | Sayfalarda kopyalanmış `Alert` + "Tekrar dene" | `role="alert"`, mesaj ProblemDetail'den; uygulama hatası değilse teknik ayrıntı gösterilmez |
| `EmptyState` | "Henüz hesabın yok." düz `<p>` | Boş ≠ hata: `role="alert"` yok |

`formatMoney` sadece metin gereken yerlerde kaldı (ör. form yardım metni `helperText`), JSX'te hep `MoneyText`.
Durum etiketleri `shared/lib/status.ts`'e ayrıldı: React Fast Refresh, bileşen dosyasından sabit export edilmesine izin vermiyor.

### 3.2 Feature-based klasör yapısı
- `components/` → `shared/ui/` (BrandLogo, PagePlaceholder, ResourceNotFound) ve `shared/system/` (SessionWatcher,
  NotificationCenter, AvailabilityBanner); `navItems` → `layouts/` (layout yapılandırması).
- `lib/` → `shared/lib/`; `features/accounts/useCopyIban` → `shared/lib/` (IbanText kullanıyor, artık ortak).
- Taşıma bir script ile yapıldı: her relative import (statik, dinamik `import()`, `vi.mock`) hedef dosyaya göre yeniden
  hesaplandı; 14 dosya taşındı, 23 dosyada import güncellendi, ardından `tsc` temiz.
- Bağımlılık yönü: `pages` → `features` → `shared` / `domain` / `services`. `shared` hiçbir feature'ı import etmiyor.
- Path alias (`@/`) eklenmedi: tüm import'ları değiştirip diff'i okunmaz yapardı; ayrı bir PR'a değer.

### 3.3 Erişilebilirlik
- **Sadece klavye ile transfer testi** (yeni): hesabı ok tuşlarıyla seç → Tab → IBAN → Tab → tutar → Enter (örtük
  form gönderimi) → onay dialog'unda Tab (odak dialog dışına çıkmıyor) → Enter → dekont. Ayrıca Escape dialog'u kapatıyor.
- Mevcut: form alanlarında görünür label (MUI `TextField label`), ikon düğmelerde `aria-label`, carousel/grid'de ARIA.
- Her sayfada tek `h1` (`PageHeader` ya da kart içi başlık); `StatusChip` ve `MoneyText` ile renk tek başına anlam taşımıyor.

### 3.4 `lint` ve `tsc --noEmit` temiz · Testler: önyüz 157 (+15) · coverage %91
Coverage kapsamı `components` → `shared` olarak güncellendi (yoksa taşınan bileşenler ölçülmüyordu).

## 4. Gün 6 fix denetiminden taşınanlar (JOB-7, PR #26, ✅ 9/10)
| Bulgu | Ne yapıldı |
|---|---|
| `onValid`'de özet hesaplanamazsa (güvensiz bağlam) hata yutuluyordu | `try/catch` → "Transfer hazırlanamadı" banner'ı + test (`crypto.subtle.digest` reddediyor) |
| `clearClientSession` çağrı noktaları test edilmemişti | `shared/system/sessionCleanup.test.tsx`: `session:expired` olayı ve "Çıkış yap" → kayıt siliniyor |
| Öneri: özet tuzsuz | Tuz = aynı kayıttaki rastgele idempotency anahtarı (`sha256(key:json)`). Özet artık sadece belirsiz kayıt varken ve onun anahtarıyla hesaplanıyor |
| Öneri: CI regex'i `=======` Markdown başlığıyla çakışabilir | Sadece `<<<<<<<` / `>>>>>>>` |

## 5. README
- "1. Hafta: Neler yapıldı": gün gün tablo, PR'lar ve son denetim puanları, sayılar, haftanın 5 dersi.
- "Önyüz": çalıştırma komutları, klasör yapısı ve bağımlılık kuralı, ekran listesi, erişilebilirlik notları.

## 6. Açık PR notu
`ui-refactors` (#28: Hesaplarım sadeleştirme + Piyasalar) henüz merge edilmedi; bu PR main'den açıldı. #28 merge
edilecekse main ile güncellenip yeni ortak bileşenlere (`PageHeader`, `ErrorState`, `MoneyText`) geçirilmeli.

## 7. Mülakat soruları (kendine sor)
1. `TransferValidator`'ı Spring'de `@Component` yapıp iki servise enjekte edeceksin. Durumsuz olması neden önemli? Singleton scope'ta durum tutsaydı ne olurdu?
2. Kuralları "ilk ihlal döner" yerine "tüm ihlalleri topla" şeklinde yazsaydın (form validasyonu gibi) API yanıtı nasıl değişirdi? Bankacılıkta hangisi daha doğru?
3. Refactor'un davranışı değiştirmediğini nasıl kanıtlarsın? (Testleri değiştirmeden geçirmek, characterization test.)
4. (Önyüz) `MoneyText` neden `formatMoney` fonksiyonunu sarmalıyor da her yerde doğrudan fonksiyon çağrılmıyor? Tasarım sistemi bileşeni ile yardımcı fonksiyon arasındaki fark ne?
5. (Full stack) Feature-based klasör yapısının backend karşılığı nedir (package-by-feature vs package-by-layer)? Bu projede backend hangisini kullanıyor?

## 8. Denetim

### 8.0 Not: yanlış SHA
Denetim görevine ilk çalıştırmada SHA'yı merge yanıtını görmeden yazdım (`1b0d0de`, böyle bir commit yok). Hemen doğru
SHA (`ce17890`) ile ikinci kez çalıştırıldı; iki koşu da squash commit'i buldu ve aynı sonuca vardı (JOB-8'de iki yorum).
Ders: SHA'yı merge API'sinin yanıtından al, sonra gönder.

### 8.1 Denetim (PR #29, `ce17890`): 🔧 Düzeltme gerekli · 8/10
Kriterler: backend 1–3 ✅; FE-1, FE-3, FE-5 ✅; FE-2 🟡 (shared → feature import), FE-4 🟡 (MoneyText aria-label).
Karar 🔧'in sebebi para akışında bir fail-open. Düzeltme PR'ı: `gun-07/JOB-8-fix`.

| Bulgu | Ne yapıldı | Neden |
|---|---|---|
| **(Para)** Belirsiz sonuçta özet hesaplanamazsa `settle('uncertain', undefined)` kaydı **kesin sonuç gibi** siliyordu → sonraki gönderim yeni anahtarla, ilk istek işlendiyse çift transfer. Bu PR'daki tuzlama değişikliğiyle geldi | `settle` belirsiz sonuçta anahtarı **her koşulda** korur; özet yoksa `null` yazılır ve onay dialog'u her isteği "farklı" sayıp uyarır (güvenli taraf). Test: 504 + `crypto.subtle.digest` reddediyor → kayıtta anahtar var, özet `null`; ikinci gönderim aynı anahtarla, dialog uyarıyor | Belirsizlikte hata durumu da güvenli tarafta kalmalı (fail-closed), projenin kendi ilkesi |
| **(Gizli bug)** `requireActive()` switch *statement*: Java 21'de enum üzerindeki pattern'sız switch statement için exhaustiveness zorunlu değil (JLS 14.11.2). `SUSPENDED` eklenseydi sessizce derlenir, hiçbir şey fırlatmazdı. Javadoc'taki "derleyici kırar" iddiası yanlıştı (Gün 4'ten beri) | `Account.inactivity()`: switch **expression** (`Optional<BankingException>`); `requireActive()` onu kullanıyor. Test: aktif → boş, bloke/kapalı → doğru tür. Gün 4 ve Gün 7 belgelerindeki iddia düzeltildi | Expression her sabiti karşılamak zorunda; derleyici gerçekten kırar |
| **(Mimari)** `shared/lib/clearClientSession` bir feature'ı import ediyordu; README'deki kural bozuktu | Bağımlılık tersine çevrildi: `shared/lib/sessionCleanup.ts` (`registerSessionCleanup` / `runSessionCleanups`); transfer özelliği kendi temizliğini kaydediyor. ESLint `no-restricted-imports`: `src/shared/**` feature, sayfa ya da layout import ederse hata (geçici ihlalle denendi, kural çalışıyor). Testler: biri hata verse de diğer kancalar çalışıyor, kaydı geri alınan çalışmıyor | Haftanın 5. dersi: kural elle değil makineyle korunur |
| **(A11y)** `MoneyText`'te `aria-label` rolsüz `<span>` üzerindeydi (ARIA 1.2'de geçersiz; NVDA/VoiceOver okumaz) | Yön adı görünmez **metin** (`sr-only` "Gelen "), işaret `aria-hidden`. Testler `aria-label`'a değil, ekran okuyucunun okuyacağı metne bakıyor | jsdom'daki `getByLabelText` yanıltıcı yeşildi |
| **(Idiom)** `AccountTransferService` validator'ı alanda `new`'liyordu | Dördüncü constructor parametresi (üç parametreli constructor varsayılanla ona devrediyor) | Gün 9'da `@Component` enjeksiyonu, testte değiştirilebilirlik |
| **(Idiom)** `isPresent()` + `orElseThrow()` = `get()`'in kibar hâli | `validate(...).map(v -> Failed).orElseGet(() -> execute(...))` | Zayıf konular listesinin 8. maddesi |
| **(Davranış)** Refactor iki uç durumda davranışı değiştirmişti: iki hesap da kapalıyken artık gönderenin exception'ı fırlıyordu | `ACCOUNT_NOT_ACTIVE` → `to.inactivity().or(from::inactivity)`: önce **alıcı**, refactor öncesi gibi. Characterization test: iki hesap bloke → alıcının exception'ı. Diğer fark (aynı hesap + sıfır tutar → mesaj "Aynı hesaba…") bilinçli: tür aynı, sadece mesaj | "Testler değişmeden geçti" kanıtı, testlerin kapsamadığı uç durumları yakalayamaz |
| `toException` ulaşılamaz `IllegalStateException` yield ediyordu | `inactivity()` exception'ı fırlatmadan döndürüyor; `orElseThrow` sadece "iki hesap da aktif" (imkânsız) durum için | Yan etkiyle fırlatma yerine açık akış |
| Javadoc'ta import'u kaldırılmış sınıflara `{@link}` | Tam nitelikli `@throws` | `javadoc -Xdoclint` |
| `BalanceSummary`'de JSX'te `formatMoney` kalmıştı | `MoneyText` | "JSX'te hep MoneyText" kuralı |
| Öneri: `IbanText` düğmeleri aynı adda | `aria-label="IBAN'ı kopyala: TR33 **** … 1326"` | Birden çok hesap listelenince ayırt edilebilsin |
| Öneri: gönderen bloke/kapalı validator testi yok | `TransferValidatorTest.gonderenBlokeVeKapali` | Kural tablosu tam |
| Stil: çift boş satırlar | Temizlendi | |

Testler: backend 76 (+2) + 13 Mockito (CI), önyüz 160 (+3), coverage %91.

### 8.2 Fix denetimi (PR #30, `da49078`): ✅ Merge'e hazır · 9/10
Tüm kriterler ✅. Belirsiz sonuçta anahtarın her koşulda korunması, switch expression'a geçiş ve katman kuralının
lint ile korunması "doğru düzeltme" olarak işaretlendi. Gün 7 kapandı (🔧 8 → ✅ 9).

Kalan küçük öneriler (Gün 8'e taşındı, merge'i engellemiyor):
- `registerSessionCleanup(clearUncertainTransfer)` modül yüklenirken yan etki olarak çalışıyor; modül hiç import
  edilmezse kayıt olmaz. Kayıt, uygulama giriş noktasına (`main.tsx` → `registerCleanups.ts`) taşınmalı.
- `shared/lib/sessionCleanup.test.ts` ile `shared/system/sessionCleanup.test.tsx` aynı adı taşıyor; birinin adı
  değişmeli (ör. `sessionCleanupRegistry.test.ts`).

Mülakat soruları (cevapları Gün 8'de): lambda içinde checked exception fırlatılabilir mi; Spring birden fazla
constructor'da hangisini seçer; aynı idempotency key farklı gövdeyle gelirse backend ne yapmalı.
