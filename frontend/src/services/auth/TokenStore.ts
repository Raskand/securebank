/**
 * Access token'ı SADECE bellekte tutar.
 * localStorage/sessionStorage'a yazılmaz: XSS ile çalınabilir. Sayfa yenilenince token gider;
 * yenisi HttpOnly refresh cookie ile /auth/refresh'ten alınır (Gün 15).
 */
export interface TokenStore {
  get(): string | null;
  set(token: string | null): void;
  /** Token değişince haber verir; dönen fonksiyon aboneliği bitirir (useSyncExternalStore ile uyumlu). */
  subscribe(listener: () => void): () => void;
}

export class InMemoryTokenStore implements TokenStore {
  #token: string | null = null;
  readonly #listeners = new Set<() => void>();

  get(): string | null {
    return this.#token;
  }

  set(token: string | null): void {
    this.#token = token;
    for (const listener of this.#listeners) listener();
  }

  subscribe(listener: () => void): () => void {
    this.#listeners.add(listener);
    return () => {
      this.#listeners.delete(listener);
    };
  }
}
