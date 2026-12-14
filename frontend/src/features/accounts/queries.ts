import {
  keepPreviousData,
  skipToken,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import type { OpenAccountRequest } from '../../domain/account';
import type { TransactionPageQuery } from '../../domain/transaction';
import type { DateRange } from '../../domain/statement';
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
  statement: (iban: Iban, range: DateRange) =>
    [...accountKeys.all, 'statement', iban, range.from, range.to] as const,
  /** Gün 11: sayfa/sıralama da anahtarda; transfer sonrası `accountKeys.all` ile hepsi tazelenir. */
  transactions: (iban: Iban, query: TransactionPageQuery) =>
    [...accountKeys.all, 'transactions', iban, query] as const,
  limits: (iban: Iban) => [...accountKeys.all, 'limits', iban] as const,
  monthlySummary: (iban: Iban, month: string) =>
    [...accountKeys.all, 'monthly-summary', iban, month] as const,
};

/** Bakiye içeren sorgular: her zaman bayat (staleTime 0) → mount'ta yeniden doğrulanır. */
export const BALANCE_STALE_TIME = 0;

export function useAccounts() {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.list(),
    // signal: sayfadan çıkılırsa TanStack Query isteği iptal eder
    queryFn: ({ signal }) => accounts.list(signal),
    // Gün 10: bakiye her ekrana gelişte tazelensin (varsayılan 30 sn önbellek bakiye için fazla; başka bir kanaldan
    // yapılan işlem hemen görünmeli). Önbellekteki değer yine anında gösterilir, arkada yenilenir.
    staleTime: BALANCE_STALE_TIME,
  });
}

export function useAccountSummary() {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.summary(),
    queryFn: ({ signal }) => accounts.summary(signal),
    staleTime: BALANCE_STALE_TIME,
  });
}

export function useAccount(iban: Iban | undefined) {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.detail(iban ?? ('' as Iban)),
    // skipToken: iban yoksa sorgu çalışmaz; `as`/`!` ile tipi zorlamaya gerek kalmaz
    queryFn: iban ? ({ signal }) => accounts.getByIban(iban, signal) : skipToken,
    staleTime: BALANCE_STALE_TIME,
  });
}

export function useStatement(iban: Iban | undefined, range: DateRange, enabled: boolean) {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.statement(iban ?? ('' as Iban), range),
    queryFn:
      iban && enabled ? ({ signal }) => accounts.getStatement(iban, range, signal) : skipToken,
    // Tarih değişince eski veri yeni gelene kadar kalsın (tablo "zıplamasın")
    placeholderData: keepPreviousData,
  });
}

/**
 * Gün 11: sunucu tarafı sayfalı hareketler. `keepPreviousData`: sayfa/sıralama değişirken önceki sayfa ekranda kalır
 * (tablo boşalıp "zıplamaz"); yeni sayfa gelince yer değiştirir.
 */
export function useTransactionsPage(
  iban: Iban | undefined,
  query: TransactionPageQuery,
  enabled: boolean,
) {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.transactions(iban ?? ('' as Iban), query),
    queryFn:
      iban && enabled ? ({ signal }) => accounts.listTransactions(iban, query, signal) : skipToken,
    placeholderData: keepPreviousData,
  });
}

/** Gün 12: günlük limit. Transfer sonrası `accountKeys.all` ile tazelenir; bakiye gibi her zaman taze. */
export function useAccountLimits(iban: Iban | undefined) {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.limits(iban ?? ('' as Iban)),
    queryFn: iban ? ({ signal }) => accounts.getLimits(iban, signal) : skipToken,
    staleTime: BALANCE_STALE_TIME,
  });
}

/** Gün 12: aylık özet (procedure). */
export function useMonthlySummary(iban: Iban | undefined, month: string, enabled: boolean) {
  const accounts = useService(Tokens.accounts);
  return useQuery({
    queryKey: accountKeys.monthlySummary(iban ?? ('' as Iban), month),
    queryFn:
      iban && enabled ? ({ signal }) => accounts.getMonthlySummary(iban, month, signal) : skipToken,
    placeholderData: keepPreviousData,
  });
}

/**
 * Gün 8: hesap aç. Başarıda TÜM hesap sorguları (liste, toplamlar) geçersiz kılınır: yeni hesap listede, TRY
 * toplamında hesap sayısı değişti. Elle setQueryData ile listeye eklemek yerine yeniden çekmek: toplamları ve
 * sıralamayı backend hesaplıyor, önyüzde tekrar hesaplamak iki gerçeklik kaynağı demek.
 */
export function useOpenAccount() {
  const accounts = useService(Tokens.accounts);
  const queryClient = useQueryClient();
  return useMutation({
    // Hata modalın İÇİNDE gösteriliyor: açık bir MUI Dialog arka planı aria-hidden yapar, dışarıdaki Snackbar'ı
    // ekran okuyucu duyurmaz ve modal onu görsel olarak da örter.
    meta: { errorHandling: 'local' },
    mutationFn: (request: OpenAccountRequest) => accounts.open(request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: accountKeys.all }),
  });
}
