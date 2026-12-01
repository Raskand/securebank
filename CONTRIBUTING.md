# Branch ve PR akışı

## Kurallar

- `main` korumalıdır: doğrudan push yok, sadece Pull Request ile.
- Her gün **tek bir branch** açılır. Adı Jira task'ının anahtarını içerir, böylece Jira ile
  otomatik eşleşir (GitHub for Jira uygulaması kuruluysa branch, commit ve PR'lar task'ta görünür).
- Merge yöntemi: **Squash and merge** (her gün `main`'de tek, temiz bir commit).
- Merge şartları: CI yeşil + mentor ajanının kararı "merge'e hazır".

## Branch adı

```
gun-<GG>/<JIRA-ANAHTARI>-<kisa-konu>
```

Örnek: `gun-05/JOB-6-concurrency`

Tam liste README'deki tabloda. Branch'i elle açmak yerine script'i kullan:

```bash
./scripts/yeni-gun.sh 5
```

Script: `main`'i günceller, o günün branch'ini doğru adla açar ve Jira anahtarını gösterir.

## Commit mesajı

```
<JIRA-ANAHTARI> <tür>: <ne yapıldı>
```

- Jira anahtarı olarak **günün Geliştirme sub-task'ının** anahtarını kullan
  (örn. 5. gün için `JOB-35`). Sub-task anahtarları `docs/gunluk-hedefler.md`'de yazılı.
- Türler: `feat`, `fix`, `test`, `refactor`, `docs`, `chore`

Örnekler:

```
JOB-35 feat: thread-safe transfer, sıralı kilitleme ile deadlock önleme
JOB-38 test: TransferService unit testleri (mock/spy/stub)
```

## Günlük akış

```bash
./scripts/yeni-gun.sh 5             # 14:00 · branch'i aç
# ... kodla, sık sık commit'le ...
git push -u origin HEAD             # 16:00 · push et
gh pr create --fill                 # PR aç (veya GitHub arayüzünden)
```

1. PR açılınca **mentor ajanı** birkaç dakika içinde inceleme yorumu bırakır.
2. ❌ olan kabul kriterlerini ve satır yorumlarını düzelt, tekrar push et (ajan yeniden inceler).
3. PR'daki mülakat sorularını cevapla (yorum olarak). Ertesi günün sabahına kalabilir.
4. CI yeşil ve karar "merge'e hazır" ise **Squash and merge**.
5. Jira'da günün Geliştirme sub-task'ını **Done**'a çek.

## Bir gün yetişmezse

PR'ı açık bırak, ertesi gün yeni branch'i **o günün güncel `main`'inden** aç.
Eksik kalan kriterleri bir sonraki değerlendirme gününde (7, 14, 20) tamamla.
