# Branch ve PR akışı

## Kurallar

- `main` korumalıdır: doğrudan push yok, sadece Pull Request ile.
- Her gün **tek bir branch** açılır. Adı Jira task'ının anahtarını içerir, böylece Jira ile
  otomatik eşleşir (GitHub for Jira uygulaması kuruluysa branch, commit ve PR'lar task'ta görünür).
- Merge yöntemi: **Squash and merge** (her gün `main`'de tek, temiz bir commit).
- Merge şartları: CI yeşil + gece 23:00 mentor incelemesinin kararı "merge'e hazır"
  (ya da "düzeltme gerekli" maddeleri ertesi sabah düzeltilmiş).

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

- Backend işleri için **günün 💻 Geliştirme sub-task'ının** anahtarı (örn. 5. gün `JOB-35`),
  önyüz işleri için **günün 🖥️ Önyüz sub-task'ının** anahtarı (örn. 5. gün `JOB-89`).
  Hepsi `docs/gunluk-hedefler.md`'de yazılı.
- Türler: `feat`, `fix`, `test`, `refactor`, `docs`, `chore`. Önyüz için `(fe)` scope'u ekle.

Örnekler:

```
JOB-35 feat: thread-safe transfer, sıralı kilitleme ile deadlock önleme
JOB-38 test: TransferService unit testleri (mock/spy/stub)
JOB-89 feat(fe): para transferi formu ve onay akışı
```

Backend ve önyüz **aynı günlük branch'te** geliştirilir: `frontend/` klasörü önyüz, kök/servis
klasörleri backend. PR gece 21:30'da, önyüz bloğu bitince açılır.

## Günlük akış

```bash
./scripts/yeni-gun.sh 5             # 14:00 · branch'i aç
# 14:00–16:00 backend, sık sık commit'le
git push -u origin HEAD             # 16:00 · ara push
# 19:30–21:30 önyüz, frontend/ altında
git push                            # 21:30 · push et
gh pr create --fill                 # PR aç (veya GitHub arayüzünden)
```

1. **23:00'te** mentor görevi günün branch'ini inceler; sonuç Jira'da günün Task'ına yorum
   olarak düşer ve e-posta ile gelir. **Önemli:** 23:00'ten önce son halini push'lamış ol.
2. Ertesi sabah 09:00'da incelemeyi oku. ❌ kriterleri ve listelenen sorunları düzelt,
   aynı branch'e push'la (15–20 dk'yı geçmesin, sonra günün planına geç).
3. Mülakat sorularını Jira yorumuna cevap olarak yaz; bu sohbette "cevaplarımı değerlendir"
   diyerek kontrol ettirebilirsin.
4. CI yeşil ise **Squash and merge**. Branch'i silme.
5. Jira'da günün 💻 Geliştirme ve 🖥️ Önyüz sub-task'larını **Done**'a çek.

## Bir gün yetişmezse

PR'ı açık bırak, ertesi gün yeni branch'i **o günün güncel `main`'inden** aç.
Eksik kalan kriterleri bir sonraki değerlendirme gününde (7, 14, 20) tamamla.
