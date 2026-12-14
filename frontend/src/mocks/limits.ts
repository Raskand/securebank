import {
  AccountLimitsSchema,
  MonthlySummarySchema,
  type Account,
  type AccountLimits,
  type MonthlySummary,
} from '../domain/account';
import type { Currency } from '../domain/money';
import type { Transaction } from '../domain/transaction';
import { fromCents, toCents } from './decimal';
import { istanbulDay } from './statement';

/** Gün 12: sahte backend'lerin limitleri (backend application.yml ile aynı). */
export const DAILY_LIMITS: Record<Currency, string> = {
  TRY: '50000.00',
  USD: '5000.00',
  EUR: '5000.00',
};

/** Sahte backend'in "bugün"ü: testlerde sabitlenebilsin diye dışarıdan verilebilir. */
export function istanbulToday(now: Date = new Date()): string {
  return istanbulDay(now.toISOString());
}

/** Backend'deki fn_daily_transfer_total'ın karşılığı: o gün (Türkiye saati) giden COMPLETED toplam. */
export function computeLimits(
  account: Account,
  all: readonly Transaction[],
  day: string = istanbulToday(),
): AccountLimits {
  const used = all
    .filter((t) => t.fromIban === account.iban && t.status === 'COMPLETED')
    .filter((t) => istanbulDay(t.createdAt) === day)
    .reduce((sum, t) => sum + toCents(t.amount.amount), 0n);
  const limit = toCents(DAILY_LIMITS[account.currency]);
  const remaining = limit > used ? limit - used : 0n;
  const money = (cents: bigint) => ({ amount: fromCents(cents), currency: account.currency });
  return AccountLimitsSchema.parse({
    day,
    dailyLimit: money(limit),
    usedToday: money(used),
    remainingToday: money(remaining),
  });
}

/** Backend'deki sp_monthly_statement'ın karşılığı. */
export function computeMonthlySummary(
  account: Account,
  all: readonly Transaction[],
  month: string,
): MonthlySummary {
  const inMonth = all
    .filter((t) => t.status === 'COMPLETED')
    .filter((t) => istanbulDay(t.createdAt).startsWith(`${month}-`));
  const sum = (list: readonly Transaction[]) =>
    fromCents(list.reduce((acc, t) => acc + toCents(t.amount.amount), 0n));
  const incoming = inMonth.filter((t) => t.toIban === account.iban);
  const outgoing = inMonth.filter((t) => t.fromIban === account.iban);
  return MonthlySummarySchema.parse({
    iban: account.iban,
    month,
    totalIncoming: { amount: sum(incoming), currency: account.currency },
    totalOutgoing: { amount: sum(outgoing), currency: account.currency },
    transactionCount: incoming.length + outgoing.length,
  });
}
