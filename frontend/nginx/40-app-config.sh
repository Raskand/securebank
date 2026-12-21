#!/bin/sh
# Gün 19: çalışma zamanı yapılandırması ("build once, deploy many"). Aynı imaj farklı ortamlarda farklı API adresiyle
# çalışır; değerler konteyner açılırken ortam değişkenlerinden config.js'e yazılır. JS'e gömüleceği için değerler
# dar bir karakter kümesiyle sınırlı (tırnak/kaçış ile kod enjeksiyonu olmasın).
set -eu
valid() { [ -z "$1" ] || printf '%s\n' "$1" | grep -Eq '^[A-Za-z0-9_./:-]+$'; }  # boş = ayarlanmamış (grep boş girdide satır bulamaz)
for value in "${APP_API_MODE:-}" "${APP_API_BASE_URL:-}" "${APP_REQUEST_TIMEOUT_MS:-}"; do
  valid "$value" || { echo "Geçersiz önyüz yapılandırma değeri: $value" >&2; exit 1; }
done
cat > /usr/share/nginx/html/config.js <<CONFIG
window.__APP_CONFIG__ = {
  API_MODE: '${APP_API_MODE:-http}',
  API_BASE_URL: '${APP_API_BASE_URL:-/api}',
  REQUEST_TIMEOUT_MS: '${APP_REQUEST_TIMEOUT_MS:-}',
};
CONFIG
