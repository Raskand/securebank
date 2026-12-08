# Eksik günlerin tamamlanması: özet (7–8 Aralık)

> İstek: eksik günleri kontrol et; gün bazında ayrı PR'lar aç; her merge'den sonra denetim görevini çalıştır; denetim
> çıktısına göre gerekiyorsa fix PR'ı aç, merge et ve tekrar denetlet; her iş için nedenleriyle açıklayan bir `.md` yaz.
>
> ⚠️ Gün 1–6 kodunu Claude yazdı. Mülakatta bu kodu anlatacak olan sensin: her günün belgesindeki "Mülakat soruları"
> ve denetimlerdeki soruları kendin cevaplayarak çalış. Denetimler de bunu ayrıca vurguladı.

## 1. Sonuç tablosu

| Gün | Konu | PR | İlk denetim | Fix PR | Son denetim | Belge |
|---|---|---|---|---|---|---|
| 01 | Java temelleri, Money | #16 | ✅ 8/10 | #17 | ✅ 9/10 | [gun-01-backend.md](gun-01-backend.md) |
| 02 | Modern Java, API tipleri, MSW | #18 | ✅ 8/10 | #19 | ✅ 9/10 | [gun-02.md](gun-02.md) |
| 03 | Collections, Generics, Hesaplarım | #20 | ✅ 9/10 | (bulgular Gün 4 PR'ında) | — | [gun-03.md](gun-03.md) |
| 04 | Exception'lar, Stream ekstre, DataGrid | #21 | 🔧 8/10 | #23 | ✅ 9.5/10 | [gun-04.md](gun-04.md) |
| 05 ⭐ | Concurrency, transfer formu | #22 | 🔧 8/10 | #25 | ✅ 9/10 | [gun-05.md](gun-05.md) |
| 06 ⭐ | Mockito, JaCoCo, Vitest mock/stub/spy | #24 | ✅ 8/10 | #26 | ✅ 9/10 | [gun-06.md](gun-06.md) |

**Gün 7 (8 Aralık, değerlendirme günü) kapsam dışı:** bugünün günü, henüz "eksik" değil. CLAUDE.md'ye göre değerlendirme
günleri refactor ve README odaklı; Gün 6 denetimlerinden kalan notlar oraya taşınabilir.

## 2. Akış ve kararlar

- **Sıra:** her gün bir önceki merge edildikten sonra; böylece her denetim tek bir günün diff'ini görüyor.
- **🔧 → ayrı fix PR'ı**, ✅ + küçük bulgular → bir sonraki günün PR'ına "taşınanlar" bölümüyle. İstisna: Gün 6'da ✅
  gelmesine rağmen README main'de bozuk olduğu için fix PR'ı hemen açıldı.
- **Denetim görevi tarihten bağımsız:** gece görevi günü tarihten hesapladığı için geçmiş günleri denetleyemiyordu. Bu yüzden
  "SecureBank geçmiş gün denetimi (PR bazlı)" adında ayrı bir görev kuruldu; gün, PR, SHA ve Jira anahtarı her çalıştırmada
  mesajla veriliyor.
- **Force push yok:** geçmişi yeniden yazmak engellendi (güvenlik kuralı). Branch'leri main'le güncellemek için rebase
  yerine merge commit kullanıldı; squash-merge sayesinde main'de tek commit kalıyor.

## 3. Yolda çıkan sorunlar ve dersler

| Ne oldu | Neden | Ders / önlem |
|---|---|---|
| Gün 4 PR'ının ilk CI koşusu düştü | Hesap detayı route'u lazy oldu; DataGrid chunk'ı CI'da Testing Library'nin 1 sn'lik beklemesini aştı | `asyncUtilTimeout` 5 sn |
| Gün 4 fix ve Gün 5 denetimleri saatlerce gelmedi | Görev koşuları **kullanım limiti** (`USAGE_LIMIT_REACHED`) yüzünden başlar başlamaz durdu | Görevin son koşu durumuna bakıldı, limit sıfırlanınca yeniden çalıştırıldı |
| Mac uykuya geçince tarayıcı köprüsü koptu | PR açma/merge tarayıcıdan yapılıyordu | GitHub REST (`gh api`) ile devam edildi |
| `frontend/coverage/` main'e girdi (Gün 5 fix) | `.gitignore` satırı başka branch'teydi, `git add -A` raporu aldı | CI `hygiene` işi: üretilen dosyalar repoya girerse PR kırılır |
| "Yaptım" denen alt yazı kodda yoktu (Gün 5 fix) | Python ile metin değiştirme Prettier'ın biçimlendirdiği JSX ile eşleşmedi, sessizce boşa düştü; testi yoktu | Her değişikliğe test; belge koddan sonra |
| README'ye conflict işaretleri girdi (Gün 6) | Merge çıktısını `tail` ile kestim, ikinci çatışmayı görmedim | CI `hygiene` işi: conflict işareti varsa PR kırılır |
| Mockito/JaCoCo yerelde çalıştırılamadı | Bu ortamdan Maven Central'a erişim yok | Derleme-amaçlı Mockito API taslağıyla tip kontrolü; asıl koşu CI'da (log'da "All coverage checks have been met" doğrulandı) |

## 4. Ertelenen / takipteki maddeler

| Madde | Nereye | Neden |
|---|---|---|
| Gün 6 fix denetiminden 4 küçük madde (digest hatasında banner, `clearClientSession` çağrı noktası testi, tuzlu özet, CI regex) | Gün 7 PR'ının ilk commit'i | Denetimin önerisi; karar engeli değil (`gun-06.md` §6.2) |
| İstemcide mod-97 IBAN kontrolü | Gün 8–9 (`record Iban`) | Seed/test IBAN'larının çoğu mod-97'yi geçmiyor; test verisi value object ile birlikte yenilenmeli |
| Para birimi beyaz listesi (önyüz ↔ backend) | Gün 9 | DTO/OpenAPI ile birlikte |
| Detay URL'sinde IBAN yerine id | Gün 6/9 REST tasarımı | Transfer linkleri zaten `?hesap=<id>` |
| `/accounts/summary` oturumdaki kullanıcıya göre filtrelenmeli; idempotency kaydı `(user_id, key)` unique | Gün 9–10 | Gerçek backend ile |
| `Statement` toplamlarının "sadece COMPLETED" kuralı OpenAPI'de | Gün 9 | Record Javadoc'unda yazılı |
| Kilitler DB'ye (`FOR UPDATE`, sıralı) | Gün 10 | `ReentrantLock` sadece tek JVM'de geçerli |
