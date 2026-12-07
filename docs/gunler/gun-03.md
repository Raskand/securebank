# Gün 03 · Collections ve Generics (JOB-4)

> Jira: JOB-4 · 💻 Backend: JOB-29 · 🖥️ Önyüz: JOB-87 · Branch: `gun-03/JOB-4-collections-generics` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | `interface Repository<T, ID>`: `save`, `findById` (`Optional<T>`), `findAll`, `deleteById` | `repository/Repository.java` |
| 2 | `InMemoryAccountRepository`: `Map<String, Account>`, key = IBAN | `repository/InMemoryAccountRepository.java` (+ ortak taban `InMemoryRepository<T, ID>`) |
| 3 | `findByOwner(userId)` | `AccountRepository` / `InMemoryAccountRepository` |
| 4 | İşlemler en yeniden eskiye `Comparator` ile | `TransactionRepository.NEWEST_FIRST`, `InMemoryTransactionRepository.findByIban` |
| 5 | Aynı IBAN ile ikinci kayıt engelleniyor | `InMemoryAccountRepository.beforeSave` |
| FE-1 | Hesap kartı: maskeli IBAN, bakiye, para birimi, durum chip'i | `AccountSwitcher` (Gün 1'de kullanıcı isteğiyle seçici olarak yapıldı) |
| FE-2 | Para birimi bazında toplam bakiye | `BalanceSummary` + `GET /accounts/summary` |
| FE-3 | `useQuery`; loading (Skeleton), boş ve hata | `AccountsPage`, `BalanceSummary` |
| FE-4 | IBAN kopyalama (tam IBAN panoya, ekranda maskeli) | `useCopyIban` + kopyala düğmesi |
| FE-5 | Responsive grid; karttan detaya geçiş | Toplamlar grid'i (1/2/3 sütun), "Hesap detayı" düğmesi |

## 2. Backend

### 2.1 `Repository<T, ID>`
```java
public interface Repository<T, ID> {
    T save(T entity);
    Optional<T> findById(ID id);
    List<T> findAll();          // değiştirilemez liste
    boolean deleteById(ID id);  // silindiyse true
    default boolean existsById(ID id) { return findById(id).isPresent(); }
}
```
- **Generics:** aynı sözleşme `Repository<Account, String>` ve `Repository<Transaction, UUID>` için. `findById(UUID)` yerine yanlışlıkla
  IBAN string'i vermek **derleme hatası**. Spring Data `JpaRepository<T, ID>` (Gün 9) aynı fikir.
- **`Optional`:** "bulunamadı" tipin içinde; `null` dönseydi çağıran kontrolü unutabilirdi. Kullanım: `orElseThrow()`, `map`, `ifPresent`;
  `Optional.get()` kokudur (CLAUDE.md idiom listesi).
- **`default` metot** (Java 8): arayüze gövde; `existsById` her gerçekleştirmede tekrar yazılmıyor.
- **`List.copyOf`:** dönen liste değiştirilemez; çağıran `findAll().clear()` ile depoyu bozamaz (test var).

### 2.2 `InMemoryRepository<T, ID>` (ortak taban)
- Kimlik bir fonksiyonla çıkarılır: `super(Account::getIban)`, `super(Transaction::id)`. Generic kod somut tipi bilmeden çalışır.
- Parametre tipi `Function<? super T, ? extends ID>`: **PECS** (Producer Extends, Consumer Super). Fonksiyon T'yi *tüketir* (super),
  ID *üretir* (extends); `Function<Object, String>` gibi daha genel fonksiyonlar da kabul edilir.
- `LinkedHashMap`: ekleme sırası korunur, `findAll` deterministik. `HashMap`'te sıra tanımsızdır.
- `beforeSave` kancası: alt sınıf kural koyar (template method deseni).
- Thread-safe değil (bilerek): Gün 5'in konusu.

### 2.3 `InMemoryAccountRepository`: aynı IBAN engeli
Anahtar IBAN olduğu için `map.put` **sessizce üzerine yazar**: kontrol olmasa ikinci hesap ilkini yok ederdi.
Kural: map'te bu IBAN var **ve** kayıtlı hesabın `id`'si farklı → yeni bir hesaptır → `IllegalStateException` (mesajda maskeli IBAN).
Aynı `id` ile tekrar `save` = güncelleme (upsert), izinli. (Gün 4'te alan exception'ına dönüşecek.)

`findByOwner(UUID)`: sahibin hesapları ekleme sırasıyla.

### 2.4 `InMemoryTransactionRepository`: `Comparator`
```java
Comparator<Transaction> NEWEST_FIRST =
        Comparator.comparing(Transaction::createdAt).reversed().thenComparing(Transaction::id);
```
- `reversed()`: en yeni önce. `thenComparing(id)`: aynı anda oluşan iki işlem her çalıştırmada aynı sırada (deterministik; aksi hâlde
  sayfalamada bir işlem iki sayfada görünür, biri hiç görünmez).
