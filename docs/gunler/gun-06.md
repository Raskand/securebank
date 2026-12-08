# Gün 06 ⭐ · Unit test: mock, spy, stub (JOB-7)

> Jira: JOB-7 · 💻 Backend: JOB-38 · 🖥️ Önyüz: JOB-90 · Branch: `gun-06/JOB-7-unit-test` · Yazan: Claude (8 Aralık, eksik günlerin tamamlanması)

Mockito ↔ Vitest karşılaştırma tablosu: [README → "Test: mock, stub, spy (Gün 6)"](../../README.md#test-mock-stub-spy-gün-6)

## 1. Kabul kriterleri

| # | Kriter | Nerede |
|---|---|---|
| 1 | `pom.xml`: JUnit 5, Mockito, JaCoCo | `backend/pom.xml` (Mockito BOM 5.18.0, `mockito-junit-jupiter`, JaCoCo 0.8.13) |
| 2 | **Mock:** `AccountRepository` mock + `verify(repo, times(2)).save(any())` | `AccountTransferServiceTest.Basarili.bakiyelerDegisirIkiHesapKaydedilirMock` |
| 3 | **Stub:** `when(repo.findById(...)).thenReturn(Optional.of(...))` | `stubBothAccounts()`, `aliciHesapYok`, `farkliParaBirimi` |
| 4 | **Spy:** `AuditService` spy; gerçek metot çalışıyor, çağrı doğrulanıyor | `auditSpyGercekMetotCalisirVeCagriDogrulanir` |
| 5 | **ArgumentCaptor** ile kaydedilen `Transaction` | `kaydedilenTransactionArgumentCaptorIleDogrulanir` |
| 6 | Yetersiz bakiye, dondurulmuş hesap, olmayan hesap → `assertThrows` | `Hatalar` nested sınıfı (7 test) |
| 7 | `@ParameterizedTest` ile geçersiz tutarlar | `gecersizTutarlarReddedilirDepoyaGidilmez` (`0`, `0.00`, `-1`, `-0.01`, `1.234`) |
| 8 | Servis katmanı coverage %70+ | JaCoCo `check`: `com.securebank.core.service` satır kapsamı < %70 ise `mvn verify` kırılır |
| FE-1 | Hesaplarım: loading/veri/boş/hata (`server.use` stub) | `pages/AccountsPage.test.tsx` (+ sözleşme ihlali) |
| FE-2 | Transfer validasyon testleri | `pages/TransferPage.test.tsx` (Gün 5'te yazıldı, 5 senaryo + sınır değer) |
| FE-3 | Çift tıklamada tek istek (`vi.fn()` mock) | "çift tıklamada create TEK kez çağrılır (vi.fn mock)" |
| FE-4 | `vi.spyOn` ile en az 1 spy testi | "crypto.randomUUID spy: belirsiz sonuçtan sonra tekrar denemede yeni anahtar ÜRETİLMEZ" |
| FE-5 | Bileşen coverage %60+; README'de Mockito ↔ Vitest tablosu | `vite.config.ts` `thresholds` + `npm run test:coverage` (CI'da zorunlu), README tablosu |

## 2. Backend

### 2.1 Test edilen sınıf: `AccountTransferService` (yeni)
Mock'lanacak bir bağımlılık olmadan mock testi yazılamaz. `TransferService` (Gün 2) iki `Account` nesnesi alıyor, depo
kullanmıyor. Bu yüzden Gün 9'daki `@Service`'in ön hâli olan bir **uygulama servisi** eklendi:
IBAN'larla hesapları depodan bulur → kuralları uygular → iki hesabı kaydeder → `Transaction` kaydeder → audit yazar.
- Bağımlılıklar **constructor**'dan, alanlar `final` (field injection değil: test mock'ları açıkça verir, Spring'de de önerilen).
- Hatalar exception (`BankingException` hiyerarşisi): bu katman controller'a en yakın olanı; Gün 9'da
  `@RestControllerAdvice` ProblemDetail'e çevirecek, Gün 10'da `@Transactional` unchecked exception'da rollback yapacak.
- **Alıcı, gönderenden para çekilmeden ÖNCE kontrol ediliyor.** Önce `from.withdraw` sonra `to.deposit` sırasında alıcı
  bloke ise para gönderenden çıkar ama alıcıya girmez. Test: `aliciBlokeIseGonderendenParaCikmaz`.
- Ucuz kontroller önce: geçersiz tutar için depoya hiç gidilmiyor (`verifyNoInteractions`).

### 2.2 `AuditService` (yeni)
Bellek içi liste (`CopyOnWriteArrayList`), kayıtta IBAN **maskeli**. Sınıf `final` değil ve gerçek iş yapıyor: spy'ın
anlamı "gerçek metot çalışsın + çağrıyı doğrula". Test hem `verify(audit).record(...)` hem de kaydın gerçekten listeye
eklendiğini ve tam IBAN içermediğini doğruluyor.

### 2.3 Mockito kurulumu
- `@ExtendWith(MockitoExtension.class)`: `@Mock`, `@Spy`, `@Captor` alanlarını her testten önce yeniden oluşturur.
  **Strict stubs**: kullanılmayan `when(...)` testi kırar (`UnnecessaryStubbingException`). Bu yüzden "gönderen yok"
  testinde alıcı stub'lanmadı ve `verify(repo, never()).findById(IBAN_B)` ile alıcının hiç sorgulanmadığı doğrulandı.
- `InOrder`: önce iki hesap kaydı, sonra işlem, en son audit.
- **Mockito ajanı (`-javaagent`)**: JDK 21 çalışma anında ajan yüklemeyi kısıtlıyor (JEP 451). Mockito'nun inline mock
  maker'ı ajanı kendisi yüklerse uyarı basar, ileriki JDK'larda çalışmaz. `maven-dependency-plugin:properties` jar'ın
  yolunu `${org.mockito:mockito-core:jar}` olarak verir, surefire `argLine`'a eklenir.
- `@{argLine}`: JaCoCo'nun `prepare-agent`'ı `argLine`'a kendi ajanını yazar. `@{…}` geç değerlendirme; düz `${argLine}`
  ya da `argLine`'ı ezmek JaCoCo'yu sessizce devre dışı bırakır (rapor %0 çıkar).
- **Neden değer nesneleri mock'lanmadı?** `Money` ve `Account` gerçek: kuralların kendisi onların davranışı.
  Mock'lanan sadece sınır: depolar (Gün 9'da JPA) ve audit.

