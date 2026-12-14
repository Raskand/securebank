import type { Account } from '../domain/account';
import type {
  Transaction,
  TransactionPage,
  TransactionPageQuery,
  TransactionSortField,
} from '../domain/transaction';
import { toCents } from './decimal';
import { istanbulDay } from './statement';

/** Gün 11: sahte backend'lerde (MSW, InMemory) sunucu tarafı sayfalama; backend'deki Pageable ile aynı kurallar. */
const compare: Record<TransactionSortField, (a: Transaction, b: Transaction) => number> = {
  createdAt: (a, b) => a.createdAt.localeCompare(b.createdAt),
  // Tutar karşılaştırması kuruş (BigInt) üzerinden: '10.00' < '9.00' string karşılaştırması yanlış olurdu
  amount: (a, b) => {
    const diff = toCents(a.amount.amount) - toCents(b.amount.amount);
    return diff === 0n ? 0 : diff < 0n ? -1 : 1;
  },
  status: (a, b) => a.status.localeCompare(b.status),
  description: (a, b) => (a.description ?? '').localeCompare(b.description ?? '', 'tr'),
};

export function pageTransactions(
  account: Account,
  all: readonly Transaction[],
  query: TransactionPageQuery,
): TransactionPage {
  const sign = query.sort.direction === 'asc' ? 1 : -1;
  const matching = all
    .filter((t) => t.fromIban === account.iban || t.toIban === account.iban)
    .filter((t) => {
      const day = istanbulDay(t.createdAt);
      return (!query.from || day >= query.from) && (!query.to || day <= query.to);
    })
    // İkincil sıralama id: aynı değerli kayıtlar sayfalar arasında kaymasın (backend: Sort.by("id"))
    .sort((a, b) => sign * compare[query.sort.field](a, b) || a.id.localeCompare(b.id));
  const start = query.page * query.size;
  return {
    content: matching.slice(start, start + query.size),
    page: query.page,
    size: query.size,
    totalElements: matching.length,
    totalPages: Math.ceil(matching.length / query.size),
  };
}
