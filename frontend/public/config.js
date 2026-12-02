/*
 * Çalışma zamanı yapılandırması ("build once, deploy many").
 * Geliştirmede boş kalır; değerler .env / .env.local'dan (VITE_*) gelir.
 * Docker imajında konteyner açılırken bu dosya ortam değişkenlerinden yeniden üretilir
 * (bkz. docs/onyuz/gun-01-ek-gelistirmeler.md → Runtime config). Boş değer = ayarlanmamış.
 */
window.__APP_CONFIG__ = {
  API_MODE: '',
  API_BASE_URL: '',
  REQUEST_TIMEOUT_MS: '',
};
