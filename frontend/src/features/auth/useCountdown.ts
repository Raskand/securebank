import { useEffect, useState } from 'react';

/** Bir kilit olayı: süre (sn) ve her yeni kilitte artan kimlik (aynı süre tekrar gelse de sayaç yeniden başlasın). */
export interface Lock {
  seconds: number;
  id: number;
}

/**
 * Gün 13: geri sayım (423 kilidi). Bitiş anı effect içinde bir kez hesaplanır, kalan süre her saniye bitiş anına göre
 * yeniden hesaplanır (her tikte 1 eksiltmek yerine): sekme arka plandayken tarayıcı zamanlayıcıları yavaşlatsa da doğru
 * kalır. `Date.now()` render'da değil effect'te (render saf kalmalı).
 */
export function useCountdown(lock: Lock | null): number {
  const [state, setState] = useState<{ id: number; remaining: number } | null>(null);
  useEffect(() => {
    if (!lock) return;
    const until = Date.now() + lock.seconds * 1000;
    const tick = () => {
      setState({ id: lock.id, remaining: Math.max(0, Math.ceil((until - Date.now()) / 1000)) });
    };
    const first = window.setTimeout(tick, 0);
    const id = window.setInterval(tick, 1000);
    return () => {
      window.clearTimeout(first);
      window.clearInterval(id);
    };
  }, [lock]);
  if (!lock) return 0;
  return state?.id === lock.id ? state.remaining : lock.seconds;
}

/** 754 → "12:34" */
export function formatMmSs(seconds: number): string {
  const m = Math.floor(seconds / 60);
  const s = seconds % 60;
  return `${String(m)}:${String(s).padStart(2, '0')}`;
}
