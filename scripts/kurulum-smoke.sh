#!/usr/bin/env bash
# Gün 14: sıfırdan kurulum testi. README'deki adımların aynısı, uçtan uca:
#   docker compose down -v (veriler dahil her şey silinir) → up → uygulama (dev profili) → health UP →
#   demo kullanıcıyla giriş → hesaplar listesi.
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
cleanup() {
  [ -n "$APP_PID" ] && kill "$APP_PID" 2>/dev/null || true
  docker compose down -v >/dev/null 2>&1 || true
}
trap cleanup EXIT

echo "1/5 Temiz başlangıç: docker compose down -v"
docker compose down -v
echo "2/5 PostgreSQL ve Redis: docker compose up -d --wait (healthcheck'ler geçene kadar bekler)"
docker compose up -d --wait

echo "3/5 Uygulama derleniyor ve başlatılıyor (dev profili)"
(cd backend && mvn -B -q -DskipTests package)
JAR="$(ls backend/target/*.jar | grep -v original | head -1)"
java -jar "$JAR" --server.port="$PORT" > /tmp/securebank-smoke.log 2>&1 &
APP_PID=$!

echo "4/5 Sağlık kontrolü"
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

echo "5/5 Demo kullanıcıyla giriş ve hesaplar"
TOKEN="$(curl -fsS -X POST "http://localhost:$PORT/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"aras\",\"password\":\"$DEMO_PASSWORD\"}" | jq -r .accessToken)"
[ -n "$TOKEN" ] && [ "$TOKEN" != "null" ] || { echo "::error::Giriş başarısız"; exit 1; }
COUNT="$(curl -fsS "http://localhost:$PORT/api/accounts" -H "Authorization: Bearer $TOKEN" | jq length)"
[ "$COUNT" -ge 1 ] || { echo "::error::Demo kullanıcının hesabı yok"; exit 1; }
echo "Kurulum testi geçti: $COUNT hesap."
