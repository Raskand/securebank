import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ADMIN_SEARCH_MIN } from '../../domain/admin';
import { accountKeys } from '../accounts/queries';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

export type StatusAction = 'freeze' | 'unfreeze';

/** Gün 18: yönetici hesap araması. Kısa terimde istek atılmaz (backend de boş döner). */
export function useAdminAccountSearch(query: string) {
  const admin = useService(Tokens.admin);
  const term = query.trim();
  return useQuery({
    queryKey: ['admin', 'accounts', term] as const,
    queryFn: ({ signal }) => admin.search(term, signal),
    enabled: term.length >= ADMIN_SEARCH_MIN,
    meta: { errorHandling: 'local' },
  });
}

/**
 * Gün 18: dondur / dondurmayı kaldır. Başarıda arama sonuçları ve hesap listeleri tazelenir (aynı tarayıcıda müşteri
 * görünümü açıksa FROZEN orada da görünsün).
 */
export function useChangeAccountStatus() {
  const admin = useService(Tokens.admin);
  const queryClient = useQueryClient();
  return useMutation({
    meta: { errorHandling: 'local' },
    mutationFn: ({
      iban,
      action,
      reason,
    }: {
      iban: string;
      action: StatusAction;
      reason: string;
    }) => (action === 'freeze' ? admin.freeze(iban, reason) : admin.unfreeze(iban, reason)),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['admin', 'accounts'] });
      void queryClient.invalidateQueries({ queryKey: accountKeys.all });
    },
  });
}