### 2.4 JaCoCo
`prepare-agent` → `report` (test fazı) → `check` (verify fazı). Kural: `com.securebank.core.service` paketi satır
kapsamı ≥ %70. Paket adı JaCoCo'da VM biçiminde (`com/securebank/...`) eşlendiği için iki yazım da `include`'da.

### 2.5 Yerel doğrulama notu
Bu ortamdan Maven Central'a erişilemiyor (proxy 403). Mockito testleri, Mockito API'sinin **sadece derleme amaçlı** bir
taslağıyla derlenerek imza/tip hataları yerelde yakalandı; asıl çalıştırma (gerçek Mockito, JaCoCo eşiği) CI'da
(`mvn -B verify`). Diğer 65 test yerelde de koşuyor.

## 3. Önyüz

### 3.1 Hesaplarım durumları (`server.use` = stub)
Container **HTTP modunda** (`createHttpTestContainer`): gerçek `FetchHttpClient` → MSW. Yani zod şeması ve ProblemDetail
ayrıştırması da sınanıyor. Durumlar: yükleniyor (`delay('infinite')` → `aria-busy`), veri (seed), boş (`[]`), hata
(ProblemDetail başlığı + "Tekrar dene" ile düzelme), sözleşme ihlali (`[{ iban: 123 }]` → sade mesaj).
"Tekrar dene" testinde handler `undefined` döndürerek bir sonraki (asıl) handler'a düşüyor: aynı testte hata → başarı.

### 3.2 `vi.fn()` (mock) ve `vi.spyOn` (spy)
- **Mock:** `TransferService` tamamen sahte (`vi.fn`), container'a `registerValue` ile veriliyor. Çift tıklamada
  `create` tek kez ve doğru argümanlarla (`expect.objectContaining`, UUID biçimli anahtar) çağrılıyor.
  Gün 5'teki MSW tabanlı çift tıklama testi ağ seviyesinde, bu test servis sınırında doğruluyor.
- **Spy:** `vi.spyOn(crypto, 'randomUUID')`: gerçek UUID üretilir, çağrılar sayılır. İlk deneme 503, aynı içerikle
  ikinci deneme başarılı: `randomUUID` **bir kez** çağrılmış ve iki `create` çağrısı da o anahtarı taşıyor.
