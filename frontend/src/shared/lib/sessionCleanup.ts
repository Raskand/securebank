/**
 * Oturum kapanınca çalışacak temizlik kancaları. Bağımlılık TERSİNE çevrildi (Gün 7 fix denetimi): `shared` hiçbir
 * feature'ı import etmez; feature kendi temizliğini buraya KAYDEDER. Yeni bir kalıcı istemci verisi ekleyen feature
 * sadece `registerSessionCleanup(...)` çağırır; `clearClientSession` ve çağıranları değişmez.
 */
const cleanups = new Set<() => void>();

/** Kaydı geri alan fonksiyonu döner (testler ve HMR için). */
export function registerSessionCleanup(cleanup: () => void): () => void {
  cleanups.add(cleanup);
  return () => {
    cleanups.delete(cleanup);
  };
}

/** Tüm kancaları çalıştırır. Biri hata verse de diğerleri çalışır: bir temizlik diğerini engellememeli. */
export function runSessionCleanups(): void {
  for (const cleanup of cleanups) {
    try {
      cleanup();
    } catch {
      // temizlik başarısız: devam et (ör. sessionStorage erişilemez)
    }
  }
}
