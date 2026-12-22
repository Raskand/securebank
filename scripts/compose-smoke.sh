#!/usr/bin/env bash
# Gün 19: TÜM sistem konteynerde, tek komutla (docker compose up --build) ve uçtan uca:
#   gateway üzerinden giriş → hesaplar → transfer → bildirim servisi olayı işledi → kullanıcı başına 11. transfer 429
#   → bank-service dışarıya kapalı. CI'daki "docker" işi çalıştırır.
# Yerelde: scripts/compose-smoke.sh --evet   (DİKKAT: docker compose down -v ile yerel verileri siler)
set -euo pipefail
cd "$(dirname "$0")/.."

if [ "${CI:-}" != "true" ] && [ "${1:-}" != "--evet" ]; then
  echo "Bu betik 'docker compose down -v' ile yerel verileri SİLER. Devam: scripts/compose-smoke.sh --evet"
  exit 2
fi
API="http://localhost:8081/api"
export MARKET_SYNC_ENABLED=false   # dış kaynaklara gitmesin
# Gün 20 (Gün 19 denetimi, Sorun 3): bank-service'in kendi sınırı da dakikada 10; 11. isteğin 429'u hangisinden geldi
# belli olmazdı. Burada bank-service'inki yükseltiliyor: 429 ancak gateway'den gelebilir.
export BANK_TRANSFER_RATE_LIMIT=100
DEMO_PASSWORD="${DEV_DEMO_PASSWORD:-Demo.Sifre.2026}"
export DEV_DEMO_PASSWORD="$DEMO_PASSWORD"

cleanup() {
  if [ "${SMOKE_FAILED:-}" = "1" ]; then docker compose logs --tail=80 || true; fi
  docker compose down -v >/dev/null 2>&1 || true
}
trap 'SMOKE_FAILED=1' ERR
trap cleanup EXIT

echo "1/7 Temiz başlangıç ve tek komut: docker compose up --build (healthcheck'ler geçene kadar)"
docker compose down -v
docker compose up -d --build --wait --wait-timeout 300

echo "2/7 Gateway üzerinden giriş"
TOKEN="$(curl -fsS -X POST "$API/auth/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"aras\",\"password\":\"$DEMO_PASSWORD\"}" | jq -r .accessToken)"
[ -n "$TOKEN" ] && [ "$TOKEN" != "null" ] || { echo "::error::Giriş başarısız"; exit 1; }
COUNT="$(curl -fsS "$API/accounts" -H "Authorization: Bearer $TOKEN" | jq length)"
echo "   $COUNT hesap"

echo "3/7 Tokensiz istek gateway'de 401"
CODE="$(curl -s -o /dev/null -w '%{http_code}' "$API/accounts")"
[ "$CODE" = "401" ] || { echo "::error::Tokensiz istek $CODE döndü"; exit 1; }

transfer() {
  curl -s -o /tmp/compose-smoke-body -D /tmp/compose-smoke-headers -w '%{http_code}' -X POST "$API/transfers" \
    -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
    -H "Idempotency-Key: $(cat /proc/sys/kernel/random/uuid)" \
    -d '{"fromIban":"TR330006100519786457841326","toIban":"TR640006200000000012345678","amount":{"amount":"1.00","currency":"TRY"}}'
}

echo "4/7 Transfer ve bildirim servisi"
FIRST="$(transfer)"
[ "$FIRST" = "201" ] || { echo "::error::Transfer $FIRST döndü"; exit 1; }
for i in $(seq 1 30); do
  if docker compose logs notification-service 2>/dev/null | grep -q "Bildirim gönderildi"; then
    docker compose logs notification-service | grep "Bildirim gönderildi" | head -1; break
  fi
  [ "$i" -eq 30 ] && { echo "::error::Bildirim servisi olayı işlemedi"; exit 1; }
  sleep 1
done

echo "5/7 Gateway hız sınırı: dakikada 10 transfer, 11. istek 429"
for i in $(seq 2 10); do
  CODE="$(transfer)"; [ "$CODE" = "201" ] || { echo "::error::$i. transfer $CODE döndü"; exit 1; }
done
CODE="$(transfer)"
[ "$CODE" = "429" ] || { echo "::error::11. transfer $CODE döndü (429 bekleniyordu)"; exit 1; }
# Kalan jeton 0 olmak zorunda değil (istek 6 jeton ister; 1-5 jeton kalmış olabilir): başlığın varlığı yeter
grep -qi '^x-ratelimit-remaining:' /tmp/compose-smoke-headers \
  || { echo "::error::429 gateway'den gelmedi (X-RateLimit başlığı yok)"; exit 1; }
if grep -q 'TOO_MANY_REQUESTS' /tmp/compose-smoke-body; then
  echo "::error::429 bank-service'ten geldi (ProblemDetail), gateway sınırı çalışmadı"; exit 1
fi

echo "6/7 bank-service dışarıya kapalı"
if curl -fsS -m 3 http://localhost:8080/actuator/health >/dev/null 2>&1; then
  echo "::error::bank-service 8080 dışarıdan erişilebilir"; exit 1
fi
echo "7/7 Önyüz (nginx): SPA, derin bağlantı, /api proxy, güvenlik ve önbellek başlıkları"
curl -fsS -D /tmp/fe-headers -o /tmp/fe-index.html http://localhost/
grep -q '<div id="root">' /tmp/fe-index.html || { echo "::error::index.html gelmedi"; exit 1; }
for h in content-security-policy x-frame-options x-content-type-options; do
  grep -qi "^$h:" /tmp/fe-headers || { echo "::error::$h başlığı yok"; exit 1; }
done
curl -fsS http://localhost/accounts/TR330006100519786457841326 | grep -q '<div id="root">' \
  || { echo "::error::SPA fallback çalışmıyor"; exit 1; }
curl -fsS http://localhost/config.js | grep -q "API_MODE: 'http'" || { echo "::error::config.js üretilmedi"; exit 1; }
ASSET="$(grep -oE '/assets/[^"]+\.js' /tmp/fe-index.html | head -1)"
curl -fsS -D - -o /dev/null "http://localhost$ASSET" | grep -qi 'cache-control: public, max-age=31536000, immutable' \
  || { echo "::error::asset önbellek başlığı yok"; exit 1; }
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST http://localhost/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"username\":\"aras\",\"password\":\"$DEMO_PASSWORD\"}")"
[ "$CODE" = "200" ] || { echo "::error::nginx → gateway → giriş $CODE döndü"; exit 1; }

echo "Compose testi geçti: tüm sistem tek komutla ayakta, gateway → bank-service → Kafka → notification-service."
