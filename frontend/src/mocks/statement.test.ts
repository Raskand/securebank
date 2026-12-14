import { describe, expect, it } from 'vitest';
import { AccountListSchema } from '../domain/account';
import { TransactionListSchema } from '../domain/transaction';
import { IBANS, seedAccounts } from './data';
import { buildStatement } from './statement';

const [tryAccount] = AccountListSchema.parse(seedAccounts);
const tx = (id: string, from: string, to: string, amount: string, status: string, at: string) => ({
  id,
  fromIban: from,
  toIban: to,
  amount: { amount, currency: 'TRY' },
  status,
  createdAt: at,
});

describe('sahte ekstre (backend StatementService ile aynı kurallar)', () => {
  it('FAILED ve PENDING toplamlara ve en yüksek 5 işleme girmez', () => {
    if (!tryAccount) throw new Error('seed');
    const all = TransactionListSchema.parse([
      tx(
        '5d1f0a2e-9001-4a10-8b00-000000009001',
        IBANS.TRY,
        IBANS.ELIF,
        '100.00',
        'COMPLETED',
        '2026-11-03T09:00:00Z',
      ),
      tx(
        '5d1f0a2e-9002-4a10-8b00-000000009002',
        IBANS.TRY,
        IBANS.ELIF,
        '5000.00',
        'FAILED',
        '2026-11-04T09:00:00Z',
      ),
      tx(
        '5d1f0a2e-9003-4a10-8b00-000000009003',
        IBANS.ELIF,
        IBANS.TRY,
        '7000.00',
        'PENDING',
        '2026-11-05T09:00:00Z',
      ),
    ]);

    const s = buildStatement(tryAccount, all, { from: '2026-11-01', to: '2026-11-30' });

    // Gün 12: liste ekstrede değil (sayfalı uç nokta); FAILED/PENDING toplamlara girmiyor
    expect(s.totalOutgoing.amount).toBe('100.00');
    expect(s.totalIncoming.amount).toBe('0.00');
    expect(s.topTransactions.map((t) => t.amount.amount)).toEqual(['100.00']);
  });
});
