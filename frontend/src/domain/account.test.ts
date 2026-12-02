import { describe, expect, it } from 'vitest';
import { AccountSchema } from './account';

const base = {
  id: '2f1c6c1e-3a52-4c8e-9a51-1f8d4a7c9b01',
  iban: 'TR330006100519786457841326',
  ownerName: 'Aras Kandemir',
  currency: 'USD',
  status: 'ACTIVE',
};

describe('AccountSchema', () => {
  it('hesap ve bakiye para birimi uyuşmazsa reddeder', () => {
    const result = AccountSchema.safeParse({
      ...base,
      balance: { amount: '10.00', currency: 'TRY' },
    });
    expect(result.success).toBe(false);
  });

  it('uyuşuyorsa kabul eder', () => {
    const result = AccountSchema.safeParse({
      ...base,
      balance: { amount: '10.00', currency: 'USD' },
    });
    expect(result.success).toBe(true);
  });
});
