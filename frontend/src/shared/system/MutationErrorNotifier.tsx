import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';
import { toastFor } from '../lib/apiErrors';

/**
 * Gün 8: başarısız MUTASYONLARIN (POST/PUT/DELETE) merkezi bildirimi. Her bileşen kendi try/catch'ini yazmasın.
 *
 * - Sorgular (GET) burada değil: sayfa kendi ErrorState'ini gösteriyor; ayrıca bildirim tekrar olurdu.
 * - Hatayı kendisi ele alan mutasyon `meta: { errorHandling: 'local' }` ile çıkar (ör. transfer: sonucu kendi
 *   ekranında, belirsiz sonuç akışıyla gösteriyor).
 * - Alan hatalarını formuna yazan bileşenler de 'local' kullanır (applyFieldErrors); eşleyemediğini kendisi gösterir.
 */
export function MutationErrorNotifier() {
  const queryClient = useQueryClient();
  const events = useService(Tokens.events);

  useEffect(
    () =>
      queryClient.getMutationCache().subscribe((event) => {
        if (event.type !== 'updated' || event.action.type !== 'error') return;
        if (event.mutation.options.meta?.errorHandling === 'local') return;
        const toast = toastFor(event.action.error);
        if (toast) events.emit('notify', toast);
      }),
    [queryClient, events],
  );

  return null;
}
