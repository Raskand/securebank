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
public ve ikisi de onu kullanıyor. `default` yok: yeni bir `AccountStatus` eklenirse derleyici burayı kırar.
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
PR merge edildikten sonra "SecureBank geçmiş gün denetimi (PR bazlı)" görevi çalıştırılır; sonuç Jira JOB-8'de ve bu belgenin sonunda.