- `afterEach(vi.restoreAllMocks)`: spy orijinal fonksiyona döner, sonraki testlere sızmaz (Mockito'da extension yapar).

### 3.3 Gün 2/3/5'ten taşınan: 401 → refresh uçtan uca
- MSW `requireAuth` artık sadece login/refresh'in verdiği token'ları kabul ediyor (`mockAuth.validTokens`). Önceden her
  `Bearer …` geçiyordu; "süresi dolmuş token" senaryosu kurulamıyordu.
- `services/auth/refreshFlow.test.ts` (4 test): geçerli token → doğrudan 200; süresi dolmuş → `GET → 401 → POST /auth/refresh
  → GET (yeni token) → 200`; aynı anda 3 istek 401 → **tek** refresh (single-flight); refresh de başarısız → 401 ile düşer,
  sonsuz döngü yok.

### 3.4 Coverage
`@vitest/coverage-v8`, kapsam: `src/{pages,features,components,layouts}/**/*.tsx`. Eşik satır/ifade %60; şu an %88.6.
`npm run test:coverage` eşik altında hata verir; CI'daki önyüz adımı artık bunu çalıştırıyor (JaCoCo `check`'in karşılığı).

### 3.5 Testler: 140

## 4. Gün 5 fix denetiminden taşınanlar (JOB-6, PR #25, ✅ 9/10)
| Bulgu | Ne yapıldı | Neden |
|---|---|---|
| **(Para kenarı)** Belirsiz anahtar sadece `useRef`/`useState`'te: kullanıcı uyarıya uyup hesap hareketlerine gidip dönünce YENİ anahtar → ilk istek işlendiyse ikinci transfer | `{key, fingerprint}` `sessionStorage`'da (`securebank.transfer.uncertain`); form açılırken devralınır, kesin sonuçta silinir. Depolama yoksa bellekte devam (`try/catch`). Uyarı metni "**Bu sekmede** aynı bilgilerle…" (sessionStorage sekmeye özel). Test: belirsiz sonuç → unmount → yeniden aç → aynı anahtar, sonra kayıt temiz | Metindeki söz ("çift transfer olmaz") her durumda doğru olmalı. Anahtar sır değil; localStorage değil çünkü sekmeler arası paylaşmak gereksiz ve kapanınca kalmamalı |
| **(Repo)** `frontend/coverage/` (44 dosya, ~10.700 satır) main'e girdi | Bu branch'te `.gitignore`'da `coverage` var ve dosyalar silindi; PR merge olunca main'den çıkar | Üretilen dosya repoda olmaz |
| **(Belge ↔ kod)** "Sadece tamamlanan işlemler" alt yazısı belgede var, kodda yok | `StatementTotals` Gelen/Giden kartlarına eklendi + test (`getAllByText(...)` → 2) | "Yaptım" denen şey kodda ve testte olmalı |
| Öneri: 422 `IDEMPOTENCY_KEY_REUSED` sonrası değiştirilmiş istek formda kalıyor | `form.reset()` + test (tutar alanı boş) | Kullanıcı "düzeltme" sanıp yeni anahtarla bilinçsizce ikinci transferi göndermesin |
| Öneri: `future.get()` zaman aşımsız | `get(30, SECONDS)`; aşılırsa `shutdownNow()` + `IllegalStateException` | Takılan görev CI'ı asılı bırakmasın |

