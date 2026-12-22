# 5 dakikalık demo senaryosu (Gün 20)

Hazırlık: `docker compose up --build` (tüm sistem) → `http://localhost`. Demo kullanıcılar: `aras` (müşteri), `admin`
(yönetici); şifre `DEV_DEMO_PASSWORD` (varsayılan `Demo.Sifre.2026`). Terminalde API için: `API=http://localhost:8081/api`.

UI adımları (1, 3, 5 ve dekont) Playwright ile CI'da her PR'da prova ediliyor: `frontend/playwright/demo.spec.ts`.

| # | Adım | Nasıl gösterilir | Anlatılacak (30 sn) |
|---|---|---|---|
| 1 | Giriş, 5 hatalı denemeyle kilit | **Var olmayan** bir kullanıcı adıyla (ör. `yok-boyle-biri`) 5 kez giriş; 6.'da 423 | Sayaç Redis'te kullanıcı adı başına, kilit süreli. Var olmayan adla da aynı 401/423: kullanıcı adı tahmin edilemez. (Gerçek bir kullanıcıyı kilitlemek demodaki sonraki adımları 15 dk engeller.) |
| 2 | Giriş | `aras` ile | Access token bellekte (localStorage'da değil), refresh HttpOnly cookie'de; 401 → tek seferlik refresh. |
| 3 | Transfer | Para Transferi → 250 TL → Onayla → **Dekont** (Yazdır) | `SELECT … FOR UPDATE` hesap **id** sırasıyla (A→B ve B→A aynı satırı önce ister, deadlock yok), `BigDecimal`, günlük limit DB fonksiyonu, olay commit'ten sonra Kafka'ya → bildirim servisi log'u: `docker compose logs notification-service`. |
| 4 | Aynı `Idempotency-Key` ile tekrar | Aşağıdaki iki `curl`: ikisi de aynı transferi döner, bakiye bir kez düşer | Önyüzde sonucu belirsiz isteğin anahtarı saklanır; Redis + DB UNIQUE iki katman. |
| 5 | Yüksek tutarda OTP | 15.000 TL → OTP ekranı (kod: `docker compose logs bank-service \| grep securebank.sms`) | Kod hash'li ve süreli (Redis), 3 hatada iptal, onaya kadar para çıkmaz. |
| 6 | Eşzamanlılık testi | `cd backend && mvn -q test -Dtest=ConcurrencyTest,LockingTest` | 100 thread aynı hesaptan: bakiye tutarlı; kilitsiz sürümün kaybettiği güncelleme. |

Adım 4 (token adım 2'deki girişten, ör. `TOKEN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' -d '{"username":"aras","password":"Demo.Sifre.2026"}' | jq -r .accessToken)`):

```bash
KEY=$(uuidgen)
for i in 1 2; do
  curl -s -X POST $API/transfers -H "Authorization: Bearer $TOKEN" -H "Idempotency-Key: $KEY" \
    -H 'Content-Type: application/json' \
    -d '{"fromIban":"TR330006100519786457841326","toIban":"TR640006200000000012345678","amount":{"amount":"10.00","currency":"TRY"}}' \
    | jq '{id, status}'
done   # iki satırda AYNI id
```

Yedek plan: Docker yoksa `cd frontend && npm run dev` (MSW sahte backend) ile 1, 2, 3 ve 5 aynı şekilde gösterilir. Bu
modda demo şifresi `Demo1234!` (sahte backend'in sabit verisi), OTP kodu tarayıcı konsolunda.
