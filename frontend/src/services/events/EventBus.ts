/**
 * Tipli olay yolu. HTTP katmanı (React dışında) olanları buradan duyurur, React bileşenleri dinler.
 * maistro-ui'de BaseService doğrudan Pinia store'larına ve notify() fonksiyonuna yazıyordu;
 * burada HTTP katmanı UI'ı tanımıyor, sadece olay yayıyor (gevşek bağlılık, kolay test).
 */
export class EventBus<EventMap extends object> {
  readonly #listeners = new Map<keyof EventMap, Set<(payload: never) => void>>();

  on<K extends keyof EventMap>(type: K, listener: (payload: EventMap[K]) => void): () => void {
    let set = this.#listeners.get(type);
    if (!set) {
      set = new Set();
      this.#listeners.set(type, set);
    }
    set.add(listener);
    return () => {
      set.delete(listener);
    };
  }

  emit<K extends keyof EventMap>(type: K, payload: EventMap[K]): void {
    const set = this.#listeners.get(type);
    if (!set) return;
    for (const listener of set) (listener as (payload: EventMap[K]) => void)(payload);
  }
}

/** Uygulama genelindeki olaylar ve taşıdıkları veri. Yeni olay = buraya bir satır. */
export type AppEventMap = {
  /** Refresh token da geçersiz: kullanıcı login'e gönderilmeli. */
  'session:expired': {
    /** refresh-failed: refresh token da geçersiz · retry-unauthorized: yeni token ile tekrar da 401 */
    reason: 'refresh-failed' | 'retry-unauthorized';
  };
  /** 403: yetki yok. */
  'api:forbidden': { message: string; path: string };
  /** 503 alındı (true) ya da servis yeniden yanıt verdi (false). */
  'api:availability': { available: boolean };
  /** Genel bildirim (snackbar). */
  notify: { severity: 'success' | 'info' | 'warning' | 'error'; message: string };
};

export type AppEventBus = EventBus<AppEventMap>;