## 5. Mülakat soruları (kendine sor)
1. Mock ile spy farkı? `@Spy` olan bir nesnede `when(spy.method()).thenReturn(x)` neden gerçek metodu bir kez çağırır, `doReturn(x).when(spy).method()` neden çağırmaz?
2. `@InjectMocks` yerine neden constructor ile elle kurduk? `@InjectMocks` hangi sırayla enjeksiyon dener ve sessizce ne zaman başarısız olur?
3. Mockito `final` sınıfı / `static` metodu mock'layabilir mi? (inline mock maker, `mockStatic`) Bunu yapmak zorunda kalmak tasarım hakkında ne söyler?
4. Coverage %100 olsa da test yetersiz olabilir mi? Bu projeden bir örnek ver. (İpucu: Gün 4'teki FAILED işlem bulgusu.)
5. (Full stack) Önyüzde ağ katmanını MSW ile stub'ladık ama `FetchHttpClient`'ı mock'lamadık. Backend'de karşılığı ne olurdu: `@WebMvcTest` + `MockMvc` mı, `@MockBean` servis mi? Hangisi neyi test eder?

## 6. Denetim
PR merge edildikten sonra "SecureBank geçmiş gün denetimi (PR bazlı)" görevi çalıştırılır; sonuç Jira JOB-7'de ve bu belgenin sonunda.

### 6.1 Denetim (PR #24, `c91e996`): ✅ Merge'e hazır · 8/10 · **Gün 6 kapandı**
Kriterlerin hepsi ✅ (FE-5 README yüzünden 🟡). Para/güvenlik sorunu yok. Bulgular hemen bir düzeltme PR'ıyla
(`gun-06/JOB-7-fix`) kapatıldı; README main'de bozuk durduğu için Gün 7'ye bırakılmadı.

| Bulgu | Ne yapıldı | Neden |
|---|---|---|
| **(Bug)** `README.md`'ye çözülmemiş merge conflict işaretleri girdi ve main'e ulaştı | 3 satır silindi. CI'a ayrı bir `hygiene` işi eklendi: izlenen dosyalarda conflict işareti ya da `coverage/`, `dist/`, `target/` varsa PR kırılır | **Kök neden:** Gün 6 branch'ine main'i merge ederken çıktıyı `tail -3` ile kestim; sadece `TransferPage.test.tsx` çatışmasını görüp çözdüm, README'deki ikinci çatışma `git add -A` ile işaretleriyle commit'lendi. Dün `coverage/`, bugün conflict işareti: iki gün üst üste aynı tür "gözden kaçan dosya" kazası. Elle dikkat yerine makine kontrolü |
| **(Gizlilik)** Belirsiz transfer kaydında `JSON.stringify(request)` (tam IBAN, tutar, açıklama) düz metin; çıkışta silinmiyor, aynı sekmede sonraki kullanıcı devralıyor | (1) Kayıtta istek yerine isteğin **SHA-256 özeti** (`crypto.subtle.digest`, `pendingTransferStore.ts`); özet onay dialog'u açılırken bir kez hesaplanıyor. (2) `lib/clearClientSession.ts`: çıkış (`AppLayout`) ve oturum düşmesi (`SessionWatcher`) tek noktadan önbelleği ve bu kaydı temizliyor. Testler: depoda IBAN/tutar yok, özet 64 hex; temizlik sonrası kayıt yok; bozuk kayıt yok sayılıyor | Banka verisi tarayıcı deposunda düz metin durmamalı; yeni bir kalıcı istemci verisi eklenince temizlik tek yerden genişletilir |
| **(Test)** `@ParameterizedTest`'te 5 değerden 3'ü (`-1`, `-0.01`, `1.234`) servise hiç ulaşmıyordu: hata `Money.of`'tan geliyordu, `verifyNoInteractions` boş iddiaydı | Servis testinde sadece servisin kendi kuralı: `0`, `0.00`, `0.0` (geçerli `Money`, hata mesajı da doğrulanıyor). Negatif/kuruş kuralları zaten `MoneyTest`'te | Test adı ne iddia ediyorsa onu sınamalı |
| Öneri: "aynı hesap" kontrolü iki `findById`'dan sonraydı | Depoya gitmeden, kanonik IBAN ile (`tr33 0006…` = `TR330006…`). Test `verifyNoInteractions(accountRepository, …)` ile güçlendi | "Ucuz kontroller önce" kuralı |
| Öneri: iki JSDoc bloğu art arda, biri sahipsiz | Hook dosyası yeniden düzenlendi, depolama `pendingTransferStore.ts`'e taşındı | |
| Öneri: main'de `frontend` check'i takılı görünüyor | Kontrol edildi: `c91e996`'da `build` ve `frontend` ✅ tamamlanmış (denetim anında hâlâ koşuyordu) | |

Testler: backend 66 + 12 Mockito (CI), önyüz 142.

### 6.2 Düzeltme denetimi (PR #26, `2e9256a`): ✅ Merge'e hazır · 9/10 · **Gün 6 kapandı**
Üç sorun ve üç öneri kapandı (FE-5 🟡 → ✅). Kalan küçük maddeler, denetimin önerisiyle **Gün 7 değerlendirme PR'ının
ilk commit'ine** bırakıldı (karar engeli değil, para/güvenlik sorunu değil):
- `onValid`'de `requestDigest` reddedilirse (güvensiz bağlam) hata sessizce yutuluyor → banner göster.
- `clearClientSession`'ın çağrıldığı yerler (`AppLayout`, `SessionWatcher`) test edilmemiş → `session:expired` emit edip kaydın silindiğini doğrula.
- Öneri: özet tuzsuz; IBAN + tutar düşük entropili → aynı kayıttaki rastgele anahtarı tuz olarak kullan (`digest(key + json)`) ya da HMAC.
- Öneri: CI'daki `^=======` deseni Markdown setext başlığıyla çakışabilir → `<<<<<<<`/`>>>>>>>` yeterli.
