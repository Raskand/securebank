import { AccountSummaryListSchema, type Account, type AccountSummary } from '../domain/account';
import { fromCents, toCents } from './decimal';

/**
 * Sahte backend: para birimi bazında toplam. Gerçekte bu bir SQL `GROUP BY currency` + `SUM(balance)` olur.
 * Kuruş cinsinden BigInt toplanır; sonuç şemadan geçirilir.
 */
export function summarize(accounts: readonly Account[]): AccountSummary[] {
  const byCurrency = new Map<string, { cents: bigint; count: number }>();
  for (const a of accounts) {
    const current = byCurrency.get(a.currency) ?? { cents: 0n, count: 0 };
    byCurrency.set(a.currency, {
      cents: current.cents + toCents(a.balance.amount),
      count: current.count + 1,
    });
  }
  return AccountSummaryListSchema.parse(
    [...byCurrency].map(([currency, { cents, count }]) => ({
      currency,
      total: { amount: fromCents(cents), currency },
      accountCount: count,
    })),
  );
}
