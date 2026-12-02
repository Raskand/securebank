import { useEffect, useRef } from 'react';
import { useService } from '../container/useService';
import { Tokens } from '../tokens';
import type { AppEventMap } from './EventBus';

/**
 * Bir uygulama olayına abone olur; bileşen kaldırılınca abonelik biter.
 * handler ref'te tutulur: her render'da yeniden abone olmadan en güncel handler çağrılır.
 */
export function useAppEvent<K extends keyof AppEventMap>(
  type: K,
  handler: (payload: AppEventMap[K]) => void,
): void {
  const events = useService(Tokens.events);
  const handlerRef = useRef(handler);

  useEffect(() => {
    handlerRef.current = handler;
  });

  useEffect(
    () =>
      events.on(type, (payload) => {
        handlerRef.current(payload);
      }),
    [events, type],
  );
}
