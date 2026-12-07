import type { Account } from '../domain/account';
import { StatementSchema, type DateRange, type Statement } from '../domain/statement';
import type { Transaction } from '../domain/transaction';
import { fromCents, toCents } from './decimal';

const dayInIstanbul = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Europe/Istanbul',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

/** Instant → Türkiye saatinde gün (YYYY-MM-DD). Backend StatementService ile aynı kural. */
export function istanbulDay(iso: string): string {
  return dayInIstanbul.format(new Date(iso));
}

/**
 * Sahte backend: ekstre. Gerçekte backend'deki StatementService (Stream + partitioningBy) yapar.
 * Toplamlar kuruş cinsinden BigInt; en yüksek 5 işlem tutara göre (eşitlikte en yeni önce).
 */
export function buildStatement(
  account: Account,
  all: readonly Transaction[],
  range: DateRange,
): Statement {
  const inRange = all
    .filter((t) => t.fromIban === account.iban || t.toIban === account.iban)
    .filter((t) => {
      const day = istanbulDay(t.createdAt);
      return day >= range.from && day <= range.to;
    })
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));

  const sum = (list: readonly Transaction[]) =>
    fromCents(list.reduce((acc, t) => acc + toCents(t.amount.amount), 0n));
  // Backend ile aynı kural: toplamlar ve top 5 sadece COMPLETED; liste hepsini durumuyla gösterir (Gün 4 denetimi)
  const posted = inRange.filter((t) => t.status === 'COMPLETED');
  const incoming = posted.filter((t) => t.toIban === account.iban);
  const outgoing = posted.filter((t) => t.toIban !== account.iban);
  const top = [...posted]
    .sort((a, b) => {
      const diff = toCents(b.amount.amount) - toCents(a.amount.amount);
      return diff === 0n ? b.createdAt.localeCompare(a.createdAt) : diff > 0n ? 1 : -1;
    })
    .slice(0, 5);

  return StatementSchema.parse({
    iban: account.iban,
    from: range.from,
    to: range.to,
    transactions: inRange,
    totalIncoming: { amount: sum(incoming), currency: account.currency },
    totalOutgoing: { amount: sum(outgoing), currency: account.currency },
    topTransactions: top,
  });
}
