import { useQuery } from '@tanstack/react-query';
import type { Iban } from '../../domain/iban';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

/**
 * Query key fabrikası: anahtarlar tek yerde, `as const` ile tuple tipinde.
 * invalidateQueries({ queryKey: accountKeys.all }) tüm hesap sorgularını tazeler.
 */
export const accountKeys = {
  all: ['accounts'] as const,
  list: () => [...accountKeys.all, 'list'] as const,
  summary: () => [...accountKeys.all, 'summary'] as const,
  detail: (iban: Iban) => [...accountKeys.all, 'detail', iban] as const,
};

export function useAccounts() {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.list(),
    // signal: sayfadan çıkılırsa TanStack Query isteği iptal eder
    queryFn: ({ signal }) => accounts.list(signal),
  });
}

export function useAccountSummary() {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.summary(),
    queryFn: ({ signal }) => accounts.summary(signal),
  });
}
