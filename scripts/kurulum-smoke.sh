#!/usr/bin/env bash
# Gün 14: sıfırdan kurulum testi. README'deki adımların aynısı, uçtan uca:
#   docker compose down -v (veriler dahil her şey silinir) → up → uygulama (dev profili) → health UP →
#   demo kullanıcıyla giriş → hesaplar listesi → (Gün 18) bildirim servisi KAPALIYKEN transfer → servis açılınca
#   bekleyen TransferCompleted olayını işler.
# CI'da "kurulum" işi çalıştırır; yerelde: scripts/kurulum-smoke.sh  (DİKKAT: yerel DB ve Redis verisini siler)
set -euo pipefail

cd "$(dirname "$0")/.."
PORT="${PORT:-8080}"

# Gün 14 fix (denetim önerisi): yerel DB/Redis verisini SORMADAN silmesin. CI'da (CI=true) onay gerekmez.
if [ "${CI:-}" != "true" ] && [ "${1:-}" != "--evet" ]; then
  echo "Bu betik 'docker compose down -v' ile yerel PostgreSQL ve Redis verisini SİLER."
  echo "Devam etmek için: scripts/kurulum-smoke.sh --evet"
  exit 2
fi
# 8080'de eski bir uygulama çalışıyorsa sağlık kontrolünü o yanıtlardı
if curl -fsS "http://localhost:$PORT/actuator/health" >/dev/null 2>&1; then
  echo "::error::localhost:$PORT zaten kullanımda (eski bir uygulama mı açık?). Kapat ya da PORT=... ver."
  exit 1
fi
export SPRING_PROFILES_ACTIVE=dev
export MARKET_SYNC_ENABLED="${MARKET_SYNC_ENABLED:-false}"   # dış kaynaklara gitmesin
DEMO_PASSWORD="${DEV_DEMO_PASSWORD:-Demo.Sifre.2026}"         # application-dev.yml varsayılanı (sadece yerel)
export DEV_DEMO_PASSWORD="$DEMO_PASSWORD"

APP_PID=""
NOTIF_PID=""
cleanup() {
  [ -n "$APP_PID" ] && kill "$APP_PID" 2>/dev/null || true
  [ -n "$NOTIF_PID" ] && kill "$NOTIF_PID" 2>/dev/null || true
  docker compose down -v >/dev/null 2>&1 || true
}
trap cleanup EXIT

echo "1/7 Temiz başlangıç: docker compose down -v"
docker compose down -v
echo "2/7 PostgreSQL, Redis ve Kafka: docker compose up -d --wait (healthcheck'ler geçene kadar bekler)"
# Gün 19: compose'da uygulamalar da var; burada sadece altyapı (uygulama aşağıda jar olarak)
docker compose up -d --wait postgres redis kafka
docker compose run --rm kafka-init   # transfers topic'i (Gün 18 denetimi, Sorun 1)

echo "3/7 Uygulama derleniyor ve başlatılıyor (dev profili)"
(cd backend && mvn -B -q -DskipTests package)
JAR="$(ls backend/target/*.jar | grep -v original | head -1)"
java -jar "$JAR" --server.port="$PORT" > /tmp/securebank-smoke.log 2>&1 &
APP_PID=$!

echo "4/7 Sağlık kontrolü"
for i in $(seq 1 60); do
  if curl -fsS "http://localhost:$PORT/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; then
    echo "   UP (${i}. denemede)"; break
  fi
  if ! kill -0 "$APP_PID" 2>/dev/null; then
    echo "::error::Uygulama açılırken durdu"; tail -60 /tmp/securebank-smoke.log; exit 1
  fi
  [ "$i" -eq 60 ] && { echo "::error::60 sn içinde UP olmadı"; tail -60 /tmp/securebank-smoke.log; exit 1; }
  sleep 1
done

echo "5/7 Demo kullanıcıyla giriş ve hesaplar"
TOKEN="$(curl -fsS -X POST "http://localhost:$PORT/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"aras\",\"password\":\"$DEMO_PASSWORD\"}" | jq -r .accessToken)"
[ -n "$TOKEN" ] && [ "$TOKEN" != "null" ] || { echo "::error::Giriş başarısız"; exit 1; }
COUNT="$(curl -fsS "http://localhost:$PORT/api/accounts" -H "Authorization: Bearer $TOKEN" | jq length)"
[ "$COUNT" -ge 1 ] || { echo "::error::Demo kullanıcının hesabı yok"; exit 1; }

# Gün 18: "Bildirim servisi çökerse transfer başarısız olur mu?" sorusunun uçtan uca cevabı.
echo "6/7 Bildirim servisi KAPALIYKEN transfer (aras → elif, 10 TL)"
TRANSFER_ID="$(curl -fsS -X POST "http://localhost:$PORT/api/transfers" -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(cat /proc/sys/kernel/random/uuid)" \
  -d '{"fromIban":"TR330006100519786457841326","toIban":"TR640006200000000012345678","amount":{"amount":"10.00","currency":"TRY"}}' \
  | jq -r .id)"
[ -n "$TRANSFER_ID" ] && [ "$TRANSFER_ID" != "null" ] || { echo "::error::Transfer başarısız"; exit 1; }
echo "   transfer $TRANSFER_ID tamamlandı (bildirim servisi henüz yok)"

echo "7/7 Bildirim servisi açılıyor: bekleyen olayı işlemeli"
(cd notification-service && mvn -B -q -DskipTests package)
NJAR="$(ls notification-service/target/*.jar | grep -v original | head -1)"
java -jar "$NJAR" > /tmp/notification-smoke.log 2>&1 &
NOTIF_PID=$!
for i in $(seq 1 60); do
  if grep -q "Bildirim gönderildi: transfer=$TRANSFER_ID" /tmp/notification-smoke.log; then
    grep "Bildirim gönderildi: transfer=$TRANSFER_ID" /tmp/notification-smoke.log; break
  fi
  if ! kill -0 "$NOTIF_PID" 2>/dev/null; then
    echo "::error::Bildirim servisi açılırken durdu"; tail -60 /tmp/notification-smoke.log; exit 1
  fi
  [ "$i" -eq 60 ] && { echo "::error::Bekleyen olay 60 sn içinde işlenmedi"; tail -60 /tmp/notification-smoke.log; exit 1; }
  sleep 1
done
# Tam IBAN bildirim servisine hiç ulaşmamalı
if grep -q "TR330006100519786457841326" /tmp/notification-smoke.log; then
  echo "::error::Bildirim servisi log'unda tam IBAN var"; exit 1
fi
echo "Kurulum testi geçti: $COUNT hesap, transfer olayı bildirim servisinde işlendi."