- `findByIban`: gönderen **ya da** alıcı bu IBAN olan işlemler; `List.sort(NEWEST_FIRST)`. (Gün 4'te aynı iş Stream ile.)

### 2.5 Testler: 40 (Gün 2: 31)
| Sınıf | Test |
|---|---|
| `InMemoryAccountRepositoryTest` (7) | kaydet/bul, olmayan → `Optional.empty`, **aynı IBAN ile ikinci hesap engellenir ve ilki korunur**, aynı hesap tekrar kaydı = güncelleme, `findByOwner` sırası, silme, `findAll` değiştirilemez |
| `InMemoryTransactionRepositoryTest` (2) | IBAN'a göre en yeniden eskiye (ilgisiz işlem hariç), aynı anda oluşan işlemler deterministik |

## 3. Önyüz

### 3.1 Tasarım kararı: grid yerine hesap seçici (bilinçli sapma)
Kriter "hesap kartları + responsive grid" diyor. 2 Aralık'ta kullanıcı yan yana dizilmiş kartları istemedi: "TRY hesabı varsayılan gelsin,
aşağı ok ile USD/EUR açılsın, seçilen kartta kalsın". Bu yüzden:
- Hesap kartı = `AccountSwitcher` (maskeli IBAN, bakiye, para birimi ikonu ve adı, durum rozeti). "Durum chip'i" `StatusBadge`
  (MUI Chip'in kontrastı yetersizdi, aynı işlev).
- **Responsive grid** toplam bakiye kartlarında: `grid sm:grid-cols-2 lg:grid-cols-3`.
- **Karttan detaya geçiş**: kartta "Hesap detayı" düğmesi (`/accounts/:iban`).

### 3.2 Para birimi bazında toplam: hesabı backend yapar
- Önyüz tutar toplamaz (Gün 2 kuralı). Yeni uç: `GET /accounts/summary` → `[{ currency, total: Money, accountCount }]`.
  Gerçek backend'de `GROUP BY currency` + `SUM(balance)` (BigDecimal). Sahte backend'de `mocks/summary.ts` kuruş cinsinden BigInt toplar.
- Farklı para birimleri **asla** toplanmaz: her para birimi ayrı kart.
- `AccountSummarySchema` (zod), `AccountService.summary()` (Http + InMemory), `useAccountSummary` (query key `['accounts','summary']`).
- MSW'de `/accounts/summary` handler'ı `/accounts/:iban`'dan **önce** tanımlı; yoksa "summary" bir IBAN sanılır (Spring'de de path
  çakışmalarında daha spesifik eşleşme kazanır; MSW'de sıra belirler).

### 3.3 IBAN kopyalama
- `useCopyIban`: `navigator.clipboard.writeText(tamIban)` → "IBAN kopyalandı" bildirimi (EventBus `notify` → `NotificationCenter`);
  hata/destek yoksa "IBAN kopyalanamadı".
- Ekranda IBAN maskeli kalır; tam IBAN sadece panoya gider. Clipboard API güvenli bağlam (https/localhost) ve kullanıcı etkileşimi ister.
- Düğme: `aria-label="IBAN'ı kopyala"` + tooltip.

### 3.4 Durumlar
- Loading: hesap kartı ve toplamlar için Skeleton (`aria-busy`)
- Hata: ProblemDetail mesajı + "Tekrar dene" (Gün 1)
- Boş: "Henüz hesabın yok."; toplamlar boşsa bölüm boş kalır

### 3.5 Testler: 69 (Gün 2: 67)
`routes.test.tsx`: **toplamlar** (`Türk Lirası · 1 hesap`, `₺125.430,75`, `$3.200,00`); **IBAN kopyalama** (panoya tam IBAN,
bildirim görünür, ekranda tam IBAN yok). Önceki iki test seçili hesap kartı bölgesiyle (`within(region 'Seçili hesap')`) sınırlandı,
çünkü aynı tutar artık toplamlarda da görünüyor.

![Hesaplarım](../onyuz/img/gun-03-hesaplarim.png)

### 3.6 Gün 2 denetiminden taşınanlar
Gün 2 fix PR'ının (#19) denetimi ✅ 9/10 verdi, "Sonraki adım" iki küçük düzeltmeyi Gün 3'e bıraktı:
- **Idempotency parmak izi tüm gövdeyi kapsıyor** (`mocks/handlers.ts`): önce `description` dışarıdaydı; aynı anahtar farklı
  açıklamayla gelince ilk yanıt sessizce dönüyordu. Artık sabit anahtar sıralı bir nesne. Yeni test: sadece açıklama
  farklı → 422 `IDEMPOTENCY_KEY_REUSED`.
- **`stripMockWorker` mutlak yol kullanıyor** (`vite.config.ts`): `configResolved`'da `root + build.outDir`. Silme sonrası
  dosya hâlâ duruyorsa build **kırılır**; önlem sessizce boşa düşemez.
- 401 → refresh uçtan uca testi, denetimin önerisiyle Gün 5'teki çift gönderim testleriyle birlikte yazılacak.

## 4. Mülakat soruları (kendine sor)
1. `Optional.get()` neden kokudur? `orElseThrow()` ile farkı ne? `Optional`'ı alan (field) ya da parametre olarak kullanmak neden önerilmez?
2. `HashMap`, `LinkedHashMap`, `TreeMap` farkı? Hangisi sırayı korur, hangisi sıralar? `ConcurrentHashMap` ne zaman?
3. `Function<? super T, ? extends ID>`: PECS'i bir örnekle anlat.
4. `List.of`, `List.copyOf`, `Collections.unmodifiableList` farkı? Hangisi kaynağı yansıtır (view), hangisi kopyalar?
5. (Full stack) Toplam bakiyeyi önyüzde hesaplamak yerine neden backend'den istedik? Farklı para birimlerini tek bir "toplam varlık" olarak göstermek isteseydin (kur çevrimi) bu hesap nerede ve hangi kurla yapılmalı?

## 5. Denetim
PR merge edildikten sonra "SecureBank geçmiş gün denetimi (PR bazlı)" görevi çalıştırılır; sonuç Jira JOB-4'te ve bu belgenin sonunda.
